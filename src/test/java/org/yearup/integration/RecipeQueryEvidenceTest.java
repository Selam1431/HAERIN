package org.yearup.integration;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.yearup.models.dto.ShopRecipeRequestDto;
import org.yearup.service.RecipeCartService;
import org.yearup.service.ShoppingCartService;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

// Records measured statement counts and MySQL's plans. The seed is small, so
// these prove query shape and index use, not response times at scale.
class RecipeQueryEvidenceTest extends RecipeMySqlTestBase
{
    private static final Logger LOG =
            LoggerFactory.getLogger(RecipeQueryEvidenceTest.class);

    private static final int RAMEN = 7;

    @Autowired
    private RecipeCartService recipeCartService;

    @Autowired
    private ShoppingCartService shoppingCartService;

    private long countRecipeAddition(int recipeId)
    {
        return countStatements(() -> recipeCartService.addRecipeToCart(
                CUSTOMER, recipeId, new ShopRecipeRequestDto(null, null, null, null)));
    }

    @Test
    void shopTheRecipe_shouldUseSixReadsPlusOneWritePerProduct()
    {
        // Ramen has nine products: nine inserts, then nine updates.
        long inserts = countRecipeAddition(RAMEN);
        long updates = countRecipeAddition(RAMEN);

        // The same ten packages through the existing single-product method
        jdbcTemplate.update("DELETE FROM shopping_cart");
        List<Integer> packages = List.of(4, 10, 11, 12, 17, 25, 29, 33, 42, 42);
        long oneByOne = countStatements(() -> packages.forEach(
                productId -> shoppingCartService.addProduct(
                        CUSTOMER, productId)));

        LOG.info("EVIDENCE statements: batch insert={}, batch update={}, "
                + "one by one={}", inserts, updates, oneByOne);

        assertEquals(6 + 9, inserts);
        assertEquals(6 + 9, updates);
        assertTrue(oneByOne > inserts);
    }

    @Test
    void childLookups_shouldUseExistingIndexes()
    {
        Map<String, String> queries = Map.of(
                "ingredients", """
                        SELECT * FROM recipe_ingredients ri
                        JOIN ingredients i ON i.ingredient_id = ri.ingredient_id
                        WHERE ri.recipe_id = 1 ORDER BY ri.sort_order""",
                "steps", """
                        SELECT * FROM recipe_steps
                        WHERE recipe_id = 1 ORDER BY step_number""",
                "cart", """
                        SELECT * FROM shopping_cart WHERE user_id = 1""",
                "media", """
                        SELECT * FROM media_assets
                        WHERE recipe_id = 1 AND status = 'READY'""");

        // MySQL may rightly scan an empty table, depending on when it last
        // counted the rows. So fill the carts and count them now.
        jdbcTemplate.update("""
                INSERT INTO users (username, hashed_password, role)
                SELECT CONCAT('plan-', product_id), 'none', 'ROLE_USER'
                FROM products""");

        try
        {
            jdbcTemplate.update("""
                    INSERT INTO shopping_cart (user_id, product_id)
                    SELECT u.user_id, p.product_id
                    FROM users u JOIN products p ON p.product_id <= 10""");
            jdbcTemplate.queryForList("ANALYZE TABLE shopping_cart");

            queries.forEach((name, sql) -> explain(name, sql).forEach(row ->
                    assertNotNull(row.get("key"),
                            name + " scans " + row.get("table"))));
        }
        finally
        {
            jdbcTemplate.update("DELETE FROM shopping_cart");
            jdbcTemplate.update("DELETE FROM users WHERE username LIKE 'plan-%'");
        }
    }

    @Test
    void recipeSearch_shouldRecordItsPlan()
    {
        // Logged, not asserted: MySQL may rightly scan such a small table.
        explain("search", """
                SELECT r.recipe_id, r.name, c.name
                FROM recipes r JOIN countries c ON c.country_id = r.country_id
                WHERE r.is_published = 1 AND LOWER(r.name) LIKE '%rice%'
                  AND NOT EXISTS (
                      SELECT 1 FROM recipe_ingredients ri
                      JOIN ingredient_tags t ON t.ingredient_id = ri.ingredient_id
                      WHERE ri.recipe_id = r.recipe_id AND t.tag IN ('PEANUT'))
                ORDER BY r.name, r.recipe_id LIMIT 20""");
        explain("by country", """
                SELECT r.recipe_id FROM recipes r
                JOIN countries c ON c.country_id = r.country_id
                WHERE r.is_published = 1 AND r.country_id = 1
                ORDER BY r.name, r.recipe_id LIMIT 20""");
        explain("offers", """
                SELECT * FROM product_packages pp
                JOIN products p ON p.product_id = pp.product_id
                WHERE pp.ingredient_id IN (4, 10, 11)""");
    }

    private List<Map<String, Object>> explain(String name, String sql)
    {
        List<Map<String, Object>> plan =
                jdbcTemplate.queryForList("EXPLAIN " + sql);

        plan.forEach(row -> LOG.info("EVIDENCE explain {}: table={} type={} "
                        + "key={} rows={} extra={}", name, row.get("table"),
                row.get("type"), row.get("key"), row.get("rows"),
                row.get("Extra")));

        return plan;
    }
}
