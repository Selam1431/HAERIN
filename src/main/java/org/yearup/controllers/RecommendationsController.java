package org.yearup.controllers;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.User;
import org.yearup.models.dto.*;
import org.yearup.service.ExplanationService;
import org.yearup.service.MissingIngredientsService;
import org.yearup.service.RecommendationService;
import org.yearup.service.UserService;

import java.security.Principal;

// Smart AI Cart. Always works on the cart of the authenticated user.
@RestController
@RequestMapping("/cart")
@CrossOrigin
@PreAuthorize("isAuthenticated()")
public class RecommendationsController
{
    private static final String INVALID_ID =
            "Recipe ID must be greater than zero";

    private final RecommendationService recommendationService;
    private final MissingIngredientsService missingIngredientsService;
    private final ExplanationService explanationService;
    private final UserService userService;

    public RecommendationsController(
            RecommendationService recommendationService,
            MissingIngredientsService missingIngredientsService,
            ExplanationService explanationService,
            UserService userService)
    {
        this.recommendationService = recommendationService;
        this.missingIngredientsService = missingIngredientsService;
        this.explanationService = explanationService;
        this.userService = userService;
    }

    @GetMapping("/recommendations")
    public RecommendationsDto recommend(
            @Valid @ModelAttribute RecommendationFilterDto filter,
            Principal principal)
    {
        return recommendationService.recommend(
                getCurrentUserId(principal), filter);
    }

    @GetMapping("/recommendations/{recipeId}")
    public RecommendationDetailDto getRecommendation(
            @PathVariable @Positive(message = INVALID_ID) int recipeId,
            @Valid @ModelAttribute RecipeSelectionDto selection,
            Principal principal)
    {
        return recommendationService.getRecommendation(
                getCurrentUserId(principal), recipeId, selection);
    }

    // Always 200. The body says whether AI was involved.
    @PostMapping("/recommendations/{recipeId}/explanation")
    public ExplanationDto explain(
            @PathVariable @Positive(message = INVALID_ID) int recipeId,
            @Valid @RequestBody(required = false) RecipeSelectionDto selection,
            Principal principal)
    {
        return explanationService.explain(
                getCurrentUserId(principal),
                recipeId,
                selection == null ? RecipeSelectionDto.DEFAULTS : selection
        );
    }

    // 201 when packages were added, 200 when nothing was left to add
    @PostMapping("/recipes/{recipeId}/missing")
    public ResponseEntity<AddMissingResponseDto> addMissing(
            @PathVariable @Positive(message = INVALID_ID) int recipeId,
            @Valid @RequestBody AddMissingRequestDto request,
            Principal principal)
    {
        AddMissingResponseDto response = missingIngredientsService.addMissing(
                getCurrentUserId(principal), recipeId, request);

        return ResponseEntity
                .status(response.addedItems().isEmpty()
                        ? HttpStatus.OK
                        : HttpStatus.CREATED)
                .body(response);
    }

    // Resolve the authenticated user without trusting client IDs
    private int getCurrentUserId(Principal principal)
    {
        User user = userService.getByUserName(principal.getName());

        if (user == null)
        {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authenticated user not found"
            );
        }

        return user.getId();
    }
}
