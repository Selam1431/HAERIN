-- Added on top of the real seed in the disposable MySQL container only.
-- IDs start at 100 so they never collide with seeded rows.

INSERT INTO countries (country_id, iso_code, name, cuisine_name, latitude, longitude) VALUES
    (100, 'PE', 'Peru', 'Peruvian', -9.19000, -75.01500);

INSERT INTO products (product_id, name, price, category_id, stock) VALUES
    (100, 'Rice Flour 500g', 3.00, 3, 50),
    (101, 'Rice Flour 1kg', 5.00, 3, 50),
    (102, 'Rice Flour 1kg Other Brand', 5.00, 3, 50),
    -- Linked to the salt staple only while a staple test runs
    (103, 'Sea Salt 5g', 1.25, 3, 50);

INSERT INTO ingredients (ingredient_id, name, base_unit, is_staple) VALUES
    (100, 'Perilla leaf', 'EACH', 0),
    (101, 'Rice flour', 'G', 0);

INSERT INTO product_packages (product_id, ingredient_id, package_quantity) VALUES
    (100, 101, 500.00),
    (101, 101, 1000.00),
    (102, 101, 1000.00);

INSERT INTO recipes (recipe_id, country_id, slug, name, description, servings, prep_minutes, cook_minutes, difficulty, is_published) VALUES
    (100, 1, 'hidden-stew', 'Hidden Stew', 'Unpublished', 4, 1, 1, 'EASY', 0),
    (101, 1, 'fixture-feast', '100% Fixture_Feast', 'Covers cases missing from the seed', 4, 5, 5, 'EASY', 1),
    (102, 1, 'only-staples', 'Only Staples', 'Nothing to buy', 4, 1, 1, 'EASY', 1);

INSERT INTO recipe_ingredients (recipe_id, ingredient_id, display_quantity, display_unit, required_quantity, is_optional, sort_order) VALUES
    (100, 10, 1, 'clove', 5.00, 0, 1),
    (101, 101, 8, 'cups', 1000.00, 0, 1),
    (101, 10, 32, 'cloves', 160.00, 0, 2),
    (101, 13, 1, 'bunch', 50.00, 1, 3),
    (101, 100, 8, 'leaves', 8.00, 0, 4),
    (101, 47, 1, 'tsp', 6.00, 0, 5),
    (102, 47, 1, 'tsp', 6.00, 0, 1);

INSERT INTO recipe_steps (recipe_id, step_number, instruction, timer_seconds) VALUES
    (100, 1, 'Secret instruction', NULL);

INSERT INTO media_assets (recipe_id, country_id, kind, role, status, url, alt_text, source_url, author, license) VALUES
    (1, NULL, 'IMAGE', 'GALLERY', 'READY', '/ready/bibimbap.jpg', 'Bibimbap', 'https://example.com/a', 'Author', 'CC0'),
    (NULL, 1, 'IMAGE', 'HERO', 'READY', '/ready/korea.jpg', 'Korea', 'https://example.com/b', 'Author', 'CC0');
