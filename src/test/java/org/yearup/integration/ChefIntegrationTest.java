package org.yearup.integration;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import org.yearup.models.*;
import org.yearup.models.dto.*;
import org.yearup.models.dto.ChefResponseDto.*;
import org.yearup.security.jwt.TokenProvider;
import org.yearup.service.ChefService;
import org.yearup.service.MissingIngredientsService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * The chef on real MySQL with the real seed. A small HTTP server stands in for
 * the AI service and gives every recipe the similarity that a test chooses.
 */
class ChefIntegrationTest extends RecipeMySqlTestBase
{
    private static final Logger LOG =
            LoggerFactory.getLogger(ChefIntegrationTest.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private static final Map<Integer, Double> similarity =
            new ConcurrentHashMap<>();
    private static final Set<Integer> indexed = ConcurrentHashMap.newKeySet();
    private static volatile String indexVersion;
    private static volatile int failWith;
    private static volatile String lastSearch;
    private static volatile Runnable duringSearch;

    @Autowired
    private ChefService chefService;
    @Autowired
    private MissingIngredientsService missingIngredientsService;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TokenProvider tokenProvider;

    @DynamicPropertySource
    static void configureAi(DynamicPropertyRegistry registry) throws Exception
    {
        HttpServer server = HttpServer.create(new InetSocketAddress(
                InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newCachedThreadPool(task ->
                Thread.ofPlatform().daemon().unstarted(task)));
        server.createContext("/", exchange ->
        {
            JsonNode body = JSON.readTree(exchange.getRequestBody().readAllBytes());
            int status = 200;
            String answer;

            if (failWith != 0)
            {
                status = failWith;
                answer = "{}";
            }
            else if (exchange.getRequestMethod().equals("PUT"))
            {
                indexed.clear();
                body.get("documents").forEach(document ->
                        indexed.add(document.get("recipeId").asInt()));
                indexVersion = body.get("version").asString();
                answer = "{\"recipes\":1,\"embedded\":1}";
            }
            else if (!body.get("version").asString().equals(indexVersion))
            {
                status = 409;
                answer = "{}";
            }
            else
            {
                lastSearch = body.toString();
                answer = indexed.stream().map(id -> "{\"recipeId\":" + id
                                + ",\"score\":"
                                + similarity.getOrDefault(id, 0.2) + "}")
                        .collect(Collectors.joining(",", "{\"matches\":[", "]}"));

                if (duringSearch != null)
                {
                    duringSearch.run();
                }
            }

            byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();

        registry.add("haerin.ai.search-enabled", () -> "true");
        registry.add("haerin.ai.base-url",
                () -> "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void resetAi()
    {
        failWith = 0;
        duringSearch = null;
        similarity.clear();
        jdbcTemplate.update("UPDATE recipes SET is_published = 1 "
                + "WHERE recipe_id = 7");
        jdbcTemplate.update("UPDATE recipes SET description = "
                + "REPLACE(description, ' Edited.', '')");
    }

    // ==========================================
    // HELPERS
    // ==========================================

    private ChefResponseDto ask(String message)
    {
        return ask(message, null);
    }

    private ChefResponseDto ask(String message, ChefCriteriaDto criteria)
    {
        return chefService.discover(CUSTOMER,
                new ChefRequestDto(message, criteria, 10));
    }

    // Seed recipes only: the test fixtures have IDs from 100.
    private static List<String> slugs(ChefResponseDto response)
    {
        return response.results().stream().map(Result::recommendation)
                .filter(item -> item.recipe().recipeId() < 100)
                .map(item -> item.recipe().slug()).toList();
    }

    private static Result result(ChefResponseDto response, int recipeId)
    {
        return response.results().stream().filter(item -> item.recommendation()
                .recipe().recipeId() == recipeId).findFirst().orElseThrow();
    }

    private void fillCart(int userId, int... productIds)
    {
        for (int productId : productIds)
        {
            jdbcTemplate.update("INSERT INTO shopping_cart "
                            + "(user_id, product_id, quantity) VALUES (?, ?, 1)",
                    userId, productId);
        }
    }

    // The first search only prepares the index.
    private void prepareIndex() throws Exception
    {
        for (int i = 0; i < 100 && ask("cozy").search().mode()
                != SearchMode.HYBRID; i++)
        {
            Thread.sleep(50);
        }

        assertEquals(SearchMode.HYBRID, ask("cozy").search().mode());
    }

    private static void assertNumber(String expected, BigDecimal actual)
    {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "expected " + expected + " but was " + actual);
    }

    // The full cost, calculated by SQL instead of the code under test
    private BigDecimal fullCost(int recipeId, int servings)
    {
        return jdbcTemplate.queryForObject("""
                SELECT SUM(CEILING(ri.required_quantity * ? / r.servings
                                   / pp.package_quantity) * p.price)
                FROM recipe_ingredients ri
                JOIN recipes r ON r.recipe_id = ri.recipe_id
                JOIN ingredients i ON i.ingredient_id = ri.ingredient_id
                JOIN product_packages pp ON pp.ingredient_id = ri.ingredient_id
                JOIN products p ON p.product_id = pp.product_id
                WHERE ri.recipe_id = ? AND i.is_staple = 0
                  AND ri.is_optional = 0""", BigDecimal.class, servings, recipeId);
    }

    // ==========================================
    // FILTERS AND COSTS
    // ==========================================

    @Test
    void cuisineAndBudget_shouldBeExact()
    {
        ChefResponseDto all = ask("Korean food");
        assertEquals(Set.of("bibimbap", "tteokbokki"), Set.copyOf(slugs(all)));

        for (int recipeId : List.of(1, 2))
        {
            Costs costs = result(all, recipeId).costs();
            int servings = result(all, recipeId).recommendation().servings();
            assertNumber(fullCost(recipeId, servings).toPlainString(),
                    costs.fullRecipe().amount());
            assertEquals(CostBasis.FULL_RECIPE, costs.budgetBasis());
        }

        // Exactly the price is within "up to" but not "under".
        BigDecimal price = result(all, 2).costs().fullRecipe().amount();
        assertEquals(List.of("tteokbokki"), slugs(ask("Korean up to $" + price)));
        assertEquals(List.of(), slugs(ask("Korean under $" + price)));
    }

    @Test
    void servings_shouldChangeTheCostAndTheBudgetResult()
    {
        BigDecimal forTwelve = fullCost(2, 12);
        ChefResponseDto response = ask("Korean food for 12");
        Result tteokbokki = result(response, 2);

        assertEquals(12, tteokbokki.recommendation().servings());
        assertNumber(forTwelve.toPlainString(),
                tteokbokki.costs().fullRecipe().amount());
        assertTrue(forTwelve.compareTo(fullCost(2, 3)) > 0);
        assertEquals(List.of(), slugs(ask(
                "Korean food for 12 under $" + forTwelve)));
    }

    @Test
    void budgetWithCart_shouldUseTheAdditionalCostAndSaySo()
    {
        // Rice cakes, gochujang and garlic
        fillCart(CUSTOMER, 22, 31, 10);
        Costs costs = result(ask("Korean food using my cart"), 2).costs();

        assertEquals(CostBasis.WITH_CART, costs.budgetBasis());
        assertTrue(costs.withCart().amount()
                .compareTo(costs.fullRecipe().amount()) < 0);
        assertNumber(costs.fullRecipe().amount().toPlainString(),
                costs.withConfirmed().amount());

        String budget = " up to $" + costs.withCart().amount();
        ChefResponseDto withCart = ask("Korean using my cart" + budget);
        assertEquals(List.of("tteokbokki"), slugs(withCart));
        assertTrue(withCart.understood().contains(new Understood(
                ChefConstraint.BUDGET, "Up to $" + costs.withCart().amount()
                + " on top of your cart")));
        // The same budget for the full recipe is not enough.
        assertEquals(List.of(), slugs(ask("Korean" + budget)));
    }

    @Test
    void confirmedIngredients_shouldLowerOnlyTheirOwnCost()
    {
        ChefResponseDto suggestion = ask("I have eggs, what Korean food can I make?");
        assertEquals(List.of(new IngredientReference(17, "Egg")),
                suggestion.suggestedConfirmations());
        // Mentioning eggs confirms nothing.
        assertEquals(CostBasis.FULL_RECIPE,
                result(suggestion, 2).costs().budgetBasis());

        CriteriaWith confirmed = new CriteriaWith(suggestion.criteria());
        ChefResponseDto response = ask("", confirmed.confirmed(17));
        Costs costs = result(response, 2).costs();

        assertEquals(CostBasis.WITH_CONFIRMED, costs.budgetBasis());
        assertTrue(costs.withConfirmed().amount()
                .compareTo(costs.fullRecipe().amount()) < 0);
        assertEquals(CoverageStatus.CONFIRMED_BY_CUSTOMER,
                result(response, 2).recommendation().ingredients().stream()
                        .filter(item -> item.ingredientId() == 17)
                        .findFirst().orElseThrow().coverageStatus());
        assertEquals(List.of(), response.suggestedConfirmations());
    }

    private record CriteriaWith(ChefCriteriaDto c)
    {
        ChefCriteriaDto confirmed(Integer... ids)
        {
            return new ChefCriteriaDto(c.countryIds(), c.excludedCountryIds(),
                    c.maxBudget(), c.maxTotalMinutes(), c.servings(),
                    c.includedIngredients(), c.excludedIngredientIds(),
                    c.excludedTags(), c.diets(), c.minSpiceLevel(),
                    c.maxSpiceLevel(), c.difficulties(), c.useCart(),
                    List.of(ids), c.searchText());
        }
    }

    @Test
    void unavailableIngredient_shouldNeverFitABudget()
    {
        jdbcTemplate.update("UPDATE products SET stock = 0 WHERE product_id = 22");
        Cost cost = result(ask("Korean food"), 2).costs().fullRecipe();

        assertFalse(cost.complete());
        assertFalse(slugs(ask("Korean under $500")).contains("tteokbokki"));
    }

    @Test
    void timeSpiceAndDifficulty_shouldBeHardFilters()
    {
        // Beef Tacos take 25 minutes, Tteokbokki exactly 30.
        assertEquals(List.of("beef-tacos"), slugs(ask("in less than 30 minutes")));
        assertEquals(Set.of("beef-tacos", "tteokbokki"),
                Set.copyOf(slugs(ask("within 30 minutes"))));
        assertEquals(Set.of("tteokbokki", "misir-wat"),
                Set.copyOf(slugs(ask("easy and spicy"))));
    }

    @Test
    void dietsAndExclusions_shouldHideEveryTaggedRecipe()
    {
        for (Diet diet : Diet.values())
        {
            ChefResponseDto response = ask(diet.name().toLowerCase());
            String tags = diet.hiddenTags().stream()
                    .map(tag -> "'" + tag + "'").collect(Collectors.joining(","));
            assertEquals(Set.copyOf(jdbcTemplate.queryForList("""
                    SELECT slug FROM recipes r WHERE is_published = 1
                      AND recipe_id < 100 AND NOT EXISTS (
                        SELECT 1 FROM recipe_ingredients ri
                        JOIN ingredient_tags t USING (ingredient_id)
                        WHERE ri.recipe_id = r.recipe_id AND t.tag IN (%s))"""
                    .formatted(tags), String.class)), Set.copyOf(slugs(response)));
        }

        assertEquals(List.of("misir-wat"),
                slugs(ask("Ethiopian vegetarian dinner for four")));
        assertFalse(slugs(ask("no garlic")).contains("bibimbap"));
        ChefResponseDto allergy = ask("I'm allergic to peanuts, Chinese food");
        assertEquals(List.of("pork-dumplings"), slugs(allergy));
        assertTrue(allergy.notices().getFirst().contains("cannot tell you"));
    }

    @Test
    void severalIngredients_shouldPreferRecipesThatUseMore()
    {
        ChefResponseDto response =
                ask("What can I make with chicken, eggs and rice?");
        List<Integer> counts = response.results().stream()
                .map(item -> item.matchedIngredientIds().size()).toList();

        assertEquals(counts.stream().sorted(Comparator.reverseOrder()).toList(),
                counts);
        assertEquals(2, counts.getFirst());
        assertTrue(counts.getLast() >= 1);
        assertEquals(List.of(17, 24),
                result(response, 1).matchedIngredientIds());
    }

    // ==========================================
    // NO RESULTS AND QUESTIONS
    // ==========================================

    @Test
    void noMatch_shouldNameTheChangeThatHelps()
    {
        ChefResponseDto response = ask("vegetarian Ethiopian food under $5");
        assertEquals(ChefOutcome.NO_MATCHES, response.outcome());
        assertEquals(List.of(), response.results());

        Relaxation budget = response.relaxations().stream().filter(item ->
                item.constraint() == ChefConstraint.BUDGET).findFirst().orElseThrow();
        ChefResponseDto relaxed = ask("", budget.criteria());
        assertEquals(budget.matches(), relaxed.totalMatches());
        assertEquals(List.of("misir-wat"), slugs(relaxed));

        // Every suggestion keeps the diet.
        response.relaxations().forEach(item -> assertEquals(
                List.of(Diet.VEGETARIAN), item.criteria().diets()));
    }

    @Test
    void unknownRestriction_shouldReturnNoRecipes()
    {
        ChefResponseDto response = ask("Korean food without nightshades");

        assertEquals(ChefOutcome.CLARIFICATION_NEEDED, response.outcome());
        assertEquals(List.of(), response.results());
        assertEquals(ClarificationReason.UNRESOLVED_RESTRICTION,
                response.clarifications().getFirst().reason());
        assertEquals(List.of(1), response.criteria().countryIds());
    }

    @Test
    void unusedFoodsEmptyCartAndSmallTalk_shouldBeHonest()
    {
        ChefResponseDto salmon = ask("something with salmon");
        assertEquals(ChefOutcome.NO_MATCHES, salmon.outcome());
        assertTrue(salmon.notices().contains("None of our recipes lists: salmon."));

        assertEquals(ChefOutcome.CART_EMPTY, ask("use my cart").outcome());

        ChefResponseDto hello = ask("hello");
        assertEquals(ChefOutcome.CLARIFICATION_NEEDED, hello.outcome());
        Option japanese = hello.clarifications().getFirst().options().stream()
                .filter(item -> item.label().equals("Japanese"))
                .findFirst().orElseThrow();
        assertEquals(2, ask("", japanese.criteria()).totalMatches());
    }

    @Test
    void refinement_shouldNarrowTheSameSearch()
    {
        ChefResponseDto first = ask("Find Korean food under $40.");
        ChefResponseDto second = ask("Make it vegetarian.", first.criteria());
        ChefResponseDto third = ask("For four people.", second.criteria());

        assertTrue(slugs(first).containsAll(slugs(second)));
        assertEquals(List.of("tteokbokki"), slugs(second));
        assertEquals(4, third.criteria().servings());
        assertEquals(List.of(1), third.criteria().countryIds());
        assertEquals(List.of(Diet.VEGETARIAN), third.criteria().diets());
    }

    @Test
    void criteriaFromTheClient_shouldBeChecked()
    {
        ChefCriteriaDto unknown = new CriteriaWith(ChefCriteriaDto.EMPTY)
                .confirmed(9999);
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class,
                        () -> ask("", unknown)).getStatusCode());
    }

    // ==========================================
    // SEARCH BY MEANING
    // ==========================================

    @Test
    void meaning_shouldRankButNeverBreakAFilter() throws Exception
    {
        prepareIndex();
        // The model likes carbonara (pork) best, then ramen, then misir wat.
        similarity.putAll(Map.of(9, 0.9, 7, 0.8, 6, 0.7, 11, 0.49));

        assertEquals(List.of("carbonara", "shoyu-ramen",
                "misir-wat"), slugs(ask("cozy evening")));
        assertEquals(List.of("misir-wat"), slugs(ask("cozy vegetarian")));
        assertEquals(List.of("shoyu-ramen"), slugs(ask("cozy Japanese")));
        assertEquals(Boolean.FALSE, result(ask("cozy Japanese"), 7)
                .matchesSearchWords());

        // Only the search words are sent.
        assertTrue(lastSearch.contains("\"query\":\"cozy\""));

        similarity.clear();
        assertEquals(ChefOutcome.NO_MATCHES, ask("cozy evening").outcome());
        ChefResponseDto ignored = ask("cozy Korean");
        assertEquals(2, slugs(ignored).size());
        assertTrue(ignored.notices().stream().anyMatch(
                text -> text.startsWith("Nothing matched \"cozy\"")));
    }

    @Test
    void hiddenRecipe_shouldNotReturnFromAnOldIndex() throws Exception
    {
        prepareIndex();
        similarity.put(7, 0.9);
        assertEquals(List.of("shoyu-ramen"), slugs(ask("cozy")));

        // Hidden while the AI service is still answering
        duringSearch = () -> jdbcTemplate.update(
                "UPDATE recipes SET is_published = 0 WHERE recipe_id = 7");
        assertEquals(List.of(), slugs(ask("cozy")));

        // The next search notices the change and prepares a new index.
        duringSearch = null;
        ChefResponseDto next = ask("cozy");
        assertEquals(AiFallbackReason.INDEXING, next.search().fallbackReason());
        prepareIndex();
        assertFalse(indexed.contains(7));
        assertFalse(indexed.contains(100), "never published");
    }

    @Test
    void editedRecipe_shouldBeIndexedAgain() throws Exception
    {
        prepareIndex();
        String before = indexVersion;
        jdbcTemplate.update("UPDATE recipes SET description = "
                + "CONCAT(description, ' Edited.') WHERE recipe_id = 1");
        prepareIndex();
        assertNotEquals(before, indexVersion);
    }

    @Test
    void aiFailures_shouldFallBackToKeywords()
    {
        Map<Integer, AiFallbackReason> reasons = Map.of(
                429, AiFallbackReason.BUSY,
                502, AiFallbackReason.INVALID_RESPONSE,
                503, AiFallbackReason.UNAVAILABLE);

        reasons.forEach((status, reason) ->
        {
            failWith = status;
            ChefResponseDto response = ask("savory broth");
            assertEquals(new Search(SearchMode.KEYWORDS, reason),
                    response.search());
            assertEquals("shoyu-ramen", slugs(response).getFirst());
            assertEquals(Boolean.TRUE, result(response, 7).matchesSearchWords());
        });
    }

    // ==========================================
    // VISUAL CONTRACT, SECURITY AND THE CART
    // ==========================================

    @Test
    void result_shouldCarryEverythingAVisualClientNeeds() throws Exception
    {
        ChefResponseDto response = ask("Korean food");
        Result bibimbap = result(response, 1);

        assertEquals("recipe-bibimbap",
                bibimbap.recommendation().recipe().visual().key());
        assertEquals(VisualState.READY,
                bibimbap.recommendation().recipe().visual().state());
        assertEquals(VisualState.UNAVAILABLE, result(response, 2)
                .recommendation().recipe().visual().state());
        assertEquals("ingredient-24", bibimbap.recommendation().ingredients()
                .stream().filter(item -> item.ingredientId() == 24)
                .findFirst().orElseThrow().visual().key());
        assertEquals(jdbcTemplate.queryForList("SELECT instruction FROM "
                        + "recipe_steps WHERE recipe_id = 1 ORDER BY step_number",
                String.class), bibimbap.stages().stream()
                .map(RecommendationDetailDto.CookingStageDto::instruction).toList());
        assertFalse(new ObjectMapper().writeValueAsString(response)
                .contains("/media/"), "planned URL leaked");
    }

    @Test
    void quote_shouldWorkWithTheExistingAddMissingOperation()
    {
        fillCart(CUSTOMER, 24, 1);
        RecipeRecommendationDto bibimbap =
                result(ask("Korean food"), 1).recommendation();
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM shopping_cart", Integer.class),
                "the chef must not change the cart");

        AddMissingResponseDto added = missingIngredientsService.addMissing(
                CUSTOMER, 1, new AddMissingRequestDto(
                        bibimbap.quoteFingerprint(), null, null, null, null));
        assertNumber(bibimbap.additionalCost().toPlainString(),
                added.addedSubtotal());
    }

    @Test
    void customers_shouldOnlySeeTheirOwnCart() throws Exception
    {
        fillCart(CUSTOMER, 24);
        String body = "{\"message\": \"use my cart\"}";

        assertTrue(send("customer1", body, 200).contains("\"outcome\":\"FOUND\""));
        assertTrue(send("customer2", body, 200)
                .contains("\"outcome\":\"CART_EMPTY\""));
        send(null, body, 401);
        send("customer2", "{\"message\": \"use my cart\", \"userId\": 1}", 400);
    }

    @Test
    void criteria_shouldSurviveTheJourneyThroughJson() throws Exception
    {
        JsonNode first = JSON.readTree(send("customer1", "{\"message\": "
                + "\"easy Korean noodle soup, no pork, for 2 under $90\"}", 200));
        String second = send("customer1", "{\"criteria\": "
                + first.get("criteria") + "}", 200);

        assertEquals(first.get("criteria"),
                JSON.readTree(second).get("criteria"));
        assertEquals(first.get("results"), JSON.readTree(second).get("results"));
    }

    private String send(String user, String body, int expected) throws Exception
    {
        var request = post("/chef/discover")
                .contentType(MediaType.APPLICATION_JSON).content(body);

        if (user != null)
        {
            request.header("Authorization", "Bearer " + tokenProvider.createToken(
                    new UsernamePasswordAuthenticationToken(user, null,
                            List.of(new SimpleGrantedAuthority("ROLE_USER"))),
                    false));
        }

        var response = mockMvc.perform(request).andReturn().getResponse();
        assertEquals(expected, response.getStatus());
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    // ==========================================
    // EVIDENCE
    // ==========================================

    @Test
    void queriesAndLatency_shouldStayLow() throws Exception
    {
        prepareIndex();
        fillCart(CUSTOMER, 24, 17);
        long one = countStatements(() -> ask("Ethiopian vegetarian"));
        long all = countStatements(() -> ask("up to 500 minutes"));
        long text = countStatements(() -> ask("cozy"));
        LOG.info("EVIDENCE chef statements: one recipe={} all recipes={} "
                + "with text={}", one, all, text);
        assertEquals(one, all);

        String body = "{\"message\": \"dinner for 4 within 90 minutes\", "
                + "\"limit\": 10}";
        List<Double> times = new ArrayList<>();

        for (int i = 0; i < 130; i++)
        {
            long start = System.nanoTime();
            send("customer1", body, 200);

            if (i >= 30)
            {
                times.add((System.nanoTime() - start) / 1e6);
            }
        }

        Collections.sort(times);
        LOG.info("EVIDENCE chef latency ms without AI: median={} p95={} max={}",
                times.get(50), times.get(95), times.get(99));
        assertTrue(times.get(95) < 300, "p95 was " + times.get(95));
    }
}
