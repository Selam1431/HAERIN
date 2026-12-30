package org.yearup.models.dto;

import jakarta.validation.constraints.*;
import org.yearup.models.DietaryTag;
import org.yearup.models.Difficulty;

import java.util.List;

// Query parameters of GET /recipes. All are optional.
public record RecipeFilterDto(

        @Size(max = 100, message = "Search cannot exceed 100 characters")
        String search,

        @Positive(message = "Country ID must be greater than zero")
        Integer countryId,

        @Size(max = 100, message = "Cuisine cannot exceed 100 characters")
        String cuisine,

        Difficulty difficulty,

        @Min(value = 0, message = "Maximum spice level must be from 0 to 5")
        @Max(value = 5, message = "Maximum spice level must be from 0 to 5")
        Integer maxSpiceLevel,

        @PositiveOrZero(message = "Maximum total minutes cannot be negative")
        Integer maxTotalMinutes,

        @Size(max = 15, message = "Too many excluded tags")
        List<DietaryTag> excludeTags
)
{
    public RecipeFilterDto withCountryId(int newCountryId)
    {
        return new RecipeFilterDto(search, newCountryId, cuisine, difficulty,
                maxSpiceLevel, maxTotalMinutes, excludeTags);
    }
}
