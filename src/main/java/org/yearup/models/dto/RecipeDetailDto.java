package org.yearup.models.dto;

import java.util.List;

// ingredientTags are preference hints only. They never prove that a recipe
// is free from an allergen.
public record RecipeDetailDto(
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
        int totalMinutes,
        String difficulty,
        int spiceLevel,
        CountryReference country,
        List<String> ingredientTags,
        List<MediaAssetDto> media
)
{
    public RecipeDetailDto
    {
        ingredientTags = List.copyOf(ingredientTags);
        media = List.copyOf(media);
    }

    public record CountryReference(
            int countryId,
            String isoCode,
            String name,
            String cuisineName
    )
    {
    }
}
