# Data rules for the backend and frontend

Decisions the database cannot enforce alone. Not implemented yet.

## Recipe recommendations

Every ingredient in a recommendation has exactly one status:

| Status | Meaning | Example label |
|---|---|---|
| `CONFIRMED` | Enough is in the cart, or the customer said they have it | "In your cart" |
| `MISSING` | A product we sell, and the cart holds none or too little. Show the shortfall and cost | "Add to cart" |
| `UNCONFIRMED_STAPLE` | `is_staple = 1` and the customer has not confirmed it | "Do you have salt?" |

- Never assume a staple is at home. This applies to all five: water, salt,
  black pepper, sugar and neutral oil.
- We do not sell staples, so they never appear in the cost or the match
  percentage. Always list them beside the result.
- Label the percentage for what it is: "4 of 9 store ingredients".
- Only say "ready to cook" when nothing is `MISSING` or `UNCONFIRMED_STAPLE`.
- Until the Digital Pantry exists, confirmations apply to the current request
  only. They are not saved.

## Dietary tags and allergies

- Tags are preference filters. A missing tag means "not tagged", not "free from".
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
