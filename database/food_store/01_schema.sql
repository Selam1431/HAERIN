-- ======================================================================
-- food_store : 01_schema.sql
-- Target DBMS: MySQL 8.0.16 or newer (CHECK constraints are enforced)
--
-- Run order: 01_schema.sql, then 02_seed.sql
--
-- This script never drops anything. If the tables already exist it stops
-- with an error and leaves the existing data alone.
--
-- The database name appears in backticks ONLY in the two statements below,
-- so the test setup can retarget this file. See TEST_DATABASE_PLAN.md.
--
-- Column types are limited to INT, VARCHAR, TEXT, DECIMAL, DATETIME and
-- BOOL to stay compatible with spring.jpa.hibernate.ddl-auto=validate.
-- ======================================================================

SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS `food_store` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE `food_store`;

-- ----------------------------------------------------------------------
-- PART 1: Instructor e-commerce tables
-- Same tables and columns as create_database_grocerystore.sql.
-- Changes: users.username is UNIQUE, orders.address is 200 wide so that it
-- can hold any profiles.address, and CHECK constraints reject invalid
-- prices, stock and quantities.
-- ----------------------------------------------------------------------

CREATE TABLE users (
    user_id INT NOT NULL AUTO_INCREMENT,
    username VARCHAR(50) NOT NULL,
    hashed_password VARCHAR(255) NOT NULL,
    role VARCHAR(50) NOT NULL,
    PRIMARY KEY (user_id),
    UNIQUE KEY uq_users_username (username)
);

CREATE TABLE profiles (
    user_id INT NOT NULL,
    first_name VARCHAR(50) NOT NULL,
    last_name VARCHAR(50) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    email VARCHAR(200) NOT NULL,
    address VARCHAR(200) NOT NULL,
    city VARCHAR(50) NOT NULL,
    state VARCHAR(50) NOT NULL,
    zip VARCHAR(20) NOT NULL,
    PRIMARY KEY (user_id),
    FOREIGN KEY (user_id) REFERENCES users(user_id)
);

CREATE TABLE categories (
    category_id INT NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    description TEXT,
    PRIMARY KEY (category_id)
);

CREATE TABLE products (
    product_id INT NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    price DECIMAL(10, 2) NOT NULL,
    category_id INT NOT NULL,
    description TEXT,
    subcategory VARCHAR(20),
    image_url VARCHAR(200),
    stock INT NOT NULL DEFAULT 0,
    featured BOOL NOT NULL DEFAULT 0,
    PRIMARY KEY (product_id),
    FOREIGN KEY (category_id) REFERENCES categories(category_id),
    CONSTRAINT ck_products_price CHECK (price > 0),
    CONSTRAINT ck_products_stock CHECK (stock >= 0)
);

CREATE TABLE orders (
    order_id INT NOT NULL AUTO_INCREMENT,
    user_id INT NOT NULL,
    date DATETIME NOT NULL,
    address VARCHAR(200) NOT NULL,
    city VARCHAR(50) NOT NULL,
    state VARCHAR(50) NOT NULL,
    zip VARCHAR(20) NOT NULL,
    shipping_amount DECIMAL(10, 2) NOT NULL DEFAULT 0,
    -- First and last name at checkout. NULL: placed before names were saved.
    customer_name VARCHAR(101) NULL,
    PRIMARY KEY (order_id),
    FOREIGN KEY (user_id) REFERENCES users(user_id),
    CONSTRAINT ck_orders_shipping CHECK (shipping_amount >= 0)
);

CREATE TABLE order_line_items (
    order_line_item_id INT NOT NULL AUTO_INCREMENT,
    order_id INT NOT NULL,
    product_id INT NOT NULL,
    sales_price DECIMAL(10, 2) NOT NULL,
    quantity INT NOT NULL,
    discount DECIMAL(10, 2) NOT NULL DEFAULT 0,
    -- The product's name at checkout. NULL: placed before names were saved.
    product_name VARCHAR(100) NULL,
    PRIMARY KEY (order_line_item_id),
    FOREIGN KEY (order_id) REFERENCES orders(order_id),
    FOREIGN KEY (product_id) REFERENCES products(product_id),
    CONSTRAINT ck_order_items_price CHECK (sales_price >= 0),
    CONSTRAINT ck_order_items_quantity CHECK (quantity > 0),
    CONSTRAINT ck_order_items_discount CHECK (discount >= 0)
);

