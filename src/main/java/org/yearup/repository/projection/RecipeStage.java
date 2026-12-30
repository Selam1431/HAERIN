package org.yearup.repository.projection;

import org.yearup.models.dto.RecommendationDetailDto.CookingStageDto;

// One cooking stage together with its recipe, for loading several recipes
public record RecipeStage(int recipeId, CookingStageDto stage)
{
    // Called by the query, which can only pass plain columns
    public RecipeStage(int recipeId, int stepId, int stepNumber,
                       String instruction, Integer timerSeconds)
    {
        this(recipeId, new CookingStageDto(
                stepId, stepNumber, instruction, timerSeconds));
    }
}
