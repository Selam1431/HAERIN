import { api } from '../api';
import { Card, Row } from '../components/product';
import { DishImage, RecipeCard } from '../components/recipe';
import { Go, GridLoading, Ground, Head, Loading, Problem, useTitle } from '../components/ui';
import { DEPARTMENTS, departmentOf } from '../content/departments';
import { JOURNAL } from '../content/journal';
import { photoKey, scene, smallPhoto } from '../content/photos';
import { useProducts } from '../hooks/useProducts';
import { useQuery } from '../hooks/useQuery';
import { useRecipeIndex } from '../hooks/useRecipeIndex';
import { duration } from '../lib/format';
import { useKitchen } from '../state/kitchen';

/** Shelf choices for the front page, by photograph name. Only what the store returns is shown. */
const ABROAD = [
  'gochujang',
  'mirin',
  'dumpling-wrappers',
  'berbere',
  'olive-oil',
  'corn-tortillas',
];
const RAINY = ['shoyu-ramen', 'bibimbap', 'misir-wat', 'carbonara'];

export default function Home() {
  useTitle();
  const products = useProducts();
  const recipes = useQuery('recipes:all', (signal) => api.recipes({}, signal));
  const all = products.data ?? [];
  const inDepartment = (slug: string) => all.filter((p) => departmentOf(p)?.slug === slug);
  const abroad = ABROAD.flatMap((key) => all.find((p) => photoKey(p.imageUrl) === key) ?? []);
  const rainy = RAINY.flatMap((slug) => recipes.data?.content.find((r) => r.slug === slug) ?? []);
  const shelf = (list: typeof all) =>
    products.loading ? (
      <Loading />
    ) : products.error ? (
      <Problem error={products.error} retry={products.reload} />
    ) : (
      <ul>
        {list.map((p) => (
          <Row key={p.productId} product={p} />
        ))}
      </ul>
    );
  return (
    <main className="home">
      <section className="hero">
        <picture>
          <source media="(max-width:760px),(max-aspect-ratio:11/10)" srcSet={scene('hero-m')} />
          <img
            src={scene('hero')}
            srcSet={`${scene('hero-s')} 1440w, ${scene('hero')} 2600w`}
            sizes="100vw"
            alt="Inside the HAERIN store: carved wooden counters of fruit and vegetables, greenery hanging over the shelves, and golden lamps"
            fetchPriority="high"
          />
        </picture>
        <div className="ht">
          <h1>
            <span>There’s always a place </span>
            <span>at our table.</span>
          </h1>
          <p>
            From fresh market finds to flavors from around the world, bring something wonderful
            home.
          </p>
          <Go to="/shop" className="btn">
            Explore the market
          </Go>
        </div>
        <button
          type="button"
          className="down"
          aria-label="Scroll down to the departments"
          onClick={(e) => {
            const hero = e.currentTarget.closest('section');
            const calm = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
            // The bar at the top is 56px high once the page has moved.
            window.scrollTo({
              top: (hero?.offsetHeight ?? window.innerHeight) - 56,
              behavior: calm ? 'auto' : 'smooth',
            });
          }}
        >
          <svg viewBox="0 0 24 44" width="24" height="44" aria-hidden="true">
            <path d="M12 2v38M4 32l8 8 8-8" />
          </svg>
        </button>
      </section>
      <nav className="doors" aria-label="Departments">
        {DEPARTMENTS.map((d) => (
          <Go key={d.slug} to={`/shop/${d.slug}`}>
            <span>
              <img src={scene(d.door[0])} alt="" style={{ objectPosition: d.door[1] }} />
            </span>
            {d.name}
          </Go>
        ))}
      </nav>
      <section className="counter">
        <Ground name="butcher" position="50% 60%" />
        <div className="ch">
          <h2>The butcher’s counter</h2>
          <p>
            Chicken for the pot, beef and pork ground fresh, and pancetta for a proper carbonara.
          </p>
          <Go to="/shop/meat" className="btn">
            See the counter
          </Go>
        </div>
        <div className="slip">{shelf(inDepartment('meat').slice(0, 5))}</div>
      </section>
      <section className="linen">
        <Ground name="linen" position="30% 60%" />
        <div className="slip">
          <h2>From the market</h2>
          {shelf(inDepartment('produce').slice(0, 5))}
        </div>
      </section>
      <section className="abroad">
        <Ground name="shelves" small={false} position="50% 50%" />
        <Head title="The international pantry" to="/shop/pantry" more="The whole pantry" />
        {products.loading ? (
          <GridLoading count={6} className="grid six" />
        ) : products.error ? (
          <Problem error={products.error} retry={products.reload} />
        ) : (
          <div className="grid six">
            {abroad.map((p) => (
              <Card key={p.productId} product={p} />
            ))}
          </div>
        )}
      </section>
      <section className="wet">
        <Ground name="rain" position="50% 30%" />
        <Head title="Something hot, while it rains" to="/recipes" more="All recipes" />
        {recipes.loading ? (
          <GridLoading count={4} className="rs" />
        ) : recipes.error ? (
          <Problem error={recipes.error} retry={recipes.reload} />
        ) : (
          <div className="rs">
            {rainy.map((r) => (
              <RecipeCard key={r.recipeId} recipe={r} />
            ))}
          </div>
        )}
      </section>
      <section className="journal">
        <Ground name="plant" position="70% 40%" />
        <div className="ji">
          <h2>The Culinary Atlas</h2>
          <p>
            A journal of tables around the world. Turn a page, meet a country, and take its
            ingredients home.
          </p>
          <Go to="/atlas" className="btn">
            Open the journal
          </Go>
        </div>
        <Go className="mini" to="/atlas/et" aria-label="Open the Ethiopia chapter">
          <span className="ml">
            <img src={scene('t-et-s')} alt={JOURNAL.ET?.table.alt} loading="lazy" />
          </span>
          <span className="mr2">
            <b lang="am">{JOURNAL.ET?.native}</b>
            <i>Ethiopia</i>
            <img src={scene('m-et')} alt="" loading="lazy" />
          </span>
        </Go>
      </section>
      <QuickChef />
    </main>
  );
}

