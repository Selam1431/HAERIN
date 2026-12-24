-- ======================================================================
-- food_store : 02_seed.sql
-- Run once, after 01_schema.sql, on an empty schema.
--
-- 3 categories, 45 products, 6 countries, 50 ingredients, 12 recipes.
--
-- FAILS SAFELY: the whole load runs inside one stored procedure. On any error
-- it rolls everything back and reports the error, even in a tool that keeps
-- going after errors. Row counts are checked before COMMIT. Running it twice
-- fails on duplicate keys and changes nothing.
--
-- No user accounts are created here. See dev/dev_accounts.sql.
--
-- The database name appears in backticks ONLY in the USE statement, so
-- the test setup can retarget this file. See TEST_DATABASE_PLAN.md.
--
-- Prices and stock are sample data. image_url values and every media_assets
-- row are planned file names, not confirmed files.
--
-- KEEP THESE TRUE, the instructor's Insomnia tests depend on them:
--   * exactly 3 categories
--   * product 1 is in category 1; products 1 and 5 are in stock
--   * exactly one category 3 product is priced from 80 to 90 (saffron)
--   * at least one product is not featured
-- The tests overwrite product 1, so no recipe uses it.
--
-- Conversions used for required_quantity:
--   1 tbsp = 15 ml, 1 tsp = 5 ml for liquids
--   grams per tbsp: gochujang 18, butter 14, sugar 12.5, cornstarch 8,
--                   taco spice blend 8, berbere 7, salt 18
--   grams per tsp : salt 6, instant yeast 3, black pepper 2.3
--   garlic clove 5 g, scallion stalk 15 g
-- ======================================================================

SET NAMES utf8mb4;

USE `food_store`;

-- Reject bad values instead of silently truncating them.
SET SESSION sql_mode = CONCAT(@@SESSION.sql_mode, ',STRICT_ALL_TABLES');

DROP PROCEDURE IF EXISTS load_food_store_seed;

DELIMITER $$
CREATE PROCEDURE load_food_store_seed()
BEGIN
DECLARE EXIT HANDLER FOR SQLEXCEPTION
BEGIN
    ROLLBACK;
    RESIGNAL;
END;

START TRANSACTION;

INSERT INTO categories (category_id, name, description) VALUES
    (1, 'Fresh Market', 'Meat, vegetables, herbs and fruit for international cooking.'),
    (2, 'Dairy, Eggs & Chilled', 'Eggs, butter, cheese and chilled specialties such as rice cakes and injera.'),
    (3, 'World Pantry', 'Grains, noodles, sauces, spices and staples from around the world.');

-- Products: Fresh Market (16)
INSERT INTO products (product_id, name, price, category_id, description, subcategory, image_url, stock, featured) VALUES
    (1, 'Organic Bananas', 3.99, 1, 'Bunch of six ripe organic bananas.', 'Fruit', 'bananas.jpg', 100, 1),
    (2, 'Chicken Thighs 1kg', 9.99, 1, 'Boneless, skinless chicken thighs that stay juicy in stews and stir-fries.', 'Meat', 'chicken-thighs.jpg', 50, 1),
    (3, 'Ground Beef 500g', 7.99, 1, 'Freshly ground beef for bibimbap and tacos.', 'Meat', 'ground-beef.jpg', 50, 0),
    (4, 'Ground Pork 500g', 5.99, 1, 'Freshly ground pork for dumplings and ramen.', 'Meat', 'ground-pork.jpg', 45, 0),
    (5, 'Red Onions 1kg', 2.99, 1, 'Red onions, the slow-cooked base of Ethiopian stews.', 'Vegetables', 'red-onions.jpg', 80, 0),
    (6, 'Pancetta 200g', 6.99, 1, 'Cured Italian pork belly, cut for carbonara.', 'Meat', 'pancetta.jpg', 30, 0),
    (7, 'Carrots 500g', 2.79, 1, 'Sweet, crunchy carrots.', 'Vegetables', 'carrots.jpg', 90, 0),
    (8, 'Napa Cabbage 900g', 3.49, 1, 'Tender napa cabbage for dumpling fillings.', 'Vegetables', 'napa-cabbage.jpg', 40, 0),
    (9, 'Fresh Spinach 250g', 2.99, 1, 'Washed spinach leaves.', 'Vegetables', 'spinach.jpg', 60, 0),
    (10, 'Fresh Garlic 150g', 1.79, 1, 'Three bulbs of aromatic garlic.', 'Aromatics', 'garlic.jpg', 120, 1),
    (11, 'Fresh Ginger 150g', 1.99, 1, 'Fragrant fresh ginger root.', 'Aromatics', 'ginger.jpg', 90, 0),
    (12, 'Scallions 120g', 1.49, 1, 'Bunch of about eight scallions.', 'Aromatics', 'scallions.jpg', 90, 0),
    (13, 'Fresh Cilantro 50g', 1.99, 1, 'Bright, citrusy cilantro.', 'Herbs', 'cilantro.jpg', 60, 0),
    (14, 'Fresh Basil 30g', 2.49, 1, 'Sweet basil leaves for finishing pizza.', 'Herbs', 'basil.jpg', 45, 0),
    (15, 'Limes 6ct', 3.99, 1, 'Six juicy limes.', 'Fruit', 'limes.jpg', 60, 0),
    (16, 'Avocados 4ct', 6.99, 1, 'Four ripe Hass avocados.', 'Fruit', 'avocados.jpg', 70, 1);

-- Products: Dairy, Eggs & Chilled (7)
INSERT INTO products (product_id, name, price, category_id, description, subcategory, image_url, stock, featured) VALUES
    (17, 'Large Eggs 12ct', 3.99, 2, 'One dozen large free-range eggs.', 'Eggs', 'large-eggs.jpg', 80, 0),
    (18, 'Unsalted Butter 250g', 4.79, 2, 'Unsalted butter for cooking and for homemade spiced butter.', 'Dairy', 'butter.jpg', 70, 0),
    (19, 'Fresh Mozzarella 250g', 4.49, 2, 'Soft fresh mozzarella that melts beautifully on pizza.', 'Cheese', 'mozzarella.jpg', 40, 1),
    (20, 'Pecorino Romano 200g', 8.99, 2, 'Sharp, salty sheep''s milk cheese from Italy.', 'Cheese', 'pecorino-romano.jpg', 30, 1),
    (21, 'Dumpling Wrappers 40ct', 3.99, 2, 'Forty thin round wheat wrappers.', 'Chilled', 'dumpling-wrappers.jpg', 50, 0),
    (22, 'Korean Rice Cakes 500g', 5.49, 2, 'Chewy cylinder rice cakes (tteok) for tteokbokki.', 'Chilled', 'korean-rice-cakes.jpg', 45, 1),
    (23, 'Injera 5ct', 6.99, 2, 'Five soft, tangy Ethiopian flatbreads. Contains wheat.', 'Chilled', 'injera.jpg', 35, 1);

