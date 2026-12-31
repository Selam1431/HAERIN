package org.yearup.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.CartItem;
import org.yearup.models.ShoppingCart;
import org.yearup.models.dto.AddMissingRequestDto;
import org.yearup.models.dto.AddMissingResponseDto;
import org.yearup.models.dto.AddMissingResponseDto.AddedPackage;
import org.yearup.models.dto.AddMissingResponseDto.UnavailableIngredient;
import org.yearup.repository.RecipeRepository;
import org.yearup.repository.projection.RecipeCandidate;

import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Adds only what a recipe still needs on top of the customer's cart. The
 * recommendation is calculated again under the cart lock. The client's
 * fingerprint is only used to notice that the offer has changed.
 */
@Service
public class MissingIngredientsService
{
    private final RecipeRepository recipeRepository;
    private final RecipeEvaluator recipeEvaluator;
    private final ShoppingCartService shoppingCartService;

    public MissingIngredientsService(
            RecipeRepository recipeRepository,
            RecipeEvaluator recipeEvaluator,
            ShoppingCartService shoppingCartService)
    {
        this.recipeRepository = recipeRepository;
        this.recipeEvaluator = recipeEvaluator;
        this.shoppingCartService = shoppingCartService;
    }

    /**
     * Adds the packages that the cart still lacks for a recipe. Sending the same
     * request again adds nothing twice.
     *
     * @param userId   the customer
     * @param recipeId the recipe
     * @param request  the customer's choices and the fingerprint of the
     *                 recommendation that the customer saw
     * @return what was added, what cannot be bought, and the updated cart
     * @throws ResponseStatusException 404 if the recipe is missing or unpublished,
     *         400 if the choices do not fit the recipe, or 409 if the products,
     *         packages or prices to buy changed since the customer saw them
     */
    @Transactional
    public AddMissingResponseDto addMissing(
            int userId, int recipeId, AddMissingRequestDto request)
    {
        // The lock must come before any other read. See RecipeCartService.
        List<CartItem> cartItems = shoppingCartService.lockAndGetItems(userId);

        RecipeCandidate recipe = recipeRepository
                .findPublishedCandidate(recipeId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Recipe not found"
                ));

        RecipeEvaluation evaluation = recipeEvaluator.evaluate(
                recipe,
                cartItems,
                request.servings(),
                IngredientSelection.of(
                        request.confirmedIngredientIds(),
                        request.includedOptionalIngredientIds(),
                        request.includedStapleIngredientIds())
        );

        List<EvaluatedIngredient> toPurchase = evaluation.toPurchase();

        // Checked only when something would be bought. A repeated request
        // finds nothing left to add, and must succeed without adding again.
        if (!toPurchase.isEmpty()
                && !evaluation.fingerprint().equals(request.quoteFingerprint()))
        {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This recommendation has changed. Nothing was added. "
                            + "Please review the updated recommendation"
            );
        }

        // Each product belongs to one ingredient, and each ingredient appears
        // once per recipe, so product IDs cannot repeat here.
        SortedMap<Integer, Integer> additions = new TreeMap<>();
        toPurchase.forEach(item -> additions.put(
                item.purchase().offer().productId(),
                item.purchase().packages()
        ));

        ShoppingCart cart = shoppingCartService.addProducts(
                userId, cartItems, additions);

        return new AddMissingResponseDto(
                recipe.recipeId(),
                recipe.name(),
                evaluation.scale().requestedServings(),
                toPurchase.stream().map(this::toAddedPackage).toList(),
                evaluation.additionalCost(),
                evaluation.notPurchasable().stream()
                        .map(item -> new UnavailableIngredient(
                                item.row().ingredientId(),
                                item.row().name(),
                                item.missingQuantity(),
                                item.row().baseUnit(),
                                item.purchaseStatus()
                        ))
                        .toList(),
                cart
        );
    }

    private AddedPackage toAddedPackage(EvaluatedIngredient item)
    {
        PackagePurchase purchase = item.purchase();

        return new AddedPackage(
                item.row().ingredientId(),
                item.row().name(),
                item.missingQuantity(),
                item.row().baseUnit(),
                purchase.offer().productId(),
                purchase.offer().productName(),
                purchase.offer().packageQuantity(),
                purchase.packages(),
                purchase.offer().price(),
                purchase.lineTotal()
        );
    }
}
