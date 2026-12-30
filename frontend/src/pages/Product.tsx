import { useEffect, useState } from 'react';
import { useParams } from 'react-router';
import { api } from '../api';
import { ApiError } from '../api/client';
import { Card, ProductImage, useBuy } from '../components/product';
import { RecipeCard } from '../components/recipe';
import { Go, Head, Icon, Loading, Problem, Stepper, useTitle } from '../components/ui';
import { departmentOf } from '../content/departments';
import { photoKey, toneOf } from '../content/photos';
import { useProducts } from '../hooks/useProducts';
import { useQuery } from '../hooks/useQuery';
import { useRecipeIndex, uses } from '../hooks/useRecipeIndex';
import { toggleSaved, useSaved } from '../hooks/useSaved';
import { idFrom, money } from '../lib/format';
import { useCart } from '../state/cart';
import NotFound from './NotFound';

export default function ProductPage() {
  const id = idFrom(useParams().id);
  // Read fresh each time: this page shows how many are left.
  const query = useQuery(id ? `product:${id}` : null, (signal) => api.product(id ?? 0, signal), {
    cached: false,
  });
  const product = query.data;
  const all = useProducts();
  const index = useRecipeIndex();
  const saved = useSaved();
  const { quantityOf, busy } = useCart();
  const buy = useBuy();
  const [n, setN] = useState(1);
  useEffect(() => setN(1), [id]);
  useTitle(product?.name);

  if (!id || (query.error instanceof ApiError && query.error.kind === 'notFound'))
    return <NotFound />;
  if (query.error)
    return (
      <main>
        <Problem error={query.error} retry={query.reload} />
      </main>
    );
  if (!product)
    return (
      <main className="none big">
        <Loading />
      </main>
    );

  const department = departmentOf(product);
  const held = quantityOf(product.productId);
  const left = Math.max(0, product.stock - held);
  const dishes = (index.data ?? []).filter((e) => uses(e, product.productId)).map((e) => e.recipe);
  const lands = [...new Map(dishes.map((r) => [r.countryId, r.countryName])).values()];
  const beside = (all.data ?? [])
    .filter((p) => p.productId !== product.productId && departmentOf(p)?.slug === department?.slug)
    .sort(
      (a, b) =>
        Number(b.subCategory === product.subCategory) -
        Number(a.subCategory === product.subCategory),
    )
    .slice(0, 5);
  const heart = saved.includes(product.productId);

  return (
    <main className="prod">
      <section className="pd" style={toneOf(photoKey(product.imageUrl))}>
        <div className="ph">
          <ProductImage
            key={product.productId}
            className="main"
            imageUrl={product.imageUrl}
            name={product.name}
            size="large"
            eager
          />
        </div>
        <div className="pi">
          {department && (
            <p className="crumb">
              <Go to={`/shop/${department.slug}`}>{department.name}</Go>
            </p>
          )}
          <h1>{product.name}</h1>
          <p className="pt">{product.description}</p>
          <p className="pr">
            <b>{money(product.price)}</b>
          </p>
          <div className="pb">
            {left > 0 ? (
              <>
                <Stepper
                  value={Math.min(n, left)}
                  max={left}
                  onChange={setN}
                  label={product.name}
                />
                <button
                  type="button"
                  className="btn full"
                  disabled={busy}
                  onClick={() => void buy(product, Math.min(n, left)).then((ok) => ok && setN(1))}
                >
                  Add to basket
                </button>
              </>
            ) : (
              <button type="button" className="btn full" disabled>
                {product.stock ? 'All we have is in your basket' : 'Sold out'}
              </button>
            )}
            <button
              type="button"
              className="hrt"
              aria-pressed={heart}
              onClick={() => toggleSaved(product.productId)}
              aria-label={heart ? 'Remove from saved' : 'Save for later'}
            >
              <Icon name="heart" on={heart} />
            </button>
          </div>
          <dl>
            <div>
              <dt>Availability</dt>
              <dd>
                {!product.stock
                  ? 'Sold out'
                  : product.stock < 6
                    ? `Only ${product.stock} left`
                    : `${product.stock} in stock`}
                {held ? `, ${held} in your basket` : ''}
              </dd>
            </div>
            {product.subCategory && (
              <div>
                <dt>Shelf</dt>
                <dd>{product.subCategory}</dd>
              </div>
            )}
            {lands.length > 0 && (
              <div>
                <dt>At home in</dt>
                <dd>{lands.join(', ')}</dd>
              </div>
            )}
          </dl>
        </div>
      </section>
      {dishes.length > 0 && (
        <section className="sec">
          <Head title="Cook with it" />
          <div className="rs">
            {dishes.slice(0, 4).map((r) => (
              <RecipeCard key={r.recipeId} recipe={r} />
            ))}
          </div>
        </section>
      )}
      {beside.length > 0 && department && (
        <section className="sec">
          <Head
            title="Beside it on the shelf"
            to={`/shop/${department.slug}`}
            more={department.name}
          />
          <div className="grid">
            {beside.map((p) => (
              <Card key={p.productId} product={p} />
            ))}
          </div>
        </section>
      )}
    </main>
  );
}
