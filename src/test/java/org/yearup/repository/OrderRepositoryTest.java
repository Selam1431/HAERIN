package org.yearup.repository;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import org.yearup.models.Order;
import org.yearup.models.OrderLineItem;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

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

    // ==========================================
    // ORDER HISTORY
    // ==========================================

    private int createSecondCustomer()
    {
        entityManager.createNativeQuery("""
                INSERT INTO users
                (username, hashed_password, role)
                VALUES ('secondcustomer', 'test-password', 'ROLE_USER')
                """).executeUpdate();

        return ((Number) entityManager.createNativeQuery("""
                SELECT user_id FROM users
                WHERE username = 'secondcustomer'
                """).getSingleResult()).intValue();
    }

    private Order saveOrder(int ownerId, LocalDateTime date)
    {
        return orderRepository.saveAndFlush(new Order(
                ownerId,
                date,
                "123 Main Street",
                "Seattle",
                "WA",
                "98101",
                new BigDecimal("0.00")
        ));
    }

    // Test 8: Only the customer's own orders, newest first.
    @Test
    void findByUserId_shouldReturnOwnOrdersNewestFirst()
    {
        int otherId = createSecondCustomer();

        Order oldest = saveOrder(userId, orderDate.minusDays(3));
        Order newest = saveOrder(userId, orderDate);
        saveOrder(otherId, orderDate.plusDays(1));
        // The same second as the newest order, but saved later
        Order sameTime = saveOrder(userId, orderDate);

        entityManager.clear();

        List<Integer> orderIds = orderRepository
                .findByUserIdOrderByDateDescOrderIdDesc(
                        userId, PageRequest.of(0, 20))
                .stream().map(Order::getOrderId).toList();

        assertEquals(List.of(sameTime.getOrderId(), newest.getOrderId(),
                oldest.getOrderId()), orderIds);
    }

    // Orders of the same second must neither repeat nor go missing.
    @Test
    void findByUserId_shouldSplitEqualDatesIntoExactPages()
    {
        int otherId = createSecondCustomer();
        List<Integer> expected = new ArrayList<>();

        for (int i = 0; i < 7; i++)
        {
            expected.addFirst(saveOrder(userId, orderDate).getOrderId());
            saveOrder(otherId, orderDate);
        }

        entityManager.clear();

        List<Integer> read = new ArrayList<>();

        for (int number = 0; number < 4; number++)
        {
            Page<Order> page = orderRepository
                    .findByUserIdOrderByDateDescOrderIdDesc(
                            userId, PageRequest.of(number, 3));

            assertEquals(7, page.getTotalElements());
            assertEquals(List.of(3, 3, 1, 0).get(number),
                    page.getNumberOfElements());
            page.forEach(order -> read.add(order.getOrderId()));
        }

        assertEquals(expected, read);
    }

    @Test
    void names_shouldBeOptional_andSurviveLaterChanges()
    {
        Order order = createOrder();
        order.setCustomerName("Test Customer");
        orderRepository.saveAndFlush(order);
        int oldOrderId = saveOrder(userId, orderDate).getOrderId();

        OrderLineItem item = new OrderLineItem(order.getOrderId(), productId,
                new BigDecimal("3.99"), 1, BigDecimal.ZERO);
        item.setProductName("Order Test Bananas");
        orderLineItemRepository.saveAndFlush(item);

        entityManager.createNativeQuery("""
                UPDATE products SET name = 'Renamed' WHERE product_id = :id
                """).setParameter("id", productId).executeUpdate();
        entityManager.clear();

        assertEquals("Test Customer", orderRepository
                .findById(order.getOrderId()).orElseThrow().getCustomerName());
        assertNull(orderRepository
                .findById(oldOrderId).orElseThrow().getCustomerName());
        assertEquals("Order Test Bananas", orderLineItemRepository
                .findById(item.getOrderLineItemId()).orElseThrow()
                .getProductName());
    }

    // Test 9: An order is found only together with its owner.
    @Test
    void findByOrderIdAndUserId_shouldRequireTheOwner()
    {
        int otherId = createSecondCustomer();
        int orderId = saveOrder(userId, orderDate).getOrderId();

        entityManager.clear();

        assertTrue(orderRepository
                .findByOrderIdAndUserId(orderId, userId).isPresent());
        assertTrue(orderRepository
                .findByOrderIdAndUserId(orderId, otherId).isEmpty());
        assertTrue(orderRepository
                .findByOrderIdAndUserId(-1, userId).isEmpty());
    }

    // Test 10: Items of the requested orders only, in saved order.
    @Test
    void findByOrderIdIn_shouldReturnItemsOfTheseOrders()
    {
        Order first = saveOrder(userId, orderDate);
        Order second = saveOrder(userId, orderDate);
        Order ignored = saveOrder(userId, orderDate);

        for (Order order : List.of(second, first, ignored, first))
        {
            orderLineItemRepository.saveAndFlush(new OrderLineItem(
                    order.getOrderId(), productId,
                    new BigDecimal("3.99"), 1, new BigDecimal("0.00")));
        }

        entityManager.clear();

        List<OrderLineItem> items = orderLineItemRepository
                .findByOrderIdInOrderByOrderLineItemId(
                        List.of(first.getOrderId(), second.getOrderId()));

        assertEquals(List.of(second.getOrderId(), first.getOrderId(),
                        first.getOrderId()),
                items.stream().map(OrderLineItem::getOrderId).toList());
    }
}
