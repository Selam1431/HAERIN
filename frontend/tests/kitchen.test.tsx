import { act, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { calls, heading, server, signedIn, visit } from './helpers';

describe('Culinary Atlas', () => {
  it('turns through the countries the store sends', async () => {
    const { user, at } = visit('/atlas');
    await user.click(await screen.findByRole('link', { name: 'Open the journal' }));
    expect(await heading('South Korea')).toBeInTheDocument();
    expect((await screen.findAllByText('Tteokbokki')).length).toBeGreaterThan(0);
    await user.click(screen.getByRole('button', { name: 'The Korean pantry' }));
    await waitFor(() => expect(at()).toBe('/atlas/kr/pantry'));
    expect((await screen.findAllByText('Gochujang 500g')).length).toBeGreaterThan(0);
    fireEvent.keyDown(window, { key: 'ArrowRight' });
    await waitFor(() => expect(at()).toBe('/atlas/cn'));
  });
  it('knows a page that is not in the journal', async () => {
    visit('/atlas/zz');
    expect(await heading('That page is not in the journal')).toBeInTheDocument();
  });
  it('opens a country’s pantry in the shop', async () => {
    visit('/pantry/et');
    expect(await screen.findByText('Berbere Spice 100g')).toBeInTheDocument();
    expect(screen.queryByText('Gochujang 500g')).toBeNull();
  });
});

describe('recipes', () => {
  it('lets the store filter them', async () => {
    const { user } = visit('/recipes');
    expect(await screen.findByText('12 recipes')).toBeInTheDocument();
    await user.click(await screen.findByRole('button', { name: 'Ethiopia' }));
    expect(await screen.findByText('2 recipes')).toBeInTheDocument();
    await user.selectOptions(screen.getByLabelText('Hide tagged'), 'MEAT');
    expect(await screen.findByText('1 recipe')).toBeInTheDocument();
    expect(
      screen.getByText(/We cannot guarantee that any recipe is free from allergens/),
    ).toBeInTheDocument();
  });
  it('shows food safety on the recipe, and prices only per package to a visitor', async () => {
    visit('/recipes/3-kung-pao-chicken');
    expect(await screen.findByText(/74 C \/ 165 F for poultry/)).toBeInTheDocument();
    expect(
      screen.getByRole('button', { name: 'Sign in to add what you need' }),
    ).toBeInTheDocument();
    expect(calls('GET /cart/recommendations/3')).toBe(0);
  });
  it('buys exactly what the store quoted', async () => {
    const me = signedIn();
    const { user } = visit('/recipes/7-shoyu-ramen');
    await user.click(await screen.findByLabelText('I have egg'));
    const buy = await screen.findByRole('button', { name: 'Add 8 ingredients, $32.21' });
    await user.click(buy);
    expect(await screen.findByText('8 ingredients added, $32.21')).toBeInTheDocument();
    expect(me.cart.get(42)).toBe(2);
    expect(me.cart.has(17)).toBe(false);
    expect(await screen.findByText('9 of 9 store ingredients')).toBeInTheDocument();
  });
  it('shows a fresh quote when prices moved, and adds nothing', async () => {
    const me = signedIn();
    const { user } = visit('/recipes/7-shoyu-ramen');
    const buy = await screen.findByRole('button', { name: /Add 9 ingredients/ });
    server.products[24].price = 5;
    server.state.version++;
    await user.click(buy);
    expect(await screen.findByText(/Prices or stock have changed/)).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: 'Add 9 ingredients, $37.21' })).toBeEnabled();
    expect(me.cart.size).toBe(0);
  });
  it('names what the store cannot supply', async () => {
    signedIn();
    server.products[41].stock = 0;
    visit('/recipes/7-shoyu-ramen');
    expect(
      await screen.findByText(/We cannot supply chicken broth for 4 servings/),
    ).toBeInTheDocument();
  });
});

describe('Cooking Studio', () => {
  it('offers every recipe', async () => {
    visit('/studio');
    expect(await screen.findByRole('link', { name: /Beef Tacos/ })).toHaveAttribute(
      'href',
      '/studio/11-beef-tacos',
    );
    expect(document.querySelectorAll('.rc')).toHaveLength(12);
  });
  it('fills a bowl, undoes, and restores the classic', async () => {
    const { user } = visit('/studio/1-bibimbap');
    expect(await screen.findByText('An empty bowl. Start with the rice.')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /Jasmine rice 300 g/ }));
    expect(screen.getByRole('button', { name: 'Take out the jasmine rice' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Undo' }));
    expect(screen.queryByRole('button', { name: 'Take out the jasmine rice' })).toBeNull();
    await user.click(screen.getByRole('button', { name: 'Make the classic' }));
    expect(screen.getAllByRole('button', { name: /^Take out/ })).toHaveLength(6);
    await user.click(screen.getByRole('button', { name: 'Serve it' }));
    expect(screen.getByRole('button', { name: 'Back to your bowl' })).toBeInTheDocument();
  });
  it('walks another recipe through its own stages', async () => {
    const { user } = visit('/studio/11-beef-tacos');
    expect(await screen.findByText('In the pan')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Add all 2' }));
    await user.click(screen.getByRole('button', { name: 'Next step' }));
    expect(await screen.findByText(/Add the beef and brown it/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Step 5' }));
    expect(await screen.findByText('On the board')).toBeInTheDocument();
  });
  it('scales quantities and takes a left out ingredient off the list', async () => {
    signedIn();
    const { user } = visit('/studio/11-beef-tacos?stage=5');
    expect(await screen.findByRole('button', { name: /Avocado 2 in all/ })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'One more, servings' }));
    await user.click(screen.getByRole('button', { name: 'One more, servings' }));
    expect(await screen.findByRole('button', { name: /Avocado 3 in all/ })).toBeInTheDocument();
    const before = await screen.findByRole('button', { name: /^Add 7 ingredients/ });
    expect(before).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /^Avocado Leave it out/ }));
    expect(await screen.findByRole('button', { name: /^Add 6 ingredients/ })).toBeInTheDocument();
    expect(screen.queryByText(/Ready to cook/)).toBeNull();
  });
  it('runs timers from the store’s times', async () => {
    visit('/studio/11-beef-tacos/cook?step=4');
    const timer = await screen.findByRole('button', { name: /1:00/ });
    vi.useFakeTimers();
    fireEvent.click(timer);
    act(() => void vi.advanceTimersByTime(10_000));
    expect(screen.getByRole('timer')).toHaveTextContent('0:50');
    act(() => void vi.advanceTimersByTime(51_000));
    expect(screen.getByText('Done. Start again?')).toBeInTheDocument();
  });
});

