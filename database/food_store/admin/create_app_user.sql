-- ======================================================================
-- Run ONCE, as a MySQL administrator, after food_store has been created.
-- Creates the user that Spring Boot uses for the main database.
--
-- It can read and change rows in food_store only. It cannot create, alter
-- or drop tables, and it cannot reach any other database.
-- Hibernate's ddl-auto=validate only reads the structure, so this is enough.
--
-- MySQL generates the password and shows it once in the result. Save it in
-- a password manager. Do not write it in this file or paste it into chat.
-- ======================================================================

CREATE USER 'food_store_app'@'localhost' IDENTIFIED BY RANDOM PASSWORD;

-- The backslash matters: a plain _ is a wildcard in GRANT.
GRANT SELECT, INSERT, UPDATE, DELETE ON `food\_store`.* TO 'food_store_app'@'localhost';

-- Expect one row per user, each with only its own database.
SELECT user, host, db, select_priv, insert_priv, update_priv, delete_priv, create_priv, drop_priv
FROM mysql.db
WHERE user IN ('food_store_app', 'food_store_test_app');
