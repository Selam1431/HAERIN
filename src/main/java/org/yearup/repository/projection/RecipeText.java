package org.yearup.repository.projection;

// The facts about a published recipe that the text search uses
public record RecipeText(
        int recipeId,
        String name,
        String localName,
        String description,
        String countryName,
        String cuisineName,
        String difficulty,
        int spiceLevel,
        int totalMinutes
)
{
}
