import { useState } from 'react';
import { useLocation, useNavigate } from 'react-router';
import { api } from '../api';
import { ApiError, messageOf } from '../api/client';
import { dishPhoto } from '../content/photos';
import { duration, money, plural, quantity, recipePath, scaled } from '../lib/format';
import { useAuth } from '../state/auth';
import { useCart } from '../state/cart';
import { useKitchen } from '../state/kitchen';
import { useUi } from '../state/ui';
import { useQuote } from '../hooks/useQuote';
import type {
  IngredientMatch,
  RecipeIngredient,
  RecipeIngredients,
  RecipeSummary,
} from '../types/api';
import { ProductImage } from './product';
import { Go, Loading, Stepper } from './ui';

export const ALLERGY_NOTE =
  'Ingredient tags are a guide only and may be incomplete. Always check product labels. We cannot guarantee that any recipe is free from allergens.';
export const SAFETY_NOTE =
  'Wash hands and surfaces after touching raw meat or eggs. Use a food thermometer: 74 C / 165 F for poultry, 71 C / 160 F for ground meat. Refrigerate leftovers within 2 hours and reheat them to 74 C / 165 F.';

export const DishImage = ({
  recipe,
  eager,
  large,
}: {
  recipe: { slug: string; name: string };
  eager?: boolean;
  large?: boolean;
}) => {
  const dish = dishPhoto(recipe.slug);
  if (!dish)
    return (
      <span className="noimg small" role="img" aria-label={`${recipe.name}. Photograph to come`}>
        <b>{recipe.name}</b>
        <small>Photograph to come</small>
      </span>
    );
  return (
    <img
      src={large ? dish.src : dish.small}
      srcSet={`${dish.small} 640w, ${dish.src} 1200w`}
      sizes={large ? '(max-width:960px) 100vw, 58vw' : '(max-width:760px) 45vw, 25vw'}
      alt={dish.alt}
      loading={eager ? 'eager' : 'lazy'}
      decoding="async"
      style={{ objectPosition: dish.position }}
    />
  );
};

export const RecipeCard = ({ recipe }: { recipe: RecipeSummary }) => (
  <Go className="rc" to={recipePath(recipe)}>
    <span className="pic rv">
      <DishImage recipe={recipe} />
    </span>
    <h3>{recipe.name}</h3>
    <p>
      {recipe.countryName}, {duration(recipe.totalMinutes)}
    </p>
  </Go>
);

const status = (i: IngredientMatch, leftOut: boolean) => {
  if (leftOut) return 'Left out';
  switch (i.coverageStatus) {
    case 'IN_CART':
      return 'In your basket';
    case 'CONFIRMED_BY_CUSTOMER':
      return 'At home';
    case 'UNCONFIRMED_STAPLE':
      return `Do you have ${i.name.toLowerCase()}?`;
    default:
      if (i.purchaseStatus === 'NOT_SOLD') return 'We do not sell this';
      if (i.purchaseStatus === 'INSUFFICIENT_STOCK') return 'Not enough in stock';
      if (!i.purchase) return `Add ${quantity(i.missingQuantity, i.unit)}`;
      return i.coverageStatus === 'PARTIAL'
        ? `Add ${quantity(i.missingQuantity, i.unit)} more`
        : `${i.purchase.packages} × ${money(i.purchase.unitPrice)}`;
  }
};

/**
 * The shopping side of a recipe. For someone signed in, every status, package
 * count and price is the store's own quote. A visitor sees the recipe's amounts
 * and the price of one package, and is asked to sign in for the rest.
 */
