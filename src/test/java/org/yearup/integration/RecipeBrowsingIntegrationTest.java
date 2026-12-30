package org.yearup.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.yearup.models.DietaryTag;
import org.yearup.models.dto.PageResponseDto;
import org.yearup.models.dto.RecipeFilterDto;
import org.yearup.models.dto.RecipePageRequestDto;
import org.yearup.models.dto.RecipeSummaryDto;
import org.yearup.service.CountryService;
import org.yearup.service.RecipeService;

import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Browsing through the real filter chain, the real schema and the real seed
class RecipeBrowsingIntegrationTest extends RecipeMySqlTestBase
{
    private static final RecipePageRequestDto DEFAULT_PAGE =
            new RecipePageRequestDto(null, null, null, null);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CountryService countryService;

    @Autowired
    private RecipeService recipeService;

    private List<String> searchNames(String search)
    {
        return recipeService.search(new RecipeFilterDto(
                        search, null, null, null, null, null, null), DEFAULT_PAGE)
                .content().stream().map(RecipeSummaryDto::name).toList();
    }

    // ==========================================
    // COUNTRIES
    // ==========================================

    @Test
    void countries_shouldBePublicAndSorted() throws Exception
    {
        mockMvc.perform(get("/countries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", contains("China", "Ethiopia",
                        "Italy", "Japan", "Mexico", "Peru", "South Korea")));
    }

    @Test
    void countryDetails_shouldIncludeReadyMedia() throws Exception
    {
        mockMvc.perform(get("/countries/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.media[*].url",
                        contains("/ready/korea.jpg")));

        assertEquals(2, countStatements(() -> countryService.getCountry(1)));
    }

    // ==========================================
    // RECIPE SEARCH
    // ==========================================

    @Test
    void search_shouldMatchLocalNamesAndIgnoreAccentsOnMySql()
    {
        assertEquals(List.of("Bibimbap"), searchNames("비빔밥"));
        assertEquals(List.of("Doro Wat"), searchNames("dóro"));
    }

    @Test
    void search_shouldTreatWildcardsAsLiteralTextOnMySql()
    {
        assertEquals(List.of("100% Fixture_Feast"), searchNames("%"));
        assertEquals(List.of("100% Fixture_Feast"), searchNames("_"));
        assertTrue(searchNames("\\").isEmpty());
        assertTrue(searchNames("' OR 1=1 -- ").isEmpty());
    }

    @Test
    void search_shouldExcludeTagsAndCombineFilters() throws Exception
    {
        // Lentils are the only seeded Ethiopian recipe without meat.
        mockMvc.perform(get("/recipes?cuisine=ethiopian&excludeTags=MEAT,EGG"
                        + "&maxSpiceLevel=3&maxTotalMinutes=60"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name",
                        contains("Misir Wat")));
    }

    @Test
    void search_shouldHideUnpublishedRecipes()
    {
        assertTrue(searchNames("Hidden Stew").isEmpty());
        // 12 seeded recipes and two published fixtures
        assertEquals(14, recipeService.search(new RecipeFilterDto(null, null,
                null, null, null, null, null), DEFAULT_PAGE).totalElements());
    }

    @Test
    void search_shouldPageDeterministicallyWhenSortValuesRepeat()
    {
        // Many recipes share a spice level, so only the ID keeps pages stable.
        List<Integer> ids = java.util.stream.IntStream.range(0, 5)
                .mapToObj(page -> recipeService.search(
                        new RecipeFilterDto(null, null, null, null, null, null,
                                null),
                        new RecipePageRequestDto(page, 3, "spiceLevel", "asc")))
                .flatMap(page -> page.content().stream())
                .map(RecipeSummaryDto::recipeId)
                .toList();

        assertEquals(14, ids.size());
        assertEquals(14, ids.stream().distinct().count());
    }

