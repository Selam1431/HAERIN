package org.yearup.repository.projection;

public record RecipeHeader(
        int recipeId,
        String name,
        int servings
)
{
}
