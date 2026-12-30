package org.yearup.service;

import org.junit.jupiter.api.Test;
import org.yearup.models.CoverageStatus;
import org.yearup.models.PurchaseStatus;
import org.yearup.repository.projection.ProductOffer;
import org.yearup.repository.projection.RecipeCandidate;
import org.yearup.repository.projection.RecipeIngredientRow;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

// The calculation without a database. Expected values were worked out by hand.
class RecipeEvaluationTest
{
    private static final IngredientSelection NONE = select(List.of(), List.of(), List.of());

    private static BigDecimal n(String value)
    {
        return new BigDecimal(value);
    }

    private static IngredientSelection select(
            List<Integer> home, List<Integer> optional, List<Integer> staple)
    {
        return IngredientSelection.of(home, optional, staple);
    }

    private static RecipeIngredientRow row(
            int id, String required, boolean optional, boolean staple)
    {
        return new RecipeIngredientRow(id, "I" + id, n(required), "g",
                n(required), "G", null, optional, staple);
    }

    private static RecipeIngredientRow need(int id, String required)
    {
        return row(id, required, false, false);
    }

    private static ProductOffer offer(
            int product, int ingredient, String price, int stock, String size)
    {
        return new ProductOffer(ingredient, product, "P" + product, n(price),
                stock, null, n(size));
    }

    private static RecipeEvaluation evaluate(
            int recipeId, int servings, IngredientSelection selection,
            Map<Integer, Integer> cart, List<ProductOffer> offers,
            RecipeIngredientRow... rows)
    {
        RecipeScale scale = new RecipeScale(servings, 4);
        return new RecipeEvaluation(
                new RecipeCandidate(recipeId, "slug", "Name", null, 4, 45,
                        "EASY", 0, 1, "KR", "South Korea", "Korean"),
                scale, selection,
                Arrays.stream(rows).map(row -> EvaluatedIngredient.of(row,
                        offers.stream().filter(offer -> offer.ingredientId()
                                == row.ingredientId()).toList(),
                        cart, selection, scale)).toList());
    }

    private static void assertNumber(String expected, BigDecimal actual)
    {
        assertEquals(0, n(expected).compareTo(actual),
                "expected " + expected + " but was " + actual);
    }

    // ==========================================
    // COVERAGE AND PURCHASES
    // ==========================================

    @Test
    void partialAmount_shouldBuyOnlyTheShortfall()
    {
        var result = evaluate(1, 4, NONE, Map.of(42, 1),
                List.of(offer(42, 1, "3.49", 80, "950")), need(1, "1500"));
        var item = result.ingredients().getFirst();

        assertEquals(CoverageStatus.PARTIAL, item.coverageStatus());
        assertNumber("950", item.cartQuantity());
        assertNumber("550", item.missingQuantity());
        assertEquals(1, item.purchase().packages());
        assertNumber("3.49", result.additionalCost());
        assertEquals(0, result.matchPercent());
        assertNumber("63.3", result.quantityCoveragePercent());
    }

    @Test
    void severalProducts_shouldBeAddedTogetherForOneIngredient()
    {
        var offers = List.of(offer(1, 1, "3.00", 9, "500"),
                offer(2, 1, "5.00", 9, "1000"));

        // 2 x 500 + 1 x 1000 = 2000
        var covered = evaluate(1, 8, NONE, Map.of(1, 2, 2, 1), offers,
                need(1, "1000"));
        assertEquals(CoverageStatus.IN_CART,
                covered.ingredients().getFirst().coverageStatus());
        assertNumber("2000", covered.ingredients().getFirst().cartQuantity());

        // 1500 of 2000: one 500 g package for 3.00 beats 5.00
        var partial = evaluate(1, 8, NONE, Map.of(1, 1, 2, 1), offers,
                need(1, "1000"));
        assertEquals(1, partial.toPurchase().getFirst().purchase()
                .offer().productId());
        assertNumber("3.00", partial.additionalCost());
    }

    @Test
    void partialCoverage_shouldBeIndependentOfPurchasability()
    {
        // Two in the cart and two in stock: none left to buy
        var result = evaluate(1, 4, NONE, Map.of(1, 2),
                List.of(offer(1, 1, "2.00", 2, "100")), need(1, "300"));
        var item = result.ingredients().getFirst();

        assertEquals(CoverageStatus.PARTIAL, item.coverageStatus());
        assertEquals(PurchaseStatus.INSUFFICIENT_STOCK, item.purchaseStatus());
        assertNull(item.purchase());
        assertFalse(result.missingPurchasable());
        assertFalse(item.cartExceedsStock());
        assertNumber("0", result.additionalCost());
        assertEquals(1, result.notPurchasable().size());
    }