-- Products: World Pantry (22)
INSERT INTO products (product_id, name, price, category_id, description, subcategory, image_url, stock, featured) VALUES
    (24, 'Jasmine Rice 2.25kg', 6.99, 3, 'Fragrant long-grain jasmine rice.', 'Grains & Noodles', 'jasmine-rice.jpg', 60, 1),
    (25, 'Ramen Noodles 400g', 3.99, 3, 'Springy wheat noodles, four portions.', 'Grains & Noodles', 'ramen-noodles.jpg', 100, 1),
    (26, 'Spaghetti 500g', 2.49, 3, 'Italian durum wheat spaghetti.', 'Grains & Noodles', 'spaghetti.jpg', 80, 0),
    (27, '00 Flour 1kg', 4.99, 3, 'Finely milled Italian flour for pizza dough.', 'Baking', '00-flour.jpg', 50, 0),
    (28, 'Corn Tortillas 12ct', 3.49, 3, 'Twelve soft corn tortillas.', 'Bread', 'corn-tortillas.jpg', 70, 0),
    (29, 'Soy Sauce 500ml', 4.49, 3, 'Naturally brewed soy sauce.', 'Sauces', 'soy-sauce.jpg', 90, 1),
    (30, 'Toasted Sesame Oil 250ml', 6.99, 3, 'Nutty toasted sesame oil.', 'Oils & Vinegars', 'sesame-oil.jpg', 50, 0),
    (31, 'Gochujang 500g', 6.99, 3, 'Fermented Korean chili paste: sweet, savory and spicy.', 'Sauces', 'gochujang.jpg', 55, 1),
    (32, 'Rice Vinegar 350ml', 3.99, 3, 'Mild, lightly sweet rice vinegar.', 'Oils & Vinegars', 'rice-vinegar.jpg', 55, 0),
    (33, 'Mirin 300ml', 5.49, 3, 'Sweet Japanese rice wine for glazes and broths.', 'Sauces', 'mirin.jpg', 45, 0),
    (34, 'Extra Virgin Olive Oil 500ml', 12.99, 3, 'Cold-pressed extra virgin olive oil.', 'Oils & Vinegars', 'olive-oil.jpg', 40, 1),
    (35, 'Dried Red Chiles 100g', 3.99, 3, 'Whole dried chiles for Sichuan-style cooking.', 'Spices', 'dried-red-chiles.jpg', 60, 0),
    (36, 'Berbere Spice 100g', 7.49, 3, 'Warm Ethiopian blend of chile, fenugreek and spices.', 'Spices', 'berbere.jpg', 50, 1),
    (37, 'Taco Spice Blend 60g', 2.99, 3, 'Chile, cumin, oregano and salt.', 'Spices', 'taco-spice-blend.jpg', 65, 0),
    (38, 'Roasted Peanuts 300g', 3.99, 3, 'Unsalted roasted peanuts.', 'Nuts', 'roasted-peanuts.jpg', 60, 0),
    (39, 'Red Lentils 900g', 4.49, 3, 'Quick-cooking split red lentils.', 'Beans & Lentils', 'red-lentils.jpg', 70, 0),
    (40, 'Black Beans 400g Can', 1.99, 3, 'Ready-to-use black beans. 400 g can, about 240 g drained.', 'Beans & Lentils', 'black-beans.jpg', 100, 0),
    (41, 'Crushed Tomatoes 400g', 2.79, 3, 'Crushed tomatoes for sauces. 400 g can.', 'Canned', 'crushed-tomatoes.jpg', 90, 0),
    (42, 'Chicken Broth 950ml', 3.49, 3, 'Low-sodium chicken broth.', 'Canned', 'chicken-broth.jpg', 80, 0),
    (43, 'Cornstarch 450g', 2.49, 3, 'Fine cornstarch for glossy sauces and crisp coatings.', 'Baking', 'cornstarch.jpg', 75, 0),
    (44, 'Instant Yeast 21g', 2.49, 3, 'Three 7 g sachets of instant yeast.', 'Baking', 'instant-yeast.jpg', 60, 0),
    (45, 'Reserve Saffron 5g', 84.99, 3, 'Hand-harvested premium saffron threads.', 'Spices', 'saffron.jpg', 15, 1);

-- Ingredients 1-45 match products 1-45. The last five are staples we do not sell and must not assume the customer has.
INSERT INTO ingredients (ingredient_id, name, base_unit, is_staple) VALUES
    (1, 'Banana', 'EACH', 0),
    (2, 'Chicken thigh', 'G', 0),
    (3, 'Ground beef', 'G', 0),
    (4, 'Ground pork', 'G', 0),
    (5, 'Red onion', 'G', 0),
    (6, 'Pancetta', 'G', 0),
    (7, 'Carrot', 'G', 0),
    (8, 'Napa cabbage', 'G', 0),
    (9, 'Spinach', 'G', 0),
    (10, 'Garlic', 'G', 0),
    (11, 'Ginger', 'G', 0),
    (12, 'Scallion', 'G', 0),
    (13, 'Cilantro', 'G', 0),
    (14, 'Basil', 'G', 0),
    (15, 'Lime', 'EACH', 0),
    (16, 'Avocado', 'EACH', 0),
    (17, 'Egg', 'EACH', 0),
    (18, 'Butter', 'G', 0),
    (19, 'Mozzarella', 'G', 0),
    (20, 'Pecorino Romano', 'G', 0),
    (21, 'Dumpling wrapper', 'EACH', 0),
    (22, 'Korean rice cake', 'G', 0),
    (23, 'Injera', 'EACH', 0),
    (24, 'Jasmine rice', 'G', 0),
    (25, 'Ramen noodle', 'G', 0),
    (26, 'Spaghetti', 'G', 0),
    (27, '00 flour', 'G', 0),
    (28, 'Corn tortilla', 'EACH', 0),
    (29, 'Soy sauce', 'ML', 0),
    (30, 'Toasted sesame oil', 'ML', 0),
    (31, 'Gochujang', 'G', 0),
    (32, 'Rice vinegar', 'ML', 0),
    (33, 'Mirin', 'ML', 0),
    (34, 'Olive oil', 'ML', 0),
    (35, 'Dried red chile', 'G', 0),
    (36, 'Berbere', 'G', 0),
    (37, 'Taco spice blend', 'G', 0),
    (38, 'Roasted peanut', 'G', 0),
    (39, 'Red lentil', 'G', 0),
    (40, 'Black bean', 'G', 0),
    (41, 'Crushed tomato', 'G', 0),
    (42, 'Chicken broth', 'ML', 0),
    (43, 'Cornstarch', 'G', 0),
    (44, 'Instant yeast', 'G', 0),
    (45, 'Saffron', 'G', 0),
    (46, 'Water', 'ML', 1),
    (47, 'Salt', 'G', 1),
    (48, 'Black pepper', 'G', 1),
    (49, 'Sugar', 'G', 1),
    (50, 'Neutral oil', 'ML', 1);

