import { useEffect, useRef } from 'react';
import type { ReactNode } from 'react';
import { Link } from 'react-router';
import type { LinkProps } from 'react-router';
import { ApiError, messageOf } from '../api/client';
import { scene } from '../content/photos';

const PATHS = {
  search: 'M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14zM16 16l5 5',
  user: 'M12 4a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM4 21c.6-4.4 3.8-6.5 8-6.5s7.4 2.1 8 6.5',
  bag: 'M4 8.5h16l-1.3 12H5.3zM8.5 8.5V7a3.5 3.5 0 0 1 7 0v1.5',
  x: 'M5 5l14 14M19 5L5 19',
  right: 'M4 12h16m-6-6 6 6-6 6',
  left: 'M20 12H4m6-6-6 6 6 6',
  heart: 'M12 20C5 15 3 11.5 3 8.5A4.5 4.5 0 0 1 12 7a4.5 4.5 0 0 1 9 1.5c0 3-2 6.5-9 11.5z',
  menu: 'M3 8h18M3 16h18',
  play: 'M8 5l11 7-11 7z',
  pause: 'M8 5v14M16 5v14',
};
export const Icon = ({ name, on }: { name: keyof typeof PATHS; on?: boolean }) => (
  <svg className={on ? 'ic on' : 'ic'} viewBox="0 0 24 24" aria-hidden="true">
    <path d={PATHS[name]} />
  </svg>
);

/** A link that uses the browser's own page transition where there is one. */
export const Go = (props: LinkProps) => <Link viewTransition {...props} />;

interface StepperProps {
  value: number;
  onChange: (value: number) => void;
  min?: number;
  max?: number;
  label: string;
  disabled?: boolean;
}
export const Stepper = ({ value, onChange, min = 1, max = 100, label, disabled }: StepperProps) => (
  <span className="step">
    <button
      type="button"
      onClick={() => onChange(value - 1)}
      disabled={disabled || value <= min}
      aria-label={`One less, ${label}`}
    >
      −
    </button>
    <b aria-live="polite">{value}</b>
    <button
      type="button"
      onClick={() => onChange(value + 1)}
      disabled={disabled || value >= max}
      aria-label={`One more, ${label}`}
    >
      +
    </button>
  </span>
);

interface PicProps {
  src: string;
  alt?: string;
  position?: string;
  eager?: boolean;
  className?: string;
  srcSet?: string;
  sizes?: string;
}
/** A photograph that opens like a blind the first time it comes into view. */
export const Pic = ({
  src,
  alt = '',
  position,
  eager,
  className = '',
  srcSet,
  sizes,
}: PicProps) => (
  <span className={`pic rv ${className}`}>
    <img
      src={src}
      srcSet={srcSet}
      sizes={sizes}
      alt={alt}
      loading={eager ? 'eager' : 'lazy'}
      decoding="async"
      style={{ objectPosition: position }}
    />
  </span>
);

/** A photograph behind a section. */
export const Ground = ({
  name,
  position,
  small = true,
}: {
  name: string;
  position?: string;
  small?: boolean;
}) => (
  <div className="ground" aria-hidden="true">
    <img
      src={scene(name)}
      srcSet={small ? `${scene(`${name}-s`)} 1000w, ${scene(name)} 2200w` : undefined}
      sizes={small ? '100vw' : undefined}
      alt=""
      loading="lazy"
      decoding="async"
      style={{ objectPosition: position }}
    />
  </div>
);

export const Head = ({ title, to, more }: { title: string; to?: string; more?: string }) => (
  <header className="head">
    <h2>{title}</h2>
    {to && (
      <Go to={to} className="more">
        {more}
        <Icon name="right" />
      </Go>
    )}
  </header>
);

export const Banner = ({
  image,
  position,
  light,
  children,
}: {
  image: string;
  position?: string;
  light?: boolean;
  children: ReactNode;
}) => (
  <header className={light ? 'ban sun' : 'ban'}>
    <img src={scene(image)} alt="" style={{ objectPosition: position }} />
    <div>{children}</div>
  </header>
);

export const Loading = ({ what = 'Fetching this from the store' }: { what?: string }) => (
  <p className="wait" role="status">
    <span className="dots" aria-hidden="true" />
    {what}
  </p>
);
export const GridLoading = ({ count = 10, className = 'grid' }) => (
  <div className={className} role="status" aria-label="Loading">
    {Array.from({ length: count }, (_, i) => (
      <div className="ghost" key={i} aria-hidden="true" />
    ))}
  </div>
);

/** Says what went wrong and offers the one thing that can help. */
export const Problem = ({
  error,
  retry,
  title,
}: {
  error: unknown;
  retry?: () => void;
  title?: string;
}) => {
  const kind = error instanceof ApiError ? error.kind : 'server';
  const heading =
    title ??
    { network: 'The store is not answering', notFound: 'That is not on our shelves' }[
      kind as string
    ] ??
    'This did not load';
  return (
    <div className="none" role="alert">
      <h2>{heading}</h2>
      <p>{messageOf(error)}</p>
      {retry && kind !== 'notFound' && (
        <p>
          <button type="button" className="btn" onClick={retry}>
            Try again
          </button>
        </p>
      )}
      {kind === 'notFound' && (
        <p>
          <Go to="/shop" className="btn">
            Shop groceries
          </Go>
        </p>
      )}
    </div>
  );
};

/** A native dialog: it traps focus, closes on Escape and gives focus back. */
export const Dialog = ({
  open,
  close,
  label,
  className,
  children,
}: {
  open: boolean;
  close: () => void;
  label: string;
  className: string;
  children: ReactNode;
}) => {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const dialog = ref.current;
    if (!dialog) return;
    if (open && !dialog.open) dialog.showModal();
    if (!open && dialog.open) dialog.close();
  }, [open]);
  return (
    <dialog
      ref={ref}
      className={className}
      aria-label={label}
      onClose={close}
      onClick={(e) => e.target === ref.current && close()}
    >
      {open && children}
    </dialog>
  );
};

export const useTitle = (title?: string) => {
  useEffect(() => {
    document.title = title ? `${title}, HAERIN` : 'HAERIN';
  }, [title]);
};
