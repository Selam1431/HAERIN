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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;
import org.yearup.service.ShoppingCartService;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Base64;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.sql.init.mode=never"
})
class ShoppingCartConcurrencyTest
{
    // Temporary and isolated MySQL database
    @Container
    static final MySQLContainer mysql =
            new MySQLContainer("mysql:8.4")
                    .withDatabaseName("food_store_test")
                    .withUsername("test_user")
                    .withPassword("test_password");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ShoppingCartService shoppingCartService;

    // Override the normal application database configuration
    @DynamicPropertySource
    static void configureDatabase(
            DynamicPropertyRegistry registry) throws Exception
    {
        // Read our actual application schema
        String schema = Files.readString(
                Path.of("database", "food_store", "01_schema.sql"),
                StandardCharsets.UTF_8
        );

        // Retarget only the quoted database name
        schema = schema.replace(
                "`food_store`",
                "`food_store_test`"
        );

        // Initialize the temporary MySQL database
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

        // Connect Spring Boot to Testcontainers, not H2
        registry.add("spring.datasource.url",
                mysql::getJdbcUrl);

        registry.add("spring.datasource.username",
                mysql::getUsername);

        registry.add("spring.datasource.password",
                mysql::getPassword);

        registry.add("spring.datasource.driver-class-name",
                () -> "com.mysql.cj.jdbc.Driver");

        // Test-only JWT secret
        registry.add("jwt.secret",
                () -> Base64.getEncoder()
                        .encodeToString(new byte[64]));

        registry.add("jwt.token-timeout-seconds",
                () -> "3600");
    }

    // Reset and prepare test data before every test
    @BeforeEach
    void setUp()
    {
        // Safety check: never modify the main application database
        assertEquals("food_store_test",
                jdbcTemplate.queryForObject(
                        "SELECT DATABASE()", String.class));

        // Delete records in foreign key dependency order
        jdbcTemplate.update("DELETE FROM shopping_cart");
        jdbcTemplate.update("DELETE FROM products");
        jdbcTemplate.update("DELETE FROM categories");
        jdbcTemplate.update("DELETE FROM users");

        // Create two test customers
        jdbcTemplate.update("""
                INSERT INTO users
                (user_id, username, hashed_password, role)
                VALUES
                (1, 'customer1', 'unused-password', 'ROLE_USER'),
                (2, 'customer2', 'unused-password', 'ROLE_USER')
                """);

        // Create a test category
        jdbcTemplate.update("""
                INSERT INTO categories (category_id, name)
                VALUES (1, 'Fresh Market')
                """);

        // Product with 100 units in stock
        jdbcTemplate.update("""
                INSERT INTO products
                (product_id, name, price, category_id, stock)
                VALUES (1, 'Organic Bananas', 3.99, 1, 100)
                """);

        // Product with limited stock
        jdbcTemplate.update("""
                INSERT INTO products
                (product_id, name, price, category_id, stock)
                VALUES (2, 'Fresh Ginger', 1.99, 1, 5)
                """);
    }

    // Test 1: Verify the isolated database connection
    @Test
    void shouldConnectToIsolatedMySqlDatabase()
    {
        String databaseName = jdbcTemplate.queryForObject(
                "SELECT DATABASE()",
                String.class
        );

        assertEquals("food_store_test", databaseName);

        String version = jdbcTemplate.queryForObject(
                "SELECT VERSION()",
                String.class
        );

        assertNotNull(version);
        assertTrue(version.startsWith("8.4"));

        System.out.println("Database: " + databaseName);
        System.out.println("MySQL version: " + version);
    }

    // Test 2: Verify all application tables were created
    @Test
    void shouldInitializeApplicationSchema()
    {
        Integer tableCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM information_schema.tables
                WHERE table_schema = DATABASE()
                AND table_type = 'BASE TABLE'
                """,
                Integer.class
        );

        assertEquals(15, tableCount);

        Integer cartCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM shopping_cart",
                Integer.class
        );

        assertEquals(0, cartCount);
    }

    // Test 3: Verify concurrent additions do not cause lost updates
    // or duplicate cart records
    @Test
    void shouldHandleConcurrentAdditionsWithoutDuplicateRows()
            throws Exception
    {
        // Ensure we are using the isolated test database
        assertEquals("food_store_test",
                jdbcTemplate.queryForObject(
                        "SELECT DATABASE()", String.class));

        int requestCount = 10;

        // Create a thread pool for 10 concurrent operations
        ExecutorService executor =
                Executors.newFixedThreadPool(requestCount);

        // Ensure all threads are ready before starting
        CountDownLatch ready = new CountDownLatch(requestCount);

        // Release all threads together
        CountDownLatch start = new CountDownLatch(1);

        // Track the result of every operation
        List<Future<?>> futures = new ArrayList<>();

        try
        {
            // Prepare 10 concurrent cart additions
            for (int i = 0; i < requestCount; i++)
            {
                futures.add(executor.submit(() -> {

                    ready.countDown();

                    // Wait until all threads are ready
                    if (!start.await(10, TimeUnit.SECONDS))
                    {
                        throw new IllegalStateException(
                                "Start timeout");
                    }

                    // Same customer, same product
                    shoppingCartService.addProduct(1, 1);

                    return null;
                }));
            }

            // Confirm that all threads are ready
            assertTrue(
                    ready.await(10, TimeUnit.SECONDS),
                    "Not all threads became ready"
            );

            // Start all operations together
            start.countDown();

            // Wait for every operation to finish successfully
            for (Future<?> future : futures)
            {
                future.get(30, TimeUnit.SECONDS);
            }

            // Verify that only one cart record exists
            Integer rowCount = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM shopping_cart
                    WHERE user_id = 1 AND product_id = 1
                    """,
                    Integer.class
            );

            assertEquals(
                    1,
                    rowCount,
                    "Duplicate cart records detected"
            );

            // Verify that no quantity updates were lost
            Integer quantity = jdbcTemplate.queryForObject(
                    """
                    SELECT quantity
                    FROM shopping_cart
                    WHERE user_id = 1 AND product_id = 1
                    """,
                    Integer.class
            );

            assertEquals(
                    requestCount,
                    quantity,
                    "Concurrent cart updates were lost"
            );

            System.out.println("Concurrent operations: " + requestCount);
            System.out.println("Cart records: " + rowCount);
            System.out.println("Final quantity: " + quantity);
        }
        finally
        {
            // Release waiting threads if the test fails
            start.countDown();

            // Shut down the thread pool
            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(30, TimeUnit.SECONDS),
                    "Executor failed to terminate"
            );
        }
    }
}