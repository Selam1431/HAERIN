import { Fragment, useDeferredValue, useMemo, useState } from 'react';
import { useParams, useSearchParams } from 'react-router';
import { Card } from '../components/product';
import { Banner, Go, GridLoading, Icon, Pic, Problem, useTitle } from '../components/ui';
import { DEPARTMENTS, departmentBySlug, departmentOf } from '../content/departments';
import { JOURNAL } from '../content/journal';
import { photoKey, scene } from '../content/photos';
import { useCountries } from '../hooks/useCountries';
import { useProducts } from '../hooks/useProducts';
import { useRecipeIndex } from '../hooks/useRecipeIndex';
import { plural } from '../lib/format';
import { findProducts } from '../lib/search';
import type { Product } from '../types/api';
import NotFound from './NotFound';

const BREAKS: Record<string, [image: string, alt: string, photo: string, position: string]> = {
  meat: ['steak', 'A raw beef steak with rosemary on a dark board', 'ground-beef', '30% 60%'],
  dairy: ['s-cheese', 'Rows of cheeses ageing on wooden shelves', 'pecorino-romano', '40% 50%'],
  grains: ['dough', 'Rolling out fresh dough', '00-flour', '50% 60%'],
  '': ['market', 'Reaching for vegetables at a market stall', 'carrots', '40% 50%'],
};
const SORTS: Record<string, (a: Product, b: Product) => number> = {
  low: (a, b) => a.price - b.price,
  high: (a, b) => b.price - a.price,
  name: (a, b) => a.name.localeCompare(b.name),
};
const amount = (text: string | null) => {
  const n = Number(text);
  return text && Number.isFinite(n) && n >= 0 ? n : undefined;
};