    @Test
    void search_shouldUseConstantQueriesForAnyPageSize()
    {
        RecipeFilterDto filter = new RecipeFilterDto(null, null, null, null,
                null, null, List.of(DietaryTag.PEANUT));

        long small = countStatements(() -> recipeService.search(
                filter, new RecipePageRequestDto(0, 2, null, null)));
        long large = countStatements(() -> recipeService.search(
                filter, new RecipePageRequestDto(0, 10, null, null)));

        // One page query and one count query
        assertEquals(2, small);
        assertEquals(2, large);
    }

    // ==========================================
    // RECIPES BY COUNTRY
    // ==========================================

    @Test
    void recipesByCountry_shouldReturnOnlyPublishedRecipesOfThatCountry()
            throws Exception
    {
        mockMvc.perform(get("/countries/1/recipes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name", contains(
                        "100% Fixture_Feast", "Bibimbap", "Only Staples",
                        "Tteokbokki")));
    }

    @Test
    void recipesByCountry_shouldSeparateEmptyFromMissing() throws Exception
    {
        PageResponseDto<RecipeSummaryDto> peru =
                recipeService.getByCountry(100, DEFAULT_PAGE);
        assertEquals(0, peru.totalElements());

        mockMvc.perform(get("/countries/999/recipes"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Country not found"));
    }

    // ==========================================
    // RECIPE DETAILS
    // ==========================================

    @Test
    void recipeDetails_shouldReturnTagsAndOnlyReadyMedia() throws Exception
    {
        // The seed also holds three PLANNED assets for this recipe.
        mockMvc.perform(get("/recipes/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.localName").value("비빔밥"))
                .andExpect(jsonPath("$.totalMinutes").value(50))
                .andExpect(jsonPath("$.ingredientTags", contains(
                        "BEEF", "EGG", "GLUTEN", "MEAT", "SESAME", "SOY")))
                .andExpect(jsonPath("$.media[*].url",
                        contains("/ready/bibimbap.jpg")));

        assertEquals(3, countStatements(() -> recipeService.getRecipe(1)));
    }

    @Test
    void unpublishedRecipe_shouldLookExactlyLikeAMissingOne() throws Exception
    {
        for (String suffix : List.of("", "/ingredients", "/steps"))
        {
            String hidden = mockMvc.perform(get("/recipes/100" + suffix))
                    .andExpect(status().isNotFound())
                    .andReturn().getResponse().getContentAsString();
            String missing = mockMvc.perform(get("/recipes/999" + suffix))
                    .andExpect(status().isNotFound())
                    .andReturn().getResponse().getContentAsString();

            assertEquals(missing, hidden);
        }
    }

    // ==========================================
    // INGREDIENTS
    // ==========================================

    @Test
    void ingredients_shouldBeOrderedWithFlagsAndProducts() throws Exception
    {
        mockMvc.perform(get("/recipes/101/ingredients"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ingredients[*].ingredientId",
                        contains(101, 10, 13, 100, 47)))
                .andExpect(jsonPath("$.ingredients[0].products[*].productId",
                        contains(100, 101, 102)))
                .andExpect(jsonPath("$.ingredients[2].optional").value(true))
                .andExpect(jsonPath("$.ingredients[3].products", hasSize(0)))
                .andExpect(jsonPath("$.ingredients[3].staple").value(false))
                .andExpect(jsonPath("$.ingredients[4].products", hasSize(0)))
                .andExpect(jsonPath("$.ingredients[4].staple").value(true));
    }

    @Test
    void ingredients_shouldUseThreeQueriesForAnyRecipeSize()
    {
        // 13 ingredients, then 1 ingredient
        assertEquals(3, countStatements(() -> recipeService.getIngredients(1)));
        assertEquals(3, countStatements(() -> recipeService.getIngredients(102)));
    }

    // ==========================================
    // COOKING STEPS
    // ==========================================

    @Test
    void steps_shouldBeOrderedWithNullableTimers() throws Exception
    {
        mockMvc.perform(get("/recipes/2/steps"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.steps[*].stepNumber",
                        contains(1, 2, 3, 4)))
                .andExpect(jsonPath("$.steps[*].timerSeconds",
                        contains(600, null, 600, 60)));

        assertEquals(2, countStatements(() -> recipeService.getSteps(2)));
    }
}
