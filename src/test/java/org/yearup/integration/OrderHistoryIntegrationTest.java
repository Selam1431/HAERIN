package org.yearup.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.ShoppingCart;
import org.yearup.models.dto.OrderPageRequestDto;
import org.yearup.security.jwt.TokenProvider;
import org.yearup.service.OrderService;
import org.yearup.service.ShoppingCartService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Removing one cart product and reopening past orders, through the real
 * security filter, transactions and a disposable MySQL container.
 */
class OrderHistoryIntegrationTest extends RecipeMySqlTestBase
{
    private static final JsonMapper JSON = JsonMapper.shared();
    private static final int BANANAS = 1;
    private static final int CHICKEN = 2;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TokenProvider tokenProvider;

    @Autowired
    private OrderService orderService;

    @Autowired
    private ShoppingCartService shoppingCartService;

    private String chickenName;

    @BeforeEach
    void rememberName()
    {
        chickenName = jdbcTemplate.queryForObject(
                "SELECT name FROM products WHERE product_id = 2",
                String.class);
    }

    @AfterEach
    void restoreProductsAndProfiles()
    {
        jdbcTemplate.update("UPDATE products SET name = ? WHERE product_id = 2",
                chickenName);
        jdbcTemplate.update("""
                UPDATE products SET name = 'Organic Bananas', price = 3.99
                WHERE product_id = 1
                """);
        jdbcTemplate.update("""
                UPDATE profiles SET first_name = 'Test',
                    last_name = 'Customer', email = 'test@example.com',
                    address = '1 Main St', city = 'Seattle', zip = '98101'
                """);
    }

    // ==========================================
    // REMOVE ONE PRODUCT
    // ==========================================

    @Test
    void remove_shouldTakeOutOneProductAndNothingElse() throws Exception
    {
        addToCart(CUSTOMER, BANANAS, 4);
        addToCart(CUSTOMER, CHICKEN, 1);
        addToCart(OTHER_CUSTOMER, BANANAS, 5);

        var response = send(HttpMethod.DELETE,
                "/cart/products/" + BANANAS, "customer1");

        assertEquals(200, response.getStatus());
        JsonNode cart = json(response);
        assertEquals(1, cart.get("items").size());
        assertEquals(1, cart.at("/items/2/quantity").asInt());
        assertEquals("9.99", cart.get("total").asString());

        assertEquals(0, quantityInCart(CUSTOMER, BANANAS));
        assertEquals(5, quantityInCart(OTHER_CUSTOMER, BANANAS));
        assertEquals(100, stockOf(BANANAS));
    }

    @Test
    void remove_shouldReturnEmptyCart_afterTheLastProduct() throws Exception
    {
        addToCart(CUSTOMER, BANANAS, 1);

        var response = send(HttpMethod.DELETE,
                "/cart/products/" + BANANAS, "customer1");

        assertEquals(200, response.getStatus());
        assertTrue(json(response).get("items").isEmpty());
        assertEquals(0, json(response).get("total").asInt());

        // Removing it again changes nothing.
        assertEquals(404, send(HttpMethod.DELETE,
                "/cart/products/" + BANANAS, "customer1").getStatus());
    }

    @Test
    void remove_shouldNeverReachAnotherCustomersCart() throws Exception
    {
        addToCart(OTHER_CUSTOMER, BANANAS, 5);

        assertEquals(404, send(HttpMethod.DELETE, "/cart/products/"
                + BANANAS + "?userId=" + OTHER_CUSTOMER, "customer1")
                .getStatus());
        assertEquals(401, send(HttpMethod.DELETE,
                "/cart/products/" + BANANAS, null).getStatus());

        assertEquals(5, quantityInCart(OTHER_CUSTOMER, BANANAS));
    }

    // Whichever comes first, the product is sold exactly once or not at all.
    @RepeatedTest(5)
    void removeAndCheckout_shouldNotMix_whenSentTogether() throws Exception
    {
        addToCart(CUSTOMER, BANANAS, 3);
        addToCart(CUSTOMER, CHICKEN, 1);

        List<Integer> statuses = together(
                () -> statusOf(() -> shoppingCartService
                        .removeProduct(CUSTOMER, BANANAS)),
                () -> statusOf(() -> orderService.checkout(CUSTOMER)));

        assertEquals(200, statuses.get(1));
        boolean removedFirst = statuses.get(0) == 200;
        assertTrue(removedFirst || statuses.get(0) == 404);

        assertEquals(removedFirst ? 100 : 97, stockOf(BANANAS));
        assertEquals(49, stockOf(CHICKEN));
        assertEquals(removedFirst ? 1 : 2, count("order_line_items"));
        assertEquals(1, count("orders"));
        assertEquals(0, count("shopping_cart"));
    }

