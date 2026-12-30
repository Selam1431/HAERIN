# What the shop needs from the backend

## Done, with approval

- **Remove one product from the basket:** `DELETE /cart/products/{productId}`.
- **Order history and receipts:** `GET /orders` and `GET /orders/{orderId}`, for
  the signed-in customer only. Another customer's order answers 404, exactly
  like a number that does not exist.

- **Names on receipts:** an order keeps the customer's name and the product names
  of the day. This needs `database/food_store/migrations/001_order_names.sql`.
- **Pages of orders:** `GET /orders?page=0&size=20`, with the total in the
  `X-Total-Count` header.

Nothing below has been changed, and each item
waits for approval.

## Smaller things, not urgent

| Limit | What the shop does | Possible change |
| --- | --- | --- |
| Checkout has no duplicate protection of its own | Sends once, then looks for the new order if the answer is lost | An idempotency key on `POST /orders` |
| Quotes have no "leave this out" field | Sends left out ingredients as confirmed, so they are not bought, and never says "Ready to cook" | `excludedIngredientIds` in the quote |
| No recipe ingredient is marked optional | Lets the customer leave any out and says the recipe was not tested that way | Mark optional ones in the seed |
| No text search for products | Searches the product list in the browser | A `search` parameter |
| No list of recipes that use a product | Reads each recipe's ingredients once | An endpoint, when there are many recipes |
| No tax, payment or delivery time | Shows none of them | Depends on the business |
