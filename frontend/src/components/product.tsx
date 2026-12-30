import { useRef } from 'react';
import { useLocation, useNavigate } from 'react-router';
import { ApiError, messageOf } from '../api/client';
import { photo, photoKey, smallPhoto } from '../content/photos';
import { money, productPath } from '../lib/format';
import { useAuth } from '../state/auth';
import { useCart } from '../state/cart';
import { useUi } from '../state/ui';
import type { Product } from '../types/api';
import { Go, Stepper } from './ui';

/** The product's own photograph, or a plain card that says there is none yet. */
export const ProductImage = ({
  imageUrl,
  name,
  size = 'small',
  eager,
  decorative,
  sizes = '(max-width:760px) 45vw, (max-width:1100px) 30vw, 240px',
  className,
}: {
  imageUrl: string | null | undefined;
  name: string;
  size?: 'small' | 'large' | 'thumb';
  eager?: boolean;
  /** The name is already written beside it. */
  decorative?: boolean;
  sizes?: string;
  className?: string;
}) => {
  const key = photoKey(imageUrl);
  if (!key)
    return (
      <span
        className={`noimg ${size} ${className ?? ''}`}
        role={decorative ? undefined : 'img'}
        aria-label={decorative ? undefined : `${name}. Photograph to come`}
        aria-hidden={decorative || undefined}
      >
        <b>{size === 'thumb' ? name.charAt(0) : name}</b>
        {size !== 'thumb' && <small>Photograph to come</small>}
      </span>
    );
  return (
    <img
      className={className}
      src={size === 'large' ? photo(key) : smallPhoto(key)}
      srcSet={size === 'small' ? `${smallPhoto(key)} 440w, ${photo(key)} 800w` : undefined}
      sizes={size === 'small' ? sizes : undefined}
      alt={decorative ? '' : name}
      loading={eager ? 'eager' : 'lazy'}
      decoding="async"
    />
  );
};

/** Adding needs an account, because the store keeps the basket. */
export function useBuy() {
  const { session } = useAuth();
  const { add } = useCart();
  const { say } = useUi();
  const navigate = useNavigate();
  const { pathname, search } = useLocation();
  return async (product: Pick<Product, 'productId' | 'name' | 'imageUrl'>, quantity = 1) => {
    if (!session) {
      navigate('/login', {
        state: {
          from: pathname + search,
          add: { productId: product.productId, name: product.name, quantity },
        },
      });
      return false;
    }
    try {
      await add(product.productId, quantity);
      const key = photoKey(product.imageUrl);
      say(`${product.name} added`, { image: key ? smallPhoto(key) : undefined, basket: true });
      return true;
    } catch (error) {
      if (!(error instanceof ApiError && error.kind === 'unauthorized'))
        say(
          error instanceof ApiError && error.kind === 'conflict'
            ? `There is not enough ${product.name} in stock for that.`
            : messageOf(error),
        );
      return false;
    }
  };
}

export const Quantity = ({ product }: { product: Product }) => {
  const { quantityOf, setQuantity, remove, busy } = useCart();
  const { say } = useUi();
  return (
    <Stepper
      label={product.name}
      value={quantityOf(product.productId)}
      max={product.stock}
      disabled={busy}
      min={0}
      onChange={(n) =>
        (n < 1 ? remove(product.productId) : setQuantity(product.productId, n)).catch(
          (e: unknown) => say(messageOf(e)),
        )
      }
    />
  );
};

export const Buy = ({ product, word = 'Add' }: { product: Product; word?: string }) => {
  const { quantityOf, busy } = useCart();
  const buy = useBuy();
  if (quantityOf(product.productId)) return <Quantity product={product} />;
  if (product.stock < 1) return <span className="off">Sold out</span>;
  return (
    <button
      type="button"
      className="add"
      disabled={busy}
      onClick={() => void buy(product)}
      aria-label={`Add ${product.name}`}
    >
      {word}
    </button>
  );
};

export const Card = ({ product, eager }: { product: Product; eager?: boolean }) => {
  const frame = useRef<HTMLSpanElement>(null);
  // The pressed photograph grows into the product page.
  const lift = () => {
    document
      .querySelectorAll<HTMLElement>('.ph .main')
      .forEach((e) => (e.style.viewTransitionName = 'none'));
    if (frame.current) frame.current.style.viewTransitionName = 'shot';
  };
  return (
    <article className="card">
      <Go className="cp" to={productPath(product)} onClick={lift} tabIndex={-1} aria-hidden="true">
        <span className="pic rv" ref={frame}>
          <ProductImage imageUrl={product.imageUrl} name={product.name} eager={eager} decorative />
        </span>
      </Go>
      <div className="ct">
        <div>
          <h3>
            <Go to={productPath(product)} onClick={lift}>
              {product.name}
            </Go>
          </h3>
          <p>{money(product.price)}</p>
        </div>
        <Buy product={product} />
      </div>
      {product.stock > 0 && product.stock < 6 && (
        <small className="low">Only {product.stock} left</small>
      )}
    </article>
  );
};

export const Row = ({ product }: { product: Product }) => (
  <li className="row">
    <Go to={productPath(product)} tabIndex={-1} aria-hidden="true">
      <ProductImage imageUrl={product.imageUrl} name={product.name} size="thumb" decorative />
    </Go>
    <div>
      <Go to={productPath(product)}>{product.name}</Go>
      <small>{money(product.price)}</small>
    </div>
    <Buy product={product} />
  </li>
);
