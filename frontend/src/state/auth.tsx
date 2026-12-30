import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import { api } from '../api';
import { setExpiredHandler } from '../api/client';
import { clearCache } from '../hooks/useQuery';
import { SESSION_KEY, readSession, toSession, writeSession } from '../api/session';
import type { Session } from '../api/session';

interface Auth {
  session: Session | null;
  /** True after the backend or the clock ended a session the visitor still had. */
  expired: boolean;
  signIn: (username: string, password: string) => Promise<void>;
  signOut: () => void;
}
const Context = createContext<Auth | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState(readSession);
  const [expired, setExpired] = useState(false);

  const end = useCallback((byItself: boolean) => {
    // Orders and profile belong to the person who just left.
    clearCache();
    writeSession(null);
    setSession(null);
    setExpired(byItself);
  }, []);

  useEffect(() => setExpiredHandler(() => end(true)), [end]);

  // End the session when its token does, rather than at the next failed click.
  useEffect(() => {
    if (!session?.expiresAt) return;
    const wait = Math.min(Math.max(session.expiresAt - Date.now(), 0), 2_000_000_000);
    const timer = setTimeout(() => end(true), wait);
    return () => clearTimeout(timer);
  }, [session, end]);

  // Signing in or out in another tab applies here too.
  useEffect(() => {
    const sync = (event: StorageEvent) => {
      if (event.key === SESSION_KEY || event.key === null) setSession(readSession());
    };
    window.addEventListener('storage', sync);
    return () => window.removeEventListener('storage', sync);
  }, []);

  const signIn = useCallback(async (username: string, password: string) => {
    const next = toSession(await api.login(username, password));
    writeSession(next);
    setSession(next);
    setExpired(false);
  }, []);

  const signOut = useCallback(() => end(false), [end]);

  const value = useMemo(
    () => ({ session, expired, signIn, signOut }),
    [session, expired, signIn, signOut],
  );
  return <Context value={value}>{children}</Context>;
}
export const useAuth = () => {
  const value = useContext(Context);
  if (!value) throw new Error('useAuth needs AuthProvider');
  return value;
};
