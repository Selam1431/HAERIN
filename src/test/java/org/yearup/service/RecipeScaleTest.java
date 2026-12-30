package org.yearup.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.yearup.repository.projection.ProductOffer;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

// Expected values were calculated by hand.
class RecipeScaleTest
{
    private static BigDecimal n(String value)
    {
        return new BigDecimal(value);
    }

    @ParameterizedTest
    @CsvSource({
            // required, available, package, servings, original, packages, missing
            "1500, 0,    950, 4, 4, 2, 1500.00",
            "1500, 950,  950, 4, 4, 1, 550.00",
            "1500, 1500, 950, 4, 4, 0, 0.00",
            "1500, 1900, 950, 4, 4, 0, 0.00",
            "12,   12,   12,  8, 4, 1, 12.00",
            // 100 / 3 servings: rounding 33.33 up first would need 2 packages
            "100,  0,    100, 3, 3, 1, 100.00",
            "100,  0,    50,  2, 3, 2, 66.67",
            // Short by a third of a hundredth of a gram, and still missing
            "10,   3.33, 1,   1, 3, 1, 0.01"
    })
    void packagesAndMissingQuantity_shouldBeExact(
            String required, String available, String packageQuantity,
            int servings, int original, String packages, String missing)
    {
        RecipeScale scale = new RecipeScale(servings, original);

        assertEquals(0, n(packages).compareTo(scale.packagesNeeded(
                n(required), n(available), n(packageQuantity))));
        assertEquals(n(missing),
                scale.missingQuantity(n(required), n(available)));
        assertEquals(packages.equals("0"),
                scale.isCovered(n(required), n(available)));
    }

    @Test
    void coverage_shouldNeverRoundUpToFull()
    {
        RecipeScale scale = new RecipeScale(1, 1);

        assertEquals(BigDecimal.ONE, scale.coverage(n("5"), n("9")));
        assertEquals(0, n("0.5").compareTo(scale.coverage(n("5"), n("2.5"))));
        assertEquals(0, BigDecimal.ZERO.compareTo(
                scale.coverage(n("5"), BigDecimal.ZERO)));
        assertTrue(scale.coverage(n("9999999.99"), n("9999999.98"))
                .compareTo(BigDecimal.ONE) < 0);
    }

    private ProductOffer offer(int id, String price, int stock, String size)
    {
        return new ProductOffer(1, id, "P" + id, n(price), stock, null, n(size));
    }

    private Integer cheapestId(Map<Integer, Integer> cart, ProductOffer... offers)
    {
        return PackagePurchase.cheapest(List.of(offers), cart,
                        new RecipeScale(4, 4), n("1000"), BigDecimal.ZERO)
                .map(purchase -> purchase.offer().productId()).orElse(null);
    }

    @Test
    void cheapest_shouldCompareTotalsThenProductIds()
    {
        // 2 x 3.00 = 6.00 against 1 x 5.00
        assertEquals(3, cheapestId(Map.of(), offer(1, "3.00", 9, "500"),
                offer(4, "5.00", 9, "1000"), offer(3, "5.00", 9, "1000")));
    }

    @Test
    void cheapest_shouldSubtractTheCartFromTheStock()
    {
        ProductOffer cheap = offer(1, "1.00", 3, "500");
        ProductOffer dear = offer(2, "9.00", 1, "1000");

        assertEquals(1, cheapestId(Map.of(1, 1), cheap, dear));
        assertEquals(2, cheapestId(Map.of(1, 2), cheap, dear));
        assertNull(cheapestId(Map.of(1, 2, 2, 5), cheap, dear));
        assertNull(cheapestId(Map.of()));
    }
}