    @Test
    void ingredientWithoutProduct_shouldBeNotSold()
    {
        var item = evaluate(1, 4, NONE, Map.of(), List.of(), need(1, "5"))
                .ingredients().getFirst();

        assertEquals(CoverageStatus.MISSING, item.coverageStatus());
        assertEquals(PurchaseStatus.NOT_SOLD, item.purchaseStatus());
    }

    @Test
    void cartHoldingMoreThanTheStock_shouldBeFlagged()
    {
        var item = evaluate(1, 4, NONE, Map.of(1, 5),
                List.of(offer(1, 1, "2.00", 1, "100")), need(1, "300"))
                .ingredients().getFirst();

        assertEquals(CoverageStatus.IN_CART, item.coverageStatus());
        assertTrue(item.cartExceedsStock());
    }

    // ==========================================
    // OPTIONAL INGREDIENTS, STAPLES AND CONFIRMATIONS
    // ==========================================

    @Test
    void optionalIngredient_shouldCountOnlyWhenChosen()
    {
        var offers = List.of(offer(1, 1, "2.00", 9, "100"),
                offer(2, 2, "4.00", 9, "100"));
        RecipeIngredientRow[] rows =
                {need(1, "100"), row(2, "100", true, false)};

        var ignored = evaluate(1, 4, NONE, Map.of(1, 1), offers, rows);
        assertEquals(100, ignored.matchPercent());
        assertNumber("0", ignored.additionalCost());
        assertEquals(CoverageStatus.MISSING,
                ignored.ingredients().get(1).coverageStatus());

        var chosen = evaluate(1, 4, select(List.of(), List.of(2), List.of()),
                Map.of(1, 1), offers, rows);
        assertEquals(50, chosen.matchPercent());
        assertNumber("4.00", chosen.additionalCost());
    }

    @Test
    void staple_shouldCountOnlyWhenTheCustomerBuysIt()
    {
        var offers = List.of(offer(1, 1, "2.00", 9, "100"),
                offer(47, 47, "1.25", 9, "5"));
        RecipeIngredientRow[] rows =
                {need(1, "100"), row(47, "6", false, true)};

        var unconfirmed = evaluate(1, 4, NONE, Map.of(1, 1), offers, rows);
        assertEquals(CoverageStatus.UNCONFIRMED_STAPLE,
                unconfirmed.ingredients().get(1).coverageStatus());
        assertEquals(1, unconfirmed.requiredCount());
        assertTrue(unconfirmed.toPurchase().isEmpty());

        var confirmed = evaluate(1, 4, select(List.of(47), List.of(), List.of()),
                Map.of(1, 1), offers, rows);
        assertEquals(CoverageStatus.CONFIRMED_BY_CUSTOMER,
                confirmed.ingredients().get(1).coverageStatus());
        assertEquals(1, confirmed.requiredCount());

        var chosen = evaluate(1, 4, select(List.of(), List.of(), List.of(47)),
                Map.of(1, 1), offers, rows);
        assertEquals(2, chosen.requiredCount());
        assertNumber("2.50", chosen.additionalCost());

        var inCart = evaluate(1, 4, NONE, Map.of(1, 1, 47, 1), offers, rows);
        assertEquals(CoverageStatus.PARTIAL,
                inCart.ingredients().get(1).coverageStatus());
        assertEquals(2, inCart.requiredCount());
    }

    @Test
    void fullCart_shouldNotMeanConfirmedAtHome()
    {
        var offers = List.of(offer(1, 1, "2.00", 9, "100"));
        RecipeIngredientRow[] rows =
                {need(1, "100"), row(47, "6", false, true)};

        var inCart = evaluate(1, 4, NONE, Map.of(1, 1), offers, rows);
        assertTrue(inCart.requiredInCart());
        assertFalse(inCart.confirmedAtHome());

        var storeOnly = evaluate(1, 4, select(List.of(1), List.of(), List.of()),
                Map.of(), offers, rows);
        assertEquals(100, storeOnly.matchPercent());
        assertFalse(storeOnly.requiredInCart());
        assertFalse(storeOnly.confirmedAtHome(), "salt is not confirmed");

        assertTrue(evaluate(1, 4, select(List.of(1, 47), List.of(), List.of()),
                Map.of(), offers, rows).confirmedAtHome());
    }

