package org.yearup.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.yearup.models.CartItem;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class ShoppingCartRepositoryTest
{
    @Autowired
    private ShoppingCartRepository shoppingCartRepository;

    @BeforeEach
    void setUp()
    {
        // Customer 1 has two different products
        saveCartItem(1, 1, 2);
        saveCartItem(1, 2, 3);

        // Customer 2 has one product
        saveCartItem(2, 1, 5);
    }

    // Helper method to create test cart rows
    private CartItem saveCartItem(
            int userId, int productId, int quantity)
    {
        CartItem item = new CartItem();

        item.setUserId(userId);
        item.setProductId(productId);
        item.setQuantity(quantity);

        return shoppingCartRepository.saveAndFlush(item);
    }

    // Test 1: Retrieve all items belonging to a customer
    @Test
    void findByUserId_shouldReturnAllUserItems()
    {
        List<CartItem> items =
                shoppingCartRepository.findByUserId(1);

        assertEquals(2, items.size());
    }

    // Test 2: Return an empty list for a user without items
    @Test
    void findByUserId_shouldReturnEmptyList()
    {
        List<CartItem> items =
                shoppingCartRepository.findByUserId(9999);

        assertTrue(items.isEmpty());
    }

    // Test 3: Prevent mixing different customers' carts
    @Test
    void findByUserId_shouldKeepUsersSeparated()
    {
        List<CartItem> firstCart =
                shoppingCartRepository.findByUserId(1);

        List<CartItem> secondCart =
                shoppingCartRepository.findByUserId(2);

        assertEquals(2, firstCart.size());
        assertEquals(1, secondCart.size());

        assertTrue(firstCart.stream()
                .allMatch(item -> item.getUserId() == 1));

        assertTrue(secondCart.stream()
                .allMatch(item -> item.getUserId() == 2));
    }

    // Test 4: Verify stored product IDs
    @Test
    void findByUserId_shouldReturnCorrectProducts()
    {
        List<Integer> productIds = shoppingCartRepository
                .findByUserId(1)
                .stream()
                .map(CartItem::getProductId)
                .toList();

        assertEquals(2, productIds.size());
        assertTrue(productIds.contains(1));
        assertTrue(productIds.contains(2));
    }

    // Test 5: Verify quantities are stored per customer
    @Test
    void findByUserId_shouldReturnCorrectQuantities()
    {
        List<CartItem> firstCart =
                shoppingCartRepository.findByUserId(1);

        CartItem firstCustomerItem = firstCart.stream()
                .filter(item -> item.getProductId() == 1)
                .findFirst()
                .orElseThrow();

        CartItem secondCustomerItem =
                shoppingCartRepository.findByUserId(2).getFirst();

        assertEquals(2, firstCustomerItem.getQuantity());
        assertEquals(5, secondCustomerItem.getQuantity());
    }
}