import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import type { TouchEvent } from 'react';
import { useNavigate, useParams } from 'react-router';
import { api } from '../api';
import { DishImage } from '../components/recipe';
import { Row } from '../components/product';
import { Go, Icon, Loading, Problem, useTitle } from '../components/ui';
import { JOURNAL } from '../content/journal';
import { scene } from '../content/photos';
import { useCountries } from '../hooks/useCountries';
import { useMedia } from '../hooks/useMedia';
import { useProducts } from '../hooks/useProducts';
import { useQuery } from '../hooks/useQuery';
import { useRecipeIndex } from '../hooks/useRecipeIndex';
import { duration, recipePath, studioPath } from '../lib/format';
import type { CountrySummary } from '../types/api';
import NotFound from './NotFound';

/** '' is the cover, 'kr' a country's table, 'kr/pantry' its pantry. */
type Leaf = string;
const isPantry = (leaf: Leaf) => leaf.endsWith('/pantry');
const codeOf = (leaf: Leaf) => (leaf.split('/')[0] ?? '').toUpperCase();
const path = (leaf: Leaf) => (leaf ? `/atlas/${leaf}` : '/atlas');

const Cover = ({ first }: { first?: CountrySummary }) => (
  <div className="pg cover">
    <img src={scene('linen-m')} alt="Pears, oranges and plums on linen in the sun" />
    <div>
      <h1>The Culinary Atlas</h1>
      <p>Tables of the world, and what is on them</p>
      {first && (
        <Go to={path(first.isoCode.toLowerCase())} viewTransition={false} className="btn">
          Open the journal
        </Go>
      )}
    </div>
  </div>
);

const TablePage = ({ country }: { country: CountrySummary }) => {
  const entry = JOURNAL[country.isoCode];
  const name = `t-${country.isoCode.toLowerCase()}`;
  if (!entry)
    return (
      <div className="pg paper story1">
        <p className="story">{country.headline}</p>
      </div>
    );
  return (
    <div className="pg photo">
      <img
        src={scene(name)}
        srcSet={`${scene(`${name}-s`)} 760w, ${scene(name)} 1500w`}
        sizes="(max-width:760px) 100vw, 50vw"
        alt={entry.table.alt}
        style={{ objectPosition: entry.table.position }}
      />
    </div>
  );
};

const useCountryRecipes = (country: CountrySummary) =>
  useQuery(`country-recipes:${country.countryId}`, (signal) =>
    api.countryRecipes(country.countryId, signal),
  );

