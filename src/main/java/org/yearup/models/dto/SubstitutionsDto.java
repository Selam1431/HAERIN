package org.yearup.models.dto;

import org.yearup.models.dto.ChefResponseDto.IngredientReference;

import java.util.List;

/**
 * The database has no verified substitutions, so the answer says exactly that
 * and names the ingredients. docs/CHEF.md lists the data that is needed.
 */
public record SubstitutionsDto(
        int recipeId,
        String recipeName,
        Status status,
        List<IngredientReference> withoutVerifiedSubstitution,
        String message
)
{
    public enum Status
    {
        NO_VERIFIED_DATA
    }
}
