package org.yearup.models.dto;

import java.util.List;

// One recipe with its verified cooking stages, in order
public record RecommendationDetailDto(
        RecipeRecommendationDto recommendation,
        List<CookingStageDto> stages,
        List<String> notices
)
{
    // timerSeconds is null when the step has no timer.
    public record CookingStageDto(
            int stepId,
            int stepNumber,
            String instruction,
            Integer timerSeconds
    )
    {
    }
}
