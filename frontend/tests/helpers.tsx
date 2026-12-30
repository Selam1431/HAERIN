import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter } from 'react-router';
import { RouterProvider } from 'react-router/dom';
import { vi } from 'vitest';
import { Providers } from '../src/Providers';
import { toSession, writeSession } from '../src/api/session';
import { routes } from '../src/routes';
import { createApi } from './mock/api.mjs';

export let server: ReturnType<typeof createApi>;
/** Sends the shop's fetch calls to a fresh in-memory stand-in. */
export const connect = () => {
  server = createApi();
  vi.stubGlobal(
    'fetch',
    vi.fn(async (input: string, init: RequestInit = {}) => {
      const headers = init.headers as Record<string, string>;
      await Promise.resolve();
      if (init.signal?.aborted) throw new DOMException('Aborted', 'AbortError');
      const answer = server.handle(
        init.method ?? 'GET',
        input.replace(/^\/api/, ''),
        headers.Authorization,
        init.body ? JSON.parse(init.body as string) : undefined,
      );
      if (answer.drop) throw new TypeError('Failed to fetch');
      return new Response(answer.raw ?? JSON.stringify(answer.body), {
        status: answer.status,
        headers: answer.headers,
      });
    }),
  );
};
export const signedIn = (seconds?: number) => {
  writeSession(
    toSession({
      token: server.token('tester', seconds),
      user: { id: 1, username: 'tester', authorities: [] },
    }),
  );
  return server.users.get('tester');
};
export const visit = (path: string) => {
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <Providers>
      <RouterProvider router={router} />
    </Providers>,
  );
  return { router, user: userEvent.setup(), at: () => router.state.location.pathname };
};
export const heading = (name: string | RegExp) => screen.findByRole('heading', { name });
export const calls = (key: string) => server.state.log.filter((k) => k === key).length;
