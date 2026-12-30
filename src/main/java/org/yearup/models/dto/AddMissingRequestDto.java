package org.yearup.models.dto;

import jakarta.validation.constraints.*;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.util.List;

/**
 * Send the same choices that produced the recommendation, together with its
 * quoteFingerprint. Prices, quantities and totals are never accepted.
 */
public record AddMissingRequestDto(

        @NotNull(message = "Quote fingerprint is required")
        @Pattern(regexp = "[0-9a-f]{64}",
                message = "Quote fingerprint is not valid")
        String quoteFingerprint,

        @Min(value = 1, message = "Servings must be from 1 to 100")
        @Max(value = 100, message = "Servings must be from 1 to 100")
        @JsonDeserialize(using = WholeNumberDeserializer.class)
        Integer servings,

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

        @Size(max = 100, message = "Too many included staples")
        @JsonDeserialize(contentUsing = WholeNumberDeserializer.class)
        List<@NotNull(message = "Ingredient IDs cannot be null")
             @Positive(message = "Ingredient IDs must be greater than zero")
                     Integer> includedStapleIngredientIds
)
{
}