    @RepeatedTest(5)
    void remove_shouldSucceedOnlyOnce_whenSentTwice() throws Exception
    {
        addToCart(CUSTOMER, BANANAS, 3);
        addToCart(CUSTOMER, CHICKEN, 1);

        Callable<Integer> remove = () -> statusOf(() -> shoppingCartService
                .removeProduct(CUSTOMER, BANANAS));

        assertEquals(List.of(200, 404),
                together(remove, remove).stream().sorted().toList());

        ShoppingCart cart = shoppingCartService.getByUserId(CUSTOMER);
        assertFalse(cart.contains(BANANAS));
        assertTrue(cart.contains(CHICKEN));
    }

    // ==========================================
    // ORDER HISTORY
    // ==========================================

    @Test
    void order_shouldReadBackExactlyAsConfirmed() throws Exception
    {
        addToCart(CUSTOMER, BANANAS, 2);
        addToCart(CUSTOMER, CHICKEN, 1);

        var confirmed = send(HttpMethod.POST, "/orders", "customer1");
        assertEquals(201, confirmed.getStatus());
        int orderId = json(confirmed).get("orderId").asInt();

        JsonNode reopened = json(send(HttpMethod.GET,
                "/orders/" + orderId, "customer1"));

        // MySQL's DATETIME keeps whole seconds, so compare the date loosely.
        for (String field : List.of("orderId", "customerName", "address",
                "city", "state", "zip", "items", "productNamesRecorded",
                "subtotal", "shippingAmount", "discount", "total"))
        {
            assertEquals(json(confirmed).get(field), reopened.get(field),
                    field);
        }
        assertFalse(reopened.get("date").asString().isBlank());
    }

    @Test
    void order_shouldKeepHistoricalPricesAndAddress() throws Exception
    {
        int orderId = placeOrder(CUSTOMER, BANANAS, 2);

        jdbcTemplate.update(
                "UPDATE products SET price = 59.99 WHERE product_id = 1");
        jdbcTemplate.update("UPDATE profiles SET address = '2 New Road'");

        JsonNode order = json(send(HttpMethod.GET,
                "/orders/" + orderId, "customer1"));

        assertEquals("3.99", order.at("/items/0/salesPrice").asString());
        assertEquals("7.98", order.at("/items/0/lineTotal").asString());
        assertEquals("7.98", order.get("total").asString());
        assertEquals("1 Main St", order.get("address").asString());

        assertEquals(order, json(send(HttpMethod.GET, "/orders",
                "customer1")).get(0));
    }

    // The regression that the saved names exist for
    @Test
    void receipt_shouldKeepItsNames_whenProductsAndProfileAreRenamed()
            throws Exception
    {
        addToCart(CUSTOMER, BANANAS, 2);
        addToCart(CUSTOMER, CHICKEN, 1);
        JsonNode confirmed = json(send(HttpMethod.POST, "/orders", "customer1"));
        String path = "/orders/" + confirmed.get("orderId").asInt();
        JsonNode before = json(send(HttpMethod.GET, path, "customer1"));

        jdbcTemplate.update("""
                UPDATE products SET name = CONCAT('Renamed ', product_id)
                WHERE product_id IN (1, 2)
                """);
        // The customer changes the profile through the real endpoint.
        assertEquals(200, mockMvc.perform(withToken(
                        request(HttpMethod.PUT, "/profile").content("""
                                {"firstName": "Someone", "lastName": "Else",
                                 "phone": "", "email": "",
                                 "address": "9 New St", "city": "Tacoma",
                                 "state": "WA", "zip": "98402"}"""),
                        "customer1"))
                .andReturn().getResponse().getStatus());

        JsonNode after = json(send(HttpMethod.GET, path, "customer1"));

        assertEquals("Test Customer", confirmed.get("customerName").asString());
        assertEquals("Organic Bananas",
                confirmed.at("/items/0/productName").asString());
        assertEquals(chickenName,
                confirmed.at("/items/1/productName").asString());
        assertTrue(confirmed.get("productNamesRecorded").asBoolean());
        assertEquals(before, after);
        assertEquals(confirmed.get("items"), after.get("items"));

        // The next order carries the new names. The first one stays as it was.
        int next = placeOrder(CUSTOMER, BANANAS, 1);
        JsonNode orders = json(send(HttpMethod.GET, "/orders", "customer1"));

        assertEquals(next, orders.at("/0/orderId").asInt());
        assertEquals("Someone Else", orders.at("/0/customerName").asString());
        assertEquals("Renamed 1",
                orders.at("/0/items/0/productName").asString());
        assertEquals(before, orders.get(1));
    }

