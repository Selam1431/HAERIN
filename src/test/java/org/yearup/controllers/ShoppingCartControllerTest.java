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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.yearup.models.Product;
import org.yearup.models.ShoppingCart;
import org.yearup.models.ShoppingCartItem;
import org.yearup.models.User;
import org.yearup.service.ShoppingCartService;
import org.yearup.service.UserService;

import java.math.BigDecimal;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ShoppingCartController.class)
@Import(ShoppingCartControllerTest.TestSecurityConfig.class)
class ShoppingCartControllerTest
{
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ShoppingCartService shoppingCartService;

    @MockitoBean
    private UserService userService;

    private User customer;
    private User secondCustomer;
    private ShoppingCart populatedCart;

    @TestConfiguration
    @EnableWebSecurity
    @EnableMethodSecurity
    static class TestSecurityConfig
    {
        @Bean
        SecurityFilterChain securityFilterChain(HttpSecurity http)
                throws Exception
        {
            http
                    .csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(auth ->
                            auth.anyRequest().permitAll())
                    .exceptionHandling(exception -> exception
                            .authenticationEntryPoint(
                                    (request, response, ex) ->
                                            response.sendError(401))
                            .accessDeniedHandler(
                                    (request, response, ex) ->
                                            response.sendError(403)));

            return http.build();
        }
    }

    @BeforeEach
    void setUp()
    {
        customer = mock(User.class);
        secondCustomer = mock(User.class);

        Product bananas = new Product();
        bananas.setProductId(1);
        bananas.setName("Organic Bananas");
        bananas.setPrice(new BigDecimal("3.99"));
        bananas.setStock(100);

        Product ginger = new Product();
        ginger.setProductId(11);
        ginger.setName("Fresh Ginger");
        ginger.setPrice(new BigDecimal("1.99"));
        ginger.setStock(90);

        ShoppingCartItem bananaItem = new ShoppingCartItem();
        bananaItem.setProduct(bananas);
        bananaItem.setQuantity(2);

        ShoppingCartItem gingerItem = new ShoppingCartItem();
        gingerItem.setProduct(ginger);
        gingerItem.setQuantity(3);

        populatedCart = new ShoppingCart();
        populatedCart.add(bananaItem);
        populatedCart.add(gingerItem);
    }

    // Test 1: Authenticated customer with an empty cart
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void getCart_shouldReturnEmptyCart() throws Exception
    {
        when(customer.getId()).thenReturn(1);

        when(userService.getByUserName("testcustomer"))
                .thenReturn(customer);

        when(shoppingCartService.getByUserId(1))
                .thenReturn(new ShoppingCart());

        mockMvc.perform(get("/cart"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.total").value(0));
    }

    // Test 2: Authenticated customer with products
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void getCart_shouldReturnPopulatedCart() throws Exception
    {
        when(customer.getId()).thenReturn(1);

        when(userService.getByUserName("testcustomer"))
                .thenReturn(customer);

        when(shoppingCartService.getByUserId(1))
                .thenReturn(populatedCart);

        mockMvc.perform(get("/cart"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items['1'].product.name")
                        .value("Organic Bananas"))
                .andExpect(jsonPath("$.items['1'].quantity")
                        .value(2))
                .andExpect(jsonPath("$.items['11'].product.name")
                        .value("Fresh Ginger"))
                .andExpect(jsonPath("$.items['11'].quantity")
                        .value(3));
    }

    // Test 3: Verify pricing in the JSON response
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void getCart_shouldReturnCorrectTotals() throws Exception
    {
        when(customer.getId()).thenReturn(1);

        when(userService.getByUserName("testcustomer"))
                .thenReturn(customer);

        when(shoppingCartService.getByUserId(1))
                .thenReturn(populatedCart);

        mockMvc.perform(get("/cart"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items['1'].lineTotal")
                        .value(7.98))
                .andExpect(jsonPath("$.items['11'].lineTotal")
                        .value(5.97))
                .andExpect(jsonPath("$.total").value(13.95));
    }

    // Test 4: Reject unauthenticated requests
    @Test
    void getCart_shouldRejectUnauthenticatedUser() throws Exception
    {
        mockMvc.perform(get("/cart"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(userService, shoppingCartService);
    }

    // Test 5: Retrieve cart using authenticated identity
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void getCart_shouldUseAuthenticatedUserId() throws Exception
    {
        when(customer.getId()).thenReturn(1);

        when(userService.getByUserName("testcustomer"))
                .thenReturn(customer);

        when(shoppingCartService.getByUserId(1))
                .thenReturn(populatedCart);

        mockMvc.perform(get("/cart"))
                .andExpect(status().isOk());

        verify(userService).getByUserName("testcustomer");
        verify(shoppingCartService).getByUserId(1);
        verifyNoMoreInteractions(shoppingCartService);
    }

    // Test 6: Ignore attempts to access another user's cart
    @Test
    @WithMockUser(username = "testsecurity", roles = "USER")
    void getCart_shouldIgnoreSuppliedUserId() throws Exception
    {
        when(secondCustomer.getId()).thenReturn(2);

        when(userService.getByUserName("testsecurity"))
                .thenReturn(secondCustomer);

        when(shoppingCartService.getByUserId(2))
                .thenReturn(new ShoppingCart());

        mockMvc.perform(get("/cart").param("userId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());

        verify(shoppingCartService).getByUserId(2);
        verify(shoppingCartService, never()).getByUserId(1);
    }

    // Test 7: Admin can access their own cart
    @Test
    @WithMockUser(username = "testadmin", roles = "ADMIN")
    void getCart_shouldAllowAuthenticatedAdmin() throws Exception
    {
        User admin = mock(User.class);

        when(admin.getId()).thenReturn(3);

        when(userService.getByUserName("testadmin"))
                .thenReturn(admin);

        when(shoppingCartService.getByUserId(3))
                .thenReturn(new ShoppingCart());

        mockMvc.perform(get("/cart"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());

        verify(shoppingCartService).getByUserId(3);
    }
}