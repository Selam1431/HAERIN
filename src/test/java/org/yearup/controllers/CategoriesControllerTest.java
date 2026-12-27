
package org.yearup.controllers;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.Category;
import org.yearup.service.CategoryService;
import org.yearup.service.ProductService;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
@WebMvcTest(CategoriesController.class)
@Import(CategoriesControllerTest.TestSecurityConfig.class)
class CategoriesControllerTest
{
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CategoryService categoryService;

    @MockitoBean
    private ProductService productService;

    private Category category;

    private static final String VALID_JSON = """
            {
                "name": "Fresh Market",
                "description": "Fresh ingredients"
            }
            """;

    @TestConfiguration
    @EnableMethodSecurity
    @EnableWebSecurity
    static class TestSecurityConfig
    {
        @Bean
        SecurityFilterChain testSecurityFilterChain(
                HttpSecurity http) throws Exception
        {
            return http
                    .csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(auth ->
                            auth.anyRequest().permitAll())
                    .exceptionHandling(errors -> errors
                            .authenticationEntryPoint(
                                    (request, response, exception) ->
                                            response.sendError(401))
                            .accessDeniedHandler(
                                    (request, response, exception) ->
                                            response.sendError(403)))
                    .build();
        }
    }

    @BeforeEach
    void setUp()
    {
        category = new Category();
        category.setCategoryId(1);
        category.setName("Fresh Market");
        category.setDescription("Fresh ingredients");
    }

    // Test 1: Public category list
    @Test
    void getAll_shouldReturn200() throws Exception
    {
        when(categoryService.getAllCategories())
                .thenReturn(List.of(category));

        mockMvc.perform(get("/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name")
                        .value("Fresh Market"));

        verify(categoryService).getAllCategories();
    }

    // Test 2: Retrieve existing category
    @Test
    void getById_shouldReturn200() throws Exception
    {
        when(categoryService.getById(1))
                .thenReturn(category);

        mockMvc.perform(get("/categories/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryId").value(1))
                .andExpect(jsonPath("$.name")
                        .value("Fresh Market"));
    }

    // Test 3: Retrieve nonexistent category
    @Test
    void getById_shouldReturn404() throws Exception
    {
        when(categoryService.getById(9999))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND));

        mockMvc.perform(get("/categories/9999"))
                .andExpect(status().isNotFound());
    }

    // Test 4: Retrieve products by category
    @Test
    void getProductsByCategory_shouldReturn200() throws Exception
    {
        when(categoryService.getById(1))
                .thenReturn(category);

        when(productService.listByCategoryId(1))
                .thenReturn(List.of());

        mockMvc.perform(get("/categories/1/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        verify(categoryService).getById(1);
        verify(productService).listByCategoryId(1);
    }

    // Test 5: Admin creates category
    @Test
    @WithMockUser(roles = "ADMIN")
    void create_shouldReturn201_whenAdmin() throws Exception
    {
        when(categoryService.create(any(Category.class)))
                .thenReturn(category);

        mockMvc.perform(post("/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.categoryId").value(1))
                .andExpect(jsonPath("$.name")
                        .value("Fresh Market"));

        verify(categoryService).create(any(Category.class));
    }

    // Test 6: Admin updates category
    @Test
    @WithMockUser(roles = "ADMIN")
    void update_shouldReturn200_whenAdmin() throws Exception
    {
        when(categoryService.update(eq(1), any(Category.class)))
                .thenReturn(category);

        mockMvc.perform(put("/categories/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name")
                        .value("Fresh Market"));

        verify(categoryService).update(eq(1), any(Category.class));
    }

    // Test 7: Admin deletes category
    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_shouldReturn204_whenAdmin() throws Exception
    {
        mockMvc.perform(delete("/categories/1"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(categoryService).delete(1);
    }

    // Test 8: Reject blank category name
    @Test
    @WithMockUser(roles = "ADMIN")
    void create_shouldReturn400_whenNameIsBlank() throws Exception
    {
        String invalidJson = """
                {
                    "name": "   ",
                    "description": "Invalid category"
                }
                """;

        mockMvc.perform(post("/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(categoryService);
    }

    // Test 9: Reject name longer than 100 characters
    @Test
    @WithMockUser(roles = "ADMIN")
    void create_shouldReturn400_whenNameIsTooLong() throws Exception
    {
        String invalidJson = """
                {
                    "name": "%s",
                    "description": "Invalid category"
                }
                """.formatted("A".repeat(101));

        mockMvc.perform(post("/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(categoryService);
    }

    // Test 10: Update nonexistent category
    @Test
    @WithMockUser(roles = "ADMIN")
    void update_shouldReturn404_whenNotFound() throws Exception
    {
        when(categoryService.update(eq(9999), any(Category.class)))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND));

        mockMvc.perform(put("/categories/9999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isNotFound());
    }

    // Test 11: Delete nonexistent category
    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_shouldReturn404_whenNotFound() throws Exception
    {
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND))
                .when(categoryService).delete(9999);

        mockMvc.perform(delete("/categories/9999"))
                .andExpect(status().isNotFound());
    }

    // Test 12: Prevent deletion of category containing products
    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_shouldReturn409_whenProductsExist() throws Exception
    {
        doThrow(new ResponseStatusException(HttpStatus.CONFLICT))
                .when(categoryService).delete(1);

        mockMvc.perform(delete("/categories/1"))
                .andExpect(status().isConflict());
    }

    // Test 13: Unauthenticated user cannot create
    @Test
    void create_shouldReturn401_whenUnauthenticated() throws Exception
    {
        mockMvc.perform(post("/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(categoryService);
    }

    // Test 14: Unauthenticated user cannot update
    @Test
    void update_shouldReturn401_whenUnauthenticated() throws Exception
    {
        mockMvc.perform(put("/categories/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(categoryService);
    }

    // Test 15: Unauthenticated user cannot delete
    @Test
    void delete_shouldReturn401_whenUnauthenticated() throws Exception
    {
        mockMvc.perform(delete("/categories/1"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(categoryService);
    }

    // Test 16: Regular customer cannot create
    @Test
    @WithMockUser(roles = "USER")
    void create_shouldReturn403_whenCustomer() throws Exception
    {
        mockMvc.perform(post("/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isForbidden());

        verifyNoInteractions(categoryService);
    }

    // Test 17: Regular customer cannot update
    @Test
    @WithMockUser(roles = "USER")
    void update_shouldReturn403_whenCustomer() throws Exception
    {
        mockMvc.perform(put("/categories/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isForbidden());

        verifyNoInteractions(categoryService);
    }

    // Test 18: Regular customer cannot delete
    @Test
    @WithMockUser(roles = "USER")
    void delete_shouldReturn403_whenCustomer() throws Exception
    {
        mockMvc.perform(delete("/categories/1"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(categoryService);
    }
}
