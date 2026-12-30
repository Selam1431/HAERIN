import { useEffect, useRef, useState } from 'react';
import { api } from '../api';
import { isAbort } from '../api/client';
import { useAuth } from '../state/auth';
import type { Order } from '../types/api';
import { useQuery } from './useQuery';

// The user id is part of each key, so one account can never see what another
// one loaded in this browser.
export const orderKey = (userId: number, orderId: number) => `order:${userId}:${orderId}`;
export const ORDERS_PER_PAGE = 10;

const NONE = { orders: [] as Order[], pages: 1, total: undefined as number | undefined };

/** The first page at once, older ones when asked for. */
export const useOrders = () => {
  const { session } = useAuth();
  const key = session ? `orders:${session.userId}` : null;
  const first = useQuery(key, (signal) => api.orders(0, ORDERS_PER_PAGE, signal), {
    cached: false,
  });
  const [older, setOlder] = useState(NONE);
  const [loadingMore, setLoadingMore] = useState(false);
  const [moreError, setMoreError] = useState<unknown>();
  const running = useRef<AbortController | null>(null);

  // A new first page starts over, and so does another account.
  useEffect(() => {
    setOlder(NONE);
    setMoreError(undefined);
    setLoadingMore(false);
    return () => {
      running.current?.abort();
      running.current = null;
    };
  }, [first.data, key]);

  const loadMore = async () => {
    if (running.current) return;
    const controller = (running.current = new AbortController());
    setLoadingMore(true);
    setMoreError(undefined);
    try {
      const next = await api.orders(older.pages, ORDERS_PER_PAGE, controller.signal);
      setOlder((now) => ({
        orders: [...now.orders, ...next.orders],
        pages: now.pages + 1,
        total: next.total,
      }));
    } catch (error) {
      if (isAbort(error)) return;
      setMoreError(error);
    }
    running.current = null;
    setLoadingMore(false);
  };

  // An order placed meanwhile on another device pushes the others down a page,
  // so the same order can arrive twice. It is shown once.
  const data = first.data && [
    ...new Map([...first.data.orders, ...older.orders].map((o) => [o.orderId, o])).values(),
  ];
  const total = older.total ?? first.data?.total ?? 0;
  return {
    data,
    error: first.error,
    reload: first.reload,
    total,
    more: Math.max(0, total - older.pages * ORDERS_PER_PAGE),
    loadMore,
    loadingMore,
    moreError,
  };
};
/** A confirmed order never changes, so it may be kept for a few minutes. */
export const useOrder = (orderId: number | null) => {
  const { session } = useAuth();
  return useQuery(session && orderId ? orderKey(session.userId, orderId) : null, (signal) =>
    api.order(orderId ?? 0, signal),
  );
};
