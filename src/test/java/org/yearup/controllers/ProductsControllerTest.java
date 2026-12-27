
package org.yearup.controllers;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.yearup.models.Product;
import org.yearup.service.ProductService;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ProductsController.class)
@Import(ProductsControllerTest.TestSecurityConfig.class)
class ProductsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductService productService;

    private Product bananas;
    private Product ginger;

    @TestConfiguration
    @EnableWebSecurity
    @EnableMethodSecurity
    static class TestSecurityConfig {

        @Bean
        SecurityFilterChain testSecurityFilterChain(
                HttpSecurity http) throws Exception {

            return http
                    .csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(auth ->
                            auth.anyRequest().permitAll())
                    .exceptionHandling(ex -> ex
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
    void setUp() {
        bananas = new Product();
        bananas.setProductId(1);
        bananas.setName("Organic Bananas");
        bananas.setPrice(new BigDecimal("3.99"));
        bananas.setCategoryId(1);
        bananas.setSubCategory("Fruit");
        bananas.setStock(100);
        bananas.setFeatured(true);

        ginger = new Product();
        ginger.setProductId(11);
        ginger.setName("Fresh Ginger");
        ginger.setPrice(new BigDecimal("1.99"));
        ginger.setCategoryId(1);
        ginger.setSubCategory("Aromatics");
        ginger.setStock(90);
        ginger.setFeatured(false);
    }

    // Public search must return featured and non-featured products.
    @Test
    void search_shouldReturnAllProducts_withoutAuthentication()
            throws Exception {

        when(productService.search(null, null, null, null))
                .thenReturn(List.of(bananas, ginger));

        mockMvc.perform(get("/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].featured").value(true))
                .andExpect(jsonPath("$[1].featured").value(false));

        verify(productService).search(null, null, null, null);
    }

    @Test
    void search_shouldAcceptCategoryParameter() throws Exception {

        when(productService.search(1, null, null, null))
                .thenReturn(List.of(bananas, ginger));

        mockMvc.perform(get("/products")
                        .param("cat", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].categoryId").value(1))
                .andExpect(jsonPath("$[1].categoryId").value(1));

        verify(productService).search(1, null, null, null);
    }

    @Test
    void search_shouldAcceptMinimumPrice() throws Exception {

        BigDecimal minPrice = new BigDecimal("3.00");

        when(productService.search(null, minPrice, null, null))
                .thenReturn(List.of(bananas));

        mockMvc.perform(get("/products")
                        .param("minPrice", "3.00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name")
                        .value("Organic Bananas"));

        verify(productService).search(null, minPrice, null, null);
    }

    @Test
    void search_shouldAcceptMaximumPrice() throws Exception {

        BigDecimal maxPrice = new BigDecimal("2.00");

        when(productService.search(null, null, maxPrice, null))
                .thenReturn(List.of(ginger));

        mockMvc.perform(get("/products")
                        .param("maxPrice", "2.00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name")
                        .value("Fresh Ginger"));

        verify(productService).search(null, null, maxPrice, null);
    }

    @Test
    void search_shouldAcceptSubCategory() throws Exception {

        when(productService.search(null, null, null, "Aromatics"))
                .thenReturn(List.of(ginger));

        mockMvc.perform(get("/products")
                        .param("subCategory", "Aromatics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].subCategory")
                        .value("Aromatics"));

        verify(productService)
                .search(null, null, null, "Aromatics");
    }

    @Test
    void search_shouldAcceptCombinedFilters() throws Exception {

        BigDecimal minPrice = new BigDecimal("1.00");
        BigDecimal maxPrice = new BigDecimal("3.00");

        when(productService.search(
                1, minPrice, maxPrice, "Aromatics"))
                .thenReturn(List.of(ginger));

        mockMvc.perform(get("/products")
                        .param("cat", "1")
                        .param("minPrice", "1.00")
                        .param("maxPrice", "3.00")
                        .param("subCategory", "Aromatics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].productId").value(11));

        verify(productService)
                .search(1, minPrice, maxPrice, "Aromatics");
    }

    @Test
    void search_shouldReturnEmptyArray_whenNoProductsMatch()
            throws Exception {

        when(productService.search(999, null, null, null))
                .thenReturn(List.of());

        mockMvc.perform(get("/products")
                        .param("cat", "999"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        verify(productService).search(999, null, null, null);
    }

    @Test
    void search_shouldReturn400_whenCategoryIsInvalid()
            throws Exception {

        mockMvc.perform(get("/products")
                        .param("cat", "abc"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(productService);
    }

    @Test
    void search_shouldReturn400_whenMinimumPriceIsInvalid()
            throws Exception {

        mockMvc.perform(get("/products")
                        .param("minPrice", "abc"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(productService);
    }

    @Test
    void search_shouldReturn400_whenMaximumPriceIsInvalid()
            throws Exception {

        mockMvc.perform(get("/products")
                        .param("maxPrice", "abc"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(productService);
    }
}
