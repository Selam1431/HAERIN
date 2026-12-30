package org.yearup.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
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
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

// Lenient: the shared fixture is not fully used by every rejection test.
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RecipeCartServiceTest
{
    private static final int USER = 3;
    private static final int RECIPE = 1;

    private static final int BEEF = 1;
    private static final int GARLIC = 2;
    private static final int CILANTRO_OPTIONAL = 3;
    private static final int SALT_STAPLE = 4;
    private static final int NORI_NOT_SOLD = 5;

    private static final ShopRecipeRequestDto DEFAULTS = request(null);

    @Mock
    private RecipeRepository recipeRepository;

    @Mock
    private RecipeIngredientRepository recipeIngredientRepository;

    @Mock
    private ProductPackageRepository productPackageRepository;

    @Mock
    private ShoppingCartService shoppingCartService;

    @InjectMocks
    private RecipeCartService recipeCartService;

    private final ShoppingCart updatedCart = new ShoppingCart();

    // ==========================================
    // TEST DATA
    // ==========================================

    @BeforeEach
    void setUp()
    {
        givenRecipe(4,
                row(BEEF, "300", false, false),
                row(GARLIC, "15", false, false),
                row(CILANTRO_OPTIONAL, "25", true, false),
                row(SALT_STAPLE, "3", false, true),
                row(NORI_NOT_SOLD, "2", false, false));
        givenOffers(
                offer(BEEF, 10, "7.99", 50, "500"),
                offer(GARLIC, 20, "1.79", 50, "150"),
                offer(CILANTRO_OPTIONAL, 30, "1.99", 50, "50"));

        when(shoppingCartService.addProducts(anyInt(), any(), any()))
                .thenReturn(updatedCart);
    }

    private static ShopRecipeRequestDto request(Integer servings)
    {
        return new ShopRecipeRequestDto(servings, null, null, null);
    }

    private static RecipeIngredientRow row(
            int id, String required, boolean optional, boolean staple)
    {
        // The display quantity is deliberately wrong for package maths.
        return new RecipeIngredientRow(id, "Ingredient " + id,
                new BigDecimal("9999"), "display", new BigDecimal(required),
                "G", null, optional, staple);
    }

    private static ProductOffer offer(int ingredientId, int productId,
                                      String price, int stock, String quantity)
    {
        return new ProductOffer(ingredientId, productId, "Product " + productId,
                new BigDecimal(price), stock, null, new BigDecimal(quantity));
    }

    private void givenRecipe(int servings, RecipeIngredientRow... rows)
    {
        when(recipeRepository.findPublishedHeader(RECIPE)).thenReturn(
                Optional.of(new RecipeHeader(RECIPE, "Bibimbap", servings)));
        when(recipeIngredientRepository.findRowsByRecipeId(RECIPE))
                .thenReturn(List.of(rows));
    }

    // Behaves like the real query: only offers for the requested ingredients
    private void givenOffers(ProductOffer... offers)
    {
        doAnswer(call -> List.of(offers).stream()
                .filter(offer -> call.<Collection<Integer>>getArgument(0)
                        .contains(offer.ingredientId()))
                .toList())
                .when(productPackageRepository)
                .findOffersByIngredientIds(any());
    }

    private void givenCartContains(int productId, int quantity)
    {
        CartItem item = new CartItem();
        item.setUserId(USER);
        item.setProductId(productId);
        item.setQuantity(quantity);

        when(shoppingCartService.lockAndGetItems(USER))
                .thenReturn(List.of(item));
    }

    private RecipeCartResponseDto add(ShopRecipeRequestDto request)
    {
        return recipeCartService.addRecipeToCart(USER, RECIPE, request);
    }

    private void assertRejected(
            HttpStatus status, String message, ShopRecipeRequestDto request)
    {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> add(request));

        assertEquals(status, exception.getStatusCode());
        assertEquals(message, exception.getReason());
        verify(shoppingCartService, never()).addProducts(anyInt(), any(), any());
    }

    private List<Integer> ids(List<SkippedIngredient> ingredients)
    {
        return ingredients.stream()
                .map(SkippedIngredient::ingredientId).toList();
    }

    // ==========================================
    // OUTCOMES
    // ==========================================

    @Test
    void addRecipe_shouldGiveEveryIngredientOneOutcome()
    {
        RecipeCartResponseDto actual = add(DEFAULTS);

        assertEquals(List.of(
                new AddedItem(BEEF, "Ingredient 1", new BigDecimal("300.00"),
                        "G", 10, "Product 10", new BigDecimal("500"), 1,
                        new BigDecimal("7.99"), new BigDecimal("7.99")),
                new AddedItem(GARLIC, "Ingredient 2", new BigDecimal("15.00"),
                        "G", 20, "Product 20", new BigDecimal("150"), 1,
                        new BigDecimal("1.79"), new BigDecimal("1.79"))),
                actual.addedItems());
        assertEquals(new BigDecimal("9.78"), actual.addedSubtotal());
        assertEquals(4, actual.originalServings());
        assertEquals(4, actual.requestedServings());
        assertTrue(actual.excluded().isEmpty());
        assertEquals(List.of(CILANTRO_OPTIONAL),
                ids(actual.optionalNotIncluded()));
        assertEquals(List.of(SALT_STAPLE), ids(actual.unconfirmedStaples()));
        assertEquals(List.of(NORI_NOT_SOLD), ids(actual.unavailable()));
        assertSame(updatedCart, actual.cart());

        verify(shoppingCartService).addProducts(eq(USER), any(),
                eq(new TreeMap<>(Map.of(10, 1, 20, 1))));
    }

    @Test
    void addRecipe_shouldLockCartBeforeAnyOtherRead()
    {
        add(DEFAULTS);

        InOrder order = inOrder(shoppingCartService, recipeRepository,
                recipeIngredientRepository, productPackageRepository);
        order.verify(shoppingCartService).lockAndGetItems(USER);
        order.verify(recipeRepository).findPublishedHeader(RECIPE);
        order.verify(recipeIngredientRepository).findRowsByRecipeId(RECIPE);
        order.verify(productPackageRepository, times(1))
                .findOffersByIngredientIds(any());
        order.verify(shoppingCartService, times(1))
                .addProducts(anyInt(), any(), any());
    }

    @Test
    void addRecipe_shouldReturn404_whenRecipeIsNotPublished()
    {
        when(recipeRepository.findPublishedHeader(RECIPE))
                .thenReturn(Optional.empty());

        assertRejected(HttpStatus.NOT_FOUND, "Recipe not found", DEFAULTS);
        verifyNoInteractions(recipeIngredientRepository);
    }

    // ==========================================
    // PACKAGE CALCULATION
    // ==========================================

    @ParameterizedTest(name = "{0} for {1}, cooking {2}, {3} per package = {4}")
    @CsvSource({
            // required, original, requested, package size, packages
            "300,    4,   4,  500,  1",
            "300,    4,   6,  500,  1",
            "300,    4,   7,  500,  2",
            "1500,   4,   4,  950,  2",
            "300,    4,   1,  500,  1",
            "500,    3,   3,  500,  1",
            // Exactly one package: rounding 500 / 3 first would give two.
            "500,    3,   6,  1000, 1",
            "100,    3,   9,  300,  1",
            "0.01,   100, 1,  5000, 1",
            "18.75,  3,   100, 500, 2"
    })
    void addRecipe_shouldRoundPackagesUpOnlyOnce(
            String required, int original, int requested,
            String packageSize, int expected)
    {
        givenRecipe(original, row(BEEF, required, false, false));
        givenOffers(offer(BEEF, 10, "2.50", 1000, packageSize));

        AddedItem item = add(request(requested)).addedItems().getFirst();

        assertEquals(expected, item.packagesAdded());
        assertEquals(new BigDecimal("2.50").multiply(
                BigDecimal.valueOf(expected)), item.lineTotal());
    }

    @Test
    void addRecipe_shouldReportScaledRecipeQuantitySeparately()
    {
        AddedItem beef = add(request(6)).addedItems().getFirst();

        assertEquals(new BigDecimal("450.00"), beef.requiredQuantity());
        assertEquals(new BigDecimal("500"), beef.packageQuantity());
    }

    @Test
    void addRecipe_shouldRejectInsteadOfOverflowing()
    {
        // Needs about 10^12 packages, far beyond the range of an int.
        givenRecipe(1, row(BEEF, "99999999.99", false, false));
        givenOffers(offer(BEEF, 10, "1.00", Integer.MAX_VALUE, "0.01"));

        assertRejected(HttpStatus.CONFLICT, "Insufficient stock for: "
                        + "Ingredient 1. Nothing was added to the cart",
                request(100));
    }

    // ==========================================
    // INGREDIENT SELECTION
    // ==========================================

    @Test
    void addRecipe_shouldLeaveOutExcludedIngredients()
    {
        RecipeCartResponseDto actual = add(new ShopRecipeRequestDto(
                null, List.of(GARLIC, SALT_STAPLE, GARLIC), null, null));

        // Excluding a staple confirms that the customer has it.
        assertEquals(List.of(GARLIC, SALT_STAPLE), ids(actual.excluded()));
        assertTrue(actual.unconfirmedStaples().isEmpty());
        assertEquals(new BigDecimal("7.99"), actual.addedSubtotal());
    }

    @Test
    void addRecipe_shouldAddOptionalIngredientOnce_whenIncludedTwice()
    {
        RecipeCartResponseDto actual = add(new ShopRecipeRequestDto(null, null,
                List.of(CILANTRO_OPTIONAL, CILANTRO_OPTIONAL), null));

        assertTrue(actual.optionalNotIncluded().isEmpty());
        assertEquals(new BigDecimal("11.77"), actual.addedSubtotal());
        verify(shoppingCartService).addProducts(eq(USER), any(),
                eq(new TreeMap<>(Map.of(10, 1, 20, 1, 30, 1))));
    }

    @Test
    void addRecipe_shouldRejectIngredientsFromOtherRecipes()
    {
        assertRejected(HttpStatus.BAD_REQUEST,
                "Ingredients not in this recipe: 98, 99",
                new ShopRecipeRequestDto(null, List.of(99, BEEF),
                        List.of(98), null));
    }

    @Test
    void addRecipe_shouldRejectContradictorySelection()
    {
        assertRejected(HttpStatus.BAD_REQUEST,
                "Ingredients cannot be both excluded and included: 3",
                new ShopRecipeRequestDto(null, List.of(CILANTRO_OPTIONAL),
                        List.of(CILANTRO_OPTIONAL), null));
    }

    @Test
    void addRecipe_shouldRejectNonOptionalIngredientInOptionalList()
    {
        assertRejected(HttpStatus.BAD_REQUEST,
                "Ingredients that are not optional: 1",
                new ShopRecipeRequestDto(null, null, List.of(BEEF), null));
    }

    @Test
    void addRecipe_shouldRejectSelectionWithNothingToPurchase()
    {
        assertRejected(HttpStatus.BAD_REQUEST,
                "This selection contains nothing to purchase",
                new ShopRecipeRequestDto(null, List.of(BEEF, GARLIC), null, null));
    }

    // ==========================================
    // PRODUCT SELECTION AND INVENTORY
    // ==========================================

    @Test
    void addRecipe_shouldChooseLowestTotalCostNotLowestUnitPrice()
    {
        givenRecipe(4, row(BEEF, "1000", false, false));
        // 2 x 3.00 = 6.00 against 1 x 5.00 = 5.00
        givenOffers(offer(BEEF, 10, "3.00", 50, "500"),
                offer(BEEF, 11, "5.00", 50, "1000"));

        assertEquals(11, add(DEFAULTS).addedItems().getFirst().productId());
    }

    @Test
    void addRecipe_shouldBreakCostTiesByLowestProductId()
    {
        givenRecipe(4, row(BEEF, "1000", false, false));
        givenOffers(offer(BEEF, 12, "5.00", 50, "1000"),
                offer(BEEF, 11, "5.0", 50, "1000"));

        assertEquals(11, add(DEFAULTS).addedItems().getFirst().productId());
    }

    @Test
    void addRecipe_shouldSkipCheaperProduct_whenCartUsesItsStock()
    {
        givenRecipe(4, row(BEEF, "1000", false, false));
        givenOffers(offer(BEEF, 11, "5.00", 3, "1000"),
                offer(BEEF, 12, "6.00", 3, "1000"));
        givenCartContains(11, 3);

        assertEquals(12, add(DEFAULTS).addedItems().getFirst().productId());
    }

    @Test
    void addRecipe_shouldAllowTheLastPackageInStock()
    {
        givenRecipe(4, row(BEEF, "300", false, false));
        givenOffers(offer(BEEF, 10, "7.99", 3, "500"));
        givenCartContains(10, 2);

        assertEquals(1, add(DEFAULTS).addedItems().getFirst().packagesAdded());
    }

    @Test
    void addRecipe_shouldReportEveryShortageAndAddNothing()
    {
        givenOffers(offer(BEEF, 10, "7.99", 0, "500"),
                offer(GARLIC, 20, "1.79", 1, "150"));
        givenCartContains(20, 1);

        assertRejected(HttpStatus.CONFLICT, "Insufficient stock for: "
                + "Ingredient 1, Ingredient 2. Nothing was added to the cart",
                DEFAULTS);
    }

    // ==========================================
    // PANTRY STAPLES
    // ==========================================

    private static final int SALT_PRODUCT = 40;

    private static ShopRecipeRequestDto buyStaples(
            Integer servings, Integer... ids)
    {
        return new ShopRecipeRequestDto(servings, null, null, List.of(ids));
    }

    private void givenSaltIsSold(int stock)
    {
        givenRecipe(4, row(BEEF, "300", false, false),
                row(SALT_STAPLE, "3", false, true));
        givenOffers(offer(BEEF, 10, "7.99", 50, "500"),
                offer(SALT_STAPLE, SALT_PRODUCT, "1.25", stock, "5"));
    }

    @Test
    void staple_shouldStayUnconfirmed_whenSoldButNotSelected()
    {
        givenSaltIsSold(50);

        RecipeCartResponseDto actual = add(DEFAULTS);

        assertEquals(List.of(SALT_STAPLE), ids(actual.unconfirmedStaples()));
        verify(shoppingCartService).addProducts(eq(USER), any(),
                eq(new TreeMap<>(Map.of(10, 1))));
    }

    @Test
    void staple_shouldBeAddedWithPackageRounding_whenSelected()
    {
        givenSaltIsSold(50);

        // 3 g for 4 servings is 6 g for 8, so two 5 g packages. The repeated
        // ID counts once.
        RecipeCartResponseDto actual =
                add(buyStaples(8, SALT_STAPLE, SALT_STAPLE));

        AddedItem salt = actual.addedItems().getLast();
        assertEquals(SALT_PRODUCT, salt.productId());
        assertEquals(2, salt.packagesAdded());
        assertEquals(new BigDecimal("2.50"), salt.lineTotal());
        assertTrue(actual.unconfirmedStaples().isEmpty());
    }

    @Test
    void staple_shouldBeEnoughToPurchaseOnItsOwn()
    {
        givenSaltIsSold(50);

        RecipeCartResponseDto actual = add(new ShopRecipeRequestDto(
                null, List.of(BEEF), null, List.of(SALT_STAPLE)));

        assertEquals(new BigDecimal("1.25"), actual.addedSubtotal());
    }

    @Test
    void staple_shouldRejectWholeRequest_whenStockIsUsedByCart()
    {
        givenSaltIsSold(2);
        givenCartContains(SALT_PRODUCT, 2);

        assertRejected(HttpStatus.CONFLICT, "Insufficient stock for: "
                        + "Ingredient 4. Nothing was added to the cart",
                buyStaples(null, SALT_STAPLE));
    }

    @Test
    void staple_shouldBeUnavailable_whenSelectedButNotSold()
    {
        // The default fixture has no product for salt.
        RecipeCartResponseDto actual = add(buyStaples(null, SALT_STAPLE));

        assertEquals(List.of(SALT_STAPLE, NORI_NOT_SOLD),
                ids(actual.unavailable()));
        assertTrue(actual.unconfirmedStaples().isEmpty());
    }

    @Test
    void optionalStaple_shouldFollowTheCustomersChoice()
    {
        givenRecipe(4, row(BEEF, "300", false, false),
                row(SALT_STAPLE, "3", true, true));
        givenOffers(offer(BEEF, 10, "7.99", 50, "500"),
                offer(SALT_STAPLE, SALT_PRODUCT, "1.25", 50, "5"));

        assertEquals(List.of(SALT_STAPLE),
                ids(add(DEFAULTS).optionalNotIncluded()));
        // Wanted in the recipe, but the customer may already have it
        assertEquals(List.of(SALT_STAPLE), ids(add(new ShopRecipeRequestDto(
                null, null, List.of(SALT_STAPLE), null))
                .unconfirmedStaples()));
        assertEquals(SALT_PRODUCT, add(buyStaples(null, SALT_STAPLE))
                .addedItems().getLast().productId());
    }

    @Test
    void staple_shouldRejectInvalidSelections()
    {
        assertRejected(HttpStatus.BAD_REQUEST,
                "Ingredients that are not staples: 1",
                buyStaples(null, BEEF));
        assertRejected(HttpStatus.BAD_REQUEST,
                "Ingredients not in this recipe: 99",
                buyStaples(null, 99));
        assertRejected(HttpStatus.BAD_REQUEST,
                "Ingredients cannot be both excluded and included: 4",
                new ShopRecipeRequestDto(null, List.of(SALT_STAPLE), null,
                        List.of(SALT_STAPLE)));
    }
}
