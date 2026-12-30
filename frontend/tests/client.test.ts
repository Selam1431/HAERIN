import { describe, expect, it, vi } from 'vitest';
import { api } from '../src/api';
import { ApiError, buildQuery, request } from '../src/api/client';
import { expiryOf, readSession } from '../src/api/session';
import { calls, server, signedIn } from './helpers';

const failure = async (work: Promise<unknown>) => {
  try {
    await work;
  } catch (error) {
    return error as ApiError;
  }
  throw new Error('expected a failure');
};

describe('API client', () => {
  it('sends the token only when signed in, and never on login', async () => {
    await api.products();
    signedIn();
    await api.cart();
    await api.login('tester', 'test-only-pass');
    const sent = vi
      .mocked(fetch)
      .mock.calls.map(([, i]) => (i?.headers as Record<string, string>).Authorization);
    expect(sent[0]).toBeUndefined();
    expect(sent[1]).toMatch(/^Bearer /);
    expect(sent[2]).toBeUndefined();
  });
  it('leaves empty filters out and repeats lists', () => {
    expect(buildQuery({ cat: 1, minPrice: undefined, subCategory: '' })).toBe('?cat=1');
    expect(buildQuery({ excludeTags: ['PORK', 'EGG'] })).toBe('?excludeTags=PORK&excludeTags=EGG');
  });
  it.each([
    [400, 'validation'],
    [403, 'forbidden'],
    [404, 'notFound'],
    [409, 'conflict'],
    [500, 'server'],
    [502, 'network'],
  ])('turns status %i into %s', async (status, kind) => {
    server.state.fail['GET /products'] = { status, message: 'A clear reason' };
    expect((await failure(api.products())).kind).toBe(kind);
  });
  it('never shows the inner message of a server failure', async () => {
    server.state.fail['GET /products'] = { status: 500, message: 'SQLException at line 40' };
    expect((await failure(api.products())).message).not.toMatch(/SQL/);
  });
  it('reports a backend that is not there, and an answer it cannot read', async () => {
    server.state.fail['GET /products'] = { drop: true, once: true };
    expect((await failure(api.products())).kind).toBe('network');
    server.state.fail['GET /products'] = { raw: '<html>', once: true };
    expect((await failure(api.products())).kind).toBe('invalid');
    server.state.fail['GET /products'] = { raw: '{"not":"a list"}' };
    expect((await failure(api.products())).kind).toBe('invalid');
  });
  it('gives up after its time limit', async () => {
    vi.stubGlobal(
      'fetch',
      (_: string, init: RequestInit) =>
        new Promise((_done, fail) =>
          init.signal?.addEventListener('abort', () => fail(new Error('x'))),
        ),
    );
    expect((await failure(request('/slow', { timeout: 20 }))).kind).toBe('timeout');
  });
  it('never repeats a failed change by itself', async () => {
    signedIn();
    server.state.fail['POST /orders'] = { status: 500 };
    await failure(api.checkout());
    expect(calls('POST /orders')).toBe(1);
  });
});

describe('session', () => {
  it('reads the expiry from the token and forgets an expired one', () => {
    signedIn(60);
    expect(expiryOf(readSession()?.token ?? '')).toBeGreaterThan(Date.now());
    signedIn(-1);
    expect(readSession()).toBeNull();
    expect(expiryOf('nonsense')).toBeNull();
  });
});
