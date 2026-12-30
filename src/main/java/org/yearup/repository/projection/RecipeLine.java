package org.yearup.repository.projection;

import java.math.BigDecimal;

// One ingredient row together with its recipe, for loading several recipes
public record RecipeLine(int recipeId, RecipeIngredientRow ingredient)
{
    // Called by the query, which can only pass plain columns
    public RecipeLine(
            int recipeId,
            int ingredientId,
            String name,
            BigDecimal displayQuantity,
            String displayUnit,
            BigDecimal requiredQuantity,
            String baseUnit,
            String preparation,
            boolean optional,
            boolean staple)
    {
        this(recipeId, new RecipeIngredientRow(ingredientId, name,
                displayQuantity, displayUnit, requiredQuantity, baseUnit,
                preparation, optional, staple));
    }
}
