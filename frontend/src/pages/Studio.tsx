import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router';
import { api } from '../api';
import { RecipePage } from '../components/RecipePage';
import { Dish, Vessel } from '../components/Vessel';
import { DishImage, Notes, ShoppingList } from '../components/recipe';
import { Banner, Go, GridLoading, Problem, Stepper, useTitle } from '../components/ui';
import { STUDIO } from '../content/studio';
import { useQuery } from '../hooks/useQuery';
import type { FullRecipe } from '../hooks/useRecipe';
import { duration, plural, quantity, recipePath, scaled, studioPath } from '../lib/format';
import { stagesOf, toppingsOf } from '../lib/stages';
import type { Piece } from '../lib/stages';
import { EMPTY, useStudio } from '../state/studio';
import type { Build } from '../state/studio';

/** Choosing what to cook. Every recipe the store has can be opened here. */
export function StudioIndex() {
  useTitle('Cooking Studio');
  const recipes = useQuery('recipes:all', (signal) => api.recipes({}, signal));
  return (
    <main className="rcp">
      <Banner image="dough" position="50% 60%">
        <h1>Cooking Studio</h1>
        <p>Choose a dish. Start with an empty bowl, pan or board.</p>
      </Banner>
      {recipes.error ? (
        <Problem error={recipes.error} retry={recipes.reload} />
      ) : !recipes.data ? (
        <GridLoading count={8} className="rg" />
      ) : (
        <div className="rg">
          {recipes.data.content.map((r) => (
            <Go className="rc" key={r.recipeId} to={studioPath(r)}>
              <span className="pic rv">
                <DishImage recipe={r} />
              </span>
              <h3>{r.name}</h3>
              <p>
                {r.countryName}, {duration(r.totalMinutes)}
              </p>
            </Go>
          ))}
        </div>
      )}
    </main>
  );
}

export default function Studio() {
  return <RecipePage what="Setting out the bowls">{(full) => <Bench {...full} />}</RecipePage>;
}

function Bench(full: FullRecipe) {
  const { recipe, ingredients } = full;
  const [state, dispatch] = useStudio();
  const id = recipe.recipeId;
  useEffect(
    () => dispatch({ type: 'open', recipeId: id, servings: recipe.servings }),
    [dispatch, id, recipe.servings],
  );
  const build = state[id] ?? { ...EMPTY, servings: recipe.servings };
  useTitle(`${recipe.name}, Cooking Studio`);
  const toppings = toppingsOf(full);
  const stages = stagesOf(full);
  const pieces: Piece[] = toppings ?? stages.flatMap((s) => s.pieces);
  const props = { full, build, pieces };
  return (
    <main className="studiop">
      {toppings ? <Bowl {...props} /> : <Stages {...props} />}
      <section className="sec sbuy">
        <ShoppingList
          recipe={recipe}
          data={ingredients}
          servings={build.servings}
          leftOut={build.leftOut}
        />
        <LeaveOut full={full} build={build} pieces={pieces} />
      </section>
    </main>
  );
}
interface BenchProps {
  full: FullRecipe;
  build: Build;
  pieces: Piece[];
}

const Tools = ({ full, build, pieces }: BenchProps) => {
  const [, dispatch] = useStudio();
  const recipeId = full.recipe.recipeId;
  const all = pieces.map((p) => p.id);
  const classic = !build.leftOut.length && all.every((p) => build.placed.includes(p));
  return (
    <div className="tools">
      <button
        type="button"
        className="ul"
        disabled={!build.past.length}
        onClick={() => dispatch({ type: 'undo', recipeId })}
      >
        Undo
      </button>
      <button
        type="button"
        className="ul"
        disabled={!build.placed.length && !build.leftOut.length}
        onClick={() => dispatch({ type: 'reset', recipeId })}
      >
        Start again
      </button>
      <button
        type="button"
        className="ul"
        disabled={classic}
        onClick={() => dispatch({ type: 'classic', recipeId, pieces: all })}
      >
        Make the classic
      </button>
      <label>
        Serves
        <Stepper
          value={build.servings}
          label="servings"
          onChange={(servings) => dispatch({ type: 'servings', recipeId, servings })}
        />
      </label>
    </div>
  );
};

const amount = (piece: Piece, full: FullRecipe, servings: number) =>
  quantity(
    scaled(piece.ingredient.displayQuantity, servings, full.ingredients.servings),
    piece.ingredient.displayUnit,
  );

