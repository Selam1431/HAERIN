package org.yearup.models.dto;

import jakarta.validation.constraints.*;
import org.yearup.models.DietaryTag;

import java.util.List;

// Query parameters of GET /cart/recommendations. All are optional.
public record RecommendationFilterDto(

        // Null means each recipe's own number of servings
        @Min(value = 1, message = "Servings must be from 1 to 100")
        @Max(value = 100, message = "Servings must be from 1 to 100")
        Integer servings,

        @Size(max = 15, message = "Too many excluded tags")
        List<@NotNull(message = "Tags cannot be null") DietaryTag> excludeTags,

        // Ingredients the customer says they have. Used for this request only.
        @Size(max = 100, message = "Too many confirmed ingredients")
        List<@NotNull(message = "Ingredient IDs cannot be null")
             @Positive(message = "Ingredient IDs must be greater than zero")
                     Integer> confirmedIngredientIds,

        @Min(value = 1, message = "Limit must be from 1 to 20")
        @Max(value = 20, message = "Limit must be from 1 to 20")
        Integer limit
)
{
    public RecommendationFilterDto
    {
        excludeTags = excludeTags == null ? List.of() : excludeTags;
        confirmedIngredientIds = confirmedIngredientIds == null
                ? List.of()
                : confirmedIngredientIds;
        limit = limit == null ? 6 : limit;
    }
}
