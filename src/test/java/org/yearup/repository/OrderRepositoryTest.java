package org.yearup.repository;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import org.yearup.models.Order;
import org.yearup.models.OrderLineItem;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class OrderRepositoryTest
{
    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderLineItemRepository orderLineItemRepository;

    @Autowired
    private EntityManager entityManager;

    private int userId;
    private int productId;

    private final LocalDateTime orderDate =
            LocalDateTime.of(2026, 12, 27, 18, 30);

    @BeforeEach
    void setUp()
    {
        // Create a test customer.
        entityManager.createNativeQuery("""
                INSERT INTO users
                (username, hashed_password, role)
                VALUES ('ordercustomer', 'test-password', 'ROLE_USER')
                """).executeUpdate();

        userId = ((Number) entityManager.createNativeQuery("""
                SELECT user_id FROM users
                WHERE username = 'ordercustomer'
                """).getSingleResult()).intValue();

        // Create a test category.
        entityManager.createNativeQuery("""
                INSERT INTO categories (name, description)
                VALUES ('Order Test Category', 'Test category')
                """).executeUpdate();

        int categoryId = ((Number) entityManager.createNativeQuery("""
                SELECT category_id FROM categories
                WHERE name = 'Order Test Category'
                """).getSingleResult()).intValue();

        // Create a test product.
        entityManager.createNativeQuery("""
                INSERT INTO products
                (name, price, category_id, stock, featured)
                VALUES ('Order Test Bananas', 3.99, :categoryId, 100, false)
                """)
                .setParameter("categoryId", categoryId)
                .executeUpdate();

        productId = ((Number) entityManager.createNativeQuery("""
                SELECT product_id FROM products
                WHERE name = 'Order Test Bananas'
                """).getSingleResult()).intValue();

        entityManager.flush();
        entityManager.clear();
    }

    // Helper method to create a valid order.
    private Order createOrder()
    {
        return new Order(
                userId,
                orderDate,
                "123 Main Street",
                "Seattle",
                "WA",
                "98101",
                new BigDecimal("0.00")
        );
    }

    // Test 1: Persist an order and generate its primary key.
    @Test
    void save_shouldGenerateOrderId()
    {
        Order saved = orderRepository.saveAndFlush(createOrder());

        assertTrue(saved.getOrderId() > 0);
        assertEquals(userId, saved.getUserId());
    }

    // Test 2: Retrieve a persisted order.
    @Test
    void findById_shouldReturnPersistedOrder()
    {
        Order saved = orderRepository.saveAndFlush(createOrder());

        int orderId = saved.getOrderId();

        entityManager.clear();

        Order result = orderRepository.findById(orderId)
                .orElseThrow();

        assertEquals(orderId, result.getOrderId());
        assertEquals(userId, result.getUserId());
        assertEquals(orderDate, result.getDate());
        assertEquals("123 Main Street", result.getAddress());
        assertEquals("Seattle", result.getCity());
        assertEquals("WA", result.getState());
        assertEquals("98101", result.getZip());

        assertEquals(
                0,
                new BigDecimal("0.00")
                        .compareTo(result.getShippingAmount())
        );
    }

    // Test 3: Nonexistent order returns an empty Optional.
    @Test
    void findById_shouldReturnEmpty_whenOrderDoesNotExist()
    {
        assertTrue(
                orderRepository.findById(-1).isEmpty()
        );
    }

    // Test 4: Persist an order line item.
    @Test
    void save_shouldPersistOrderLineItem()
    {
        Order order = orderRepository.saveAndFlush(createOrder());

        OrderLineItem item = new OrderLineItem(
                order.getOrderId(),
                productId,
                new BigDecimal("3.99"),
                2,
                new BigDecimal("0.00")
        );

        OrderLineItem saved =
                orderLineItemRepository.saveAndFlush(item);

        int lineItemId = saved.getOrderLineItemId();

        assertTrue(lineItemId > 0);

        entityManager.clear();

        OrderLineItem result = orderLineItemRepository
                .findById(lineItemId)
                .orElseThrow();

        assertEquals(order.getOrderId(), result.getOrderId());
        assertEquals(productId, result.getProductId());
        assertEquals(2, result.getQuantity());

        assertEquals(
                0,
                new BigDecimal("3.99")
                        .compareTo(result.getSalesPrice())
        );

        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(result.getDiscount())
        );
    }

    // Test 5: One order can contain multiple line items.
    @Test
    void save_shouldSupportMultipleLineItemsForOneOrder()
    {
        Order order = orderRepository.saveAndFlush(createOrder());

        OrderLineItem firstItem = new OrderLineItem(
                order.getOrderId(),
                productId,
                new BigDecimal("3.99"),
                2,
                BigDecimal.ZERO
        );

        OrderLineItem secondItem = new OrderLineItem(
                order.getOrderId(),
                productId,
                new BigDecimal("3.99"),
                3,
                BigDecimal.ZERO
        );

        orderLineItemRepository.save(firstItem);
        orderLineItemRepository.save(secondItem);
        orderLineItemRepository.flush();

        entityManager.clear();

        long count = ((Number) entityManager.createNativeQuery("""
                SELECT COUNT(*) FROM order_line_items
                WHERE order_id = :orderId
                """)
                .setParameter("orderId", order.getOrderId())
                .getSingleResult()).longValue();

        assertEquals(2L, count);
    }

    // Test 6: Historical sales price survives product price changes.
    @Test
    void orderLineItem_shouldPreserveHistoricalSalesPrice()
    {
        Order order = orderRepository.saveAndFlush(createOrder());

        OrderLineItem item = new OrderLineItem(
                order.getOrderId(),
                productId,
                new BigDecimal("3.99"),
                2,
                BigDecimal.ZERO
        );

        OrderLineItem saved =
                orderLineItemRepository.saveAndFlush(item);

        int lineItemId = saved.getOrderLineItemId();

        // Simulate an administrator increasing the product price.
        entityManager.createNativeQuery("""
                UPDATE products
                SET price = 5.99
                WHERE product_id = :productId
                """)
                .setParameter("productId", productId)
                .executeUpdate();

        entityManager.clear();

        OrderLineItem result = orderLineItemRepository
                .findById(lineItemId)
                .orElseThrow();

        assertEquals(
                0,
                new BigDecimal("3.99")
                        .compareTo(result.getSalesPrice())
        );
    }

    // Test 7: Historical shipping address survives profile changes.
    @Test
    void order_shouldPreserveHistoricalShippingAddress()
    {
        entityManager.createNativeQuery("""
                INSERT INTO profiles
                (user_id, first_name, last_name, phone,
                 email, address, city, state, zip)
                VALUES
                (:userId, 'Test', 'Customer', '',
                 'test@example.com', '123 Main Street',
                 'Seattle', 'WA', '98101')
                """)
                .setParameter("userId", userId)
                .executeUpdate();

        Order saved = orderRepository.saveAndFlush(createOrder());

        int orderId = saved.getOrderId();

        entityManager.createNativeQuery("""
                UPDATE profiles
                SET address = '456 Lake Street',
                    city = 'Bellevue',
                    zip = '98004'
                WHERE user_id = :userId
                """)
                .setParameter("userId", userId)
                .executeUpdate();

        entityManager.clear();

        Order result = orderRepository.findById(orderId)
                .orElseThrow();

        assertEquals("123 Main Street", result.getAddress());
        assertEquals("Seattle", result.getCity());
        assertEquals("98101", result.getZip());
    }
}