    @Test
    void recipeWithoutRequiredIngredients_shouldHaveNoPercentage()
    {
        var result = evaluate(1, 4, NONE, Map.of(), List.of(),
                row(47, "6", false, true));

        assertNull(result.matchPercent());
        assertNull(result.quantityCoveragePercent());
        assertFalse(result.requiredInCart());
        assertEquals("Bring a taste of South Korea to your table with Name. "
                        + "It needs no store ingredients. Check that you have: I47.",
                RecipeExplanation.of(result).defaultText());
    }

    @Test
    void percentages_shouldNotRoundUpTo100()
    {
        var result = evaluate(1, 4, NONE, Map.of(1, 1),
                List.of(offer(1, 1, "1.00", 9, "9999")), need(1, "10000"));

        assertNumber("99.9", result.quantityCoveragePercent());
    }

    // ==========================================
    // RANKING
    // ==========================================

    @Test
    void ranking_shouldApplyEveryRuleInOrder()
    {
        var offers = List.of(offer(1, 1, "2.00", 99, "100"),
                offer(2, 2, "2.00", 99, "100"), offer(3, 3, "2.00", 99, "100"),
                offer(4, 4, "9.00", 99, "100"));
        var cart = Map.of(1, 1);

        // 50 %, cheap / 50 %, dear / 50 %, partly covered / 33 % / unavailable
        var cheap = evaluate(7, 4, NONE, cart, offers, need(1, "100"), need(2, "100"));
        var sameAsCheap = evaluate(8, 4, NONE, cart, offers, need(1, "100"), need(3, "100"));
        var dear = evaluate(2, 4, NONE, cart, offers, need(1, "100"), need(4, "100"));
        var third = evaluate(1, 4, NONE, cart, offers, need(1, "100"), need(2, "100"), need(3, "100"));
        var unavailable = evaluate(3, 4, NONE, cart, offers, need(1, "100"), need(99, "1"));
        var partly = evaluate(9, 4, NONE, Map.of(1, 1, 4, 1), offers, need(1, "100"), need(4, "200"));

        List<RecipeEvaluation> expected =
                List.of(partly, cheap, sameAsCheap, dear, third, unavailable);
        List<RecipeEvaluation> shuffled = new ArrayList<>(expected);

        for (int seed = 0; seed < 20; seed++)
        {
            Collections.shuffle(shuffled, new Random(seed));
            assertEquals(expected, shuffled.stream()
                    .sorted(RecipeEvaluation.RANKING).toList());
        }
    }

    // ==========================================
    // FINGERPRINT
    // ==========================================

    @Test
    void fingerprint_shouldChangeWithThePurchaseEvenWhenTheTotalDoesNot()
    {
        RecipeIngredientRow[] rows = {need(1, "100"), need(2, "100")};
        var original = evaluate(1, 4, NONE, Map.of(), List.of(
                offer(1, 1, "2.00", 9, "100"), offer(2, 2, "4.00", 9, "100")), rows);
        var swappedPrices = evaluate(1, 4, NONE, Map.of(), List.of(
                offer(1, 1, "4.00", 9, "100"), offer(2, 2, "2.00", 9, "100")), rows);
        var otherProduct = evaluate(1, 4, NONE, Map.of(), List.of(
                offer(5, 1, "2.00", 9, "100"), offer(2, 2, "4.00", 9, "100")), rows);
        var otherPackages = evaluate(1, 4, NONE, Map.of(), List.of(
                offer(1, 1, "1.00", 9, "50"), offer(2, 2, "4.00", 9, "100")), rows);

        for (var changed : List.of(swappedPrices, otherProduct, otherPackages))
        {
            assertNumber("6.00", changed.additionalCost());
            assertNotEquals(original.fingerprint(), changed.fingerprint());
        }
    }

    @Test
    void fingerprint_shouldIgnoreWhatDoesNotAffectThePurchase()
    {
        var before = evaluate(1, 4, NONE, Map.of(),
                List.of(offer(1, 1, "2.00", 9, "100")), need(1, "100"));
        var after = evaluate(1, 4, NONE, Map.of(77, 3),
                List.of(offer(1, 1, "2.0", 8, "100.00")), need(1, "100"));

        assertEquals(before.fingerprint(), after.fingerprint());
        assertTrue(before.fingerprint().matches("[0-9a-f]{64}"));
    }
}
