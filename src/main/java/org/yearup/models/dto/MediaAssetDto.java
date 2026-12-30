package org.yearup.models.dto;

// Source, author and license are included so clients can show attribution.
public record MediaAssetDto(
        String kind,
        String role,
        String url,
        String posterUrl,
        String altText,
        String sourceUrl,
        String author,
        String license
)
{
}
