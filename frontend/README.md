# HAERIN shop front

React, TypeScript, Vite and React Router. It talks only to the existing Spring
Boot API and contains no secrets.

## Run it

You need Node 22.12 or newer. Start the backend the way you already do, so that
it answers on `http://localhost:8080`, then:

```
cd frontend
npm ci
npm run dev
```

Open http://localhost:5173. The development server passes `/api/...` to the
backend. To use another address, copy `.env.example` to `.env.local` and change
`API_PROXY_TARGET`.

| Command | What it does |
| --- | --- |
| `npm run build` | Checks types and builds into `dist/` |
| `npm run preview` | Serves the build on http://localhost:4173 |
| `npm test` | Unit and page tests |
| `npm run test:e2e` | Browser tests. First run `npx playwright install chromium` |
| `npm run dev:mock` | A stand-in API on port 8099 for looking around without the backend. Set `API_PROXY_TARGET=http://127.0.0.1:8099`. It has one made-up account, defined in `tests/mock/api.mjs` |

## Run it in Docker

From the repository root, with the existing stack already running:

```
docker compose -f frontend/compose.yaml up --build -d
```

Open http://localhost:3000. This is a separate Compose project that starts one
container. It does not read, restart or recreate `mysql`, `api` or `ai-service`.
Set `FRONTEND_PORT` or `API_UPSTREAM` to change where it listens and which API
it uses. Stop it with `docker compose -f frontend/compose.yaml down`.

## Where things are

| Folder | Holds |
| --- | --- |
| `src/api` | The only code that calls the backend |
| `src/types/api.ts` | The backend's shapes, field for field |
| `src/state` | Sign-in, basket, Studio, kitchen and page state |
| `src/hooks`, `src/lib` | Loading data, timers, formatting |
| `src/content` | Journal writing, departments, Studio looks, photo credits |
| `src/components`, `src/pages` | The screens |
| `src/styles/haerin.css` | The approved design, unchanged |
| `src/styles/app.css` | What the working shop needed on top |
| `tests`, `e2e` | Tests and the stand-in API |

`src/content/studio.ts` says which pan, bowl or board belongs to each recipe
step, keyed by recipe slug and step number. Quantities, instructions and timers
come from the API. If you change a recipe's steps, review its entry. A recipe
without an entry still works, with every ingredient on a board.

## Behaviour worth knowing

- Prices, totals, packages, stock and recommendations are always the backend's.
- Changes are never repeated automatically. If the answer to a checkout is lost,
  the shop looks for the new order and opens its receipt. If it cannot tell, it
  warns against ordering twice.
- Receipts come from the order itself, so later price changes never alter them.
- The sign-in token is kept in the browser's local storage until it expires or
  the customer signs out. The security headers in `nginx.conf.template` limit
  what a script could do with it.
- Orders are asked for by the signed-in customer's token. The number in the
  address opens nothing that belongs to somebody else.
- "At home" answers are never saved, as `DATA_RULES.md` asks.

## Tests and your database

No test here reaches Spring Boot or MySQL. They use `tests/mock/api.mjs`, which
follows the controllers and DTOs and holds a copy of the seed data in memory.
`tests/contract.test.ts` also checks every endpoint against `../openapi.yaml`.

### Against the real API

Use your separate test database, never `food_store`. Start the backend on port
8081 with `food_store_test`, then set `API_PROXY_TARGET=http://localhost:8081`
and run `npm run dev`.

See also [docs/BACKEND_REQUESTS.md](docs/BACKEND_REQUESTS.md) and
[docs/PHOTOGRAPHY.md](docs/PHOTOGRAPHY.md).
