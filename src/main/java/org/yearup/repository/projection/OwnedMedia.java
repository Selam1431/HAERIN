package org.yearup.repository.projection;

import org.yearup.models.dto.MediaAssetDto;

// A READY asset and its owner. Exactly one of the three IDs is set.
public record OwnedMedia(
        Integer recipeId,
        Integer productId,
        Integer countryId,
        MediaAssetDto asset
)
{
    // Called by the query, which can only pass plain columns
    public OwnedMedia(
            Integer recipeId,
            Integer productId,
            Integer countryId,
            String kind,
            String role,
            String url,
            String posterUrl,
            String altText,
            String sourceUrl,
            String author,
            String license)
    {
        this(recipeId, productId, countryId, new MediaAssetDto(kind, role, url,
                posterUrl, altText, sourceUrl, author, license));
    }
}
