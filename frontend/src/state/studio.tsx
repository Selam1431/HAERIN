import { createContext, useContext, useEffect, useMemo, useReducer } from 'react';
import type { Dispatch, ReactNode } from 'react';

/** One recipe being built. Ids are the backend's ingredient ids. */
export interface Build {
  servings: number;
  /** "7" in a bowl, or "4:7" for step 4 of a staged recipe. */
  placed: string[];
  leftOut: number[];
  past: Pick<Build, 'placed' | 'leftOut'>[];
}
export type StudioAction = { recipeId: number } & (
  | { type: 'open'; servings: number }
  | { type: 'toggle'; piece: string }
  | { type: 'place'; pieces: string[] }
  | { type: 'leaveOut'; ingredientId: number; pieces: string[] }
  | { type: 'servings'; servings: number }
  | { type: 'undo' }
  | { type: 'reset' }
  | { type: 'classic'; pieces: string[] }
);
export type StudioState = Record<number, Build>;
export const EMPTY: Build = { servings: 1, placed: [], leftOut: [], past: [] };

export const studioReducer = (state: StudioState, action: StudioAction): StudioState => {
  const now = state[action.recipeId] ?? EMPTY;
  const put = (next: Build) => ({ ...state, [action.recipeId]: next });
  const step = (next: Partial<Build>) =>
    put({
      ...now,
      ...next,
      past: [...now.past, { placed: now.placed, leftOut: now.leftOut }].slice(-50),
    });
  switch (action.type) {
    case 'open':
      return state[action.recipeId] ? state : put({ ...EMPTY, servings: action.servings });
    case 'toggle':
      return step({
        placed: now.placed.includes(action.piece)
          ? now.placed.filter((p) => p !== action.piece)
          : [...now.placed, action.piece],
      });
    case 'place':
      return step({ placed: [...new Set([...now.placed, ...action.pieces])] });
    case 'leaveOut': {
      const out = now.leftOut.includes(action.ingredientId);
      return step(
        out
          ? { leftOut: now.leftOut.filter((id) => id !== action.ingredientId) }
          : {
              leftOut: [...now.leftOut, action.ingredientId],
              placed: now.placed.filter((p) => !action.pieces.includes(p)),
            },
      );
    }
    case 'servings':
      return put({ ...now, servings: Math.min(100, Math.max(1, Math.round(action.servings))) });
    case 'undo': {
      const last = now.past.at(-1);
      return last ? put({ ...now, ...last, past: now.past.slice(0, -1) }) : state;
    }
    case 'reset':
      return step({ placed: [], leftOut: [] });
    case 'classic':
      return step({ placed: action.pieces, leftOut: [] });
  }
};

const KEY = 'haerin.studio';
const stored = (): StudioState => {
  try {
    const saved = JSON.parse(sessionStorage.getItem(KEY) ?? '{}') as StudioState;
    return Object.fromEntries(
      Object.entries(saved).filter(
        ([, b]) => Array.isArray(b?.placed) && Array.isArray(b.leftOut) && Array.isArray(b.past),
      ),
    );
  } catch {
    return {};
  }
};
const Context = createContext<[StudioState, Dispatch<StudioAction>] | null>(null);
export function StudioProvider({ children }: { children: ReactNode }) {
  const [state, dispatch] = useReducer(studioReducer, undefined, stored);
  useEffect(() => {
    try {
      sessionStorage.setItem(KEY, JSON.stringify(state));
    } catch {
      /* a build then lasts until the page is reloaded */
    }
  }, [state]);
  const value = useMemo<[StudioState, Dispatch<StudioAction>]>(() => [state, dispatch], [state]);
  return <Context value={value}>{children}</Context>;
}
export const useStudio = () => {
  const value = useContext(Context);
  if (!value) throw new Error('useStudio needs StudioProvider');
  return value;
};
