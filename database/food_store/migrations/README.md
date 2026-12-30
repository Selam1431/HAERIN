# Changes to an existing food_store database

`01_schema.sql` creates a new database with everything in it. A database that
exists already needs the files in this folder, in order. Each may be run twice.

| File | Adds |
| --- | --- |
| `001_order_names.sql` | `orders.customer_name` and `order_line_items.product_name` |

## 001: names on past orders

Both columns may be NULL. New orders fill them at checkout, so a receipt keeps
the names of the day. Prices, quantities, discounts, shipping and the address
were saved before already, so nothing is stored twice.

**Orders placed before this change keep NULL.** Their old names are unknown,
and today's names are not proof of them, so the migration does not fill them
in. For such an order the API answers `customerName: null` and
`productNamesRecorded: false`, with the products' present names, and the
receipt says so.

**Order of the two steps:** the database first, then the new API. The new API
checks the tables when it starts and stops if the columns are missing. The
previous API works with both, so the shop stays open in between. Orders placed
in between have no saved names.

### Apply it to the Docker database

In PowerShell, from the folder with `compose.yaml`. The commands read the
password inside the container, so it never appears on screen.

1. Back up, and keep the file outside the project. It holds customer data.

   ```
   docker compose exec mysql sh -c 'export MYSQL_PWD=$MYSQL_ROOT_PASSWORD; mysqldump -uroot --single-transaction --routines food_store > /tmp/backup.sql'
   docker compose cp mysql:/tmp/backup.sql ../../food_store_backup.sql
   docker compose exec mysql rm /tmp/backup.sql
   ```

   The file must end with `Dump completed`.

2. Apply. Expect two lines, `customer_name` and `product_name`, both `YES`.

   ```
   docker compose cp database/food_store/migrations/001_order_names.sql mysql:/tmp/001.sql
   docker compose exec mysql sh -c 'export MYSQL_PWD=$MYSQL_ROOT_PASSWORD; mysql -uroot -t food_store < /tmp/001.sql'
   ```

3. Start the new API without touching the database container.

   ```
   docker compose up --build -d --no-deps api
   ```

Never use `docker compose down -v`: it deletes the database.

### Undo it

Go back to the previous API first. The columns can stay, because it ignores
them. Removing them deletes the saved names for good:

```sql
ALTER TABLE order_line_items DROP COLUMN product_name;
ALTER TABLE orders DROP COLUMN customer_name;
```
