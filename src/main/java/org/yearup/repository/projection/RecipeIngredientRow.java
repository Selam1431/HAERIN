package org.yearup.repository.projection;

import java.math.BigDecimal;

// One recipe line joined with its ingredient
public record RecipeIngredientRow(
        int ingredientId,
        String name,
        BigDecimal displayQuantity,
        String displayUnit,
        BigDecimal requiredQuantity,
        String baseUnit,
        String preparation,
        boolean optional,
        boolean staple
)
{
}
