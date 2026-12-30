import { api } from '../api';
import { useAuth } from '../state/auth';
import { useCart } from '../state/cart';
import { useQuery } from './useQuery';

/**
 * What the store says is still needed for a recipe, with packages and cost.
 * It is asked again whenever the basket, servings or answers change.
 */
export function useQuote(
  recipeId: number,
  servings: number,
  confirmedIngredientIds: number[],
  options: { optional?: number[]; staples?: number[] } = {},
) {
  const { session } = useAuth();
  const { cart } = useCart();
  const selection = {
    servings,
    confirmedIngredientIds: [...confirmedIngredientIds].sort((a, b) => a - b),
    includedOptionalIngredientIds: options.optional ?? [],
    includedStapleIngredientIds: options.staples ?? [],
  };
  const basket = Object.entries(cart?.items ?? {})
    .map(([id, l]) => `${id}x${l.quantity}`)
    .join();
  const key = session && cart ? `quote:${recipeId}:${JSON.stringify(selection)}:${basket}` : null;
  const query = useQuery(key, (signal) => api.quote(recipeId, selection, signal), {
    cached: false,
    keep: true,
  });
  return { ...query, selection };
}
