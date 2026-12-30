package org.yearup.repository.projection;

import java.math.BigDecimal;

// A product that supplies an ingredient, and how much one package holds
public record ProductOffer(
        int ingredientId,
        int productId,
        String productName,
        BigDecimal price,
        int stock,
        String imageUrl,
        BigDecimal packageQuantity
)
{
}