CREATE TABLE shopping_cart (
    cart_item_id INT NOT NULL AUTO_INCREMENT,
    user_id INT NOT NULL,
    product_id INT NOT NULL,
    quantity INT NOT NULL DEFAULT 1,
    PRIMARY KEY (cart_item_id),
    UNIQUE KEY uq_cart_user_product (user_id, product_id),
    FOREIGN KEY (user_id) REFERENCES users(user_id),
    FOREIGN KEY (product_id) REFERENCES products(product_id),
    CONSTRAINT ck_cart_quantity CHECK (quantity > 0)
);

-- ----------------------------------------------------------------------
-- PART 2: International food platform
-- ----------------------------------------------------------------------

-- Explore the World. Latitude and longitude place each country on the globe.
CREATE TABLE countries (
    country_id INT NOT NULL AUTO_INCREMENT,
    iso_code VARCHAR(2) NOT NULL,
    name VARCHAR(100) NOT NULL,
    cuisine_name VARCHAR(100) NOT NULL,
    latitude DECIMAL(8, 5) NOT NULL,
    longitude DECIMAL(8, 5) NOT NULL,
    headline VARCHAR(200),
    description TEXT,
    PRIMARY KEY (country_id),
    UNIQUE KEY uq_countries_iso (iso_code),
    CONSTRAINT ck_countries_lat CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT ck_countries_lng CHECK (longitude BETWEEN -180 AND 180)
);

-- What a recipe calls for, independent of any brand or package.
-- base_unit is the ONE unit used for every calculation on the ingredient:
--   G = grams, ML = millilitres, EACH = whole items
-- is_staple = commonly kept at home and not sold here. NEVER assume the
-- customer has it: report it as unconfirmed. See DATA_RULES.md.
CREATE TABLE ingredients (
    ingredient_id INT NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    base_unit VARCHAR(10) NOT NULL,
    is_staple BOOL NOT NULL DEFAULT 0,
    PRIMARY KEY (ingredient_id),
    UNIQUE KEY uq_ingredients_name (name),
    CONSTRAINT ck_ingredients_unit CHECK (base_unit IN ('G', 'ML', 'EACH'))
);

-- Dietary filtering. A recipe carries every tag of its ingredients.
-- Preference filter only. A missing tag does NOT mean allergen-free, so never
-- describe a recipe as allergy-safe because of its tags. See DATA_RULES.md.
CREATE TABLE ingredient_tags (
    ingredient_id INT NOT NULL,
    tag VARCHAR(20) NOT NULL,
    PRIMARY KEY (ingredient_id, tag),
    KEY ix_ingredient_tags_tag (tag),
    FOREIGN KEY (ingredient_id) REFERENCES ingredients(ingredient_id) ON DELETE CASCADE,
    CONSTRAINT ck_ingredient_tags_tag CHECK (tag IN (
        'MEAT', 'BEEF', 'PORK', 'POULTRY', 'FISH', 'SHELLFISH', 'DAIRY', 'EGG',
        'GLUTEN', 'SOY', 'PEANUT', 'TREE_NUT', 'SESAME', 'ALCOHOL', 'ANIMAL_RENNET'))
);

-- Links a purchasable product to its ingredient and says how much is in one
-- package, in the ingredient's base unit. package_quantity is the USABLE
-- amount (drained weight for canned beans). Kept out of products so that the
-- instructor's PUT /products/{id} cannot erase it. A product without a row
-- here can still be sold; it just never matches a recipe.
CREATE TABLE product_packages (
    product_id INT NOT NULL,
    ingredient_id INT NOT NULL,
    package_quantity DECIMAL(10, 2) NOT NULL,
    PRIMARY KEY (product_id),
    FOREIGN KEY (product_id) REFERENCES products(product_id) ON DELETE CASCADE,
    FOREIGN KEY (ingredient_id) REFERENCES ingredients(ingredient_id),
    CONSTRAINT ck_product_packages_qty CHECK (package_quantity > 0)
);

-- rest_minutes is hands-off time (dough rising), so that total time is
-- prep + cook + rest.
CREATE TABLE recipes (
    recipe_id INT NOT NULL AUTO_INCREMENT,
    country_id INT NOT NULL,
    slug VARCHAR(100) NOT NULL,
    name VARCHAR(100) NOT NULL,
    local_name VARCHAR(100),
    description VARCHAR(500) NOT NULL,
    story TEXT,
    servings INT NOT NULL,
    prep_minutes INT NOT NULL,
    cook_minutes INT NOT NULL,
    rest_minutes INT NOT NULL DEFAULT 0,
    difficulty VARCHAR(20) NOT NULL,
    spice_level INT NOT NULL DEFAULT 0,
    is_published BOOL NOT NULL DEFAULT 0,
    PRIMARY KEY (recipe_id),
    UNIQUE KEY uq_recipes_slug (slug),
    FOREIGN KEY (country_id) REFERENCES countries(country_id),
    CONSTRAINT ck_recipes_servings CHECK (servings > 0),
    CONSTRAINT ck_recipes_minutes CHECK (prep_minutes >= 0 AND cook_minutes >= 0 AND rest_minutes >= 0),
    CONSTRAINT ck_recipes_difficulty CHECK (difficulty IN ('EASY', 'MEDIUM', 'HARD')),
    CONSTRAINT ck_recipes_spice CHECK (spice_level BETWEEN 0 AND 5)
);

