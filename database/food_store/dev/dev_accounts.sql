-- ======================================================================
-- dev/dev_accounts.sql : LOCAL DEVELOPMENT AND TESTING ONLY
--
-- !! NEVER run this on a public or shared server. !!
-- These are the instructor's sample users. Their passwords are publicly
-- known, and one of them is an administrator.
--
-- Run after 02_seed.sql. It lives in a subfolder so that Docker's automatic
-- start-up scripts, which skip subfolders, do not load it.
-- Rolls back completely on any error.
-- ======================================================================

SET NAMES utf8mb4;

USE `food_store`;

SET SESSION sql_mode = CONCAT(@@SESSION.sql_mode, ',STRICT_ALL_TABLES');

DROP PROCEDURE IF EXISTS load_dev_accounts;

DELIMITER $$
CREATE PROCEDURE load_dev_accounts()
BEGIN
DECLARE EXIT HANDLER FOR SQLEXCEPTION
BEGIN
    ROLLBACK;
    RESIGNAL;
END;

START TRANSACTION;

INSERT INTO users (user_id, username, hashed_password, role) VALUES
    (1, 'user', '$2a$10$NkufUPF3V8dEPSZeo1fzHe9ScBu.LOay9S3N32M84yuUM2OJYEJ/.', 'ROLE_USER'),
    (2, 'admin', '$2a$10$lfQi9jSfhZZhfS6/Kyzv3u3418IgnWXWDQDk7IbcwlCFPgxg9Iud2', 'ROLE_ADMIN'),
    (3, 'george', '$2a$10$lfQi9jSfhZZhfS6/Kyzv3u3418IgnWXWDQDk7IbcwlCFPgxg9Iud2', 'ROLE_USER');

INSERT INTO profiles (user_id, first_name, last_name, phone, email, address, city, state, zip) VALUES
    (1, 'Joe', 'Joesephus', '800-555-1234', 'joejoesephus@email.com', '789 Oak Avenue', 'Dallas', 'TX', '75051'),
    (2, 'Adam', 'Admamson', '800-555-1212', 'aaadamson@email.com', '456 Elm Street', 'Dallas', 'TX', '75052'),
    (3, 'George', 'Jetson', '800-555-9876', 'george.jetson@email.com', '123 Birch Parkway', 'Dallas', 'TX', '75051');

-- Demo cart for george: 4 of the 9 ingredients in Kung Pao Chicken
INSERT INTO shopping_cart (user_id, product_id, quantity) VALUES
    (3, 2, 1),
    (3, 10, 1),
    (3, 12, 1),
    (3, 29, 1);

COMMIT;
END$$
DELIMITER ;

CALL load_dev_accounts();
DROP PROCEDURE load_dev_accounts;