-- Preference tags only, not allergen data. Gochujang and injera are tagged GLUTEN because they often contain wheat.
INSERT INTO ingredient_tags (ingredient_id, tag) VALUES
    (2, 'MEAT'),
    (2, 'POULTRY'),
    (3, 'MEAT'),
    (3, 'BEEF'),
    (4, 'MEAT'),
    (4, 'PORK'),
    (6, 'MEAT'),
    (6, 'PORK'),
    (17, 'EGG'),
    (18, 'DAIRY'),
    (19, 'DAIRY'),
    (20, 'DAIRY'),
    (20, 'ANIMAL_RENNET'),
    (21, 'GLUTEN'),
    (23, 'GLUTEN'),
    (25, 'GLUTEN'),
    (26, 'GLUTEN'),
    (27, 'GLUTEN'),
    (29, 'SOY'),
    (29, 'GLUTEN'),
    (30, 'SESAME'),
    (31, 'SOY'),
    (31, 'GLUTEN'),
    (33, 'ALCOHOL'),
    (38, 'PEANUT'),
    (42, 'MEAT'),
    (42, 'POULTRY');

-- Usable amount in one package, in the ingredient's base unit (G, ML or EACH). Black beans: 240 g drained from a 400 g can.
INSERT INTO product_packages (product_id, ingredient_id, package_quantity) VALUES
    (1, 1, 6.00),
    (2, 2, 1000.00),
    (3, 3, 500.00),
    (4, 4, 500.00),
    (5, 5, 1000.00),
    (6, 6, 200.00),
    (7, 7, 500.00),
    (8, 8, 900.00),
    (9, 9, 250.00),
    (10, 10, 150.00),
    (11, 11, 150.00),
    (12, 12, 120.00),
    (13, 13, 50.00),
    (14, 14, 30.00),
    (15, 15, 6.00),
    (16, 16, 4.00),
    (17, 17, 12.00),
    (18, 18, 250.00),
    (19, 19, 250.00),
    (20, 20, 200.00),
    (21, 21, 40.00),
    (22, 22, 500.00),
    (23, 23, 5.00),
    (24, 24, 2250.00),
    (25, 25, 400.00),
    (26, 26, 500.00),
    (27, 27, 1000.00),
    (28, 28, 12.00),
    (29, 29, 500.00),
    (30, 30, 250.00),
    (31, 31, 500.00),
    (32, 32, 350.00),
    (33, 33, 300.00),
    (34, 34, 500.00),
    (35, 35, 100.00),
    (36, 36, 100.00),
    (37, 37, 60.00),
    (38, 38, 300.00),
    (39, 39, 900.00),
    (40, 40, 240.00),
    (41, 41, 400.00),
    (42, 42, 950.00),
    (43, 43, 450.00),
    (44, 44, 21.00),
    (45, 45, 5.00);

INSERT INTO countries (country_id, iso_code, name, cuisine_name, latitude, longitude, headline, description) VALUES
    (1, 'KR', 'South Korea', 'Korean', 36.50000, 127.80000, 'Fire, ferment and balance', 'Bold fermented sauces, bright vegetables and rice shared around the table.'),
    (2, 'CN', 'China', 'Chinese', 35.00000, 103.00000, 'A thousand kitchens, one wok', 'A vast family of regional cuisines, from Sichuan heat to northern dumplings.'),
    (3, 'ET', 'Ethiopia', 'Ethiopian', 9.10000, 40.50000, 'Slow stews, shared by hand', 'Deeply spiced stews served on injera and eaten together from one platter.'),
    (4, 'JP', 'Japan', 'Japanese', 36.20000, 138.30000, 'Precision and quiet depth', 'Clear broths, glossy glazes and careful technique.'),
    (5, 'IT', 'Italy', 'Italian', 42.80000, 12.60000, 'Few ingredients, nothing to hide', 'Regional cooking that depends on excellent ingredients and restraint.'),
    (6, 'MX', 'Mexico', 'Mexican', 23.60000, -102.50000, 'Corn, chile and lime', 'Layered chiles, fresh corn tortillas and bright citrus.');

INSERT INTO recipes (recipe_id, country_id, slug, name, local_name, description, story, servings, prep_minutes, cook_minutes, rest_minutes, difficulty, spice_level, is_published) VALUES
    (1, 1, 'bibimbap', 'Bibimbap', '비빔밥', 'Warm rice topped with seasoned beef, vegetables, a fried egg and spicy gochujang.', 'The name means mixed rice. Everything is arranged beautifully, then stirred together just before eating.', 4, 20, 30, 0, 'MEDIUM', 2, 1),
    (2, 1, 'tteokbokki', 'Tteokbokki', '떡볶이', 'Chewy rice cakes simmered in a glossy, sweet and spicy gochujang sauce.', 'A much-loved Korean street food. This version uses water in place of the traditional anchovy stock.', 3, 10, 20, 0, 'EASY', 3, 1),
    (3, 2, 'kung-pao-chicken', 'Kung Pao Chicken', '宫保鸡丁', 'Tender chicken, toasted chiles and crunchy peanuts in a sweet, sour and savory sauce.', 'A Sichuan classic. Traditional versions also use Sichuan peppercorns for their numbing tingle.', 4, 20, 15, 0, 'MEDIUM', 3, 1),
    (4, 2, 'pork-dumplings', 'Pork Dumplings', '猪肉饺子', 'Crisp-bottomed dumplings filled with juicy pork, cabbage and ginger.', 'Families often fold dumplings together, especially around the Lunar New Year in northern China.', 4, 45, 25, 0, 'MEDIUM', 0, 1),
    (5, 3, 'doro-wat', 'Doro Wat', 'ዶሮ ወጥ', 'Rich chicken stew with berbere, slow-cooked onions and boiled eggs, served on injera.', 'A celebration dish built on patiently cooked onions. It is traditionally made with bone-in chicken and niter kibbeh, a spiced clarified butter.', 4, 30, 95, 0, 'HARD', 4, 1),
    (6, 3, 'misir-wat', 'Misir Wat', 'ምስር ወጥ', 'Silky red lentils simmered with onions, garlic and warm berbere spice.', 'A staple of Ethiopian fasting days, when many people avoid animal products.', 4, 10, 45, 0, 'EASY', 3, 1),
    (7, 4, 'shoyu-ramen', 'Shoyu Ramen', '醤油ラーメン', 'Springy noodles in a savory soy broth with ground pork and a soft egg.', 'Shoyu means soy sauce, one of the classic ramen seasonings. This is a quick home-style version.', 4, 15, 25, 0, 'MEDIUM', 0, 1),
    (8, 4, 'chicken-teriyaki', 'Chicken Teriyaki', '鶏の照り焼き', 'Pan-seared chicken in a shiny sweet soy glaze over steamed rice.', 'Teri refers to shine and yaki to grilling or searing: the glaze should gleam.', 4, 10, 25, 0, 'EASY', 0, 1),
    (9, 5, 'carbonara', 'Spaghetti alla Carbonara', NULL, 'Spaghetti in a silky sauce of eggs, Pecorino Romano, crisp pork and black pepper.', 'A Roman favorite made without cream. Guanciale is the traditional cut; pancetta is a widely used stand-in.', 4, 10, 25, 0, 'MEDIUM', 0, 1),
    (10, 5, 'margherita-pizza', 'Margherita Pizza', 'Pizza Margherita', 'A blistered crust with tomato, fresh mozzarella and basil.', 'Naples'' most famous pizza, in the red, white and green of the Italian flag.', 4, 20, 25, 90, 'MEDIUM', 0, 1),
    (11, 6, 'beef-tacos', 'Beef Tacos', 'Tacos de carne molida', 'Warm corn tortillas filled with spiced beef, avocado, cilantro and lime.', 'A quick home-style taco. Ground beef keeps it fast enough for a weeknight.', 4, 10, 15, 0, 'EASY', 2, 1),
    (12, 6, 'chicken-burrito-bowl', 'Chicken Burrito Bowl', NULL, 'Spiced chicken over cilantro-lime rice with black beans and avocado.', 'A modern Mexican-American bowl inspired by burrito fillings.', 4, 15, 20, 0, 'EASY', 2, 1);

