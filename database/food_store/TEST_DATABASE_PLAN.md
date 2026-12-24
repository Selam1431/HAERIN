# Test database plan: `food_store_test`

**Status: scripts written, nothing executed.**

**Rule:** `food_store` is never reset, reseeded or used by tests. All automated
and instructor API tests run against `food_store_test`.

## Why it is needed

The instructor's Insomnia tests change data. They register the same user every
run (a second run fails), and they overwrite product 1 with a $499.99
"Smartphone". They need a database that can be rebuilt each time.

## Two databases, one set of scripts

| | Main | Test |
|---|---|---|
| Database | `food_store` | `food_store_test` |
| MySQL user | `food_store_app` | `food_store_test_app` |
| Access | `food_store.*` only | `food_store_test.*` only |
| API port | 8080 | **8081** |
| Reset allowed | Never | Before every run |

`01_schema.sql` and `02_seed.sql` are the only source for both. The test database
also loads `dev/dev_accounts.sql`, because the tests log in as `admin`. The reset
script makes a temporary copy with the database name replaced, so the two databases
cannot drift apart.

## Safeguards

1. **Separate MySQL users.** This is the main protection. The test user has no
   rights on `food_store`, so MySQL refuses even if a script is wrong.
2. **The reset script has a fixed target.** `food_store_test` is written into
   it and cannot be passed as an argument. It is the only script allowed to
   contain `DROP DATABASE`.
3. **The name replacement is checked.** The scripts contain the backticked name
   exactly 2 times (schema), 1 time (seed) and 1 time (dev accounts). The reset stops if the counts
   differ or if the main name remains.
4. **Separate port.** The Insomnia collection defaults to `localhost:8080`.
   Change its `baseUrl` to `http://localhost:8081` before running it, or it will
   write to the main database.
5. **Integration tests check first.** They abort unless `SELECT DATABASE()`
   returns `food_store_test`.

## First-time setup and reset

Run from the project root. Files are in `database/food_store_test/`.

1. **Preview, no MySQL contact:**
   `powershell -ExecutionPolicy Bypass -File database\food_store_test\reset_food_store_test.ps1`
2. **Create the test user, once.** Run `01_create_test_user.sql` as a MySQL
   administrator and save the generated password.
3. **Build the database.** Run the command from step 1 with `-Execute` added, and
   enter the test user's password when asked.
4. **Look for** `ALL CHECKS PASSED` and correctly displayed dish names.

Step 3 drops and recreates `food_store_test`, proves that a failing seed rolls
back completely, loads the data, and proves that invalid prices, stock, package
quantities and cart quantities are rejected. Repeat only step 3 for later resets.

## Running the instructor tests

1. Reset `food_store_test`.
2. Start a second API instance with `DB_NAME=food_store_test`, the test user's
   credentials and `SERVER_PORT=8081`.
3. Set the Insomnia `baseUrl` to `http://localhost:8081`.
4. Run the folders in order: 0, 1, 2, 3, 4, 5. Profile (4) comes before
   checkout (5) so that the order has an address.
5. Reset again before the next run.

## Automated tests

| Test type | Database |
|---|---|
| Unit tests (Mockito) | None |
| Existing `ProductRepositoryTest` | H2 in memory, unchanged |
| Schema validation and integration tests | `food_store_test` on MySQL |
| GitHub Actions | A throwaway MySQL container containing only `food_store_test` |

Schema validation must run on MySQL, because H2 does not prove that the entities
match the real tables. `spring.jpa.hibernate.ddl-auto=validate` stays on in both
environments.