    // An order from before the migration: names are missing, not made up.
    @Test
    void oldOrder_shouldSayThatItsNamesWereNotSaved() throws Exception
    {
        int old = placeOrder(CUSTOMER, BANANAS, 2);
        forgetNames(old);
        int recent = placeOrder(CUSTOMER, BANANAS, 1);
        jdbcTemplate.update(
                "UPDATE products SET name = 'Renamed' WHERE product_id = 1");

        JsonNode orders = json(send(HttpMethod.GET, "/orders", "customer1"));

        assertEquals(recent, orders.at("/0/orderId").asInt());
        assertTrue(orders.at("/0/productNamesRecorded").asBoolean());
        assertEquals("Organic Bananas",
                orders.at("/0/items/0/productName").asString());

        assertTrue(orders.at("/1/customerName").isNull());
        assertFalse(orders.at("/1/productNamesRecorded").asBoolean());
        assertEquals("Renamed", orders.at("/1/items/0/productName").asString());
        // Everything that was saved is still exact.
        assertEquals("7.98", orders.at("/1/total").asString());
        assertEquals("1 Main St", orders.at("/1/address").asString());
    }

    @Test
    void order_shouldNotBeReadable_byChangingTheId() throws Exception
    {
        int mine = placeOrder(CUSTOMER, BANANAS, 1);
        int theirs = placeOrder(OTHER_CUSTOMER, CHICKEN, 1);

        assertEquals(200, send(HttpMethod.GET,
                "/orders/" + mine, "customer1").getStatus());

        var foreign = send(HttpMethod.GET, "/orders/" + theirs
                + "?userId=" + OTHER_CUSTOMER, "customer1");
        var unknown = send(HttpMethod.GET, "/orders/999999", "customer1");

        // Both answers are the same, so an order's existence stays private.
        assertEquals(404, foreign.getStatus());
        assertEquals(unknown.getStatus(), foreign.getStatus());
        assertEquals(unknown.getErrorMessage(), foreign.getErrorMessage());
        assertEquals("", foreign.getContentAsString());

        assertEquals(401, send(HttpMethod.GET,
                "/orders/" + mine, null).getStatus());
        assertEquals(401, send(HttpMethod.GET, "/orders", null).getStatus());
    }

    @Test
    void orders_shouldListOnlyTheCustomersOwn_newestFirst() throws Exception
    {
        int first = placeOrder(CUSTOMER, BANANAS, 1);
        placeOrder(OTHER_CUSTOMER, BANANAS, 1);
        int second = placeOrder(CUSTOMER, CHICKEN, 2);

        JsonNode orders = json(send(HttpMethod.GET, "/orders", "customer1"));

        assertEquals(2, orders.size());
        assertEquals(second, orders.get(0).get("orderId").asInt());
        assertEquals(first, orders.get(1).get("orderId").asInt());
    }

    @Test
    void orders_shouldNeedAFixedNumberOfQueries()
    {
        List<Integer> orderIds = new ArrayList<>();

        for (int i = 0; i < 6; i++)
        {
            orderIds.add(placeOrder(
                    CUSTOMER, i % 2 == 0 ? BANANAS : CHICKEN, 1));
        }

        // The page, the total and the items, for one order or for five
        assertEquals(3, countStatements(() -> readPage(0, 1)));
        assertEquals(3, countStatements(() -> readPage(0, 5)));
        // Everything fits on this page, so the total needs no query.
        assertEquals(2, countStatements(() -> readPage(0, 20)));

        // One more for the present names of old orders
        orderIds.forEach(this::forgetNames);
        assertEquals(4, countStatements(() -> readPage(0, 5)));
    }

    @Test
    void page_shouldBeCutByTheDatabase()
    {
        for (int i = 0; i < 6; i++)
        {
            placeOrder(CUSTOMER, BANANAS, 1);
        }

        // Two orders with one item each are loaded, not all six.
        assertEquals(4, countLoadedEntities(() -> readPage(1, 2)));
    }

    @Test
    void pages_shouldCoverEveryOwnOrderOnce_newestFirst() throws Exception
    {
        List<Integer> expected = new ArrayList<>();

        for (int i = 0; i < 7; i++)
        {
            expected.addFirst(placeOrder(CUSTOMER, BANANAS, 1));
            placeOrder(OTHER_CUSTOMER, BANANAS, 1);
        }

        // The same moment for all, so that only the ID can decide
        jdbcTemplate.update("UPDATE orders SET date = '2026-12-29 10:00:00'");

        List<Integer> read = new ArrayList<>();

        for (int number = 0; number < 4; number++)
        {
            var response = send(HttpMethod.GET, "/orders?size=3&page="
                    + number + "&userId=" + OTHER_CUSTOMER, "customer1");

            assertEquals(200, response.getStatus());
            // The other customer's orders are not even counted.
            assertEquals("7", response.getHeader("X-Total-Count"));
            json(response).forEach(order ->
                    read.add(order.get("orderId").asInt()));
        }

        assertEquals(expected, read);
    }