/** A dish that is put together: every topping has its own cut-out photograph. */
function Bowl({ full, build, pieces }: BenchProps) {
  const [, dispatch] = useStudio();
  const [served, setServed] = useState(false);
  const { recipe } = full;
  const recipeId = recipe.recipeId;
  const toppings = toppingsOf(full) ?? [];
  const words = STUDIO[recipe.slug]?.assembly;
  const on = toppings.filter((t) => build.placed.includes(t.id));
  const wanted = toppings.filter((t) => !build.leftOut.includes(t.ingredient.ingredientId));
  const next = wanted.find((t) => !build.placed.includes(t.id));
  const last = toppings.find((t) => t.id === build.placed.at(-1));
  const base = toppings[0];
  const complete = on.length > 0 && wanted.every((t) => build.placed.includes(t.id));
  const tap = (piece: string) => {
    setServed(false);
    dispatch({ type: 'toggle', recipeId, piece });
  };
  const line = !on.length
    ? words?.empty
    : complete && !build.leftOut.length
      ? words?.complete
      : complete
        ? 'Your own version, finished. Mix it at the table.'
        : base && !on.includes(base)
          ? `Put the ${base.ingredient.name.toLowerCase()} underneath, or it will all slide about.`
          : (last?.cutout.say ?? 'What else?');
  return (
    <div className="studio">
      <section className="stage" aria-label="Your bowl">
        <div className="marble2">
          <img src="/images/vessels/bowl.webp" alt="An empty ceramic bowl, seen from above" />
        </div>
        <div className="rim">
          {toppings.map(
            (t, i) =>
              build.placed.includes(t.id) && (
                <button
                  key={t.id}
                  type="button"
                  className="top"
                  style={
                    {
                      left: `${t.cutout.x}%`,
                      top: `${t.cutout.y}%`,
                      width: `${t.cutout.width}%`,
                      zIndex: i,
                      '--r': `${t.cutout.turn}deg`,
                    } as React.CSSProperties
                  }
                  onClick={() => tap(t.id)}
                  aria-label={`Take out the ${t.ingredient.name.toLowerCase()}`}
                >
                  <img src={`/images/cutouts/${t.cutout.image}.webp`} alt="" />
                </button>
              ),
          )}
        </div>
        <div className={served ? 'served on' : 'served'} inert={!served}>
          <DishImage recipe={recipe} large />
          <p>{words?.servedNote}</p>
        </div>
        {complete && (
          <button type="button" className="btn show" onClick={() => setServed(!served)}>
            {served ? 'Back to your bowl' : 'Serve it'}
          </button>
        )}
      </section>
      <section className="side">
        <p className="crumb">
          <Go to="/studio">Cooking Studio</Go>, <Go to={recipePath(recipe)}>{recipe.name}</Go>
        </p>
        <h1>Start with an empty bowl</h1>
        <p className="say" aria-live="polite">
          {line}
        </p>
        <ul className="tray">
          {toppings.map((t) => {
            const out = build.leftOut.includes(t.ingredient.ingredientId);
            return (
              <li key={t.id}>
                <button
                  type="button"
                  aria-pressed={build.placed.includes(t.id)}
                  className={next?.id === t.id ? 'nx' : ''}
                  disabled={out}
                  onClick={() => tap(t.id)}
                >
                  <img src={`/images/cutouts/${t.cutout.image}.webp`} alt="" />
                  <b>{t.ingredient.name}</b>{' '}
                  <small>{out ? 'Left out' : amount(t, full, build.servings)}</small>
                </button>
              </li>
            );
          })}
        </ul>
        <Tools full={full} build={build} pieces={pieces} />
        <div className="acts">
          <Go to={`${studioPath(recipe)}/cook`} className="btn">
            Cook it, step by step
          </Go>
        </div>
      </section>
    </div>
  );
}

