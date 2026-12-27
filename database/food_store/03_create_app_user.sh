#!/bin/bash

(
    set -euo pipefail

    # Require a database password
    : "${DB_PASSWORD:?DB_PASSWORD is required}"

    # Encode the password for safe SQL handling
    password_hex=$(printf '%s' "$DB_PASSWORD" | od -An -tx1 | tr -d ' \n')

    mysql --protocol=socket -uroot -p"$MYSQL_ROOT_PASSWORD" <<SQL
SET SESSION sql_mode = '';

SET @password = CONVERT(0x${password_hex} USING utf8mb4);

SET @statement = CONCAT(
    'CREATE USER IF NOT EXISTS ''food_store_app''@''%'' IDENTIFIED BY ',
    QUOTE(@password)
);

PREPARE stmt FROM @statement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

GRANT SELECT, INSERT, UPDATE, DELETE
ON \`food\\_store\`.*
TO 'food_store_app'@'%';
SQL

    echo "Application database user configured."
)