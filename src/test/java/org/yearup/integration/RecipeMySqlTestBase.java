package org.yearup.integration;

import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.mysql.MySQLContainer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Runs the full application against a disposable MySQL 8.4 container that
 * holds the real schema, the real seed and a few extra fixtures.
 * Subclasses share one container and one Spring context.
 */
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.show-sql=false",
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=WARN"
})
abstract class RecipeMySqlTestBase
{
    static final int CUSTOMER = 1;
    static final int OTHER_CUSTOMER = 2;

    // Started once per JVM and removed by Testcontainers when the JVM exits.
    private static final MySQLContainer MYSQL =
            new MySQLContainer("mysql:8.4")
                    .withDatabaseName("food_store_test")
                    .withUsername("test_user")
                    .withPassword("test_password");

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry)
            throws Exception
    {
        if (!MYSQL.isRunning())
        {
            MYSQL.start();
            loadDatabase();
        }

        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name",
                MYSQL::getDriverClassName);

        // Test-only JWT settings
        registry.add("jwt.secret",
                () -> Base64.getEncoder().encodeToString(new byte[64]));
        registry.add("jwt.token-timeout-seconds", () -> "3600");
    }

    private static void loadDatabase() throws Exception
    {
        String schema = Files.readString(
                        Path.of("database", "food_store", "01_schema.sql"))
                .replace("`food_store`", "`food_store_test`");

        // The seed is wrapped in a stored procedure, which needs the MySQL
        // client's DELIMITER command. Run its INSERT statements directly.
        String seedFile = Files.readString(
                Path.of("database", "food_store", "02_seed.sql"));
        String seed = seedFile.substring(
                seedFile.indexOf("INSERT INTO categories"),
                seedFile.indexOf("-- Final check before saving"));

        try (Connection connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword()))
        {
            for (String script : new String[]{schema, seed})
            {
                ScriptUtils.executeSqlScript(connection, new ByteArrayResource(
                        script.getBytes(StandardCharsets.UTF_8)));
            }

            ScriptUtils.executeSqlScript(connection,
                    new ClassPathResource("recipe-mysql-fixtures.sql"));

            try (var statement = connection.createStatement())
            {
                statement.executeUpdate("""
                        INSERT INTO users
                        (user_id, username, hashed_password, role)
                        VALUES
                        (1, 'customer1', 'unused-password', 'ROLE_USER'),
                        (2, 'customer2', 'unused-password', 'ROLE_USER')
                        """);
                statement.executeUpdate("""
                        INSERT INTO profiles
                        (user_id, first_name, last_name, phone,
                         email, address, city, state, zip)
                        SELECT user_id, 'Test', 'Customer', '',
                               'test@example.com', '1 Main St',
                               'Seattle', 'WA', '98101'
                        FROM users
                        """);
                // Remembers the original stock so tests can restore it
                statement.executeUpdate("""
                        CREATE TABLE test_original_stock AS
                        SELECT product_id, stock FROM products
                        """);
            }
        }
    }

    @BeforeEach
    void resetCustomerData()
    {
        // Safety check: never touch the development database.
        assertEquals("food_store_test", jdbcTemplate.queryForObject(
                "SELECT DATABASE()", String.class));

        jdbcTemplate.update("DELETE FROM order_line_items");
        jdbcTemplate.update("DELETE FROM orders");
        jdbcTemplate.update("DELETE FROM shopping_cart");
        jdbcTemplate.update("""
                UPDATE products p
                JOIN test_original_stock o ON o.product_id = p.product_id
                SET p.stock = o.stock
                """);
    }

    // Counts the SQL statements Hibernate prepares while the action runs
    long countStatements(Runnable action)
    {
        Statistics statistics = entityManagerFactory
                .unwrap(SessionFactory.class).getStatistics();

        statistics.clear();
        action.run();

        return statistics.getPrepareStatementCount();
    }

    // Counts the rows Hibernate turns into entities while the action runs
    long countLoadedEntities(Runnable action)
    {
        Statistics statistics = entityManagerFactory
                .unwrap(SessionFactory.class).getStatistics();

        statistics.clear();
        action.run();

        return statistics.getEntityLoadCount();
    }
}
