import { api } from '../api';
import { useQuery } from './useQuery';

/** A recipe with its ingredients and steps, loaded together. */
export const useRecipe = (id: number | null) =>
  useQuery(id ? `recipe:${id}` : null, async (signal) => {
    const [recipe, ingredients, steps] = await Promise.all([
      api.recipe(id ?? 0, signal),
      api.recipeIngredients(id ?? 0, signal),
      api.recipeSteps(id ?? 0, signal),
    ]);
    return {
      recipe,
      ingredients,
      steps: [...steps.steps].sort((a, b) => a.stepNumber - b.stepNumber),
    };
  });
export type FullRecipe = NonNullable<ReturnType<typeof useRecipe>['data']>;
