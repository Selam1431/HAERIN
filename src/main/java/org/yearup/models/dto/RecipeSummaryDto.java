package org.yearup.models.dto;

public record RecipeSummaryDto(
        int recipeId,
        String slug,
        String name,
        String localName,
        String description,
        int countryId,
        String countryName,
        String cuisineName,
        int servings,
        int totalMinutes,
        String difficulty,
        int spiceLevel
)
{
}
