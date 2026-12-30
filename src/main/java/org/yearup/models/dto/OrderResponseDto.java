package org.yearup.models.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderResponseDto(
        int orderId,
        LocalDateTime date,
        // The name at checkout, or null if the order is older than that column
        String customerName,
        String address,
        String city,
        String state,
        String zip,
        List<OrderItemResponseDto> items,
        // False when an old order has no saved names, so the items show the
        // products' present names
        boolean productNamesRecorded,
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