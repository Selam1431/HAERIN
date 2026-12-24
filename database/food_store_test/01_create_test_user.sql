-- ======================================================================
-- Run ONCE, as a MySQL administrator (for example root in Workbench).
-- Creates a user that can only reach food_store_test.
--
-- MySQL generates the password and shows it once in the result. Save it in
-- a password manager. Do not write it in this file or paste it into chat.
-- ======================================================================

CREATE USER 'food_store_test_app'@'localhost' IDENTIFIED BY RANDOM PASSWORD;

-- The backslashes matter: a plain _ is a wildcard in GRANT.
GRANT ALL PRIVILEGES ON `food\_store\_test`.* TO 'food_store_test_app'@'localhost';

-- Expect exactly two lines: USAGE on *.* and ALL PRIVILEGES on food_store_test.
SHOW GRANTS FOR 'food_store_test_app'@'localhost';
