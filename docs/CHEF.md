# AI Personal Chef

Finds recipes for messages such as "spicy Korean food under $20". The answer is
structured data for a visual client, not chat text. Rules for customers and
wording are in [DATA_RULES.md](../database/food_store/DATA_RULES.md), the
contract is in [openapi.yaml](../openapi.yaml), and the calculations are in
[SMART_CART.md](SMART_CART.md).

## How a request is answered

```
message + last criteria
  1. Java: fixed rules turn the message into filters      ChefMessageParser
  2. Something unclear? Ask, and return no recipes
  3. Words left over? Compare them with the recipes       RecipeTextSearch
       keywords in Java, meaning in FastAPI + nomic-embed-text
  4. MySQL, one transaction: published recipes only,
     exclusions, filters, prices, stock, cart             RecipeDiscovery
  5. Sort, and return recipes, costs and stages
```

Step 4 always comes last and reads MySQL again. A recipe that was hidden or
deleted cannot return, even if the search index still knows it.

`POST /chef/discover` also refines a search: the client sends back `criteria`
with the next message. The server stores no conversation. The criteria hold no
customer data and are checked like any input. The cart always comes from the
login token.

## Understanding messages

No model reads the message, so text in it cannot act as an instruction. Rules
remove the words they understand, restrictions first. If a word such as "no",
"allergic" or "gluten" is left at the end, the chef asks.

- "Under $20" means up to $19.99. "Up to $20" and "no more than $20" include
  $20. The same applies to minutes. "20$", "$20" and "20 dollars" are equal. A
  number without a currency or the word "budget" is still a question.
- An unclear word covers more when it is unwanted and offers a choice when it is
  wanted. "No rice" also hides rice vinegar. "Noodles" accepts ramen or
  spaghetti.
- A wish never cancels a restriction. Asking for beef in a vegetarian search is
  a question with two options.
- With several ingredients, one is enough, and recipes that use more come first.

Rules can never cover every sentence. **Clients must show `understood`**, so
that customers notice a misunderstanding. The rules are English only.

Measured on 30 messages written before the first run: 23 were understood
exactly at first and 28 after fixes. The second number is not independent,
because the fixes came from the same messages. Another 34 phrasings showed that
restrictions such as "peanuts could kill me" or "I only eat fish" were missed.
These are now tests. Expect other unusual sentences to be missed as well.

Gemma is not used. In Phase 7 it read 1 of 4 preferences correctly and took 7 to
16 seconds. A new comparison was planned for Phase 8 but not run, because the
laptop had less than 3.2 GB of free RAM.

## Recipe search (RAG)

"Retrieval" finds verified recipes. The "generated" part is structured data from
MySQL, not text from a model.

- **Documents**: one per published recipe: names, cuisine, country, description,
  store ingredients, difficulty, spice, minutes and tags. No customer data.
- **Index**: vectors in the memory of `ai-service`. Java sends the documents
  with a SHA-256 version. A search with another version gets 409, answers with
  keywords, and Java replaces the index in the background. Only new or changed
  texts are embedded.
- **Score**: `cosine + 0.05 x keyword score / best keyword score`. A recipe
  counts if its cosine is at least 0.50 or it contains one of the words.

### Why these values

Measured on 20 development queries (first place / first three):

| Method | First | Top 3 |
|---|---|---|
| Keywords only | 9 | 11 |
| Meaning, name and description only | 14 | 17 |
| Meaning, all facts | 14 | 19 |
| Rank fusion (RRF), all facts | 12 | 19 |
| **Meaning + 0.05 x keywords, all facts** | **14** | **19** |

The 0.50 limit kept every correct recipe (the lowest best match was 0.51) and
removed 5 of 10 unrelated queries. A higher limit would lose correct ones.
Food that we do not sell, such as "sushi" (0.62), cannot be separated this way.

### Results of the whole chain

Queries that were not used for tuning, through HTTP, Java, MySQL, FastAPI and
Ollama:

| | First | Top 3 |
|---|---|---|
| 24 short queries, keywords only | 15 | 15 |
| 24 short queries, first run | 19 | 20 |
| 36 queries after the search text kept whole phrases | 29 | 31 |

