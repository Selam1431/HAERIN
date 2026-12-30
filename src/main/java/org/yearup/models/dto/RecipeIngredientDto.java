package org.yearup.models.dto;

import java.math.BigDecimal;
import java.util.List;

// displayQuantity is for reading ("3 tbsp"). requiredQuantity is the same
// amount in baseUnit. products is empty when nothing sold here matches.
public record RecipeIngredientDto(
        int ingredientId,
        String name,
        BigDecimal displayQuantity,
        String displayUnit,
        BigDecimal requiredQuantity,
        String baseUnit,
        String preparation,
        boolean optional,
        boolean staple,
        List<IngredientProductDto> products
)
{
    public RecipeIngredientDto
    {
        products = List.copyOf(products);
    }
}
