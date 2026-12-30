import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { Navigate, useLocation, useNavigate } from 'react-router';
import { api } from '../api';
import { ApiError, messageOf } from '../api/client';
import { Go, Pic, useTitle } from '../components/ui';
import { useAuth } from '../state/auth';
import { useCart } from '../state/cart';
import { useUi } from '../state/ui';

export interface SignState {
  from?: string;
  note?: string;
  add?: { productId: number; name: string; quantity: number };
}
/** Only ever a page of this shop, never an address from outside. */
const safe = (from: string | undefined) =>
  from && /^\/(?!\/)/.test(from) && !/^\/(login|register)/.test(from) ? from : '/account';

export default function Sign({ register = false }: { register?: boolean }) {
  useTitle(register ? 'Create an account' : 'Sign in');
  const { session, expired, signIn } = useAuth();
  const { add } = useCart();
  const { say } = useUi();
  const navigate = useNavigate();
  const state = (useLocation().state ?? {}) as SignState;
  const [form, setForm] = useState({ username: '', password: '', confirm: '' });
  const [errors, setErrors] = useState<Partial<Record<keyof typeof form | 'all', string>>>({});
  const [busy, setBusy] = useState(false);
  const [entered, setEntered] = useState(false);
  const page = useRef<HTMLFormElement>(null);

  // Runs once the new session has reached the basket.
  const wish = useRef(state.add);
  useEffect(() => {
    if (!session || !entered) return;
    const item = wish.current;
    wish.current = undefined;
    navigate(safe(state.from), { replace: true });
    if (item)
      add(item.productId, item.quantity).then(
        () => say(`${item.name} added`, { basket: true }),
        (e: unknown) => say(messageOf(e)),
      );
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [session, entered]);
  if (session && !entered) return <Navigate to={safe(state.from)} replace />;

  const field = (name: keyof typeof form) => ({
    id: `s-${name}`,
    name,
    value: form[name],
    'aria-invalid': !!errors[name],
    'aria-describedby': errors[name] ? `e-${name}` : undefined,
    onChange: (e: React.ChangeEvent<HTMLInputElement>) => {
      setForm({ ...form, [name]: e.target.value });
      setErrors({ ...errors, [name]: undefined, all: undefined });
    },
  });
  const check = () => {
    const found: typeof errors = {};
    if (!form.username.trim()) found.username = 'Enter your username.';
    else if (register && form.username.trim().length > 50)
      found.username = 'Use 50 characters or fewer.';
    if (!form.password) found.password = 'Enter your password.';
    if (register && form.password) {
      if (form.password.length < 8) found.password = 'Use at least 8 characters.';
      else if (new TextEncoder().encode(form.password).length > 72)
        found.password = 'That password is too long. Keep it under 72 characters.';
      if (form.confirm !== form.password) found.confirm = 'The two passwords are not the same.';
    }
    return found;
  };
  const send = async (e: FormEvent) => {
    e.preventDefault();
    if (busy) return;
    const found = check();
    setErrors(found);
    const first = Object.keys(found)[0];
    if (first) {
      page.current?.querySelector<HTMLInputElement>(`#s-${first}`)?.focus();
      return;
    }
    setBusy(true);
    const username = form.username.trim();
    let created = false;
    try {
      if (register) {
        await api.register(username, form.password, form.confirm);
        created = true;
      }
      setEntered(true);
      await signIn(username, form.password);
    } catch (error) {
      setEntered(false);
      if (created) {
        // The account exists, only signing in failed.
        say('Your account is ready. Sign in to continue.');
        navigate('/login', { replace: true, state });
        return;
      }
      if (error instanceof ApiError && error.kind === 'unauthorized')
        setErrors({ all: 'That username and password do not match.' });
      else if (register && error instanceof ApiError && /already exists/i.test(error.message))
        setErrors({ username: 'That username is taken. Try another one.' });
      else setErrors({ all: messageOf(error) });
      setForm((f) => ({ ...f, password: '', confirm: '' }));
    } finally {
      setBusy(false);
    }
  };
  const error = (name: keyof typeof form) =>
    errors[name] && (
      <small className="err" id={`e-${name}`}>
        {errors[name]}
      </small>
    );
  return (
    <main className="duo">
      <Pic
        src={register ? '/images/scenes/plant.webp' : '/images/scenes/leaf.webp'}
        alt={
          register
            ? 'A hanging plant and its shadow in a patch of sun'
            : 'A plant against a warm wall in evening light'
        }
        position={register ? '72% 50%' : '20% 50%'}
        eager
      />
      <form ref={page} onSubmit={(e) => void send(e)} noValidate>
        <h1>{register ? 'Create an account' : 'Welcome back'}</h1>
        <p className="pt">
          {expired && !register
            ? 'Your session has ended. Sign in again to pick up where you left off.'
            : (state.note ??
              (state.add
                ? `Sign in and we will put ${state.add.name} in your basket.`
                : register
                  ? 'Keep a basket, a delivery address and a chef who knows your kitchen.'
                  : 'Sign in to pick up where you left off.'))}
        </p>
        <label>
          Username
          <input
            type="text"
            autoComplete="username"
            autoCapitalize="none"
            spellCheck={false}
            {...field('username')}
          />
          {error('username')}
        </label>
        <label>
          Password
          <input
            type="password"
            autoComplete={register ? 'new-password' : 'current-password'}
            {...field('password')}
          />
          {error('password')}
        </label>
        {register && (
          <label>
            Password again
            <input type="password" autoComplete="new-password" {...field('confirm')} />
            {error('confirm')}
          </label>
        )}
        {errors.all && (
          <p className="err" role="alert">
            {errors.all}
          </p>
        )}
        <button className="btn full" disabled={busy}>
          {busy ? 'One moment' : register ? 'Create account' : 'Sign in'}
        </button>
        <p>
          {register ? 'Already have one? ' : 'New here? '}
          <Go to={register ? '/login' : '/register'} state={state} className="ul">
            {register ? 'Sign in' : 'Create an account'}
          </Go>
        </p>
      </form>
    </main>
  );
}
