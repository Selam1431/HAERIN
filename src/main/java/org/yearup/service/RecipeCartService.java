package org.yearup.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.CartItem;
import org.yearup.models.ShoppingCart;
import org.yearup.models.dto.RecipeCartResponseDto;
import org.yearup.models.dto.RecipeCartResponseDto.AddedItem;
import org.yearup.models.dto.RecipeCartResponseDto.SkippedIngredient;
import org.yearup.models.dto.ShopRecipeRequestDto;
import org.yearup.repository.ProductPackageRepository;
import org.yearup.repository.RecipeIngredientRepository;
import org.yearup.repository.RecipeRepository;
import org.yearup.repository.projection.ProductOffer;
import org.yearup.repository.projection.RecipeHeader;
import org.yearup.repository.projection.RecipeIngredientRow;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Shop the Recipe: turns recipe ingredients into grocery packages and adds
 * them to the customer's cart as one all-or-nothing operation.
 */
@Service
public class RecipeCartService
{
    private final RecipeRepository recipeRepository;
    private final RecipeIngredientRepository recipeIngredientRepository;
    private final ProductPackageRepository productPackageRepository;
    private final ShoppingCartService shoppingCartService;

    public RecipeCartService(
            RecipeRepository recipeRepository,
            RecipeIngredientRepository recipeIngredientRepository,
            ProductPackageRepository productPackageRepository,
            ShoppingCartService shoppingCartService)
    {
        this.recipeRepository = recipeRepository;
        this.recipeIngredientRepository = recipeIngredientRepository;
        this.productPackageRepository = productPackageRepository;
        this.shoppingCartService = shoppingCartService;
    }

    /**
     * Adds the ingredients of a recipe to the cart, scaled to the requested
     * servings. Optional ingredients and staples such as salt are bought only if
     * the customer chose them.
     *
     * <p>If one ingredient has too little stock, nothing is added. An ingredient
     * that no product supplies is reported as unavailable, and the rest is added.
     * Packages that are already in the cart do not count toward the recipe here.
     *
     * @param userId   the customer
     * @param recipeId the recipe
     * @param request  the servings and the customer's ingredient choices
     * @return what was added, what was skipped and why, and the updated cart
     * @throws ResponseStatusException 404 if the recipe is missing or unpublished,
     *         400 if the choices do not fit the recipe or nothing is left to buy,
     *         or 409 if there is not enough stock
     */
    @Transactional
    public RecipeCartResponseDto addRecipeToCart(
            int userId, int recipeId, ShopRecipeRequestDto request)
    {
        // The lock must come first. Under REPEATABLE_READ, the first ordinary
        // read fixes the snapshot for the whole transaction. Reading anything
        // before waiting for the lock could show a cart that is out of date.
        List<CartItem> cartItems =
                shoppingCartService.lockAndGetItems(userId);

        RecipeHeader recipe = recipeRepository.findPublishedHeader(recipeId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Recipe not found"
                ));

        List<RecipeIngredientRow> rows =
                recipeIngredientRepository.findRowsByRecipeId(recipeId);

        IngredientSelection selection = IngredientSelection.of(
                request.excludedIngredientIds(),
                request.includedOptionalIngredientIds(),
                request.includedStapleIngredientIds()
        );
        selection.validate(rows, "excluded");

        RecipeScale scale =
                RecipeScale.of(request.servings(), recipe.servings());

        // Give every ingredient exactly one outcome.
        List<SkippedIngredient> excluded = new ArrayList<>();
        List<SkippedIngredient> optionalNotIncluded = new ArrayList<>();
        List<SkippedIngredient> unconfirmedStaples = new ArrayList<>();
        List<RecipeIngredientRow> selected = new ArrayList<>();

        for (RecipeIngredientRow row : rows)
        {
            if (selection.atHomeIds().contains(row.ingredientId()))
            {
                excluded.add(toSkipped(row, scale));
            }
            else if (selection.stapleIds().contains(row.ingredientId()))
            {
                // Choosing to buy a staple also includes an optional one.
                // From here it follows the same rules as any ingredient.
                selected.add(row);
            }
            else if (row.optional()
                    && !selection.optionalIds()
                    .contains(row.ingredientId()))
            {
                optionalNotIncluded.add(toSkipped(row, scale));
            }
            else if (row.staple())
            {
                // The customer has neither excluded it nor chosen to buy it.
                // Never assume it is at home. See DATA_RULES.md.
                unconfirmedStaples.add(toSkipped(row, scale));
            }
            else
            {
                selected.add(row);
            }
        }

