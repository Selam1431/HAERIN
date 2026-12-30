package org.yearup.controllers;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.dto.CountryDetailDto;
import org.yearup.models.dto.CountrySummaryDto;
import org.yearup.models.dto.PageResponseDto;
import org.yearup.models.dto.RecipePageRequestDto;
import org.yearup.service.CountryService;
import org.yearup.service.RecipeService;

import java.math.BigDecimal;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CountriesController.class)
@Import(RecipeApiTestSecurity.class)
class CountriesControllerTest
{
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CountryService countryService;

    @MockitoBean
    private RecipeService recipeService;

    // ==========================================
    // GET /countries
    // ==========================================

    @Test
    void getAll_shouldBePublicAndReturnCountries() throws Exception
    {
        when(countryService.getAllCountries()).thenReturn(List.of(
                new CountrySummaryDto(5, "IT", "Italy", "Italian",
                        new BigDecimal("42.80000"),
                        new BigDecimal("12.60000"), "Few ingredients")));

        mockMvc.perform(get("/countries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].countryId").value(5))
                .andExpect(jsonPath("$[0].cuisineName").value("Italian"));
    }

    @Test
    void getAll_shouldHideInternalDetails_whenUnexpectedErrorOccurs()
            throws Exception
    {
        when(countryService.getAllCountries()).thenThrow(
                new IllegalStateException("SELECT secret FROM users"));

        mockMvc.perform(get("/countries"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message")
                        .value("An unexpected error occurred"))
                .andExpect(content().string(not(containsString("SELECT"))));
    }

    // ==========================================
    // GET /countries/{id}
    // ==========================================

    @Test
    void getById_shouldBePublicAndReturnDetails() throws Exception
    {
        when(countryService.getCountry(5)).thenReturn(new CountryDetailDto(
                5, "IT", "Italy", "Italian", BigDecimal.ONE, BigDecimal.TEN,
                "Headline", "Description", List.of()));

        mockMvc.perform(get("/countries/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Description"))
                .andExpect(jsonPath("$.media", hasSize(0)));
    }

    @Test
    void getById_shouldReturnReadable404_whenMissing() throws Exception
    {
        when(countryService.getCountry(99)).thenThrow(
                new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Country not found"));

        mockMvc.perform(get("/countries/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Country not found"));
    }

    @Test
    void getById_shouldRejectInvalidIds() throws Exception
    {
        mockMvc.perform(get("/countries/0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Country ID must be greater than zero"));

        mockMvc.perform(get("/countries/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Invalid value for parameter 'id'"));

        verifyNoInteractions(countryService);
    }

    // ==========================================
    // GET /countries/{id}/recipes
    // ==========================================

    @Test
    void getRecipes_shouldBePublicAndPaginated() throws Exception
    {
        when(recipeService.getByCountry(5,
                new RecipePageRequestDto(1, 10, "spiceLevel", "desc")))
                .thenReturn(new PageResponseDto<>(List.of(), 1, 10, 3, 1));

        mockMvc.perform(get("/countries/5/recipes"
                        + "?page=1&size=10&sort=spiceLevel&direction=desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void getRecipes_shouldReturn404_whenCountryIsMissing() throws Exception
    {
        when(recipeService.getByCountry(99,
                new RecipePageRequestDto(null, null, null, null)))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Country not found"));

        mockMvc.perform(get("/countries/99/recipes"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Country not found"));
    }

    @Test
    void getRecipes_shouldRejectInvalidIdAndPageSize() throws Exception
    {
        mockMvc.perform(get("/countries/-1/recipes"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Country ID must be greater than zero"));

        mockMvc.perform(get("/countries/5/recipes?size=51"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Size must be from 1 to 50"));

        verifyNoInteractions(recipeService);
    }
}
