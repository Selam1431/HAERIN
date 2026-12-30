package org.yearup.controllers;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.yearup.models.dto.PageResponseDto;
import org.yearup.models.dto.RecipeDetailDto;
import org.yearup.models.dto.RecipeFilterDto;
import org.yearup.models.dto.RecipeIngredientsDto;
import org.yearup.models.dto.RecipePageRequestDto;
import org.yearup.models.dto.RecipeStepsDto;
import org.yearup.models.dto.RecipeSummaryDto;
import org.yearup.models.dto.SubstitutionsDto;
import org.yearup.service.RecipeService;

@RestController
@RequestMapping("/recipes")
@CrossOrigin
@PreAuthorize("permitAll()")
public class RecipesController
{
    private final RecipeService recipeService;

    public RecipesController(RecipeService recipeService)
    {
        this.recipeService = recipeService;
    }

    @GetMapping
    public PageResponseDto<RecipeSummaryDto> search(
            @Valid @ModelAttribute RecipeFilterDto filter,
            @Valid @ModelAttribute RecipePageRequestDto pageRequest)
    {
        return recipeService.search(filter, pageRequest);
    }

    @GetMapping("/{id}")
    public RecipeDetailDto getById(
            @PathVariable
            @Positive(message = "Recipe ID must be greater than zero")
            int id)
    {
        return recipeService.getRecipe(id);
    }

    @GetMapping("/{id}/ingredients")
    public RecipeIngredientsDto getIngredients(
            @PathVariable
            @Positive(message = "Recipe ID must be greater than zero")
            int id)
    {
        return recipeService.getIngredients(id);
    }

    @GetMapping("/{id}/steps")
    public RecipeStepsDto getSteps(
            @PathVariable
            @Positive(message = "Recipe ID must be greater than zero")
            int id)
    {
        return recipeService.getSteps(id);
    }

    @GetMapping("/{id}/substitutions")
    public SubstitutionsDto getSubstitutions(
            @PathVariable
            @Positive(message = "Recipe ID must be greater than zero")
            int id)
    {
        return recipeService.getSubstitutions(id);
    }
}
