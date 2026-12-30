package org.yearup.models.dto;

// Matches the ErrorResponse schema in openapi.yaml.
public record ApiErrorDto(
        int status,
        String error,
        String message
)
{
}
