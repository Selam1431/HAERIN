package org.yearup.models.dto;

import org.yearup.models.CoverageStatus;
import org.yearup.models.PurchaseStatus;

import java.math.BigDecimal;
import java.util.List;

/**
 * One recipe compared with the customer's cart. rank is null when a single
 * recipe was requested. summary is fixed wording built from verified data.
 */
public record RecipeRecommendationDto(
        Integer rank,
        RecipeReference recipe,
        CountryReference country,
        int servings,
        Match match,
        Readiness readiness,
        BigDecimal additionalCost,
        String quoteFingerprint,
        List<IngredientMatch> ingredients,
        String summary
)
{
    public record RecipeReference(
            int recipeId,
            String slug,
            String name,
            String localName,
            int originalServings,
            int totalMinutes,
            String difficulty,
            int spiceLevel,
            VisualDto visual
    )
    {
    }

    public record CountryReference(
            int countryId,
            String isoCode,
            String name,
            String cuisineName,
            VisualDto visual
    )
    {
    }

    // percent counts fully covered ingredients. quantityCoveragePercent also
    // counts partial amounts. Both are null when nothing is required.
    public record Match(
            int coveredIngredients,
            int requiredIngredients,
            Integer percent,
            BigDecimal quantityCoveragePercent
    )
    {
    }

    // Three separate facts. Only confirmedAtHome says anything about the
    // customer's kitchen.
    public record Readiness(
            boolean requiredInCart,
            boolean missingPurchasable,
            boolean confirmedAtHome
    )
    {
    }

    // required is false for optional ingredients and staples the customer has
    // not chosen. They do not affect the match or the additional cost.
    public record IngredientMatch(
            int ingredientId,
            String name,
            String preparation,
            boolean optional,
            boolean staple,
            boolean required,
            CoverageStatus coverageStatus,
            String unit,
            BigDecimal requiredQuantity,
            BigDecimal cartQuantity,
            BigDecimal missingQuantity,
            PurchaseStatus purchaseStatus,
            PurchaseOption purchase,
            boolean cartExceedsStock,
            VisualDto visual
    )
    {
    }

    // The suggested purchase for the missing amount
    public record PurchaseOption(
            int productId,
            String productName,
            BigDecimal packageQuantity,
            int packages,
            BigDecimal unitPrice,
            BigDecimal lineTotal,
            VisualDto visual
    )
    {
    }
}
