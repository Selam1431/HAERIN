package org.yearup.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.Captor;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import org.yearup.models.*;
import org.yearup.models.dto.OrderPageRequestDto;
import org.yearup.models.dto.OrderResponseDto;
import org.yearup.models.dto.OrderItemResponseDto;

import org.yearup.repository.OrderRepository;
import org.yearup.repository.OrderLineItemRepository;
import org.yearup.repository.ShoppingCartRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest
{
    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderLineItemRepository orderLineItemRepository;

    @Mock
    private ShoppingCartRepository shoppingCartRepository;

    @Mock
    private ProductService productService;

    @Mock
    private ProfileService profileService;

    @Mock
    private UserService userService;

    @InjectMocks
    private OrderService orderService;

    @Captor
    private ArgumentCaptor<List<OrderLineItem>> lineItemsCaptor;

    private Product bananas;
    private Product ginger;

    private CartItem bananaCartItem;
    private CartItem gingerCartItem;

    private Profile profile;

    private static final int USER_ID = 1;
    private static final int ORDER_ID = 101;

    @BeforeEach
    void setUp()
    {
        bananas = new Product();
        bananas.setProductId(1);
        bananas.setName("Organic Bananas");
        bananas.setPrice(new BigDecimal("3.99"));
        bananas.setStock(100);

        ginger = new Product();
        ginger.setProductId(2);
        ginger.setName("Fresh Ginger");
        ginger.setPrice(new BigDecimal("1.99"));
        ginger.setStock(90);

        bananaCartItem = new CartItem();
        bananaCartItem.setUserId(USER_ID);
        bananaCartItem.setProductId(1);
        bananaCartItem.setQuantity(2);

        gingerCartItem = new CartItem();
        gingerCartItem.setUserId(USER_ID);
        gingerCartItem.setProductId(2);
        gingerCartItem.setQuantity(3);

        profile = new Profile();
        profile.setUserId(USER_ID);
        profile.setFirstName("Test");
        profile.setLastName("Customer");
        profile.setEmail("test@example.com");
        profile.setPhone("5551234567");
        profile.setAddress("123 Main Street");
        profile.setCity("Seattle");
        profile.setState("WA");
        profile.setZip("98101");
    }

    // ==========================================
    // HELPER METHODS
    // ==========================================

    private void mockCartAndProfile()
    {
        when(shoppingCartRepository.findByUserId(USER_ID))
                .thenReturn(List.of(bananaCartItem, gingerCartItem));

        when(profileService.getByUserId(USER_ID))
                .thenReturn(profile);
    }

    private void mockSuccessfulCheckout()
    {
        mockCartAndProfile();

        when(productService.getByIdsForUpdate(List.of(1, 2)))
                .thenReturn(List.of(bananas, ginger));

        when(orderRepository.save(any(Order.class)))
                .thenAnswer(invocation ->
                {
                    Order order = invocation.getArgument(0);
                    order.setOrderId(ORDER_ID);
                    return order;
                });
    }

    private void verifyNoOrderWrites()
    {
        verifyNoInteractions(orderRepository);
        verifyNoInteractions(orderLineItemRepository);

        verify(shoppingCartRepository, never())
                .deleteByUserId(anyInt());
    }

    // ==========================================
    // SUCCESSFUL CHECKOUT TESTS
    // ==========================================

    // Test 1: Successful checkout creates an order.
    @Test
    void checkout_shouldCreateOrder()
    {
        mockSuccessfulCheckout();

        OrderResponseDto result = orderService.checkout(USER_ID);

        assertNotNull(result);
        assertEquals(ORDER_ID, result.orderId());
        assertNotNull(result.date());

        verify(orderRepository).save(any(Order.class));
    }

    // Test 2: Checkout preserves the authenticated user.
    @Test
    void checkout_shouldSaveOrderForAuthenticatedUser()
    {
        mockSuccessfulCheckout();

        orderService.checkout(USER_ID);

        ArgumentCaptor<Order> captor =
                ArgumentCaptor.forClass(Order.class);

        verify(orderRepository).save(captor.capture());

        assertEquals(USER_ID, captor.getValue().getUserId());
    }

    // Test 3: Shipping address is copied from the profile.
    @Test
    void checkout_shouldSnapshotShippingAddress()
    {
        mockSuccessfulCheckout();

        OrderResponseDto result = orderService.checkout(USER_ID);

        assertEquals("123 Main Street", result.address());
        assertEquals("Seattle", result.city());
        assertEquals("WA", result.state());
        assertEquals("98101", result.zip());

        ArgumentCaptor<Order> captor =
                ArgumentCaptor.forClass(Order.class);

        verify(orderRepository).save(captor.capture());

        Order savedOrder = captor.getValue();

        assertEquals("123 Main Street", savedOrder.getAddress());
        assertEquals("Seattle", savedOrder.getCity());
        assertEquals("WA", savedOrder.getState());
        assertEquals("98101", savedOrder.getZip());
    }

    // Test 4: All purchased items are persisted.
    @Test
    void checkout_shouldSaveAllOrderLineItems()
    {
        mockSuccessfulCheckout();

        orderService.checkout(USER_ID);

        verify(orderLineItemRepository)
                .saveAll(lineItemsCaptor.capture());

        List<OrderLineItem> items =
                lineItemsCaptor.getValue();

        assertEquals(2, items.size());

        assertEquals(ORDER_ID, items.get(0).getOrderId());
        assertEquals(1, items.get(0).getProductId());
        assertEquals(2, items.get(0).getQuantity());

        assertEquals(ORDER_ID, items.get(1).getOrderId());
        assertEquals(2, items.get(1).getProductId());
        assertEquals(3, items.get(1).getQuantity());
    }

    // Test 5: Product prices are preserved in order line items.
    @Test
    void checkout_shouldSnapshotProductPrices()
    {
        mockSuccessfulCheckout();

        orderService.checkout(USER_ID);

        verify(orderLineItemRepository)
                .saveAll(lineItemsCaptor.capture());

        List<OrderLineItem> items =
                lineItemsCaptor.getValue();

        assertEquals(
                new BigDecimal("3.99"),
                items.get(0).getSalesPrice()
        );

        assertEquals(
                new BigDecimal("1.99"),
                items.get(1).getSalesPrice()
        );
    }

    // ==========================================
    // FINANCIAL CALCULATION TESTS
    // ==========================================

    // Test 6: Calculate individual line totals.
    @Test
    void checkout_shouldCalculateLineTotals()
    {
        mockSuccessfulCheckout();

        OrderResponseDto result = orderService.checkout(USER_ID);

        OrderItemResponseDto bananaItem = result.items().get(0);
        OrderItemResponseDto gingerItem = result.items().get(1);

        assertEquals(
                new BigDecimal("7.98"),
                bananaItem.lineTotal()
        );

        assertEquals(
                new BigDecimal("5.97"),
                gingerItem.lineTotal()
        );
    }

    // Test 7: Calculate subtotal and final total.
    @Test
    void checkout_shouldCalculateCorrectOrderTotal()
    {
        mockSuccessfulCheckout();

        OrderResponseDto result = orderService.checkout(USER_ID);

        assertEquals(
                new BigDecimal("13.95"),
                result.subtotal()
        );

        assertEquals(
                new BigDecimal("13.95"),
                result.total()
        );
    }

    // Test 8: Shipping and discounts currently default to zero.
    @Test
    void checkout_shouldUseZeroShippingAndDiscount()
    {
        mockSuccessfulCheckout();

        OrderResponseDto result = orderService.checkout(USER_ID);

        assertEquals(
                new BigDecimal("0.00"),
                result.shippingAmount()
        );

        assertEquals(
                new BigDecimal("0.00"),
                result.discount()
        );

        for (OrderItemResponseDto item : result.items())
        {
            assertEquals(
                    new BigDecimal("0.00"),
                    item.discount()
            );
        }
    }

    // ==========================================
    // INVENTORY MANAGEMENT TESTS
    // ==========================================

    // Test 9: Deduct purchased quantities from stock.
    @Test
    void checkout_shouldDeductInventory()
    {
        mockSuccessfulCheckout();

        orderService.checkout(USER_ID);

        assertEquals(98, bananas.getStock());
        assertEquals(87, ginger.getStock());
    }

    // Test 10: Purchasing exactly the available stock is allowed.
    @Test
    void checkout_shouldAllowExactAvailableStock()
    {
        bananas.setStock(2);
        ginger.setStock(3);

        mockSuccessfulCheckout();

        OrderResponseDto result = orderService.checkout(USER_ID);

        assertNotNull(result);
        assertEquals(0, bananas.getStock());
        assertEquals(0, ginger.getStock());
    }

    // Test 11: Reject insufficient inventory.
    @Test
    void checkout_shouldRejectInsufficientStock()
    {
        bananas.setStock(1);

        mockCartAndProfile();

        when(productService.getByIdsForUpdate(List.of(1, 2)))
                .thenReturn(List.of(bananas, ginger));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> orderService.checkout(USER_ID)
        );

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode()
        );

        assertEquals(1, bananas.getStock());
        assertEquals(90, ginger.getStock());

        verifyNoOrderWrites();
    }

    // Test 12: Validate every product before deducting inventory.
    @Test
    void checkout_shouldNotModifyStock_whenLaterItemIsInvalid()
    {
        ginger.setStock(1);

        mockCartAndProfile();

        when(productService.getByIdsForUpdate(List.of(1, 2)))
                .thenReturn(List.of(bananas, ginger));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> orderService.checkout(USER_ID)
        );

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode()
        );

        // Bananas were valid but must remain unchanged.
        assertEquals(100, bananas.getStock());
        assertEquals(1, ginger.getStock());

        verifyNoOrderWrites();
    }

    // ==========================================
    // CHECKOUT VALIDATION TESTS
    // ==========================================

    // Test 13: Reject an empty shopping cart.
    @Test
    void checkout_shouldRejectEmptyCart()
    {
        when(shoppingCartRepository.findByUserId(USER_ID))
                .thenReturn(List.of());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> orderService.checkout(USER_ID)
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );

        verifyNoInteractions(profileService);
        verifyNoInteractions(productService);

        verifyNoOrderWrites();
    }

    // Test 14: Reject an incomplete shipping address.
    @Test
    void checkout_shouldRejectIncompleteShippingAddress()
    {
        profile.setAddress("   ");

        mockCartAndProfile();

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> orderService.checkout(USER_ID)
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );

        verifyNoInteractions(productService);

        verifyNoOrderWrites();
    }

    // Test 15: Reject a missing customer profile.
    @Test
    void checkout_shouldRejectMissingProfile()
    {
        when(shoppingCartRepository.findByUserId(USER_ID))
                .thenReturn(List.of(bananaCartItem));

        when(profileService.getByUserId(USER_ID))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Profile not found"
                ));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> orderService.checkout(USER_ID)
        );

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode()
        );

        verifyNoInteractions(productService);

        verifyNoOrderWrites();
    }

    // Test 16: Reject a product that is no longer available.
    @Test
    void checkout_shouldRejectUnavailableProduct()
    {
        mockCartAndProfile();

        when(productService.getByIdsForUpdate(List.of(1, 2)))
                .thenReturn(List.of(bananas));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> orderService.checkout(USER_ID)
        );

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode()
        );

        assertEquals(100, bananas.getStock());

        verifyNoOrderWrites();
    }

    // Test 17: Reject invalid cart quantities.
    @Test
    void checkout_shouldRejectInvalidQuantity()
    {
        bananaCartItem.setQuantity(0);

        mockCartAndProfile();

        when(productService.getByIdsForUpdate(List.of(1, 2)))
                .thenReturn(List.of(bananas, ginger));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> orderService.checkout(USER_ID)
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );

        assertEquals(100, bananas.getStock());
        assertEquals(90, ginger.getStock());

        verifyNoOrderWrites();
    }

    // ==========================================
    // SECURITY AND PERFORMANCE TESTS
    // ==========================================

    // Test 18: Clear only the authenticated customer's cart.
    @Test
    void checkout_shouldClearOnlyAuthenticatedUsersCart()
    {
        mockSuccessfulCheckout();

        orderService.checkout(USER_ID);

        verify(shoppingCartRepository)
                .findByUserId(USER_ID);

        verify(shoppingCartRepository, times(1))
                .deleteByUserId(USER_ID);

        verifyNoMoreInteractions(shoppingCartRepository);
    }

    // Test 19: Acquire locks before creating the order.
    @Test
    void checkout_shouldAcquireLocksInCorrectOrder()
    {
        mockSuccessfulCheckout();

        orderService.checkout(USER_ID);

        InOrder order = inOrder(
                userService,
                shoppingCartRepository,
                profileService,
                productService,
                orderRepository,
                orderLineItemRepository
        );

        order.verify(userService)
                .lockUserForCartUpdate(USER_ID);

        order.verify(shoppingCartRepository)
                .findByUserId(USER_ID);

        order.verify(profileService)
                .getByUserId(USER_ID);

        order.verify(productService)
                .getByIdsForUpdate(List.of(1, 2));

        order.verify(orderRepository)
                .save(any(Order.class));

        order.verify(orderLineItemRepository)
                .saveAll(anyList());

        order.verify(shoppingCartRepository)
                .deleteByUserId(USER_ID);
    }

    // Test 20: Lock products in one sorted batch.
    @Test
    void checkout_shouldLockProductsInOneSortedBatch()
    {
        // Return cart items in reverse product ID order.
        when(shoppingCartRepository.findByUserId(USER_ID))
                .thenReturn(List.of(gingerCartItem, bananaCartItem));

        when(profileService.getByUserId(USER_ID))
                .thenReturn(profile);

        when(productService.getByIdsForUpdate(List.of(1, 2)))
                .thenReturn(List.of(bananas, ginger));

        when(orderRepository.save(any(Order.class)))
                .thenAnswer(invocation ->
                {
                    Order order = invocation.getArgument(0);
                    order.setOrderId(ORDER_ID);
                    return order;
                });

        orderService.checkout(USER_ID);

        verify(productService, times(1))
                .getByIdsForUpdate(List.of(1, 2));

        verifyNoMoreInteractions(productService);
    }

    // ==========================================
    // ORDER HISTORY TESTS
    // ==========================================

    private Order savedOrder(int orderId)
    {
        Order order = new Order(USER_ID,
                LocalDateTime.of(2026, 12, 1, 9, 30),
                "9 Old Road", "Tacoma", "WA", "98402",
                new BigDecimal("4.00"));
        order.setOrderId(orderId);
        return order;
    }

    // An order is rebuilt from what checkout saved, not from the products.
    @Test
    void getOrder_shouldUseHistoricalPricesDiscountsAndAddress()
    {
        bananas.setPrice(new BigDecimal("99.00"));

        when(orderRepository.findByOrderIdAndUserId(ORDER_ID, USER_ID))
                .thenReturn(Optional.of(savedOrder(ORDER_ID)));
        when(orderLineItemRepository
                .findByOrderIdInOrderByOrderLineItemId(List.of(ORDER_ID)))
                .thenReturn(List.of(
                        new OrderLineItem(ORDER_ID, 1,
                                new BigDecimal("3.50"), 2,
                                new BigDecimal("1.00")),
                        new OrderLineItem(ORDER_ID, 2,
                                new BigDecimal("1.99"), 3,
                                new BigDecimal("0.00"))));
        when(productService.getByIds(List.of(1, 2)))
                .thenReturn(List.of(bananas, ginger));

        OrderResponseDto order = orderService.getOrder(USER_ID, ORDER_ID);

        assertEquals("9 Old Road", order.address());
        // These items have no saved name, so they show the present one and
        // the answer says so. The customer's name is not guessed.
        assertEquals("Organic Bananas", order.items().getFirst().productName());
        assertFalse(order.productNamesRecorded());
        assertNull(order.customerName());
        assertEquals(new BigDecimal("3.50"),
                order.items().getFirst().salesPrice());
        assertEquals(new BigDecimal("6.00"),
                order.items().getFirst().lineTotal());
        assertEquals(new BigDecimal("12.97"), order.subtotal());
        assertEquals(new BigDecimal("1.00"), order.discount());
        assertEquals(new BigDecimal("4.00"), order.shippingAmount());
        assertEquals(new BigDecimal("15.97"), order.total());

        // Reading needs no locks and never touches the cart or the profile.
        verifyNoInteractions(userService, profileService,
                shoppingCartRepository);
    }

    @Test
    void getOrder_shouldReturn404_whenNotTheCustomersOwn()
    {
        when(orderRepository.findByOrderIdAndUserId(ORDER_ID, USER_ID))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> orderService.getOrder(USER_ID, ORDER_ID)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertEquals("Order not found", exception.getReason());
        verifyNoInteractions(orderLineItemRepository, productService);
    }

    @Test
    void getOrders_shouldKeepOrderAndLoadEverythingInOneBatch()
    {
        when(orderRepository.findByUserIdOrderByDateDescOrderIdDesc(
                USER_ID, PageRequest.of(1, 2)))
                .thenReturn(new PageImpl<>(
                        List.of(savedOrder(103), savedOrder(102)),
                        PageRequest.of(1, 2), 5));
        when(orderLineItemRepository
                .findByOrderIdInOrderByOrderLineItemId(List.of(103, 102)))
                .thenReturn(List.of(
                        new OrderLineItem(102, 1, new BigDecimal("3.99"), 1,
                                new BigDecimal("0.00")),
                        new OrderLineItem(103, 1, new BigDecimal("4.99"), 1,
                                new BigDecimal("0.00"))));
        when(productService.getByIds(List.of(1)))
                .thenReturn(List.of(bananas));

        Page<OrderResponseDto> page = orderService.getOrders(
                USER_ID, new OrderPageRequestDto(1, 2));
        List<OrderResponseDto> orders = page.getContent();

        assertEquals(5, page.getTotalElements());

        assertEquals(List.of(103, 102),
                orders.stream().map(OrderResponseDto::orderId).toList());
        assertEquals(new BigDecimal("4.99"), orders.getFirst().subtotal());
        assertEquals(new BigDecimal("3.99"), orders.getLast().subtotal());
        verify(productService, times(1)).getByIds(any());
    }

    @Test
    void getOrders_shouldReturnEmptyListWithoutMoreQueries()
    {
        when(orderRepository.findByUserIdOrderByDateDescOrderIdDesc(
                USER_ID, PageRequest.of(0, 20)))
                .thenReturn(Page.empty(PageRequest.of(0, 20)));

        Page<OrderResponseDto> page = orderService.getOrders(
                USER_ID, new OrderPageRequestDto(null, null));

        assertTrue(page.isEmpty());
        assertEquals(0, page.getTotalElements());
        verifyNoInteractions(orderLineItemRepository, productService);
    }

    // ==========================================
    // HISTORICAL NAMES
    // ==========================================

    @Test
    void checkout_shouldSnapshotProductAndCustomerNames()
    {
        profile.setFirstName("  Ada ");
        profile.setLastName("Lovelace");
        mockSuccessfulCheckout();

        OrderResponseDto result = orderService.checkout(USER_ID);

        ArgumentCaptor<Order> order = ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).save(order.capture());
        verify(orderLineItemRepository).saveAll(lineItemsCaptor.capture());

        assertEquals("Ada Lovelace", order.getValue().getCustomerName());
        assertEquals(List.of("Organic Bananas", "Fresh Ginger"),
                lineItemsCaptor.getValue().stream()
                        .map(OrderLineItem::getProductName).toList());
        assertEquals("Ada Lovelace", result.customerName());
        assertTrue(result.productNamesRecorded());
    }

    @Test
    void checkout_shouldSaveNoCustomerName_whenTheProfileHasNone()
    {
        profile.setFirstName(" ");
        profile.setLastName(null);
        mockSuccessfulCheckout();

        assertNull(orderService.checkout(USER_ID).customerName());
    }

    @Test
    void getOrder_shouldUseSavedNames_withoutAskingForProducts()
    {
        Order saved = savedOrder(ORDER_ID);
        saved.setCustomerName("Ada Lovelace");
        OrderLineItem item = new OrderLineItem(ORDER_ID, 1,
                new BigDecimal("3.99"), 1, new BigDecimal("0.00"));
        item.setProductName("Bananas of that day");

        when(orderRepository.findByOrderIdAndUserId(ORDER_ID, USER_ID))
                .thenReturn(Optional.of(saved));
        when(orderLineItemRepository
                .findByOrderIdInOrderByOrderLineItemId(List.of(ORDER_ID)))
                .thenReturn(List.of(item));

        OrderResponseDto order = orderService.getOrder(USER_ID, ORDER_ID);

        assertEquals("Ada Lovelace", order.customerName());
        assertEquals("Bananas of that day",
                order.items().getFirst().productName());
        assertTrue(order.productNamesRecorded());
        verifyNoInteractions(productService, profileService);
    }
}