-- Bibimbap: ingredients
INSERT INTO recipe_ingredients (recipe_id, ingredient_id, display_quantity, display_unit, required_quantity, preparation, is_optional, sort_order) VALUES
    (1, 24, 300.00, 'g', 300.00, 'rinsed', 0, 1),
    (1, 46, 450.00, 'ml', 450.00, NULL, 0, 2),
    (1, 3, 300.00, 'g', 300.00, NULL, 0, 3),
    (1, 9, 250.00, 'g', 250.00, NULL, 0, 4),
    (1, 7, 150.00, 'g', 150.00, 'cut into matchsticks', 0, 5),
    (1, 17, 4.00, 'whole', 4.00, NULL, 0, 6),
    (1, 31, 4.00, 'tbsp', 72.00, NULL, 0, 7),
    (1, 29, 2.00, 'tbsp', 30.00, NULL, 0, 8),
    (1, 30, 2.00, 'tbsp', 30.00, NULL, 0, 9),
    (1, 10, 3.00, 'cloves', 15.00, 'minced', 0, 10),
    (1, 49, 1.00, 'tbsp', 12.50, NULL, 0, 11),
    (1, 50, 2.00, 'tbsp', 30.00, NULL, 0, 12),
    (1, 47, 0.50, 'tsp', 3.00, NULL, 0, 13);

-- Bibimbap: steps
INSERT INTO recipe_steps (recipe_id, step_number, instruction, timer_seconds) VALUES
    (1, 1, 'Simmer the rice in the water, covered, over low heat until tender. Rest it off the heat for 10 minutes.', 900),
    (1, 2, 'Blanch the spinach for 30 seconds, rinse it in cold water and squeeze it dry. Season with half the salt and a little sesame oil.', 30),
    (1, 3, 'Heat a little of the neutral oil and saute the carrots with the remaining salt until just tender.', 180),
    (1, 4, 'Brown the beef with the garlic, soy sauce and half the sugar until it reaches 71 C / 160 F. Wash your hands and anything the raw beef touched.', 420),
    (1, 5, 'Stir the gochujang with the remaining sugar, the remaining sesame oil and a spoonful of water to make the sauce.', NULL),
    (1, 6, 'Fry the eggs in the remaining neutral oil until the whites are set. Cook the yolks until firm for anyone at higher risk.', 180),
    (1, 7, 'Divide the rice between bowls. Arrange the beef, spinach and carrots on top, add an egg and the sauce, and mix before eating.', NULL);

-- Tteokbokki: ingredients
INSERT INTO recipe_ingredients (recipe_id, ingredient_id, display_quantity, display_unit, required_quantity, preparation, is_optional, sort_order) VALUES
    (2, 22, 500.00, 'g', 500.00, 'separated', 0, 1),
    (2, 46, 600.00, 'ml', 600.00, NULL, 0, 2),
    (2, 31, 3.00, 'tbsp', 54.00, NULL, 0, 3),
    (2, 29, 1.00, 'tbsp', 15.00, NULL, 0, 4),
    (2, 49, 1.50, 'tbsp', 18.75, NULL, 0, 5),
    (2, 10, 2.00, 'cloves', 10.00, 'minced', 0, 6),
    (2, 12, 3.00, 'stalks', 45.00, 'cut into 5 cm lengths', 0, 7),
    (2, 17, 3.00, 'whole', 3.00, NULL, 0, 8);

-- Tteokbokki: steps
INSERT INTO recipe_steps (recipe_id, step_number, instruction, timer_seconds) VALUES
    (2, 1, 'Boil the eggs until the yolks are firm, cool them in cold water and peel them.', 600),
    (2, 2, 'Bring the water to a simmer and whisk in the gochujang, soy sauce, sugar and garlic.', NULL),
    (2, 3, 'Add the rice cakes and simmer, stirring often, until they are soft and the sauce is thick and glossy.', 600),
    (2, 4, 'Stir in the scallions and boiled eggs, warm through for a minute and serve hot.', 60);

-- Kung Pao Chicken: ingredients
INSERT INTO recipe_ingredients (recipe_id, ingredient_id, display_quantity, display_unit, required_quantity, preparation, is_optional, sort_order) VALUES
    (3, 2, 600.00, 'g', 600.00, 'diced', 0, 1),
    (3, 38, 80.00, 'g', 80.00, NULL, 0, 2),
    (3, 35, 10.00, 'g', 10.00, 'halved, seeds shaken out', 0, 3),
    (3, 12, 4.00, 'stalks', 60.00, 'sliced', 0, 4),
    (3, 10, 3.00, 'cloves', 15.00, 'sliced', 0, 5),
    (3, 11, 10.00, 'g', 10.00, 'minced', 0, 6),
    (3, 29, 3.00, 'tbsp', 45.00, NULL, 0, 7),
    (3, 32, 2.00, 'tbsp', 30.00, NULL, 0, 8),
    (3, 43, 1.50, 'tbsp', 12.00, NULL, 0, 9),
    (3, 49, 1.00, 'tbsp', 12.50, NULL, 0, 10),
    (3, 46, 3.00, 'tbsp', 45.00, NULL, 0, 11),
    (3, 50, 2.00, 'tbsp', 30.00, NULL, 0, 12);

