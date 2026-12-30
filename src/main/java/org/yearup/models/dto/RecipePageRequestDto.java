package org.yearup.models.dto;

import jakarta.validation.constraints.*;

// Paging and sorting parameters shared by the recipe lists
public record RecipePageRequestDto(

        // The upper bound also keeps page * size within the database's range.
        @Min(value = 0, message = "Page must be from 0 to 100000")
        @Max(value = 100_000, message = "Page must be from 0 to 100000")
        Integer page,

        @Min(value = 1, message = "Size must be from 1 to 50")
        @Max(value = 50, message = "Size must be from 1 to 50")
        Integer size,

        // Checked against RecipeSort
        String sort,

        @Pattern(regexp = "asc|desc", message = "Direction must be asc or desc")
        String direction
)
{
    public RecipePageRequestDto
    {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
        sort = sort == null ? "name" : sort;
        direction = direction == null ? "asc" : direction;
    }
}
