-- Fixtures for the H2 repository tests. Covers cases the real seed lacks.

INSERT INTO countries (country_id, iso_code, name, cuisine_name, latitude, longitude, headline, description) VALUES
    (1, 'KR', 'South Korea', 'Korean', 36.50000, 127.80000, 'Fire and balance', 'Korean food'),
    (2, 'IT', 'Italy', 'Italian', 42.80000, 12.60000, NULL, NULL),
    (3, 'PE', 'Peru', 'Peruvian', -9.19000, -75.01500, 'No published recipes', NULL);

INSERT INTO media_assets (media_asset_id, country_id, kind, role, status, url, alt_text, source_url, author, license, sort_order) VALUES
    (1, 1, 'IMAGE', 'GALLERY', 'READY', '/kr-2.jpg', 'Second', 'https://example.com/2', 'Author', 'CC0', 2),
    (2, 1, 'IMAGE', 'HERO', 'READY', '/kr-1.jpg', 'First', 'https://example.com/1', 'Author', 'CC0', 1),
    (3, 1, 'VIDEO', 'COOKING', 'PLANNED', '/kr-planned.mp4', 'Planned', NULL, NULL, NULL, 1),
    (4, 2, 'IMAGE', 'HERO', 'READY', '/it.jpg', 'Italy', 'https://example.com/3', 'Author', 'CC0', 1);

INSERT INTO recipes (recipe_id, country_id, slug, name, local_name, description, story, servings, prep_minutes, cook_minutes, rest_minutes, difficulty, spice_level, is_published) VALUES
    (1, 1, 'bibimbap', 'Bibimbap', '비빔밥', 'Warm rice with beef', 'Means mixed rice', 4, 20, 30, 0, 'MEDIUM', 2, TRUE),
    (2, 1, 'tteokbokki', 'Tteokbokki', NULL, 'Chewy rice cakes', NULL, 3, 10, 20, 0, 'EASY', 3, TRUE),
    (3, 2, 'carbonara', 'Carbonara', NULL, 'Silky egg sauce', NULL, 4, 10, 25, 0, 'MEDIUM', 0, TRUE),
    (4, 2, 'secret-soup', 'Secret Soup', NULL, 'Unpublished rice draft', NULL, 4, 1, 1, 0, 'EASY', 0, FALSE),
    (5, 2, 'rye-bread', '100% Rye_Bread!', NULL, 'Dense loaf', NULL, 2, 10, 20, 90, 'HARD', 0, TRUE),
    (6, 2, 'carbonara-2', 'Carbonara', NULL, 'Same name, different recipe', NULL, 4, 10, 25, 0, 'MEDIUM', 0, TRUE);

INSERT INTO ingredient_tags (ingredient_id, tag) VALUES
    (1, 'EGG'), (2, 'MEAT'), (2, 'BEEF'), (3, 'SOY'), (3, 'GLUTEN'), (6, 'SESAME');

-- IDs deliberately do not follow sort_order.
INSERT INTO recipe_ingredients (recipe_ingredient_id, recipe_id, ingredient_id, display_quantity, display_unit, required_quantity, preparation, is_optional, sort_order) VALUES
    (1, 1, 4, 0.50, 'tsp', 3.00, NULL, FALSE, 5),
    (2, 1, 2, 300.00, 'g', 300.00, 'thinly sliced', FALSE, 1),
    (3, 1, 1, 4.00, 'whole', 4.00, NULL, FALSE, 2),
    (4, 1, 3, 4.00, 'tbsp', 72.00, NULL, FALSE, 3),
    (5, 1, 5, 2.00, 'sheets', 2.00, 'crushed', FALSE, 4),
    (6, 1, 6, 1.00, 'tbsp', 9.00, 'toasted', TRUE, 6),
    (7, 2, 3, 3.00, 'tbsp', 54.00, NULL, FALSE, 1),
    (8, 2, 1, 3.00, 'whole', 3.00, NULL, FALSE, 2),
    (9, 3, 1, 4.00, 'whole', 4.00, NULL, FALSE, 1),
    (10, 4, 2, 100.00, 'g', 100.00, NULL, FALSE, 1),
    (11, 5, 4, 1.00, 'tsp', 6.00, NULL, FALSE, 1);

INSERT INTO media_assets (media_asset_id, recipe_id, kind, role, status, url, alt_text, source_url, author, license, sort_order) VALUES
    (5, 1, 'IMAGE', 'HERO', 'READY', '/bibimbap.jpg', 'Bibimbap', 'https://example.com/4', 'Author', 'CC0', 1),
    (6, 1, 'VIDEO', 'COOKING', 'PLANNED', '/planned.mp4', 'Planned', NULL, NULL, NULL, 2),
    (7, 2, 'IMAGE', 'HERO', 'PLANNED', '/planned.jpg', 'Planned', NULL, NULL, NULL, 1);

INSERT INTO ingredients (ingredient_id, name, base_unit, is_staple) VALUES
    (1, 'Egg', 'EACH', FALSE), (2, 'Ground beef', 'G', FALSE), (3, 'Gochujang', 'G', FALSE),
    (4, 'Salt', 'G', TRUE), (5, 'Nori', 'EACH', FALSE), (6, 'Sesame seed', 'G', FALSE);

INSERT INTO products (product_id, name, price, category_id, stock, featured, image_url) VALUES
    (1, 'Eggs 12ct', 3.99, 1, 10, FALSE, 'eggs.jpg'), (2, 'Beef 1kg', 14.99, 1, 0, FALSE, NULL),
    (3, 'Beef 500g', 7.99, 1, 5, FALSE, NULL), (4, 'Unlinked product', 1.00, 1, 5, FALSE, NULL);

INSERT INTO product_packages (product_id, ingredient_id, package_quantity) VALUES
    (1, 1, 12.00), (2, 2, 1000.00), (3, 2, 500.00);

-- Inserted out of order on purpose
INSERT INTO recipe_steps (recipe_step_id, recipe_id, step_number, instruction, timer_seconds) VALUES
    (1, 1, 3, 'Serve', NULL), (2, 1, 1, 'Simmer the rice', 900), (3, 1, 2, 'Brown the beef', 420),
    (4, 2, 1, 'Other recipe', NULL);
