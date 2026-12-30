package org.yearup.controllers;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.ShoppingCart;
import org.yearup.models.User;
import org.yearup.models.dto.RecipeCartResponseDto;
import org.yearup.models.dto.ShopRecipeRequestDto;
import org.yearup.service.RecipeCartService;
import org.yearup.service.UserService;

import java.math.BigDecimal;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(RecipeCartController.class)
@Import(RecipeApiTestSecurity.class)
class RecipeCartControllerTest
{
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RecipeCartService recipeCartService;

    @MockitoBean
    private UserService userService;

    @BeforeEach
    void setUp()
    {
        when(userService.getByUserName("customer1"))
                .thenReturn(new User(3, "customer1", "unused", "ROLE_USER"));
        when(recipeCartService.addRecipeToCart(anyInt(), anyInt(), any()))
                .thenReturn(new RecipeCartResponseDto(1, "Bibimbap", 4, 6,
                        List.of(new RecipeCartResponseDto.AddedItem(3,
                                "Ground beef", new BigDecimal("450.00"), "G",
                                3, "Ground Beef 500g",
                                new BigDecimal("500.00"), 1,
                                new BigDecimal("7.99"),
                                new BigDecimal("7.99"))),
                        new BigDecimal("7.99"), List.of(), List.of(),
                        List.of(new RecipeCartResponseDto.SkippedIngredient(
                                47, "Salt", new BigDecimal("4.50"), "G")),
                        List.of(), new ShoppingCart()));
    }

    // ==========================================
    // AUTHENTICATION
    // ==========================================

    @Test
    void addRecipe_shouldReturn401_whenNotAuthenticated() throws Exception
    {
        mockMvc.perform(post("/cart/recipes/1"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(recipeCartService);
    }

    @Test
    @WithMockUser(username = "deleted")
    void addRecipe_shouldReturn401_whenAccountNoLongerExists() throws Exception
    {
        mockMvc.perform(post("/cart/recipes/1"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(recipeCartService);
    }

    // ==========================================
    // SUCCESS
    // ==========================================

    @Test
    @WithMockUser(username = "customer1")
    void addRecipe_shouldReturn201WithAllSections() throws Exception
    {
        mockMvc.perform(post("/cart/recipes/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"servings": 6,
                                 "excludedIngredientIds": [10],
                                 "includedOptionalIngredientIds": [13],
                                 "includedStapleIngredientIds": [47]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.requestedServings").value(6))
                .andExpect(jsonPath("$.addedItems[0].packagesAdded").value(1))
                .andExpect(jsonPath("$.addedSubtotal").value(7.99))
                .andExpect(jsonPath("$.unconfirmedStaples[0].name")
                        .value("Salt"))
                .andExpect(jsonPath("$.excluded", hasSize(0)))
                .andExpect(jsonPath("$.optionalNotIncluded", hasSize(0)))
                .andExpect(jsonPath("$.unavailable", hasSize(0)))
                .andExpect(jsonPath("$.cart.items").exists());

        verify(recipeCartService).addRecipeToCart(3, 1,
                new ShopRecipeRequestDto(6, List.of(10), List.of(13),
                        List.of(47)));
    }

    @Test
    @WithMockUser(username = "customer1")
    void addRecipe_shouldUseDefaults_whenBodyIsMissingOrEmpty()
            throws Exception
    {
        mockMvc.perform(post("/cart/recipes/1"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/cart/recipes/1")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isCreated());

        verify(recipeCartService, times(2)).addRecipeToCart(3, 1,
                new ShopRecipeRequestDto(null, null, null, null));
    }

    @Test
    @WithMockUser(username = "customer1")
    void addRecipe_shouldIgnoreClientSuppliedIdentityAndPrices()
            throws Exception
    {
        mockMvc.perform(post("/cart/recipes/1?userId=99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId": 99, "price": 0.01, "total": 0}
                                """))
                .andExpect(status().isCreated());

        verify(recipeCartService).addRecipeToCart(3, 1,
                new ShopRecipeRequestDto(null, null, null, null));
    }

    // ==========================================
    // VALIDATION
    // ==========================================

    @ParameterizedTest
    @WithMockUser(username = "customer1")
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            {"servings": 0}                          | Servings must be from 1 to 100
            {"servings": -1}                         | Servings must be from 1 to 100
            {"servings": 101}                        | Servings must be from 1 to 100
            {"excludedIngredientIds": [0]}           | Ingredient IDs must be greater than zero
            {"excludedIngredientIds": [null]}        | Ingredient IDs cannot be null
            {"includedOptionalIngredientIds": [-2]}  | Ingredient IDs must be greater than zero
            {"includedStapleIngredientIds": [0]}     | Ingredient IDs must be greater than zero
            {"includedStapleIngredientIds": [47.5]}  | The request body is not valid JSON for this operation
            {"servings": 2.5}                        | The request body is not valid JSON for this operation
            {"excludedIngredientIds": [10.7]}        | The request body is not valid JSON for this operation
            {"servings": "many"}                     | The request body is not valid JSON for this operation
            {"servings": 99999999999}                | The request body is not valid JSON for this operation
            {"servings":                             | The request body is not valid JSON for this operation
            """)
    void addRecipe_shouldRejectInvalidBodies(String body, String message)
            throws Exception
    {
        mockMvc.perform(post("/cart/recipes/1")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(message));

        verifyNoInteractions(recipeCartService);
    }

    @Test
    @WithMockUser(username = "customer1")
    void addRecipe_shouldRejectInvalidRecipeId() throws Exception
    {
        mockMvc.perform(post("/cart/recipes/0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Recipe ID must be greater than zero"));
    }

    @Test
    @WithMockUser(username = "customer1")
    void addRecipe_shouldReturn415_forOtherContentTypes() throws Exception
    {
        mockMvc.perform(post("/cart/recipes/1")
                        .contentType(MediaType.TEXT_PLAIN).content("servings"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.status").value(415));
    }

    // ==========================================
    // SAFE ERRORS
    // ==========================================

    @Test
    @WithMockUser(username = "customer1")
    void addRecipe_shouldReturnServiceReason() throws Exception
    {
        when(recipeCartService.addRecipeToCart(anyInt(), eq(2), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT,
                        "Insufficient stock for: Garlic"));

        mockMvc.perform(post("/cart/recipes/2"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Insufficient stock for: Garlic"));
    }

    @Test
    @WithMockUser(username = "customer1")
    void addRecipe_shouldHideDatabaseDetails() throws Exception
    {
        when(recipeCartService.addRecipeToCart(anyInt(), eq(2), any()))
                .thenThrow(new CannotAcquireLockException("Deadlock SQL"));
        when(recipeCartService.addRecipeToCart(anyInt(), eq(3), any()))
                .thenThrow(new DataIntegrityViolationException("fk SQL"));

        for (int recipeId : new int[]{2, 3})
        {
            mockMvc.perform(post("/cart/recipes/" + recipeId))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message",
                            containsString("Please try again")))
                    .andExpect(content().string(not(containsString("SQL"))));
        }
    }
}
