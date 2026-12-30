import { useState } from 'react';
import { messageOf } from '../api/client';
import { scene } from '../content/photos';
import { money, productPath } from '../lib/format';
import { useAuth } from '../state/auth';
import { useCart } from '../state/cart';
import { useUi } from '../state/ui';
import { ProductImage, Quantity } from './product';
import { Go, Icon, Loading } from './ui';

export function Basket() {
  const { session } = useAuth();
  const { cart, lines, error, refresh, remove, clear, busy } = useCart();
  const { open, say } = useUi();
  const [sure, setSure] = useState(false);
  const close = () => open('');

  const body = !session ? (
    <div className="emp">
      <img src={scene('plate')} alt="Fruit on a white plate in low light" />
      <p>Sign in and your basket is kept for you, on any device.</p>
      <Go to="/login" className="btn full" onClick={close}>
        Sign in
      </Go>
      <Go to="/register" className="ul" onClick={close}>
        Create an account
      </Go>
    </div>
  ) : !cart ? (
    <div className="emp">
      {error ? (
        <>
          <p role="alert">{messageOf(error)}</p>
          <button type="button" className="btn full" onClick={() => void refresh()}>
            Try again
          </button>
        </>
      ) : (
        <Loading what="Fetching your basket" />
      )}
    </div>
  ) : !lines.length ? (
    <div className="emp">
      <img src={scene('plate')} alt="Fruit on a white plate in low light" />
      <p>Nothing in here yet.</p>
      <Go to="/shop" className="btn full" onClick={close}>
        Shop groceries
      </Go>
    </div>
  ) : (
    <>
      <ul>
        {lines.map(({ product, quantity, lineTotal, discountPercent }) => (
          <li className="bi" key={product.productId}>
            <Go to={productPath(product)} onClick={close} tabIndex={-1} aria-hidden="true">
              <ProductImage
                imageUrl={product.imageUrl}
                name={product.name}
                size="thumb"
                decorative
              />
            </Go>
            <div>
              <h3>{product.name}</h3>
              <small>{money(product.price)} each</small>
              {quantity > product.stock && (
                <small className="low">
                  {product.stock ? `Only ${product.stock} left` : 'Now sold out'}
                </small>
              )}
              <Quantity product={product} />
            </div>
            <div className="bp">
              <b>{money(lineTotal)}</b>
              {discountPercent > 0 && <small>{discountPercent}% off</small>}
              <button
                type="button"
                className="ul"
                disabled={busy}
                aria-label={`Remove ${product.name}`}
                onClick={() => {
                  remove(product.productId).catch((e: unknown) => say(messageOf(e)));
                }}
              >
                Remove
              </button>
            </div>
          </li>
        ))}
      </ul>
      <footer>
        <p>
          <span>Total</span>
          <b>{money(cart.total)}</b>
        </p>
        <Go to="/checkout" className="btn full" onClick={close}>
          Checkout
        </Go>
        <div className="clr">
          {sure ? (
            <>
              <span>Take everything out?</span>
              <button
                type="button"
                className="ul"
                disabled={busy}
                onClick={() => {
                  setSure(false);
                  clear().catch((e: unknown) => say(messageOf(e)));
                }}
              >
                Yes, clear it
              </button>
              <button type="button" className="ul" onClick={() => setSure(false)}>
                Keep it
              </button>
            </>
          ) : (
            <button type="button" className="ul" onClick={() => setSure(true)}>
              Clear basket
            </button>
          )}
        </div>
      </footer>
    </>
  );
  return (
    <div className="bk">
      <header>
        <h2>Your basket</h2>
        <button type="button" className="icb" onClick={close} aria-label="Close">
          <Icon name="x" />
        </button>
      </header>
      {body}
    </div>
  );
}
