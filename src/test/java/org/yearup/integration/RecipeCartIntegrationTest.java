package org.yearup.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.dto.RecipeCartResponseDto;
import org.yearup.models.dto.RecipeCartResponseDto.AddedItem;
import org.yearup.models.dto.ShopRecipeRequestDto;
import org.yearup.security.jwt.TokenProvider;
import org.yearup.service.OrderService;
import org.yearup.service.RecipeCartService;
import org.yearup.service.ShoppingCartService;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.*;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Shop the Recipe on real MySQL: persistence, rollback, locking and security
class RecipeCartIntegrationTest extends RecipeMySqlTestBase
{
    private static final int BIBIMBAP = 1;
    private static final int KUNG_PAO = 3;
    private static final int RAMEN = 7;
    private static final int HIDDEN = 100;
    private static final int FIXTURE_FEAST = 101;
    private static final int ONLY_STAPLES = 102;

    private static final int GARLIC_PRODUCT = 10;
    private static final int PEANUT_PRODUCT = 38;

    private static final ShopRecipeRequestDto DEFAULTS =
            new ShopRecipeRequestDto(null, null, null, null);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TokenProvider tokenProvider;

    @Autowired
    private RecipeCartService recipeCartService;

    @Autowired
    private ShoppingCartService shoppingCartService;

    @Autowired
    private OrderService orderService;

    // ==========================================
    // HELPERS
    // ==========================================

    private String bearer(String username)
    {
        return "Bearer " + tokenProvider.createToken(
                new UsernamePasswordAuthenticationToken(username, null,
                        List.of(new SimpleGrantedAuthority("ROLE_USER"))),
                false);
    }

    private RecipeCartResponseDto add(int userId, int recipeId)
    {
        return recipeCartService.addRecipeToCart(userId, recipeId, DEFAULTS);
    }

    // Product ID to quantity, read directly from the database
    private Map<Integer, Integer> cartRows(int userId)
    {
        Map<Integer, Integer> rows = new TreeMap<>();
        jdbcTemplate.query("SELECT product_id, quantity FROM shopping_cart "
                        + "WHERE user_id = ?",
                result -> { rows.put(result.getInt(1), result.getInt(2)); },
                userId);
        return rows;
    }

    private int stock(int productId)
    {
        return jdbcTemplate.queryForObject(
                "SELECT stock FROM products WHERE product_id = ?",
                Integer.class, productId);
    }

    private void setStock(int productId, int stock)
    {
        jdbcTemplate.update("UPDATE products SET stock = ? "
                + "WHERE product_id = ?", stock, productId);
    }

    private int orderedQuantity(int productId)
    {
        return jdbcTemplate.queryForObject("SELECT COALESCE(SUM(quantity), 0) "
                        + "FROM order_line_items WHERE product_id = ?",
                Integer.class, productId);
    }

    // Starts all tasks together. Returns the failures and fails on a hang.
    private List<Throwable> runTogether(List<Runnable> tasks) throws Exception
    {
        CyclicBarrier start = new CyclicBarrier(tasks.size());
        List<Throwable> failures = new ArrayList<>();

        try (ExecutorService executor =
                     Executors.newFixedThreadPool(tasks.size()))
        {
            List<Future<?>> futures = new ArrayList<>();

            for (Runnable task : tasks)
            {
                futures.add(executor.submit(() ->
                {
                    start.await(10, TimeUnit.SECONDS);
                    task.run();
                    return null;
                }));
            }

            for (Future<?> future : futures)
            {
                try
                {
                    future.get(30, TimeUnit.SECONDS);
                }
                catch (ExecutionException exception)
                {
                    failures.add(exception.getCause());
                }
            }
        }

        return failures;
    }

    private void assertStatus(HttpStatus expected, Runnable action)
    {
        assertEquals(expected, assertThrows(ResponseStatusException.class,
                action::run).getStatusCode());
    }

    // ==========================================
    // HTTP WITH A REAL JWT
    // ==========================================

