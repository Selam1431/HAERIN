-- Run by reset_food_store_test.ps1 after the data is loaded.
-- Tries invalid values, expects MySQL to reject all of them, then reports.

DROP PROCEDURE IF EXISTS check_constraints;

DELIMITER $$
CREATE PROCEDURE check_constraints()
BEGIN
    DECLARE rejected INT DEFAULT 0;
    -- 3819 = "Check constraint is violated"
    DECLARE CONTINUE HANDLER FOR 3819 SET rejected = rejected + 1;

    START TRANSACTION;
    UPDATE products SET price = -1 WHERE product_id = 2;
    UPDATE products SET price = 0 WHERE product_id = 2;
    UPDATE products SET stock = -1 WHERE product_id = 2;
    UPDATE product_packages SET package_quantity = 0 WHERE product_id = 2;
    UPDATE shopping_cart SET quantity = 0 WHERE user_id = 3 AND product_id = 2;
    ROLLBACK;

    IF rejected <> 5 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'A constraint did not reject an invalid value';
    END IF;
END$$
DELIMITER ;

CALL check_constraints();
DROP PROCEDURE check_constraints;

-- Relationships: links to rows that do not exist, and duplicates, must fail.
DROP PROCEDURE IF EXISTS check_relationships;

DELIMITER $$
CREATE PROCEDURE check_relationships()
BEGIN
    DECLARE broken_links INT DEFAULT 0;
    DECLARE duplicates INT DEFAULT 0;
    -- 1452 = parent row does not exist, 1062 = duplicate key
    DECLARE CONTINUE HANDLER FOR 1452 SET broken_links = broken_links + 1;
    DECLARE CONTINUE HANDLER FOR 1062 SET duplicates = duplicates + 1;

    START TRANSACTION;
    UPDATE products SET category_id = 9999 WHERE product_id = 2;
    UPDATE recipes SET country_id = 9999 WHERE recipe_id = 1;
    UPDATE product_packages SET ingredient_id = 9999 WHERE product_id = 2;
    INSERT INTO recipe_steps (recipe_id, step_number, instruction) VALUES (9999, 1, 'test');
    INSERT INTO shopping_cart (user_id, product_id, quantity) VALUES (3, 9999, 1);
    INSERT INTO users (username, hashed_password, role) VALUES ('admin', 'x', 'ROLE_USER');
    INSERT INTO shopping_cart (user_id, product_id, quantity) VALUES (3, 2, 1);
    ROLLBACK;

    IF broken_links <> 5 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'A foreign key accepted a missing parent row';
    END IF;
    IF duplicates <> 2 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'A unique key accepted a duplicate';
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.referential_constraints
        WHERE constraint_schema = DATABASE()) <> 17 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Unexpected number of foreign keys';
    END IF;
END$$
DELIMITER ;

CALL check_relationships();
DROP PROCEDURE check_relationships;

SELECT DATABASE() AS database_name,
       (SELECT COUNT(*) FROM categories) AS categories_3,
       (SELECT COUNT(*) FROM products) AS products_45,
       (SELECT COUNT(*) FROM countries) AS countries_6,
       (SELECT COUNT(*) FROM recipes) AS recipes_12,
       (SELECT COUNT(*) FROM users) AS users_3,
       (SELECT COUNT(*) FROM products WHERE category_id = 3 AND price BETWEEN 80 AND 90) AS saffron_1;

SELECT recipe_id, name, local_name FROM recipes ORDER BY recipe_id;

SELECT 'ALL CHECKS PASSED' AS result;
