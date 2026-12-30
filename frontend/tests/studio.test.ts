import { describe, expect, it } from 'vitest';
import { STUDIO } from '../src/content/studio';
import { api } from '../src/api';
import type { FullRecipe } from '../src/hooks/useRecipe';
import { quantity, scaled } from '../src/lib/format';
import { place, stagesOf, toppingsOf } from '../src/lib/stages';
import { EMPTY, studioReducer } from '../src/state/studio';

const load = async (id: number): Promise<FullRecipe> => {
  const [recipe, ingredients, { steps }] = await Promise.all([
    api.recipe(id),
    api.recipeIngredients(id),
    api.recipeSteps(id),
  ]);
  return { recipe, ingredients, steps };
};

describe('what each recipe looks like in the Studio', () => {
  it('fits every recipe the store has', async () => {
    const { content } = await api.recipes();
    expect(content).toHaveLength(12);
    for (const { recipeId, slug } of content) {
      const full = await load(recipeId);
      const look = STUDIO[slug];
      expect(look, slug).toBeDefined();
      expect(Object.keys(look?.stages ?? {}), slug).toHaveLength(full.steps.length);
      const names = full.ingredients.ingredients.map((i) => i.name);
      const used = Object.values(look?.stages ?? {}).flatMap((s) => s.uses);
      expect(
        used.filter((n) => !names.includes(n)),
        `${slug} names something it lacks`,
      ).toEqual([]);
      expect(
        names.filter((n) => !used.includes(n)),
        `${slug} never uses`,
      ).toEqual([]);
    }
  });
  it('gives only bibimbap a bowl to fill, and others their own stages', async () => {
    expect(toppingsOf(await load(1))).toHaveLength(6);
    const tacos = await load(11);
    expect(toppingsOf(tacos)).toBeNull();
    expect(stagesOf(tacos).map((s) => s.vessel)).toEqual(['pan', 'pan', 'pan', 'pan', 'board']);
  });
  it('still works for a recipe it has never seen', async () => {
    const full = await load(6);
    const stages = stagesOf({ ...full, recipe: { ...full.recipe, slug: 'brand-new' } });
    expect(stages).toHaveLength(5);
    expect(stages[0]?.pieces).toHaveLength(full.ingredients.ingredients.length);
    expect(stages[4]?.carried).toHaveLength(full.ingredients.ingredients.length);
  });
  it('keeps every dish inside the vessel', () => {
    for (let n = 1; n <= 10; n++)
      for (let i = 0; i < n; i++) {
        const { x, y, size } = place(i, n);
        expect(Math.hypot(x - 50, y - 50) + size / 2).toBeLessThanOrEqual(50);
      }
  });
});

describe('building', () => {
  const start = studioReducer({}, { recipeId: 1, type: 'open', servings: 4 });
  it('adds, removes, undoes, restores and starts again', () => {
    let s = studioReducer(start, { recipeId: 1, type: 'toggle', piece: '24' });
    s = studioReducer(s, { recipeId: 1, type: 'toggle', piece: '7' });
    expect(s[1]?.placed).toEqual(['24', '7']);
    s = studioReducer(s, { recipeId: 1, type: 'undo' });
    expect(s[1]?.placed).toEqual(['24']);
    s = studioReducer(s, { recipeId: 1, type: 'leaveOut', ingredientId: 24, pieces: ['24'] });
    expect(s[1]).toMatchObject({ placed: [], leftOut: [24] });
    s = studioReducer(s, { recipeId: 1, type: 'classic', pieces: ['24', '7', '9'] });
    expect(s[1]).toMatchObject({ placed: ['24', '7', '9'], leftOut: [] });
    s = studioReducer(s, { recipeId: 1, type: 'reset' });
    expect(s[1]?.placed).toEqual([]);
  });
  it('keeps servings within what the store accepts', () => {
    const at = (servings: number) =>
      studioReducer(start, { recipeId: 1, type: 'servings', servings })[1]?.servings;
    expect([at(0), at(6), at(500)]).toEqual([1, 6, 100]);
    expect(EMPTY.placed).toEqual([]);
  });
});

describe('quantities', () => {
  it('reads like a recipe', () => {
    expect(quantity(scaled(3, 2, 4), 'tbsp')).toBe('1½ tbsp');
    expect(quantity(scaled(1500, 8, 4), 'ml')).toBe('3 L');
    expect(quantity(scaled(2, 2, 4), 'cloves')).toBe('1 clove');
    expect(quantity(0.5, 'tsp')).toBe('½ tsp');
    expect(quantity(4, 'whole')).toBe('4');
  });
});
