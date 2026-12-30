package org.yearup.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.yearup.models.Country;
import org.yearup.models.dto.CountrySummaryDto;

import java.util.List;

@Repository
public interface CountryRepository extends JpaRepository<Country, Integer>
{
    // Projection: the long description is not read for the list view.
    @Query("""
            SELECT new org.yearup.models.dto.CountrySummaryDto(
                c.countryId, c.isoCode, c.name, c.cuisineName,
                c.latitude, c.longitude, c.headline)
            FROM Country c
            ORDER BY c.name, c.countryId
            """)
    List<CountrySummaryDto> findAllSummaries();
}