export const ShoppingList = ({
  recipe,
  data,
  servings,
  onServings,
  leftOut = [],
  compact,
}: {
  recipe: { recipeId: number; slug: string; name: string };
  data: RecipeIngredients;
  servings: number;
  onServings?: (servings: number) => void;
  leftOut?: number[];
  compact?: boolean;
}) => {
  const { session } = useAuth();
  const { atHome, toggle } = useKitchen();
  const { accept, refresh, error: cartError } = useCart();
  const { say } = useUi();
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const [optional, setOptional] = useState<number[]>([]);
  const [sending, setSending] = useState(false);
  const [note, setNote] = useState('');

  const ids = new Set(data.ingredients.map((i) => i.ingredientId));
  const home = atHome.filter((id) => ids.has(id));
  // The quote has no field for "leaving this out". An ingredient that is left
  // out needs no buying, which is exactly what a confirmed one means to it.
  const quote = useQuote(
    recipe.recipeId,
    servings,
    [...new Set([...home, ...leftOut.filter((id) => ids.has(id))])],
    { optional: optional.filter((id) => !leftOut.includes(id)) },
  );
  const answer = quote.data?.recommendation;
  const live = answer?.recipe.recipeId === recipe.recipeId ? answer : undefined;
  const byId = new Map(live?.ingredients.map((i) => [i.ingredientId, i]));
  const buying =
    live?.ingredients.filter((i) => i.purchase && i.purchaseStatus === 'AVAILABLE') ?? [];
  const blocked =
    live?.ingredients.filter(
      (i) => i.required && ['NOT_SOLD', 'INSUFFICIENT_STOCK'].includes(i.purchaseStatus),
    ) ?? [];

  const signIn = () =>
    navigate('/login', { state: { from: pathname, note: `Sign in to shop for ${recipe.name}.` } });

  const buy = async () => {
    if (!live || sending) return;
    setSending(true);
    setNote('');
    try {
      const result = await api.addMissing(recipe.recipeId, {
        quoteFingerprint: live.quoteFingerprint,
        ...quote.selection,
      });
      accept(result.cart);
      const n = result.addedItems.length;
      say(
        n
          ? `${plural(n, 'ingredient')} added, ${money(result.addedSubtotal)}`
          : 'Nothing was missing',
        {
          basket: true,
        },
      );
    } catch (error) {
      if (error instanceof ApiError && error.kind === 'conflict') {
        setNote('Prices or stock have changed, so nothing was added. This is the new list.');
        await refresh();
        quote.reload();
      } else {
        setNote(messageOf(error));
        if (error instanceof ApiError && error.outcomeUnknown) await refresh();
      }
    } finally {
      setSending(false);
    }
  };

  return (
    <div className={compact ? 'ri compact' : 'ri'}>
      <header>
        <h2>Shopping</h2>
        {onServings && (
          <label>
            Serves
            <Stepper value={servings} onChange={onServings} max={100} label="servings" />
          </label>
        )}
      </header>
      {live && (
        <p className="meta" role="status">
          {live.match.coveredIngredients} of {live.match.requiredIngredients} store ingredients
          {live.readiness.confirmedAtHome && !leftOut.length ? '. Ready to cook.' : ''}
        </p>
      )}
      <ul className="shoplist">
        {data.ingredients.map((i) => {
          const now = byId.get(i.ingredientId);
          const out = leftOut.includes(i.ingredientId);
          const amount = now
            ? quantity(now.requiredQuantity, now.unit)
            : quantity(scaled(i.displayQuantity, servings, data.servings), i.displayUnit);
          const pack = i.products[0];
          return (
            <li className="row" key={i.ingredientId}>
              <IngredientImage ingredient={i} />
              <div>
                {pack ? (
                  <Go to={`/products/${pack.productId}`}>{i.name}</Go>
                ) : (
                  <span>{i.name}</span>
                )}
                <small>
                  {amount}
                  {i.preparation ? `, ${i.preparation}` : ''}
                </small>
                {now?.cartExceedsStock && (
                  <small className="low">Your basket holds more than we have left.</small>
                )}
              </div>
              <span className="st">
                {now
                  ? status(now, out)
                  : pack
                    ? `${money(pack.price)}${pack.inStock ? '' : ', sold out'}`
                    : 'From your cupboard'}
                {session && !out && (
                  <label className="home">
                    <input
                      type="checkbox"
                      checked={home.includes(i.ingredientId)}
                      onChange={() => toggle(i.ingredientId)}
                      aria-label={`I have ${i.name.toLowerCase()}`}
                    />
                    I have it
                  </label>
                )}
                {session && i.optional && !out && (
                  <label className="home">
                    <input
                      type="checkbox"
                      checked={optional.includes(i.ingredientId)}
                      onChange={() =>
                        setOptional((o) =>
                          o.includes(i.ingredientId)
                            ? o.filter((x) => x !== i.ingredientId)
                            : [...o, i.ingredientId],
                        )
                      }
                    />
                    Include, optional
                  </label>
                )}
              </span>
            </li>
          );
        })}
      </ul>
      {!session ? (
        <>
          <button type="button" className="btn full" onClick={signIn}>
            Sign in to add what you need
          </button>
          <p className="fine">
            Prices are for one package. Once you sign in, the store works out how many you need.
          </p>
        </>
      ) : !live ? (
        quote.error || cartError ? (
          <p className="err" role="alert">
            {messageOf(quote.error ?? cartError)}{' '}
            <button
              type="button"
              className="ul"
              onClick={() => (cartError ? void refresh() : quote.reload())}
            >
              Try again
            </button>
          </p>
        ) : (
          <Loading what="Checking prices and stock" />
        )
      ) : (
        <>
          {blocked.length > 0 && (
            <p className="err" role="status">
              We cannot supply {blocked.map((i) => i.name.toLowerCase()).join(', ')} for{' '}
              {plural(servings, 'serving')} right now.
            </p>
          )}
          {buying.length > 0 ? (
            <button
              type="button"
              className="btn full"
              disabled={sending || quote.loading}
              onClick={() => void buy()}
            >
              {sending
                ? 'Adding'
                : `Add ${plural(buying.length, 'ingredient')}, ${money(live.additionalCost)}`}
            </button>
          ) : (
            !blocked.length && (
              <p className="ok">Nothing to buy. Everything we sell for this is covered.</p>
            )
          )}
        </>
      )}
      <p className="rmsg" role="alert">
        {note}
      </p>
    </div>
  );
};

export const IngredientImage = ({ ingredient }: { ingredient: RecipeIngredient }) => (
  <ProductImage
    imageUrl={ingredient.products[0]?.imageUrl}
    name={ingredient.name}
    size="thumb"
    decorative
  />
);

export const Notes = () => (
  <div className="notes">
    <p className="fine">{SAFETY_NOTE}</p>
    <p className="fine">{ALLERGY_NOTE}</p>
  </div>
);
