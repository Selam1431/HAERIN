-- ======================================================================
-- Read-only check of the main food_store database. Changes nothing.
-- Run as an administrator right after loading 02_seed.sql, before anyone
-- registers. Later, account, cart and catalog counts will naturally differ.
-- Every row should say PASS.
-- ======================================================================

SELECT check_name, expected, actual, IF(expected = actual, 'PASS', 'FAIL') AS result
FROM (
    SELECT 'tables' AS check_name, 15 AS expected, (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'food_store' AND table_type = 'BASE TABLE') AS actual
    UNION ALL SELECT 'foreign keys' AS check_name, 17 AS expected, (SELECT COUNT(*) FROM information_schema.table_constraints WHERE table_schema = 'food_store' AND constraint_type = 'FOREIGN KEY') AS actual
    UNION ALL SELECT 'check constraints' AS check_name, 24 AS expected, (SELECT COUNT(*) FROM information_schema.table_constraints WHERE table_schema = 'food_store' AND constraint_type = 'CHECK') AS actual
    UNION ALL SELECT 'categories' AS check_name, 3 AS expected, (SELECT COUNT(*) FROM food_store.categories) AS actual
    UNION ALL SELECT 'products' AS check_name, 45 AS expected, (SELECT COUNT(*) FROM food_store.products) AS actual
    UNION ALL SELECT 'product_packages' AS check_name, 45 AS expected, (SELECT COUNT(*) FROM food_store.product_packages) AS actual
    UNION ALL SELECT 'countries' AS check_name, 6 AS expected, (SELECT COUNT(*) FROM food_store.countries) AS actual
    UNION ALL SELECT 'ingredients' AS check_name, 50 AS expected, (SELECT COUNT(*) FROM food_store.ingredients) AS actual
    UNION ALL SELECT 'recipes' AS check_name, 12 AS expected, (SELECT COUNT(*) FROM food_store.recipes) AS actual
    UNION ALL SELECT 'recipe_ingredients' AS check_name, 115 AS expected, (SELECT COUNT(*) FROM food_store.recipe_ingredients) AS actual
    UNION ALL SELECT 'recipe_steps' AS check_name, 67 AS expected, (SELECT COUNT(*) FROM food_store.recipe_steps) AS actual
    UNION ALL SELECT 'media_assets' AS check_name, 36 AS expected, (SELECT COUNT(*) FROM food_store.media_assets) AS actual
    UNION ALL SELECT 'user accounts (none loaded)' AS check_name, 0 AS expected, (SELECT COUNT(*) FROM food_store.users) AS actual
    UNION ALL SELECT 'cart rows (none loaded)' AS check_name, 0 AS expected, (SELECT COUNT(*) FROM food_store.shopping_cart) AS actual
    UNION ALL SELECT 'leftover seed procedures' AS check_name, 0 AS expected, (SELECT COUNT(*) FROM information_schema.routines WHERE routine_schema = 'food_store') AS actual
    UNION ALL SELECT 'Korean text stored correctly' AS check_name, 1 AS expected, (SELECT COUNT(*) FROM food_store.recipes WHERE slug = 'bibimbap' AND HEX(local_name) = 'EBB984EBB994EBB0A5') AS actual
    UNION ALL SELECT 'Amharic text stored correctly' AS check_name, 1 AS expected, (SELECT COUNT(*) FROM food_store.recipes WHERE slug = 'doro-wat' AND HEX(local_name) = 'E18BB6E188AE20E18B88E18CA5') AS actual
) AS checks;
