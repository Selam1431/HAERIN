// The signed-in session. The token is the only thing that proves who someone
// is, and the backend checks it on every request. The role stored beside it is
// never used to decide access.
import type { LoginResponse } from '../types/api';

export interface Session {
  token: string;
  userId: number;
  username: string;
  /** Milliseconds since 1970, or null when the token does not say. */
  expiresAt: number | null;
}
const KEY = 'haerin.session';

export const expiryOf = (token: string): number | null => {
  try {
    const part = token.split('.')[1] ?? '';
    const json = JSON.parse(atob(part.replace(/-/g, '+').replace(/_/g, '/'))) as { exp?: unknown };
    return typeof json.exp === 'number' ? json.exp * 1000 : null;
  } catch {
    return null;
  }
};

export const toSession = ({ token, user }: LoginResponse): Session => ({
  token,
  userId: user.id,
  username: user.username,
  expiresAt: expiryOf(token),
});

export const readSession = (): Session | null => {
  try {
    const session = JSON.parse(localStorage.getItem(KEY) ?? 'null') as Session | null;
    if (!session?.token) return null;
    if (session.expiresAt !== null && session.expiresAt <= Date.now()) {
      localStorage.removeItem(KEY);
      return null;
    }
    return session;
  } catch {
    return null;
  }
};

export const writeSession = (session: Session | null) => {
  try {
    if (session) localStorage.setItem(KEY, JSON.stringify(session));
    else localStorage.removeItem(KEY);
  } catch {
    /* Private windows can refuse storage. Signing in then lasts until reload. */
  }
};
export const SESSION_KEY = KEY;
