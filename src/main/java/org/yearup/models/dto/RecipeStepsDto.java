package org.yearup.models.dto;

import java.util.List;

public record RecipeStepsDto(
        int recipeId,
        String recipeName,
        List<RecipeStepDto> steps
)
{
    public RecipeStepsDto
    {
        steps = List.copyOf(steps);
    }
}
