package org.yearup.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.DietaryTag;
import org.yearup.models.Difficulty;
import org.yearup.models.RecipeSort;
import org.yearup.models.dto.IngredientProductDto;
import org.yearup.models.dto.MediaAssetDto;
import org.yearup.models.dto.PageResponseDto;
import org.yearup.models.dto.RecipeDetailDto;
import org.yearup.models.dto.RecipeFilterDto;
import org.yearup.models.dto.RecipeIngredientsDto;
import org.yearup.models.dto.RecipePageRequestDto;
import org.yearup.models.dto.RecipeStepDto;
import org.yearup.models.dto.RecipeStepsDto;
import org.yearup.models.dto.RecipeSummaryDto;
import org.yearup.repository.CountryRepository;
import org.yearup.repository.MediaAssetRepository;
import org.yearup.repository.ProductPackageRepository;
import org.yearup.repository.RecipeIngredientRepository;
import org.yearup.repository.RecipeRepository;
import org.yearup.repository.RecipeStepRepository;
import org.yearup.repository.projection.ProductOffer;
import org.yearup.repository.projection.RecipeDetailRow;
import org.yearup.repository.projection.RecipeHeader;
import org.yearup.repository.projection.RecipeIngredientRow;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RecipeServiceTest
{
    private static final RecipeFilterDto NO_FILTER =
            new RecipeFilterDto(null, null, null, null, null, null, null);

    private static final RecipePageRequestDto DEFAULT_PAGE =
            new RecipePageRequestDto(null, null, null, null);

    @Mock
    private RecipeRepository recipeRepository;

    @Mock
    private CountryRepository countryRepository;

    @Mock
    private MediaAssetRepository mediaAssetRepository;

    @Mock
    private RecipeIngredientRepository recipeIngredientRepository;

    @Mock
    private ProductPackageRepository productPackageRepository;

    @Mock
    private RecipeStepRepository recipeStepRepository;

    @InjectMocks
    private RecipeService recipeService;

    // ==========================================
    // SEARCH
    // ==========================================

    @Test
    void search_shouldUseDefaults_whenNothingIsRequested()
    {
        RecipeSummaryDto recipe = new RecipeSummaryDto(1, "slug", "Name", null,
                "Description", 1, "Country", "Cuisine", 4, 50, "EASY", 0);
        Pageable expected = PageRequest.of(
                0, 20, RecipeSort.NAME.toSort(Sort.Direction.ASC));

        when(recipeRepository.searchPublished(null, null, null, null, null,
                null, List.of(), expected))
                .thenReturn(new PageImpl<>(List.of(recipe), expected, 1));

        assertEquals(new PageResponseDto<>(List.of(recipe), 0, 20, 1, 1),
                recipeService.search(NO_FILTER, DEFAULT_PAGE));
    }

    @Test
    void search_shouldNormalizeFiltersAndEscapeWildcards()
    {
        when(recipeRepository.searchPublished(any(), any(), any(), any(),
                any(), any(), any(), any())).thenReturn(Page.empty());

        recipeService.search(new RecipeFilterDto("  50%_Off! ", 2, " Korean ",
                Difficulty.EASY, 3, 60,
                List.of(DietaryTag.EGG, DietaryTag.EGG)), DEFAULT_PAGE);

        verify(recipeRepository).searchPublished(eq("%50!%!_off!!%"), eq(2),
                eq("korean"), eq("EASY"), eq(3), eq(60),
                eq(List.of("EGG")), any());
    }

    @Test
    void search_shouldIgnoreBlankText()
    {
        when(recipeRepository.searchPublished(any(), any(), any(), any(),
                any(), any(), any(), any())).thenReturn(Page.empty());

        recipeService.search(new RecipeFilterDto(
                "  ", null, "", null, null, null, null), DEFAULT_PAGE);

        verify(recipeRepository).searchPublished(isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), eq(List.of()), any());
    }

    @Test
    void search_shouldAlwaysAddUniqueSecondarySort()
    {
        when(recipeRepository.searchPublished(any(), any(), any(), any(),
                any(), any(), any(), any())).thenReturn(Page.empty());

        recipeService.search(NO_FILTER, new RecipePageRequestDto(
                2, 50, "totalMinutes", "desc"));

        ArgumentCaptor<Pageable> pageable =
                ArgumentCaptor.forClass(Pageable.class);
        verify(recipeRepository).searchPublished(any(), any(), any(), any(),
                any(), any(), any(), pageable.capture());

        List<Sort.Order> orders = pageable.getValue().getSort().toList();

        assertEquals(100, pageable.getValue().getOffset());
        assertEquals(2, orders.size());
        assertTrue(orders.get(0).isDescending());
        assertEquals("r.recipeId", orders.get(1).getProperty());
        assertTrue(orders.get(1).isAscending());
    }

    @Test
    void search_shouldRejectUnlistedSortWithoutQuerying()
    {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> recipeService.search(NO_FILTER, new RecipePageRequestDto(
                        0, 20, "published; DROP TABLE recipes", "asc")));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verifyNoInteractions(recipeRepository);
    }

    // ==========================================
    // RECIPES BY COUNTRY
    // ==========================================

    @Test
    void getByCountry_shouldFilterOnlyByCountry()
    {
        when(countryRepository.existsById(2)).thenReturn(true);
        when(recipeRepository.searchPublished(any(), any(), any(), any(),
                any(), any(), any(), any())).thenReturn(Page.empty());

        assertTrue(recipeService.getByCountry(2, DEFAULT_PAGE)
                .content().isEmpty());

        verify(recipeRepository).searchPublished(isNull(), eq(2), isNull(),
                isNull(), isNull(), isNull(), eq(List.of()), any());
    }

    @Test
    void getByCountry_shouldReturn404_whenCountryIsMissing()
    {
        when(countryRepository.existsById(99)).thenReturn(false);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> recipeService.getByCountry(99, DEFAULT_PAGE));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verifyNoInteractions(recipeRepository);
    }

    // ==========================================
    // DETAILS
    // ==========================================

    @Test
    void getRecipe_shouldIncludeRestInTotalTime()
    {
        MediaAssetDto hero = new MediaAssetDto("IMAGE", "HERO", "/a.jpg",
                null, "Pizza", "https://example.com", "Author", "CC0");

        when(recipeRepository.findPublishedDetail(10)).thenReturn(Optional.of(
                new RecipeDetailRow(10, "pizza", "Pizza", null, "Crust", null,
                        4, 20, 25, 90, "MEDIUM", 0, 5, "IT", "Italy",
                        "Italian")));
        when(recipeRepository.findIngredientTags(10))
                .thenReturn(List.of("DAIRY"));
        when(mediaAssetRepository.findReadyByRecipeId(10))
                .thenReturn(List.of(hero));

        RecipeDetailDto actual = recipeService.getRecipe(10);

        assertEquals(135, actual.totalMinutes());
        assertEquals(new RecipeDetailDto.CountryReference(
                5, "IT", "Italy", "Italian"), actual.country());
        assertEquals(List.of("DAIRY"), actual.ingredientTags());
        assertEquals(List.of(hero), actual.media());
    }

    @Test
    void getRecipe_shouldReturn404WithoutReadingChildren_whenNotPublished()
    {
        when(recipeRepository.findPublishedDetail(4))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> recipeService.getRecipe(4));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertEquals("Recipe not found", exception.getReason());
        verifyNoMoreInteractions(recipeRepository);
        verifyNoInteractions(mediaAssetRepository);
    }

    // ==========================================
    // INGREDIENTS
    // ==========================================

    private RecipeIngredientRow row(int id, String unit)
    {
        return new RecipeIngredientRow(id, "Ingredient " + id,
                BigDecimal.ONE, "tbsp", BigDecimal.TEN, unit, null,
                false, false);
    }

    @Test
    void getIngredients_shouldAttachProductsWithOneBatchQuery()
    {
        when(recipeRepository.findPublishedHeader(1)).thenReturn(
                Optional.of(new RecipeHeader(1, "Bibimbap", 4)));
        when(recipeIngredientRepository.findRowsByRecipeId(1))
                .thenReturn(List.of(row(7, "G"), row(3, "ML"), row(9, "G")));
        when(productPackageRepository.findOffersByIngredientIds(
                Set.of(3, 7, 9))).thenReturn(List.of(
                new ProductOffer(3, 30, "Soy", new BigDecimal("4.49"), 0,
                        "soy.jpg", new BigDecimal("500.00")),
                new ProductOffer(7, 70, "Small", BigDecimal.ONE, 5, null,
                        BigDecimal.TEN),
                new ProductOffer(7, 71, "Large", BigDecimal.TWO, 5, null,
                        BigDecimal.TEN)));

        RecipeIngredientsDto actual = recipeService.getIngredients(1);

        assertEquals(4, actual.servings());
        assertEquals(List.of(7, 3, 9), actual.ingredients().stream()
                .map(ingredient -> ingredient.ingredientId()).toList());
        assertEquals(2, actual.ingredients().get(0).products().size());
        assertEquals(List.of(new IngredientProductDto(30, "Soy",
                        new BigDecimal("4.49"), new BigDecimal("500.00"), "ML",
                        false, "soy.jpg")),
                actual.ingredients().get(1).products());
        // Not sold here: present, with no products
        assertTrue(actual.ingredients().get(2).products().isEmpty());
        verify(productPackageRepository, times(1))
                .findOffersByIngredientIds(any());
    }

    @Test
    void getIngredients_shouldSkipProductQuery_whenRecipeHasNoIngredients()
    {
        when(recipeRepository.findPublishedHeader(1)).thenReturn(
                Optional.of(new RecipeHeader(1, "Empty", 4)));
        when(recipeIngredientRepository.findRowsByRecipeId(1))
                .thenReturn(List.of());

        assertTrue(recipeService.getIngredients(1).ingredients().isEmpty());
        verifyNoInteractions(productPackageRepository);
    }

    @Test
    void getIngredients_shouldReturn404WithoutReadingRows_whenNotPublished()
    {
        when(recipeRepository.findPublishedHeader(4))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> recipeService.getIngredients(4));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verifyNoInteractions(recipeIngredientRepository);
    }

    // ==========================================
    // STEPS
    // ==========================================

    @Test
    void getSteps_shouldKeepOrderAndNullTimers()
    {
        List<RecipeStepDto> steps = List.of(
                new RecipeStepDto(1, "Boil", 600),
                new RecipeStepDto(2, "Serve", null));

        when(recipeRepository.findPublishedHeader(1)).thenReturn(
                Optional.of(new RecipeHeader(1, "Bibimbap", 4)));
        when(recipeStepRepository.findStepsByRecipeId(1)).thenReturn(steps);

        assertEquals(new RecipeStepsDto(1, "Bibimbap", steps),
                recipeService.getSteps(1));
    }

    @Test
    void getSteps_shouldReturn404WithoutReadingSteps_whenNotPublished()
    {
        when(recipeRepository.findPublishedHeader(4))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> recipeService.getSteps(4));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verifyNoInteractions(recipeStepRepository);
    }
}
