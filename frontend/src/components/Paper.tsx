import { useEffect, useState } from 'react';
import { money, orderDate } from '../lib/format';
import type { Order } from '../types/api';

/** For orders from before names were saved. Their old names are unknown. */
export const PRESENT_NAMES =
  'Names were not kept with this order, so products are shown under their present names.';

export const THANKS = [
  'Thank you for shopping with HAERIN.',
  'From our market to your table.',
] as const;
/** Only the lines the store sent. It sends no tax and no delivery time. */
export const sums = (order: Order): [string, string][] => [
  ['Subtotal', money(order.subtotal)],
  ...(order.discount > 0
    ? ([['Discount', `−${money(order.discount)}`]] as [string, string][])
    : []),
  ['Shipping', money(order.shippingAmount)],
];

// An olive sprig, drawn leaf by leaf along a curved stem.
const LEAVES = Array.from({ length: 13 }, (_, i) => {
  const t = (i + 1) / 14;
  const x = 10 + t * 220;
  const y = 34 - Math.sin(t * Math.PI) * 14;
  const up = i % 2 ? 1 : -1;
  const size = 0.62 + Math.sin(t * Math.PI) * 0.42;
  const turn = up * (38 - t * 14) - (t - 0.5) * -22;
  return `translate(${x.toFixed(1)} ${y.toFixed(1)}) rotate(${turn.toFixed(1)}) scale(${size.toFixed(2)})`;
});
const Sprig = () => (
  <svg
    className="sprig"
    viewBox="0 0 250 60"
    width="250"
    height="60"
    aria-hidden="true"
    fill="none"
    stroke="#56633c"
    strokeWidth=".9"
    strokeLinecap="round"
  >
    <path d="M8 35C70 13 170 13 240 33" />
    {LEAVES.map((t) => (
      <g key={t} transform={t}>
        <path d="M0 0C6-7 18-8 28 0 18 5 7 6 0 0z" fill="#7d8a5a" fillOpacity=".3" />
        <path d="M2 0C10-1.5 18-1.5 25-.3" strokeWidth=".5" />
      </g>
    ))}
    <circle cx="92" cy="30" r="3.6" fill="#56633c" fillOpacity=".55" />
    <circle cx="166" cy="29" r="3.2" fill="#56633c" fillOpacity=".55" />
  </svg>
);

const opened = new Set<number>(); // each receipt unfolds once
export function Paper({ order }: { order: Order }) {
  const customer = order.customerName;
  const [fold] = useState(() => !opened.has(order.orderId));
  useEffect(() => {
    opened.add(order.orderId);
  }, [order.orderId]);
  return (
    <article
      className={fold ? 'rcpt fold3' : 'rcpt'}
      aria-label={`Receipt for order ${order.orderId}`}
    >
      <div className="fp f1">
        <div className="fr">
          <Sprig />
          <p className="rmark">HAERIN</p>
          <dl>
            <div>
              <dt>Order number</dt>
              <dd>{order.orderId}</dd>
            </div>
            <div>
              <dt>Date</dt>
              <dd>{orderDate(order)}</dd>
            </div>
            {customer && (
              <div>
                <dt>Customer</dt>
                <dd>{customer}</dd>
              </div>
            )}
          </dl>
        </div>
      </div>
      <div className="fp f2">
        <div className="fr">
          <table>
            <thead>
              <tr>
                <th scope="col">Item</th>
                <th scope="col">Qty</th>
                <th scope="col">Price</th>
                <th scope="col">Amount</th>
              </tr>
            </thead>
            <tbody>
              {order.items.map((l) => (
                <tr key={l.productId}>
                  <td>
                    {l.productName}
                    {l.discount > 0 && <small>Less {money(l.discount)}</small>}
                  </td>
                  <td>{l.quantity}</td>
                  <td>{money(l.salesPrice)}</td>
                  <td>{money(l.lineTotal)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <div className="bk2" aria-hidden="true" />
        <div className="fp f3">
          <div className="fr">
            <dl>
              {sums(order).map(([name, value]) => (
                <div key={name}>
                  <dt>{name}</dt>
                  <dd>{value}</dd>
                </div>
              ))}
              <div className="rtot">
                <dt>Total</dt>
                <dd>{money(order.total)}</dd>
              </div>
            </dl>
            <div className="rdel">
              <h2>Delivery</h2>
              <p>
                {customer && (
                  <>
                    {customer}
                    <br />
                  </>
                )}
                {order.address}
                <br />
                {order.city}, {order.state} {order.zip}
              </p>
            </div>
            {!order.productNamesRecorded && <p className="fine">{PRESENT_NAMES}</p>}
            <p className="rbye">
              {THANKS[0]}
              <br />
              {THANKS[1]}
            </p>
            <Sprig />
          </div>
          <div className="bk2" aria-hidden="true" />
        </div>
      </div>
    </article>
  );
}