const StoryPage = ({ country }: { country: CountrySummary }) => {
  const entry = JOURNAL[country.isoCode];
  const detail = useQuery(`country:${country.countryId}`, (signal) =>
    api.country(country.countryId, signal),
  );
  const recipes = useCountryRecipes(country);
  return (
    <div className="pg paper story1">
      <div className="names">
        <h1>{country.name}</h1>
        {entry && <p lang={entry.lang}>{entry.native}</p>}
      </div>
      <p className="story">{entry?.story ?? detail.data?.description}</p>
      <div className="prints">
        {entry && (
          <figure>
            <img src={scene(entry.place.image)} alt={entry.place.alt} />
          </figure>
        )}
        <div>
          <h2>On the table</h2>
          {recipes.loading ? (
            <Loading />
          ) : recipes.error ? (
            <Problem error={recipes.error} retry={recipes.reload} />
          ) : (
            <ul>
              {recipes.data?.content.map((r) => (
                <li key={r.recipeId}>
                  <Go to={recipePath(r)}>
                    <b>{r.name}</b>
                    <span lang={entry?.lang}>{r.localName}</span>
                  </Go>
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>
    </div>
  );
};

const PantryPage = ({ country }: { country: CountrySummary }) => {
  const entry = JOURNAL[country.isoCode];
  const index = useRecipeIndex();
  const products = useProducts();
  // How many countries cook with a product. The rarer it is, the more it
  // belongs to this pantry in particular.
  const lands = new Map<number, Set<number>>();
  for (const e of index.data ?? [])
    for (const p of e.ingredients.flatMap((i) => i.products)) {
      const set = lands.get(p.productId) ?? new Set<number>();
      lands.set(p.productId, set.add(e.recipe.countryId));
    }
  const shelf = (products.data ?? [])
    .filter((p) => lands.get(p.productId)?.has(country.countryId))
    .sort(
      (a, b) =>
        (lands.get(a.productId)?.size ?? 9) - (lands.get(b.productId)?.size ?? 9) ||
        b.categoryId - a.categoryId ||
        Number(b.featured) - Number(a.featured),
    )
    .slice(0, 4);
  const error = index.error ?? products.error;
  return (
    <div className="pg paper larder">
      <h1>The {country.cuisineName} pantry</h1>
      <p className="story">{entry?.pantry ?? country.headline}</p>
      {error ? (
        <Problem
          error={error}
          retry={() => {
            index.reload();
            products.reload();
          }}
        />
      ) : index.loading || products.loading ? (
        <Loading />
      ) : (
        <ul>
          {shelf.map((p) => (
            <Row key={p.productId} product={p} />
          ))}
        </ul>
      )}
      <p className="acts">
        <Go to={`/pantry/${country.isoCode.toLowerCase()}`} className="btn">
          Shop the whole pantry
        </Go>
      </p>
    </div>
  );
};

const DishPage = ({ country }: { country: CountrySummary }) => {
  const recipes = useCountryRecipes(country);
  return (
    <div className="pg paper dishes">
      {recipes.loading && <Loading />}
      {recipes.error ? <Problem error={recipes.error} retry={recipes.reload} /> : null}
      {recipes.data?.content.slice(0, 2).map((r) => (
        <article key={r.recipeId}>
          <Go to={recipePath(r)} aria-hidden="true" tabIndex={-1}>
            <DishImage recipe={r} />
          </Go>
          <div>
            <h3>
              <Go to={recipePath(r)}>{r.name}</Go>
            </h3>
            <p>{r.description}</p>
            <p className="meta">{duration(r.totalMinutes)}</p>
            <p className="acts">
              <Go to={studioPath(r)} className="ul">
                Cook it in the Studio
              </Go>
              <Go to={recipePath(r)} className="ul">
                Ingredients
              </Go>
            </p>
          </div>
        </article>
      ))}
      {(recipes.data?.content.length ?? 0) > 2 && (
        <Go to={`/recipes?country=${country.countryId}`} className="ul">
          All {country.cuisineName} recipes
        </Go>
      )}
      {country.isoCode === 'ET' && (
        <Go to="/atlas/et/coffee" className="ul">
          Stay for coffee, poured slowly
        </Go>
      )}
    </div>
  );
};

export default function Atlas() {
  const { country: iso, page } = useParams();
  const id: Leaf = iso ? `${iso.toLowerCase()}${page === 'pantry' ? '/pantry' : ''}` : '';
  const countries = useCountries();
  if (countries.error)
    return (
      <main>
        <Problem error={countries.error} retry={countries.reload} />
      </main>
    );
  if (!countries.data)
    return (
      <main className="none big">
        <Loading what="Opening the journal" />
      </main>
    );
  const known = countries.data.some((c) => c.isoCode === codeOf(id));
  if ((iso && !known) || (page && page !== 'pantry'))
    return <NotFound title="That page is not in the journal" />;
  return <Journal id={id} countries={countries.data} />;
}

function Journal({ id, countries }: { id: Leaf; countries: CountrySummary[] }) {
  const navigate = useNavigate();
  const wide = useMedia('(min-width:761px)');
  const calm = useMedia('(prefers-reduced-motion:reduce)');
  const leaves: Leaf[] = [
    '',
    ...countries.flatMap((c) => [c.isoCode.toLowerCase(), `${c.isoCode.toLowerCase()}/pantry`]),
  ];
  const [at, setAt] = useState(id);
  const [turn, setTurn] = useState<{ from: Leaf; to: Leaf; forward: boolean } | null>(null);
  const forward = useRef(true);
  const touch = useRef<[number, number] | null>(null);
  const position = leaves.indexOf(id);
  const prev = leaves[position - 1];
  const next = leaves[position + 1];
  const find = (leaf: Leaf) => countries.find((c) => c.isoCode === codeOf(leaf));
  const me = find(id);
  const after = countries[me ? countries.indexOf(me) + 1 : 0];
  useTitle(me ? `${me.name}, The Culinary Atlas` : 'The Culinary Atlas');

  if (id !== at) forward.current = position > leaves.indexOf(at);
  useLayoutEffect(() => {
    if (id === at) return;
    if (!calm && wide) setTurn({ from: at, to: id, forward: forward.current });
    setAt(id);
  }, [id, at, calm, wide]);
  useEffect(() => {
    if (!turn) return;
    const timer = setTimeout(() => setTurn(null), 900);
    return () => clearTimeout(timer);
  }, [turn]);

  const go = (leaf: Leaf | undefined) => {
    if (leaf !== undefined) navigate(path(leaf), { preventScrollReset: true });
  };
  useEffect(() => {
    const press = (e: KeyboardEvent) => {
      if ((e.target as HTMLElement).closest?.('input,select,textarea,dialog')) return;
      if (e.key === 'ArrowRight') go(next);
      if (e.key === 'ArrowLeft') go(prev);
    };
    window.addEventListener('keydown', press);
    return () => window.removeEventListener('keydown', press);
  });
  // Fetch the next table early, so a page never turns onto an empty photograph.
  useEffect(() => {
    if (after && JOURNAL[after.isoCode])
      new Image().src = scene(`t-${after.isoCode.toLowerCase()}${wide ? '' : '-s'}`);
  }, [after, wide]);

  const start = (e: TouchEvent) => {
    const t = e.touches[0];
    touch.current = t ? [t.clientX, t.clientY] : null;
  };
  const end = (e: TouchEvent) => {
    const t = e.changedTouches[0];
    if (!touch.current || !t) return;
    const x = t.clientX - touch.current[0];
    const y = t.clientY - touch.current[1];
    touch.current = null;
    if (Math.abs(x) > 55 && Math.abs(x) > Math.abs(y) * 1.8) go(x < 0 ? next : prev);
  };

  const left = (leaf: Leaf) => {
    const c = find(leaf);
    return !c ? null : isPantry(leaf) ? <PantryPage country={c} /> : <TablePage country={c} />;
  };
  const right = (leaf: Leaf) => {
    const c = find(leaf);
    return !c ? (
      <Cover first={countries[0]} />
    ) : isPantry(leaf) ? (
      <DishPage country={c} />
    ) : (
      <StoryPage country={c} />
    );
  };
  const name = (leaf: Leaf) => {
    const c = find(leaf);
    return !c ? 'Cover' : isPantry(leaf) ? `The ${c.cuisineName} pantry` : c.name;
  };
  const shut = !id;
  const slide = !wide && !shut ? (forward.current ? ' inr' : ' inl') : '';
  const t = turn;

  return (
    <main className="atlas">
      <section
        className={shut ? 'desk shut' : 'desk'}
        onTouchStart={start}
        onTouchEnd={end}
        aria-label="The Culinary Atlas"
      >
        <img className="wood" src={scene('desk')} alt="" />
        <div className="book">
          {after && !shut && (
            <Go
              to={path(after.isoCode.toLowerCase())}
              viewTransition={false}
              preventScrollReset
              className="peek"
              aria-label={`Next country, ${after.name}`}
            >
              {JOURNAL[after.isoCode] && (
                <img src={scene(`t-${after.isoCode.toLowerCase()}-s`)} alt="" />
              )}
              <span lang={JOURNAL[after.isoCode]?.lang}>
                {JOURNAL[after.isoCode]?.native ?? after.name}
              </span>
            </Go>
          )}
          <div className={`half l${slide}`} key={wide ? 'l' : `l${id}`}>
            {left(t ? (t.forward ? t.from : t.to) : id)}
          </div>
          <div className={`half r${slide}`} key={wide ? 'r' : `r${id}`}>
            {right(t ? (t.forward ? t.to : t.from) : id)}
          </div>
          {t && (
            <div
              className={t.forward ? 'leaf fwd' : 'leaf bwd'}
              key={`${t.from}>${t.to}`}
              aria-hidden="true"
              inert
            >
              <div className="face">{right(t.forward ? t.from : t.to)}</div>
              <div className="face back">{left(t.forward ? t.to : t.from)}</div>
            </div>
          )}
        </div>
        <nav className="pages" aria-label="Journal pages">
          {prev !== undefined ? (
            <button type="button" onClick={() => go(prev)}>
              <Icon name="left" />
              <span>{name(prev)}</span>
            </button>
          ) : (
            <span />
          )}
          <div className="idx">
            {countries.map((c) => (
              <Go
                key={c.countryId}
                to={path(c.isoCode.toLowerCase())}
                viewTransition={false}
                preventScrollReset
                aria-current={me?.countryId === c.countryId ? 'page' : undefined}
              >
                {c.name}
              </Go>
            ))}
          </div>
          {next !== undefined ? (
            <button type="button" onClick={() => go(next)}>
              <span>{name(next)}</span>
              <Icon name="right" />
            </button>
          ) : (
            <button type="button" onClick={() => go('')}>
              <span>Close the journal</span>
              <Icon name="right" />
            </button>
          )}
        </nav>
      </section>
    </main>
  );
}
