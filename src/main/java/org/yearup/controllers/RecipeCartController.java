package org.yearup.controllers;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.User;
import org.yearup.models.dto.RecipeCartResponseDto;
import org.yearup.models.dto.ShopRecipeRequestDto;
import org.yearup.service.RecipeCartService;
import org.yearup.service.UserService;

import java.security.Principal;

@RestController
@RequestMapping("/cart/recipes")
@CrossOrigin
@PreAuthorize("isAuthenticated()")
public class RecipeCartController
{
    private static final ShopRecipeRequestDto DEFAULT_SELECTION =
            new ShopRecipeRequestDto(null, null, null, null);

    private final RecipeCartService recipeCartService;
    private final UserService userService;

    public RecipeCartController(
            RecipeCartService recipeCartService,
            UserService userService)
    {
        this.recipeCartService = recipeCartService;
        this.userService = userService;
    }

    // The body is optional. Without it, the recipe's own servings are used.
    @PostMapping("/{id}")
    public ResponseEntity<RecipeCartResponseDto> addRecipe(
            @PathVariable
            @Positive(message = "Recipe ID must be greater than zero")
            int id,
            @Valid @RequestBody(required = false) ShopRecipeRequestDto request,
            Principal principal)
    {
        RecipeCartResponseDto response = recipeCartService.addRecipeToCart(
                getCurrentUserId(principal),
                id,
                request == null ? DEFAULT_SELECTION : request
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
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
