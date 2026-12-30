package org.yearup.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.*;
import org.yearup.models.dto.*;
import org.yearup.models.dto.RecipeRecommendationDto.IngredientMatch;
import org.yearup.security.jwt.TokenProvider;
import org.yearup.service.*;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

// Smart AI Cart on real MySQL with the real seed data
class RecommendationIntegrationTest extends RecipeMySqlTestBase
{
    private static final Logger LOG =
            LoggerFactory.getLogger(RecommendationIntegrationTest.class);

    private static final int TACOS = 11;
    private static final int RAMEN = 7;
    // Corn tortillas, red onions, taco spice, cilantro, limes, avocados
    private static final int[] TACO_CART = {28, 5, 37, 13, 15, 16};
    // Ramen noodles, one broth, ground pork, eggs
    private static final int[] RAMEN_CART = {25, 42, 4, 17};

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TokenProvider tokenProvider;
    @Autowired
    private RecommendationService recommendationService;
    @Autowired
    private MissingIngredientsService missingIngredientsService;
    @Autowired
    private OrderService orderService;
    @Autowired
    private ShoppingCartService shoppingCartService;

    @AfterEach
    void restoreCatalog()
    {
        jdbcTemplate.update("DELETE FROM product_packages WHERE product_id = 103");
        jdbcTemplate.update("DELETE FROM media_assets WHERE url LIKE '/test/%'");
        jdbcTemplate.update("UPDATE products SET price = 4.49 WHERE product_id = 29");
        jdbcTemplate.update("UPDATE products SET price = 5.49 WHERE product_id = 33");
    }

    // ==========================================
    // HELPERS
    // ==========================================

    private void fillCart(int userId, int... productIds)
    {
        for (int productId : productIds)
        {
            jdbcTemplate.update("INSERT INTO shopping_cart "
                            + "(user_id, product_id, quantity) VALUES (?, ?, 1)",
                    userId, productId);
        }
    }

    private Map<Integer, Integer> cart(int userId)
    {
        Map<Integer, Integer> rows = new TreeMap<>();
        jdbcTemplate.query("SELECT product_id, quantity FROM shopping_cart "
                        + "WHERE user_id = ?",
                row -> { rows.put(row.getInt(1), row.getInt(2)); }, userId);
        return rows;
    }

    private RecommendationsDto recommend(int limit)
    {
        return recommendationService.recommend(CUSTOMER,
                new RecommendationFilterDto(null, null, null, limit));
    }

    private RecipeRecommendationDto one(int recipeId, Integer servings)
    {
        return recommendationService.getRecommendation(CUSTOMER, recipeId,
                new RecipeSelectionDto(servings, null, null, null))
                .recommendation();
    }

    private AddMissingRequestDto quote(String fingerprint)
    {
        return new AddMissingRequestDto(fingerprint, null, null, null, null);
    }

    private AddMissingResponseDto addMissing(int recipeId, String fingerprint)
    {
        return missingIngredientsService.addMissing(
                CUSTOMER, recipeId, quote(fingerprint));
    }

    private void assertStatus(HttpStatus expected, Runnable action)
    {
        assertEquals(expected, assertThrows(ResponseStatusException.class,
                action::run).getStatusCode());
    }

