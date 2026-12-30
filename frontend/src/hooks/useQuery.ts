import { useCallback, useEffect, useRef, useState } from 'react';
import { isAbort } from '../api/client';

// Reads that many screens share, such as countries, are kept for a few minutes.
// Stock and prices are not cached beyond that, and a cart never is.
const cache = new Map<string, { at: number; value: unknown }>();
const FRESH = 3 * 60_000;
export const clearCache = (prefix = '') => {
  for (const key of cache.keys()) if (key.startsWith(prefix)) cache.delete(key);
};

/** Keeps an answer that arrived another way, such as a new order from checkout. */
export const remember = (key: string, value: unknown) => cache.set(key, { at: Date.now(), value });

export interface QueryState<T> {
  data: T | undefined;
  error: unknown;
  loading: boolean;
  reload: () => void;
}

/** key null means "do not load". keep leaves the old answer up while a new one loads. */
export function useQuery<T>(
  key: string | null,
  load: (signal: AbortSignal) => Promise<T>,
  { cached = true, keep = false } = {},
): QueryState<T> {
  const read = () => {
    const hit = key && cached ? cache.get(key) : undefined;
    return hit && Date.now() - hit.at < FRESH ? (hit.value as T) : undefined;
  };
  const [state, setState] = useState(() => ({ key, data: read(), error: undefined as unknown }));
  const [turn, setTurn] = useState(0);
  const loader = useRef(load);
  loader.current = load;

  useEffect(() => {
    if (!key) return;
    const hit = turn === 0 ? read() : undefined;
    if (hit !== undefined) {
      setState({ key, data: hit, error: undefined });
      return;
    }
    const controller = new AbortController();
    loader.current(controller.signal).then(
      (data) => {
        if (controller.signal.aborted) return;
        if (cached) cache.set(key, { at: Date.now(), value: data });
        setState({ key, data, error: undefined });
      },
      (error: unknown) => {
        if (controller.signal.aborted || isAbort(error)) return;
        setState((old) => ({ key, data: keep ? old.data : undefined, error }));
      },
    );
    return () => controller.abort();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key, turn, cached]);

  const reload = useCallback(() => {
    setState((old) => ({ ...old, error: undefined }));
    setTurn((n) => n + 1);
  }, []);

  if (!key) return { data: undefined, error: undefined, loading: false, reload };
  const current = state.key === key;
  const data = current || keep ? state.data : read();
  const error = current ? state.error : undefined;
  return { data, error, loading: !error && (!current || state.data === undefined), reload };
}
