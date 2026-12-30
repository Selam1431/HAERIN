package org.yearup.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.Country;
import org.yearup.models.dto.CountryDetailDto;
import org.yearup.models.dto.CountrySummaryDto;
import org.yearup.repository.CountryRepository;
import org.yearup.repository.MediaAssetRepository;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class CountryService
{
    private final CountryRepository countryRepository;
    private final MediaAssetRepository mediaAssetRepository;

    public CountryService(
            CountryRepository countryRepository,
            MediaAssetRepository mediaAssetRepository)
    {
        this.countryRepository = countryRepository;
        this.mediaAssetRepository = mediaAssetRepository;
    }

    public List<CountrySummaryDto> getAllCountries()
    {
        return countryRepository.findAllSummaries();
    }

    public CountryDetailDto getCountry(int countryId)
    {
        Country country = countryRepository.findById(countryId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Country not found"
                ));

        return new CountryDetailDto(
                country.getCountryId(),
                country.getIsoCode(),
                country.getName(),
                country.getCuisineName(),
                country.getLatitude(),
                country.getLongitude(),
                country.getHeadline(),
                country.getDescription(),
                mediaAssetRepository.findReadyByCountryId(countryId)
        );
    }
}
