package org.yearup.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.CartItem;
import org.yearup.models.Product;
import org.yearup.models.ShoppingCart;
import org.yearup.repository.ShoppingCartRepository;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShoppingCartServiceTest
{
    @Mock
    private ShoppingCartRepository shoppingCartRepository;

    @Mock
    private ProductService productService;

    @Mock
    private UserService userService;

    @InjectMocks
    private ShoppingCartService shoppingCartService;

    private Product bananas;
    private Product ginger;

    private CartItem bananaItem;
    private CartItem gingerItem;

    @BeforeEach
    void setUp()
    {
        bananas = new Product();
        bananas.setProductId(1);
        bananas.setName("Organic Bananas");
        bananas.setPrice(new BigDecimal("3.99"));
        bananas.setStock(100);

        ginger = new Product();
        ginger.setProductId(11);
        ginger.setName("Fresh Ginger");
        ginger.setPrice(new BigDecimal("1.99"));
        ginger.setStock(90);

        bananaItem = new CartItem();
        bananaItem.setUserId(3);
        bananaItem.setProductId(1);
        bananaItem.setQuantity(2);

        gingerItem = new CartItem();
        gingerItem.setUserId(3);
        gingerItem.setProductId(11);
        gingerItem.setQuantity(3);
    }

    // ==========================================
    // GET: RETRIEVE SHOPPING CART
    // ==========================================

    // Test 1: Empty cart
    @Test
    void getByUserId_shouldReturnEmptyCart()
    {
        when(shoppingCartRepository.findByUserId(3))
                .thenReturn(List.of());

        ShoppingCart cart =
                shoppingCartService.getByUserId(3);

        assertTrue(cart.getItems().isEmpty());
        assertEquals(BigDecimal.ZERO, cart.getTotal());

        verifyNoInteractions(productService);
    }

    // Test 2: Retrieve a single product
    @Test
    void getByUserId_shouldReturnSingleProduct()
    {
        when(shoppingCartRepository.findByUserId(3))
                .thenReturn(List.of(bananaItem));

        when(productService.getByIds(List.of(1)))
                .thenReturn(List.of(bananas));

        ShoppingCart cart =
                shoppingCartService.getByUserId(3);

        assertEquals(1, cart.getItems().size());
        assertTrue(cart.contains(1));
        assertEquals(2, cart.get(1).getQuantity());

        assertEquals("Organic Bananas",
                cart.get(1).getProduct().getName());
    }

    // Test 3: Retrieve multiple products
    @Test
    void getByUserId_shouldReturnMultipleProducts()
    {
        when(shoppingCartRepository.findByUserId(3))
                .thenReturn(List.of(bananaItem, gingerItem));

        when(productService.getByIds(List.of(1, 11)))
                .thenReturn(List.of(bananas, ginger));

        ShoppingCart cart =
                shoppingCartService.getByUserId(3);

        assertEquals(2, cart.getItems().size());
        assertEquals(2, cart.get(1).getQuantity());
        assertEquals(3, cart.get(11).getQuantity());
    }

    // Test 4: Verify individual line totals
    @Test
    void getByUserId_shouldCalculateCorrectLineTotals()
    {
        when(shoppingCartRepository.findByUserId(3))
                .thenReturn(List.of(bananaItem, gingerItem));

        when(productService.getByIds(List.of(1, 11)))
                .thenReturn(List.of(bananas, ginger));

        ShoppingCart cart =
                shoppingCartService.getByUserId(3);

        assertEquals(new BigDecimal("7.98"),
                cart.get(1).getLineTotal());

        assertEquals(new BigDecimal("5.97"),
                cart.get(11).getLineTotal());
    }

    // Test 5: Verify entire cart total
    @Test
    void getByUserId_shouldCalculateCorrectCartTotal()
    {
        when(shoppingCartRepository.findByUserId(3))
                .thenReturn(List.of(bananaItem, gingerItem));

        when(productService.getByIds(List.of(1, 11)))
                .thenReturn(List.of(bananas, ginger));

        ShoppingCart cart =
                shoppingCartService.getByUserId(3);

        assertEquals(new BigDecimal("13.95"),
                cart.getTotal());
    }

    // Test 6: Verify batch fetching instead of N+1
    @Test
    void getByUserId_shouldFetchProductsInSingleBatch()
    {
        when(shoppingCartRepository.findByUserId(3))
                .thenReturn(List.of(bananaItem, gingerItem));

        when(productService.getByIds(List.of(1, 11)))
                .thenReturn(List.of(bananas, ginger));

        shoppingCartService.getByUserId(3);

        verify(shoppingCartRepository, times(1))
                .findByUserId(3);

        verify(productService, times(1))
                .getByIds(List.of(1, 11));

        verify(productService, never())
                .getById(anyInt());

        verifyNoMoreInteractions(productService);
    }

    // Test 7: Detect inconsistent database records
    @Test
    void getByUserId_shouldThrowWhenProductIsMissing()
    {
        when(shoppingCartRepository.findByUserId(3))
                .thenReturn(List.of(bananaItem));

        when(productService.getByIds(List.of(1)))
                .thenReturn(List.of());

        assertThrows(IllegalStateException.class,
                () -> shoppingCartService.getByUserId(3));
    }

    // Test 8: Query only the requested user
    @Test
    void getByUserId_shouldQueryOnlyRequestedUser()
    {
        when(shoppingCartRepository.findByUserId(4))
                .thenReturn(List.of());

        ShoppingCart cart =
                shoppingCartService.getByUserId(4);

        assertTrue(cart.getItems().isEmpty());

        verify(shoppingCartRepository).findByUserId(4);
        verifyNoMoreInteractions(shoppingCartRepository);
        verifyNoInteractions(productService);
    }

    // Test 9: Product retrieval order should not matter
    @Test
    void getByUserId_shouldMatchProductsById()
    {
        when(shoppingCartRepository.findByUserId(3))
                .thenReturn(List.of(bananaItem, gingerItem));

        when(productService.getByIds(List.of(1, 11)))
                .thenReturn(List.of(ginger, bananas));

        ShoppingCart cart =
                shoppingCartService.getByUserId(3);

        assertEquals("Organic Bananas",
                cart.get(1).getProduct().getName());

        assertEquals("Fresh Ginger",
                cart.get(11).getProduct().getName());
    }

    // ==========================================
    // POST: ADD PRODUCT TO CART
    // ==========================================

    // Test 10: Add a new product with quantity 1
    @Test
    void addProduct_shouldCreateNewCartItem()
    {
        when(productService.getById(1))
                .thenReturn(bananas);

        when(shoppingCartRepository
                .findByUserIdAndProductId(3, 1))
                .thenReturn(null);

        // Simulate reading the newly saved cart item
        ArgumentCaptor<CartItem> captor =
                ArgumentCaptor.forClass(CartItem.class);

        when(shoppingCartRepository.save(captor.capture()))
                .thenAnswer(invocation ->
                        invocation.getArgument(0));

        when(shoppingCartRepository.findByUserId(3))
                .thenAnswer(invocation ->
                        List.of(captor.getValue()));

        when(productService.getByIds(List.of(1)))
                .thenReturn(List.of(bananas));

        ShoppingCart cart =
                shoppingCartService.addProduct(3, 1);

        CartItem savedItem = captor.getValue();

        assertEquals(3, savedItem.getUserId());
        assertEquals(1, savedItem.getProductId());
        assertEquals(1, savedItem.getQuantity());

        assertEquals(1, cart.getItems().size());
        assertEquals(1, cart.get(1).getQuantity());

        assertEquals(new BigDecimal("3.99"),
                cart.getTotal());

        verify(shoppingCartRepository, times(1))
                .save(any(CartItem.class));
    }

    // Test 11: Increment an existing product
    @Test
    void addProduct_shouldIncrementExistingQuantity()
    {
        mockExistingBananaForWrite();

        ShoppingCart cart =
                shoppingCartService.addProduct(3, 1);

        assertEquals(3, bananaItem.getQuantity());
        assertEquals(3, cart.get(1).getQuantity());

        assertEquals(new BigDecimal("11.97"),
                cart.getTotal());

        verify(shoppingCartRepository).save(bananaItem);
    }

    // Test 12: Reject nonexistent product
    @Test
    void addProduct_shouldRejectNonexistentProduct()
    {
        when(productService.getById(9999))
                .thenReturn(null);

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> shoppingCartService
                                .addProduct(3, 9999));

        assertEquals(HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        verifyNoInteractions(shoppingCartRepository);
    }

    // Test 13: Reject out-of-stock product
    @Test
    void addProduct_shouldRejectOutOfStockProduct()
    {
        bananas.setStock(0);

        when(productService.getById(1))
                .thenReturn(bananas);

        when(shoppingCartRepository
                .findByUserIdAndProductId(3, 1))
                .thenReturn(null);

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> shoppingCartService
                                .addProduct(3, 1));

        assertEquals(HttpStatus.CONFLICT,
                exception.getStatusCode());

        verify(shoppingCartRepository, never())
                .save(any(CartItem.class));
    }

    // Test 14: Reject quantity exceeding stock
    @Test
    void addProduct_shouldRejectQuantityExceedingStock()
    {
        bananas.setStock(2);

        when(productService.getById(1))
                .thenReturn(bananas);

        when(shoppingCartRepository
                .findByUserIdAndProductId(3, 1))
                .thenReturn(bananaItem);

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> shoppingCartService
                                .addProduct(3, 1));

        assertEquals(HttpStatus.CONFLICT,
                exception.getStatusCode());

        assertEquals(2, bananaItem.getQuantity());

        verify(shoppingCartRepository, never())
                .save(any(CartItem.class));
    }

    // Test 15: Allow quantity equal to stock
    @Test
    void addProduct_shouldAllowQuantityEqualToStock()
    {
        bananas.setStock(3);

        mockExistingBananaForWrite();

        ShoppingCart cart =
                shoppingCartService.addProduct(3, 1);

        assertEquals(3, cart.get(1).getQuantity());

        verify(shoppingCartRepository).save(bananaItem);
    }

    // Test 16: Acquire lock before accessing cart
    @Test
    void addProduct_shouldAcquireUserLockBeforeCartAccess()
    {
        mockExistingBananaForWrite();

        shoppingCartService.addProduct(3, 1);

        InOrder order = inOrder(
                userService,
                productService,
                shoppingCartRepository
        );

        order.verify(userService)
                .lockUserForCartUpdate(3);

        order.verify(productService)
                .getById(1);

        order.verify(shoppingCartRepository)
                .findByUserIdAndProductId(3, 1);

        order.verify(shoppingCartRepository)
                .save(bananaItem);
    }

    // Test 17: Adding to cart must not reduce inventory
    @Test
    void addProduct_shouldNotModifyInventory()
    {
        mockExistingBananaForWrite();

        int originalStock = bananas.getStock();

        shoppingCartService.addProduct(3, 1);

        assertEquals(originalStock, bananas.getStock());

        verify(productService).getById(1);
        verify(productService).getByIds(List.of(1));
        verifyNoMoreInteractions(productService);
    }

    // ==========================================
    // PUT: UPDATE PRODUCT QUANTITY
    // ==========================================

    // Test 18: Update existing quantity
    @Test
    void updateProduct_shouldReplaceExistingQuantity()
    {
        mockExistingBananaForWrite();

        ShoppingCart cart =
                shoppingCartService.updateProduct(3, 1, 5);

        assertEquals(5, bananaItem.getQuantity());
        assertEquals(5, cart.get(1).getQuantity());

        assertEquals(new BigDecimal("19.95"),
                cart.getTotal());

        verify(shoppingCartRepository).save(bananaItem);
    }

    // Test 19: Decrease existing quantity
    @Test
    void updateProduct_shouldDecreaseQuantity()
    {
        mockExistingBananaForWrite();

        ShoppingCart cart =
                shoppingCartService.updateProduct(3, 1, 1);

        assertEquals(1, bananaItem.getQuantity());
        assertEquals(1, cart.get(1).getQuantity());

        assertEquals(new BigDecimal("3.99"),
                cart.getTotal());

        verify(shoppingCartRepository).save(bananaItem);
    }

    // Test 20: Reject zero quantity
    @Test
    void updateProduct_shouldRejectZeroQuantity()
    {
        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> shoppingCartService
                                .updateProduct(3, 1, 0));

        assertEquals(HttpStatus.BAD_REQUEST,
                exception.getStatusCode());

        verifyNoInteractions(
                shoppingCartRepository,
                productService,
                userService
        );
    }

    // Test 21: Reject negative quantity
    @Test
    void updateProduct_shouldRejectNegativeQuantity()
    {
        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> shoppingCartService
                                .updateProduct(3, 1, -5));

        assertEquals(HttpStatus.BAD_REQUEST,
                exception.getStatusCode());

        verifyNoInteractions(
                shoppingCartRepository,
                productService,
                userService
        );
    }

    // Test 22: Reject product not present in cart
    @Test
    void updateProduct_shouldRejectNonexistentCartItem()
    {
        when(shoppingCartRepository
                .findByUserIdAndProductId(3, 1))
                .thenReturn(null);

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> shoppingCartService
                                .updateProduct(3, 1, 5));

        assertEquals(HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        verify(shoppingCartRepository, never())
                .save(any(CartItem.class));

        verifyNoInteractions(productService);
    }

    // Test 23: Reject missing product information
    @Test
    void updateProduct_shouldRejectMissingProduct()
    {
        when(shoppingCartRepository
                .findByUserIdAndProductId(3, 1))
                .thenReturn(bananaItem);

        when(productService.getById(1))
                .thenReturn(null);

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> shoppingCartService
                                .updateProduct(3, 1, 5));

        assertEquals(HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        verify(shoppingCartRepository, never())
                .save(any(CartItem.class));
    }

    // Test 24: Reject quantity exceeding stock
    @Test
    void updateProduct_shouldRejectQuantityExceedingStock()
    {
        when(shoppingCartRepository
                .findByUserIdAndProductId(3, 1))
                .thenReturn(bananaItem);

        when(productService.getById(1))
                .thenReturn(bananas);

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class,
                        () -> shoppingCartService
                                .updateProduct(3, 1, 101));

        assertEquals(HttpStatus.CONFLICT,
                exception.getStatusCode());

        assertEquals(2, bananaItem.getQuantity());

        verify(shoppingCartRepository, never())
                .save(any(CartItem.class));
    }

    // Test 25: Allow quantity equal to stock
    @Test
    void updateProduct_shouldAllowQuantityEqualToStock()
    {
        mockExistingBananaForWrite();

        ShoppingCart cart =
                shoppingCartService.updateProduct(3, 1, 100);

        assertEquals(100, cart.get(1).getQuantity());

        assertEquals(new BigDecimal("399.00"),
                cart.getTotal());

        verify(shoppingCartRepository).save(bananaItem);
    }

    // Test 26: Verify lock before updating cart
    @Test
    void updateProduct_shouldAcquireUserLockBeforeUpdate()
    {
        mockExistingBananaForWrite();

        shoppingCartService.updateProduct(3, 1, 5);

        InOrder order = inOrder(
                userService,
                shoppingCartRepository,
                productService
        );

        order.verify(userService)
                .lockUserForCartUpdate(3);

        order.verify(shoppingCartRepository)
                .findByUserIdAndProductId(3, 1);

        order.verify(productService)
                .getById(1);

        order.verify(shoppingCartRepository)
                .save(bananaItem);
    }

    // ==========================================
    // DELETE: CLEAR SHOPPING CART
    // ==========================================

    // Test 27: Delete cart items and return empty cart
    @Test
    void clearCart_shouldReturnEmptyCart()
    {
        ShoppingCart cart =
                shoppingCartService.clearCart(3);

        assertNotNull(cart);
        assertTrue(cart.getItems().isEmpty());
        assertEquals(BigDecimal.ZERO, cart.getTotal());

        verify(shoppingCartRepository).deleteByUserId(3);
    }

    // Test 28: Repeated deletion should be safe
    @Test
    void clearCart_shouldAllowRepeatedDeletion()
    {
        ShoppingCart firstCart =
                shoppingCartService.clearCart(3);

        ShoppingCart secondCart =
                shoppingCartService.clearCart(3);

        assertTrue(firstCart.getItems().isEmpty());
        assertTrue(secondCart.getItems().isEmpty());

        verify(shoppingCartRepository, times(2))
                .deleteByUserId(3);
    }

    // Test 29: Delete only the requested user's cart
    @Test
    void clearCart_shouldDeleteOnlyRequestedUserCart()
    {
        shoppingCartService.clearCart(4);

        verify(shoppingCartRepository)
                .deleteByUserId(4);

        verify(shoppingCartRepository, never())
                .deleteByUserId(3);

        verify(shoppingCartRepository, never())
                .deleteAll();

        verifyNoMoreInteractions(shoppingCartRepository);
    }

    // Test 30: Acquire user lock before deletion
    @Test
    void clearCart_shouldAcquireUserLockBeforeDeletion()
    {
        shoppingCartService.clearCart(3);

        InOrder order = inOrder(
                userService,
                shoppingCartRepository
        );

        order.verify(userService)
                .lockUserForCartUpdate(3);

        order.verify(shoppingCartRepository)
                .deleteByUserId(3);
    }

    // Test 31: Avoid unnecessary database retrieval
    @Test
    void clearCart_shouldNotPerformUnnecessaryRetrieval()
    {
        shoppingCartService.clearCart(3);

        verify(shoppingCartRepository)
                .deleteByUserId(3);

        verify(shoppingCartRepository, never())
                .findByUserId(anyInt());

        verifyNoInteractions(productService);
        verifyNoMoreInteractions(shoppingCartRepository);
    }

    // ==========================================
    // REUSABLE TEST HELPER
    // ==========================================

    private void mockExistingBananaForWrite()
    {
        when(productService.getById(1))
                .thenReturn(bananas);

        when(shoppingCartRepository
                .findByUserIdAndProductId(3, 1))
                .thenReturn(bananaItem);

        when(shoppingCartRepository.findByUserId(3))
                .thenReturn(List.of(bananaItem));

        when(productService.getByIds(List.of(1)))
                .thenReturn(List.of(bananas));
    }

    // ==========================================
    // DELETE: REMOVE ONE PRODUCT
    // ==========================================

    // Test 32: Return the cart that remains
    @Test
    void removeProduct_shouldReturnRemainingCart()
    {
        when(shoppingCartRepository.deleteByUserIdAndProductId(3, 1))
                .thenReturn(1L);
        when(shoppingCartRepository.findByUserId(3))
                .thenReturn(List.of(gingerItem));
        when(productService.getByIds(List.of(11)))
                .thenReturn(List.of(ginger));

        ShoppingCart cart = shoppingCartService.removeProduct(3, 1);

        assertFalse(cart.contains(1));
        assertEquals(3, cart.get(11).getQuantity());
        assertEquals(new BigDecimal("5.97"), cart.getTotal());
    }

    // Test 33: Lock first, exactly like every other cart change
    @Test
    void removeProduct_shouldAcquireUserLockBeforeDeletion()
    {
        when(shoppingCartRepository.deleteByUserIdAndProductId(3, 1))
                .thenReturn(1L);
        when(shoppingCartRepository.findByUserId(3)).thenReturn(List.of());

        shoppingCartService.removeProduct(3, 1);

        InOrder order = inOrder(userService, shoppingCartRepository);
        order.verify(userService).lockUserForCartUpdate(3);
        order.verify(shoppingCartRepository)
                .deleteByUserIdAndProductId(3, 1);
        order.verify(shoppingCartRepository).findByUserId(3);
    }

    // Test 34: Reject a product that is not in this cart
    @Test
    void removeProduct_shouldRejectProductNotInCart()
    {
        when(shoppingCartRepository.deleteByUserIdAndProductId(3, 9999))
                .thenReturn(0L);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> shoppingCartService.removeProduct(3, 9999)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertEquals("Product not found in cart", exception.getReason());
        verify(shoppingCartRepository, never()).deleteByUserId(anyInt());
    }
}
