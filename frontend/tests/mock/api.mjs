// @ts-check
// A stand-in for the Spring Boot API, for tests only. It answers with the same
// shapes, status codes and messages, from a copy of the seed data, in memory.
// It never touches MySQL, and it is not part of the built site.
import { createHash } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';

/** @typedef {any} Any */
const seed = JSON.parse(readFileSync(join(process.cwd(), 'tests/mock/seed.json'), 'utf8'));
const cents = (/** @type {number} */ n) => Math.round((n + Number.EPSILON) * 100) / 100;
class Refusal extends Error {
  constructor(/** @type {number} */ status, /** @type {string} */ message) {
    super(message);
    this.status = status;
  }
}
const refuse = (/** @type {number} */ status, /** @type {string} */ message) => {
  throw new Refusal(status, message);
};
const token = (/** @type {string} */ sub, seconds = 108_000) => {
  const b = (/** @type {Any} */ o) => Buffer.from(JSON.stringify(o)).toString('base64url');
  return `${b({ alg: 'none' })}.${b({ sub, exp: Math.floor(Date.now() / 1000) + seconds })}.test`;
};

export function createApi() {
  /** @type {Any} */
  const db = structuredClone(seed);
  const products = db.products.map((/** @type {Any} */ p) => ({
    productId: p.product_id,
    name: p.name,
    price: p.price,
    categoryId: p.category_id,
    description: p.description,
    subCategory: p.subcategory,
    stock: p.stock,
    featured: !!p.featured,
    imageUrl: p.image_url,
  }));
  /** @type {Map<string, Any>} */
  const users = new Map();
  /** @type {Any[]} */
  const orders = [];
  /** @type {{ fail: Record<string, Any>, aiDown: boolean, log: string[], version: number }} */
  const state = { fail: {}, aiDown: false, log: [], version: 0 };
  const empty = {
    firstName: '',
    lastName: '',
    phone: '',
    email: '',
    address: '',
    city: '',
    state: '',
    zip: '',
  };
  const addUser = (
    /** @type {string} */ username,
    /** @type {string} */ password,
    profile = {},
  ) => {
    const user = {
      id: users.size + 1,
      username,
      password,
      cart: new Map(),
      profile: { ...empty, ...profile },
    };
    users.set(username.toLowerCase(), user);
    return user;
  };
  addUser('tester', 'test-only-pass', {
    firstName: 'Hana',
    lastName: 'Test',
    email: 'hana@example.test',
    address: '1 Test Street',
    city: 'Bellevue',
    state: 'WA',
    zip: '98007',
  });

  const ownOrders = (/** @type {Any} */ user) =>
    orders
      .filter((o) => o.userId === user.id)
      .map((o) => o.order)
      .reverse();
  const productOf = (/** @type {number} */ id) =>
    products.find((/** @type {Any} */ p) => p.productId === id) ?? refuse(404, 'Product not found');
  const cartOf = (/** @type {Any} */ user) => {
    /** @type {Record<string, Any>} */
    const items = {};
    let total = 0;
    for (const [id, quantity] of [...user.cart].sort((a, b) => a[0] - b[0])) {
      const product = productOf(id);
      const lineTotal = cents(product.price * quantity);
      items[id] = { product: { ...product }, quantity, discountPercent: 0, lineTotal };
      total += lineTotal;
    }
    return { items, total: cents(total) };
  };
  const recipeOf = (/** @type {number} */ id) =>
    db.recipes.find((/** @type {Any} */ r) => r.recipe_id === id) ??
    refuse(404, 'Recipe not found');
  const countryOf = (/** @type {number} */ id) =>
    db.countries.find((/** @type {Any} */ c) => c.country_id === id) ??
    refuse(404, 'Country not found');
  const minutes = (/** @type {Any} */ r) => r.prep_minutes + r.cook_minutes + r.rest_minutes;
  const tagsOf = (/** @type {number} */ recipeId) => [
    ...new Set(
      db.recipe_ingredients
        .filter((/** @type {Any} */ i) => i.recipe_id === recipeId)
        .flatMap((/** @type {Any} */ i) =>
          db.ingredient_tags
            .filter((/** @type {Any} */ t) => t.ingredient_id === i.ingredient_id)
            .map((/** @type {Any} */ t) => t.tag),
        ),
    ),
  ];
  const summary = (/** @type {Any} */ r) => {
    const c = countryOf(r.country_id);
    return {
      recipeId: r.recipe_id,
      slug: r.slug,
      name: r.name,
      localName: r.local_name,
      description: r.description,
      countryId: c.country_id,
      countryName: c.name,
      cuisineName: c.cuisine_name,
      servings: r.servings,
      totalMinutes: minutes(r),
      difficulty: r.difficulty,
      spiceLevel: r.spice_level,
    };
  };
  const country = (/** @type {Any} */ c) => ({
    countryId: c.country_id,
    isoCode: c.iso_code,
    name: c.name,
    cuisineName: c.cuisine_name,
    latitude: c.latitude,
    longitude: c.longitude,
    headline: c.headline,
  });
  const linesOf = (/** @type {number} */ recipeId) =>
    db.recipe_ingredients
      .filter((/** @type {Any} */ i) => i.recipe_id === recipeId)
      .sort((/** @type {Any} */ a, /** @type {Any} */ b) => a.sort_order - b.sort_order)
      .map((/** @type {Any} */ i) => ({
        ...i,
        info: db.ingredients.find((/** @type {Any} */ x) => x.ingredient_id === i.ingredient_id),
        packages: db.product_packages.filter(
          (/** @type {Any} */ p) => p.ingredient_id === i.ingredient_id,
        ),
      }));
  const page = (/** @type {Any[]} */ all, /** @type {URLSearchParams} */ q) => {
    const size = Number(q.get('size') ?? 20);
    const n = Number(q.get('page') ?? 0);
    if (!(size >= 1 && size <= 50)) refuse(400, 'Page size must be from 1 to 50');
    return {
      content: all.slice(n * size, n * size + size),
      page: n,
      size,
      totalElements: all.length,
      totalPages: Math.ceil(all.length / size),
    };
  };
  const findRecipes = (
    /** @type {URLSearchParams} */ q,
    countryId = Number(q.get('countryId')) || 0,
  ) => {
    const text = (q.get('search') ?? '').toLowerCase();
    const max = Number(q.get('maxTotalMinutes')) || Infinity;
    const heat = q.get('maxSpiceLevel');
    const hide = q.getAll('excludeTags');
    return db.recipes
      .filter(
        (/** @type {Any} */ r) =>
          (!countryId || r.country_id === countryId) &&
          `${r.name} ${r.description}`.toLowerCase().includes(text) &&
          minutes(r) <= max &&
          (heat === null || r.spice_level <= Number(heat)) &&
          !tagsOf(r.recipe_id).some((t) => hide.includes(t)),
      )
      .map(summary)
      .sort((/** @type {Any} */ a, /** @type {Any} */ b) => a.name.localeCompare(b.name));
  };
  const visual = (/** @type {string} */ key) => ({ key, state: 'UNAVAILABLE', assets: [] });

  const recommend = (
    /** @type {Any} */ user,
    /** @type {number} */ recipeId,
    /** @type {Any} */ s,
    strict = true,
  ) => {
    const recipe = recipeOf(recipeId);
    const lines = linesOf(recipeId);
    const servings = s.servings ?? recipe.servings;
    if (!(servings >= 1 && servings <= 100)) refuse(400, 'Servings must be from 1 to 100');
    const known = new Set(lines.map((/** @type {Any} */ l) => l.ingredient_id));
    const home = (s.confirmedIngredientIds ?? []).filter((/** @type {number} */ id) => {
      if (strict && !known.has(id)) refuse(400, 'A confirmed ingredient is not in this recipe');
      return known.has(id);
    });
    const cart = s.useCart === false ? new Map() : user.cart;
    const ingredients = lines.map((/** @type {Any} */ l) => {
      const required =
        !l.is_optional || (s.includedOptionalIngredientIds ?? []).includes(l.ingredient_id);
      const need = (l.required_quantity * servings) / recipe.servings;
      const have = l.packages.reduce(
        (/** @type {number} */ n, /** @type {Any} */ p) =>
          n + (cart.get(p.product_id) ?? 0) * p.package_quantity,
        0,
      );
      const missing = Math.max(0, need - have);
      const staple = !!l.info.is_staple;
      const confirmed = home.includes(l.ingredient_id);
      let coverage = missing <= 0 ? 'IN_CART' : have > 0 ? 'PARTIAL' : 'MISSING';
      if (confirmed) coverage = 'CONFIRMED_BY_CUSTOMER';
      else if (staple && missing > 0) coverage = 'UNCONFIRMED_STAPLE';
      let status = 'NOT_NEEDED';
      let purchase = null;
      if (required && ['PARTIAL', 'MISSING'].includes(coverage)) {
        const offer = l.packages[0];
        const product = offer && productOf(offer.product_id);
        const count = offer ? Math.ceil(missing / offer.package_quantity - 1e-9) : 0;
        if (!product) status = 'NOT_SOLD';
        else if (count > product.stock - (user.cart.get(product.productId) ?? 0))
          status = 'INSUFFICIENT_STOCK';
        else {
          status = 'AVAILABLE';
          purchase = {
            productId: product.productId,
            productName: product.name,
            packageQuantity: offer.package_quantity,
            packages: count,
            unitPrice: product.price,
            lineTotal: cents(product.price * count),
            visual: visual('product'),
          };
        }
      }
      return {
        ingredientId: l.ingredient_id,
        name: l.info.name,
        preparation: l.preparation,
        optional: !!l.is_optional,
        staple,
        required: required && !staple,
        coverageStatus: coverage,
        unit: l.info.base_unit,
        requiredQuantity: cents(need),
        cartQuantity: have,
        missingQuantity: confirmed ? 0 : cents(missing),
        purchaseStatus: status,
        purchase,
        cartExceedsStock: l.packages.some(
          (/** @type {Any} */ p) =>
            (user.cart.get(p.product_id) ?? 0) > productOf(p.product_id).stock,
        ),
        visual: visual('ingredient'),
      };
    });
    const needed = ingredients.filter((/** @type {Any} */ i) => i.required);
    const covered = needed.filter((/** @type {Any} */ i) =>
      ['IN_CART', 'CONFIRMED_BY_CUSTOMER'].includes(i.coverageStatus),
    ).length;
    const buying = ingredients.filter((/** @type {Any} */ i) => i.purchase);
    const cost = cents(
      buying.reduce((/** @type {number} */ n, /** @type {Any} */ i) => n + i.purchase.lineTotal, 0),
    );
    const c = countryOf(recipe.country_id);
    return {
      rank: null,
      recipe: {
        recipeId,
        slug: recipe.slug,
        name: recipe.name,
        localName: recipe.local_name,
        originalServings: recipe.servings,
        totalMinutes: minutes(recipe),
        difficulty: recipe.difficulty,
        spiceLevel: recipe.spice_level,
        visual: visual('recipe'),
      },
      country: {
        countryId: c.country_id,
        isoCode: c.iso_code,
        name: c.name,
        cuisineName: c.cuisine_name,
        visual: visual('country'),
      },
      servings,
      match: {
        coveredIngredients: covered,
        requiredIngredients: needed.length,
        percent: needed.length ? Math.floor((covered * 100) / needed.length) : null,
        quantityCoveragePercent: null,
      },
      readiness: {
        requiredInCart: needed.every((/** @type {Any} */ i) => i.coverageStatus === 'IN_CART'),
        missingPurchasable: needed.every(
          (/** @type {Any} */ i) => !['NOT_SOLD', 'INSUFFICIENT_STOCK'].includes(i.purchaseStatus),
        ),
        confirmedAtHome: ingredients.every(
          (/** @type {Any} */ i) => i.coverageStatus === 'CONFIRMED_BY_CUSTOMER',
        ),
      },
      additionalCost: cost,
      quoteFingerprint: createHash('sha256')
        .update(JSON.stringify([recipeId, servings, buying, state.version]))
        .digest('hex'),
      ingredients,
      summary: null,
    };
  };
  const steps = (/** @type {number} */ id) =>
    db.recipe_steps
      .filter((/** @type {Any} */ s) => s.recipe_id === id)
      .map((/** @type {Any} */ s, /** @type {number} */ i) => ({
        stepId: id * 100 + i,
        stepNumber: s.step_number,
        instruction: s.instruction,
        timerSeconds: s.timer_seconds,
      }));

  const CHEF = new Set(['message', 'criteria', 'limit']);
  const CRITERIA = new Set(
    'countryIds excludedCountryIds maxBudget maxTotalMinutes servings includedIngredients excludedIngredientIds excludedTags diets minSpiceLevel maxSpiceLevel difficulties useCart confirmedIngredientIds searchText'.split(
      ' ',
    ),
  );
  const discover = (/** @type {Any} */ user, /** @type {Any} */ body) => {
    if (
      Object.keys(body).some((k) => !CHEF.has(k)) ||
      Object.keys(body.criteria ?? {}).some((k) => !CRITERIA.has(k))
    )
      refuse(400, 'The request body is not valid JSON for this operation');
    const c = { ...(body.criteria ?? {}) };
    const said = (body.message ?? '').toLowerCase();
    const understood = [];
    const time = /under (\d+) minutes/.exec(said);
    if (time) {
      c.maxTotalMinutes = Number(time[1]);
      understood.push({ constraint: 'TIME', label: `Ready in ${time[1]} minutes or less` });
    }
    if (/no pork/.test(said)) {
      c.excludedTags = [...(c.excludedTags ?? []), 'PORK'];
      understood.push({ constraint: 'DIET', label: 'Hides recipes tagged PORK' });
    }
    const base = {
      understood,
      clarifications: [],
      relaxations: [],
      suggestedConfirmations: [],
      notices: [],
      results: [],
      totalMatches: 0,
      criteria: c,
    };
    if (/keto/.test(said))
      return {
        ...base,
        outcome: 'CLARIFICATION_NEEDED',
        clarifications: [
          {
            reason: 'UNSUPPORTED_RESTRICTION',
            term: 'keto',
            message: 'We cannot check recipes for keto.',
            options: [{ label: 'Search without it', criteria: c }],
          },
        ],
        search: { mode: 'NOT_NEEDED', fallbackReason: null },
      };
    const found = db.recipes
      .filter(
        (/** @type {Any} */ r) =>
          (!c.countryIds?.length || c.countryIds.includes(r.country_id)) &&
          (!c.maxTotalMinutes || minutes(r) <= c.maxTotalMinutes) &&
          !tagsOf(r.recipe_id).some((t) => (c.excludedTags ?? []).includes(t)),
      )
      .map((/** @type {Any} */ r) =>
        recommend(user, r.recipe_id, { ...c, servings: c.servings ?? undefined }, false),
      )
      .filter((/** @type {Any} */ r) => !c.maxBudget || r.additionalCost <= c.maxBudget)
      .sort(
        (/** @type {Any} */ a, /** @type {Any} */ b) =>
          (b.match.percent ?? 0) - (a.match.percent ?? 0) || a.additionalCost - b.additionalCost,
      );
    const home = !!c.confirmedIngredientIds?.length;
    const words = said && !understood.length;
    return {
      ...base,
      outcome: found.length ? 'FOUND' : 'NO_MATCHES',
      totalMatches: found.length,
      results: found
        .slice(0, body.limit ?? 6)
        .map((/** @type {Any} */ r, /** @type {number} */ i) => {
          const full = recommend({ cart: new Map() }, r.recipe.recipeId, { servings: r.servings });
          const cost = (/** @type {number} */ amount) => ({
            amount,
            complete: r.readiness.missingPurchasable,
          });
          return {
            recommendation: { ...r, rank: i + 1 },
            costs: {
              fullRecipe: cost(full.additionalCost),
              withCart: cost(r.additionalCost),
              withConfirmed: cost(r.additionalCost),
              withCartAndConfirmed: cost(r.additionalCost),
              budgetBasis: c.useCart
                ? home
                  ? 'WITH_CART_AND_CONFIRMED'
                  : 'WITH_CART'
                : home
                  ? 'WITH_CONFIRMED'
                  : 'FULL_RECIPE',
            },
            matchedIngredientIds: [],
            matchesSearchWords: null,
            stages: steps(r.recipe.recipeId),
          };
        }),
      search: words
        ? state.aiDown
          ? { mode: 'KEYWORDS', fallbackReason: 'UNAVAILABLE' }
          : { mode: 'HYBRID', fallbackReason: null }
        : { mode: 'NOT_NEEDED', fallbackReason: null },
    };
  };

  /**
   * @param {string} method
   * @param {string} url
   * @param {string | undefined} authorization
   * @param {Any} body
   */
  const route = (method, url, authorization, body) => {
    const { pathname: path, searchParams: q } = new URL(url, 'http://mock');
    const on = (/** @type {string} */ m, /** @type {RegExp} */ r) =>
      method === m ? r.exec(path) : null;
    let user = /** @type {Any} */ (null);
    if (authorization) {
      try {
        const claims = JSON.parse(
          Buffer.from(authorization.split('.')[1] ?? '', 'base64url').toString(),
        );
        if (claims.exp * 1000 > Date.now()) user = users.get(String(claims.sub).toLowerCase());
      } catch {
        /* treated as no token */
      }
    }
    let m;
    if (on('POST', /^\/login$/)) {
      const u = users.get(String(body?.username).toLowerCase());
      if (!u || u.password !== body.password) refuse(401, 'Invalid username or password.');
      return [
        200,
        {
          token: token(u.username),
          user: { id: u.id, username: u.username, authorities: [{ name: 'ROLE_USER' }] },
        },
      ];
    }
    if (on('POST', /^\/register$/)) {
      if (!body?.username || !body.password || !body.confirmPassword || !body.role)
        refuse(400, 'Validation failed');
      if (body.password !== body.confirmPassword) refuse(400, 'Passwords do not match.');
      if (users.has(body.username.toLowerCase())) refuse(400, 'User Already Exists.');
      const u = addUser(body.username, body.password);
      return [201, { id: u.id, username: u.username, authorities: [{ name: 'ROLE_USER' }] }];
    }
    if (on('GET', /^\/categories$/))
      return [
        200,
        db.categories.map((/** @type {Any} */ c) => ({
          categoryId: c.category_id,
          name: c.name,
          description: c.description,
        })),
      ];
    if (on('GET', /^\/products$/)) {
      const cat = q.get('cat');
      const min = Number(q.get('minPrice') ?? 0);
      const max = Number(q.get('maxPrice') ?? Infinity);
      const sub = q.get('subCategory');
      return [
        200,
        products.filter(
          (/** @type {Any} */ p) =>
            (!cat || p.categoryId === Number(cat)) &&
            p.price >= min &&
            p.price <= max &&
            (!sub || p.subCategory === sub),
        ),
      ];
    }
    if ((m = on('GET', /^\/products\/(\d+)$/))) return [200, productOf(Number(m[1]))];
    if (on('GET', /^\/countries$/)) return [200, db.countries.map(country)];
    if ((m = on('GET', /^\/countries\/(\d+)$/))) {
      const c = countryOf(Number(m[1]));
      return [200, { ...country(c), description: c.description, media: [] }];
    }
    if ((m = on('GET', /^\/countries\/(\d+)\/recipes$/))) {
      countryOf(Number(m[1]));
      return [200, page(findRecipes(new URLSearchParams(), Number(m[1])), q)];
    }
    if (on('GET', /^\/recipes$/)) return [200, page(findRecipes(q), q)];
    if ((m = on('GET', /^\/recipes\/(\d+)$/))) {
      const r = recipeOf(Number(m[1]));
      const c = countryOf(r.country_id);
      const { countryId, countryName, cuisineName, ...rest } = summary(r);
      return [
        200,
        {
          ...rest,
          story: r.story,
          prepMinutes: r.prep_minutes,
          cookMinutes: r.cook_minutes,
          restMinutes: r.rest_minutes,
          country: { countryId, isoCode: c.iso_code, name: countryName, cuisineName },
          ingredientTags: tagsOf(r.recipe_id),
          media: [],
        },
      ];
    }
    if ((m = on('GET', /^\/recipes\/(\d+)\/ingredients$/))) {
      const r = recipeOf(Number(m[1]));
      return [
        200,
        {
          recipeId: r.recipe_id,
          servings: r.servings,
          ingredients: linesOf(r.recipe_id).map((/** @type {Any} */ l) => ({
            ingredientId: l.ingredient_id,
            name: l.info.name,
            displayQuantity: l.display_quantity,
            displayUnit: l.display_unit,
            requiredQuantity: l.required_quantity,
            baseUnit: l.info.base_unit,
            preparation: l.preparation,
            optional: !!l.is_optional,
            staple: !!l.info.is_staple,
            products: l.packages.map((/** @type {Any} */ o) => {
              const p = productOf(o.product_id);
              return {
                productId: p.productId,
                name: p.name,
                price: p.price,
                packageQuantity: o.package_quantity,
                packageUnit: l.info.base_unit,
                inStock: p.stock > 0,
                imageUrl: p.imageUrl,
              };
            }),
          })),
        },
      ];
    }
    if ((m = on('GET', /^\/recipes\/(\d+)\/steps$/))) {
      const id = recipeOf(Number(m[1])).recipe_id;
      return [
        200,
        {
          recipeId: id,
          steps: steps(id).map((/** @type {Any} */ s) => ({ ...s, stepId: undefined })),
        },
      ];
    }

    if (!user) refuse(401, 'Unauthorized');
    if (on('GET', /^\/cart$/)) return [200, cartOf(user)];
    if (on('DELETE', /^\/cart$/)) {
      user.cart.clear();
      return [200, cartOf(user)];
    }
    if ((m = on('POST', /^\/cart\/products\/(\d+)$/))) {
      const p = productOf(Number(m[1]));
      const now = user.cart.get(p.productId) ?? 0;
      if (now >= p.stock) refuse(409, 'Insufficient product stock');
      user.cart.set(p.productId, now + 1);
      return [201, cartOf(user)];
    }
    if ((m = on('PUT', /^\/cart\/products\/(\d+)$/))) {
      const p = productOf(Number(m[1]));
      if (!(body?.quantity > 0)) refuse(400, 'Quantity must be greater than zero');
      if (!user.cart.has(p.productId)) refuse(404, 'Product is not in the cart');
      if (body.quantity > p.stock) refuse(409, 'Insufficient product stock');
      user.cart.set(p.productId, body.quantity);
      return [200, cartOf(user)];
    }
    if ((m = on('DELETE', /^\/cart\/products\/(\d+)$/))) {
      if (!user.cart.delete(Number(m[1]))) refuse(404, 'Product not found in cart');
      return [200, cartOf(user)];
    }
    if (on('GET', /^\/orders$/)) {
      const whole = (
        /** @type {string} */ k,
        /** @type {[number, number, number]} */ [d, a, b],
      ) => {
        const n = Number(q.get(k) || d);
        return Number.isInteger(n) && n >= a && n <= b ? n : refuse(400, 'Bad Request');
      };
      const page = whole('page', [0, 0, 100000]);
      const size = whole('size', [20, 1, 50]);
      const mine = ownOrders(user);
      return [
        200,
        mine.slice(page * size, (page + 1) * size),
        { 'X-Total-Count': String(mine.length) },
      ];
    }
    if ((m = on('GET', /^\/orders\/(\d+)$/))) {
      const id = Number(m[1]);
      return [
        200,
        ownOrders(user).find((/** @type {Any} */ o) => o.orderId === id) ??
          refuse(404, 'Order not found'),
      ];
    }
    if (on('GET', /^\/profile$/)) return [200, { userId: user.id, ...user.profile }];
    if (on('PUT', /^\/profile$/)) {
      if (Object.keys(empty).some((k) => typeof body?.[k] !== 'string'))
        refuse(400, 'Validation failed');
      user.profile = Object.fromEntries(Object.keys(empty).map((k) => [k, body[k]]));
      return [200, { userId: user.id, ...user.profile }];
    }
    if (on('POST', /^\/orders$/)) {
      if (!user.cart.size) refuse(400, 'Shopping cart is empty');
      const to = user.profile;
      if (!to.address || !to.city || !to.state || !to.zip)
        refuse(400, 'Please complete your shipping address before checkout');
      for (const [id, n] of user.cart)
        if (n > productOf(id).stock) refuse(409, `Insufficient stock for ${productOf(id).name}`);
      const cart = cartOf(user);
      for (const [id, n] of user.cart) productOf(id).stock -= n;
      user.cart.clear();
      const order = {
        orderId: 1001 + orders.length,
        date: new Date().toISOString().replace('Z', ''),
        customerName: [to.firstName, to.lastName].filter(Boolean).join(' ') || null,
        productNamesRecorded: true,
        address: to.address,
        city: to.city,
        state: to.state,
        zip: to.zip,
        items: Object.values(cart.items).map((l) => ({
          productId: l.product.productId,
          productName: l.product.name,
          salesPrice: l.product.price,
          quantity: l.quantity,
          discount: 0,
          lineTotal: l.lineTotal,
        })),
        subtotal: cart.total,
        shippingAmount: 0,
        discount: 0,
        total: cart.total,
      };
      orders.push({ userId: user.id, order });
      return [201, order];
    }
    const numbers = (/** @type {string} */ k) =>
      q
        .getAll(k)
        .flatMap((v) => v.split(','))
        .filter(Boolean)
        .map(Number);
    if ((m = on('GET', /^\/cart\/recommendations\/(\d+)$/))) {
      const id = Number(m[1]);
      return [
        200,
        {
          recommendation: recommend(user, id, {
            servings: q.has('servings') ? Number(q.get('servings')) : undefined,
            confirmedIngredientIds: numbers('confirmedIngredientIds'),
            includedOptionalIngredientIds: numbers('includedOptionalIngredientIds'),
          }),
          stages: steps(id),
          notices: [],
        },
      ];
    }
    if ((m = on('POST', /^\/cart\/recommendations\/(\d+)\/explanation$/))) {
      const r = recommend(user, Number(m[1]), body ?? {});
      return [
        200,
        {
          recipeId: r.recipe.recipeId,
          text: `Bring a taste of ${r.country.name} to your table with ${r.recipe.name}. ${r.match.coveredIngredients} of ${r.match.requiredIngredients} required store ingredients are covered.`,
          source: state.aiDown ? 'TEMPLATE' : 'AI_SELECTED',
          fallbackReason: state.aiDown ? 'UNAVAILABLE' : null,
        },
      ];
    }
    if ((m = on('POST', /^\/cart\/recipes\/(\d+)\/missing$/))) {
      const r = recommend(user, Number(m[1]), body ?? {});
      const buying = r.ingredients.filter((/** @type {Any} */ i) => i.purchase);
      if (buying.length && r.quoteFingerprint !== body?.quoteFingerprint)
        refuse(
          409,
          'This recommendation has changed. Nothing was added. Please review the updated recommendation',
        );
      for (const { purchase } of buying)
        user.cart.set(
          purchase.productId,
          (user.cart.get(purchase.productId) ?? 0) + purchase.packages,
        );
      return [
        buying.length ? 201 : 200,
        {
          recipeId: r.recipe.recipeId,
          recipeName: r.recipe.name,
          servings: r.servings,
          addedItems: buying.map((/** @type {Any} */ i) => ({
            ingredientId: i.ingredientId,
            ingredientName: i.name,
            missingQuantity: i.missingQuantity,
            unit: i.unit,
            productId: i.purchase.productId,
            productName: i.purchase.productName,
            packageQuantity: i.purchase.packageQuantity,
            packagesAdded: i.purchase.packages,
            unitPrice: i.purchase.unitPrice,
            lineTotal: i.purchase.lineTotal,
          })),
          addedSubtotal: r.additionalCost,
          unavailable: [],
          cart: cartOf(user),
        },
      ];
    }
    if (on('POST', /^\/chef\/discover$/)) return [200, discover(user, body ?? {})];
    return refuse(404, 'Not Found');
  };

  return {
    state,
    orders,
    products,
    users,
    token,
    /**
     * @param {string} method
     * @param {string} url
     * @param {string | undefined} authorization
     * @param {Any} body
     * @returns {{ status: number, body: Any, raw?: string, drop?: boolean, headers?: Record<string, string> }}
     */
    handle(method, url, authorization, body) {
      const key = `${method} ${url.split('?')[0]}`;
      state.log.push(key);
      const fault = state.fail[key];
      if (fault) {
        if (fault.once) delete state.fail[key];
        // "after" does the work and then loses the answer.
        if (fault.after) route(method, url, authorization, body);
        if (fault.drop) return { status: 0, body: null, drop: true };
        if (fault.raw !== undefined)
          return { status: fault.status ?? 200, body: null, raw: fault.raw };
        return {
          status: fault.status,
          body: {
            status: fault.status,
            error: 'Error',
            message: fault.message ?? 'Internal detail that must stay hidden',
          },
        };
      }
      try {
        const [status, answer, headers] = /** @type {[number, Any, Any]} */ (
          route(method, url, authorization, body)
        );
        return { status, body: structuredClone(answer), headers };
      } catch (error) {
        if (!(error instanceof Refusal)) throw error;
        return {
          status: error.status,
          body: { status: error.status, error: 'Error', message: error.message },
        };
      }
    },
  };
}
