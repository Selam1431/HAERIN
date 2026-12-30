package org.yearup.repository.projection;

// What a recommendation shows about a published recipe and its country
public record RecipeCandidate(
        int recipeId,
        String slug,
        String name,
        String localName,
        int servings,
        int totalMinutes,
        String difficulty,
        int spiceLevel,
        int countryId,
        String isoCode,
        String countryName,
        String cuisineName
)
{
}
