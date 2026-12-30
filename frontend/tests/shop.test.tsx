import { screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { departmentOf } from '../src/content/departments';
import { api } from '../src/api';
import { calls, heading, server, signedIn, visit } from './helpers';

const cards = () => screen.getAllByRole('article').length;

describe('front page', () => {
  it('has the approved welcome and nothing seasonal', async () => {
    visit('/');
    expect(await heading(/There’s always a place\s*at our table\./)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Explore the market' })).toHaveAttribute(
      'href',
      '/shop',
    );
    expect(await screen.findByText('Gochujang 500g')).toBeInTheDocument();
    expect(screen.queryByText(/produce bench/i)).toBeNull();
  });
  it('says so when the store is down, and recovers', async () => {
    server.state.fail['GET /products'] = { drop: true };
    const { user } = visit('/');
    const again = await screen.findAllByRole('button', { name: 'Try again' });
    expect(screen.getAllByText('The store is not answering').length).toBeGreaterThan(0);
    server.state.fail = {};
    await user.click(again[0] as HTMLElement);
    expect(await screen.findByText('Ground Beef 500g')).toBeInTheDocument();
  });
});

describe('catalogue', () => {
  it('puts all 45 products into a department', async () => {
    for (const p of await api.products()) expect(departmentOf(p), p.name).toBeDefined();
  });
  it('filters by department, kind, words, price and stock', async () => {
    server.products[1].stock = 0;
    const { user, router } = visit('/shop/meat');
    expect(await screen.findByText('4 products')).toBeInTheDocument();
    await user.click(screen.getByLabelText('In stock'));
    expect(await screen.findByText('3 products')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Clear' }));
    await user.type(screen.getByLabelText('Highest price in dollars'), '7');
    expect(await screen.findByText('2 products')).toBeInTheDocument();
    expect(router.state.location.search).toBe('?max=7');
    await user.type(screen.getByLabelText('Search groceries'), 'zebra');
    expect(await heading('Nothing matches')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'clear the filters' }));
    expect(await screen.findByText('4 products')).toBeInTheDocument();
  });
  it('asks the store to filter price and kind', async () => {
    visit('/shop/produce?kind=Fruit&min=4');
    expect(await screen.findByText('1 product')).toBeInTheDocument();
    expect(cards()).toBe(1);
  });
  it('explains a price range that is the wrong way round', async () => {
    visit('/shop?min=20&max=5');
    expect(await screen.findByText(/lowest price is above/)).toBeInTheDocument();
    expect(await screen.findByText('45 products')).toBeInTheDocument();
  });
  it('shows a plain card where there is no true photograph', async () => {
    server.products[29].imageUrl = 'not-photographed.jpg';
    visit('/products/30');
    expect(
      await screen.findByRole('img', { name: 'Toasted Sesame Oil 250ml. Photograph to come' }),
    ).toBeInTheDocument();
  });
  it('answers unknown products and pages', async () => {
    visit('/products/999');
    expect(await heading('That is not on our shelves')).toBeInTheDocument();
  });
  it('finds products and recipes from anywhere', async () => {
    const { user } = visit('/shop');
    await user.click(screen.getByRole('button', { name: 'Search' }));
    await user.type(screen.getByLabelText('Search HAERIN'), 'ramen');
    const box = screen.getByRole('dialog', { name: 'Search' });
    expect(await within(box).findByText('Ramen Noodles 400g')).toBeInTheDocument();
    expect(await within(box).findByText('Shoyu Ramen')).toBeInTheDocument();
  });
});

describe('basket', () => {
  it('asks a visitor to sign in, then adds what they wanted', async () => {
    const { user, at } = visit('/products/15');
    await user.click(await screen.findByRole('button', { name: 'Add to basket' }));
    expect(
      await screen.findByText('Sign in and we will put Limes 6ct in your basket.'),
    ).toBeInTheDocument();
    await user.type(screen.getByLabelText('Username'), 'tester');
    await user.type(screen.getByLabelText('Password'), 'test-only-pass');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    await waitFor(() => expect(at()).toBe('/products/15'));
    expect(await screen.findByRole('button', { name: 'Basket, 1 item' })).toBeInTheDocument();
  });
  it('changes quantities and shows the total the store sends', async () => {
    signedIn().cart.set(15, 2);
    const { user } = visit('/shop');
    await user.click(await screen.findByRole('button', { name: 'Basket, 2 items' }));
    const box = screen.getByRole('dialog', { name: 'Your basket' });
    await user.click(within(box).getByRole('button', { name: 'One more, Limes 6ct' }));
    expect((await within(box).findAllByText('$11.97')).length).toBe(2);
    await user.click(within(box).getByRole('button', { name: 'Clear basket' }));
    await user.click(within(box).getByRole('button', { name: 'Yes, clear it' }));
    expect(await within(box).findByText('Nothing in here yet.')).toBeInTheDocument();
  });
  it('takes one product out and leaves the rest', async () => {
    const me = signedIn();
    me.cart.set(15, 3);
    me.cart.set(3, 1);
    const { user } = visit('/shop');
    await user.click(await screen.findByRole('button', { name: 'Basket, 4 items' }));
    const box = screen.getByRole('dialog', { name: 'Your basket' });
    await user.click(within(box).getByRole('button', { name: 'Remove Limes 6ct' }));
    await waitFor(() => expect(within(box).queryByText('Limes 6ct')).toBeNull());
    expect(within(box).getByText('Ground Beef 500g')).toBeInTheDocument();
    expect(within(box).getAllByText('$7.99')).toHaveLength(2);
    // Going below one does the same.
    await user.click(within(box).getByRole('button', { name: 'One less, Ground Beef 500g' }));
    expect(await within(box).findByText('Nothing in here yet.')).toBeInTheDocument();
    expect(calls('DELETE /cart')).toBe(0);
  });
  it('is content when the product was already removed elsewhere', async () => {
    const me = signedIn();
    me.cart.set(15, 3);
    const { user } = visit('/shop');
    await user.click(await screen.findByRole('button', { name: 'Basket, 3 items' }));
    me.cart.clear();
    await user.click(screen.getByRole('button', { name: 'Remove Limes 6ct' }));
    expect(await screen.findByText('Nothing in here yet.')).toBeInTheDocument();
    expect(calls('DELETE /cart/products/15')).toBe(1);
  });
  it('adds several in one go', async () => {
    const me = signedIn();
    const { user } = visit('/products/15');
    await user.click(await screen.findByRole('button', { name: 'One more, Limes 6ct' }));
    await user.click(screen.getByRole('button', { name: 'Add to basket' }));
    await waitFor(() => expect(me.cart.get(15)).toBe(2));
  });
  it('reports a shortage and shows the true basket', async () => {
    signedIn();
    const { user } = visit('/products/15');
    const button = await screen.findByRole('button', { name: 'Add to basket' });
    server.products[14].stock = 0;
    await user.click(button);
    expect(
      await screen.findByText('There is not enough Limes 6ct in stock for that.'),
    ).toBeInTheDocument();
    expect(calls('POST /cart/products/15')).toBe(1);
  });
  it('cannot add what is sold out', async () => {
    server.products[14].stock = 0;
    visit('/products/15');
    expect(await screen.findByRole('button', { name: 'Sold out' })).toBeDisabled();
  });
});
