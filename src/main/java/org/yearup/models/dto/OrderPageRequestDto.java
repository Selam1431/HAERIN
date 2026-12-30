package org.yearup.models.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

// Paging parameters of the order history, with the same limits as the recipes
public record OrderPageRequestDto(

        // The upper bound also keeps page * size within the database's range.
        @Min(value = 0, message = "Page must be from 0 to 100000")
        @Max(value = 100_000, message = "Page must be from 0 to 100000")
        Integer page,

        @Min(value = 1, message = "Size must be from 1 to 50")
        @Max(value = 50, message = "Size must be from 1 to 50")
        Integer size
)
{
    public OrderPageRequestDto
    {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
    }
}
