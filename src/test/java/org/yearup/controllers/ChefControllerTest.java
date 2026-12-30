package org.yearup.controllers;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.yearup.models.Diet;
import org.yearup.models.User;
import org.yearup.models.dto.ChefCriteriaDto;
import org.yearup.models.dto.ChefRequestDto;
import org.yearup.service.ChefService;
import org.yearup.service.UserService;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ChefController.class)
@Import(RecipeApiTestSecurity.class)
@WithMockUser(username = "customer1")
class ChefControllerTest
{
    @Autowired
    private MockMvc mockMvc;
    @MockitoBean
    private ChefService chefService;
    @MockitoBean
    private UserService userService;

    @BeforeEach
    void setUp()
    {
        when(userService.getByUserName("customer1"))
                .thenReturn(new User(3, "customer1", "unused", "ROLE_USER"));
    }

    private ResultActions send(String body) throws Exception
    {
        return mockMvc.perform(post("/chef/discover")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void request_shouldUseTheLoggedInUserAndDefaults() throws Exception
    {
        send("{\"message\": \" noodles \", \"criteria\": {\"diets\": [\"VEGAN\"]}}")
                .andExpect(status().isOk());

        var request = ArgumentCaptor.forClass(ChefRequestDto.class);
        verify(chefService).discover(eq(3), request.capture());
        assertEquals("noodles", request.getValue().message());
        assertEquals(6, request.getValue().limit());
        assertEquals(List.of(Diet.VEGAN), request.getValue().criteria().diets());
        assertEquals(List.of(), request.getValue().criteria().countryIds());
    }

    @Test
    void emptyObject_shouldBeValid() throws Exception
    {
        send("{}").andExpect(status().isOk());
        verify(chefService).discover(3,
                new ChefRequestDto("", ChefCriteriaDto.EMPTY, 6));
    }

    // A misspelled or unknown field could be a lost restriction.
    @ParameterizedTest
    @ValueSource(strings = {
            "{\"userId\": 1}",
            "{\"criteria\": {\"excludeTags\": [\"PORK\"]}}",
            "{\"criteria\": {\"includedIngredients\": [{\"anyOf\": [1], \"x\": 1}]}}",
            "{\"criteria\": {\"includedIngredients\": [{\"anyOf\": []}]}}",
            "{\"criteria\": {\"includedIngredients\": [null]}}",
            "{\"criteria\": {\"excludedTags\": [\"KIWI\"]}}",
            "{\"criteria\": {\"excludedTags\": [null]}}",
            "{\"criteria\": {\"maxBudget\": 0}}",
            "{\"criteria\": {\"maxBudget\": 1.234}}",
            "{\"criteria\": {\"maxBudget\": 10001}}",
            "{\"criteria\": {\"servings\": 2.5}}",
            "{\"criteria\": {\"servings\": 101}}",
            "{\"criteria\": {\"maxTotalMinutes\": 0}}",
            "{\"criteria\": {\"maxSpiceLevel\": 6}}",
            "{\"criteria\": {\"countryIds\": [-1]}}",
            "{\"criteria\": {\"confirmedIngredientIds\": [\"1 OR 1=1\"]}}",
            "{\"limit\": 0}", "{\"limit\": 11}", "[]", "x"})
    void invalidRequests_shouldBeRejected(String body) throws Exception
    {
        send(body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(content().string(not(containsString("org.yearup"))));
        verifyNoInteractions(chefService);
    }

    @Test
    void longMessages_shouldBeRejectedWithoutEchoingThem() throws Exception
    {
        send("{\"message\": \"" + "a".repeat(301) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "The message can have up to 300 characters"));
        send("{\"message\": \"" + "a".repeat(40_000) + "\"}")
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.status").value(413));
        verifyNoInteractions(chefService);
    }

    @Test
    @WithAnonymousUser
    void anonymousUsers_shouldReceive401() throws Exception
    {
        send("{}").andExpect(status().isUnauthorized());
        verifyNoInteractions(chefService);
    }

    @Test
    @WithMockUser(username = "deleted")
    void deletedAccount_shouldReceive401() throws Exception
    {
        send("{}").andExpect(status().isUnauthorized());
        verifyNoInteractions(chefService);
    }

    @Test
    void unexpectedFailure_shouldHideItsDetails() throws Exception
    {
        when(chefService.discover(anyInt(), any()))
                .thenThrow(new IllegalStateException("SELECT secret"));

        send("{}").andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("secret"))));
    }
}
