// Joins the backend's recipe to its look in the Studio. Names that the backend
// does not send are ignored, so a changed recipe can never show a wrong dish.
import { STUDIO } from '../content/studio';
import type { Cutout, StageLook, Vessel } from '../content/studio';
import type { FullRecipe } from '../hooks/useRecipe';
import type { RecipeIngredient, RecipeStep } from '../types/api';

export interface Piece {
  id: string;
  ingredient: RecipeIngredient;
}
export interface Stage {
  step: RecipeStep;
  vessel: Vessel;
  clip?: StageLook['clip'];
  /** What this step adds. */
  pieces: Piece[];
  /** What earlier steps left in the same vessel. */
  carried: Piece[];
}
const same = (a: string, b: string) => a.toLowerCase() === b.toLowerCase();

export const stagesOf = ({ recipe, ingredients, steps }: FullRecipe): Stage[] => {
  const look = STUDIO[recipe.slug];
  let held: Piece[] = [];
  return steps.map((step, index) => {
    const known = look?.stages[step.stepNumber];
    // Without a look, every ingredient waits on the board at the first step.
    const wanted = known
      ? known.uses.flatMap((n) => ingredients.ingredients.find((i) => same(i.name, n)) ?? [])
      : index === 0
        ? ingredients.ingredients
        : [];
    const carried = known ? (known.keep ? held : []) : held;
    const pieces = wanted.map((ingredient) => ({
      id: `${step.stepNumber}:${ingredient.ingredientId}`,
      ingredient,
    }));
    held = [...carried, ...pieces];
    return { step, vessel: known?.vessel ?? 'board', clip: known?.clip, pieces, carried };
  });
};

export interface Topping extends Piece {
  cutout: Cutout;
}
/** The bowl, only when every one of its toppings is really in the recipe. */
export const toppingsOf = ({ recipe, ingredients }: FullRecipe): Topping[] | null => {
  const assembly = STUDIO[recipe.slug]?.assembly;
  if (!assembly) return null;
  const toppings = assembly.cutouts.flatMap((cutout) => {
    const ingredient = ingredients.ingredients.find((i) => same(i.name, cutout.ingredient));
    return ingredient ? [{ id: String(ingredient.ingredientId), ingredient, cutout }] : [];
  });
  return toppings.length === assembly.cutouts.length ? toppings : null;
};

/** Even spacing for any number of dishes, in percent of the vessel. */
export const place = (index: number, count: number) => {
  if (count === 1) return { x: 50, y: 50, size: 50 };
  const size = count <= 3 ? 38 : count <= 5 ? 32 : count <= 8 ? 26 : 21;
  const middle = count > 5;
  if (middle && index === 0) return { x: 50, y: 50, size };
  const n = middle ? count - 1 : count;
  const angle = ((middle ? index - 1 : index) / n) * 2 * Math.PI - Math.PI / 2;
  const reach = count === 2 ? 22 : middle ? 33 : 26;
  return { x: 50 + Math.cos(angle) * reach, y: 50 + Math.sin(angle) * reach, size };
};
