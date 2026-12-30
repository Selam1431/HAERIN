package org.yearup.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.IllegalTransactionStateException;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import org.yearup.models.Product;
import org.yearup.models.dto.OrderResponseDto;
import org.yearup.service.OrderService;
import org.yearup.service.ProductService;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;

import java.util.Base64;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.sql.init.mode=never"
})
class OrderCheckoutIntegrationTest
{
    @Container
    static MySQLContainer mysql =
            new MySQLContainer("mysql:8.4")
                    .withDatabaseName("food_store_test")
                    .withUsername("test_user")
                    .withPassword("test_password")
                    .withCommand("--log-bin-trust-function-creators=1");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OrderService orderService;

    @Autowired
    private ProductService productService;

    // ==========================================
    // DATABASE CONFIGURATION
    // ==========================================

    @DynamicPropertySource
    static void configureDatabase(
            DynamicPropertyRegistry registry) throws Exception
    {
        String schema = Files.readString(
                Path.of(
                        "database",
                        "food_store",
                        "01_schema.sql"
                ),
                StandardCharsets.UTF_8
        );

        // Retarget the schema to the isolated test database.
        schema = schema.replace(
                "`food_store`",
                "`food_store_test`"
        );

        try (Connection connection = DriverManager.getConnection(
                mysql.getJdbcUrl(),
                mysql.getUsername(),
                mysql.getPassword()))
        {
            ScriptUtils.executeSqlScript(
                    connection,
                    new ByteArrayResource(
                            schema.getBytes(StandardCharsets.UTF_8)
                    )
            );
        }

        registry.add(
                "spring.datasource.url",
                mysql::getJdbcUrl
        );

        registry.add(
                "spring.datasource.username",
                mysql::getUsername
        );

        registry.add(
                "spring.datasource.password",
                mysql::getPassword
        );

        registry.add(
                "spring.datasource.driver-class-name",
                mysql::getDriverClassName
        );

        registry.add(
                "jwt.secret",
                () -> Base64.getEncoder()
                        .encodeToString(new byte[64])
        );

        registry.add(
                "jwt.token-timeout-seconds",
                () -> 3600
        );
    }

    // ==========================================
    // TEST DATA
    // ==========================================

    @BeforeEach
    void setUp()
    {
        // Safety check before deleting any test data.
        assertEquals(
                "food_store_test",
                jdbcTemplate.queryForObject(
                        "SELECT DATABASE()",
                        String.class
                )
        );

        // Delete records in foreign-key dependency order.
        jdbcTemplate.update("DELETE FROM order_line_items");
        jdbcTemplate.update("DELETE FROM orders");
        jdbcTemplate.update("DELETE FROM shopping_cart");
        jdbcTemplate.update("DELETE FROM profiles");
        jdbcTemplate.update("DELETE FROM products");
        jdbcTemplate.update("DELETE FROM categories");
        jdbcTemplate.update("DELETE FROM users");

        // Create two independent customers.
        jdbcTemplate.update("""
                INSERT INTO users
                (user_id, username, hashed_password, role)
                VALUES
                (1, 'customer1', 'unused-password', 'ROLE_USER'),
                (2, 'customer2', 'unused-password', 'ROLE_USER')
                """);

        // Create valid shipping profiles.
        jdbcTemplate.update("""
                INSERT INTO profiles
                (user_id, first_name, last_name, phone,
                 email, address, city, state, zip)
                VALUES
                (1, 'First', 'Customer', '',
                 'first@example.com', '123 Main Street',
                 'Seattle', 'WA', '98101'),

                (2, 'Second', 'Customer', '',
                 'second@example.com', '456 Lake Street',
                 'Bellevue', 'WA', '98004')
                """);

        // Create a test category.
        jdbcTemplate.update("""
                INSERT INTO categories
                (category_id, name, description)
                VALUES
                (1, 'Fresh Market', 'Test products')
                """);

        // Create test products with known inventory.
        jdbcTemplate.update("""
                INSERT INTO products
                (product_id, name, price, category_id, stock, featured)
                VALUES
                (1, 'Organic Bananas', 3.99, 1, 100, false),
                (2, 'Fresh Ginger', 1.99, 1, 90, false)
                """);
    }

