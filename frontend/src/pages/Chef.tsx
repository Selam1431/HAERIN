import { useEffect, useMemo, useState } from 'react';
import type { FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { api } from '../api';
import { ApiError, messageOf } from '../api/client';
import { ProductImage } from '../components/product';
import { ALLERGY_NOTE, DishImage, ShoppingList } from '../components/recipe';
import { Banner, Go, Loading, Problem, useTitle } from '../components/ui';
import { DEPARTMENTS } from '../content/departments';
import { useCountries } from '../hooks/useCountries';
import { useQuery } from '../hooks/useQuery';
import { useRecipeIndex } from '../hooks/useRecipeIndex';
import type { IndexedRecipe } from '../hooks/useRecipeIndex';
import { useProducts } from '../hooks/useProducts';
import { departmentOf } from '../content/departments';
import { TAGS, duration, money, plural, recipePath, studioPath } from '../lib/format';
import { useAuth } from '../state/auth';
import { useCart } from '../state/cart';
import { useKitchen } from '../state/kitchen';
import type {
  AiFallbackReason,
  ChefCriteria,
  ChefRequest,
  ChefResponse,
  ChefResult,
  CostBasis,
  DietaryTag,
  Explanation,
} from '../types/api';

const HIDE: DietaryTag[] = [
  'MEAT',
  'PORK',
  'DAIRY',
  'EGG',
  'GLUTEN',
  'SOY',
  'PEANUT',
  'SESAME',
  'ALCOHOL',
];
const BASIS: Record<CostBasis, [keyof ChefResult['costs'], string]> = {
  FULL_RECIPE: ['fullRecipe', 'for everything in the recipe'],
  WITH_CART: ['withCart', 'on top of your basket'],
  WITH_CONFIRMED: ['withConfirmed', 'on top of what you have at home'],
  WITH_CART_AND_CONFIRMED: [
    'withCartAndConfirmed',
    'on top of your basket and what you have at home',
  ],
};
const WHY: Record<AiFallbackReason, string> = {
  DISABLED: 'Smart search is switched off, so these match your words directly.',
  BUSY: 'Smart search is busy, so these match your words directly.',
  UNAVAILABLE: 'Smart search is not answering, so these match your words directly.',
  INVALID_RESPONSE: 'Smart search gave no usable answer, so these match your words directly.',
  INDEXING: 'Smart search is still getting ready, so these match your words directly.',
};
interface Controls {
  time: number;
  country: number;
  hide: DietaryTag | '';
  budget: string;
}
const NONE: Controls = { time: 0, country: 0, hide: '', budget: '' };

const budgetOf = (text: string) => {
  const n = Number(text);
  return /^\d{1,5}(\.\d{1,2})?$/.test(text) && n >= 0.01 && n <= 10_000 ? n : undefined;
};

export default function Chef() {
  useTitle('Personal Chef');
  const { session } = useAuth();
  const { cart, lines } = useCart();
  const { atHome, toggle, clear } = useKitchen();
  const index = useRecipeIndex();
  const products = useProducts();
  const countries = useCountries();
  const [shelf, setShelf] = useState('');
  const [controls, setControls] = useState<Controls>(NONE);
  const [words, setWords] = useState('');
  const [message, setMessage] = useState('');
  /** Criteria the chef offered and the visitor accepted. */
  const [base, setBase] = useState<ChefCriteria>({});

  // Ingredients the recipes really use, most useful first.
  const pantry = useMemo(() => {
    const entries = index.data ?? [];
    const all = new Map(
      entries
        .flatMap((e) => e.ingredients)
        .filter((i) => !i.staple && i.products.length)
        .map((i) => [i.ingredientId, i]),
    );
    const often = (id: number) =>
      entries.filter((e) => e.ingredients.some((i) => i.ingredientId === id)).length;
    return [...all.values()].sort((a, b) => often(b.ingredientId) - often(a.ingredientId));
  }, [index.data]);
  const shelfOf = (productId: number | undefined) => {
    const p = products.data?.find((x) => x.productId === productId);
    return p && departmentOf(p)?.slug;
  };
  const shelves = DEPARTMENTS.filter((d) =>
    pantry.some((i) => shelfOf(i.products[0]?.productId) === d.slug),
  );
  const shown = pantry.filter((i) => !shelf || shelfOf(i.products[0]?.productId) === shelf);
  const inBasket = (productId: number | undefined) =>
    productId !== undefined && !!cart?.items[productId];

  const budget = budgetOf(controls.budget);
  const useBasket = lines.length > 0;
  const request: ChefRequest = {
    message: message || undefined,
    limit: 5,
    criteria: {
      ...base,
      useCart: useBasket,
      confirmedIngredientIds: [...atHome].sort((a, b) => a - b),
      ...(controls.time && { maxTotalMinutes: controls.time }),
      ...(controls.country && { countryIds: [controls.country] }),
      ...(controls.hide && {
        excludedTags: [...new Set([...(base.excludedTags ?? []), controls.hide])],
      }),
      ...(budget && { maxBudget: budget }),
    },
  };
  const asked =
    atHome.length > 0 ||
    useBasket ||
    !!message ||
    !!controls.time ||
    !!controls.country ||
    !!controls.hide ||
    !!budget ||
    Object.keys(base).length > 0;
  const basket = lines.map((l) => `${l.product.productId}x${l.quantity}`).join();
  const wanted = session && cart && asked ? JSON.stringify([request, basket]) : null;
  const [key, setKey] = useState<string | null>(null);
  useEffect(() => {
    // Wait for a pause in tapping before asking.
    const timer = setTimeout(() => setKey(wanted), 350);
    return () => clearTimeout(timer);
  }, [wanted]);
  const answer = useQuery(
    key && `chef:${key}`,
    (signal) => api.discover((JSON.parse(key ?? '[{}]') as [ChefRequest])[0], signal),
    { cached: false, keep: true },
  );

  const restart = () => {
    clear();
    setControls(NONE);
    setWords('');
    setMessage('');
    setBase({});
  };
  const accept = (criteria: ChefCriteria) => {
    // The chosen criteria already hold everything the message meant.
    setMessage('');
    setWords('');
    setControls(NONE);
    setBase(
      Object.fromEntries(
        Object.entries(criteria).filter(
          ([k, v]) =>
            v !== null &&
            !(Array.isArray(v) && !v.length) &&
            !['useCart', 'confirmedIngredientIds'].includes(k),
        ),
      ),
    );
  };
  const ask = (e: FormEvent) => {
    e.preventDefault();
    setBase({});
    setMessage(words.trim());
    if (words.trim() === message && answer.error) answer.reload();
  };

  return (
    <main className="chefp">
      <Banner image="s-cellar" position="50% 40%">
        <h1>What do you have?</h1>
        <p>Tap everything already in your kitchen. Your basket counts too.</p>
      </Banner>
      <div className="chef">
        <section className="kit" aria-label="Your kitchen">
          <div className="kinds" role="group" aria-label="Shelf">
            <button type="button" aria-pressed={!shelf} onClick={() => setShelf('')}>
              Everything
            </button>
            {shelves.map((d) => (
              <button
                key={d.slug}
                type="button"
                aria-pressed={shelf === d.slug}
                onClick={() => setShelf(d.slug)}
              >
                {d.name}
              </button>
            ))}
          </div>
          {index.error ? (
            <Problem error={index.error} retry={index.reload} />
          ) : index.loading ? (
            <Loading />
          ) : (
            <ul className="tiles">
              {shown.map((i) => {
                const product = i.products[0];
                const held = inBasket(product?.productId);
                return (
                  <li key={i.ingredientId}>
                    <button
                      type="button"
                      aria-pressed={atHome.includes(i.ingredientId) || held}
                      disabled={held && !atHome.includes(i.ingredientId)}
                      onClick={() => toggle(i.ingredientId)}
                    >
                      <ProductImage
                        imageUrl={product?.imageUrl}
                        name={i.name}
                        size="thumb"
                        decorative
                      />
                      <span>
                        {i.name}
                        {held ? ', in basket' : ''}
                      </span>
                    </button>
                  </li>
                );
              })}
            </ul>
          )}
        </section>
        <section className="find2" aria-label="What you could cook">
          <form className="askc" onSubmit={ask}>
            <label>
              Or say it in your own words
              <input
                type="text"
                maxLength={300}
                value={words}
                placeholder="Something warm, under 40 minutes, no pork"
                onChange={(e) => setWords(e.target.value)}
                disabled={!session}
              />
            </label>
            <button className="btn" disabled={!session || !words.trim()}>
              Ask
            </button>
          </form>
          <header>
            <p>
              {plural(atHome.length, 'ingredient')} at home
              {asked && (
                <button type="button" className="ul" onClick={restart}>
                  Start again
                </button>
              )}
            </p>
            <div>
              <label>
                Time
                <select
                  value={controls.time}
                  onChange={(e) => setControls({ ...controls, time: Number(e.target.value) })}
                >
                  <option value={0}>Any</option>
                  <option value={30}>Half an hour</option>
                  <option value={60}>An hour</option>
                </select>
              </label>
              <label>
                Country
                <select
                  value={controls.country}
                  onChange={(e) => setControls({ ...controls, country: Number(e.target.value) })}
                >
                  <option value={0}>Any</option>
                  {countries.data?.map((c) => (
                    <option key={c.countryId} value={c.countryId}>
                      {c.name}
                    </option>
                  ))}
                </select>
              </label>
              <label>
                Hide tagged
                <select
                  value={controls.hide}
                  onChange={(e) =>
                    setControls({ ...controls, hide: e.target.value as Controls['hide'] })
                  }
                >
                  <option value="">Nothing</option>
                  {HIDE.map((t) => (
                    <option key={t} value={t}>
                      {TAGS[t]}
                    </option>
                  ))}
                </select>
              </label>
              <label>
                Spend up to $
                <input
                  className="pr2"
                  type="number"
                  min="1"
                  max="10000"
                  step="1"
                  inputMode="decimal"
                  value={controls.budget}
                  aria-invalid={!!controls.budget && !budget}
                  onChange={(e) => setControls({ ...controls, budget: e.target.value })}
                />
              </label>
            </div>
          </header>
          {controls.hide && (
            <p className="fine">
              Hides recipes tagged {TAGS[controls.hide].toLowerCase()}. {ALLERGY_NOTE}
            </p>
          )}
          {!session ? (
            <SignIn />
          ) : !asked ? (
            <div className="none">
              <h2>Nothing yet</h2>
              <p>Choose an ingredient or two, or tell the chef what you feel like.</p>
            </div>
          ) : answer.error && !answer.loading ? (
            <ChefProblem
              error={answer.error}
              retry={answer.reload}
              plain={message ? () => setMessage('') : undefined}
            />
          ) : !answer.data ? (
            <Loading what="The chef is looking through the recipes" />
          ) : (
            <Answer
              data={answer.data}
              waiting={answer.loading || key !== wanted}
              accept={accept}
              entries={index.data ?? []}
              asked={message}
            />
          )}
        </section>
      </div>
    </main>
  );
}

const SignIn = () => {
  const navigate = useNavigate();
  return (
    <div className="none">
      <h2>The chef needs to know you</h2>
      <p>Sign in, and the chef checks what you have against our recipes, prices and stock.</p>
      <p>
        <button
          type="button"
          className="btn"
          onClick={() => navigate('/login', { state: { from: '/chef' } })}
        >
          Sign in
        </button>
      </p>
      <p>
        <Go to="/recipes" className="ul">
          Browse all recipes instead
        </Go>
      </p>
    </div>
  );
};

const ChefProblem = ({
  error,
  retry,
  plain,
}: {
  error: unknown;
  retry: () => void;
  plain?: () => void;
}) => {
  const slow = error instanceof ApiError && error.kind === 'timeout';
  return (
    <div className="none" role="alert">
      <h2>{slow ? 'The chef is taking too long' : 'The chef is not answering'}</h2>
      <p>{messageOf(error)}</p>
      <p>
        <button type="button" className="btn" onClick={retry}>
          Ask again
        </button>
      </p>
      {plain && (
        <p>
          <button type="button" className="ul" onClick={plain}>
            Match only what I tapped
          </button>
        </p>
      )}
      <p>
        <Go to="/recipes" className="ul">
          Browse all recipes
        </Go>
      </p>
    </div>
  );
};

function Answer({
  data,
  waiting,
  accept,
  entries,
  asked,
}: {
  data: ChefResponse;
  waiting: boolean;
  accept: (criteria: ChefCriteria) => void;
  entries: IndexedRecipe[];
  asked: string;
}) {
  const { toggle, atHome } = useKitchen();
  const [best, ...others] = data.results;
  const suggestions = data.suggestedConfirmations.filter((s) => !atHome.includes(s.ingredientId));
  return (
    <div aria-live="polite" aria-busy={waiting} className={waiting ? 'answer busy' : 'answer'}>
      {data.understood.length > 0 && (
        <p className="und">
          <span>Looking for</span>
          {data.understood.map((u) => (
            <b key={u.constraint + u.label}>{u.label}</b>
          ))}
        </p>
      )}
      {asked && data.search.fallbackReason && (
        <p className="fine">{WHY[data.search.fallbackReason]}</p>
      )}
      {data.clarifications.map((c) => (
        <div className="clar" key={c.reason + (c.term ?? '')}>
          <p>{c.message}</p>
          {c.options.map((o) => (
            <button key={o.label} type="button" className="ul" onClick={() => accept(o.criteria)}>
              {o.label}
            </button>
          ))}
        </div>
      ))}
      {best && <Best result={best} entries={entries} />}
      {others.map((r) => (
        <article className="also" key={r.recommendation.recipe.recipeId}>
          <Go to={recipePath(r.recommendation.recipe)} aria-hidden="true" tabIndex={-1}>
            <DishImage recipe={r.recommendation.recipe} />
          </Go>
          <div>
            <h3>
              <Go to={recipePath(r.recommendation.recipe)}>{r.recommendation.recipe.name}</Go>
            </h3>
            <Match result={r} />
            <p className="acts">
              <Go to={recipePath(r.recommendation.recipe)} className="ul">
                See the list
              </Go>
              <Go to={studioPath(r.recommendation.recipe)} className="ul">
                Open the Studio
              </Go>
            </p>
          </div>
        </article>
      ))}
      {!best && data.outcome !== 'CLARIFICATION_NEEDED' && (
        <div className="none">
          <h2>
            {data.outcome === 'CART_EMPTY' ? 'Your basket is empty' : 'No recipe fits all of that'}
          </h2>
          <p>
            {data.outcome === 'CART_EMPTY'
              ? 'Tap what you have at home, or put something in the basket.'
              : 'Loosen one thing and the chef will look again.'}
          </p>
        </div>
      )}
      {data.relaxations.length > 0 && (
        <div className="clar">
          {data.relaxations.map((r) => (
            <button
              key={r.constraint + r.label}
              type="button"
              className="ul"
              onClick={() => accept(r.criteria)}
            >
              {r.label}, {plural(r.matches, 'recipe')}
            </button>
          ))}
        </div>
      )}
      {suggestions.length > 0 && (
        <div className="clar">
          <p>Do you also have any of these?</p>
          {suggestions.map((s) => (
            <button
              key={s.ingredientId}
              type="button"
              className="ul"
              onClick={() => toggle(s.ingredientId)}
            >
              {s.name}
            </button>
          ))}
        </div>
      )}
      {data.notices.map((n) => (
        <p className="fine" key={n}>
          {n}
        </p>
      ))}
    </div>
  );
}

const Match = ({ result: { recommendation: r, costs } }: { result: ChefResult }) => {
  const [field, basis] = BASIS[costs.budgetBasis] ?? BASIS.FULL_RECIPE;
  const cost = costs[field] as ChefResult['costs']['fullRecipe'];
  const { coveredIngredients: got, requiredIngredients: all } = r.match;
  return (
    <>
      <p className="mt">
        <span className="mr" aria-hidden="true">
          {Array.from({ length: all }, (_, i) => (
            <i key={i} className={i < got ? 'y' : ''} />
          ))}
        </span>
        {got} of {all} store ingredients. {duration(r.recipe.totalMinutes)}.
        {r.readiness.confirmedAtHome ? ' Ready to cook.' : ''}
      </p>
      <p className="meta">
        {money(cost.amount)} {basis}
        {cost.complete ? '.' : ', not counting what we cannot supply right now.'}
      </p>
    </>
  );
};

function Best({ result, entries }: { result: ChefResult; entries: IndexedRecipe[] }) {
  const { recommendation: r } = result;
  const { recipe } = r;
  const { atHome } = useKitchen();
  const missing = r.ingredients.filter(
    (i) => i.required && ['MISSING', 'PARTIAL'].includes(i.coverageStatus),
  );
  const matched = r.ingredients.filter((i) =>
    ['IN_CART', 'CONFIRMED_BY_CUSTOMER'].includes(i.coverageStatus),
  );
  const entry = entries.find((e) => e.recipe.recipeId === recipe.recipeId);
  const [why, setWhy] = useState<Explanation | null>(null);
  const [asking, setAsking] = useState(false);
  const [failed, setFailed] = useState('');
  useEffect(() => {
    setWhy(null);
    setFailed('');
  }, [recipe.recipeId, atHome]);
  const explain = async () => {
    setAsking(true);
    setFailed('');
    try {
      const ids = new Set(r.ingredients.map((i) => i.ingredientId));
      setWhy(
        await api.explain(recipe.recipeId, {
          servings: r.servings,
          confirmedIngredientIds: atHome.filter((id) => ids.has(id)),
        }),
      );
    } catch (error) {
      setFailed(messageOf(error));
    } finally {
      setAsking(false);
    }
  };
  return (
    <article className="best">
      <Go to={recipePath(recipe)} aria-hidden="true" tabIndex={-1}>
        <DishImage key={recipe.recipeId} recipe={recipe} large />
      </Go>
      <h2>
        <Go to={recipePath(recipe)}>{recipe.name}</Go>
      </h2>
      <Match result={result} />
      {matched.length > 0 && (
        <p>
          <b>You have</b> {matched.map((i) => i.name.toLowerCase()).join(', ')}.
        </p>
      )}
      {missing.length > 0 && (
        <p>
          <b>Still needed</b> {missing.map((i) => i.name.toLowerCase()).join(', ')}.
        </p>
      )}
      {why ? (
        <blockquote>
          {why.text}
          <small>
            {why.source === 'AI_SELECTED'
              ? 'Phrases chosen by our AI, facts from the store.'
              : 'Written from the store’s own facts.'}
          </small>
        </blockquote>
      ) : (
        <button type="button" className="ul" disabled={asking} onClick={() => void explain()}>
          {asking ? 'Thinking' : 'Why this one?'}
        </button>
      )}
      {failed && (
        <p className="err" role="alert">
          {failed}
        </p>
      )}
      <p className="acts">
        <Go to={studioPath(recipe)} className="btn">
          Open the Studio
        </Go>
        <Go to={recipePath(recipe)} className="ul">
          Read the recipe
        </Go>
      </p>
      {entry && (
        <ShoppingList
          key={recipe.recipeId}
          recipe={recipe}
          data={{
            recipeId: recipe.recipeId,
            servings: entry.recipe.servings,
            ingredients: entry.ingredients,
          }}
          servings={r.servings}
          compact
        />
      )}
    </article>
  );
}
