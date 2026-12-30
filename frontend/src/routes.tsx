import { lazy } from 'react';
import type { ComponentType } from 'react';
import type { RouteObject } from 'react-router';
import { Layout } from './components/Layout';
import { RequireAuth } from './components/RequireAuth';
import { Crash } from './pages/Crash';
import Home from './pages/Home';
import NotFound from './pages/NotFound';

const named = <M, K extends keyof M>(load: () => Promise<M>, name: K) =>
  lazy(async () => ({ default: (await load())[name] as ComponentType }));

const Shop = lazy(() => import('./pages/Shop'));
const Product = lazy(() => import('./pages/Product'));
const Atlas = lazy(() => import('./pages/Atlas'));
const Coffee = lazy(() => import('./pages/Coffee'));
const Recipes = lazy(() => import('./pages/Recipes'));
const Recipe = lazy(() => import('./pages/Recipe'));
const Studio = lazy(() => import('./pages/Studio'));
const StudioIndex = named(() => import('./pages/Studio'), 'StudioIndex');
const Cook = lazy(() => import('./pages/Cook'));
const Chef = lazy(() => import('./pages/Chef'));
const Sign = lazy(() => import('./pages/Sign'));
const Account = lazy(() => import('./pages/Account'));
const Checkout = lazy(() => import('./pages/Checkout'));
const ReceiptPage = named(() => import('./pages/Order'), 'ReceiptPage');
const OrderPage = named(() => import('./pages/Order'), 'OrderPage');
const Credits = lazy(() => import('./pages/Credits'));

export const routes: RouteObject[] = [
  {
    element: <Layout />,
    errorElement: <Crash />,
    children: [
      { path: '/', element: <Home /> },
      { path: '/shop/:department?', element: <Shop /> },
      { path: '/pantry/:country', element: <Shop /> },
      { path: '/products/:id', element: <Product /> },
      { path: '/atlas/et/coffee', element: <Coffee /> },
      { path: '/atlas/:country?/:page?', element: <Atlas /> },
      { path: '/recipes', element: <Recipes /> },
      { path: '/recipes/:recipe', element: <Recipe /> },
      { path: '/studio', element: <StudioIndex /> },
      { path: '/studio/:recipe', element: <Studio /> },
      { path: '/studio/:recipe/cook', element: <Cook /> },
      { path: '/chef', element: <Chef /> },
      { path: '/login', element: <Sign key="in" /> },
      { path: '/register', element: <Sign key="up" register /> },
      { path: '/credits', element: <Credits /> },
      {
        element: <RequireAuth />,
        children: [
          { path: '/account', element: <Account /> },
          { path: '/checkout', element: <Checkout /> },
          { path: '/orders/:order', element: <OrderPage /> },
          { path: '/orders/:order/receipt', element: <ReceiptPage /> },
        ],
      },
      { path: '*', element: <NotFound /> },
    ],
  },
];
