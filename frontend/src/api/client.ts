// The one place that talks to the backend. Nothing here retries by itself:
// repeating a checkout or an "add" could create it twice.
import { readSession } from './session';

export const API_BASE = (import.meta.env.VITE_API_BASE_URL ?? '/api').replace(/\/$/, '');

export type ErrorKind =
  | 'network' // no answer at all, so a change may or may not have happened
  | 'timeout'
  | 'unauthorized'
  | 'forbidden'
  | 'notFound'
  | 'conflict'
  | 'validation'
  | 'server'
  | 'invalid'; // an answer that is not what the contract promises

export class ApiError extends Error {
  constructor(
    readonly kind: ErrorKind,
    readonly status: number,
    message: string,
    /** True when the backend itself wrote the message, so it is safe to show. */
    readonly fromServer = false,
  ) {
    super(message);
    this.name = 'ApiError';
  }
  /** The request left the browser but its result is not known. */
  get outcomeUnknown() {
    return this.kind === 'network' || this.kind === 'timeout' || this.kind === 'server';
  }
}

const FALLBACK: Record<ErrorKind, string> = {
  network: 'The store is not answering. Check your connection, then try again.',
  timeout: 'The store is taking too long to answer. Try again in a moment.',
  unauthorized: 'Sign in to continue.',
  forbidden: 'Your account does not have access to this.',
  notFound: 'We could not find that.',
  conflict: 'Something changed in the meantime. Nothing was saved.',
  validation: 'Some of the details were not accepted. Check them and try again.',
  server: 'Something went wrong at the store. Try again in a moment.',
  invalid: 'The store sent an answer we could not read. Try again in a moment.',
};

const kindOf = (status: number): ErrorKind => {
  if (status === 401) return 'unauthorized';
  if (status === 403) return 'forbidden';
  if (status === 404) return 'notFound';
  if (status === 409) return 'conflict';
  // A gateway status comes from the proxy in front of an absent backend.
  if (status === 502 || status === 503 || status === 504) return 'network';
  return status >= 500 ? 'server' : 'validation';
};

type Query = Record<string, string | number | boolean | undefined | readonly (string | number)[]>;
export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE';
  query?: Query;
  body?: unknown;
  signal?: AbortSignal;
  /** Milliseconds. 0 waits as long as the browser does. */
  timeout?: number;
  /** Receives the headers of a successful answer. */
  onHeaders?: (headers: Headers) => void;
  /** Send no token and do not treat 401 as an expired session. */
  anonymous?: boolean;
}

let onExpired: () => void = () => {};
/** Called once when the backend refuses a token the browser still held. */
export const setExpiredHandler = (handler: () => void) => {
  onExpired = handler;
};

export const buildQuery = (query: Query = {}) => {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query)) {
    if (value === undefined || value === '') continue;
    if (Array.isArray(value)) value.forEach((item) => params.append(key, String(item)));
    else params.set(key, String(value));
  }
  const text = params.toString();
  return text ? `?${text}` : '';
};

const messageFrom = (body: unknown, kind: ErrorKind): [string, boolean] => {
  const message = (body as { message?: unknown } | null)?.message;
  // Server failures can carry internal details, so those are never shown.
  if (kind !== 'server' && kind !== 'network' && typeof message === 'string') {
    const text = message.trim();
    const generic =
      /^(No message available|Unauthorized|Forbidden|Not Found|Conflict|Bad Request|Validation failed.*|Access Denied)$/i;
    if (text && text.length < 300 && !generic.test(text)) return [text, true];
  }
  return [FALLBACK[kind], false];
};

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', query, body, signal, timeout = 20_000, anonymous } = options;
  const token = anonymous ? null : readSession()?.token;
  const headers: Record<string, string> = { Accept: 'application/json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (token) headers.Authorization = `Bearer ${token}`;

  const controller = new AbortController();
  const cancel = () => controller.abort();
  if (signal?.aborted) controller.abort();
  signal?.addEventListener('abort', cancel);
  let timedOut = false;
  const timer = timeout
    ? setTimeout(() => {
        timedOut = true;
        controller.abort();
      }, timeout)
    : undefined;

  try {
    const response = await fetch(`${API_BASE}${path}${buildQuery(query)}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: controller.signal,
    });
    const text = await response.text();
    let data: unknown = null;
    let readable = true;
    if (text) {
      try {
        data = JSON.parse(text);
      } catch {
        readable = false;
      }
    }
    if (!response.ok) {
      const kind = kindOf(response.status);
      if (kind === 'unauthorized' && token) {
        onExpired();
        throw new ApiError(kind, 401, 'Your session has ended. Sign in again to continue.');
      }
      const [message, fromServer] = messageFrom(data, kind);
      throw new ApiError(kind, response.status, message, fromServer);
    }
    if (!readable) throw new ApiError('invalid', response.status, FALLBACK.invalid);
    options.onHeaders?.(response.headers);
    return data as T;
  } catch (error) {
    if (error instanceof ApiError) throw error;
    if (signal?.aborted) throw new DOMException('Aborted', 'AbortError');
    if (timedOut) throw new ApiError('timeout', 0, FALLBACK.timeout);
    throw new ApiError('network', 0, FALLBACK.network);
  } finally {
    clearTimeout(timer);
    signal?.removeEventListener('abort', cancel);
  }
}

/** Refuses an answer that does not have the promised shape. */
export const expect = <T>(value: T, valid: (value: T) => unknown): T => {
  let ok = false;
  try {
    ok = Boolean(value && valid(value));
  } catch {
    ok = false;
  }
  if (!ok) throw new ApiError('invalid', 200, FALLBACK.invalid);
  return value;
};

export const messageOf = (error: unknown) =>
  error instanceof ApiError ? error.message : 'Something went wrong. Try again in a moment.';
export const isAbort = (error: unknown) =>
  (error as { name?: string } | null)?.name === 'AbortError';