/** A first taste of the Personal Chef. The real matching happens on its own page. */
function QuickChef() {
  const { atHome, toggle } = useKitchen();
  const index = useRecipeIndex();
  const entries = index.data ?? [];
  const seen = new Map(
    entries
      .flatMap((e) => e.ingredients)
      .filter((i) => !i.staple && photoKey(i.products[0]?.imageUrl))
      .map((i) => [i.ingredientId, i]),
  );
  const often = (id: number) =>
    entries.filter((e) => e.ingredients.some((i) => i.ingredientId === id)).length;
  const tiles = [...seen.values()]
    .sort((a, b) => often(b.ingredientId) - often(a.ingredientId))
    .slice(0, 10);
  const best = entries
    .map((e) => ({ ...e, used: e.ingredients.filter((i) => atHome.includes(i.ingredientId)) }))
    .filter((e) => e.used.length)
    .sort((a, b) => b.used.length - a.used.length)[0];
  if (index.error) return null;
  return (
    <section className="qc">
      <Ground name="leaf" position="0% 50%" />
      <div className="qi">
        <h2>What is in your kitchen?</h2>
        <p>Tap what you have. The Personal Chef finds a dinner in it.</p>
        {index.loading ? (
          <Loading />
        ) : (
          <ul className="tiles">
            {tiles.map((i) => (
              <li key={i.ingredientId}>
                <button
                  type="button"
                  aria-pressed={atHome.includes(i.ingredientId)}
                  onClick={() => toggle(i.ingredientId)}
                >
                  <img
                    src={smallPhoto(photoKey(i.products[0]?.imageUrl) ?? '')}
                    alt=""
                    loading="lazy"
                  />
                  <span>{i.name}</span>
                </button>
              </li>
            ))}
          </ul>
        )}
      </div>
      <div className="qr" aria-live="polite">
        {best ? (
          <>
            <DishImage key={best.recipe.recipeId} recipe={best.recipe} />
            <h3>{best.recipe.name}</h3>
            <p>
              {duration(best.recipe.totalMinutes)}. It uses your{' '}
              {best.used.map((i) => i.name.toLowerCase()).join(', ')}.
            </p>
            <Go to="/chef" className="btn">
              Ask the Personal Chef
            </Go>
          </>
        ) : (
          <p>Nothing chosen yet.</p>
        )}
      </div>
    </section>
  );
}
