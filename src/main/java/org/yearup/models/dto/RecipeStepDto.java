package org.yearup.models.dto;

// timerSeconds is null when the step has no timer.
public record RecipeStepDto(
        int stepNumber,
        String instruction,
        Integer timerSeconds
)
{
}
