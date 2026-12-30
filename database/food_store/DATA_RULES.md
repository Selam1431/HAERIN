# Data rules for the backend and frontend

Decisions the database cannot enforce alone. The pantry staple, `READY` media and
published recipe and recommendation rules are implemented in the API. The
frontend rules are not implemented yet.

## Source of truth

MySQL is the only source for product availability, prices, package sizes and
recipe quantities. Clients and AI features must read these values through the
API. They must never supply, estimate or invent them.

## Pantry staples

Staples are ingredients with `is_staple = 1`: water, salt, black pepper, sugar
and neutral oil. Never assume that a customer has one at home.

In `POST /cart/recipes/{id}`, the customer's choice decides the result:

| Customer's choice | Result |
|---|---|
| Not mentioned | Listed in `unconfirmedStaples`, even if we sell it. Nothing is added |
| In `excludedIngredientIds` | Confirmed as owned, for this request only. Listed in `excluded` |
| In `includedStapleIngredientIds`, with a linked product | Added to the cart |
| In `includedStapleIngredientIds`, without a linked product | Cannot be bought. Listed in `unavailable` |

- A product is linked when it has a `product_packages` row for the ingredient.
  The seed data links none of the five staples, so none can be bought yet.
- A purchased staple follows the same rules as every other ingredient: packages
  are rounded up, stock is checked including what is already in the cart, and
  all products are added or none (409).
- An optional staple that is not mentioned is listed in `optionalNotIncluded`.
  Listing it only in `includedOptionalIngredientIds` makes it part of the
  recipe, but it stays unconfirmed.
- Selecting a staple and excluding it in the same request is an error (400).

## Recipe recommendations

Implemented by `GET /cart/recommendations`. Everything is calculated in Java
from MySQL. No AI is involved, and ingredients match by ID only, never by
similar names.

A cart item is something the customer may buy. It is not something they own.
Two questions are therefore answered separately for every ingredient.

**How much is covered?** (`coverageStatus`)

| Status | Meaning | Example label |
|---|---|---|
| `IN_CART` | The cart holds enough | "In your cart" |
| `PARTIAL` | The cart holds some, but too little | "Add 550 ml more" |
| `MISSING` | The cart holds none | "Add to cart" |
| `CONFIRMED_BY_CUSTOMER` | The customer said they have it, for this request only | "You have this" |
| `UNCONFIRMED_STAPLE` | A staple the customer has neither confirmed nor chosen to buy | "Do you have salt?" |

**Can the rest be bought?** (`purchaseStatus`)

| Status | Meaning |
|---|---|
| `NOT_NEEDED` | Nothing is missing |
| `AVAILABLE` | One product has enough stock left after the cart's own packages |
| `INSUFFICIENT_STOCK` | We sell it, but no single product has enough stock left |
| `NOT_SOLD` | No product is linked. Never show "Add to cart" |

- **Required** ingredients decide the match and the cost. Optional ingredients
  and staples are required only when the customer chooses to buy them. A staple
  that is already in the cart also counts, unless it is confirmed.
- **Match percentage**: fully covered required ingredients divided by all
  required ingredients. Label it for what it is: "4 of 9 store ingredients".
- **Quantity coverage** also counts partial amounts. Never show it as the match.
- **Ranking**: everything missing can be bought, match, quantity coverage, fewer
  missing ingredients, lower additional cost, then recipe ID.
- A recipe is suggested only if the cart holds one of its non-staple
  ingredients.
- Each recipe is compared with the cart on its own. Never suggest that the same
  packages are enough for several recipes.
- **Ready to cook** needs `confirmedAtHome`: the customer confirmed every
  ingredient that is not optional, including staples. A full cart
  (`requiredInCart`) is not enough.
- Until the Digital Pantry exists, confirmations apply to the current request
  only. They are not saved.
- AI may only choose between fixed sentences that are already true. It must not
  write quantities, prices, substitutions, allergy claims or instructions.

## AI Personal Chef

Implemented by `POST /chef/discover`. See [docs/CHEF.md](../../docs/CHEF.md).

- Fixed rules turn a message into filters. Similarity only sorts recipes that
  the filters already allow. It never overrides one.
- A restriction that is not understood is asked about. It is never ignored.
  Always show the customer everything that was understood.
- Vegetarian hides MEAT, BEEF, PORK, POULTRY, FISH, SHELLFISH and ANIMAL_RENNET.
  Vegan also hides DAIRY and EGG. Pescatarian allows FISH and SHELLFISH.
- Halal, kosher, low-salt and medical diets cannot be checked with our data, so
  the chef refuses them.
- A budget means the full recipe, unless the customer uses the cart or confirmed
  ingredients. Always show which one. A recipe with an ingredient that cannot be
  bought never fits a budget.
- "I have eggs" is not a confirmation. Ask, then send the ingredient ID.
- **Substitutions**: none are verified, so none are offered. Never create them
  with AI, from similar names or from similar vectors.

## Dietary tags and allergies

- Ingredient tags are preference filters, not guarantees of allergy safety. A missing tag means "not tagged", not "free from".
- Never write "allergy-safe", "gluten-free", "nut-free" or similar based on tags.
  This includes AI Chef answers.
- Say "Hides recipes tagged PEANUT", and show this next to filters and recipes:
  > Ingredient tags are a guide only and may be incomplete. Always check product
  > labels. We cannot guarantee that any recipe is free from allergens.

## Food safety

Show this on every recipe page:

> Wash hands and surfaces after touching raw meat or eggs. Use a food
> thermometer: 74 C / 165 F for poultry, 71 C / 160 F for ground meat.
> Refrigerate leftovers within 2 hours and reheat them to 74 C / 165 F.

## Media and fallback images

- The API returns only `media_assets` rows with status `READY`.
- The frontend must show a bundled fallback in both cases: no `READY` asset, or
  a file that fails to load.
- `products.image_url` can also point to a file that does not exist yet, so
  product cards need the same treatment.

| Missing | Show instead |
|---|---|
| Product image | Bundled product placeholder |
| Recipe hero image | Bundled recipe placeholder with the dish name |
| Cooking video | Its poster, then the hero image, then the placeholder |
| 3D model | The hero image, then the placeholder |

Fallback images need an entry in the asset license record too.

## Demo accounts

`dev/dev_accounts.sql` has publicly known passwords, including an admin. Use it
only on a local machine or in `food_store_test`. Production compose files and
deployments must not reference it.
