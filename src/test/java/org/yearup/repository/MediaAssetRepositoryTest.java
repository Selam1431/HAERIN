package org.yearup.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.jdbc.Sql;
import org.yearup.models.dto.MediaAssetDto;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Sql("classpath:recipe-test-data.sql")
class MediaAssetRepositoryTest
{
    @Autowired
    private MediaAssetRepository mediaAssetRepository;

    private List<String> urls(List<MediaAssetDto> media)
    {
        return media.stream().map(MediaAssetDto::url).toList();
    }

    @Test
    void findReadyByCountryId_shouldReturnOnlyReadyRowsInSortOrder()
    {
        assertEquals(List.of("/kr-1.jpg", "/kr-2.jpg"),
                urls(mediaAssetRepository.findReadyByCountryId(1)));
    }

    @Test
    void findReadyByCountryId_shouldReturnEmptyList_whenNoMediaExists()
    {
        assertTrue(mediaAssetRepository.findReadyByCountryId(3).isEmpty());
    }

    @Test
    void findReadyByRecipeId_shouldHidePlannedRows()
    {
        assertEquals(List.of("/bibimbap.jpg"),
                urls(mediaAssetRepository.findReadyByRecipeId(1)));
        assertTrue(mediaAssetRepository.findReadyByRecipeId(2).isEmpty());
    }
}
