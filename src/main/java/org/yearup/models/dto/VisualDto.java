package org.yearup.models.dto;

import org.yearup.models.VisualState;

import java.util.List;

/**
 * What the client can show for a recipe, country or ingredient. key is a
 * stable name that a client can map to its own bundled models. It is not a
 * file and does not mean that an asset exists.
 */
public record VisualDto(
        String key,
        VisualState state,
        List<MediaAssetDto> assets
)
{
    public static VisualDto of(String key, List<MediaAssetDto> readyAssets)
    {
        return new VisualDto(
                key,
                readyAssets.isEmpty()
                        ? VisualState.UNAVAILABLE
                        : VisualState.READY,
                List.copyOf(readyAssets)
        );
    }
}
