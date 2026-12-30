package org.yearup.integration;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.MountableFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Runs the shipped migration with the real MySQL client, on a disposable
 * database that looks the way it did before the change.
 */
class OrderNamesMigrationTest
{
    private static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4")
            .withUsername("root").withPassword("test_password");

    private static final Path DATABASE = Path.of("database", "food_store");

    // Every column that existed before, for every row
    private static final String OLD_DATA = """
            SELECT order_id, user_id, date, address, city, state, zip,
                   shipping_amount FROM orders ORDER BY order_id;
            SELECT order_line_item_id, order_id, product_id, sales_price,
                   quantity, discount FROM order_line_items
            ORDER BY order_line_item_id;
            CHECKSUM TABLE users, profiles, products, categories,
                shopping_cart, recipes;
            """;

    private static final String COLUMNS = """
            SELECT table_name, column_name, ordinal_position, column_type,
                   is_nullable, column_default
            FROM information_schema.columns WHERE table_schema = DATABASE()
            ORDER BY table_name, ordinal_position;
            """;

    @BeforeAll
    static void startDatabase() throws Exception
    {
        MYSQL.start();
        MYSQL.copyFileToContainer(MountableFile.forHostPath(
                DATABASE.resolve("migrations/001_order_names.sql")),
                "/tmp/001.sql");

        for (String name : new String[]{"fresh_store", "old_store"})
        {
            for (String script : new String[]{"01_schema.sql", "02_seed.sql"})
            {
                MYSQL.copyFileToContainer(
                        Transferable.of(
                                Files.readString(DATABASE.resolve(script))
                                        .replace("`food_store`",
                                                "`" + name + "`")),
                        "/tmp/" + name + script);
                ok(shell("mysql --default-character-set=utf8mb4 < /tmp/"
                        + name + script));
            }
        }

        // The schema before this change, with two orders in it
        sql("old_store", """
                ALTER TABLE orders DROP COLUMN customer_name;
                ALTER TABLE order_line_items DROP COLUMN product_name;
                INSERT INTO users VALUES (1, 'old', 'x', 'ROLE_USER');
                INSERT INTO profiles VALUES (1, 'Sofía', 'Old', '', '',
                    '1 Main St', 'Seattle', 'WA', '98101');
                INSERT INTO orders VALUES
                    (7, 1, '2026-01-02 03:04:05', '1 Main St', 'Seattle',
                     'WA', '98101', 0),
                    (9, 1, '2026-01-02 03:04:05', '2 Side St', 'Tacoma',
                     'WA', '98402', 4.50);
                INSERT INTO order_line_items VALUES
                    (11, 7, 1, 3.99, 2, 0), (12, 9, 2, 9.99, 1, 1.00);
                """);
    }

    @AfterAll
    static void stopDatabase()
    {
        MYSQL.stop();
    }

    @Test
    void migration_shouldAddTheColumnsAndKeepEveryRow() throws Exception
    {
        String before = sql("old_store", OLD_DATA);
        assertNotEquals(sql("fresh_store", COLUMNS), sql("old_store", COLUMNS));

        String report = migrate("old_store");

        assertTrue(report.contains("customer_name\tvarchar(101)\tYES"), report);
        assertTrue(report.contains("product_name\tvarchar(100)\tYES"), report);
        assertEquals(before, sql("old_store", OLD_DATA));

        // An updated database and a new one are the same.
        assertEquals(sql("fresh_store", COLUMNS), sql("old_store", COLUMNS));

        // Nothing is invented for the old orders.
        assertEquals("2\t2", sql("old_store", """
                SELECT (SELECT COUNT(*) FROM orders
                        WHERE customer_name IS NULL),
                       (SELECT COUNT(*) FROM order_line_items
                        WHERE product_name IS NULL);
                """).strip());

        // Running it again changes nothing, not even a name saved since.
        sql("old_store",
                "UPDATE orders SET customer_name = 'Kept' WHERE order_id = 9;");
        migrate("old_store");
        assertEquals(before, sql("old_store", OLD_DATA));
        assertEquals("Kept", sql("old_store",
                "SELECT customer_name FROM orders WHERE order_id = 9;").strip());

        // The previous version of the API can still save an order.
        sql("old_store", """
                INSERT INTO orders (user_id, date, address, city, state, zip,
                                    shipping_amount)
                VALUES (1, NOW(), 'a', 'b', 'c', 'd', 0);
                """);

        // It cleans up after itself.
        assertEquals("0", sql("old_store", """
                SELECT COUNT(*) FROM information_schema.routines
                WHERE routine_schema = DATABASE();
                """).strip());
    }

    @Test
    void migration_shouldRefuseAnyOtherDatabase() throws Exception
    {
        sql("mysql", "CREATE DATABASE IF NOT EXISTS unrelated;");

        ExecResult wrong = shell("mysql unrelated < /tmp/001.sql");
        assertNotEquals(0, wrong.getExitCode());
        assertTrue(wrong.getStderr().contains("not a food store database"));

        // Without a database name, MySQL itself stops it.
        assertNotEquals(0, shell("mysql < /tmp/001.sql").getExitCode());
    }

    private static String migrate(String database) throws Exception
    {
        return ok(shell("mysql " + database + " < /tmp/001.sql"));
    }

    private static String sql(String database, String statements)
            throws Exception
    {
        MYSQL.copyFileToContainer(
                Transferable.of(statements), "/tmp/query.sql");

        return ok(shell("mysql -N --default-character-set=utf8mb4 "
                + database + " < /tmp/query.sql"));
    }

    private static ExecResult shell(String command) throws Exception
    {
        return MYSQL.execInContainer("sh", "-c",
                "MYSQL_PWD=test_password; export MYSQL_PWD; " + command);
    }

    private static String ok(ExecResult result)
    {
        assertEquals(0, result.getExitCode(), result.getStderr());

        return result.getStdout();
    }
}
