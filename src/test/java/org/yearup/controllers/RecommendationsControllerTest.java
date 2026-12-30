package org.yearup.controllers;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.yearup.models.DietaryTag;
import org.yearup.models.User;
import org.yearup.models.dto.RecipeSelectionDto;
import org.yearup.models.dto.RecommendationFilterDto;
import org.yearup.service.ExplanationService;
import org.yearup.service.MissingIngredientsService;
import org.yearup.service.RecommendationService;
import org.yearup.service.UserService;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(RecommendationsController.class)
@Import(RecipeApiTestSecurity.class)
@WithMockUser(username = "customer1")
class RecommendationsControllerTest
{
    private static final String FINGERPRINT = "a".repeat(64);

    @Autowired
    private MockMvc mockMvc;
    @MockitoBean
    private RecommendationService recommendationService;
    @MockitoBean
    private MissingIngredientsService missingIngredientsService;
    @MockitoBean
    private ExplanationService explanationService;
    @MockitoBean
    private UserService userService;

    @BeforeEach
    void setUp()
    {
        when(userService.getByUserName("customer1"))
                .thenReturn(new User(3, "customer1", "unused", "ROLE_USER"));
    }

    @Test
    @WithMockUser(username = "deleted")
    void deletedAccount_shouldReturn401() throws Exception
    {
        mockMvc.perform(get("/cart/recommendations"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(recommendationService);
    }

    @Test
    void recommend_shouldUseTheLoggedInUserAndIgnoreOtherUserIds()
            throws Exception
    {
        mockMvc.perform(get("/cart/recommendations")
                        .param("servings", "6").param("limit", "2")
                        .param("excludeTags", "PORK,PEANUT")
                        .param("confirmedIngredientIds", "10,47")
                        .param("userId", "99"))
                .andExpect(status().isOk());

        verify(recommendationService).recommend(3, new RecommendationFilterDto(
                6, List.of(DietaryTag.PORK, DietaryTag.PEANUT),
                List.of(10, 47), 2));
    }

    @ParameterizedTest
    @CsvSource({"servings,0", "servings,101", "servings,2.5", "limit,0",
            "limit,21", "excludeTags,NUTS", "confirmedIngredientIds,-1",
            "confirmedIngredientIds,abc"})
    void recommend_shouldRejectInvalidParameters(String name, String value)
            throws Exception
    {
        mockMvc.perform(get("/cart/recommendations").param(name, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
        verifyNoInteractions(recommendationService);
    }

    @Test
    void getRecommendation_shouldPassTheSelection() throws Exception
    {
        mockMvc.perform(get("/cart/recommendations/7")
                        .param("includedStapleIngredientIds", "47"))
                .andExpect(status().isOk());

        verify(recommendationService).getRecommendation(3, 7,
                new RecipeSelectionDto(null, null, null, List.of(47)));
        mockMvc.perform(get("/cart/recommendations/0"))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"quoteFingerprint\": \"short\"}",
            "{\"quoteFingerprint\": \"%s\", \"servings\": 2.5}",
            "{\"quoteFingerprint\": \"%s\", \"servings\": 0}",
            "{\"quoteFingerprint\": \"%s\", \"confirmedIngredientIds\": [null]}",
            "not json"})
    void addMissing_shouldRejectInvalidBodies(String body) throws Exception
    {
        mockMvc.perform(post("/cart/recipes/1/missing")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("%s", FINGERPRINT)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(missingIngredientsService);
    }

    @Test
    void addMissing_shouldRequireABody() throws Exception
    {
        mockMvc.perform(post("/cart/recipes/1/missing"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void explain_shouldWorkWithoutABody() throws Exception
    {
        mockMvc.perform(post("/cart/recommendations/7/explanation"))
                .andExpect(status().isOk());
        verify(explanationService).explain(3, 7, RecipeSelectionDto.DEFAULTS);
    }

    @Test
    void unexpectedFailure_shouldHideItsDetails() throws Exception
    {
        when(recommendationService.recommend(anyInt(), any()))
                .thenThrow(new IllegalStateException("SELECT secret"));

        mockMvc.perform(get("/cart/recommendations"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(
                        org.hamcrest.Matchers.not(containsString("secret"))));
    }
}