    @Test
    void pages_shouldHaveADefaultAndLimits() throws Exception
    {
        for (int i = 0; i < 21; i++)
        {
            jdbcTemplate.update("""
                    INSERT INTO orders (user_id, date, address, city, state, zip)
                    VALUES (1, NOW(), 'a', 'b', 'c', 'd')
                    """);
        }

        var first = send(HttpMethod.GET, "/orders", "customer1");
        assertEquals(20, json(first).size());
        assertEquals("21", first.getHeader("X-Total-Count"));

        // The last page that is accepted, far behind the last order
        var beyond = send(HttpMethod.GET,
                "/orders?page=100000&size=50", "customer1");
        assertEquals(200, beyond.getStatus());
        assertTrue(json(beyond).isEmpty());
        assertEquals("21", beyond.getHeader("X-Total-Count"));

        for (String query : List.of("page=-1", "size=0", "size=51", "page=x"))
        {
            assertEquals(400, send(HttpMethod.GET,
                    "/orders?" + query, "customer1").getStatus(), query);
        }

        assertEquals(401, send(HttpMethod.GET,
                "/orders?page=0&size=5", null).getStatus());
    }

    @Test
    void readingOrders_shouldChangeNothing()
    {
        int orderId = placeOrder(CUSTOMER, BANANAS, 2);
        addToCart(CUSTOMER, CHICKEN, 1);

        readPage(0, 20);
        orderService.getOrder(CUSTOMER, orderId);

        assertEquals(98, stockOf(BANANAS));
        assertEquals(1, count("orders"));
        assertEquals(1, quantityInCart(CUSTOMER, CHICKEN));
    }

    // ==========================================
    // HELPERS
    // ==========================================

    private MockHttpServletResponse send(
            HttpMethod method, String uri, String username) throws Exception
    {
        return mockMvc.perform(withToken(request(method, uri), username))
                .andReturn().getResponse();
    }

    private MockHttpServletRequestBuilder withToken(
            MockHttpServletRequestBuilder request, String username)
    {
        request.contentType(MediaType.APPLICATION_JSON);

        if (username != null)
        {
            request.header("Authorization", "Bearer "
                    + tokenProvider.createToken(
                    new UsernamePasswordAuthenticationToken(username, null,
                            List.of(new SimpleGrantedAuthority("ROLE_USER"))),
                    false));
        }

        return request;
    }

    private JsonNode json(MockHttpServletResponse response) throws Exception
    {
        return JSON.readTree(
                response.getContentAsString(StandardCharsets.UTF_8));
    }

    private void addToCart(int userId, int productId, int quantity)
    {
        jdbcTemplate.update("""
                INSERT INTO shopping_cart (user_id, product_id, quantity)
                VALUES (?, ?, ?)
                """, userId, productId, quantity);
    }

    private int placeOrder(int userId, int productId, int quantity)
    {
        addToCart(userId, productId, quantity);
        return orderService.checkout(userId).orderId();
    }

    private void readPage(int page, int size)
    {
        orderService.getOrders(CUSTOMER, new OrderPageRequestDto(page, size));
    }

    // Makes an order look as if it was placed before names were saved
    private void forgetNames(int orderId)
    {
        jdbcTemplate.update("UPDATE orders SET customer_name = NULL "
                + "WHERE order_id = ?", orderId);
        jdbcTemplate.update("UPDATE order_line_items SET product_name = NULL "
                + "WHERE order_id = ?", orderId);
    }

    private int quantityInCart(int userId, int productId)
    {
        return jdbcTemplate.queryForObject("""
                SELECT COALESCE(SUM(quantity), 0) FROM shopping_cart
                WHERE user_id = ? AND product_id = ?
                """, Integer.class, userId, productId);
    }

    private int stockOf(int productId)
    {
        return jdbcTemplate.queryForObject(
                "SELECT stock FROM products WHERE product_id = ?",
                Integer.class, productId);
    }

    private int count(String table)
    {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table, Integer.class);
    }

    private int statusOf(Runnable action)
    {
        try
        {
            action.run();
            return 200;
        }
        catch (ResponseStatusException exception)
        {
            return exception.getStatusCode().value();
        }
    }

    private List<Integer> together(
            Callable<Integer> first, Callable<Integer> second)
            throws Exception
    {
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService executor = Executors.newFixedThreadPool(2))
        {
            Future<Integer> one = executor.submit(() ->
            {
                start.await(10, TimeUnit.SECONDS);
                return first.call();
            });
            Future<Integer> two = executor.submit(() ->
            {
                start.await(10, TimeUnit.SECONDS);
                return second.call();
            });

            start.countDown();

            return List.of(one.get(30, TimeUnit.SECONDS),
                    two.get(30, TimeUnit.SECONDS));
        }
    }
}
