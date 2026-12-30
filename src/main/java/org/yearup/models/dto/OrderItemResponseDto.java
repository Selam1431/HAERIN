package org.yearup.models.dto;

import java.math.BigDecimal;

public record OrderItemResponseDto(
        int productId,
        String productName,
        BigDecimal salesPrice,
        int quantity,
        BigDecimal discount,
        BigDecimal lineTotal
)
{
}