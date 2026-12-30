package org.yearup.models.dto;

import java.util.List;

// Quantities are for the recipe's own number of servings.
public record RecipeIngredientsDto(
        int recipeId,
        String recipeName,
        int servings,
        List<RecipeIngredientDto> ingredients
)
{
    public RecipeIngredientsDto
    {
        ingredients = List.copyOf(ingredients);
    }
}