/** A dish that is cooked in stages: each step has its own pan, bowl or board. */
function Stages({ full, build, pieces }: BenchProps) {
  const [, dispatch] = useStudio();
  const [params, setParams] = useSearchParams();
  const { recipe } = full;
  const recipeId = recipe.recipeId;
  const stages = stagesOf(full);
  const at = Math.min(Math.max(Number(params.get('stage')) || 1, 1), stages.length) - 1;
  const move = (to: number) =>
    setParams({ stage: String(to + 1) }, { replace: true, preventScrollReset: true });
  const stage = stages[at];
  const [served, setServed] = useState(false);
  if (!stage)
    return (
      <div className="none big">
        <h1>{recipe.name}</h1>
        <p>This recipe has no steps yet.</p>
      </div>
    );
  const waiting = (s: typeof stage) =>
    s.pieces.filter(
      (p) => !build.placed.includes(p.id) && !build.leftOut.includes(p.ingredient.ingredientId),
    );
  const left = waiting(stage);
  const finished = stages.every((s) => !waiting(s).length);
  const lastStage = at === stages.length - 1;
  return (
    <div className="studio staged">
      <section className="stage" aria-label={`Step ${at + 1}`}>
        <Vessel
          stage={stage}
          placed={build.placed}
          onTake={(p) => dispatch({ type: 'toggle', recipeId, piece: p.id })}
        />
        <div
          className={served && lastStage ? 'served on' : 'served'}
          inert={!(served && lastStage)}
        >
          <DishImage recipe={recipe} large />
          <p>{recipe.name}, finished.</p>
        </div>
        {lastStage && finished && (
          <button type="button" className="btn show" onClick={() => setServed(!served)}>
            {served ? 'Back to the pan' : 'Serve it'}
          </button>
        )}
      </section>
      <section className="side">
        <p className="crumb">
          <Go to="/studio">Cooking Studio</Go>, <Go to={recipePath(recipe)}>{recipe.name}</Go>
        </p>
        <h1>{recipe.name}</h1>
        <p className="say" aria-live="polite">
          <small>
            Step {at + 1} of {stages.length}
          </small>
          {stage.step.instruction}
        </p>
        {stage.pieces.length > 0 ? (
          <ul className="tray">
            {stage.pieces.map((p) => {
              const out = build.leftOut.includes(p.ingredient.ingredientId);
              return (
                <li key={p.id}>
                  <button
                    type="button"
                    aria-pressed={build.placed.includes(p.id)}
                    className={left[0]?.id === p.id ? 'nx' : ''}
                    disabled={out}
                    onClick={() => dispatch({ type: 'toggle', recipeId, piece: p.id })}
                  >
                    <span className="tdish">
                      <Dish piece={p} />
                    </span>
                    <b>{p.ingredient.name}</b>{' '}
                    <small>{out ? 'Left out' : `${amount(p, full, build.servings)} in all`}</small>
                  </button>
                </li>
              );
            })}
          </ul>
        ) : (
          <p className="pt">Nothing to add at this step.</p>
        )}
        <div className="acts">
          {left.length > 0 ? (
            <button
              type="button"
              className="btn"
              onClick={() => dispatch({ type: 'place', recipeId, pieces: left.map((p) => p.id) })}
            >
              Add {left.length === 1 ? 'it' : `all ${left.length}`}
            </button>
          ) : (
            !lastStage && (
              <button type="button" className="btn" onClick={() => move(at + 1)}>
                Next step
              </button>
            )
          )}
          <Go to={`${studioPath(recipe)}/cook?step=${at + 1}`} className="ul">
            Cook it, with timers
          </Go>
        </div>
        <Tools full={full} build={build} pieces={pieces} />
        <nav className="dotsnav" aria-label="Steps">
          {stages.map((s, i) => (
            <button
              key={s.step.stepNumber}
              type="button"
              aria-current={i === at ? 'step' : undefined}
              aria-label={`Step ${i + 1}${waiting(s).length ? '' : ', done'}`}
              className={waiting(s).length ? '' : 'did'}
              onClick={() => move(i)}
            >
              {i + 1}
            </button>
          ))}
        </nav>
        <p className="fine">
          The photographs show each ingredient as you buy it, not how it looks once cooked.
        </p>
      </section>
    </div>
  );
}

function LeaveOut({ full, build, pieces }: BenchProps) {
  const [, dispatch] = useStudio();
  const list = full.ingredients.ingredients.filter((i) => !i.staple);
  return (
    <div className="leave">
      <h2>Make it yours</h2>
      <p className="pt">
        Leave something out and it goes from the dish and the shopping list.
        {build.leftOut.length ? ` ${plural(build.leftOut.length, 'ingredient')} left out.` : ''}
      </p>
      <ul>
        {list.map((i) => {
          const out = build.leftOut.includes(i.ingredientId);
          return (
            <li key={i.ingredientId}>
              <button
                type="button"
                aria-pressed={out}
                onClick={() =>
                  dispatch({
                    type: 'leaveOut',
                    recipeId: full.recipe.recipeId,
                    ingredientId: i.ingredientId,
                    pieces: pieces
                      .filter((p) => p.ingredient.ingredientId === i.ingredientId)
                      .map((p) => p.id),
                  })
                }
              >
                <span>{i.name}</span>{' '}
                <small>
                  {out ? 'Put it back' : i.optional ? 'Optional. Leave it out' : 'Leave it out'}
                </small>
              </button>
            </li>
          );
        })}
      </ul>
      {list.length > 0 && list.every((i) => !i.optional) && (
        <p className="fine">
          The recipe counts all of these as part of the dish. We have not tested it without them.
        </p>
      )}
      <Notes />
    </div>
  );
}
