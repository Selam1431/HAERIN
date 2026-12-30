package org.yearup.controllers;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.yearup.models.dto.CountryDetailDto;
import org.yearup.models.dto.CountrySummaryDto;
import org.yearup.models.dto.PageResponseDto;
import org.yearup.models.dto.RecipePageRequestDto;
import org.yearup.models.dto.RecipeSummaryDto;
import org.yearup.service.CountryService;
import org.yearup.service.RecipeService;

import java.util.List;

@RestController
@RequestMapping("/countries")
@CrossOrigin
@PreAuthorize("permitAll()")
public class CountriesController
{
    private final CountryService countryService;
    private final RecipeService recipeService;

    public CountriesController(
            CountryService countryService,
            RecipeService recipeService)
    {
        this.countryService = countryService;
        this.recipeService = recipeService;
    }

    @GetMapping
    public List<CountrySummaryDto> getAll()
    {
        return countryService.getAllCountries();
    }

    @GetMapping("/{id}")
    public CountryDetailDto getById(
            @PathVariable
            @Positive(message = "Country ID must be greater than zero")
            int id)
    {
        return countryService.getCountry(id);
    }

    @GetMapping("/{id}/recipes")
    public PageResponseDto<RecipeSummaryDto> getRecipes(
            @PathVariable
            @Positive(message = "Country ID must be greater than zero")
            int id,
            @Valid @ModelAttribute RecipePageRequestDto pageRequest)
    {
        return recipeService.getByCountry(id, pageRequest);
    }
}