-- display_quantity + display_unit : what the cook reads ("3 tbsp")
-- required_quantity               : the same amount in the ingredient's
--                                   base unit (45), used for all maths
-- Both are for the recipe's own number of servings.
CREATE TABLE recipe_ingredients (
    recipe_ingredient_id INT NOT NULL AUTO_INCREMENT,
    recipe_id INT NOT NULL,
    ingredient_id INT NOT NULL,
    display_quantity DECIMAL(10, 2) NOT NULL,
    display_unit VARCHAR(20) NOT NULL,
    required_quantity DECIMAL(10, 2) NOT NULL,
    preparation VARCHAR(100),
    is_optional BOOL NOT NULL DEFAULT 0,
    sort_order INT NOT NULL,
    PRIMARY KEY (recipe_ingredient_id),
    UNIQUE KEY uq_recipe_ingredient (recipe_id, ingredient_id),
    FOREIGN KEY (recipe_id) REFERENCES recipes(recipe_id) ON DELETE CASCADE,
    FOREIGN KEY (ingredient_id) REFERENCES ingredients(ingredient_id),
    CONSTRAINT ck_recipe_ingredients_qty CHECK (display_quantity > 0 AND required_quantity > 0)
);

CREATE TABLE recipe_steps (
    recipe_step_id INT NOT NULL AUTO_INCREMENT,
    recipe_id INT NOT NULL,
    step_number INT NOT NULL,
    instruction TEXT NOT NULL,
    timer_seconds INT,
    PRIMARY KEY (recipe_step_id),
    UNIQUE KEY uq_recipe_step (recipe_id, step_number),
    FOREIGN KEY (recipe_id) REFERENCES recipes(recipe_id) ON DELETE CASCADE,
    CONSTRAINT ck_recipe_steps_number CHECK (step_number > 0),
    CONSTRAINT ck_recipe_steps_timer CHECK (timer_seconds IS NULL OR timer_seconds > 0)
);

-- Images, cooking videos and 3D models for a recipe, product or country.
-- PLANNED rows reserve a slot for a file that does not exist yet; the API
-- must only return READY rows. A row cannot become READY until its source,
-- author and license are recorded.
-- The foreign keys have no CASCADE because MySQL does not allow a CHECK on
-- columns that use cascading actions.
CREATE TABLE media_assets (
    media_asset_id INT NOT NULL AUTO_INCREMENT,
    recipe_id INT,
    product_id INT,
    country_id INT,
    kind VARCHAR(20) NOT NULL,
    role VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PLANNED',
    url VARCHAR(500) NOT NULL,
    poster_url VARCHAR(500),
    alt_text VARCHAR(300) NOT NULL,
    source_url VARCHAR(500),
    author VARCHAR(200),
    license VARCHAR(100),
    sort_order INT NOT NULL DEFAULT 1,
    PRIMARY KEY (media_asset_id),
    FOREIGN KEY (recipe_id) REFERENCES recipes(recipe_id),
    FOREIGN KEY (product_id) REFERENCES products(product_id),
    FOREIGN KEY (country_id) REFERENCES countries(country_id),
    CONSTRAINT ck_media_kind CHECK (kind IN ('IMAGE', 'VIDEO', 'MODEL_3D')),
    CONSTRAINT ck_media_role CHECK (role IN ('HERO', 'GALLERY', 'THUMBNAIL', 'COOKING', 'INTERACTIVE')),
    CONSTRAINT ck_media_status CHECK (status IN ('PLANNED', 'READY')),
    CONSTRAINT ck_media_license CHECK (status = 'PLANNED'
        OR (source_url IS NOT NULL AND author IS NOT NULL AND license IS NOT NULL)),
    CONSTRAINT ck_media_one_owner CHECK (
        (recipe_id IS NOT NULL) + (product_id IS NOT NULL) + (country_id IS NOT NULL) = 1)
);
