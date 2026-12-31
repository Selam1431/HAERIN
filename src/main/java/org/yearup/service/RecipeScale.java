package org.yearup.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Exact quantity arithmetic for a recipe at a chosen number of servings.
 * Comparisons multiply both sides instead of dividing, because rounding an
 * intermediate "per serving" amount could add a whole package.
 */
record RecipeScale(int requestedServings, int originalServings)
{
    /**
     * Creates the scale for a recipe.
     *
     * @param requestedServings the servings to cook, or {@code null} for the
     *                          recipe's own number
     * @param originalServings  the servings that the recipe was written for
     * @return the scale
     */
    static RecipeScale of(Integer requestedServings, int originalServings)
    {
        return new RecipeScale(
                requestedServings == null
                        ? originalServings
                        : requestedServings,
                originalServings
        );
    }

    /**
     * Tells whether the customer already has enough of an ingredient.
     *
     * @param requiredQuantity the amount for the recipe's original servings
     * @param available        the amount the customer has
     * @return {@code true} if nothing is missing at the requested servings
     */
    boolean isCovered(BigDecimal requiredQuantity, BigDecimal available)
    {
        return shortfallTimesOriginal(requiredQuantity, available).signum() == 0;
    }

    /**
     * Calculates the whole packages needed for what is still missing. Always
     * rounded up, because a shop does not sell part of a package.
     *
     * @param requiredQuantity the amount for the recipe's original servings
     * @param available        the amount the customer has
     * @param packageQuantity  the amount in one package
     * @return the number of packages; 0 if nothing is missing
     */
    BigDecimal packagesNeeded(
            BigDecimal requiredQuantity,
            BigDecimal available,
            BigDecimal packageQuantity)
    {
        return shortfallTimesOriginal(requiredQuantity, available).divide(
                packageQuantity.multiply(original()),
                0,
                RoundingMode.CEILING
        );
    }

    // The covered share from 0 to 1. Rounded down at the 20th decimal, so
    // that an amount that is almost enough never becomes exactly 1.
    BigDecimal coverage(BigDecimal requiredQuantity, BigDecimal available)
    {
        if (isCovered(requiredQuantity, available))
        {
            return BigDecimal.ONE;
        }

        return available.multiply(original()).divide(
                requiredQuantity.multiply(requested()),
                20,
                RoundingMode.DOWN
        );
    }

    // For display only
    BigDecimal quantity(BigDecimal requiredQuantity)
    {
        return requiredQuantity.multiply(requested())
                .divide(original(), 2, RoundingMode.HALF_UP);
    }

    // For display only. Rounded up, so a real shortfall never shows as zero.
    BigDecimal missingQuantity(
            BigDecimal requiredQuantity, BigDecimal available)
    {
        return shortfallTimesOriginal(requiredQuantity, available)
                .divide(original(), 2, RoundingMode.CEILING);
    }

    private BigDecimal shortfallTimesOriginal(
            BigDecimal requiredQuantity, BigDecimal available)
    {
        return requiredQuantity.multiply(requested())
                .subtract(available.multiply(original()))
                .max(BigDecimal.ZERO);
    }

    private BigDecimal requested()
    {
        return BigDecimal.valueOf(requestedServings);
    }

    private BigDecimal original()
    {
        return BigDecimal.valueOf(originalServings);
    }
}
