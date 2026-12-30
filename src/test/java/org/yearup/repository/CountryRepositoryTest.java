package org.yearup.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.jdbc.Sql;
import org.yearup.models.dto.CountrySummaryDto;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Sql("classpath:recipe-test-data.sql")
class CountryRepositoryTest
{
    @Autowired
    private CountryRepository countryRepository;

    @Test
    void findAllSummaries_shouldReturnCountriesSortedByName()
    {
        List<String> names = countryRepository.findAllSummaries().stream()
                .map(CountrySummaryDto::name)
                .toList();

        assertEquals(List.of("Italy", "Peru", "South Korea"), names);
    }

    @Test
    void findAllSummaries_shouldMapEveryField()
    {
        CountrySummaryDto korea = countryRepository.findAllSummaries().get(2);

        assertEquals(new CountrySummaryDto(1, "KR", "South Korea", "Korean",
                new BigDecimal("36.50000"), new BigDecimal("127.80000"),
                "Fire and balance"), korea);
    }
}
