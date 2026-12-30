package org.yearup.controllers;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import org.yearup.models.Product;
import org.yearup.models.ShoppingCart;
import org.yearup.models.ShoppingCartItem;
import org.yearup.models.User;
import org.yearup.service.ShoppingCartService;
import org.yearup.service.UserService;

import java.math.BigDecimal;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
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

    // ==========================================
    // TEST SECURITY CONFIGURATION
    // ==========================================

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

    // ==========================================
    // REUSABLE TEST HELPERS
    // ==========================================

    private void mockCustomer()
    {
        when(customer.getId()).thenReturn(1);

        when(userService.getByUserName("testcustomer"))
                .thenReturn(customer);
    }

    private void mockSecondCustomer()
    {
        when(secondCustomer.getId()).thenReturn(2);

        when(userService.getByUserName("testsecurity"))
                .thenReturn(secondCustomer);
    }

    // ==========================================
    // GET: RETRIEVE SHOPPING CART
    // ==========================================

    // Test 1: Return empty cart
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void getCart_shouldReturnEmptyCart() throws Exception
    {
        mockCustomer();

        when(shoppingCartService.getByUserId(1))
                .thenReturn(new ShoppingCart());

        mockMvc.perform(get("/cart"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.total").value(0));
    }

    // Test 2: Return populated cart
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void getCart_shouldReturnPopulatedCart() throws Exception
    {
        mockCustomer();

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

    // Test 3: Verify correct pricing
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void getCart_shouldReturnCorrectTotals() throws Exception
    {
        mockCustomer();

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

    // Test 4: Reject unauthenticated request
    @Test
    void getCart_shouldRejectUnauthenticatedUser() throws Exception
    {
        mockMvc.perform(get("/cart"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(userService, shoppingCartService);
    }

    // Test 5: Use authenticated user identity
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void getCart_shouldUseAuthenticatedUserId() throws Exception
    {
        mockCustomer();

        when(shoppingCartService.getByUserId(1))
                .thenReturn(populatedCart);

        mockMvc.perform(get("/cart"))
                .andExpect(status().isOk());

        verify(userService).getByUserName("testcustomer");
        verify(shoppingCartService).getByUserId(1);
        verifyNoMoreInteractions(shoppingCartService);
    }

    // Test 6: Ignore client-supplied user ID
    @Test
    @WithMockUser(username = "testsecurity", roles = "USER")
    void getCart_shouldIgnoreSuppliedUserId() throws Exception
    {
        mockSecondCustomer();

        when(shoppingCartService.getByUserId(2))
                .thenReturn(new ShoppingCart());

        mockMvc.perform(get("/cart").param("userId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());

        verify(shoppingCartService).getByUserId(2);

        verify(shoppingCartService, never())
                .getByUserId(1);
    }

    // Test 7: Allow authenticated admin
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

    // ==========================================
    // POST: ADD PRODUCT TO CART
    // ==========================================

    // Test 8: Successfully add product
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void addProduct_shouldReturnCreated() throws Exception
    {
        mockCustomer();

        when(shoppingCartService.addProduct(1, 1))
                .thenReturn(populatedCart);

        mockMvc.perform(post("/cart/products/1"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items['1'].quantity")
                        .value(2))
                .andExpect(jsonPath("$.total").value(13.95));

        verify(shoppingCartService).addProduct(1, 1);
    }

    // Test 9: Reject nonexistent product
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void addProduct_shouldReturnNotFound() throws Exception
    {
        mockCustomer();

        when(shoppingCartService.addProduct(1, 9999))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Product not found"
                ));

        mockMvc.perform(post("/cart/products/9999"))
                .andExpect(status().isNotFound());

        verify(shoppingCartService).addProduct(1, 9999);
    }

    // Test 10: Reject insufficient stock
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void addProduct_shouldReturnConflictForInsufficientStock()
            throws Exception
    {
        mockCustomer();

        when(shoppingCartService.addProduct(1, 1))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Insufficient product stock"
                ));

        mockMvc.perform(post("/cart/products/1"))
                .andExpect(status().isConflict());
    }

    // Test 11: Reject unauthenticated POST
    @Test
    void addProduct_shouldRejectUnauthenticatedUser()
            throws Exception
    {
        mockMvc.perform(post("/cart/products/1"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(userService, shoppingCartService);
    }

    // Test 12: Prevent adding products to another user's cart
    @Test
    @WithMockUser(username = "testsecurity", roles = "USER")
    void addProduct_shouldIgnoreSuppliedUserId() throws Exception
    {
        mockSecondCustomer();

        when(shoppingCartService.addProduct(2, 1))
                .thenReturn(populatedCart);

        mockMvc.perform(post("/cart/products/1")
                        .param("userId", "1"))
                .andExpect(status().isCreated());

        verify(shoppingCartService).addProduct(2, 1);

        verify(shoppingCartService, never())
                .addProduct(eq(1), anyInt());

        verifyNoMoreInteractions(shoppingCartService);
    }

    // ==========================================
    // PUT: UPDATE PRODUCT QUANTITY
    // ==========================================

    // Test 13: Successfully update quantity
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void updateProduct_shouldReturnUpdatedCart() throws Exception
    {
        mockCustomer();

        populatedCart.get(1).setQuantity(5);

        when(shoppingCartService.updateProduct(1, 1, 5))
                .thenReturn(populatedCart);

        mockMvc.perform(put("/cart/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "quantity": 5
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items['1'].quantity")
                        .value(5))
                .andExpect(jsonPath("$.items['1'].lineTotal")
                        .value(19.95))
                .andExpect(jsonPath("$.total").value(25.92));

        verify(shoppingCartService).updateProduct(1, 1, 5);
    }

    // Test 14: Reject zero quantity
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void updateProduct_shouldRejectZeroQuantity() throws Exception
    {
        mockMvc.perform(put("/cart/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity": 0}
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(userService, shoppingCartService);
    }

    // Test 15: Reject negative quantity
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void updateProduct_shouldRejectNegativeQuantity()
            throws Exception
    {
        mockMvc.perform(put("/cart/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity": -5}
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(userService, shoppingCartService);
    }

    // Test 16: Reject missing quantity
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void updateProduct_shouldRejectMissingQuantity()
            throws Exception
    {
        mockMvc.perform(put("/cart/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(userService, shoppingCartService);
    }

    // Test 17: Reject null quantity
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void updateProduct_shouldRejectNullQuantity() throws Exception
    {
        mockMvc.perform(put("/cart/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity": null}
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(userService, shoppingCartService);
    }

    // Test 18: Reject missing request body
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void updateProduct_shouldRejectMissingRequestBody()
            throws Exception
    {
        mockMvc.perform(put("/cart/products/1")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(userService, shoppingCartService);
    }

    // Test 19: Reject product not in cart
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void updateProduct_shouldReturnNotFound() throws Exception
    {
        mockCustomer();

        when(shoppingCartService.updateProduct(1, 9999, 5))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Product not found in cart"
                ));

        mockMvc.perform(put("/cart/products/9999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity": 5}
                                """))
                .andExpect(status().isNotFound());

        verify(shoppingCartService)
                .updateProduct(1, 9999, 5);
    }

    // Test 20: Reject quantity exceeding available stock
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void updateProduct_shouldReturnConflictForInsufficientStock()
            throws Exception
    {
        mockCustomer();

        when(shoppingCartService.updateProduct(1, 1, 101))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Insufficient product stock"
                ));

        mockMvc.perform(put("/cart/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity": 101}
                                """))
                .andExpect(status().isConflict());

        verify(shoppingCartService)
                .updateProduct(1, 1, 101);
    }

    // Test 21: Reject unauthenticated PUT
    @Test
    void updateProduct_shouldRejectUnauthenticatedUser()
            throws Exception
    {
        mockMvc.perform(put("/cart/products/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity": 5}
                                """))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(userService, shoppingCartService);
    }

    // Test 22: Prevent modifying another user's cart
    @Test
    @WithMockUser(username = "testsecurity", roles = "USER")
    void updateProduct_shouldIgnoreSuppliedUserId()
            throws Exception
    {
        mockSecondCustomer();

        populatedCart.get(1).setQuantity(5);

        when(shoppingCartService.updateProduct(2, 1, 5))
                .thenReturn(populatedCart);

        mockMvc.perform(put("/cart/products/1")
                        .param("userId", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity": 5}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items['1'].quantity")
                        .value(5));

        verify(shoppingCartService)
                .updateProduct(2, 1, 5);

        verify(shoppingCartService, never())
                .updateProduct(eq(1), anyInt(), anyInt());

        verifyNoMoreInteractions(shoppingCartService);
    }

    // ==========================================
    // DELETE: CLEAR SHOPPING CART
    // ==========================================

    // Test 23: Successfully clear cart
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void clearCart_shouldReturnEmptyCart() throws Exception
    {
        mockCustomer();

        when(shoppingCartService.clearCart(1))
                .thenReturn(new ShoppingCart());

        mockMvc.perform(delete("/cart"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.total").value(0));

        verify(shoppingCartService).clearCart(1);
    }

    // Test 24: Reject unauthenticated DELETE
    @Test
    void clearCart_shouldRejectUnauthenticatedUser()
            throws Exception
    {
        mockMvc.perform(delete("/cart"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(userService, shoppingCartService);
    }

    // Test 25: Prevent clearing another user's cart
    @Test
    @WithMockUser(username = "testsecurity", roles = "USER")
    void clearCart_shouldIgnoreSuppliedUserId() throws Exception
    {
        mockSecondCustomer();

        when(shoppingCartService.clearCart(2))
                .thenReturn(new ShoppingCart());

        mockMvc.perform(delete("/cart")
                        .param("userId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());

        verify(shoppingCartService).clearCart(2);

        verify(shoppingCartService, never())
                .clearCart(1);

        verifyNoMoreInteractions(shoppingCartService);
    }

    // ==========================================
    // AUTHENTICATED USER LOOKUP
    // ==========================================

    // Test 26: Reject authenticated identity missing from database
    @Test
    @WithMockUser(username = "deletedcustomer", roles = "USER")
    void getCart_shouldRejectMissingAuthenticatedUser()
            throws Exception
    {
        when(userService.getByUserName("deletedcustomer"))
                .thenReturn(null);

        mockMvc.perform(get("/cart"))
                .andExpect(status().isUnauthorized());

        verify(userService)
                .getByUserName("deletedcustomer");

        verifyNoInteractions(shoppingCartService);
    }

    // ==========================================
    // DELETE: REMOVE ONE PRODUCT
    // ==========================================

    // Test 27: Remove a product and return the updated cart
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void removeProduct_shouldReturnUpdatedCart() throws Exception
    {
        mockCustomer();

        when(shoppingCartService.removeProduct(1, 15))
                .thenReturn(populatedCart);

        mockMvc.perform(delete("/cart/products/15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items['1'].quantity").value(2))
                .andExpect(jsonPath("$.total").value(13.95));

        verify(shoppingCartService).removeProduct(1, 15);
        verify(shoppingCartService, never()).clearCart(anyInt());
    }

    // Test 28: Reject a product that is not in the cart
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void removeProduct_shouldReturnNotFound() throws Exception
    {
        mockCustomer();

        when(shoppingCartService.removeProduct(1, 9999))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Product not found in cart"
                ));

        mockMvc.perform(delete("/cart/products/9999"))
                .andExpect(status().isNotFound());
    }

    // Test 29: Reject an ID that is not a number
    @Test
    @WithMockUser(username = "testcustomer", roles = "USER")
    void removeProduct_shouldRejectInvalidId() throws Exception
    {
        mockMvc.perform(delete("/cart/products/abc"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(shoppingCartService);
    }

    // Test 30: Reject an unauthenticated request
    @Test
    void removeProduct_shouldRejectUnauthenticatedUser() throws Exception
    {
        mockMvc.perform(delete("/cart/products/1"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(userService, shoppingCartService);
    }

    // Test 31: Never change another customer's cart
    @Test
    @WithMockUser(username = "testsecurity", roles = "USER")
    void removeProduct_shouldIgnoreSuppliedUserId() throws Exception
    {
        mockSecondCustomer();

        when(shoppingCartService.removeProduct(2, 1))
                .thenReturn(new ShoppingCart());

        mockMvc.perform(delete("/cart/products/1").param("userId", "1"))
                .andExpect(status().isOk());

        verify(shoppingCartService).removeProduct(2, 1);
        verifyNoMoreInteractions(shoppingCartService);
    }
}
