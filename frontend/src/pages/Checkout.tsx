import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { api } from '../api';
import { ApiError, messageOf } from '../api/client';
import { ProductImage } from '../components/product';
import {
  ProfileFieldsets,
  checkProfile,
  sameProfile,
  toFields,
  trimmed,
} from '../components/ProfileForm';
import type { ProfileErrors } from '../components/ProfileForm';
import { Go, Loading, Problem, useTitle } from '../components/ui';
import { orderKey } from '../hooks/useOrders';
import { clearCache, remember, useQuery } from '../hooks/useQuery';
import { money, plural, productPath } from '../lib/format';
import { useAuth } from '../state/auth';
import { useCart } from '../state/cart';
import type { Order, ProfileFields } from '../types/api';

type Doubt = 'checking' | 'gone' | 'kept' | 'unknown';

export default function Checkout() {
  useTitle('Checkout');
  const { session } = useAuth();
  const { cart, lines, count, error: cartError, refresh, busy } = useCart();
  const navigate = useNavigate();
  const profile = useQuery(session ? 'profile' : null, api.profile, { cached: false });
  const [fields, setFields] = useState<ProfileFields | null>(null);
  const [errors, setErrors] = useState<ProfileErrors>({});
  const [placing, setPlacing] = useState(false);
  const [problem, setProblem] = useState('');
  const [doubt, setDoubt] = useState<Doubt | null>(null);
  const once = useRef(false);
  const saved = useRef<ProfileFields | null>(null);
  /** The newest order before this one, 0 for none, to recognise a new one. */
  const known = useRef<number | null>(null);

  useEffect(() => {
    if (!profile.data) return;
    saved.current = toFields(profile.data);
    setFields((now) => now ?? saved.current);
  }, [profile.data]);

  const open = (order: Order) => {
    if (!session) return;
    remember(orderKey(session.userId, order.orderId), order);
    clearCache('product');
    navigate(`/orders/${order.orderId}/receipt`, { replace: true });
    void refresh();
  };

  /** After an unclear answer, the store's own records show what happened. */
  const settle = async () => {
    setDoubt('checking');
    const before = known.current;
    try {
      const latest = (await api.orders(0, 1)).orders[0];
      if (before !== null && latest && latest.orderId !== before) return open(latest);
    } catch {
      /* the basket below can still tell */
    }
    const now = await refresh();
    setDoubt(!now ? 'unknown' : Object.keys(now.items).length ? 'kept' : 'gone');
  };

  const placeOrder = async (e: FormEvent) => {
    e.preventDefault();
    if (!fields || !session || once.current || busy) return;
    const found = checkProfile(fields, true);
    setErrors(found);
    const first = Object.keys(found)[0];
    if (first) {
      document.getElementById(`c-${first}`)?.focus();
      return;
    }
    once.current = true;
    setPlacing(true);
    setProblem('');
    setDoubt(null);
    let sent = false;
    try {
      const next = trimmed(fields);
      if (!saved.current || !sameProfile(next, saved.current)) {
        await api.saveProfile(next);
        saved.current = next;
      }
      known.current = await api.orders(0, 1).then(
        ({ orders }) => orders[0]?.orderId ?? 0,
        () => null,
      );
      // Sent exactly once for each press, and never repeated by itself.
      sent = true;
      open(await api.checkout());
    } catch (error) {
      if (error instanceof ApiError && error.kind === 'unauthorized') return;
      const unclear =
        sent && (!(error instanceof ApiError) || error.outcomeUnknown || error.kind === 'invalid');
      if (unclear) await settle();
      else {
        setProblem(
          sent && error instanceof ApiError && error.kind === 'conflict'
            ? `${messageOf(error)}. The order was not placed. Change the basket and try again.`.replace(
                '..',
                '.',
              )
            : messageOf(error),
        );
        if (sent) {
          clearCache('product');
          await refresh();
        }
      }
    } finally {
      once.current = false;
      setPlacing(false);
    }
  };

  if (doubt === 'gone')
    return (
      <main className="none big" role="alert">
        <h1>Your order most likely went through</h1>
        <p>
          The store emptied your basket, which it only does when it takes an order, but its answer
          never reached us. Please do not order again. Look for it in your order history first.
        </p>
        <p>
          <Go to="/account" className="btn">
            Your orders
          </Go>
        </p>
      </main>
    );
  if (profile.error || (cartError && !cart))
    return (
      <main className="chk">
        <Problem
          error={profile.error ?? cartError}
          retry={() => {
            if (profile.error) profile.reload();
            if (cartError) void refresh();
          }}
        />
      </main>
    );
  if (!cart || !fields)
    return (
      <main className="none big">
        <Loading what="Fetching your basket and address" />
      </main>
    );
  if (!lines.length)
    return (
      <main className="chk">
        <div className="none">
          <h1>Your basket is empty</h1>
          <p>
            <Go to="/shop" className="btn">
              Shop groceries
            </Go>
          </p>
        </div>
      </main>
    );
  const short = lines.filter((l) => l.quantity > l.product.stock);
  return (
    <main className="chk">
      <form onSubmit={(e) => void placeOrder(e)} noValidate>
        <h1>Checkout</h1>
        <fieldset disabled={placing}>
          <legend>Where it goes</legend>
          <ProfileFieldsets
            prefix="c"
            value={fields}
            errors={errors}
            onChange={(next, key) => {
              setFields(next);
              setErrors({ ...errors, [key]: undefined });
            }}
          />
          <p className="fine">Changes here are saved to your profile.</p>
        </fieldset>
        <fieldset>
          <legend>Payment</legend>
          <p>
            The store does not take payment online yet. Placing the order reserves your groceries
            and nothing is charged here.
          </p>
        </fieldset>
        {short.length > 0 && (
          <p className="err" role="alert">
            {short
              .map((l) =>
                l.product.stock
                  ? `Only ${l.product.stock} of ${l.product.name} left.`
                  : `${l.product.name} has sold out.`,
              )
              .join(' ')}{' '}
            Change the basket before you order.
          </p>
        )}
        {problem && (
          <p className="err" role="alert">
            {problem}
          </p>
        )}
        {doubt === 'checking' && <Loading what="Checking whether your order went through" />}
        {doubt === 'kept' && (
          <p className="err" role="alert">
            The store did not answer, and your basket is still full, so the order does not seem to
            have been placed. Wait a moment, then press the button again if you want to retry.
          </p>
        )}
        {doubt === 'unknown' && (
          <p className="err" role="alert">
            We cannot reach the store to see whether your order was placed. Please do not order
            again until this has been checked.{' '}
            <button type="button" className="ul" onClick={() => void settle()}>
              Check now
            </button>
          </p>
        )}
        <button
          className="btn full"
          disabled={placing || busy || doubt === 'checking' || doubt === 'unknown'}
        >
          {placing ? 'Placing your order' : 'Place order'}
        </button>
      </form>
      <aside>
        <h2>{plural(count, 'item')}</h2>
        <ul>
          {lines.map(({ product, quantity, lineTotal }) => (
            <li className="row" key={product.productId}>
              <Go to={productPath(product)} tabIndex={-1} aria-hidden="true">
                <ProductImage
                  imageUrl={product.imageUrl}
                  name={product.name}
                  size="thumb"
                  decorative
                />
              </Go>
              <div>
                <Go to={productPath(product)}>{product.name}</Go>
                <small>
                  {quantity} × {money(product.price)}
                </small>
              </div>
              <span className="st">{money(lineTotal)}</span>
            </li>
          ))}
        </ul>
        <p className="tt">
          <span>Basket total</span>
          <b>{money(cart.total)}</b>
        </p>
        <p className="fine">The store confirms shipping and the final total on your receipt.</p>
      </aside>
    </main>
  );
}
