package org.yearup.models.dto;

import org.yearup.models.RecommendationOutcome;

import java.util.List;

// totalMatches counts all matching recipes, before the limit was applied.
public record RecommendationsDto(
        RecommendationOutcome outcome,
        int totalMatches,
        List<RecipeRecommendationDto> recommendations,
        List<String> notices
)
{
}
