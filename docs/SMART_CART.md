# Smart AI Cart

Recommends recipes that fit the customer's cart, adds what is missing, and gives
the frontend reliable data for visual experiences. The rules for statuses,
percentages and staples are in
[DATA_RULES.md](../database/food_store/DATA_RULES.md). The endpoints are in
[openapi.yaml](../openapi.yaml).

## How it fits together

```
Browser --JWT--> Spring Boot ----> MySQL            matching, prices, stock, cart
                     |
                     +--on demand--> FastAPI --> Ollama on Windows
                                     picks sentence IDs only
```

Recommendations, visuals and cart changes never call the AI service.

## Calculation

Required amounts are scaled as `required x requested servings / original
servings`. Comparisons multiply both sides instead of dividing, so nothing is
rounded before the number of packages is known.

Example: Shoyu Ramen for 4, with noodles, one broth, pork and eggs in the cart.

| | |
|---|---|
| Broth needed / in cart / missing | 1500 / 950 / 550 ml |
| Packages to buy | 550 / 950, rounded up = 1 |
| Match | 3 of 9 ingredients = 33 % |
| Quantity coverage | (3 + 950/1500) / 9 = 40.4 % |
| Additional cost | $18.74 |

The purchase is the cheapest single product with enough stock left. Splitting
one ingredient between two products is not supported.

## Changed recommendations

Every recommendation has a `quoteFingerprint`: a SHA-256 hash of the recipe,
servings, choices, and for each missing ingredient its product, packages, price
and availability. To add the missing ingredients, the client sends it back.

1. The server locks the cart and calculates everything again.
2. Nothing left to buy: 200, and nothing is added. This makes double clicks and
   repeated requests safe.
3. The fingerprints differ: 409, and nothing is added. The client should load
   the recommendation again and show it.
4. They match: all packages are added in one transaction.

A total alone is not enough: one price can rise while another falls by the same
amount. The fingerprint is compared with a fresh calculation and is never a
source of prices, so it does not need to be secret.

## AI explanations

The model does not write text. Java prepares sentences that are true for this
recommendation, the model picks their IDs, and FastAPI and Java both check the
IDs. In tests with free text, Gemma added ingredients that were not in the facts
it was given.

If AI is off, busy, slow or wrong, the default sentences are used and
`fallbackReason` says why. The model receives recipe, country and ingredient
names and ingredient counts. It never receives users, tokens, or prices.

| Limit | Value |
|---|---|
| Generations at once | 1. Others get the default text immediately |
| Context / output | 2048 / 80 tokens |
| Model timeout / API timeout | 25 s / 30 s, no retries |
| Model stays loaded | 30 s after an answer |

Measured on 2026-12-27 on the development laptop (CPU only): about 16 s for the
first answer while the model loads, then 7 to 10 s. All 7 answers were valid, but
the model picked the same opening every time. So far it adds little over the
default sentences, which is another reason to leave it off.

### Turning it on

1. Start Ollama on Windows and close large programs. The model needs almost
   3 GB of free RAM.
2. Set `AI_ENABLED=true` in `.env`.
3. Run `docker compose up -d`.

It is off by default. On the 16 GB development laptop, free RAM fell to 0.04 GB
during generation. Do not run it together with the full Maven test suite.

## Docker networking

- `api` listens on `127.0.0.1` only. `API_BIND_ADDRESS=0.0.0.0` opens it to other
  devices, such as a phone on the same network. In production, keep the default
  and put a reverse proxy with HTTPS in front.
- `ai-service` has no published port. It shares `ai_network` with `api` only, so
  it cannot reach MySQL.
- Docker Desktop forwards `host.docker.internal` to Windows, so Ollama can keep
  listening on `127.0.0.1`. On a Linux server, set `OLLAMA_URL` instead.
- `api` does not wait for `ai-service` and is healthy without it.

## Visual contract

Every `visual` has a `key`, a `state` and `assets`.

- `READY`: `assets` holds real files with their attribution.
- `UNAVAILABLE`: show the bundled fallback. Planned files are never returned.
- `key` is a stable name for the client's own models: `recipe-<slug>`,
  `country-<ISO code>`, `ingredient-<ID>`, `product-<ID>`.

Ingredient visuals are always `UNAVAILABLE` today, because `media_assets` has no
ingredient column. Use the key to pick a bundled model. Product visuals show the
package, not the raw ingredient.

Refer to cooking stages as recipe slug plus `stepNumber`. `stepId` is assigned by
the database and can change if the data is loaded again.

## Future cooking animations (design only, not implemented)

### What the current schema can do

| Need | Today |
|---|---|
| 3D dish, cooking clip, hero image per recipe | Yes: `media_assets` |
| Ordered stages, text, timer | Yes: `recipe_steps`. The timer is cooking time, not clip length |
| Reusable ingredient models | No ingredient column in `media_assets` |
| Action of a stage (CHOP, POUR...) | No. It exists only inside the text |
| Ingredients and amounts per stage | No. "Half the soy sauce" exists only inside the text |
| Clip for one stage | No step column in `media_assets` |

Actions must not be guessed from the text by a program or a model. A person has
to write and review them for the 67 seeded steps.

### Proposal

Facts about cooking go into MySQL. Presentation goes into a manifest that is
versioned with the frontend.

```sql
-- PROPOSAL. Needs approval and a migration.
recipe_step_actions (
    step_action_id, recipe_step_id, sequence,
    action,             -- CHOP, POUR, MIX, STIR, FRY, BOIL, SIMMER, PLATE...
    duration_seconds    -- NULL when the recipe does not say
)                       -- UNIQUE (recipe_step_id, sequence)

step_action_ingredients (
    step_action_id, recipe_ingredient_id,
    quantity            -- in the ingredient's base unit
)
```

The application must check that both rows belong to the same recipe, and that
the amounts of an ingredient do not add up to more than the recipe needs.
`media_assets` would also get `ingredient_id` and `recipe_step_id`, and
`ck_media_one_owner` would include them.

The manifest maps stable names to models and clips. The values here are
placeholders:

```json
{
  "version": 1,
  "ingredients": { "ingredient-3": { "model": "<file>" } },
  "actions": { "POUR": { "clip": "<file>", "fallback": "highlight" } },
  "stages": { "recipe-beef-tacos/3": { "clip": "<recipe-specific file>" } }
}
```

A client looks for the recipe's own stage clip, then the general action clip
with the ingredient's model, then a highlight of the ingredient, then the text.
Instructions, timers and safety text always stay visible.

| Approach | For | Against |
|---|---|---|
| Everything in MySQL | One source, foreign keys | Every visual change needs a data change |
| Everything in a manifest | No migration | Ingredient amounts could drift from the recipes |
| **Split (recommended)** | Facts are checked, visuals change freely | Two places to update |

The project has no migration tool, and the SQL files only run on an empty volume.
Choose a tool such as Flyway before the first schema change.
