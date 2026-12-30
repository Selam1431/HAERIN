package org.yearup.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.yearup.security.jwt.TokenProvider;

import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

// Uses the real MySQL foreign keys, which H2 does not create.
class ProductDeletionIntegrationTest extends RecipeMySqlTestBase
{
    private static final int PRODUCT = 9001;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TokenProvider tokenProvider;

    @BeforeEach
    void createProduct()
    {
        insertProduct();
    }

    @AfterEach
    void removeTestRows()
    {
        for (String table : List.of("order_line_items", "shopping_cart",
                "media_assets", "product_packages", "products"))
        {
            jdbcTemplate.update(
                    "DELETE FROM " + table + " WHERE product_id = ?", PRODUCT);
        }
    }

    @Test
    void unreferencedProduct_shouldBeDeleted() throws Exception
    {
        assertEquals(204, deleteProduct().getStatus());
        assertEquals(0, count("products"));
        assertEquals(404, deleteProduct().getStatus());
    }

    @Test
    void productInCart_shouldBeKeptWithTheCart() throws Exception
    {
        addCartRow();

        assertConflict("shopping carts");
        assertEquals(1, count("shopping_cart"));
    }

    @Test
    void productInOrder_shouldBeKeptWithTheOrder() throws Exception
    {
        addOrder();

        assertConflict("orders");
        assertEquals(1, count("order_line_items"));
    }

    // The schema would silently cascade this delete to product_packages.
    @Test
    void productLinkedToAnIngredient_shouldKeepItsPackage() throws Exception
    {
        addPackage();

        assertConflict("recipe ingredients");
        assertEquals(1, count("product_packages"));
    }

    @Test
    void productWithMedia_shouldKeepItsMedia() throws Exception
    {
        addMedia();

        assertConflict("media");
        assertEquals(1, count("media_assets"));
    }

    @Test
    void everyReference_shouldBeNamed() throws Exception
    {
        addCartRow();
        addOrder();
        addPackage();
        addMedia();

        assertConflict("orders, shopping carts, recipe ingredients, media");
    }

    @Test
    void deleteAndCartAddition_shouldNeverLeaveBrokenDataOrFail()
            throws Exception
    {
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try
        {
            for (int round = 0; round < 40; round++)
            {
                removeTestRows();
                insertProduct();

                CyclicBarrier start = new CyclicBarrier(2);
                Future<Integer> delete = executor.submit(() ->
                {
                    start.await(10, TimeUnit.SECONDS);
                    return deleteProduct().getStatus();
                });
                Future<Integer> add = executor.submit(() ->
                {
                    start.await(10, TimeUnit.SECONDS);
                    return send(HttpMethod.POST,
                            "/cart/products/" + PRODUCT, "USER").getStatus();
                });

                int deleteStatus = delete.get(30, TimeUnit.SECONDS);
                int addStatus = add.get(30, TimeUnit.SECONDS);

                // Exactly one of the two requests wins.
                if (deleteStatus == 204)
                {
                    assertEquals(404, addStatus);
                    assertEquals(0, count("products"));
                    assertEquals(0, count("shopping_cart"));
                }
                else
                {
                    assertEquals(409, deleteStatus);
                    assertEquals(201, addStatus);
                    assertEquals(1, count("products"));
                    assertEquals(1, count("shopping_cart"));
                }
            }
        }
        finally
        {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS));
        }
    }

    private void insertProduct()
    {
        jdbcTemplate.update("""
                INSERT INTO products (product_id, name, price, category_id, stock)
                VALUES (?, 'Deletable Product', 2.50, 1, 10)
                """, PRODUCT);
    }

    private void addCartRow()
    {
        jdbcTemplate.update("""
                INSERT INTO shopping_cart (user_id, product_id, quantity)
                VALUES (?, ?, 2)""", CUSTOMER, PRODUCT);
    }

    private void addOrder()
    {
        jdbcTemplate.update("""
                INSERT INTO orders (order_id, user_id, date, address, city, state, zip)
                VALUES (9001, ?, NOW(), '1 Main St', 'Seattle', 'WA', '98101')
                """, CUSTOMER);
        jdbcTemplate.update("""
                INSERT INTO order_line_items
                (order_id, product_id, sales_price, quantity)
                VALUES (9001, ?, 2.50, 1)""", PRODUCT);
    }

    private void addPackage()
    {
        jdbcTemplate.update("""
                INSERT INTO product_packages
                (product_id, ingredient_id, package_quantity)
                SELECT ?, MIN(ingredient_id), 100 FROM ingredients""", PRODUCT);
    }

    private void addMedia()
    {
        jdbcTemplate.update("""
                INSERT INTO media_assets (product_id, kind, role, url, alt_text)
                VALUES (?, 'IMAGE', 'HERO', '/x.jpg', 'Test')""", PRODUCT);
    }

    private int count(String table)
    {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE product_id = ?", Integer.class, PRODUCT);
    }

    private void assertConflict(String uses) throws Exception
    {
        MockHttpServletResponse response = deleteProduct();

        assertEquals(409, response.getStatus());
        assertEquals("{\"status\":409,\"error\":\"Conflict\",\"message\":"
                        + "\"Product cannot be deleted because it is used by: "
                        + uses + "\"}",
                response.getContentAsString());
        assertEquals(1, count("products"));
    }

    private MockHttpServletResponse deleteProduct() throws Exception
    {
        return send(HttpMethod.DELETE, "/products/" + PRODUCT, "ADMIN");
    }

    private MockHttpServletResponse send(
            HttpMethod method, String uri, String role) throws Exception
    {
        String token = tokenProvider.createToken(
                new UsernamePasswordAuthenticationToken("customer1", null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + role))),
                false);

        return mockMvc.perform(request(method, uri)
                        .header("Authorization", "Bearer " + token))
                .andReturn().getResponse();
    }
}
