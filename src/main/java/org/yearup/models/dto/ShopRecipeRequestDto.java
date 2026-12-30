package org.yearup.models.dto;

import jakarta.validation.constraints.*;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.util.List;

// Every field is optional. Prices, stock and totals are never accepted.
public record ShopRecipeRequestDto(

        // Null means the recipe's own number of servings
        @Min(value = 1, message = "Servings must be from 1 to 100")
        @Max(value = 100, message = "Servings must be from 1 to 100")
        @JsonDeserialize(using = WholeNumberDeserializer.class)
        Integer servings,

        // Ingredients the customer already has, including pantry staples
        @Size(max = 100, message = "Too many excluded ingredients")
        @JsonDeserialize(contentUsing = WholeNumberDeserializer.class)
        List<@NotNull(message = "Ingredient IDs cannot be null")
             @Positive(message = "Ingredient IDs must be greater than zero")
                     Integer> excludedIngredientIds,

        // Optional ingredients are left out unless listed here
        @Size(max = 100, message = "Too many optional ingredients")
        @JsonDeserialize(contentUsing = WholeNumberDeserializer.class)
        List<@NotNull(message = "Ingredient IDs cannot be null")
             @Positive(message = "Ingredient IDs must be greater than zero")
                     Integer> includedOptionalIngredientIds,

        // Staples the customer wants to buy. Other staples stay unconfirmed.
        @Size(max = 100, message = "Too many included staples")
        @JsonDeserialize(contentUsing = WholeNumberDeserializer.class)
        List<@NotNull(message = "Ingredient IDs cannot be null")
             @Positive(message = "Ingredient IDs must be greater than zero")
                     Integer> includedStapleIngredientIds
)
{
}
