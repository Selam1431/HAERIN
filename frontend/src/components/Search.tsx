import { useDeferredValue, useState } from 'react';
import { useNavigate } from 'react-router';
import { api } from '../api';
import { useProducts } from '../hooks/useProducts';
import { useQuery } from '../hooks/useQuery';
import { productPath } from '../lib/format';
import { findProducts } from '../lib/search';
import { useUi } from '../state/ui';
import { Row } from './product';
import { RecipeCard } from './recipe';
import { Icon, Loading, Problem } from './ui';

export function Search() {
  const [text, setText] = useState('');
  const term = useDeferredValue(text.trim());
  const { open } = useUi();
  const navigate = useNavigate();
  const products = useProducts();
  const recipes = useQuery('recipes:all', (signal) => api.recipes({}, signal));
  const found = term ? findProducts(products.data ?? [], term).slice(0, 6) : [];
  const dishes = term
    ? (recipes.data?.content ?? [])
        .filter((r) =>
          `${r.name} ${r.localName ?? ''} ${r.countryName} ${r.cuisineName} ${r.description}`
            .toLowerCase()
            .includes(term.toLowerCase()),
        )
        .slice(0, 3)
    : [];
  return (
    <div className="sr">
      <label>
        <Icon name="search" />
        <input
          autoFocus
          type="search"
          placeholder="Garlic, ramen, Ethiopia"
          aria-label="Search HAERIN"
          value={text}
          onChange={(e) => setText(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter' && found[0]) {
              open('');
              navigate(productPath(found[0]));
            }
          }}
        />
        <button type="button" className="icb" onClick={() => open('')} aria-label="Close">
          <Icon name="x" />
        </button>
      </label>
      {!term ? (
        <p className="try">
          {['Garlic', 'Noodles', 'Spices', 'Cheese', 'Korea'].map((word) => (
            <button key={word} type="button" className="ul" onClick={() => setText(word)}>
              {word}
            </button>
          ))}
        </p>
      ) : products.loading ? (
        <Loading what="Looking along the shelves" />
      ) : products.error && !dishes.length ? (
        <Problem error={products.error} retry={products.reload} />
      ) : (
        <div
          className="so"
          onClick={(e) => (e.target as HTMLElement).closest('a') && open('')}
          aria-live="polite"
        >
          {found.length > 0 && (
            <ul>
              {found.map((p) => (
                <Row key={p.productId} product={p} />
              ))}
            </ul>
          )}
          {dishes.length > 0 && (
            <div className="rs">
              {dishes.map((r) => (
                <RecipeCard key={r.recipeId} recipe={r} />
              ))}
            </div>
          )}
          {!found.length && !dishes.length && (
            <p>Nothing for “{term}”. Try an ingredient or a country.</p>
          )}
        </div>
      )}
    </div>
  );
}