/** The catalogue. Every filter lives in the address, so a view can be shared or reloaded. */
export default function Shop() {
  const { department: slug, country: iso } = useParams();
  const department = departmentBySlug(slug);
  const countries = useCountries();
  const country = countries.data?.find((c) => c.isoCode.toLowerCase() === iso?.toLowerCase());
  const [params, setParams] = useSearchParams();
  const [open, setOpen] = useState(false);
  const kind = params.get('kind') ?? '';
  const text = params.get('q') ?? '';
  const term = useDeferredValue(text);
  const min = amount(params.get('min'));
  const max = amount(params.get('max'));
  const range = min !== undefined && max !== undefined && min > max;
  const stock = params.get('stock') === '1';
  const featured = params.get('featured') === '1';
  const sort = params.get('sort') ?? '';
  useTitle(country?.name ?? department?.name ?? 'All groceries');

  const set = (name: string, value: string) =>
    setParams(
      (now) => {
        const next = new URLSearchParams(now);
        if (value) next.set(name, value);
        else next.delete(name);
        return next;
      },
      { replace: true, preventScrollReset: true },
    );
  const clear = () => setParams({}, { replace: true, preventScrollReset: true });

  // Price and kind are filtered by the store. The rest it cannot do yet.
  const everything = useProducts();
  const products = useProducts({
    minPrice: range ? undefined : min,
    maxPrice: range ? undefined : max,
    subCategory: kind || undefined,
  });
  const index = useRecipeIndex();
  const fromCountry = useMemo(
    () =>
      new Set(
        (index.data ?? [])
          .filter((e) => e.recipe.countryId === country?.countryId)
          .flatMap((e) => e.ingredients)
          .flatMap((i) => i.products.map((p) => p.productId)),
      ),
    [index.data, country],
  );

  if (slug && !department) return <NotFound />;
  if (iso && countries.data && !country) return <NotFound />;

  const here = (p: Product) =>
    (!department || departmentOf(p)?.slug === department.slug) &&
    (!iso || fromCountry.has(p.productId));
  let list = findProducts((products.data ?? []).filter(here), term).filter(
    (p) => (!stock || p.stock > 0) && (!featured || p.featured),
  );
  const order = SORTS[sort];
  if (order) list = [...list].sort(order);
  else if (!term) list = [...list].sort((a, b) => Number(b.featured) - Number(a.featured));

  const kinds = department
    ? [
        ...new Set(
          (everything.data ?? [])
            .filter(here)
            .flatMap((p) => (p.subCategory ? [p.subCategory] : [])),
        ),
      ]
    : [];
  const active = [min !== undefined, max !== undefined, stock, featured].filter(Boolean).length;
  const plain = !active && !kind && !term && !sort && !iso;
  const pause = plain && !range ? BREAKS[slug ?? ''] : undefined;
  const pauseTo = pause && list.find((p) => p.imageUrl?.startsWith(pause[2]));
  const banner: [string, string] = country
    ? [`t-${country.isoCode.toLowerCase()}`, JOURNAL[country.isoCode]?.table.position ?? '50% 50%']
    : (department?.banner ?? ['soft', '30% 60%']);
  const entry = country && JOURNAL[country.isoCode];
  const loading = products.loading || (!!iso && (index.loading || countries.loading));
  const error = products.error ?? (iso ? (countries.error ?? index.error) : undefined);

  return (
    <main className="shop">
      <Banner
        key={slug ?? iso ?? ''}
        image={country && !entry ? 'soft' : banner[0]}
        position={banner[1]}
        light={slug === 'produce'}
      >
        <h1>
          {country?.name ?? department?.name ?? (iso ? 'Pantry' : 'All groceries')}
          {entry && <em lang={entry.lang}>{entry.native}</em>}
        </h1>
        {country && (
          <Go to={`/atlas/${country.isoCode.toLowerCase()}`} className="ul">
            Read the {country.name} chapter
          </Go>
        )}
      </Banner>
      <div className="bar">
        <nav className="line" aria-label="Departments">
          <Go to="/shop" aria-current={!slug && !iso ? 'page' : undefined}>
            Everything
          </Go>
          {DEPARTMENTS.map((d) => (
            <Go
              key={d.slug}
              to={`/shop/${d.slug}`}
              aria-current={slug === d.slug ? 'page' : undefined}
            >
              {d.name}
            </Go>
          ))}
        </nav>
        <button type="button" className="filt" aria-expanded={open} onClick={() => setOpen(!open)}>
          Filter{active ? ` (${active})` : ''}
        </button>
      </div>
      {kinds.length > 1 && (
        <div className="kinds" role="group" aria-label="Within this department">
          <button type="button" aria-pressed={!kind} onClick={() => set('kind', '')}>
            All
          </button>
          {kinds.map((k) => (
            <button key={k} type="button" aria-pressed={kind === k} onClick={() => set('kind', k)}>
              {k}
            </button>
          ))}
        </div>
      )}
      <div className={open ? 'panel op' : 'panel'}>
        <label className="find">
          <Icon name="search" />
          <input
            type="search"
            placeholder={
              department ? `Search ${department.name.toLowerCase()}` : 'Search groceries'
            }
            aria-label="Search groceries"
            value={text}
            onChange={(e) => set('q', e.target.value)}
          />
        </label>
        <label>
          From $
          <input
            className="pr2"
            type="number"
            min="0"
            step="1"
            inputMode="decimal"
            aria-label="Lowest price in dollars"
            aria-invalid={range}
            value={params.get('min') ?? ''}
            onChange={(e) => set('min', e.target.value)}
          />
        </label>
        <label>
          to $
          <input
            className="pr2"
            type="number"
            min="0"
            step="1"
            inputMode="decimal"
            aria-label="Highest price in dollars"
            aria-invalid={range}
            value={params.get('max') ?? ''}
            onChange={(e) => set('max', e.target.value)}
          />
        </label>
        <label className="ck">
          <input
            type="checkbox"
            checked={stock}
            onChange={(e) => set('stock', e.target.checked ? '1' : '')}
          />
          In stock
        </label>
        <label className="ck">
          <input
            type="checkbox"
            checked={featured}
            onChange={(e) => set('featured', e.target.checked ? '1' : '')}
          />
          Featured
        </label>
        <label>
          Sort
          <select value={sort} onChange={(e) => set('sort', e.target.value)}>
            <option value="">Featured first</option>
            <option value="low">Price, low to high</option>
            <option value="high">Price, high to low</option>
            <option value="name">Name</option>
          </select>
        </label>
      </div>
      {range && (
        <p className="err" role="alert">
          The lowest price is above the highest one, so prices are not filtered.
        </p>
      )}
      {error ? (
        <Problem
          error={error}
          retry={() => {
            products.reload();
            if (iso) {
              countries.reload();
              index.reload();
            }
          }}
        />
      ) : loading ? (
        <>
          <p className="n">Fetching the shelves</p>
          <GridLoading />
        </>
      ) : (
        <>
          <p className="n" role="status">
            {plural(list.length, 'product')}
            {!plain && !(iso && !active && !kind && !term && !sort) && (
              <button type="button" className="ul" onClick={clear}>
                Clear
              </button>
            )}
          </p>
          {list.length ? (
            <div className="grid">
              {list.map((p, i) => (
                <Fragment key={p.productId}>
                  {pause && pauseTo && i === Math.min(3, list.length - 1) && (
                    <Go
                      className="brk"
                      to={`/products/${pauseTo.productId}`}
                      aria-label={pauseTo.name}
                    >
                      <Pic src={scene(pause[0])} alt={pause[1]} position={pause[3]} />
                    </Go>
                  )}
                  <Card product={p} eager={i < 5 && !!photoKey(p.imageUrl)} />
                </Fragment>
              ))}
            </div>
          ) : (
            <div className="none">
              <h2>Nothing matches</h2>
              <p>
                Try a shorter word, or{' '}
                <button type="button" className="ul" onClick={clear}>
                  clear the filters
                </button>
                .
              </p>
            </div>
          )}
        </>
      )}
    </main>
  );
}
