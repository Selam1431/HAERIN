import { api } from '../api';
import type { RecipeIngredient, RecipeSummary } from '../types/api';
import { useQuery } from './useQuery';

export interface IndexedRecipe {
  recipe: RecipeSummary;
  ingredients: RecipeIngredient[];
}
/**
 * Every recipe with its ingredients. The backend has no "recipes that use this
 * product" endpoint, so this reads each recipe once and keeps the answers for
 * a few minutes. With many more recipes an endpoint would be the better way.
 */
const load = async (signal: AbortSignal): Promise<IndexedRecipe[]> => {
  const { content } = await api.recipes({}, signal);
  const found = await Promise.allSettled(
    content.map(async (recipe) => ({
      recipe,
      ingredients: (await api.recipeIngredients(recipe.recipeId, signal)).ingredients,
    })),
  );
  const ready = found.flatMap((r) => (r.status === 'fulfilled' ? [r.value] : []));
  const failed = found.find((r) => r.status === 'rejected');
  if (!ready.length && failed) throw failed.reason;
  return ready;
};
export const useRecipeIndex = () => useQuery('recipe-index', load);

export const uses = (entry: IndexedRecipe, productId: number) =>
  entry.ingredients.some((i) => i.products.some((p) => p.productId === productId));
