import { useState } from 'react';
import { RecipePage } from '../components/RecipePage';
import { DishImage, Notes, ShoppingList } from '../components/recipe';
import { Go, useTitle } from '../components/ui';
import { JOURNAL } from '../content/journal';
import type { FullRecipe } from '../hooks/useRecipe';
import { DIFFICULTY, TAGS, duration, heat, studioPath } from '../lib/format';

export default function Recipe() {
  return <RecipePage what="Finding the recipe">{(full) => <View {...full} />}</RecipePage>;
}

function View({ recipe, ingredients, steps }: FullRecipe) {
  const [servings, setServings] = useState(recipe.servings);
  useTitle(recipe.name);
  return (
    <main className="recipe">
      <section className="rh">
        <span className="pic rv">
          <DishImage recipe={recipe} large eager />
        </span>
        <div>
          <p className="crumb">
            <Go to={`/atlas/${recipe.country.isoCode.toLowerCase()}`}>{recipe.country.name}</Go>
          </p>
          <h1>{recipe.name}</h1>
          {recipe.localName && (
            <p className="nat" lang={JOURNAL[recipe.country.isoCode]?.lang}>
              {recipe.localName}
            </p>
          )}
          <p className="pt">{recipe.description}</p>
          <p className="meta">
            {duration(recipe.totalMinutes)}
            {recipe.restMinutes
              ? `, of which ${duration(recipe.restMinutes)} is waiting`
              : ''}. {DIFFICULTY[recipe.difficulty]}. {heat(recipe.spiceLevel)}.
          </p>
          <p className="acts">
            <Go to={studioPath(recipe)} className="btn">
              Build it in the Studio
            </Go>
            <Go to={`${studioPath(recipe)}/cook`} className="ul">
              Cook along, step by step
            </Go>
          </p>
        </div>
      </section>
      <section className="rb">
        <ShoppingList
          recipe={recipe}
          data={ingredients}
          servings={servings}
          onServings={(n) => setServings(Math.min(100, Math.max(1, n)))}
        />
        <div className="rm">
          <h2>Method</h2>
          <p className="fine">Written for {recipe.servings} servings.</p>
          <ol>
            {steps.map((s) => (
              <li key={s.stepNumber}>{s.instruction}</li>
            ))}
          </ol>
          {recipe.story && <p className="story">{recipe.story}</p>}
          {recipe.ingredientTags.length > 0 && (
            <p className="fine">
              Tagged {recipe.ingredientTags.map((t) => TAGS[t] ?? t).join(', ')}.
            </p>
          )}
          <Notes />
        </div>
      </section>
    </main>
  );
}