    private static void assertNumber(String expected, BigDecimal actual)
    {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "expected " + expected + " but was " + actual);
    }

    private IngredientMatch ingredient(RecipeRecommendationDto recipe, int id)
    {
        return recipe.ingredients().stream()
                .filter(item -> item.ingredientId() == id).findFirst().orElseThrow();
    }

    private String http(HttpMethod method, String uri, String user,
                        String body, int expected) throws Exception
    {
        var request = request(method, uri);

        if (user != null)
        {
            request.header("Authorization", "Bearer " + tokenProvider.createToken(
                    new UsernamePasswordAuthenticationToken(user, null,
                            List.of(new SimpleGrantedAuthority("ROLE_USER"))),
                    false));
        }

        if (body != null)
        {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }

        var response = mockMvc.perform(request).andReturn().getResponse();
        assertEquals(expected, response.getStatus(), method + " " + uri);
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    // ==========================================
    // MATCHING (hand-calculated)
    // ==========================================

    @Test
    void tacoCart_shouldRankTacosFirst()
    {
        fillCart(CUSTOMER, TACO_CART);
        RecommendationsDto result = recommend(20);
        RecipeRecommendationDto first = result.recommendations().getFirst();

        assertEquals(RecommendationOutcome.FOUND, result.outcome());
        assertEquals(1, first.rank());
        assertEquals("beef-tacos", first.recipe().slug());
        assertEquals(6, first.match().coveredIngredients());
        assertEquals(7, first.match().requiredIngredients());
        assertEquals(86, first.match().percent());
        assertNumber("7.99", first.additionalCost());
        assertEquals("chicken-burrito-bowl",
                result.recommendations().get(1).recipe().slug());
        assertEquals(new RecipeRecommendationDto.Readiness(false, true, false),
                first.readiness());
        assertEquals(result, recommend(20), "the order must be stable");
    }

    @Test
    void tacoCartForEight_shouldShowTortillasAsPartial()
    {
        fillCart(CUSTOMER, TACO_CART);
        RecipeRecommendationDto tacos = one(TACOS, 8);

        assertEquals(71, tacos.match().percent());
        assertNumber("78.6", tacos.match().quantityCoveragePercent());
        // Two packs of beef (15.98) and one more pack of tortillas (3.49)
        assertNumber("19.47", tacos.additionalCost());

        IngredientMatch tortillas = ingredient(tacos, 28);
        assertEquals(CoverageStatus.PARTIAL, tortillas.coverageStatus());
        assertNumber("24", tortillas.requiredQuantity());
        assertNumber("12", tortillas.cartQuantity());
        assertNumber("12", tortillas.missingQuantity());
    }

    @Test
    void ramenCart_shouldCountOnlyTheMissingBroth()
    {
        fillCart(CUSTOMER, RAMEN_CART);
        RecipeRecommendationDto ramen = one(RAMEN, null);

        assertEquals(33, ramen.match().percent());
        assertNumber("40.4", ramen.match().quantityCoveragePercent());
        assertNumber("18.74", ramen.additionalCost());
        assertNumber("550", ingredient(ramen, 42).missingQuantity());
        assertEquals(1, ingredient(ramen, 42).purchase().packages());
    }

    @Test
    void emptyCartAndUnusedProducts_shouldExplainTheEmptyList()
    {
        assertEquals(RecommendationOutcome.CART_EMPTY, recommend(6).outcome());

        fillCart(CUSTOMER, 1, 45); // bananas and saffron
        assertEquals(RecommendationOutcome.NO_MATCHES, recommend(6).outcome());
        assertTrue(recommend(6).recommendations().isEmpty());
    }

    @Test
    void excludedTagsAndLimit_shouldBeApplied()
    {
        fillCart(CUSTOMER, 10, 29); // garlic and soy sauce
        RecommendationsDto all = recommend(20);
        RecommendationsDto noPork = recommendationService.recommend(CUSTOMER,
                new RecommendationFilterDto(null, List.of(DietaryTag.PORK), null, 2));

        assertTrue(all.recommendations().stream().anyMatch(item ->
                item.recipe().slug().equals("shoyu-ramen")));
        assertTrue(noPork.recommendations().stream().noneMatch(item ->
                item.recipe().slug().equals("shoyu-ramen")));
        assertEquals(2, noPork.recommendations().size());
        assertTrue(noPork.totalMatches() < all.totalMatches());
        assertTrue(noPork.notices().getFirst().contains("cannot guarantee"));
    }

    @Test
    void confirmations_shouldCountForTheirRecipesOnly()
    {
        fillCart(CUSTOMER, TACO_CART);
        RecommendationsDto result = recommendationService.recommend(CUSTOMER,
                new RecommendationFilterDto(null, null, List.of(3, 46, 50), 20));
        RecipeRecommendationDto tacos = result.recommendations().getFirst();

        assertEquals(100, tacos.match().percent());
        assertFalse(tacos.readiness().requiredInCart());
        assertFalse(tacos.readiness().confirmedAtHome());

        assertStatus(HttpStatus.BAD_REQUEST, () ->
                recommendationService.recommend(CUSTOMER,
                        new RecommendationFilterDto(null, null, List.of(9999), 6)));
        // Gochujang is a real ingredient, but not in tacos.
        assertStatus(HttpStatus.BAD_REQUEST, () ->
                recommendationService.getRecommendation(CUSTOMER, TACOS,
                        new RecipeSelectionDto(null, List.of(31), null, null)));
    }

    @Test
    void unpublishedRecipes_shouldStayHidden()
    {
        fillCart(CUSTOMER, 10); // garlic is also in the hidden recipe

        assertTrue(recommend(20).recommendations().stream()
                .noneMatch(item -> item.recipe().recipeId() == 100));
        assertStatus(HttpStatus.NOT_FOUND, () -> one(100, null));
        assertStatus(HttpStatus.NOT_FOUND,
                () -> addMissing(100, "a".repeat(64)));
    }

    // ==========================================
    // VISUAL CONTRACT
    // ==========================================

    @Test
    void visuals_shouldReturnReadyMediaAndNeverPlannedUrls() throws Exception
    {
        fillCart(CUSTOMER, 24, 17); // rice and eggs
        jdbcTemplate.update("""
                INSERT INTO media_assets (product_id, kind, role, status, url,
                    alt_text, source_url, author, license)
                VALUES (3, 'IMAGE', 'HERO', 'READY', '/test/beef.jpg', 'Beef',
                    'https://example.com', 'Author', 'CC0')""");

        String json = http(HttpMethod.GET, "/cart/recommendations?limit=20",
                "customer1", null, 200);
        assertFalse(json.contains("/media/"), "planned URL leaked");
        assertFalse(json.contains("PLANNED"));

        RecipeRecommendationDto bibimbap = one(1, null);
        assertEquals("recipe-bibimbap", bibimbap.recipe().visual().key());
        assertEquals(VisualState.READY, bibimbap.recipe().visual().state());
        assertEquals("/ready/korea.jpg",
                bibimbap.country().visual().assets().getFirst().url());
        assertEquals("/test/beef.jpg", ingredient(bibimbap, 3).purchase()
                .visual().assets().getFirst().url());
        assertEquals(VisualState.UNAVAILABLE,
                ingredient(bibimbap, 3).visual().state());

        RecipeRecommendationDto tacos = one(TACOS, null);
        assertEquals(VisualState.UNAVAILABLE, tacos.recipe().visual().state());
        assertTrue(tacos.recipe().visual().assets().isEmpty());
    }

    @Test
    void stages_shouldBeTheVerifiedStepsInOrder()
    {
        var detail = recommendationService.getRecommendation(
                CUSTOMER, TACOS, RecipeSelectionDto.DEFAULTS);

        assertEquals(List.of(1, 2, 3, 4, 5), detail.stages().stream()
                .map(RecommendationDetailDto.CookingStageDto::stepNumber).toList());
        assertTrue(detail.stages().get(1).instruction().contains("71 C / 160 F"));
        assertEquals(5, detail.stages().stream()
                .map(RecommendationDetailDto.CookingStageDto::stepId)
                .distinct().count());
        assertNull(detail.recommendation().rank());
        assertTrue(detail.notices().getLast().contains("74 C / 165 F"));
    }

    // ==========================================
    // ADD MISSING
    // ==========================================

    @Test
    void addMissing_shouldAddOnlyTheShortfallAndKeepStock()
    {
        fillCart(CUSTOMER, RAMEN_CART);
        var quoted = one(RAMEN, null);
        var response = addMissing(RAMEN, quoted.quoteFingerprint());

        assertNumber("18.74", response.addedSubtotal());
        assertEquals(Map.of(25, 1, 42, 2, 4, 1, 17, 1, 29, 1, 33, 1, 12, 1,
                10, 1, 11, 1), cart(CUSTOMER));
        assertEquals(9, response.cart().getItems().size());
        assertEquals(80, jdbcTemplate.queryForObject(
                "SELECT stock FROM products WHERE product_id = 42", Integer.class));
        assertTrue(one(RAMEN, null).readiness().requiredInCart());

        // Checkout is the only place where stock goes down.
        orderService.checkout(CUSTOMER);
        assertEquals(78, jdbcTemplate.queryForObject(
                "SELECT stock FROM products WHERE product_id = 42", Integer.class));
    }

    @Test
    void repeatedRequest_shouldBeASafeNoOp() throws Exception
    {
        fillCart(CUSTOMER, RAMEN_CART);
        String body = "{\"quoteFingerprint\": \""
                + one(RAMEN, null).quoteFingerprint() + "\"}";

        http(HttpMethod.POST, "/cart/recipes/7/missing", "customer1", body, 201);
        Map<Integer, Integer> afterFirst = cart(CUSTOMER);
        String second = http(HttpMethod.POST, "/cart/recipes/7/missing",
                "customer1", body, 200);

        assertEquals(afterFirst, cart(CUSTOMER));
        assertTrue(second.contains("\"addedItems\":[]"));
    }

    @Test
    void sameTotalWithDifferentPrices_shouldBeRejectedAsStale()
    {
        fillCart(CUSTOMER, RAMEN_CART);
        var quoted = one(RAMEN, null);

        // Soy sauce +1.00 and mirin -1.00: the total stays 18.74.
        jdbcTemplate.update("UPDATE products SET price = 5.49 WHERE product_id = 29");
        jdbcTemplate.update("UPDATE products SET price = 4.49 WHERE product_id = 33");
        var current = one(RAMEN, null);
        assertEquals(quoted.additionalCost(), current.additionalCost());

        Map<Integer, Integer> before = cart(CUSTOMER);
        assertStatus(HttpStatus.CONFLICT,
                () -> addMissing(RAMEN, quoted.quoteFingerprint()));
        assertEquals(before, cart(CUSTOMER));

        addMissing(RAMEN, current.quoteFingerprint());
        assertEquals(9, cart(CUSTOMER).size());
    }

    @Test
    void changedCartOrStock_shouldBeRejectedOnlyWhenThePurchaseChanges()
    {
        fillCart(CUSTOMER, RAMEN_CART);
        String fingerprint = one(RAMEN, null).quoteFingerprint();

        jdbcTemplate.update("UPDATE products SET stock = 0 WHERE product_id = 33");
        assertStatus(HttpStatus.CONFLICT, () -> addMissing(RAMEN, fingerprint));

        jdbcTemplate.update("UPDATE products SET stock = 9 WHERE product_id = 33");
        jdbcTemplate.update("DELETE FROM shopping_cart WHERE product_id = 42");
        assertStatus(HttpStatus.CONFLICT, () -> addMissing(RAMEN, fingerprint));

        fillCart(CUSTOMER, 42, 1); // broth again, and unrelated bananas
        assertEquals(6, addMissing(RAMEN, fingerprint).addedItems().size());
    }

    @Test
    void unavailableIngredients_shouldBeReportedNotHidden()
    {
        fillCart(CUSTOMER, RAMEN_CART);
        jdbcTemplate.update("UPDATE products SET stock = 1 WHERE product_id = 42");
        var quoted = one(RAMEN, null);

        assertFalse(quoted.readiness().missingPurchasable());
        assertEquals(CoverageStatus.PARTIAL,
                ingredient(quoted, 42).coverageStatus());

        var response = addMissing(RAMEN, quoted.quoteFingerprint());
        assertEquals(5, response.addedItems().size());
        assertEquals(PurchaseStatus.INSUFFICIENT_STOCK,
                response.unavailable().getFirst().reason());
        assertNumber("550", response.unavailable().getFirst().missingQuantity());
        assertEquals(1, cart(CUSTOMER).get(42));
    }

    @Test
    void chosenStaple_shouldBeBoughtWithTheRest()
    {
        jdbcTemplate.update("INSERT INTO product_packages VALUES (103, 47, 5.00)");
        fillCart(CUSTOMER, 24); // rice
        var selection = new RecipeSelectionDto(null, null, null, List.of(47));
        var quoted = recommendationService
                .getRecommendation(CUSTOMER, 1, selection).recommendation();

        var response = missingIngredientsService.addMissing(CUSTOMER, 1,
                new AddMissingRequestDto(quoted.quoteFingerprint(), null, null,
                        null, List.of(47)));
        assertTrue(response.addedItems().stream()
                .anyMatch(item -> item.productId() == 103));

        // The fingerprint belongs to these choices only.
        jdbcTemplate.update("DELETE FROM shopping_cart WHERE product_id = 103");
        assertStatus(HttpStatus.CONFLICT, () -> missingIngredientsService
                .addMissing(CUSTOMER, 1, new AddMissingRequestDto(
                        "b".repeat(64), null, null, null, List.of(47))));
    }

    @Test
    void failureWhileWriting_shouldRollEverythingBack()
    {
        fillCart(CUSTOMER, RAMEN_CART);
        String fingerprint = one(RAMEN, null).quoteFingerprint();
        Map<Integer, Integer> before = cart(CUSTOMER);

        // Rejects the last insert, after the others have already succeeded.
        jdbcTemplate.execute("ALTER TABLE shopping_cart ADD CONSTRAINT "
                + "ck_test_cart CHECK (product_id <> 33)");

        try
        {
            assertThrows(org.springframework.dao.DataAccessException.class,
                    () -> addMissing(RAMEN, fingerprint));
            assertEquals(before, cart(CUSTOMER));
        }
        finally
        {
            jdbcTemplate.execute(
                    "ALTER TABLE shopping_cart DROP CHECK ck_test_cart");
        }
    }

    @RepeatedTest(5)
    void concurrentIdenticalRequests_shouldAddOnce() throws Exception
    {
        fillCart(CUSTOMER, RAMEN_CART);
        String fingerprint = one(RAMEN, null).quoteFingerprint();
        CyclicBarrier start = new CyclicBarrier(6);
        List<Future<Integer>> added = new ArrayList<>();

        try (var executor = Executors.newFixedThreadPool(6))
        {
            for (int i = 0; i < 6; i++)
            {
                added.add(executor.submit(() ->
                {
                    start.await(10, TimeUnit.SECONDS);
                    return addMissing(RAMEN, fingerprint).addedItems().size();
                }));
            }

            int total = 0;

            for (Future<Integer> future : added)
            {
                total += future.get(30, TimeUnit.SECONDS);
            }

            assertEquals(6, total, "six products, added by one request only");
        }

        assertEquals(2, cart(CUSTOMER).get(42));
        assertEquals(9, cart(CUSTOMER).size());
    }

    @RepeatedTest(3)
    void addMissingDuringOtherCartChanges_shouldNeverOverfill() throws Exception
    {
        fillCart(CUSTOMER, RAMEN_CART);
        String fingerprint = one(RAMEN, null).quoteFingerprint();
        CyclicBarrier start = new CyclicBarrier(2);

        try (var executor = Executors.newFixedThreadPool(2))
        {
            var missing = executor.submit(() ->
            {
                start.await(10, TimeUnit.SECONDS);
                try
                {
                    addMissing(RAMEN, fingerprint);
                    return true;
                }
                catch (ResponseStatusException e)
                {
                    assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
                    return false;
                }
            });
            var single = executor.submit(() ->
            {
                start.await(10, TimeUnit.SECONDS);
                return shoppingCartService.addProduct(CUSTOMER, 42);
            });

            single.get(30, TimeUnit.SECONDS);
            // Either the quote was still valid, or it was refused completely.
            boolean accepted = missing.get(30, TimeUnit.SECONDS);
            assertEquals(accepted ? 3 : 2, cart(CUSTOMER).get(42));
            assertEquals(accepted ? 9 : 4, cart(CUSTOMER).size());
        }
    }

    // ==========================================
    // SECURITY
    // ==========================================

    @Test
    void endpoints_shouldRequireLoginAndUseOnlyTheOwnCart() throws Exception
    {
        fillCart(CUSTOMER, TACO_CART);
        fillCart(OTHER_CUSTOMER, 1);
        String fingerprint = one(TACOS, null).quoteFingerprint();
        String body = "{\"quoteFingerprint\": \"" + fingerprint + "\"}";

        http(HttpMethod.GET, "/cart/recommendations", null, null, 401);
        http(HttpMethod.GET, "/cart/recommendations/11", null, null, 401);
        http(HttpMethod.POST, "/cart/recipes/11/missing", null, body, 401);
        http(HttpMethod.POST, "/cart/recommendations/11/explanation", null, null, 401);

        assertTrue(http(HttpMethod.GET, "/cart/recommendations?userId=1",
                "customer2", null, 200).contains("NO_MATCHES"));
        // Another customer's quote does not fit this cart.
        http(HttpMethod.POST, "/cart/recipes/11/missing", "customer2", body, 409);
        assertEquals(Map.of(1, 1), cart(OTHER_CUSTOMER));
        assertEquals(6, cart(CUSTOMER).size());
    }

    @Test
    void explanation_shouldWorkWhileAiIsDisabled() throws Exception
    {
        fillCart(CUSTOMER, TACO_CART);

        String json = http(HttpMethod.POST,
                "/cart/recommendations/11/explanation", "customer1", null, 200);
        assertTrue(json.contains("\"source\":\"TEMPLATE\""));
        assertTrue(json.contains("\"fallbackReason\":\"DISABLED\""));
        assertTrue(json.contains("6 of 7 required store ingredients are covered."));
    }

    // ==========================================
    // EVIDENCE: QUERIES, PLANS AND LATENCY
    // ==========================================

    @Test
    void queryCount_shouldNotDependOnTheNumberOfRecipes()
    {
        fillCart(CUSTOMER, 22); // rice cakes: one recipe
        int few = recommend(20).totalMatches();
        long fewStatements = countStatements(() -> recommend(20));

        fillCart(CUSTOMER, 10, 29, 24, 17, 5, 26, 27); // now all twelve
        int many = recommend(20).totalMatches();
        long manyStatements = countStatements(() -> recommend(20));
        long detail = countStatements(() -> one(RAMEN, null));
        String fingerprint = one(RAMEN, null).quoteFingerprint();
        long add = countStatements(() -> addMissing(RAMEN, fingerprint));

        LOG.info("EVIDENCE statements: {} recipe={}, {} recipes={}, detail={}, "
                        + "add missing (6 inserts)={}", few, fewStatements, many,
                manyStatements, detail, add);
        assertEquals(1, few);
        assertTrue(many >= 12);
        assertEquals(5, fewStatements);
        assertEquals(5, manyStatements);
        assertEquals(6, detail);
    }

    @Test
    void latency_shouldStayUnderTheTarget() throws Exception
    {
        fillCart(CUSTOMER, 10, 29, 24, 17, 5, 26, 27);
        List<Double> times = new ArrayList<>();

        for (int i = 0; i < 230; i++)
        {
            long start = System.nanoTime();
            http(HttpMethod.GET, "/cart/recommendations?limit=20",
                    "customer1", null, 200);
            // The first 30 warm up the JVM.
            if (i >= 30)
            {
                times.add((System.nanoTime() - start) / 1e6);
            }
        }

        Collections.sort(times);
        LOG.info("EVIDENCE latency ms (200 requests, 12+ recipes): "
                        + "median={} p95={} max={}", times.get(100),
                times.get(190), times.get(199));
        assertTrue(times.get(190) < 300, "p95 was " + times.get(190));
    }

    @Test
    void candidateQuery_shouldRecordItsPlan()
    {
        jdbcTemplate.queryForList("""
                EXPLAIN SELECT r.recipe_id FROM recipes r
                JOIN countries c ON c.country_id = r.country_id
                WHERE r.is_published = 1 AND EXISTS (
                    SELECT 1 FROM recipe_ingredients ri
                    JOIN ingredients i ON i.ingredient_id = ri.ingredient_id
                    JOIN product_packages pp ON pp.ingredient_id = ri.ingredient_id
                    WHERE ri.recipe_id = r.recipe_id AND i.is_staple = 0
                      AND pp.product_id IN (10, 29))
                ORDER BY r.recipe_id""").forEach(row -> LOG.info(
                "EVIDENCE explain candidates: table={} type={} key={} rows={}",
                row.get("table"), row.get("type"), row.get("key"), row.get("rows")));
    }
}
