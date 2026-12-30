import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { api } from '../api';
import { ApiError, messageOf } from '../api/client';
import {
  ProfileFieldsets,
  checkProfile,
  nameOf,
  toFields,
  trimmed,
} from '../components/ProfileForm';
import type { ProfileErrors } from '../components/ProfileForm';
import { Card } from '../components/product';
import { photoKey, smallPhoto } from '../content/photos';
import { Banner, Go, Head, Loading, Problem, useTitle } from '../components/ui';
import { ORDERS_PER_PAGE, useOrders } from '../hooks/useOrders';
import { useProducts } from '../hooks/useProducts';
import { useQuery } from '../hooks/useQuery';
import { useSaved } from '../hooks/useSaved';
import { money, orderDate, plural } from '../lib/format';
import { useAuth } from '../state/auth';
import type { Order, ProfileFields } from '../types/api';

export default function Account() {
  useTitle('Your account');
  const { session, signOut } = useAuth();
  const profile = useQuery('profile', api.profile, { cached: false });
  const [fields, setFields] = useState<ProfileFields | null>(null);
  const [errors, setErrors] = useState<ProfileErrors>({});
  const [busy, setBusy] = useState(false);
  const [note, setNote] = useState<{ text: string; bad?: boolean } | null>(null);
  const saved = useSaved();
  const products = useProducts();
  const orders = useOrders();
  const shown = orders.data;
  const pictures = (order: Order) =>
    order.items
      .flatMap((l) => {
        const product = products.data?.find((p) => p.productId === l.productId);
        const key = photoKey(product?.imageUrl);
        return key ? [{ id: l.productId, key }] : [];
      })
      .slice(0, 5);
  const kept = (products.data ?? []).filter((p) => saved.includes(p.productId));

  useEffect(() => {
    if (profile.data) setFields(toFields(profile.data));
  }, [profile.data]);

  const save = async (e: FormEvent) => {
    e.preventDefault();
    if (!fields || busy) return;
    const found = checkProfile(fields, false);
    setErrors(found);
    const first = Object.keys(found)[0];
    if (first) {
      document.getElementById(`a-${first}`)?.focus();
      return;
    }
    setBusy(true);
    setNote(null);
    try {
      setFields(toFields(await api.saveProfile(trimmed(fields))));
      setNote({ text: 'Saved.' });
    } catch (error) {
      if (!(error instanceof ApiError && error.kind === 'unauthorized'))
        setNote({ text: messageOf(error), bad: true });
    }
    setBusy(false);
  };
  const name = profile.data && nameOf(profile.data);
  return (
    <main className="acc">
      <Banner image="plant" position="70% 35%">
        <h1>{name || session?.username}</h1>
        <p>Signed in as {session?.username}</p>
        <button type="button" className="ul" onClick={signOut}>
          Sign out
        </button>
      </Banner>
      <section className="sec">
        <Head title="Your details" />
        {profile.error ? (
          <Problem error={profile.error} retry={profile.reload} />
        ) : !fields ? (
          <Loading what="Fetching your details" />
        ) : (
          <form className="prof" onSubmit={(e) => void save(e)} noValidate>
            <ProfileFieldsets
              prefix="a"
              value={fields}
              errors={errors}
              onChange={(next, key) => {
                setFields(next);
                setErrors({ ...errors, [key]: undefined });
                setNote(null);
              }}
            />
            <p className="acts">
              <button className="btn" disabled={busy}>
                {busy ? 'Saving' : 'Save changes'}
              </button>
              <span role="status" className={note?.bad ? 'err' : ''}>
                {note?.text}
              </span>
            </p>
          </form>
        )}
      </section>
      <section className="sec">
        <Head title="Order history" />
        {orders.error ? (
          <Problem error={orders.error} retry={orders.reload} />
        ) : !shown ? (
          <Loading what="Fetching your orders" />
        ) : !shown.length ? (
          <p className="pt">Nothing yet. Your orders and their receipts will be kept here.</p>
        ) : (
          <>
            <ul className="ords">
              {shown.map((order) => (
                <li key={order.orderId}>
                  <div>
                    <h3>Order {order.orderId}</h3>
                    <p>
                      {orderDate(order)}, {plural(order.items.length, 'product')},{' '}
                      {money(order.total)}
                    </p>
                    <Go to={`/orders/${order.orderId}/receipt`} className="ul">
                      Open receipt {order.orderId}
                    </Go>
                  </div>
                  <span className="ims">
                    {pictures(order).map(({ id, key }) => (
                      <img key={id} src={smallPhoto(key)} alt="" loading="lazy" />
                    ))}
                  </span>
                  <Go to={`/orders/${order.orderId}`} className="btn">
                    View this order
                  </Go>
                </li>
              ))}
            </ul>
            {orders.more > 0 && (
              <button
                type="button"
                className="ul"
                disabled={orders.loadingMore}
                onClick={() => void orders.loadMore()}
              >
                {orders.loadingMore ? 'Fetching older orders' : 'Show older orders'}
              </button>
            )}
            <p className="fine" role="status">
              {orders.moreError
                ? messageOf(orders.moreError)
                : orders.total > ORDERS_PER_PAGE &&
                  `Showing ${shown.length} of ${orders.total} orders.`}
            </p>
          </>
        )}
      </section>
      <section className="sec">
        <Head title="Saved for later" />
        {kept.length ? (
          <div className="grid">
            {kept.map((p) => (
              <Card key={p.productId} product={p} />
            ))}
          </div>
        ) : (
          <p className="pt">Press the heart on a product to keep it here, on this device.</p>
        )}
      </section>
    </main>
  );
}
