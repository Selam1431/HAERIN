package org.yearup.models.dto;

import java.math.BigDecimal;
import java.util.List;

public record CountryDetailDto(
        int countryId,
        String isoCode,
        String name,
        String cuisineName,
        BigDecimal latitude,
        BigDecimal longitude,
        String headline,
        String description,
        List<MediaAssetDto> media
)
{
    public CountryDetailDto
    {
        media = List.copyOf(media);
    }
}
