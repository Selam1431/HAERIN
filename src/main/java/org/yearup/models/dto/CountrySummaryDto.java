package org.yearup.models.dto;

import java.math.BigDecimal;

public record CountrySummaryDto(
        int countryId,
        String isoCode,
        String name,
        String cuisineName,
        BigDecimal latitude,
        BigDecimal longitude,
        String headline
)
{
}
