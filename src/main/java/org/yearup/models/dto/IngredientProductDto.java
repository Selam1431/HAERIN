package org.yearup.models.dto;

import java.math.BigDecimal;

// A grocery package. packageQuantity is what one package holds,
// not what the recipe needs.
public record IngredientProductDto(
        int productId,
        String name,
        BigDecimal price,
        BigDecimal packageQuantity,
        String packageUnit,
        boolean inStock,
        String imageUrl
)
{
}