describe('Personal Chef', () => {
  const tap = async (user: ReturnType<typeof visit>['user'], name: string) =>
    user.click(await screen.findByRole('button', { name }));

  it('asks a visitor to sign in and calls nothing', async () => {
    const { user } = visit('/chef');
    await tap(user, 'Garlic');
    expect(await heading('The chef needs to know you')).toBeInTheDocument();
    expect(calls('POST /chef/discover')).toBe(0);
  });
  it('ranks real recipes and says what is there and what is not', async () => {
    signedIn();
    const { user } = visit('/chef');
    for (const name of ['Garlic', 'Egg', 'Gochujang', 'Korean rice cake', 'Soy sauce'])
      await tap(user, name);
    expect(await heading('Tteokbokki')).toBeInTheDocument();
    const best = document.querySelector('.best') as HTMLElement;
    await waitFor(() =>
      expect(within(best).getByText(/^You have/).parentElement).toHaveTextContent('garlic'),
    );
    expect(within(best).getAllByText(/5 of 6 store ingredients/).length).toBeGreaterThan(0);
    expect(within(best).getByText(/on top of what you have at home/)).toBeInTheDocument();
    expect(
      await within(best).findByRole('button', { name: 'Add 1 ingredient, $1.49' }),
    ).toBeInTheDocument();
    expect(within(best).getByRole('link', { name: 'Open the Studio' })).toHaveAttribute(
      'href',
      '/studio/2-tteokbokki',
    );
  });
  it('shows what it understood, and asks when it did not', async () => {
    signedIn();
    const { user } = visit('/chef');
    const box = await screen.findByLabelText('Or say it in your own words');
    await user.type(box, 'under 30 minutes, no pork');
    await user.click(screen.getByRole('button', { name: 'Ask' }));
    expect(await screen.findByText('Ready in 30 minutes or less')).toBeInTheDocument();
    await user.clear(box);
    await user.type(box, 'keto please');
    await user.click(screen.getByRole('button', { name: 'Ask' }));
    expect(await screen.findByText('We cannot check recipes for keto.')).toBeInTheDocument();
  });
  it('still helps when the AI is not answering', async () => {
    signedIn();
    server.state.aiDown = true;
    const { user } = visit('/chef');
    await user.type(await screen.findByLabelText('Or say it in your own words'), 'something cosy');
    await user.click(screen.getByRole('button', { name: 'Ask' }));
    expect(await screen.findByText(/Smart search is not answering/)).toBeInTheDocument();
    await user.click(await screen.findByRole('button', { name: 'Why this one?' }));
    expect(await screen.findByText('Written from the store’s own facts.')).toBeInTheDocument();
  });
  it('explains a failure or a nonsense answer, and can try again', async () => {
    signedIn();
    server.state.fail['POST /chef/discover'] = { raw: '{"outcome":"FOUND","results":[{}]}' };
    const { user } = visit('/chef');
    await tap(user, 'Garlic');
    expect(await heading('The chef is not answering')).toBeInTheDocument();
    server.state.fail = {};
    await user.click(screen.getByRole('button', { name: 'Ask again' }));
    await waitFor(() => expect(document.querySelector('.best')).not.toBeNull());
  });
});

describe('getting around', () => {
  it('has the same pages in the phone menu', async () => {
    const { user, at } = visit('/');
    await user.click(screen.getByRole('button', { name: 'Menu' }));
    const menu = screen.getByRole('dialog', { name: 'Menu' });
    for (const name of ['Shop', 'Recipes', 'Culinary Atlas', 'Cooking Studio', 'Personal Chef'])
      expect(within(menu).getByRole('link', { name })).toBeInTheDocument();
    await user.click(within(menu).getByRole('link', { name: 'Personal Chef' }));
    await waitFor(() => expect(at()).toBe('/chef'));
    expect(menu).not.toHaveAttribute('open');
  });
});