    // ==========================================
    // HELPER METHODS
    // ==========================================

    private void addCartItem(
            int userId,
            int productId,
            int quantity)
    {
        jdbcTemplate.update("""
                INSERT INTO shopping_cart
                (user_id, product_id, quantity)
                VALUES (?, ?, ?)
                """,
                userId,
                productId,
                quantity
        );
    }

    private int getStock(int productId)
    {
        return jdbcTemplate.queryForObject("""
                SELECT stock FROM products
                WHERE product_id = ?
                """,
                Integer.class,
                productId
        );
    }

    private int getOrderCount()
    {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM orders",
                Integer.class
        );
    }

    private int getLineItemCount()
    {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM order_line_items",
                Integer.class
        );
    }

    private int getCartCount(int userId)
    {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM shopping_cart
                WHERE user_id = ?
                """,
                Integer.class,
                userId
        );
    }

    // Execute checkout and return its HTTP-style status.
    private int attemptCheckout(int userId)
    {
        try
        {
            orderService.checkout(userId);
            return 201;
        }
        catch (ResponseStatusException exception)
        {
            return exception.getStatusCode().value();
        }
    }

    // Run two checkout requests concurrently.
    private List<Integer> runConcurrentCheckouts(
            int firstUserId,
            int secondUserId) throws Exception
    {
        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try
        {
            Future<Integer> first = executor.submit(() ->
            {
                ready.countDown();

                if (!start.await(10, TimeUnit.SECONDS))
                {
                    throw new IllegalStateException(
                            "Checkout start timeout"
                    );
                }

                return attemptCheckout(firstUserId);
            });

            Future<Integer> second = executor.submit(() ->
            {
                ready.countDown();

                if (!start.await(10, TimeUnit.SECONDS))
                {
                    throw new IllegalStateException(
                            "Checkout start timeout"
                    );
                }

                return attemptCheckout(secondUserId);
            });

            assertTrue(
                    ready.await(10, TimeUnit.SECONDS)
            );

            // Release both checkout threads together.
            start.countDown();

            return List.of(
                    first.get(30, TimeUnit.SECONDS),
                    second.get(30, TimeUnit.SECONDS)
            );
        }
        finally
        {
            start.countDown();

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            30,
                            TimeUnit.SECONDS
                    )
            );
        }
    }

    // ==========================================
    // TEST 1: SUCCESSFUL DATABASE CHECKOUT
    // ==========================================

    @Test
    void checkout_shouldPersistCompleteOrder()
    {
        addCartItem(1, 1, 2);
        addCartItem(1, 2, 3);

        OrderResponseDto response =
                orderService.checkout(1);

        assertTrue(response.orderId() > 0);

        assertEquals(
                new BigDecimal("13.95"),
                response.total()
        );

        assertEquals(1, getOrderCount());
        assertEquals(2, getLineItemCount());

        // Verify inventory was actually updated in MySQL.
        assertEquals(98, getStock(1));
        assertEquals(87, getStock(2));

        // Verify the shopping cart was cleared.
        assertEquals(0, getCartCount(1));

        int savedUserId = jdbcTemplate.queryForObject("""
                SELECT user_id FROM orders
                WHERE order_id = ?
                """,
                Integer.class,
                response.orderId()
        );

        assertEquals(1, savedUserId);
    }

    // ==========================================
    // TEST 2: REAL DATABASE USER ISOLATION
    // ==========================================

    @Test
    void checkout_shouldNotClearAnotherCustomersCart()
    {
        addCartItem(1, 1, 2);
        addCartItem(2, 1, 5);

        orderService.checkout(1);

        assertEquals(0, getCartCount(1));
        assertEquals(1, getCartCount(2));

        int secondCustomerQuantity =
                jdbcTemplate.queryForObject("""
                        SELECT quantity FROM shopping_cart
                        WHERE user_id = 2
                        AND product_id = 1
                        """,
                        Integer.class
                );

        assertEquals(5, secondCustomerQuantity);
        assertEquals(98, getStock(1));
        assertEquals(1, getOrderCount());
    }

    // ==========================================
    // TEST 3: INSUFFICIENT STOCK
    // ==========================================

    @Test
    void checkout_shouldLeaveDatabaseUnchanged_whenStockIsInsufficient()
    {
        addCartItem(1, 1, 2);
        addCartItem(1, 2, 91);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> orderService.checkout(1)
        );

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode()
        );

        assertEquals(0, getOrderCount());
        assertEquals(0, getLineItemCount());

        assertEquals(100, getStock(1));
        assertEquals(90, getStock(2));

        assertEquals(2, getCartCount(1));
    }

    // ==========================================
    // TEST 4: PREVENT OVERSELLING
    // ==========================================

    @Test
    void checkout_shouldPreventConcurrentOverselling()
            throws Exception
    {
        jdbcTemplate.update("""
                UPDATE products
                SET stock = 1
                WHERE product_id = 1
                """);

        addCartItem(1, 1, 1);
        addCartItem(2, 1, 1);

        List<Integer> results =
                runConcurrentCheckouts(1, 2);

        assertEquals(
                List.of(201, 409),
                results.stream().sorted().toList()
        );

        assertEquals(1, getOrderCount());
        assertEquals(1, getLineItemCount());
        assertEquals(0, getStock(1));

        // Only the successful customer's cart is cleared.
        assertEquals(
                1,
                getCartCount(1) + getCartCount(2)
        );

        int successfulUserId =
                jdbcTemplate.queryForObject(
                        "SELECT user_id FROM orders",
                        Integer.class
                );

        int unsuccessfulUserId =
                successfulUserId == 1 ? 2 : 1;

        assertEquals(0, getCartCount(successfulUserId));
        assertEquals(1, getCartCount(unsuccessfulUserId));

        System.out.println(
                "Concurrent overselling test: " + results
        );
    }

    // ==========================================
    // TEST 5: PREVENT DUPLICATE CHECKOUT
    // ==========================================

    @Test
    void checkout_shouldPreventConcurrentDuplicateOrders()
            throws Exception
    {
        addCartItem(1, 1, 2);

        // Same customer submits checkout twice.
        List<Integer> results =
                runConcurrentCheckouts(1, 1);

        assertEquals(
                List.of(201, 400),
                results.stream().sorted().toList()
        );

        assertEquals(1, getOrderCount());
        assertEquals(1, getLineItemCount());
        assertEquals(98, getStock(1));
        assertEquals(0, getCartCount(1));

        System.out.println(
                "Duplicate checkout test: " + results
        );
    }

    // ==========================================
    // TEST 6: CONCURRENT SUCCESSFUL CHECKOUTS
    // ==========================================

    @Test
    void checkout_shouldAllowBothCustomers_whenStockIsSufficient()
            throws Exception
    {
        addCartItem(1, 1, 2);
        addCartItem(2, 1, 3);

        List<Integer> results =
                runConcurrentCheckouts(1, 2);

        assertEquals(
                List.of(201, 201),
                results
        );

        assertEquals(2, getOrderCount());
        assertEquals(2, getLineItemCount());

        // Verify that no inventory updates were lost.
        assertEquals(95, getStock(1));

        assertEquals(0, getCartCount(1));
        assertEquals(0, getCartCount(2));
    }

    // ==========================================
    // TEST 7: FORCED TRANSACTION ROLLBACK
    // ==========================================

    @Test
    void checkout_shouldRollbackEverything_whenCartDeletionFails()
    {
        addCartItem(1, 1, 2);
        addCartItem(1, 2, 3);

        // Another customer's cart must remain unchanged.
        addCartItem(2, 1, 5);

        // Force a database failure during cart deletion.
        jdbcTemplate.execute("""
                CREATE TRIGGER fail_checkout_cart_delete
                BEFORE DELETE ON shopping_cart
                FOR EACH ROW
                SIGNAL SQLSTATE '45000'
                SET MESSAGE_TEXT = 'Forced checkout failure'
                """);

        try
        {
            // Checkout must fail during database synchronization.
            DataAccessException exception = assertThrows(
                    DataAccessException.class,
                    () -> orderService.checkout(1)
            );

            // Confirm that our intentional failure occurred.
            assertTrue(
                    exception.getMostSpecificCause()
                            .getMessage()
                            .contains("Forced checkout failure")
            );

            // Verify that order inserts were rolled back.
            assertEquals(0, getOrderCount());

            // Verify that order line item inserts were rolled back.
            assertEquals(0, getLineItemCount());

            // Verify that inventory remains unchanged.
            assertEquals(100, getStock(1));
            assertEquals(90, getStock(2));

            // Verify that both customers retain their carts.
            assertEquals(2, getCartCount(1));
            assertEquals(1, getCartCount(2));

            int bananaQuantity = jdbcTemplate.queryForObject("""
                    SELECT quantity FROM shopping_cart
                    WHERE user_id = 1
                    AND product_id = 1
                    """,
                    Integer.class
            );

            int gingerQuantity = jdbcTemplate.queryForObject("""
                    SELECT quantity FROM shopping_cart
                    WHERE user_id = 1
                    AND product_id = 2
                    """,
                    Integer.class
            );

            assertEquals(2, bananaQuantity);
            assertEquals(3, gingerQuantity);

            System.out.println(
                    "Forced checkout failure: rollback verified"
            );
        }
        finally
        {
            // Always remove the trigger, even if assertions fail.
            jdbcTemplate.execute("""
                    DROP TRIGGER IF EXISTS fail_checkout_cart_delete
                    """);
        }

        // Verify that checkout works after removing the failure.
        OrderResponseDto response =
                orderService.checkout(1);

        assertEquals(
                new BigDecimal("13.95"),
                response.total()
        );

        assertEquals(1, getOrderCount());
        assertEquals(2, getLineItemCount());

        assertEquals(98, getStock(1));
        assertEquals(87, getStock(2));

        assertEquals(0, getCartCount(1));
        assertEquals(1, getCartCount(2));
    }

    // ==========================================
    // TEST 8: PRODUCT LOCK TRANSACTION ENFORCEMENT
    // ==========================================

    @Test
    void productLock_shouldRequireActiveTransaction()
    {
        // Propagation.MANDATORY requires an existing transaction.
        assertThrows(
                IllegalTransactionStateException.class,
                () -> productService.getByIdsForUpdate(List.of(1))
        );

        // Verify that inventory remains unchanged.
        assertEquals(100, getStock(1));
    }

    // ==========================================
    // TEST 9: PRODUCT UPDATE DIRTY CHECKING
    // ==========================================

    @Test
    void productUpdate_shouldPersistChangesThroughDirtyChecking()
    {
        Product updatedProduct = new Product();

        updatedProduct.setName("Premium Organic Bananas");
        updatedProduct.setPrice(new BigDecimal("4.99"));
        updatedProduct.setCategoryId(1);
        updatedProduct.setDescription("Updated product description");
        updatedProduct.setSubCategory("Fruit");
        updatedProduct.setStock(150);
        updatedProduct.setFeatured(true);
        updatedProduct.setImageUrl("bananas.jpg");

        // Execute the actual transactional service method.
        Product result =
                productService.update(1, updatedProduct);

        assertEquals(1, result.getProductId());

        // Read directly from MySQL to verify committed changes.
        String savedName = jdbcTemplate.queryForObject("""
                SELECT name FROM products
                WHERE product_id = 1
                """,
                String.class
        );

        BigDecimal savedPrice = jdbcTemplate.queryForObject("""
                SELECT price FROM products
                WHERE product_id = 1
                """,
                BigDecimal.class
        );

        Boolean savedFeatured = jdbcTemplate.queryForObject("""
                SELECT featured FROM products
                WHERE product_id = 1
                """,
                Boolean.class
        );

        assertEquals("Premium Organic Bananas", savedName);

        assertEquals(
                new BigDecimal("4.99"),
                savedPrice
        );

        assertEquals(150, getStock(1));
        assertEquals(Boolean.TRUE, savedFeatured);

        // Verify that the other product remains unchanged.
        assertEquals(90, getStock(2));

        System.out.println(
                "Product update: Hibernate dirty checking verified"
        );
    }
}