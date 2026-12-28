package org.yearup.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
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

    // Test 1: Empty cart
    @Test
    void getByUserId_shouldReturnEmptyCart()
    {
        when(shoppingCartRepository.findByUserId(3))
                .thenReturn(List.of());

        ShoppingCart cart = shoppingCartService.getByUserId(3);

        assertTrue(cart.getItems().isEmpty());
        assertEquals(BigDecimal.ZERO, cart.getTotal());

        verifyNoInteractions(productService);
    }

    // Test 2: Retrieve a cart containing one product
    @Test
    void getByUserId_shouldReturnSingleProduct()
    {
        when(shoppingCartRepository.findByUserId(3))
                .thenReturn(List.of(bananaItem));

        when(productService.getByIds(List.of(1)))
                .thenReturn(List.of(bananas));

        ShoppingCart cart = shoppingCartService.getByUserId(3);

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

        ShoppingCart cart = shoppingCartService.getByUserId(3);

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

        ShoppingCart cart = shoppingCartService.getByUserId(3);

        assertEquals(new BigDecimal("7.98"),
                cart.get(1).getLineTotal());

        assertEquals(new BigDecimal("5.97"),
                cart.get(11).getLineTotal());
    }

    // Test 5: Verify the entire cart total
    @Test
    void getByUserId_shouldCalculateCorrectCartTotal()
    {
        when(shoppingCartRepository.findByUserId(3))
                .thenReturn(List.of(bananaItem, gingerItem));

        when(productService.getByIds(List.of(1, 11)))
                .thenReturn(List.of(bananas, ginger));

        ShoppingCart cart = shoppingCartService.getByUserId(3);

        assertEquals(new BigDecimal("13.95"), cart.getTotal());
    }

    // Test 6: Verify batch fetching instead of N+1 lookups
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

        verify(productService, never()).getById(anyInt());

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

    // Test 8: Verify the correct user ID is used
    @Test
    void getByUserId_shouldQueryOnlyRequestedUser()
    {
        when(shoppingCartRepository.findByUserId(4))
                .thenReturn(List.of());

        ShoppingCart cart = shoppingCartService.getByUserId(4);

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

        ShoppingCart cart = shoppingCartService.getByUserId(3);

        assertEquals("Organic Bananas",
                cart.get(1).getProduct().getName());

        assertEquals("Fresh Ginger",
                cart.get(11).getProduct().getName());
    }
}