        Map<Integer, List<ProductOffer>> offers = findOffers(selected);
        Map<Integer, Integer> cartQuantities = cartItems.stream()
                .collect(Collectors.toMap(
                        CartItem::getProductId,
                        CartItem::getQuantity
                ));

        List<AddedItem> addedItems = new ArrayList<>();
        List<SkippedIngredient> unavailable = new ArrayList<>();
        List<String> insufficientStock = new ArrayList<>();

        for (RecipeIngredientRow row : selected)
        {
            List<ProductOffer> choices =
                    offers.getOrDefault(row.ingredientId(), List.of());

            if (choices.isEmpty())
            {
                unavailable.add(toSkipped(row, scale));
                continue;
            }

            chooseProduct(row, choices, cartQuantities, scale)
                    .ifPresentOrElse(
                            addedItems::add,
                            () -> insufficientStock.add(row.name())
                    );
        }

        // Report every shortage at once, before anything is written.
        if (!insufficientStock.isEmpty())
        {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Insufficient stock for: "
                            + String.join(", ", insufficientStock)
                            + ". Nothing was added to the cart"
            );
        }

        if (addedItems.isEmpty())
        {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "This selection contains nothing to purchase"
            );
        }

        // Each product belongs to one ingredient, and each ingredient appears
        // once per recipe, so product IDs cannot repeat here.
        SortedMap<Integer, Integer> additions = new TreeMap<>();
        BigDecimal addedSubtotal = BigDecimal.ZERO;

        for (AddedItem item : addedItems)
        {
            additions.put(item.productId(), item.packagesAdded());
            addedSubtotal = addedSubtotal.add(item.lineTotal());
        }

        ShoppingCart cart = shoppingCartService.addProducts(
                userId, cartItems, additions);

        return new RecipeCartResponseDto(
                recipe.recipeId(),
                recipe.name(),
                recipe.servings(),
                scale.requestedServings(),
                addedItems,
                addedSubtotal,
                excluded,
                optionalNotIncluded,
                unconfirmedStaples,
                unavailable,
                cart
        );
    }

    // One query for all selected ingredients
    private Map<Integer, List<ProductOffer>> findOffers(
            List<RecipeIngredientRow> selected)
    {
        if (selected.isEmpty())
        {
            return Map.of();
        }

        List<Integer> ingredientIds = selected.stream()
                .map(RecipeIngredientRow::ingredientId)
                .toList();

        return productPackageRepository
                .findOffersByIngredientIds(ingredientIds)
                .stream()
                .collect(Collectors.groupingBy(ProductOffer::ingredientId));
    }

    // Empty when no single product has enough stock. The cart's own packages
    // reduce the stock left, but do not count toward the recipe here.
    private Optional<AddedItem> chooseProduct(
            RecipeIngredientRow row,
            List<ProductOffer> offers,
            Map<Integer, Integer> cartQuantities,
            RecipeScale scale)
    {
        return PackagePurchase.cheapest(offers, cartQuantities, scale,
                        row.requiredQuantity(), BigDecimal.ZERO)
                .map(purchase -> new AddedItem(
                        row.ingredientId(),
                        row.name(),
                        scale.quantity(row.requiredQuantity()),
                        row.baseUnit(),
                        purchase.offer().productId(),
                        purchase.offer().productName(),
                        purchase.offer().packageQuantity(),
                        purchase.packages(),
                        purchase.offer().price(),
                        purchase.lineTotal()
                ));
    }

    private SkippedIngredient toSkipped(
            RecipeIngredientRow row, RecipeScale scale)
    {
        return new SkippedIngredient(
                row.ingredientId(),
                row.name(),
                scale.quantity(row.requiredQuantity()),
                row.baseUnit()
        );
    }
}
