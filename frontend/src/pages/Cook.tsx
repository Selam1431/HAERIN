import { useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router';
import { RecipePage } from '../components/RecipePage';
import { Vessel } from '../components/Vessel';
import { DishImage, Notes } from '../components/recipe';
import { Go, Icon, Stepper, useTitle } from '../components/ui';
import { VESSEL_NAMES } from '../content/studio';
import { useMedia } from '../hooks/useMedia';
import type { FullRecipe } from '../hooks/useRecipe';
import { useTimers } from '../hooks/useTimers';
import { clock, quantity, scaled, studioPath } from '../lib/format';
import { stagesOf } from '../lib/stages';
import { EMPTY, useStudio } from '../state/studio';

export default function Cook() {
  return <RecipePage what="Lighting the stove">{(full) => <Steps {...full} />}</RecipePage>;
}

function Steps(full: FullRecipe) {
  const { recipe, ingredients } = full;
  const [state, dispatch] = useStudio();
  const id = recipe.recipeId;
  useEffect(
    () => dispatch({ type: 'open', recipeId: id, servings: recipe.servings }),
    [dispatch, id, recipe.servings],
  );
  const build = state[id] ?? { ...EMPTY, servings: recipe.servings };
  useTitle(`Cook ${recipe.name}`);
  const [params, setParams] = useSearchParams();
  const stages = stagesOf(full);
  const at = Math.min(Math.max(Number(params.get('step')) || 1, 1), Math.max(stages.length, 1)) - 1;
  const move = (to: number) =>
    setParams({ step: String(to + 1) }, { replace: true, preventScrollReset: true });
  const calm = useMedia('(prefers-reduced-motion:reduce)');
  const [playing, setPlaying] = useState(!calm);
  const film = useRef<HTMLVideoElement>(null);
  const { timers, press } = useTimers();
  useEffect(() => {
    const video = film.current;
    if (!video) return;
    if (playing) void Promise.resolve(video.play()).catch(() => setPlaying(false));
    else video.pause();
  }, [at, playing]);

  const stage = stages[at];
  if (!stage)
    return (
      <main className="none big">
        <h1>{recipe.name}</h1>
        <p>This recipe has no steps yet.</p>
      </main>
    );
  const { step } = stage;
  const seconds = step.timerSeconds;
  const timer = timers[step.stepNumber];
  const others = stages.filter(
    (s) => s !== stage && (timers[s.step.stepNumber]?.until || timers[s.step.stepNumber]?.done),
  );
  const using = stage.pieces.filter((p) => !build.leftOut.includes(p.ingredient.ingredientId));
  const gone = stage.pieces.filter((p) => build.leftOut.includes(p.ingredient.ingredientId));
  const last = at === stages.length - 1;
  return (
    <main className="cook">
      <section className="film" aria-label={VESSEL_NAMES[stage.vessel]}>
        {stage.clip ? (
          <>
            <video
              ref={film}
              key={stage.clip + at}
              src={`/clips/${stage.clip}.mp4`}
              poster={`/clips/${stage.clip}.jpg`}
              muted
              loop
              playsInline
              preload="metadata"
              aria-label="A short film of this kind of cooking"
            />
            <button
              type="button"
              className="pl"
              onClick={() => setPlaying(!playing)}
              aria-label={playing ? 'Pause the film' : 'Play the film'}
            >
              <Icon name={playing ? 'pause' : 'play'} />
            </button>
          </>
        ) : last ? (
          <DishImage recipe={recipe} large eager />
        ) : (
          <Vessel
            stage={stage}
            placed={[...stage.carried, ...stage.pieces]
              .filter((p) => !build.leftOut.includes(p.ingredient.ingredientId))
              .map((p) => p.id)}
          />
        )}
      </section>
      <section className="how">
        <p className="crumb">
          <Go to={studioPath(recipe)}>{recipe.name} in the Studio</Go>
        </p>
        <div key={at} className="hs" aria-live="polite">
          <h1>
            Step {at + 1} of {stages.length}
          </h1>
          <p className="pt">{step.instruction}</p>
          {using.length > 0 && (
            <ul className="ms">
              {using.map((p) => (
                <li key={p.id}>
                  {p.ingredient.name},{' '}
                  {quantity(
                    scaled(p.ingredient.displayQuantity, build.servings, ingredients.servings),
                    p.ingredient.displayUnit,
                  )}{' '}
                  in all
                </li>
              ))}
            </ul>
          )}
          {gone.length > 0 && (
            <p className="heat">
              You are leaving out {gone.map((p) => p.ingredient.name.toLowerCase()).join(', ')}.
            </p>
          )}
        </div>
        {seconds ? (
          <button
            type="button"
            className={`timer${timer?.until ? ' on' : ''}${timer?.done ? ' done' : ''}`}
            onClick={() => press(step.stepNumber, seconds)}
            style={{ '--f': timer ? 1 - timer.left / seconds : 0 } as React.CSSProperties}
          >
            <b role="timer">{clock(timer ? timer.left : seconds)}</b>
            <span>
              {timer?.done
                ? 'Done. Start again?'
                : timer?.until
                  ? 'Pause'
                  : timer
                    ? 'Carry on'
                    : 'Start timer'}
            </span>
          </button>
        ) : null}
        <div role="status">
          {others.map((s) => {
            const t = timers[s.step.stepNumber];
            return (
              <button
                key={s.step.stepNumber}
                type="button"
                className="ul ot"
                onClick={() => move(stages.indexOf(s))}
              >
                Step {s.step.stepNumber}: {t?.done ? 'done' : clock(t?.left ?? 0)}
              </button>
            );
          })}
        </div>
        <div className="mv">
          <button
            type="button"
            className="icb"
            disabled={!at}
            onClick={() => move(at - 1)}
            aria-label="Previous step"
          >
            <Icon name="left" />
          </button>
          <button
            type="button"
            className="icb"
            disabled={last}
            onClick={() => move(at + 1)}
            aria-label="Next step"
          >
            <Icon name="right" />
          </button>
          <label>
            Serves
            <Stepper
              value={build.servings}
              label="servings"
              onChange={(servings) => dispatch({ type: 'servings', recipeId: id, servings })}
            />
          </label>
        </div>
        {build.servings !== ingredients.servings && (
          <p className="fine">
            Quantities follow your servings. Times are the recipe’s own, for {ingredients.servings}.
          </p>
        )}
        <Notes />
      </section>
      <nav className="steps" aria-label="Steps">
        {stages.map((s, i) => (
          <button
            key={s.step.stepNumber}
            type="button"
            aria-current={i === at ? 'step' : undefined}
            onClick={() => move(i)}
          >
            <b>{i + 1}</b> <span>{VESSEL_NAMES[s.vessel]}</span>
          </button>
        ))}
      </nav>
    </main>
  );
}