-- Kung Pao Chicken: steps
INSERT INTO recipe_steps (recipe_id, step_number, instruction, timer_seconds) VALUES
    (3, 1, 'Toss the chicken with one tablespoon of the soy sauce and one tablespoon of the cornstarch. Leave for 10 minutes, and wash your hands and anything the raw chicken touched.', 600),
    (3, 2, 'Mix the remaining soy sauce and cornstarch with the rice vinegar, sugar and water.', NULL),
    (3, 3, 'Heat the neutral oil in a wok and stir-fry the chiles until they just darken. Take care not to burn them.', 20),
    (3, 4, 'Add the chicken, in two batches if the pan is crowded, and stir-fry until browned and cooked to 74 C / 165 F.', 360),
    (3, 5, 'Add the garlic, ginger and scallions and stir-fry until fragrant.', 45),
    (3, 6, 'Pour in the sauce and toss until glossy. Stir in the peanuts and serve.', 60);

-- Pork Dumplings: ingredients
INSERT INTO recipe_ingredients (recipe_id, ingredient_id, display_quantity, display_unit, required_quantity, preparation, is_optional, sort_order) VALUES
    (4, 21, 40.00, 'whole', 40.00, NULL, 0, 1),
    (4, 4, 350.00, 'g', 350.00, NULL, 0, 2),
    (4, 8, 250.00, 'g', 250.00, 'finely chopped', 0, 3),
    (4, 12, 3.00, 'stalks', 45.00, 'finely chopped', 0, 4),
    (4, 11, 15.00, 'g', 15.00, 'grated', 0, 5),
    (4, 29, 4.00, 'tbsp', 60.00, NULL, 0, 6),
    (4, 30, 1.00, 'tbsp', 15.00, NULL, 0, 7),
    (4, 47, 1.00, 'tsp', 6.00, NULL, 0, 8),
    (4, 50, 2.00, 'tbsp', 30.00, NULL, 0, 9),
    (4, 46, 120.00, 'ml', 120.00, NULL, 0, 10);

-- Pork Dumplings: steps
INSERT INTO recipe_steps (recipe_id, step_number, instruction, timer_seconds) VALUES
    (4, 1, 'Toss the cabbage with the salt, leave for 10 minutes, then squeeze out as much liquid as you can.', 600),
    (4, 2, 'Mix the pork, cabbage, scallions, ginger, sesame oil and half the soy sauce until sticky. Do not taste the raw filling, and wash your hands and anything it touched.', NULL),
    (4, 3, 'Place a small spoonful of filling on each wrapper, moisten the edge with a little extra water, fold and pinch to seal.', NULL),
    (4, 4, 'Cook in two batches. For each one, heat half the neutral oil in a wide pan and fry half the dumplings until golden underneath.', 150),
    (4, 5, 'Add half the water, cover and steam until the filling reaches 71 C / 160 F.', 420),
    (4, 6, 'Uncover and cook until the bases are crisp again. Repeat with the second batch. Serve with the remaining soy sauce for dipping.', 90);

-- Doro Wat: ingredients
INSERT INTO recipe_ingredients (recipe_id, ingredient_id, display_quantity, display_unit, required_quantity, preparation, is_optional, sort_order) VALUES
    (5, 2, 800.00, 'g', 800.00, 'in large pieces', 0, 1),
    (5, 5, 800.00, 'g', 800.00, 'very finely chopped', 0, 2),
    (5, 36, 5.00, 'tbsp', 35.00, NULL, 0, 3),
    (5, 18, 4.00, 'tbsp', 56.00, NULL, 0, 4),
    (5, 10, 5.00, 'cloves', 25.00, 'minced', 0, 5),
    (5, 11, 15.00, 'g', 15.00, 'minced', 0, 6),
    (5, 17, 4.00, 'whole', 4.00, NULL, 0, 7),
    (5, 23, 4.00, 'whole', 4.00, NULL, 0, 8),
    (5, 46, 350.00, 'ml', 350.00, NULL, 0, 9),
    (5, 47, 1.00, 'tsp', 6.00, NULL, 0, 10);

-- Doro Wat: steps
INSERT INTO recipe_steps (recipe_id, step_number, instruction, timer_seconds) VALUES
    (5, 1, 'Cook the onions in a heavy dry pot over low heat, stirring often, until deeply softened. Add a splash of water if they stick.', 2400),
    (5, 2, 'Stir in the butter and berbere and cook gently until fragrant.', 600),
    (5, 3, 'Add the garlic, ginger and salt and cook for a few minutes.', 180),
    (5, 4, 'Add the chicken and the water, then wash your hands and anything the raw chicken touched. Simmer until tender, thick and at least 74 C / 165 F.', 2100),
    (5, 5, 'Meanwhile, boil the eggs until the yolks are firm, then peel them and score them lightly.', 600),
    (5, 6, 'Add the eggs to the stew and warm through. Serve on the injera.', 300);

-- Misir Wat: ingredients
INSERT INTO recipe_ingredients (recipe_id, ingredient_id, display_quantity, display_unit, required_quantity, preparation, is_optional, sort_order) VALUES
    (6, 39, 300.00, 'g', 300.00, 'rinsed', 0, 1),
    (6, 5, 300.00, 'g', 300.00, 'finely chopped', 0, 2),
    (6, 36, 3.00, 'tbsp', 21.00, NULL, 0, 3),
    (6, 10, 4.00, 'cloves', 20.00, 'minced', 0, 4),
    (6, 11, 10.00, 'g', 10.00, 'minced', 0, 5),
    (6, 50, 4.00, 'tbsp', 60.00, NULL, 0, 6),
    (6, 46, 900.00, 'ml', 900.00, NULL, 0, 7),
    (6, 47, 1.00, 'tsp', 6.00, NULL, 0, 8),
    (6, 23, 4.00, 'whole', 4.00, NULL, 0, 9);

-- Misir Wat: steps
INSERT INTO recipe_steps (recipe_id, step_number, instruction, timer_seconds) VALUES
    (6, 1, 'Cook the onions in the neutral oil over medium-low heat until soft and golden.', 720),
    (6, 2, 'Add the berbere, garlic and ginger and stir until fragrant, adding a splash of water if it catches.', 180),
    (6, 3, 'Stir in the lentils and the water and bring to a simmer.', NULL),
    (6, 4, 'Cook gently, stirring now and then, until the lentils are soft and thick.', 1500),
    (6, 5, 'Season with the salt and serve with the injera.', NULL);

