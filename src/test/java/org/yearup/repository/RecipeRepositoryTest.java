package org.yearup.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.jdbc.Sql;
import org.yearup.models.RecipeSort;
import org.yearup.models.dto.RecipeSummaryDto;
import org.yearup.repository.projection.RecipeDetailRow;
import org.yearup.repository.projection.RecipeHeader;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Sql("classpath:recipe-test-data.sql")
class RecipeRepositoryTest
{
    @Autowired
    private RecipeRepository recipeRepository;

    private static final PageRequest BY_NAME = PageRequest.of(
            0, 20, RecipeSort.NAME.toSort(Sort.Direction.ASC));

    private List<Integer> ids(Page<RecipeSummaryDto> page)
    {
        return page.map(RecipeSummaryDto::recipeId).getContent();
    }

    private List<Integer> search(String pattern)
    {
        return ids(recipeRepository.searchPublished(
                pattern, null, null, null, null, null, List.of(), BY_NAME));
    }

    // ==========================================
    // SEARCH AND FILTERS
    // ==========================================

    @Test
    void searchPublished_shouldHideUnpublishedAndBreakNameTiesById()
    {
        assertEquals(List.of(5, 1, 3, 6, 2), search(null));
    }

    @Test
    void searchPublished_shouldMapEveryField()
    {
        RecipeSummaryDto actual = recipeRepository.searchPublished(
                "%bibimbap%", null, null, null, null, null, List.of(),
                BY_NAME).getContent().getFirst();

        assertEquals(new RecipeSummaryDto(1, "bibimbap", "Bibimbap", "비빔밥",
                "Warm rice with beef", 1, "South Korea", "Korean",
                4, 50, "MEDIUM", 2), actual);
    }

    @Test
    void searchPublished_shouldSearchEverySearchableField()
    {
        assertEquals(List.of(1), search("%bibim%"));
        assertEquals(List.of(1), search("%비빔%"));
        // "rice" is also in the unpublished recipe, which must stay hidden.
        assertEquals(List.of(1, 2), search("%rice%"));
        assertEquals(List.of(1, 2), search("%south korea%"));
        assertEquals(List.of(5, 3, 6), search("%italian%"));
        assertTrue(search("%nothing%").isEmpty());
    }

    @Test
    void searchPublished_shouldTreatEscapedWildcardsAsText()
    {
        assertEquals(List.of(5), search("%!%%"));
        assertEquals(List.of(5), search("%!_%"));
        assertEquals(List.of(5), search("%!!%"));
    }

    @Test
    void searchPublished_shouldApplyEachFilter()
    {
        assertEquals(List.of(1, 2), ids(recipeRepository.searchPublished(
                null, 1, null, null, null, null, List.of(), BY_NAME)));
        assertEquals(List.of(1, 2), ids(recipeRepository.searchPublished(
                null, null, "korean", null, null, null, List.of(), BY_NAME)));
        assertEquals(List.of(2), ids(recipeRepository.searchPublished(
                null, null, null, "EASY", null, null, List.of(), BY_NAME)));
        assertEquals(List.of(5, 1, 3, 6), ids(recipeRepository.searchPublished(
                null, null, null, null, 2, null, List.of(), BY_NAME)));
        // Recipe 5 takes 30 active minutes but 120 with resting time.
        assertEquals(List.of(3, 6, 2), ids(recipeRepository.searchPublished(
                null, null, null, null, null, 35, List.of(), BY_NAME)));
    }

    @Test
    void searchPublished_shouldExcludeRecipesWithAnyExcludedTag()
    {
        assertEquals(List.of(5, 6), ids(recipeRepository.searchPublished(
                null, null, null, null, null, null,
                List.of("EGG"), BY_NAME)));
        assertEquals(List.of(5, 3, 6), ids(recipeRepository.searchPublished(
                null, null, null, null, null, null,
                List.of("SOY", "BEEF"), BY_NAME)));
    }

    @Test
    void searchPublished_shouldCombineFilters()
    {
        assertEquals(List.of(2), ids(recipeRepository.searchPublished(
                "%rice%", 1, "korean", "EASY", 3, 30,
                List.of("BEEF"), BY_NAME)));
    }

    // ==========================================
    // SORTING AND PAGINATION
    // ==========================================

    @Test
    void searchPublished_shouldSortByComputedTotalMinutes()
    {
        assertEquals(List.of(5, 1, 3, 6, 2),
                ids(recipeRepository.searchPublished(
                        null, null, null, null, null, null, List.of(),
                        PageRequest.of(0, 20, RecipeSort.TOTAL_MINUTES
                                .toSort(Sort.Direction.DESC)))));
    }

    @Test
    void searchPublished_shouldSortBySpiceLevelWithIdTieBreaker()
    {
        assertEquals(List.of(3, 5, 6, 1, 2),
                ids(recipeRepository.searchPublished(
                        null, null, null, null, null, null, List.of(),
                        PageRequest.of(0, 20, RecipeSort.SPICE_LEVEL
                                .toSort(Sort.Direction.ASC)))));
    }

    @Test
    void searchPublished_shouldPageWithoutGapsOrDuplicates()
    {
        Sort sort = RecipeSort.NAME.toSort(Sort.Direction.ASC);

        Page<RecipeSummaryDto> first = recipeRepository.searchPublished(
                null, null, null, null, null, null, List.of(),
                PageRequest.of(0, 3, sort));
        Page<RecipeSummaryDto> second = recipeRepository.searchPublished(
                null, null, null, null, null, null, List.of(),
                PageRequest.of(1, 3, sort));
        Page<RecipeSummaryDto> beyond = recipeRepository.searchPublished(
                null, null, null, null, null, null, List.of(),
                PageRequest.of(9, 3, sort));

        assertEquals(List.of(5, 1, 3), ids(first));
        assertEquals(List.of(6, 2), ids(second));
        assertTrue(beyond.isEmpty());
        assertEquals(5, first.getTotalElements());
        assertEquals(5, beyond.getTotalElements());
        assertEquals(2, first.getTotalPages());
    }

    // ==========================================
    // DETAILS
    // ==========================================

    @Test
    void findPublishedDetail_shouldJoinCountry()
    {
        assertEquals(new RecipeDetailRow(1, "bibimbap", "Bibimbap", "비빔밥",
                        "Warm rice with beef", "Means mixed rice", 4, 20, 30, 0,
                        "MEDIUM", 2, 1, "KR", "South Korea", "Korean"),
                recipeRepository.findPublishedDetail(1).orElseThrow());
    }

    @Test
    void findPublishedDetail_shouldBeEmptyForUnpublishedAndMissing()
    {
        assertTrue(recipeRepository.findPublishedDetail(4).isEmpty());
        assertTrue(recipeRepository.findPublishedDetail(999).isEmpty());
    }

    @Test
    void findIngredientTags_shouldReturnDistinctSortedTags()
    {
        assertEquals(List.of("BEEF", "EGG", "GLUTEN", "MEAT", "SESAME", "SOY"),
                recipeRepository.findIngredientTags(1));
        assertTrue(recipeRepository.findIngredientTags(5).isEmpty());
    }

    @Test
    void findPublishedHeader_shouldHideUnpublishedRecipes()
    {
        assertEquals(new RecipeHeader(2, "Tteokbokki", 3),
                recipeRepository.findPublishedHeader(2).orElseThrow());
        assertTrue(recipeRepository.findPublishedHeader(4).isEmpty());
        assertTrue(recipeRepository.findPublishedHeader(999).isEmpty());
    }
}
