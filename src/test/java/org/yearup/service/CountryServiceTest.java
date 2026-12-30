package org.yearup.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.Country;
import org.yearup.models.dto.CountryDetailDto;
import org.yearup.models.dto.MediaAssetDto;
import org.yearup.models.dto.CountrySummaryDto;
import org.yearup.repository.CountryRepository;
import org.yearup.repository.MediaAssetRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CountryServiceTest
{
    @Mock
    private CountryRepository countryRepository;

    @Mock
    private MediaAssetRepository mediaAssetRepository;

    @InjectMocks
    private CountryService countryService;

    @Test
    void getAllCountries_shouldReturnRepositoryOrderInOneQuery()
    {
        List<CountrySummaryDto> countries = List.of(
                new CountrySummaryDto(5, "IT", "Italy", "Italian",
                        BigDecimal.ONE, BigDecimal.TEN, null));

        when(countryRepository.findAllSummaries()).thenReturn(countries);

        assertEquals(countries, countryService.getAllCountries());
        verifyNoMoreInteractions(countryRepository);
    }

    @Test
    void getCountry_shouldCombineDetailsAndReadyMedia()
    {
        MediaAssetDto hero = new MediaAssetDto("IMAGE", "HERO", "/it.jpg",
                null, "Italy", "https://example.com", "Author", "CC0");

        when(countryRepository.findById(5)).thenReturn(Optional.of(
                new Country(5, "IT", "Italy", "Italian", BigDecimal.ONE,
                        BigDecimal.TEN, "Headline", "Description")));
        when(mediaAssetRepository.findReadyByCountryId(5))
                .thenReturn(List.of(hero));

        assertEquals(new CountryDetailDto(5, "IT", "Italy", "Italian",
                        BigDecimal.ONE, BigDecimal.TEN, "Headline",
                        "Description", List.of(hero)),
                countryService.getCountry(5));
    }

    @Test
    void getCountry_shouldReturn404WithoutLoadingMedia_whenMissing()
    {
        when(countryRepository.findById(99)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> countryService.getCountry(99));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verifyNoInteractions(mediaAssetRepository);
    }
}
