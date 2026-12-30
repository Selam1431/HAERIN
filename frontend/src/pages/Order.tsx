import { useState } from 'react';
import type { ReactNode } from 'react';
import { useParams } from 'react-router';
import { ApiError } from '../api/client';
import { PRESENT_NAMES, Paper, sums } from '../components/Paper';
import { ProductImage } from '../components/product';
import { Go, Ground, Loading, Problem, useTitle } from '../components/ui';
import { useOrder } from '../hooks/useOrders';
import { useProducts } from '../hooks/useProducts';
import { idFrom, money, orderDate } from '../lib/format';
import type { Order } from '../types/api';

/** Loads the order in the address. The store answers only for its owner. */
function WithOrder({ children }: { children: (order: Order) => ReactNode }) {
  const id = idFrom(useParams().order);
  const order = useOrder(id);

  if (!id || (order.error instanceof ApiError && order.error.kind === 'notFound'))
    return (
      <main className="none big">
        <h1>We cannot find that order</h1>
        <p>It may have a different number, or belong to another account.</p>
        <p>
          <Go to="/account" className="btn">
            Your orders
          </Go>
        </p>
      </main>
    );
  if (order.error)
    return (
      <main>
        <Problem error={order.error} retry={order.reload} />
      </main>
    );
  if (!order.data)
    return (
      <main className="none big">
        <Loading what="Fetching your order" />
      </main>
    );
  return children(order.data);
}

export const ReceiptPage = () => <WithOrder>{(order) => <ReceiptView order={order} />}</WithOrder>;
export const OrderPage = () => <WithOrder>{(order) => <OrderView order={order} />}</WithOrder>;

function ReceiptView({ order }: { order: Order }) {
  useTitle('Your receipt');
  const [busy, setBusy] = useState(false);
  const [note, setNote] = useState('');
  const save = async () => {
    setBusy(true);
    setNote('');
    try {
      const { downloadReceipt } = await import('../lib/receiptPdf');
      await downloadReceipt(order);
      setNote('Your PDF is ready.');
    } catch {
      setNote('The PDF could not be made. Try again, or print the page instead.');
    }
    setBusy(false);
  };
  return (
    <main className="rec">
      <Ground name="linen" position="30% 60%" />
      <Paper order={order} />
      <aside className="slip">
        <h1>Your receipt</h1>
        <p>You can open it again at any time from your account.</p>
        <button type="button" className="btn full" disabled={busy} onClick={() => void save()}>
          {busy ? 'Making the PDF' : 'Download PDF'}
        </button>
        <button type="button" className="btn full line2" onClick={() => window.print()}>
          Print receipt
        </button>
        <p className="rmsg" role="status">
          {note}
        </p>
        <p className="acts">
          <Go to={`/orders/${order.orderId}`} className="ul">
            View order details
          </Go>
          <Go to="/shop" className="ul">
            Continue shopping
          </Go>
        </p>
      </aside>
    </main>
  );
}

function OrderView({ order }: { order: Order }) {
  const products = useProducts();

  useTitle(`Order ${order.orderId}`);
  return (
    <main className="ordp">
      <header className="sh">
        <div>
          <p className="crumb">
            <Go to="/account">Your account</Go>
          </p>
          <h1>Order {order.orderId}</h1>
        </div>
        <Go to={`/orders/${order.orderId}/receipt`} className="btn">
          View receipt
        </Go>
      </header>
      <p className="pt">
        Placed {orderDate(order)}. Prices are those you paid.
        {!order.productNamesRecorded && ` ${PRESENT_NAMES}`}
      </p>
      <div className="op">
        <ul>
          {order.items.map((l) => (
            <li key={l.productId}>
              <Go to={`/products/${l.productId}`} tabIndex={-1} aria-hidden="true">
                <ProductImage
                  imageUrl={products.data?.find((p) => p.productId === l.productId)?.imageUrl}
                  name={l.productName}
                  size="thumb"
                  decorative
                />
              </Go>
              <div>
                <Go to={`/products/${l.productId}`}>{l.productName}</Go>
                <small>{money(l.salesPrice)} each</small>
              </div>
              <span>{l.quantity}</span>
              <b>{money(l.lineTotal)}</b>
            </li>
          ))}
        </ul>
        <aside className="slip">
          <h2>Summary</h2>
          {sums(order).map(([name, value]) => (
            <p className="tt" key={name}>
              <span>{name}</span>
              <span>{value}</span>
            </p>
          ))}
          <p className="tt">
            <span>Total</span>
            <b>{money(order.total)}</b>
          </p>
          <h2>Delivery</h2>
          <p>
            {order.customerName && (
              <>
                {order.customerName}
                <br />
              </>
            )}
            {order.address}
            <br />
            {order.city}, {order.state} {order.zip}
          </p>
        </aside>
      </div>
    </main>
  );
}
