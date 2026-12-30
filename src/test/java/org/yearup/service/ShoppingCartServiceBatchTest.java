package org.yearup.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShoppingCartServiceBatchTest
{
    private static final int USER = 3;

    @Mock
    private ShoppingCartRepository shoppingCartRepository;

    @Mock
    private ProductService productService;

    @Mock
    private UserService userService;

    @InjectMocks
    private ShoppingCartService shoppingCartService;

    private CartItem existing;

    @BeforeEach
    void setUp()
    {
        existing = new CartItem();
        existing.setUserId(USER);
        existing.setProductId(1);
        existing.setQuantity(2);
    }

    private Product product(int id, String price, int stock)
    {
        Product product = new Product();
        product.setProductId(id);
        product.setName("Product " + id);
        product.setPrice(new BigDecimal(price));
        product.setStock(stock);
        return product;
    }

    private void assertRejected(HttpStatus status, Map<Integer, Integer> added)
    {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> shoppingCartService.addProducts(
                        USER, List.of(existing), new TreeMap<>(added)));

        assertEquals(status, exception.getStatusCode());
        // The valid part of the batch must not be applied either.
        assertEquals(2, existing.getQuantity());
        verifyNoInteractions(shoppingCartRepository);
    }

    @Test
    void lockAndGetItems_shouldLockBeforeReading()
    {
        when(shoppingCartRepository.findByUserId(USER))
                .thenReturn(List.of(existing));

        assertEquals(List.of(existing),
                shoppingCartService.lockAndGetItems(USER));

        InOrder order = inOrder(userService, shoppingCartRepository);
        order.verify(userService).lockUserForCartUpdate(USER);
        order.verify(shoppingCartRepository).findByUserId(USER);
    }

    @Test
    void addProducts_shouldMergeExistingAndInsertNewInProductOrder()
    {
        when(productService.getByIds(List.of(1, 5, 9))).thenReturn(List.of(
                product(1, "3.99", 10), product(5, "1.00", 10),
                product(9, "2.50", 10)));

        ShoppingCart cart = shoppingCartService.addProducts(USER,
                List.of(existing), new TreeMap<>(Map.of(9, 2, 1, 1, 5, 4)));

        assertEquals(3, existing.getQuantity());
        assertEquals(3, cart.getItems().size());
        assertEquals(4, cart.get(5).getQuantity());
        // 3 x 3.99 + 4 x 1.00 + 2 x 2.50
        assertEquals(new BigDecimal("20.97"), cart.getTotal());

        verify(shoppingCartRepository).saveAll(argThat(items ->
        {
            List<CartItem> saved = List.copyOf(
                    (java.util.Collection<CartItem>) items);
            return saved.stream().map(CartItem::getProductId).toList()
                    .equals(List.of(5, 9))
                    && saved.stream().allMatch(
                            item -> item.getUserId() == USER);
        }));
        verify(productService, times(1)).getByIds(any());
    }

    @Test
    void addProducts_shouldChangeNothing_whenOneProductLacksStock()
    {
        when(productService.getByIds(any())).thenReturn(List.of(
                product(1, "3.99", 10), product(5, "1.00", 3)));

        assertRejected(HttpStatus.CONFLICT, Map.of(1, 1, 5, 4));
    }

    @Test
    void addProducts_shouldCountQuantityAlreadyInCart()
    {
        when(productService.getByIds(any()))
                .thenReturn(List.of(product(1, "3.99", 3)));

        assertRejected(HttpStatus.CONFLICT, Map.of(1, 2));
    }

    @Test
    void addProducts_shouldNotOverflow()
    {
        when(productService.getByIds(any())).thenReturn(
                List.of(product(1, "3.99", Integer.MAX_VALUE)));

        assertRejected(HttpStatus.CONFLICT, Map.of(1, Integer.MAX_VALUE));
    }

    @Test
    void addProducts_shouldRejectMissingProduct()
    {
        when(productService.getByIds(any()))
                .thenReturn(List.of(product(1, "3.99", 10)));

        assertRejected(HttpStatus.CONFLICT, Map.of(1, 1, 5, 1));
    }

    @Test
    void addProducts_shouldRejectNonPositiveQuantity()
    {
        when(productService.getByIds(any()))
                .thenReturn(List.of(product(1, "3.99", 10)));

        assertRejected(HttpStatus.BAD_REQUEST, Map.of(1, 0));
    }
}
