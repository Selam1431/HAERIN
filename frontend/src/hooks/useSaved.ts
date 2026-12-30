import { useSyncExternalStore } from 'react';

// Hearts are a convenience of this browser. The backend has no saved list.
const KEY = 'haerin.saved';
const listeners = new Set<() => void>();
let saved: number[] = [];
try {
  const value = JSON.parse(localStorage.getItem(KEY) ?? '[]') as unknown;
  saved = Array.isArray(value) ? value.filter((x): x is number => Number.isInteger(x)) : [];
} catch {
  saved = [];
}
const subscribe = (f: () => void) => {
  listeners.add(f);
  return () => listeners.delete(f);
};
export const toggleSaved = (id: number) => {
  saved = saved.includes(id) ? saved.filter((x) => x !== id) : [...saved, id];
  try {
    localStorage.setItem(KEY, JSON.stringify(saved));
  } catch {
    /* kept until reload */
  }
  listeners.forEach((f) => f());
};
export const useSaved = () => useSyncExternalStore(subscribe, () => saved);
