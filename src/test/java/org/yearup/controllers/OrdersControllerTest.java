package org.yearup.controllers;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.test.context.support.WithMockUser;

import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import org.yearup.models.User;
import org.yearup.models.dto.OrderResponseDto;
import org.yearup.models.dto.OrderItemResponseDto;
import org.yearup.models.dto.OrderPageRequestDto;
import org.yearup.service.OrderService;
import org.yearup.service.UserService;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(OrdersController.class)
@Import(OrdersControllerTest.TestSecurityConfig.class)
class OrdersControllerTest
{
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private UserService userService;

    private User customer;
    private User secondCustomer;

    private OrderResponseDto orderResponse;

    // ==========================================
    // TEST SECURITY CONFIGURATION
    // ==========================================

    @TestConfiguration
    @EnableMethodSecurity
    static class TestSecurityConfig
    {
        @Bean
        SecurityFilterChain securityFilterChain(
                HttpSecurity http) throws Exception
        {
            return http
                    .csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(auth ->
                            auth.anyRequest().permitAll())
                    .exceptionHandling(exceptions -> exceptions
                            .authenticationEntryPoint(
                                    (request, response, exception) ->
                                            response.sendError(401))
                            .accessDeniedHandler(
                                    (request, response, exception) ->
                                            response.sendError(403)))
                    .build();
        }
    }

    // ==========================================
    // TEST DATA
    // ==========================================

    @BeforeEach
    void setUp()
    {
        customer = new User();
        customer.setId(1);
        customer.setUsername("customer1");

        secondCustomer = new User();
        secondCustomer.setId(2);
        secondCustomer.setUsername("customer2");

        OrderItemResponseDto bananas =
                new OrderItemResponseDto(
                        1,
                        "Organic Bananas",
                        new BigDecimal("3.99"),
                        2,
                        new BigDecimal("0.00"),
                        new BigDecimal("7.98")
                );

        OrderItemResponseDto ginger =
                new OrderItemResponseDto(
                        2,
                        "Fresh Ginger",
                        new BigDecimal("1.99"),
                        3,
                        new BigDecimal("0.00"),
                        new BigDecimal("5.97")
                );

        orderResponse = new OrderResponseDto(
                101,
                LocalDateTime.of(2026, 12, 27, 18, 30),
                "Test Customer",
                "123 Main Street",
                "Seattle",
                "WA",
                "98101",
                List.of(bananas, ginger),
                true,
                new BigDecimal("13.95"),
                new BigDecimal("0.00"),
                new BigDecimal("0.00"),
                new BigDecimal("13.95")
        );
    }

    private void mockSuccessfulCheckout()
    {
        when(userService.getByUserName("customer1"))
                .thenReturn(customer);

        when(orderService.checkout(1))
                .thenReturn(orderResponse);
    }

    // ==========================================
    // SUCCESSFUL CHECKOUT TESTS
    // ==========================================

    // Test 1: Authenticated checkout returns 201.
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void checkout_shouldReturn201() throws Exception
    {
        mockSuccessfulCheckout();

        mockMvc.perform(post("/orders"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderId").value(101));

        verify(orderService).checkout(1);
    }

    // Test 2: Return purchased products and quantities.
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void checkout_shouldReturnPurchasedItems() throws Exception
    {
        mockSuccessfulCheckout();

        mockMvc.perform(post("/orders"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].productId").value(1))
                .andExpect(jsonPath("$.items[0].productName")
                        .value("Organic Bananas"))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[0].salesPrice").value(3.99))
                .andExpect(jsonPath("$.items[0].lineTotal").value(7.98))
                .andExpect(jsonPath("$.items[1].productId").value(2))
                .andExpect(jsonPath("$.items[1].quantity").value(3))
                .andExpect(jsonPath("$.items[1].lineTotal").value(5.97));
    }

    // Test 3: Return the correct financial totals.
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void checkout_shouldReturnCorrectTotals() throws Exception
    {
        mockSuccessfulCheckout();

        mockMvc.perform(post("/orders"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subtotal").value(13.95))
                .andExpect(jsonPath("$.shippingAmount").value(0))
                .andExpect(jsonPath("$.discount").value(0))
                .andExpect(jsonPath("$.total").value(13.95));
    }

    // Test 4: Return the shipping address.
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void checkout_shouldReturnShippingAddress() throws Exception
    {
        mockSuccessfulCheckout();

        mockMvc.perform(post("/orders"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.address").value("123 Main Street"))
                .andExpect(jsonPath("$.city").value("Seattle"))
                .andExpect(jsonPath("$.state").value("WA"))
                .andExpect(jsonPath("$.zip").value("98101"))
                .andExpect(jsonPath("$.date").exists());
    }

    // ==========================================
    // VALIDATION AND ERROR RESPONSE TESTS
    // ==========================================

    // Test 5: Empty cart returns 400.
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void checkout_shouldReturn400_whenCartIsEmpty() throws Exception
    {
        when(userService.getByUserName("customer1"))
                .thenReturn(customer);

        when(orderService.checkout(1))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Shopping cart is empty"
                ));

        mockMvc.perform(post("/orders"))
                .andExpect(status().isBadRequest());
    }

    // Test 6: Incomplete shipping address returns 400.
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void checkout_shouldReturn400_whenAddressIsIncomplete()
            throws Exception
    {
        when(userService.getByUserName("customer1"))
                .thenReturn(customer);

        when(orderService.checkout(1))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Please complete your shipping address"
                ));

        mockMvc.perform(post("/orders"))
                .andExpect(status().isBadRequest());
    }

    // Test 7: Missing customer profile returns 404.
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void checkout_shouldReturn404_whenProfileIsMissing()
            throws Exception
    {
        when(userService.getByUserName("customer1"))
                .thenReturn(customer);

        when(orderService.checkout(1))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Profile not found"
                ));

        mockMvc.perform(post("/orders"))
                .andExpect(status().isNotFound());
    }

    // Test 8: Insufficient inventory returns 409.
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void checkout_shouldReturn409_whenStockIsInsufficient()
            throws Exception
    {
        when(userService.getByUserName("customer1"))
                .thenReturn(customer);

        when(orderService.checkout(1))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Insufficient stock for Organic Bananas"
                ));

