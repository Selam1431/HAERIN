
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
import org.yearup.exception.ProductDeletionConflictException;
import org.yearup.models.Product;
import org.yearup.service.ProductService;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@WebMvcTest(ProductsController.class)
@Import(ProductsControllerTest.TestSecurityConfig.class)
class ProductsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductService productService;

    private Product bananas;
    private Product ginger;
    private static final String VALID_PRODUCT_JSON = """
        {
            "name": "Organic Bananas",
            "price": 3.99,
            "categoryId": 1,
            "description": "Fresh organic bananas",
            "subCategory": "Fruit",
            "stock": 150,
            "imageUrl": "bananas.jpg",
            "featured": true
        }
        """;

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
    @Test
    @WithMockUser(roles = "ADMIN")
    void update_shouldAllowAdminToUpdateStock() throws Exception
    {
        bananas.setStock(150);

        when(productService.getById(1))
                .thenReturn(bananas);

        when(productService.update(eq(1), any(Product.class)))
                .thenReturn(bananas);

        mockMvc.perform(put("/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PRODUCT_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(150))
                .andExpect(jsonPath("$.productId").value(1));

        verify(productService).update(
                eq(1),
                argThat(product -> product.getStock() == 150)
        );
    }
    @Test
    @WithMockUser(roles = "ADMIN")
    void update_shouldRejectNegativeStock() throws Exception
    {
        String invalidJson = VALID_PRODUCT_JSON
                .replace("\"stock\": 150", "\"stock\": -10");

        mockMvc.perform(put("/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(productService);
    }
    @Test
    @WithMockUser(roles = "USER")
    void update_shouldRejectCustomer() throws Exception
    {
        mockMvc.perform(put("/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PRODUCT_JSON))
                .andExpect(status().isForbidden());

        verifyNoInteractions(productService);
    }
    @Test
    void update_shouldRejectUnauthenticatedUser() throws Exception
    {
        mockMvc.perform(put("/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PRODUCT_JSON))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(productService);
    }
    @Test
    @WithMockUser(roles = "ADMIN")
    void update_shouldReturn404ForMissingProduct() throws Exception
    {
        when(productService.getById(9999))
                .thenReturn(null);

        mockMvc.perform(put("/products/9999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PRODUCT_JSON))
                .andExpect(status().isNotFound());

        verify(productService, never())
                .update(anyInt(), any(Product.class));
    }
    @Test
    @WithMockUser(roles = "ADMIN")
    void create_shouldAllowAdminToCreateProduct() throws Exception
    {
        when(productService.create(any(Product.class)))
                .thenReturn(bananas);

        mockMvc.perform(post("/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PRODUCT_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.productId").value(1))
                .andExpect(jsonPath("$.name").value("Organic Bananas"));

        verify(productService).create(any(Product.class));
    }
    @Test
    @WithMockUser(roles = "ADMIN")
    void create_shouldRejectNegativeStock() throws Exception
    {
        String invalidJson = VALID_PRODUCT_JSON
                .replace("\"stock\": 150", "\"stock\": -10");

        mockMvc.perform(post("/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(productService);
    }
    @Test
    @WithMockUser(roles = "ADMIN")
    void create_shouldRejectBlankName() throws Exception
    {
        String invalidJson = VALID_PRODUCT_JSON
                .replace("\"Organic Bananas\"", "\"   \"");

        mockMvc.perform(post("/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(productService);
    }
    @Test
    @WithMockUser(roles = "ADMIN")
    void create_shouldRejectNegativePrice() throws Exception
    {
        String invalidJson = VALID_PRODUCT_JSON
                .replace("\"price\": 3.99", "\"price\": -3.99");

        mockMvc.perform(post("/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(productService);
    }
    @Test
    @WithMockUser(roles = "ADMIN")
    void create_shouldRejectNonexistentCategory() throws Exception
    {
        String invalidJson = VALID_PRODUCT_JSON
                .replace("\"categoryId\": 1", "\"categoryId\": 9999");

        when(productService.create(any(Product.class)))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Category does not exist"
                ));

        mockMvc.perform(post("/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest());

        verify(productService).create(
                argThat(product -> product.getCategoryId() == 9999)
        );
    }
    @Test
    @WithMockUser(roles = "USER")
    void create_shouldRejectCustomer() throws Exception
    {
        mockMvc.perform(post("/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PRODUCT_JSON))
                .andExpect(status().isForbidden());

        verifyNoInteractions(productService);
    }
    @Test
    void create_shouldRejectUnauthenticatedUser() throws Exception
    {
        mockMvc.perform(post("/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_PRODUCT_JSON))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(productService);
    }
    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_shouldAllowAdminToDeleteProduct() throws Exception
    {
        when(productService.getById(1))
                .thenReturn(bananas);

        mockMvc.perform(delete("/products/1"))
                .andExpect(status().isNoContent());

        verify(productService).delete(1);
    }
    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_shouldReturn404ForMissingProduct() throws Exception
    {
        when(productService.getById(9999))
                .thenReturn(null);

        mockMvc.perform(delete("/products/9999"))
                .andExpect(status().isNotFound());

        verify(productService, never()).delete(anyInt());
    }
    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_shouldReturn409WithOnlyTheSafeReason() throws Exception
    {
        when(productService.getById(1)).thenReturn(bananas);
        doThrow(new ProductDeletionConflictException("Used by: orders",
                new IllegalStateException("internal SQL detail")))
                .when(productService).delete(1);

        mockMvc.perform(delete("/products/1"))
                .andExpect(status().isConflict())
                .andExpect(content().string("{\"status\":409,"
                        + "\"error\":\"Conflict\","
                        + "\"message\":\"Used by: orders\"}"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void delete_shouldRejectCustomer() throws Exception
    {
        mockMvc.perform(delete("/products/1"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(productService);
    }
    @Test
    void delete_shouldRejectUnauthenticatedUser() throws Exception
    {
        mockMvc.perform(delete("/products/1"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(productService);
    }
    @Test
    void getById_shouldReturnProductWithoutAuthentication() throws Exception
    {
        when(productService.getById(1))
                .thenReturn(bananas);

        mockMvc.perform(get("/products/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(1))
                .andExpect(jsonPath("$.name").value("Organic Bananas"))
                .andExpect(jsonPath("$.stock").value(100));

        verify(productService).getById(1);
    }
    @Test
    void getById_shouldReturn404ForMissingProduct() throws Exception
    {
        when(productService.getById(9999))
                .thenReturn(null);

        mockMvc.perform(get("/products/9999"))
                .andExpect(status().isNotFound());

        verify(productService).getById(9999);
    }
}
