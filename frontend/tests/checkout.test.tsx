import { screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { calls, heading, server, signedIn, visit } from './helpers';

const start = async () => {
  const me = signedIn();
  me.cart.set(15, 2);
  me.cart.set(3, 1);
  const page = visit('/checkout');
  return { me, ...page, button: await screen.findByRole('button', { name: 'Place order' }) };
};

describe('checkout', () => {
  it('places one order and shows the store’s own figures', async () => {
    const { user, button, at } = await start();
    await user.dblClick(button);
    await waitFor(() => expect(at()).toBe('/orders/1001/receipt'));
    expect(calls('POST /orders')).toBe(1);
    const paper = await screen.findByRole('article', { name: 'Receipt for order 1001' });
    for (const text of [
      '1001',
      'Hana Test',
      'Limes 6ct',
      '$7.98',
      '$0.00',
      'Thank you for shopping with HAERIN.',
    ])
      expect(
        within(paper).getAllByText(new RegExp(text.replace(/[$.]/g, '\\$&'))).length,
      ).toBeGreaterThan(0);
    expect(within(paper).getAllByText('$15.97')).toHaveLength(2);
    expect(within(paper).queryByText(/tax/i)).toBeNull();
    expect(within(paper).queryByText(/demonstration/i)).toBeNull();
    expect(screen.getByRole('button', { name: 'Basket, 0 items' })).toBeInTheDocument();
    for (const name of ['Download PDF', 'Print receipt'])
      expect(screen.getByRole('button', { name })).toBeEnabled();
    await user.click(screen.getByRole('link', { name: 'View order details' }));
    expect(await heading('Order 1001')).toBeInTheDocument();
  });
  it('saves a changed address first, and asks for a missing one', async () => {
    const { me, user, button } = await start();
    const street = screen.getByLabelText('Street and number');
    await user.clear(street);
    await user.click(button);
    expect(screen.getByText('Add a street and number.')).toBeInTheDocument();
    expect(calls('POST /orders')).toBe(0);
    await user.type(street, '2 New Road');
    await user.click(button);
    await screen.findByRole('article');
    expect(me.profile.address).toBe('2 New Road');
  });
  it('places nothing when stock ran out', async () => {
    const { user, button } = await start();
    server.products[2].stock = 0;
    await user.click(button);
    expect(
      await screen.findByText(/Insufficient stock for Ground Beef 500g. The order was not placed/),
    ).toBeInTheDocument();
    expect(server.orders).toHaveLength(0);
  });
  it('finds the order again when the answer was lost', async () => {
    const { user, button, at } = await start();
    server.state.fail['POST /orders'] = { drop: true, after: true };
    await user.click(button);
    await waitFor(() => expect(at()).toBe('/orders/1001/receipt'));
    expect(calls('POST /orders')).toBe(1);
    expect(server.orders).toHaveLength(1);
  });
  it('warns against ordering twice when even the orders cannot be read', async () => {
    const { user, button } = await start();
    server.state.fail['POST /orders'] = { drop: true, after: true };
    server.state.fail['GET /orders'] = { drop: true };
    await user.click(button);
    expect(await heading('Your order most likely went through')).toBeInTheDocument();
    expect(calls('POST /orders')).toBe(1);
  });
  it('says the basket is still full when nothing was placed', async () => {
    const { user, button } = await start();
    server.state.fail['POST /orders'] = { status: 500, once: true };
    await user.click(button);
    expect(await screen.findByText(/does not seem to have been placed/)).toBeInTheDocument();
    expect(calls('POST /orders')).toBe(1);
  });
  it('blocks another try while nobody can tell', async () => {
    const { user, button, at } = await start();
    server.state.fail['POST /orders'] = { drop: true, after: true };
    server.state.fail['GET /orders'] = { drop: true };
    server.state.fail['GET /cart'] = { drop: true };
    await user.click(button);
    expect(await screen.findByText(/We cannot reach the store to see/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Place order' })).toBeDisabled();
    server.state.fail = {};
    await user.click(screen.getByRole('button', { name: 'Check now' }));
    await screen.findByRole('button', { name: /^Basket/ });
    expect(await screen.findByText(/most likely went through/)).toBeInTheDocument();
    expect(at()).toBe('/checkout');
  });
  it('has nothing to do with an empty basket or an unknown order', async () => {
    signedIn();
    visit('/checkout');
    expect(await heading('Your basket is empty')).toBeInTheDocument();
    visit('/orders/77/receipt');
    expect(await heading('We cannot find that order')).toBeInTheDocument();
  });
});

describe('order history', () => {
  const past = async () => {
    const me = signedIn();
    const token = `Bearer ${server.token('tester')}`;
    me.cart.set(15, 2);
    server.handle('POST', '/orders', token, undefined);
    me.cart.set(3, 1);
    server.handle('POST', '/orders', token, undefined);
    return me;
  };
  it('lists past orders and reopens one as it was at checkout', async () => {
    const me = await past();
    server.products[14].price = 99;
    server.products[14].name = 'Renamed Limes';
    me.profile.firstName = 'Someone';
    me.profile.address = '9 Moved Away';
    const { user, at } = visit('/account');
    const links = await screen.findAllByRole('link', { name: 'View this order' });
    expect(links.map((l) => l.getAttribute('href'))).toEqual(['/orders/1002', '/orders/1001']);
    await user.click(screen.getByRole('link', { name: 'Open receipt 1001' }));
    await waitFor(() => expect(at()).toBe('/orders/1001/receipt'));
    const paper = await screen.findByRole('article', { name: 'Receipt for order 1001' });
    expect(within(paper).getByText('$3.99')).toBeInTheDocument();
    expect(within(paper).getAllByText('$7.98')).toHaveLength(3);
    expect(paper).toHaveTextContent('1 Test Street');
    expect(paper).toHaveTextContent('Limes 6ct');
    expect(paper).toHaveTextContent('Hana Test');
    expect(paper).not.toHaveTextContent('Renamed');
    expect(paper).not.toHaveTextContent('Someone');
    expect(paper).not.toHaveTextContent('present names');
    expect(paper).not.toHaveTextContent('$99');
    expect(paper).not.toHaveTextContent('Moved Away');
    for (const name of ['Download PDF', 'Print receipt'])
      expect(screen.getByRole('button', { name })).toBeEnabled();
  });
  it('says so when an old order has no saved names', async () => {
    await past();
    Object.assign(server.orders[0].order, { customerName: null, productNamesRecorded: false });
    visit('/orders/1001/receipt');
    const paper = await screen.findByRole('article', { name: 'Receipt for order 1001' });
    expect(paper).toHaveTextContent('products are shown under their present names');
    // The account's name today is not passed off as the name of that day.
    expect(within(paper).queryByText('Customer')).toBeNull();
    expect(paper).not.toHaveTextContent('Hana');
    expect(paper).toHaveTextContent('1 Test Street');
  });
  it('fetches older orders page by page', async () => {
    const me = signedIn();
    const token = `Bearer ${server.token('tester')}`;
    const buy = () => {
      me.cart.set(1, 1);
      server.handle('POST', '/orders', token, undefined);
    };
    for (let i = 0; i < 23; i++) buy();
    const { user } = visit('/account');
    const shown = async (n: number) => {
      const text = await screen.findByText(`Showing ${n} of ${server.orders.length} orders.`);
      expect(text).toBeInTheDocument();
      const links = screen.getAllByRole('link', { name: 'View this order' });
      expect(links.map((l) => l.getAttribute('href'))).toEqual(
        Array.from({ length: n }, (_, i) => `/orders/${1000 + 23 - i}`),
      );
    };
    await shown(10);
    expect(calls('GET /orders')).toBe(1);

    // A failed page keeps what is there and can be asked for again.
    server.state.fail['GET /orders'] = { status: 500, once: true };
    await user.click(screen.getByRole('button', { name: 'Show older orders' }));
    expect(await screen.findByText(/went wrong at the store/)).toBeInTheDocument();
    expect(screen.getAllByRole('link', { name: 'View this order' })).toHaveLength(10);

    await user.click(screen.getByRole('button', { name: 'Show older orders' }));
    await shown(20);

    // Another order placed meanwhile moves one order to the next page.
    buy();
    await user.click(screen.getByRole('button', { name: 'Show older orders' }));
    await shown(23);
    expect(screen.queryByRole('button', { name: 'Show older orders' })).toBeNull();
  });
  it('never shows another customer’s order', async () => {
    await past();
    server.users.set('other', { ...server.users.get('tester'), id: 2, username: 'other' });
    server.orders[0].userId = 2;
    visit('/orders/1001');
    expect(await heading('We cannot find that order')).toBeInTheDocument();
    visit('/account');
    expect(await screen.findAllByRole('link', { name: 'View this order' })).toHaveLength(1);
  });
  it('says when there are none, and when they cannot be loaded', async () => {
    signedIn();
    visit('/account');
    expect(await screen.findByText(/Nothing yet. Your orders/)).toBeInTheDocument();
  });
  it('recovers when the list fails to load', async () => {
    await past();
    server.state.fail['GET /orders'] = { status: 500 };
    const { user } = visit('/account');
    const again = await screen.findByRole('button', { name: 'Try again' });
    server.state.fail = {};
    await user.click(again);
    expect(await screen.findByRole('link', { name: 'Open receipt 1002' })).toBeInTheDocument();
  });
});
