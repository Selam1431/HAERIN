import type { ReactNode } from 'react';
import { useParams } from 'react-router';
import { ApiError } from '../api/client';
import { useRecipe } from '../hooks/useRecipe';
import type { FullRecipe } from '../hooks/useRecipe';
import { idFrom } from '../lib/format';
import NotFound from '../pages/NotFound';
import { Loading, Problem } from './ui';

/** Loads the recipe named in the address and shows waiting, missing and failed. */
export function RecipePage({
  what,
  children,
}: {
  what: string;
  children: (full: FullRecipe) => ReactNode;
}) {
  const id = idFrom(useParams().recipe);
  const query = useRecipe(id);
  if (!id || (query.error instanceof ApiError && query.error.kind === 'notFound'))
    return <NotFound title="We do not have that recipe" />;
  if (query.error)
    return (
      <main>
        <Problem error={query.error} retry={query.reload} />
      </main>
    );
  if (!query.data)
    return (
      <main className="none big">
        <Loading what={what} />
      </main>
    );
  return <div key={id}>{children(query.data)}</div>;
}
