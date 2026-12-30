package org.yearup.models.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderResponseDto(
        int orderId,
        LocalDateTime date,
        String address,
        String city,
        String state,
        String zip,
        List<OrderItemResponseDto> items,
        BigDecimal subtotal,
        BigDecimal shippingAmount,
        BigDecimal discount,
        BigDecimal total
)
{
    public OrderResponseDto
    {
        items = List.copyOf(items);
    }
}