-- ======================================================================
-- food_store : migrations/001_order_names.sql
-- Orders keep the customer's name and the product names of the day.
--
-- FOR A DATABASE CREATED BEFORE THIS CHANGE ONLY. A new database gets the
-- same columns from 01_schema.sql. Read README.md in this folder first.
--
-- Adds two columns that may be NULL, and nothing else. No row is changed or
-- removed. NULL means "placed before names were saved": the old names are
-- unknown, so none are filled in.
--
-- There is no USE statement on purpose. Name the database when you run it.
-- Safe to run again: columns that exist already are left alone.
-- ======================================================================

-- Give up after 10 seconds instead of blocking a busy database.
SET SESSION lock_wait_timeout = 10;

DROP PROCEDURE IF EXISTS add_order_names;

DELIMITER $$
CREATE PROCEDURE add_order_names()
BEGIN
    IF (SELECT COUNT(*) FROM information_schema.tables
        WHERE table_schema = DATABASE()
          AND table_name IN ('orders', 'order_line_items')) <> 2 THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'This is not a food store database. Nothing was changed.';
    END IF;

    -- INSTANT changes only the table's description, not its rows. If that is
    -- not possible, MySQL stops with an error instead of rebuilding the table.
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'orders'
          AND column_name = 'customer_name') THEN
        ALTER TABLE orders
            ADD COLUMN customer_name VARCHAR(101) NULL,
            ALGORITHM = INSTANT;
    END IF;

    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = 'order_line_items'
          AND column_name = 'product_name') THEN
        ALTER TABLE order_line_items
            ADD COLUMN product_name VARCHAR(100) NULL,
            ALGORITHM = INSTANT;
    END IF;
END$$
DELIMITER ;

CALL add_order_names();
DROP PROCEDURE add_order_names;

-- Expect two rows: customer_name varchar(101) YES, product_name varchar(100) YES
SELECT table_name, column_name, column_type, is_nullable
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND ((table_name = 'orders' AND column_name = 'customer_name')
    OR (table_name = 'order_line_items' AND column_name = 'product_name'));
