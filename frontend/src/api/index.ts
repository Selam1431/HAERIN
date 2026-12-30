// Every endpoint the shop uses, and nothing else. tests/contract.test.ts checks
// each path against the repository's OpenAPI files.
import type * as T from '../types/api';
import { expect, request } from './client';

/** Ollama may need this long; the backend itself gives up after 30 seconds. */
const AI_TIMEOUT = 40_000;
type S = AbortSignal | undefined;
const list = <X>(value: X[]) => expect(value, Array.isArray);

export const api = {
  login: async (username: string, password: string) =>
    expect(
      await request<T.LoginResponse>('/login', {
        method: 'POST',
        body: { username, password },
        anonymous: true,
      }),
      (r) => r.token && r.user.username,
    ),
  register: (username: string, password: string, confirmPassword: string) =>
    request<T.User>('/register', {
      method: 'POST',
      // The DTO requires a role. The server ignores it and always creates a customer.
      body: { username, password, confirmPassword, role: 'USER' },
      anonymous: true,
    }),

  categories: async (signal?: S) => list(await request<T.Category[]>('/categories', { signal })),
  products: async (filter: T.ProductFilter = {}, signal?: S) =>
    list(await request<T.Product[]>('/products', { query: { ...filter }, signal })),
  product: async (id: number, signal?: S) =>
    expect(await request<T.Product>(`/products/${id}`, { signal }), (p) => p.productId),

  cart: async (signal?: S) => cart(await request<T.Cart>('/cart', { signal })),
  addToCart: async (id: number) =>
    cart(await request<T.Cart>(`/cart/products/${id}`, { method: 'POST' })),
  setCartQuantity: async (id: number, quantity: number) =>
    cart(await request<T.Cart>(`/cart/products/${id}`, { method: 'PUT', body: { quantity } })),
  removeFromCart: async (id: number) =>
    cart(await request<T.Cart>(`/cart/products/${id}`, { method: 'DELETE' })),
  clearCart: async () => cart(await request<T.Cart>('/cart', { method: 'DELETE' })),

  /** Never abort or repeat this. See placeOrder in pages/Checkout. */
  checkout: async () =>
    expect(
      await request<T.Order>('/orders', { method: 'POST', timeout: 0 }),
      (o) => o.orderId && Array.isArray(o.items),
    ),

  /** One page of the customer's own orders, newest first, as they were confirmed. */
  orders: async (page: number, size: number, signal?: S): Promise<T.OrderPage> => {
    let total = NaN;
    const orders = list(
      await request<T.Order[]>('/orders', {
        query: { page, size },
        signal,
        onHeaders: (headers) => (total = Number(headers.get('X-Total-Count') ?? NaN)),
      }),
    );
    // Without the header, assume that nothing follows.
    return { orders, total: Number.isNaN(total) ? page * size + orders.length : total };
  },
  order: async (id: number, signal?: S) =>
    expect(
      await request<T.Order>(`/orders/${id}`, { signal }),
      (o) => o.orderId && Array.isArray(o.items),
    ),

  profile: async (signal?: S) =>
    expect(await request<T.Profile>('/profile', { signal }), (p) => 'firstName' in p),
  saveProfile: (profile: T.ProfileFields) =>
    request<T.Profile>('/profile', { method: 'PUT', body: profile }),

  countries: async (signal?: S) =>
    list(await request<T.CountrySummary[]>('/countries', { signal })),
  country: async (id: number, signal?: S) =>
    expect(await request<T.CountryDetail>(`/countries/${id}`, { signal }), (c) => c.countryId),
  countryRecipes: async (id: number, signal?: S) =>
    page(
      await request<T.Page<T.RecipeSummary>>(`/countries/${id}/recipes`, {
        query: { size: 50 },
        signal,
      }),
    ),

  recipes: async (filter: T.RecipeFilter = {}, signal?: S) =>
    page(
      await request<T.Page<T.RecipeSummary>>('/recipes', {
        query: { size: 50, ...filter },
        signal,
      }),
    ),
  recipe: async (id: number, signal?: S) =>
    expect(await request<T.RecipeDetail>(`/recipes/${id}`, { signal }), (r) => r.recipeId),
  recipeIngredients: async (id: number, signal?: S) =>
    expect(await request<T.RecipeIngredients>(`/recipes/${id}/ingredients`, { signal }), (r) =>
      Array.isArray(r.ingredients),
    ),
  recipeSteps: async (id: number, signal?: S) =>
    expect(await request<T.RecipeSteps>(`/recipes/${id}/steps`, { signal }), (r) =>
      Array.isArray(r.steps),
    ),

  quote: async (id: number, selection: T.Selection, signal?: S) =>
    expect(
      await request<T.RecommendationDetail>(`/cart/recommendations/${id}`, {
        query: { ...selection },
        signal,
      }),
      (r) => r.recommendation.quoteFingerprint && Array.isArray(r.recommendation.ingredients),
    ),
  addMissing: async (id: number, body: T.AddMissingRequest) =>
    expect(
      await request<T.AddMissingResponse>(`/cart/recipes/${id}/missing`, { method: 'POST', body }),
      (r) => Array.isArray(r.addedItems) && r.cart.items,
    ),
  explain: async (id: number, selection: T.Selection, signal?: S) =>
    expect(
      await request<T.Explanation>(`/cart/recommendations/${id}/explanation`, {
        method: 'POST',
        body: selection,
        signal,
        timeout: AI_TIMEOUT,
      }),
      (r) => typeof r.text === 'string',
    ),
  discover: async (body: T.ChefRequest, signal?: S) =>
    expect(
      await request<T.ChefResponse>('/chef/discover', {
        method: 'POST',
        body,
        signal,
        timeout: AI_TIMEOUT,
      }),
      (r) =>
        r.outcome &&
        Array.isArray(r.results) &&
        r.results.every((x) => x.recommendation.recipe.recipeId && x.costs.fullRecipe),
    ),
};

function cart(value: T.Cart) {
  return expect(
    value,
    (c) => typeof c.items === 'object' && c.items && typeof c.total === 'number',
  );
}
function page<X>(value: T.Page<X>) {
  return expect(value, (p) => Array.isArray(p.content));
}

/** Method and OpenAPI path of everything above, for the contract test. */
export const ENDPOINTS: [method: string, path: string][] = [
  ['post', '/login'],
  ['post', '/register'],
  ['get', '/categories'],
  ['get', '/products'],
  ['get', '/products/{id}'],
  ['get', '/cart'],
  ['post', '/cart/products/{productId}'],
  ['put', '/cart/products/{productId}'],
  ['delete', '/cart/products/{productId}'],
  ['delete', '/cart'],
  ['post', '/orders'],
  ['get', '/orders'],
  ['get', '/orders/{orderId}'],
  ['get', '/profile'],
  ['put', '/profile'],
  ['get', '/countries'],
  ['get', '/countries/{id}'],
  ['get', '/countries/{id}/recipes'],
  ['get', '/recipes'],
  ['get', '/recipes/{id}'],
  ['get', '/recipes/{id}/ingredients'],
  ['get', '/recipes/{id}/steps'],
  ['get', '/cart/recommendations/{recipeId}'],
  ['post', '/cart/recipes/{recipeId}/missing'],
  ['post', '/cart/recommendations/{recipeId}/explanation'],
  ['post', '/chef/discover'],
];
