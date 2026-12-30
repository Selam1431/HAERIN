package org.yearup.models.dto;

import jakarta.validation.constraints.*;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.util.List;

// The customer's choices for one recipe. Used as query parameters and as JSON.
public record RecipeSelectionDto(

        // Null means the recipe's own number of servings
        @Min(value = 1, message = "Servings must be from 1 to 100")
        @Max(value = 100, message = "Servings must be from 1 to 100")
        @JsonDeserialize(using = WholeNumberDeserializer.class)
        Integer servings,

        // Ingredients the customer says they have. Used for this request only.
        @Size(max = 100, message = "Too many confirmed ingredients")
        @JsonDeserialize(contentUsing = WholeNumberDeserializer.class)
        List<@NotNull(message = "Ingredient IDs cannot be null")
             @Positive(message = "Ingredient IDs must be greater than zero")
                     Integer> confirmedIngredientIds,

        @Size(max = 100, message = "Too many optional ingredients")
        @JsonDeserialize(contentUsing = WholeNumberDeserializer.class)
        List<@NotNull(message = "Ingredient IDs cannot be null")
             @Positive(message = "Ingredient IDs must be greater than zero")
                     Integer> includedOptionalIngredientIds,

        // Staples the customer wants to buy
        @Size(max = 100, message = "Too many included staples")
        @JsonDeserialize(contentUsing = WholeNumberDeserializer.class)
        List<@NotNull(message = "Ingredient IDs cannot be null")
             @Positive(message = "Ingredient IDs must be greater than zero")
                     Integer> includedStapleIngredientIds
)
{
    public static final RecipeSelectionDto DEFAULTS =
            new RecipeSelectionDto(null, null, null, null);
}