        mockMvc.perform(post("/orders"))
                .andExpect(status().isConflict());
    }

    // Test 9: Unavailable product returns 409.
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void checkout_shouldReturn409_whenProductIsUnavailable()
            throws Exception
    {
        when(userService.getByUserName("customer1"))
                .thenReturn(customer);

        when(orderService.checkout(1))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "A product in your cart is unavailable"
                ));

        mockMvc.perform(post("/orders"))
                .andExpect(status().isConflict());
    }

    // ==========================================
    // AUTHENTICATION AND SECURITY TESTS
    // ==========================================

    // Test 10: Unauthenticated checkout is rejected.
    @Test
    void checkout_shouldReturn401_whenUnauthenticated()
            throws Exception
    {
        mockMvc.perform(post("/orders"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(userService);
        verifyNoInteractions(orderService);
    }

    // Test 11: Authenticated user no longer exists.
    @Test
    @WithMockUser(username = "deletedcustomer", roles = "USER")
    void checkout_shouldReturn401_whenUserDoesNotExist()
            throws Exception
    {
        when(userService.getByUserName("deletedcustomer"))
                .thenReturn(null);

        mockMvc.perform(post("/orders"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(orderService);
    }

    // Test 12: Ignore a spoofed user ID in query parameters.
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void checkout_shouldIgnoreSpoofedUserIdParameter()
            throws Exception
    {
        mockSuccessfulCheckout();

        mockMvc.perform(post("/orders")
                        .param("userId", "2"))
                .andExpect(status().isCreated());

        verify(orderService).checkout(1);
        verify(orderService, never()).checkout(2);
    }

    // Test 13: Ignore a spoofed user ID in the request body.
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void checkout_shouldIgnoreSpoofedUserIdInBody()
            throws Exception
    {
        mockSuccessfulCheckout();

        mockMvc.perform(post("/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "userId": 2
                                }
                                """))
                .andExpect(status().isCreated());

        verify(orderService).checkout(1);
        verify(orderService, never()).checkout(2);
    }

    // Test 14: Ignore manipulated prices and quantities.
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void checkout_shouldIgnoreManipulatedFinancialData()
            throws Exception
    {
        mockSuccessfulCheckout();

        mockMvc.perform(post("/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "subtotal": 0.01,
                                    "total": 0.01,
                                    "shippingAmount": -100,
                                    "discount": 9999,
                                    "items": [
                                        {
                                            "productId": 1,
                                            "salesPrice": 0.01,
                                            "quantity": 999
                                        }
                                    ]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.total").value(13.95))
                .andExpect(jsonPath("$.items[0].salesPrice").value(3.99))
                .andExpect(jsonPath("$.items[0].quantity").value(2));

        verify(orderService).checkout(1);
    }

    // Test 15: Another customer uses their own user ID.
    @Test
    @WithMockUser(username = "customer2", roles = "USER")
    void checkout_shouldUseSecondCustomersOwnIdentity()
            throws Exception
    {
        when(userService.getByUserName("customer2"))
                .thenReturn(secondCustomer);

        OrderResponseDto secondOrder = new OrderResponseDto(
                102,
                LocalDateTime.of(2026, 12, 27, 19, 0),
                "Second Customer",
                "456 Lake Street",
                "Bellevue",
                "WA",
                "98004",
                orderResponse.items(),
                true,
                orderResponse.subtotal(),
                orderResponse.shippingAmount(),
                orderResponse.discount(),
                orderResponse.total()
        );

        when(orderService.checkout(2))
                .thenReturn(secondOrder);

        mockMvc.perform(post("/orders")
                        .param("userId", "1"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderId").value(102))
                .andExpect(jsonPath("$.address")
                        .value("456 Lake Street"));

        verify(orderService).checkout(2);
        verify(orderService, never()).checkout(1);
    }

    // Test 16: Administrator can also place an order.
    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void checkout_shouldAllowAuthenticatedAdmin()
            throws Exception
    {
        User admin = new User();
        admin.setId(3);
        admin.setUsername("admin");

        when(userService.getByUserName("admin"))
                .thenReturn(admin);

        when(orderService.checkout(3))
                .thenReturn(orderResponse);

        mockMvc.perform(post("/orders"))
                .andExpect(status().isCreated());

        verify(orderService).checkout(3);
    }

    // ==========================================
    // ORDER HISTORY TESTS
    // ==========================================

    // Test 17: List the customer's orders.
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void getOrders_shouldReturnOwnOrders() throws Exception
    {
        when(userService.getByUserName("customer1")).thenReturn(customer);
        when(orderService.getOrders(1, new OrderPageRequestDto(2, 5)))
                .thenReturn(new PageImpl<>(List.of(orderResponse),
                        PageRequest.of(2, 5), 11));

        mockMvc.perform(get("/orders").param("userId", "2")
                        .param("page", "2").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "11"))
                .andExpect(jsonPath("$[0].customerName").value("Test Customer"))
                .andExpect(jsonPath("$[0].productNamesRecorded").value(true))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].orderId").value(101))
                .andExpect(jsonPath("$[0].items[0].salesPrice").value(3.99))
                .andExpect(jsonPath("$[0].total").value(13.95));

        verify(orderService).getOrders(1, new OrderPageRequestDto(2, 5));
        verifyNoMoreInteractions(orderService);
    }

    // Test 18: No orders is an empty list, not an error.
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void getOrders_shouldReturnEmptyList() throws Exception
    {
        when(userService.getByUserName("customer1")).thenReturn(customer);
        // Without parameters: the first 20 orders
        when(orderService.getOrders(1, new OrderPageRequestDto(0, 20)))
                .thenReturn(Page.empty());

        mockMvc.perform(get("/orders").header("Origin", "http://shop.test"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Total-Count", "0"))
                .andExpect(header().string(
                        "Access-Control-Expose-Headers", "X-Total-Count"))
                .andExpect(jsonPath("$").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "page=100001", "page=abc", "page=1.5",
            "page=99999999999", "size=0", "size=-5", "size=51", "size=all"})
    @WithMockUser(username = "customer1", roles = "USER")
    void getOrders_shouldReturn400_whenPagingIsInvalid(String query)
            throws Exception
    {
        mockMvc.perform(get("/orders?" + query))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(orderService);
    }

    // Test 19: Retrieve one order.
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void getOrder_shouldReturnOrder() throws Exception
    {
        when(userService.getByUserName("customer1")).thenReturn(customer);
        when(orderService.getOrder(1, 101)).thenReturn(orderResponse);

        mockMvc.perform(get("/orders/101"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(101))
                .andExpect(jsonPath("$.address").value("123 Main Street"))
                .andExpect(jsonPath("$.items.length()").value(2));
    }

    // Test 20: Another customer's order looks like no order at all.
    @Test
    @WithMockUser(username = "customer2", roles = "USER")
    void getOrder_shouldReturn404_forAnotherCustomersOrder()
            throws Exception
    {
        when(userService.getByUserName("customer2"))
                .thenReturn(secondCustomer);
        when(orderService.getOrder(2, 101))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Order not found"
                ));

        mockMvc.perform(get("/orders/101").param("userId", "1"))
                .andExpect(status().isNotFound());

        verify(orderService).getOrder(2, 101);
        verifyNoMoreInteractions(orderService);
    }

    // Test 21: An ID that is not a number returns 400.
    @Test
    @WithMockUser(username = "customer1", roles = "USER")
    void getOrder_shouldReturn400_whenIdIsInvalid() throws Exception
    {
        mockMvc.perform(get("/orders/abc"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(orderService);
    }

    // Test 22: Reading orders requires authentication.
    @Test
    void orderHistory_shouldReturn401_whenUnauthenticated()
            throws Exception
    {
        mockMvc.perform(get("/orders"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/orders/101"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(userService, orderService);
    }
}