-- Shoyu Ramen: ingredients
INSERT INTO recipe_ingredients (recipe_id, ingredient_id, display_quantity, display_unit, required_quantity, preparation, is_optional, sort_order) VALUES
    (7, 25, 400.00, 'g', 400.00, NULL, 0, 1),
    (7, 42, 1500.00, 'ml', 1500.00, NULL, 0, 2),
    (7, 4, 300.00, 'g', 300.00, NULL, 0, 3),
    (7, 17, 4.00, 'whole', 4.00, NULL, 0, 4),
    (7, 29, 5.00, 'tbsp', 75.00, NULL, 0, 5),
    (7, 33, 2.00, 'tbsp', 30.00, NULL, 0, 6),
    (7, 12, 4.00, 'stalks', 60.00, 'thinly sliced', 0, 7),
    (7, 10, 4.00, 'cloves', 20.00, 'minced', 0, 8),
    (7, 11, 15.00, 'g', 15.00, 'minced', 0, 9),
    (7, 50, 1.00, 'tbsp', 15.00, NULL, 0, 10);

-- Shoyu Ramen: steps
INSERT INTO recipe_steps (recipe_id, step_number, instruction, timer_seconds) VALUES
    (7, 1, 'Boil the eggs for 7 minutes for a soft yolk. For anyone at higher risk, boil them for 10 to 12 minutes until firm. Cool them in cold water and peel them.', 420),
    (7, 2, 'Heat the neutral oil and brown the pork with one tablespoon of the soy sauce until it reaches 71 C / 160 F. Set aside on a clean plate.', 420),
    (7, 3, 'In the same pot, cook the garlic and ginger until fragrant.', 60),
    (7, 4, 'Add the broth, mirin and remaining soy sauce and simmer gently.', 600),
    (7, 5, 'Cook the noodles in boiling water until just firm, then drain well.', 180),
    (7, 6, 'Divide the noodles and broth between bowls. Top with the pork, halved eggs and scallions.', NULL);

-- Chicken Teriyaki: ingredients
INSERT INTO recipe_ingredients (recipe_id, ingredient_id, display_quantity, display_unit, required_quantity, preparation, is_optional, sort_order) VALUES
    (8, 2, 700.00, 'g', 700.00, NULL, 0, 1),
    (8, 24, 300.00, 'g', 300.00, 'rinsed', 0, 2),
    (8, 46, 480.00, 'ml', 480.00, NULL, 0, 3),
    (8, 29, 6.00, 'tbsp', 90.00, NULL, 0, 4),
    (8, 33, 6.00, 'tbsp', 90.00, NULL, 0, 5),
    (8, 49, 2.00, 'tbsp', 25.00, NULL, 0, 6),
    (8, 11, 10.00, 'g', 10.00, 'grated', 0, 7),
    (8, 43, 1.00, 'tbsp', 8.00, NULL, 0, 8),
    (8, 50, 1.00, 'tbsp', 15.00, NULL, 0, 9);

-- Chicken Teriyaki: steps
INSERT INTO recipe_steps (recipe_id, step_number, instruction, timer_seconds) VALUES
    (8, 1, 'Set aside two tablespoons of the water. Simmer the rice in the rest, covered, over low heat until tender.', 900),
    (8, 2, 'Mix the soy sauce, mirin, sugar and ginger. Stir the cornstarch into the reserved water.', NULL),
    (8, 3, 'Heat the neutral oil and sear the chicken on both sides until golden and cooked to 74 C / 165 F. Wash your hands and anything the raw chicken touched.', 720),
    (8, 4, 'Pour in the soy mixture and simmer, turning the chicken to coat it.', 120),
    (8, 5, 'Stir in the cornstarch mixture and cook until glossy. Slice the chicken and serve over the rice.', 60);

-- Spaghetti alla Carbonara: ingredients
INSERT INTO recipe_ingredients (recipe_id, ingredient_id, display_quantity, display_unit, required_quantity, preparation, is_optional, sort_order) VALUES
    (9, 26, 400.00, 'g', 400.00, NULL, 0, 1),
    (9, 6, 150.00, 'g', 150.00, 'diced', 0, 2),
    (9, 17, 4.00, 'whole', 4.00, NULL, 0, 3),
    (9, 20, 100.00, 'g', 100.00, 'finely grated', 0, 4),
    (9, 48, 2.00, 'tsp', 4.60, 'freshly ground', 0, 5),
    (9, 47, 1.00, 'tbsp', 18.00, 'for the pasta water', 0, 6),
    (9, 46, 4000.00, 'ml', 4000.00, 'for boiling', 0, 7);

-- Spaghetti alla Carbonara: steps
INSERT INTO recipe_steps (recipe_id, step_number, instruction, timer_seconds) VALUES
    (9, 1, 'Bring the water to a boil with the salt and cook the spaghetti until al dente. Save a cup of the cooking water.', 540),
    (9, 2, 'Meanwhile, cook the pancetta over medium heat until crisp. Take the pan off the heat.', 480),
    (9, 3, 'Whisk the eggs with the pecorino and black pepper.', NULL),
    (9, 4, 'Toss the hot spaghetti with the pancetta off the heat and let it cool for a few seconds.', 20),
    (9, 5, 'Stir in the egg mixture quickly, loosening it with cooking water until silky. The eggs may not cook fully. Use pasteurized eggs, especially for young children, older adults, or anyone pregnant or with a weakened immune system.', 60);

-- Margherita Pizza: ingredients
INSERT INTO recipe_ingredients (recipe_id, ingredient_id, display_quantity, display_unit, required_quantity, preparation, is_optional, sort_order) VALUES
    (10, 27, 500.00, 'g', 500.00, NULL, 0, 1),
    (10, 46, 325.00, 'ml', 325.00, 'lukewarm', 0, 2),
    (10, 44, 1.00, 'tsp', 3.00, NULL, 0, 3),
    (10, 47, 2.00, 'tsp', 12.00, NULL, 0, 4),
    (10, 41, 400.00, 'g', 400.00, NULL, 0, 5),
    (10, 19, 250.00, 'g', 250.00, 'torn and drained', 0, 6),
    (10, 14, 15.00, 'g', 15.00, NULL, 0, 7),
    (10, 34, 2.00, 'tbsp', 30.00, NULL, 0, 8);

