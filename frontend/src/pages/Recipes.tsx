import { useDeferredValue } from 'react';
import { useSearchParams } from 'react-router';
import { api } from '../api';
import { ALLERGY_NOTE, RecipeCard } from '../components/recipe';
import { Banner, GridLoading, Icon, Problem, useTitle } from '../components/ui';
import { useCountries } from '../hooks/useCountries';
import { useQuery } from '../hooks/useQuery';
import { TAGS, plural } from '../lib/format';
import type { DietaryTag, RecipeFilter } from '../types/api';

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
const whole = (value: string | null) =>
  value && /^\d{1,5}$/.test(value) ? Number(value) : undefined;

/** Every filter here is answered by the store's own recipe search. */
export default function Recipes() {
  useTitle('Recipes');
  const [params, setParams] = useSearchParams();
  const countries = useCountries();
  const text = params.get('q') ?? '';
  const search = useDeferredValue(text.trim());
  const countryId = whole(params.get('country'));
  const minutes = whole(params.get('time'));
  const spice = whole(params.get('spice'));
  const tag = HIDE.find((t) => t === params.get('hide'));
  const filter: RecipeFilter = {
    search: search || undefined,
    countryId,
    maxTotalMinutes: minutes,
    maxSpiceLevel: spice,
    excludeTags: tag && [tag],
  };
  const query = useQuery(
    `recipes:${JSON.stringify(filter)}`,
    (signal) => api.recipes(filter, signal),
    {
      keep: true,
    },
  );
  const set = (name: string, value: string | number | undefined) =>
    setParams(
      (now) => {
        const next = new URLSearchParams(now);
        if (value === undefined || value === '') next.delete(name);
        else next.set(name, String(value));
        return next;
      },
      { replace: true, preventScrollReset: true },
    );
  const filtered = [...params.keys()].length > 0;
  return (
    <main className="rcp">
      <Banner image="t-it" position="50% 60%">
        <h1>Recipes</h1>
        <p>From every table in the atlas.</p>
      </Banner>
      <div className="kinds" role="group" aria-label="Country">
        <button type="button" aria-pressed={!countryId} onClick={() => set('country', undefined)}>
          All
        </button>
        {countries.data?.map((c) => (
          <button
            key={c.countryId}
            type="button"
            aria-pressed={countryId === c.countryId}
            onClick={() => set('country', countryId === c.countryId ? undefined : c.countryId)}
          >
            {c.name}
          </button>
        ))}
      </div>
      <div className="panel op">
        <label className="find">
          <Icon name="search" />
          <input
            type="search"
            placeholder="Search recipes"
            aria-label="Search recipes"
            maxLength={100}
            value={text}
            onChange={(e) => set('q', e.target.value)}
          />
        </label>
        <label>
          Time
          <select value={minutes ?? ''} onChange={(e) => set('time', e.target.value)}>
            <option value="">Any</option>
            <option value="30">Half an hour</option>
            <option value="60">An hour</option>
          </select>
        </label>
        <label>
          Heat
          <select value={spice ?? ''} onChange={(e) => set('spice', e.target.value)}>
            <option value="">Any</option>
            <option value="0">Not spicy</option>
            <option value="2">Up to medium</option>
          </select>
        </label>
        <label>
          Hide tagged
          <select value={tag ?? ''} onChange={(e) => set('hide', e.target.value)}>
            <option value="">Nothing</option>
            {HIDE.map((t) => (
              <option key={t} value={t}>
                {TAGS[t]}
              </option>
            ))}
          </select>
        </label>
      </div>
      {tag && (
        <p className="fine">
          Hides recipes tagged {TAGS[tag].toLowerCase()}. {ALLERGY_NOTE}
        </p>
      )}
      {query.error ? (
        <Problem error={query.error} retry={query.reload} />
      ) : !query.data ? (
        <GridLoading count={8} className="rg" />
      ) : (
        <>
          <p className="n" role="status">
            {plural(query.data.totalElements, 'recipe')}
            {filtered && (
              <button type="button" className="ul" onClick={() => setParams({}, { replace: true })}>
                Clear
              </button>
            )}
          </p>
          {query.data.content.length ? (
            <div className="rg">
              {query.data.content.map((r) => (
                <RecipeCard key={r.recipeId} recipe={r} />
              ))}
            </div>
          ) : (
            <div className="none">
              <h2>No recipe fits all of that</h2>
              <p>Take one filter away, or try another country.</p>
            </div>
          )}
        </>
      )}
    </main>
  );
}
