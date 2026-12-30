package org.yearup.repository;

import jakarta.persistence.EntityManager;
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

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void setUp()
    {
        // Customer 1 has two different products
        saveCartItem(1, 1, 2);
        saveCartItem(1, 2, 3);

        // Customer 2 has one product
        saveCartItem(2, 1, 5);

        entityManager.clear();
    }

    // ==========================================
    // REUSABLE HELPER METHODS
    // ==========================================

    private CartItem saveCartItem(
            int userId, int productId, int quantity)
    {
        CartItem item = new CartItem();

        item.setUserId(userId);
        item.setProductId(productId);
        item.setQuantity(quantity);

        return shoppingCartRepository.saveAndFlush(item);
    }

    // Force database changes and clear Hibernate's cache
    private void flushAndClear()
    {
        entityManager.flush();
        entityManager.clear();
    }

    // ==========================================
    // GET: RETRIEVE CART ITEMS
    // ==========================================

    // Test 1: Retrieve all items belonging to a customer
    @Test
    void findByUserId_shouldReturnAllUserItems()
    {
        List<CartItem> items =
                shoppingCartRepository.findByUserId(1);

        assertEquals(2, items.size());
    }

    // Test 2: Return empty list for a user without items
    @Test
    void findByUserId_shouldReturnEmptyList()
    {
        List<CartItem> items =
                shoppingCartRepository.findByUserId(9999);

        assertTrue(items.isEmpty());
    }

    // Test 3: Keep different customers' carts separated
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
                shoppingCartRepository.findByUserId(2)
                        .getFirst();

        assertEquals(2, firstCustomerItem.getQuantity());
        assertEquals(5, secondCustomerItem.getQuantity());
    }

    // ==========================================
    // POST: INSERT AND FIND CART ITEMS
    // ==========================================

    // Test 6: Persist a new cart item
    @Test
    void save_shouldPersistNewCartItem()
    {
        CartItem savedItem = saveCartItem(1, 3, 1);

        flushAndClear();

        CartItem retrievedItem = shoppingCartRepository
                .findByUserIdAndProductId(1, 3);

        assertNotNull(retrievedItem);

        assertTrue(savedItem.getCartItemId() > 0);

        assertEquals(savedItem.getCartItemId(),
                retrievedItem.getCartItemId());

        assertEquals(1, retrievedItem.getUserId());
        assertEquals(3, retrievedItem.getProductId());
        assertEquals(1, retrievedItem.getQuantity());

        assertEquals(3,
                shoppingCartRepository.findByUserId(1).size());
    }

    // Test 7: Find correct item using user and product IDs
    @Test
    void findByUserIdAndProductId_shouldReturnCorrectItem()
    {
        CartItem firstCustomerItem = shoppingCartRepository
                .findByUserIdAndProductId(1, 1);

        CartItem secondCustomerItem = shoppingCartRepository
                .findByUserIdAndProductId(2, 1);

        assertNotNull(firstCustomerItem);
        assertNotNull(secondCustomerItem);

        assertEquals(1, firstCustomerItem.getUserId());
        assertEquals(2, firstCustomerItem.getQuantity());

        assertEquals(2, secondCustomerItem.getUserId());
        assertEquals(5, secondCustomerItem.getQuantity());

        assertNotEquals(
                firstCustomerItem.getCartItemId(),
                secondCustomerItem.getCartItemId()
        );
    }

    // Test 8: Return null when the item does not exist
    @Test
    void findByUserIdAndProductId_shouldReturnNull()
    {
        CartItem missingItem = shoppingCartRepository
                .findByUserIdAndProductId(1, 9999);

        assertNull(missingItem);

        // Product 2 exists in customer 1's cart,
        // but not in customer 2's cart.
        CartItem otherCustomerItem = shoppingCartRepository
                .findByUserIdAndProductId(2, 2);

        assertNull(otherCustomerItem);
    }

    // ==========================================
    // PUT: UPDATE CART ITEM QUANTITY
    // ==========================================

    // Test 9: Update quantity without inserting another row
    @Test
    void save_shouldUpdateExistingQuantity()
    {
        CartItem item = shoppingCartRepository
                .findByUserIdAndProductId(1, 1);

        assertNotNull(item);

        int originalId = item.getCartItemId();

        item.setQuantity(10);

        shoppingCartRepository.saveAndFlush(item);

        flushAndClear();

        CartItem updatedItem = shoppingCartRepository
                .findByUserIdAndProductId(1, 1);

        assertNotNull(updatedItem);

        assertEquals(10, updatedItem.getQuantity());

        // The original row must be updated, not replaced
        assertEquals(originalId,
                updatedItem.getCartItemId());

        // Customer 1 must still have exactly two rows
        assertEquals(2,
                shoppingCartRepository.findByUserId(1).size());

        // Customer 2's quantity must remain unchanged
        CartItem otherCustomerItem = shoppingCartRepository
                .findByUserIdAndProductId(2, 1);

        assertNotNull(otherCustomerItem);
        assertEquals(5, otherCustomerItem.getQuantity());
    }

    // ==========================================
    // DELETE: CLEAR SHOPPING CART
    // ==========================================

    // Test 10: Delete all items belonging to a customer
    @Test
    void deleteByUserId_shouldRemoveAllUserItems()
    {
        shoppingCartRepository.deleteByUserId(1);

        flushAndClear();

        List<CartItem> items =
                shoppingCartRepository.findByUserId(1);

        assertTrue(items.isEmpty());

        assertNull(shoppingCartRepository
                .findByUserIdAndProductId(1, 1));

        assertNull(shoppingCartRepository
                .findByUserIdAndProductId(1, 2));
    }

    // Test 11: Safely delete an already empty cart
    @Test
    void deleteByUserId_shouldAllowEmptyCartDeletion()
    {
        assertDoesNotThrow(() ->
        {
            shoppingCartRepository.deleteByUserId(9999);

            flushAndClear();
        });

        assertTrue(shoppingCartRepository
                .findByUserId(9999).isEmpty());

        assertEquals(3, shoppingCartRepository.count());
    }

    // Test 12: Deleting one cart must not affect another
    @Test
    void deleteByUserId_shouldPreserveOtherUsersCarts()
    {
        shoppingCartRepository.deleteByUserId(1);

        flushAndClear();

        assertTrue(shoppingCartRepository
                .findByUserId(1).isEmpty());

        List<CartItem> secondCart =
                shoppingCartRepository.findByUserId(2);

        assertEquals(1, secondCart.size());

        CartItem remainingItem = secondCart.getFirst();

        assertEquals(2, remainingItem.getUserId());
        assertEquals(1, remainingItem.getProductId());
        assertEquals(5, remainingItem.getQuantity());

        assertEquals(1, shoppingCartRepository.count());
    }

    // ==========================================
    // DELETE: REMOVE ONE PRODUCT
    // ==========================================

    // Test 13: Remove one product and keep everything else
    @Test
    void deleteByUserIdAndProductId_shouldRemoveOnlyThatItem()
    {
        assertEquals(1, shoppingCartRepository
                .deleteByUserIdAndProductId(1, 1));

        flushAndClear();

        assertNull(shoppingCartRepository.findByUserIdAndProductId(1, 1));

        // The customer's other product
        assertEquals(3, shoppingCartRepository
                .findByUserIdAndProductId(1, 2).getQuantity());

        // The same product in another customer's cart
        assertEquals(5, shoppingCartRepository
                .findByUserIdAndProductId(2, 1).getQuantity());
    }

    // Test 14: Report that nothing was removed
    @Test
    void deleteByUserIdAndProductId_shouldReturnZero_whenNotInThisCart()
    {
        // Product 2 is only in customer 1's cart
        assertEquals(0, shoppingCartRepository
                .deleteByUserIdAndProductId(2, 2));
        assertEquals(0, shoppingCartRepository
                .deleteByUserIdAndProductId(1, 9999));

        flushAndClear();

        assertEquals(3, shoppingCartRepository.count());
    }
}