    @Test
    void addRecipe_shouldPersistAndReturnServerTotals() throws Exception
    {
        // 6 of 4 servings: garlic 240 g needs two 150 g packages, rice flour
        // 1500 g costs 9.00 as 3 x 500 g and 10.00 as 2 x 1 kg.
        mockMvc.perform(post("/cart/recipes/" + FIXTURE_FEAST)
                        .header("Authorization", bearer("customer1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"servings\": 6}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.addedItems[*].productId",
                        contains(100, GARLIC_PRODUCT)))
                .andExpect(jsonPath("$.addedItems[*].packagesAdded",
                        contains(3, 2)))
                .andExpect(jsonPath("$.addedSubtotal").value(12.58))
                .andExpect(jsonPath("$.cart.total").value(12.58))
                .andExpect(jsonPath("$.optionalNotIncluded[*].ingredientId",
                        contains(13)))
                .andExpect(jsonPath("$.unavailable[*].ingredientId",
                        contains(100)))
                .andExpect(jsonPath("$.unconfirmedStaples[*].ingredientId",
                        contains(47)));

        assertEquals(Map.of(100, 3, GARLIC_PRODUCT, 2), cartRows(CUSTOMER));
        assertTrue(cartRows(OTHER_CUSTOMER).isEmpty());

        // The response matches what the existing cart endpoint reports.
        mockMvc.perform(get("/cart")
                        .header("Authorization", bearer("customer1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(12.58));
    }

    @Test
    void addRecipe_shouldRejectMissingAndInvalidTokens() throws Exception
    {
        mockMvc.perform(post("/cart/recipes/1"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/cart/recipes/1")
                        .header("Authorization", "Bearer not-a-token"))
                .andExpect(status().isUnauthorized());

        assertTrue(cartRows(CUSTOMER).isEmpty());
    }

    @Test
    void addRecipe_shouldTreatUnpublishedRecipeAsMissing() throws Exception
    {
        for (int recipeId : new int[]{HIDDEN, 999})
        {
            mockMvc.perform(post("/cart/recipes/" + recipeId)
                            .header("Authorization", bearer("customer1")))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message")
                            .value("Recipe not found"));
        }
    }

    @Test
    void addRecipe_shouldRejectRecipeWithNothingToBuy() throws Exception
    {
        mockMvc.perform(post("/cart/recipes/" + ONLY_STAPLES)
                        .header("Authorization", bearer("customer1")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "This selection contains nothing to purchase"));
    }

    // ==========================================
    // CART BEHAVIOR
    // ==========================================

    @Test
    void addRecipe_shouldAddPackagesAgain_whenRepeated()
    {
        add(CUSTOMER, RAMEN);
        RecipeCartResponseDto second = add(CUSTOMER, RAMEN);

        // Broth: 1500 ml needs two 950 ml packages each time.
        assertEquals(4, cartRows(CUSTOMER).get(42));
        assertEquals(2, cartRows(CUSTOMER).get(GARLIC_PRODUCT));
        assertEquals(0, second.cart().getTotal().compareTo(
                second.addedSubtotal().multiply(BigDecimal.TWO)));
    }

    @Test
    void addRecipe_shouldKeepUnrelatedAndOtherCustomersItems()
    {
        shoppingCartService.addProduct(CUSTOMER, 1);
        shoppingCartService.addProduct(OTHER_CUSTOMER, GARLIC_PRODUCT);

        add(CUSTOMER, KUNG_PAO);

        assertEquals(1, cartRows(CUSTOMER).get(1));
        assertEquals(Map.of(GARLIC_PRODUCT, 1), cartRows(OTHER_CUSTOMER));
    }

    @Test
    void addRecipe_shouldNotChangeInventoryUntilCheckout()
    {
        int before = stock(GARLIC_PRODUCT);

        add(CUSTOMER, RAMEN);
        assertEquals(before, stock(GARLIC_PRODUCT));

        orderService.checkout(CUSTOMER);
        assertEquals(before - 1, stock(GARLIC_PRODUCT));
        assertTrue(cartRows(CUSTOMER).isEmpty());
    }

    @Test
    void addRecipe_shouldBreakPriceTiesByProductIdOnMySql()
    {
        setStock(100, 0);

        AddedItem flour = add(CUSTOMER, FIXTURE_FEAST).addedItems().getFirst();

        // Products 101 and 102 cost the same.
        assertEquals(101, flour.productId());
    }

    // ==========================================
    // ROLLBACK
    // ==========================================

    @Test
    void addRecipe_shouldLeaveCartUnchanged_whenOneProductLacksStock()
    {
        shoppingCartService.addProduct(CUSTOMER, GARLIC_PRODUCT);
        Map<Integer, Integer> before = cartRows(CUSTOMER);
        setStock(PEANUT_PRODUCT, 0);

        assertStatus(HttpStatus.CONFLICT, () -> add(CUSTOMER, KUNG_PAO));

        assertEquals(before, cartRows(CUSTOMER));
    }

    @Test
    void addRecipe_shouldUndoEarlierInserts_whenTheDatabaseFailsMidway()
    {
        shoppingCartService.addProduct(CUSTOMER, GARLIC_PRODUCT);
        Map<Integer, Integer> before = cartRows(CUSTOMER);

        // Products are inserted in ID order, so several rows are already
        // written when product 38 violates this temporary constraint.
        jdbcTemplate.execute("ALTER TABLE shopping_cart ADD CONSTRAINT "
                + "ck_test_failure CHECK (product_id <> 38)");

        try
        {
            assertThrows(DataAccessException.class,
                    () -> add(CUSTOMER, KUNG_PAO));
        }
        finally
        {
            jdbcTemplate.execute("ALTER TABLE shopping_cart "
                    + "DROP CONSTRAINT ck_test_failure");
        }

        assertEquals(before, cartRows(CUSTOMER));
    }

    @Test
    void batchOperations_shouldRequireTheCallersTransaction()
    {
        assertThrows(IllegalTransactionStateException.class,
                () -> shoppingCartService.lockAndGetItems(CUSTOMER));
        assertThrows(IllegalTransactionStateException.class,
                () -> shoppingCartService.addProducts(
                        CUSTOMER, List.of(), new TreeMap<>()));
    }

    // ==========================================
    // CONCURRENCY
    // ==========================================

    @Test
    void concurrentRecipeAdditions_shouldNotLoseUpdates() throws Exception
    {
        int requests = 8;

        List<Throwable> failures = runTogether(
                Collections.nCopies(
                        requests, () -> add(CUSTOMER, RAMEN)));

        assertEquals(List.of(), failures);
        assertEquals(requests, cartRows(CUSTOMER).get(GARLIC_PRODUCT));
        assertEquals(requests * 2, cartRows(CUSTOMER).get(42));
    }

    @Test
    void concurrentRecipeAdditions_shouldNotExceedStock() throws Exception
    {
        setStock(GARLIC_PRODUCT, 3);

        List<Throwable> failures = runTogether(
                Collections.nCopies(
                        6, () -> add(CUSTOMER, RAMEN)));

        assertEquals(3, failures.size());
        failures.forEach(failure -> assertEquals(HttpStatus.CONFLICT,
                assertInstanceOf(ResponseStatusException.class, failure)
                        .getStatusCode()));
        assertEquals(3, cartRows(CUSTOMER).get(GARLIC_PRODUCT));
        // Failed requests left no partial additions behind.
        assertEquals(6, cartRows(CUSTOMER).get(42));
    }

    @Test
    void concurrentRecipeAndRegularAdditions_shouldBothCount()
            throws Exception
    {
        List<Runnable> tasks = new ArrayList<>();

        for (int i = 0; i < 4; i++)
        {
            tasks.add(() -> add(CUSTOMER, RAMEN));
            tasks.add(() -> shoppingCartService.addProduct(
                    CUSTOMER, GARLIC_PRODUCT));
        }

        assertEquals(List.of(), runTogether(tasks));
        assertEquals(8, cartRows(CUSTOMER).get(GARLIC_PRODUCT));
    }

    @RepeatedTest(5)
    void concurrentCheckoutAndAddition_shouldNeverLoseOrDuplicateItems()
            throws Exception
    {
        int before = stock(GARLIC_PRODUCT);
        add(CUSTOMER, RAMEN);

        assertEquals(List.of(), runTogether(List.of(
                () -> orderService.checkout(CUSTOMER),
                () -> add(CUSTOMER, RAMEN))));

        // The second addition was either ordered or is still in the cart.
        int ordered = orderedQuantity(GARLIC_PRODUCT);
        int inCart = cartRows(CUSTOMER).getOrDefault(GARLIC_PRODUCT, 0);

        assertEquals(2, ordered + inCart);
        assertEquals(before - ordered, stock(GARLIC_PRODUCT));
    }

    @RepeatedTest(5)
    void differentCustomers_shouldNotDeadlockOnSharedProducts()
            throws Exception
    {
        // Checkout locks shared product rows that the other customer's cart
        // inserts must also lock.
        add(OTHER_CUSTOMER, RAMEN);
        add(OTHER_CUSTOMER, BIBIMBAP);

        assertEquals(List.of(), runTogether(List.of(
                () -> orderService.checkout(OTHER_CUSTOMER),
                () -> add(CUSTOMER, RAMEN),
                () -> add(CUSTOMER, BIBIMBAP))));

        assertTrue(cartRows(OTHER_CUSTOMER).isEmpty());
        assertEquals(2, cartRows(CUSTOMER).get(GARLIC_PRODUCT));
    }

    // ==========================================
    // PANTRY STAPLES
    // ==========================================

    private static final int SALT = 47;
    private static final int SALT_PRODUCT = 103;

    private static final ShopRecipeRequestDto BUY_SALT =
            new ShopRecipeRequestDto(null, null, null, List.of(SALT));

    // The seed sells no staples, so link one for the duration of a test.
    private void whileSaltIsSold(Runnable test)
    {
        jdbcTemplate.update("INSERT INTO product_packages VALUES (?, ?, 5.00)",
                SALT_PRODUCT, SALT);

        try
        {
            test.run();
        }
        finally
        {
            jdbcTemplate.update("DELETE FROM product_packages "
                    + "WHERE product_id = ?", SALT_PRODUCT);
        }
    }

    @Test
    void staple_shouldPersistOnlyWhenSelected()
    {
        whileSaltIsSold(() ->
        {
            RecipeCartResponseDto unselected = add(CUSTOMER, FIXTURE_FEAST);

            assertEquals(SALT, unselected.unconfirmedStaples()
                    .getFirst().ingredientId());
            assertFalse(cartRows(CUSTOMER).containsKey(SALT_PRODUCT));

            // A recipe of staples alone becomes purchasable: 6 g needs 2 x 5 g.
            RecipeCartResponseDto selected = recipeCartService.addRecipeToCart(
                    OTHER_CUSTOMER, ONLY_STAPLES, BUY_SALT);

            assertEquals(new BigDecimal("2.50"), selected.addedSubtotal());
            assertEquals(Map.of(SALT_PRODUCT, 2), cartRows(OTHER_CUSTOMER));
        });
    }

    @Test
    void staple_shouldRollBackEverything_whenItLacksStock()
    {
        whileSaltIsSold(() ->
        {
            setStock(SALT_PRODUCT, 1);

            assertStatus(HttpStatus.CONFLICT,
                    () -> recipeCartService.addRecipeToCart(
                            CUSTOMER, FIXTURE_FEAST, BUY_SALT));

            assertTrue(cartRows(CUSTOMER).isEmpty());
        });
    }
}
