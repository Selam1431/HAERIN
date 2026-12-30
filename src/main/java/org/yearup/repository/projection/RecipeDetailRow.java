package org.yearup.repository.projection;

// One published recipe joined with its country
public record RecipeDetailRow(
        int recipeId,
        String slug,
        String name,
        String localName,
        String description,
        String story,
        int servings,
        int prepMinutes,
        int cookMinutes,
        int restMinutes,
        String difficulty,
        int spiceLevel,
        int countryId,
        String isoCode,
        String countryName,
        String cuisineName
)
{
}
