package org.yearup.models.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.yearup.models.DietaryTag;
import org.yearup.models.Diet;
import org.yearup.models.Difficulty;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.math.BigDecimal;
import java.util.List;

/**
 * Everything the chef knows about a request. The client keeps it and sends it
 * back to refine a search, so the server stores no conversation. It is checked
 * like any other input and holds no customer data.
 */
public record ChefCriteriaDto(
        @Size(max = 20, message = "Too many countries")
        @JsonDeserialize(contentUsing = WholeNumberDeserializer.class)
        List<@NotNull(message = "IDs cannot be null")
             @Positive(message = "IDs must be greater than zero")
                     Integer> countryIds,

        @Size(max = 20, message = "Too many countries")
        @JsonDeserialize(contentUsing = WholeNumberDeserializer.class)
        List<@NotNull(message = "IDs cannot be null")
             @Positive(message = "IDs must be greater than zero")
                     Integer> excludedCountryIds,

        @DecimalMin(value = "0.01", message = "Budget must be from 0.01 to 10000")
        @DecimalMax(value = "10000", message = "Budget must be from 0.01 to 10000")
        @Digits(integer = 5, fraction = 2,
                message = "Budget can have two decimal places")
        BigDecimal maxBudget,

        @Min(value = 1, message = "Minutes must be from 1 to 1440")
        @Max(value = 1440, message = "Minutes must be from 1 to 1440")
        @JsonDeserialize(using = WholeNumberDeserializer.class)
        Integer maxTotalMinutes,

        @Min(value = 1, message = "Servings must be from 1 to 100")
        @Max(value = 100, message = "Servings must be from 1 to 100")
        @JsonDeserialize(using = WholeNumberDeserializer.class)
        Integer servings,

        @Size(max = 20, message = "Too many ingredients")
        List<@NotNull(message = "Ingredients cannot be null")
             @Valid IngredientGroup> includedIngredients,

        @Size(max = 100, message = "Too many excluded ingredients")
        @JsonDeserialize(contentUsing = WholeNumberDeserializer.class)
        List<@NotNull(message = "IDs cannot be null")
             @Positive(message = "IDs must be greater than zero")
                     Integer> excludedIngredientIds,

        @Size(max = 15, message = "Too many excluded tags")
        List<@NotNull(message = "Tags cannot be null") DietaryTag> excludedTags,

        @Size(max = 3, message = "Too many diets")
        List<@NotNull(message = "Diets cannot be null") Diet> diets,

        @Min(value = 0, message = "Spice levels must be from 0 to 5")
        @Max(value = 5, message = "Spice levels must be from 0 to 5")
        @JsonDeserialize(using = WholeNumberDeserializer.class)
        Integer minSpiceLevel,

        @Min(value = 0, message = "Spice levels must be from 0 to 5")
        @Max(value = 5, message = "Spice levels must be from 0 to 5")
        @JsonDeserialize(using = WholeNumberDeserializer.class)
        Integer maxSpiceLevel,

        @Size(max = 3, message = "Too many difficulties")
        List<@NotNull(message = "Difficulties cannot be null")
                Difficulty> difficulties,

        boolean useCart,

        // Ingredients the customer says they have, chosen by ID only
        @Size(max = 100, message = "Too many confirmed ingredients")
        @JsonDeserialize(contentUsing = WholeNumberDeserializer.class)
        List<@NotNull(message = "IDs cannot be null")
             @Positive(message = "IDs must be greater than zero")
                     Integer> confirmedIngredientIds,

        // What is left of the message, for the text search
        @Size(max = 300, message = "The search text is too long")
        String searchText
)
{
    // One wish, such as "noodles". Any of these ingredients satisfies it.
    public record IngredientGroup(
            @NotEmpty(message = "An ingredient group cannot be empty")
            @Size(max = 50, message = "Too many ingredients in a group")
            @JsonDeserialize(contentUsing = WholeNumberDeserializer.class)
            List<@NotNull(message = "IDs cannot be null")
                 @Positive(message = "IDs must be greater than zero")
                         Integer> anyOf
    )
    {
        @JsonAnySetter
        void rejectUnknownField(String name, Object value)
        {
            throw new IllegalArgumentException("Unknown field");
        }
    }

    public static final ChefCriteriaDto EMPTY = new ChefCriteriaDto(
            null, null, null, null, null, null, null, null, null, null, null,
            null, false, null, null);

    public ChefCriteriaDto
    {
        countryIds = orEmpty(countryIds);
        excludedCountryIds = orEmpty(excludedCountryIds);
        includedIngredients = orEmpty(includedIngredients);
        excludedIngredientIds = orEmpty(excludedIngredientIds);
        excludedTags = orEmpty(excludedTags);
        diets = orEmpty(diets);
        difficulties = orEmpty(difficulties);
        confirmedIngredientIds = orEmpty(confirmedIngredientIds);
        searchText = searchText == null || searchText.isBlank()
                ? null
                : searchText.strip();
    }

    // A misspelled restriction must fail instead of being ignored.
    @JsonAnySetter
    void rejectUnknownField(String name, Object value)
    {
        throw new IllegalArgumentException("Unknown field");
    }

    private static <T> List<T> orEmpty(List<T> list)
    {
        return list == null ? List.of() : list;
    }
}