Known misses: "wok stir fry", "pan fried parcels with a crispy bottom", "spongy
sour bread on the side", "spice blend from East Africa". Unrelated messages can
return weak results: "caesar salad" and "tell me a joke" did. The response marks
them with `matchesSearchWords: false` and a notice.

Run it again after changing the document text, the score or the model:

```
docker run -d --rm --name chef-eval -p 127.0.0.1:18000:8000 capstone-api-starter-ai-service
./mvnw test -Dtest=ChefLiveEvaluation
docker stop chef-eval
```

### Growing

| Recipes | Search | Memory of the service |
|---|---|---|
| 12 | 0.3 ms | 42 MB |
| 1,000 | 13 ms | 71 MB |
| 5,000 | 59 ms | 203 MB |

These are measured with random vectors and do not include the embedding of the
query. Rebuilding the index for 12 recipes takes about 3 seconds, so it is not
saved to disk. In this order, when the catalog grows:

1. From a few hundred recipes, save the vectors on a volume. Embedding takes
   about 0.2 seconds per recipe.
2. Move the cuisine, time and spice filters into SQL. Today Java filters all
   allowed recipes.
3. Above 1,000 recipes, raise the limit of the index request, send only changes,
   and use NumPy.
4. A vector database is worth its cost only far beyond that.

## Costs and budgets

| Field | Meaning |
|---|---|
| `fullRecipe` | Everything, with an empty cart |
| `withCart` | What is missing after the cart |
| `withConfirmed` | What is missing after the confirmed ingredients |
| `withCartAndConfirmed` | After both. Equals `recommendation.additionalCost` |

`budgetBasis` names the one that a budget is compared with: the full recipe,
unless `useCart` or `confirmedIngredientIds` is set. If something required
cannot be bought, `complete` is false and the recipe does not fit any budget.

Without a result, `relaxations` lists single changes that would help. Diets and
exclusions are never on that list.

## Substitutions

The database has none, so `GET /recipes/{id}/substitutions` answers
`NO_VERIFIED_DATA`, and the chef offers recipes without the ingredient instead.
Similar names or vectors do not make a substitute.

Each verified entry would need: original and substitute ingredient, ratio in
their base units, where it applies (one recipe or a kind of dish), source,
reviewer and date. Products, cost and tags can then be calculated from existing
tables. This needs a new table, an approved migration and a person who checks
the data.

## AI availability

| Situation | Answer |
|---|---|
| Search off, busy, slow, wrong or stopped | Keywords, with `fallbackReason` |
| First search, or recipes were edited | Keywords once (`INDEXING`), then normal |
| Everything is an exact filter | AI is not called (`NOT_NEEDED`) |

At most 4 searches run at once and later ones use keywords. Ollama does one job
at a time. The search model uses about 0.4 GB and is released after one minute.
`AI_SEARCH_ENABLED=false` turns it off. Messages are never logged.

## Building the visual client

| Data | Use |
|---|---|
| `recipe.visual.key`, `country.visual.key` | Rotating dish, place on the globe |
| `ingredients[].visual.key` | Reusable ingredient model |
| `coverageStatus`, `purchaseStatus` | Glow for what is there, ghost for what is missing |
| `requiredQuantity`, `cartQuantity`, `missingQuantity` | Amounts next to each model |
| `stages[]` | One scene per step, with its verified text and timer |
| `state: UNAVAILABLE` | Show the bundled fallback |
| `clarifications[].options`, `relaxations[]` | Tappable choices. Send their `criteria` |
| `understood[]` | Filter chips. Remove one by editing `criteria` |

Keys are names, not files. Which stage uses which ingredient or action (chop,
fry) is not in the data and must not be guessed. The proposed tables and the
animation manifest are in [SMART_CART.md](SMART_CART.md#future-cooking-animations-design-only-not-implemented).
To buy, call `POST /cart/recipes/{id}/missing` with `quoteFingerprint`, the same
servings and the same confirmed ingredients.
