package org.yearup.models.dto;

import org.yearup.models.AiFallbackReason;
import org.yearup.models.ExplanationSource;

// fallbackReason is null when the source is AI_SELECTED.
public record ExplanationDto(
        int recipeId,
        String text,
        ExplanationSource source,
        AiFallbackReason fallbackReason
)
{
}
