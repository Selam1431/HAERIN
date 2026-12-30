import { Suspense, useEffect, useRef, useState } from 'react';
import { Outlet, ScrollRestoration, useLocation } from 'react-router';
import { DEPARTMENTS } from '../content/departments';
import { plural } from '../lib/format';
import { useAuth } from '../state/auth';
import { useCart } from '../state/cart';
import { useUi } from '../state/ui';
import { Basket } from './Basket';
import { Search } from './Search';
import { Dialog, Go, Icon, Loading, Pic } from './ui';

export const NAV: [to: string, name: string][] = [
  ['/shop', 'Shop'],
  ['/recipes', 'Recipes'],
  ['/atlas', 'Culinary Atlas'],
  ['/studio', 'Cooking Studio'],
  ['/chef', 'Personal Chef'],
];
const SECTION: Record<string, string> = { products: '/shop', pantry: '/shop' };

export function Layout() {
  const { pathname } = useLocation();
  const { session, expired } = useAuth();
  const { count } = useCart();
  const { drawer, open, toast, hush, say } = useUi();
  const [scrolled, setScrolled] = useState(false);
  const main = useRef<HTMLDivElement>(null);
  const first = pathname.split('/')[1] ?? '';
  const section = SECTION[first] ?? `/${first}`;
  const home = pathname === '/';

  useEffect(() => {
    const read = () => setScrolled(window.scrollY > 40);
    read();
    window.addEventListener('scroll', read, { passive: true });
    return () => window.removeEventListener('scroll', read);
  }, []);
  useEffect(() => open(''), [pathname, open]);
  useEffect(() => {
    if (expired) say('Your session has ended. Sign in again to continue.');
  }, [expired, say]);

  // Pictures open once, as they arrive on screen.
  useEffect(() => {
    const root = main.current;
    if (!root || !('IntersectionObserver' in window)) return;
    const seen = new IntersectionObserver(
      (entries) =>
        entries.forEach((e) => {
          if (!e.isIntersecting) return;
          e.target.classList.add('in');
          seen.unobserve(e.target);
        }),
      { rootMargin: '0px 0px -6% 0px' },
    );
    const scan = () => root.querySelectorAll('.rv:not(.in)').forEach((e) => seen.observe(e));
    scan();
    const added = new MutationObserver(scan);
    added.observe(root, { childList: true, subtree: true });
    return () => {
      seen.disconnect();
      added.disconnect();
    };
  }, []);

  const account = session ? '/account' : '/login';
  return (
    <div ref={main}>
      <a
        className="skip"
        href="#main"
        onClick={(e) => {
          e.preventDefault();
          const page = document.querySelector<HTMLElement>('main');
          page?.setAttribute('tabindex', '-1');
          page?.focus();
        }}
      >
        Skip to the page
      </a>
      <header className={`nav${home && !scrolled ? ' over' : ''}${scrolled ? ' sm' : ''}`}>
        <nav aria-label="Main">
          {NAV.map(([to, name]) => (
            <Go key={to} to={to} aria-current={section === to ? 'page' : undefined}>
              {name}
            </Go>
          ))}
        </nav>
        <button type="button" className="icb mb" onClick={() => open('menu')} aria-label="Menu">
          <Icon name="menu" />
        </button>
        <Go to="/" className="mark" aria-label="HAERIN, home">
          HAERIN
        </Go>
        <div className="tools2">
          <button type="button" className="icb" onClick={() => open('search')} aria-label="Search">
            <Icon name="search" />
          </button>
          <Go
            to={account}
            className={session ? 'icb ac who' : 'icb ac'}
            aria-label={session ? `Your account, ${session.username}` : 'Sign in'}
          >
            <Icon name="user" />
          </Go>
          <button
            type="button"
            className="icb bg"
            onClick={() => open('basket')}
            aria-label={`Basket, ${plural(count, 'item')}`}
          >
            <Icon name="bag" />
            {count > 0 && <b key={count}>{count}</b>}
          </button>
        </div>
      </header>

      <Suspense
        fallback={
          <main className="none big">
            <Loading what="Opening the page" />
          </main>
        }
      >
        <Outlet />
      </Suspense>

      <footer className="foot">
        <Pic src="/images/scenes/soft.webp" position="30% 70%" />
        <div>
          <Go to="/" className="big" aria-label="HAERIN, home">
            HAERIN
          </Go>
          <nav aria-label="Departments">
            {DEPARTMENTS.map((d) => (
              <Go key={d.slug} to={`/shop/${d.slug}`}>
                {d.name}
              </Go>
            ))}
          </nav>
          <nav aria-label="More">
            {NAV.slice(1).map(([to, name]) => (
              <Go key={to} to={to}>
                {name}
              </Go>
            ))}
            <Go to={account}>{session ? 'Your account' : 'Sign in'}</Go>
            <Go to="/credits">Photograph credits</Go>
          </nav>
        </div>
      </footer>

      <Dialog
        open={drawer === 'basket'}
        close={() => drawer === 'basket' && open('')}
        label="Your basket"
        className="dr"
      >
        <Basket />
      </Dialog>
      <Dialog
        open={drawer === 'search'}
        close={() => drawer === 'search' && open('')}
        label="Search"
        className="ds"
      >
        <Search />
      </Dialog>
      <Dialog
        open={drawer === 'menu'}
        close={() => drawer === 'menu' && open('')}
        label="Menu"
        className="dm"
      >
        <div className="mn">
          <header>
            <span className="mark">HAERIN</span>
            <button type="button" className="icb" onClick={() => open('')} aria-label="Close">
              <Icon name="x" />
            </button>
          </header>
          <nav aria-label="Main menu">
            {NAV.map(([to, name]) => (
              <Go key={to} to={to} onClick={() => open('')}>
                {name}
              </Go>
            ))}
          </nav>
          <nav className="sm" aria-label="Departments and account">
            {DEPARTMENTS.map((d) => (
              <Go key={d.slug} to={`/shop/${d.slug}`} onClick={() => open('')}>
                {d.name}
              </Go>
            ))}
            <Go to={account} onClick={() => open('')}>
              {session ? 'Your account' : 'Sign in'}
            </Go>
          </nav>
        </div>
      </Dialog>

      <div className="toasts" role="status">
        {toast && (
          <div className="toast" key={toast.id}>
            {toast.image && <img src={toast.image} alt="" />}
            <span>{toast.text}</span>
            {toast.basket && (
              <button
                type="button"
                className="ul"
                onClick={() => {
                  hush();
                  open('basket');
                }}
              >
                View basket
              </button>
            )}
          </div>
        )}
      </div>
      <ScrollRestoration
        getKey={({ pathname: path, key }) =>
          // A freshly opened page always has the key "default", whatever its address.
          path.startsWith('/atlas') ? 'atlas' : key === 'default' ? path : key
        }
      />
    </div>
  );
}