-- Margherita Pizza: steps
INSERT INTO recipe_steps (recipe_id, step_number, instruction, timer_seconds) VALUES
    (10, 1, 'Mix the flour, yeast and water, then add three quarters of the salt and knead until smooth.', 600),
    (10, 2, 'Cover the dough and leave it in a warm place until doubled in size.', 5400),
    (10, 3, 'Heat the oven to its highest setting with a tray or pizza stone inside.', NULL),
    (10, 4, 'Season the tomatoes with the remaining salt. Divide the dough in two and stretch each piece into a round.', NULL),
    (10, 5, 'Top one round with half the tomato and mozzarella and bake until blistered and golden, about 10 minutes. Repeat with the second.', 600),
    (10, 6, 'Finish with the basil and olive oil and serve at once.', NULL);

-- Beef Tacos: ingredients
INSERT INTO recipe_ingredients (recipe_id, ingredient_id, display_quantity, display_unit, required_quantity, preparation, is_optional, sort_order) VALUES
    (11, 3, 500.00, 'g', 500.00, NULL, 0, 1),
    (11, 28, 12.00, 'whole', 12.00, NULL, 0, 2),
    (11, 5, 150.00, 'g', 150.00, 'finely diced', 0, 3),
    (11, 37, 3.00, 'tbsp', 24.00, NULL, 0, 4),
    (11, 13, 25.00, 'g', 25.00, 'chopped', 0, 5),
    (11, 15, 2.00, 'whole', 2.00, 'cut into wedges', 0, 6),
    (11, 16, 2.00, 'whole', 2.00, 'sliced', 0, 7),
    (11, 50, 1.00, 'tbsp', 15.00, NULL, 0, 8),
    (11, 46, 60.00, 'ml', 60.00, NULL, 0, 9);

-- Beef Tacos: steps
INSERT INTO recipe_steps (recipe_id, step_number, instruction, timer_seconds) VALUES
    (11, 1, 'Heat the neutral oil and soften half the onion.', 180),
    (11, 2, 'Add the beef and brown it, breaking it up, until it reaches 71 C / 160 F. Wash your hands and anything the raw beef touched.', 420),
    (11, 3, 'Stir in the taco spice blend and the water and simmer until saucy.', 180),
    (11, 4, 'Warm the tortillas in a dry pan until soft and lightly charred.', 60),
    (11, 5, 'Fill the tortillas with the beef, avocado, cilantro and remaining onion. Serve with the lime wedges.', NULL);

-- Chicken Burrito Bowl: ingredients
INSERT INTO recipe_ingredients (recipe_id, ingredient_id, display_quantity, display_unit, required_quantity, preparation, is_optional, sort_order) VALUES
    (12, 2, 600.00, 'g', 600.00, 'diced', 0, 1),
    (12, 24, 300.00, 'g', 300.00, 'rinsed', 0, 2),
    (12, 46, 450.00, 'ml', 450.00, NULL, 0, 3),
    (12, 40, 240.00, 'g', 240.00, 'drained and rinsed (1 can)', 0, 4),
    (12, 16, 2.00, 'whole', 2.00, 'sliced', 0, 5),
    (12, 15, 2.00, 'whole', 2.00, NULL, 0, 6),
    (12, 13, 20.00, 'g', 20.00, 'chopped', 0, 7),
    (12, 37, 3.00, 'tbsp', 24.00, NULL, 0, 8),
    (12, 50, 2.00, 'tbsp', 30.00, NULL, 0, 9),
    (12, 47, 1.00, 'tsp', 6.00, NULL, 0, 10);

-- Chicken Burrito Bowl: steps
INSERT INTO recipe_steps (recipe_id, step_number, instruction, timer_seconds) VALUES
    (12, 1, 'Simmer the rice in the water with the salt, covered, over low heat until tender.', 900),
    (12, 2, 'Toss the chicken with the taco spice blend, then wash your hands and anything the raw chicken touched.', NULL),
    (12, 3, 'Heat the neutral oil and cook the chicken until browned and at least 74 C / 165 F.', 540),
    (12, 4, 'Heat the black beans in a small pan until steaming hot.', 180),
    (12, 5, 'Fold the cilantro and the juice of one lime through the rice.', NULL),
    (12, 6, 'Divide the rice between bowls and top with the chicken, beans and avocado. Cut the other lime into wedges to serve.', NULL);

