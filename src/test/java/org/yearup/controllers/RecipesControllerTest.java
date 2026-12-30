package org.yearup.controllers;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.DietaryTag;
import org.yearup.models.Difficulty;
import org.yearup.models.dto.*;
import org.yearup.service.RecipeService;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(RecipesController.class)
@Import(RecipeApiTestSecurity.class)
class RecipesControllerTest
{
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RecipeService recipeService;

    // ==========================================
    // GET /recipes
    // ==========================================

    @Test
    void search_shouldBePublicAndUseDefaults() throws Exception
    {
        when(recipeService.search(
                new RecipeFilterDto(null, null, null, null, null, null, null),
                new RecipePageRequestDto(0, 20, "name", "asc")))
                .thenReturn(new PageResponseDto<>(List.of(
                        new RecipeSummaryDto(1, "bibimbap", "Bibimbap", null,
                                "Rice", 1, "South Korea", "Korean", 4, 50,
                                "MEDIUM", 2)), 0, 20, 1, 1));

        mockMvc.perform(get("/recipes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Bibimbap"))
                .andExpect(jsonPath("$.content[0].totalMinutes").value(50))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void search_shouldBindEveryParameter() throws Exception
    {
        mockMvc.perform(get("/recipes?search=rice&countryId=1&cuisine=Korean"
                        + "&difficulty=EASY&maxSpiceLevel=3&maxTotalMinutes=60"
                        + "&excludeTags=EGG,SOY&page=2&size=50"
                        + "&sort=spiceLevel&direction=desc"))
                .andExpect(status().isOk());

        verify(recipeService).search(
                new RecipeFilterDto("rice", 1, "Korean", Difficulty.EASY, 3, 60,
                        List.of(DietaryTag.EGG, DietaryTag.SOY)),
                new RecipePageRequestDto(2, 50, "spiceLevel", "desc"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            page=-1             | Page must be from 0 to 100000
            page=100001         | Page must be from 0 to 100000
            size=0              | Size must be from 1 to 50
            size=51             | Size must be from 1 to 50
            direction=sideways  | Direction must be asc or desc
            countryId=0         | Country ID must be greater than zero
            maxSpiceLevel=6     | Maximum spice level must be from 0 to 5
            maxTotalMinutes=-1  | Maximum total minutes cannot be negative
            page=abc            | Invalid value for parameter 'page'
            difficulty=SECRET   | Invalid value for parameter 'difficulty'
            excludeTags=UNKNOWN | Invalid value for parameter 'excludeTags'
            """)
    void search_shouldRejectInvalidParameters(
            String query, String message) throws Exception
    {
        mockMvc.perform(get("/recipes?" + query))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(message));

        verifyNoInteractions(recipeService);
    }

    @Test
    void search_shouldRejectOverlongSearch() throws Exception
    {
        mockMvc.perform(get("/recipes").param("search", "a".repeat(101)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Search cannot exceed 100 characters"));
    }

    @Test
    void search_shouldReturnReason_whenSortIsNotAllowed() throws Exception
    {
        when(recipeService.search(any(), any())).thenThrow(
                new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Sort must be name, totalMinutes or spiceLevel"));

        mockMvc.perform(get("/recipes?sort=story"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                                "Sort must be name, totalMinutes or spiceLevel"));
    }

    // ==========================================
    // GET /recipes/{id}
    // ==========================================

    @Test
    void getById_shouldBePublicAndReturnDetails() throws Exception
    {
        when(recipeService.getRecipe(1)).thenReturn(new RecipeDetailDto(
                1, "bibimbap", "Bibimbap", null, "Rice", null, 4, 20, 30, 0,
                50, "MEDIUM", 2, new RecipeDetailDto.CountryReference(
                        1, "KR", "South Korea", "Korean"),
                List.of("EGG"), List.of()));

        mockMvc.perform(get("/recipes/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalMinutes").value(50))
                .andExpect(jsonPath("$.country.name").value("South Korea"))
                .andExpect(jsonPath("$.ingredientTags[0]").value("EGG"));
    }

    @Test
    void getById_shouldReturn404_whenMissing() throws Exception
    {
        when(recipeService.getRecipe(99)).thenThrow(
                new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Recipe not found"));

        mockMvc.perform(get("/recipes/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Recipe not found"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            0           | Recipe ID must be greater than zero
            -5          | Recipe ID must be greater than zero
            abc         | Invalid value for parameter 'id'
            99999999999 | Invalid value for parameter 'id'
            """)
    void getById_shouldRejectInvalidIds(String id, String message)
            throws Exception
    {
        mockMvc.perform(get("/recipes/" + id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(message));

        verifyNoInteractions(recipeService);
    }

    // ==========================================
    // GET /recipes/{id}/ingredients
    // ==========================================

    @Test
    void getIngredients_shouldBePublicAndSeparateRecipeFromPackageQuantities()
            throws Exception
    {
        when(recipeService.getIngredients(1)).thenReturn(
                new RecipeIngredientsDto(1, "Bibimbap", 4, List.of(
                        new RecipeIngredientDto(29, "Soy sauce",
                                new BigDecimal("2.00"), "tbsp",
                                new BigDecimal("30.00"), "ML", null,
                                false, false, List.of(
                                new IngredientProductDto(29, "Soy Sauce 500ml",
                                        new BigDecimal("4.49"),
                                        new BigDecimal("500.00"), "ML", true,
                                        "soy-sauce.jpg"))))));

        mockMvc.perform(get("/recipes/1/ingredients"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ingredients[0].displayUnit")
                        .value("tbsp"))
                .andExpect(jsonPath("$.ingredients[0].requiredQuantity")
                        .value(30.0))
                .andExpect(jsonPath(
                        "$.ingredients[0].products[0].packageQuantity")
                        .value(500.0));
    }

    @Test
    void getIngredients_shouldHandleMissingAndInvalidIds() throws Exception
    {
        when(recipeService.getIngredients(99)).thenThrow(
                new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Recipe not found"));

        mockMvc.perform(get("/recipes/99/ingredients"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/recipes/0/ingredients"))
                .andExpect(status().isBadRequest());
    }

    // ==========================================
    // GET /recipes/{id}/steps
    // ==========================================

    @Test
    void getSteps_shouldBePublicAndIncludeNullTimers() throws Exception
    {
        when(recipeService.getSteps(1)).thenReturn(new RecipeStepsDto(
                1, "Bibimbap", List.of(
                new RecipeStepDto(1, "Boil", 600),
                new RecipeStepDto(2, "Serve", null))));

        mockMvc.perform(get("/recipes/1/steps"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.steps[0].timerSeconds").value(600))
                .andExpect(jsonPath("$.steps[1]").value(
                        org.hamcrest.Matchers.hasKey("timerSeconds")))
                .andExpect(jsonPath("$.steps[1].timerSeconds").isEmpty());
    }

    @Test
    void getSteps_shouldHandleMissingAndInvalidIds() throws Exception
    {
        when(recipeService.getSteps(99)).thenThrow(
                new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Recipe not found"));

        mockMvc.perform(get("/recipes/99/steps"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/recipes/0/steps"))
                .andExpect(status().isBadRequest());
    }
}
