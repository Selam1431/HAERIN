import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import type { ReactNode } from 'react';
import { api } from '../api';
import { ApiError, isAbort } from '../api/client';
import type { Cart, CartLine } from '../types/api';
import { useAuth } from './auth';

interface CartState {
  cart: Cart | null;
  lines: CartLine[];
  /** Number of packages in the basket, for the badge. */
  count: number;
  error: unknown;
  /** True while a change is on its way to the store. */
  busy: boolean;
  quantityOf: (productId: number) => number;
  add: (productId: number, quantity?: number) => Promise<Cart>;
  setQuantity: (productId: number, quantity: number) => Promise<Cart>;
  remove: (productId: number) => Promise<Cart>;
  clear: () => Promise<Cart>;
  /** Use a cart that another endpoint returned. */
  accept: (cart: Cart) => void;
  refresh: () => Promise<Cart | null>;
}
const Context = createContext<CartState | null>(null);

/** The basket lives on the server. This holds the last answer and never adds up money. */
export function CartProvider({ children }: { children: ReactNode }) {
  const { session } = useAuth();
  const token = session?.token;
  const [cart, setCart] = useState<Cart | null>(null);
  const [error, setError] = useState<unknown>();
  const [pending, setPending] = useState(0);
  const latest = useRef<Cart | null>(null);
  const line = useRef<Promise<unknown>>(Promise.resolve());

  const accept = useCallback((next: Cart) => {
    latest.current = next;
    setCart(next);
    setError(undefined);
  }, []);

  const refresh = useCallback(async () => {
    try {
      const next = await api.cart();
      accept(next);
      return next;
    } catch (problem) {
      setError(problem);
      return null;
    }
  }, [accept]);

  useEffect(() => {
    latest.current = null;
    setCart(null);
    setError(undefined);
    if (!token) return;
    const controller = new AbortController();
    api.cart(controller.signal).then(accept, (problem: unknown) => {
      if (!controller.signal.aborted && !isAbort(problem)) setError(problem);
    });
    return () => controller.abort();
  }, [token, accept]);

  // One change at a time, in the order they were pressed. A failed change is
  // reported and never repeated; the basket is read again instead.
  const change = useCallback(
    (work: () => Promise<Cart>) => {
      const run = async () => {
        setPending((n) => n + 1);
        try {
          const next = await work();
          accept(next);
          return next;
        } catch (problem) {
          if (!(problem instanceof ApiError && problem.kind === 'unauthorized')) await refresh();
          throw problem;
        } finally {
          setPending((n) => n - 1);
        }
      };
      const result = line.current.then(run, run);
      line.current = result.catch(() => undefined);
      return result;
    },
    [accept, refresh],
  );

  const value = useMemo<CartState>(() => {
    const held = (id: number) => latest.current?.items[id]?.quantity ?? 0;
    const lines = Object.values(cart?.items ?? {});
    return {
      cart,
      lines,
      count: lines.reduce((n, l) => n + l.quantity, 0),
      error,
      busy: pending > 0,
      quantityOf: (id) => cart?.items[id]?.quantity ?? 0,
      add: (id, quantity = 1) =>
        change(async () => {
          const before = held(id);
          if (before > 0) return api.setCartQuantity(id, before + quantity);
          const first = await api.addToCart(id);
          return quantity > 1 ? api.setCartQuantity(id, quantity) : first;
        }),
      setQuantity: (id, quantity) => change(() => api.setCartQuantity(id, quantity)),
      remove: (id) =>
        change(async () => {
          try {
            return await api.removeFromCart(id);
          } catch (problem) {
            // Already gone, perhaps from another tab. That is what was wanted.
            if (problem instanceof ApiError && problem.kind === 'notFound') return api.cart();
            throw problem;
          }
        }),
      clear: () => change(() => api.clearCart()),
      accept,
      refresh,
    };
  }, [cart, error, pending, change, accept, refresh]);
  return <Context value={value}>{children}</Context>;
}
export const useCart = () => {
  const value = useContext(Context);
  if (!value) throw new Error('useCart needs CartProvider');
  return value;
};