-- Reserved media slots. None of these files exist yet, so all are PLANNED.
INSERT INTO media_assets (recipe_id, kind, role, status, url, poster_url, alt_text, sort_order) VALUES
    (1, 'IMAGE', 'HERO', 'PLANNED', '/media/recipes/bibimbap/hero.jpg', NULL, 'A finished serving of Bibimbap', 1),
    (1, 'VIDEO', 'COOKING', 'PLANNED', '/media/recipes/bibimbap/cooking.mp4', '/media/recipes/bibimbap/cooking-poster.jpg', 'How to cook Bibimbap', 2),
    (1, 'MODEL_3D', 'INTERACTIVE', 'PLANNED', '/media/recipes/bibimbap/dish.glb', '/media/recipes/bibimbap/dish-poster.jpg', 'Interactive 3D model of Bibimbap', 3),
    (2, 'IMAGE', 'HERO', 'PLANNED', '/media/recipes/tteokbokki/hero.jpg', NULL, 'A finished serving of Tteokbokki', 1),
    (2, 'VIDEO', 'COOKING', 'PLANNED', '/media/recipes/tteokbokki/cooking.mp4', '/media/recipes/tteokbokki/cooking-poster.jpg', 'How to cook Tteokbokki', 2),
    (2, 'MODEL_3D', 'INTERACTIVE', 'PLANNED', '/media/recipes/tteokbokki/dish.glb', '/media/recipes/tteokbokki/dish-poster.jpg', 'Interactive 3D model of Tteokbokki', 3),
    (3, 'IMAGE', 'HERO', 'PLANNED', '/media/recipes/kung-pao-chicken/hero.jpg', NULL, 'A finished serving of Kung Pao Chicken', 1),
    (3, 'VIDEO', 'COOKING', 'PLANNED', '/media/recipes/kung-pao-chicken/cooking.mp4', '/media/recipes/kung-pao-chicken/cooking-poster.jpg', 'How to cook Kung Pao Chicken', 2),
    (3, 'MODEL_3D', 'INTERACTIVE', 'PLANNED', '/media/recipes/kung-pao-chicken/dish.glb', '/media/recipes/kung-pao-chicken/dish-poster.jpg', 'Interactive 3D model of Kung Pao Chicken', 3),
    (4, 'IMAGE', 'HERO', 'PLANNED', '/media/recipes/pork-dumplings/hero.jpg', NULL, 'A finished serving of Pork Dumplings', 1),
    (4, 'VIDEO', 'COOKING', 'PLANNED', '/media/recipes/pork-dumplings/cooking.mp4', '/media/recipes/pork-dumplings/cooking-poster.jpg', 'How to cook Pork Dumplings', 2),
    (4, 'MODEL_3D', 'INTERACTIVE', 'PLANNED', '/media/recipes/pork-dumplings/dish.glb', '/media/recipes/pork-dumplings/dish-poster.jpg', 'Interactive 3D model of Pork Dumplings', 3),
    (5, 'IMAGE', 'HERO', 'PLANNED', '/media/recipes/doro-wat/hero.jpg', NULL, 'A finished serving of Doro Wat', 1),
    (5, 'VIDEO', 'COOKING', 'PLANNED', '/media/recipes/doro-wat/cooking.mp4', '/media/recipes/doro-wat/cooking-poster.jpg', 'How to cook Doro Wat', 2),
    (5, 'MODEL_3D', 'INTERACTIVE', 'PLANNED', '/media/recipes/doro-wat/dish.glb', '/media/recipes/doro-wat/dish-poster.jpg', 'Interactive 3D model of Doro Wat', 3),
    (6, 'IMAGE', 'HERO', 'PLANNED', '/media/recipes/misir-wat/hero.jpg', NULL, 'A finished serving of Misir Wat', 1),
    (6, 'VIDEO', 'COOKING', 'PLANNED', '/media/recipes/misir-wat/cooking.mp4', '/media/recipes/misir-wat/cooking-poster.jpg', 'How to cook Misir Wat', 2),
    (6, 'MODEL_3D', 'INTERACTIVE', 'PLANNED', '/media/recipes/misir-wat/dish.glb', '/media/recipes/misir-wat/dish-poster.jpg', 'Interactive 3D model of Misir Wat', 3),
    (7, 'IMAGE', 'HERO', 'PLANNED', '/media/recipes/shoyu-ramen/hero.jpg', NULL, 'A finished serving of Shoyu Ramen', 1),
    (7, 'VIDEO', 'COOKING', 'PLANNED', '/media/recipes/shoyu-ramen/cooking.mp4', '/media/recipes/shoyu-ramen/cooking-poster.jpg', 'How to cook Shoyu Ramen', 2),
    (7, 'MODEL_3D', 'INTERACTIVE', 'PLANNED', '/media/recipes/shoyu-ramen/dish.glb', '/media/recipes/shoyu-ramen/dish-poster.jpg', 'Interactive 3D model of Shoyu Ramen', 3),
    (8, 'IMAGE', 'HERO', 'PLANNED', '/media/recipes/chicken-teriyaki/hero.jpg', NULL, 'A finished serving of Chicken Teriyaki', 1),
    (8, 'VIDEO', 'COOKING', 'PLANNED', '/media/recipes/chicken-teriyaki/cooking.mp4', '/media/recipes/chicken-teriyaki/cooking-poster.jpg', 'How to cook Chicken Teriyaki', 2),
    (8, 'MODEL_3D', 'INTERACTIVE', 'PLANNED', '/media/recipes/chicken-teriyaki/dish.glb', '/media/recipes/chicken-teriyaki/dish-poster.jpg', 'Interactive 3D model of Chicken Teriyaki', 3),
    (9, 'IMAGE', 'HERO', 'PLANNED', '/media/recipes/carbonara/hero.jpg', NULL, 'A finished serving of Spaghetti alla Carbonara', 1),
    (9, 'VIDEO', 'COOKING', 'PLANNED', '/media/recipes/carbonara/cooking.mp4', '/media/recipes/carbonara/cooking-poster.jpg', 'How to cook Spaghetti alla Carbonara', 2),
    (9, 'MODEL_3D', 'INTERACTIVE', 'PLANNED', '/media/recipes/carbonara/dish.glb', '/media/recipes/carbonara/dish-poster.jpg', 'Interactive 3D model of Spaghetti alla Carbonara', 3),
    (10, 'IMAGE', 'HERO', 'PLANNED', '/media/recipes/margherita-pizza/hero.jpg', NULL, 'A finished serving of Margherita Pizza', 1),
    (10, 'VIDEO', 'COOKING', 'PLANNED', '/media/recipes/margherita-pizza/cooking.mp4', '/media/recipes/margherita-pizza/cooking-poster.jpg', 'How to cook Margherita Pizza', 2),
    (10, 'MODEL_3D', 'INTERACTIVE', 'PLANNED', '/media/recipes/margherita-pizza/dish.glb', '/media/recipes/margherita-pizza/dish-poster.jpg', 'Interactive 3D model of Margherita Pizza', 3),
    (11, 'IMAGE', 'HERO', 'PLANNED', '/media/recipes/beef-tacos/hero.jpg', NULL, 'A finished serving of Beef Tacos', 1),
    (11, 'VIDEO', 'COOKING', 'PLANNED', '/media/recipes/beef-tacos/cooking.mp4', '/media/recipes/beef-tacos/cooking-poster.jpg', 'How to cook Beef Tacos', 2),
    (11, 'MODEL_3D', 'INTERACTIVE', 'PLANNED', '/media/recipes/beef-tacos/dish.glb', '/media/recipes/beef-tacos/dish-poster.jpg', 'Interactive 3D model of Beef Tacos', 3),
    (12, 'IMAGE', 'HERO', 'PLANNED', '/media/recipes/chicken-burrito-bowl/hero.jpg', NULL, 'A finished serving of Chicken Burrito Bowl', 1),
    (12, 'VIDEO', 'COOKING', 'PLANNED', '/media/recipes/chicken-burrito-bowl/cooking.mp4', '/media/recipes/chicken-burrito-bowl/cooking-poster.jpg', 'How to cook Chicken Burrito Bowl', 2),
    (12, 'MODEL_3D', 'INTERACTIVE', 'PLANNED', '/media/recipes/chicken-burrito-bowl/dish.glb', '/media/recipes/chicken-burrito-bowl/dish-poster.jpg', 'Interactive 3D model of Chicken Burrito Bowl', 3);

-- Final check before saving
IF (SELECT COUNT(*) FROM categories) <> 3
    OR (SELECT COUNT(*) FROM products) <> 45
    OR (SELECT COUNT(*) FROM product_packages) <> 45
    OR (SELECT COUNT(*) FROM countries) <> 6
    OR (SELECT COUNT(*) FROM ingredients) <> 50
    OR (SELECT COUNT(*) FROM recipes) <> 12
    OR (SELECT COUNT(*) FROM recipe_ingredients) <> 115
    OR (SELECT COUNT(*) FROM recipe_steps) <> 67
    OR (SELECT COUNT(*) FROM media_assets) <> 36
THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Seed row counts are wrong; nothing was saved';
END IF;
COMMIT;
END$$
DELIMITER ;

CALL load_food_store_seed();
DROP PROCEDURE load_food_store_seed;
