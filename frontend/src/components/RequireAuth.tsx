import { useRef } from 'react';
import { Navigate, Outlet, useLocation } from 'react-router';
import { useAuth } from '../state/auth';

/**
 * Sends a visitor to sign in and brings them back afterwards. This is only a
 * courtesy: the backend refuses these requests without a valid token anyway.
 */
export function RequireAuth() {
  const { session, expired } = useAuth();
  const { pathname, search } = useLocation();
  const wasSignedIn = useRef(!!session);
  if (session) return <Outlet />;
  // Someone who chose to sign out goes to the front page, not to a login form.
  if (wasSignedIn.current && !expired) return <Navigate to="/" replace />;
  return <Navigate to="/login" replace state={{ from: pathname + search }} />;
}
