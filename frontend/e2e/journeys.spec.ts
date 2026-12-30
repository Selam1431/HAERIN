import { expect, test } from '@playwright/test';
import type { Page } from '@playwright/test';

const PAGES = [
  '/',
  '/shop',
  '/shop/dairy',
  '/pantry/jp',
  '/products/3',
  '/products/6',
  '/atlas',
  '/atlas/et',
  '/atlas/et/pantry',
  '/atlas/et/coffee',
  '/recipes',
  '/recipes/7-shoyu-ramen',
  '/studio',
  '/studio/1-bibimbap',
  '/studio/3-kung-pao-chicken',
  '/studio/3-kung-pao-chicken/cook',
  '/chef',
  '/login',
  '/register',
  '/credits',
  '/nowhere',
];
let problems: string[] = [];
test.beforeEach(async ({ page, request, baseURL }) => {
  await request.post('http://127.0.0.1:8099/__test/reset');
  problems = [];
  page.on('console', (m) => m.type() === 'error' && problems.push(m.text()));
  page.on('pageerror', (e) => problems.push(e.message));
  page.on('requestfailed', (r) => {
    if (!/ERR_ABORTED/.test(r.failure()?.errorText ?? '')) problems.push(r.url());
  });
  page.on('request', (r) => {
    if (!r.url().startsWith(baseURL ?? '') && !/^(data|blob):/.test(r.url()))
      problems.push(`outside: ${r.url()}`);
  });
});
const signIn = async (page: Page) => {
  await page.goto('/login');
  await page.getByLabel('Username').fill('tester');
  await page.getByLabel('Password').fill('test-only-pass');
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page).toHaveURL(/\/account$/);
};

test('every page fits its screen, loads its pictures and stays quiet', async ({ page }) => {
  test.setTimeout(150_000);
  for (const path of PAGES) {
    await page.goto(path);
    await expect(page.locator('main h1').first()).toBeVisible();
    await page.waitForLoadState('networkidle');
    await page.evaluate(async () => {
      for (let y = 0; y < document.body.scrollHeight; y += 700) {
        window.scrollTo(0, y);
        await new Promise((r) => setTimeout(r, 40));
      }
    });
    await page.waitForLoadState('networkidle');
    const state = await page.evaluate(() => ({
      wide: document.documentElement.scrollWidth - window.innerWidth,
      broken: [...document.images].filter((i) => i.complete && !i.naturalWidth).map((i) => i.src),
      unnamed: [...document.querySelectorAll('button,a,input,select')]
        .filter((e) => (e as HTMLElement).offsetParent && !e.closest('[aria-hidden=true]'))
        .filter(
          (e) =>
            !(
              e.textContent?.trim() ||
              e.getAttribute('aria-label') ||
              (e as HTMLInputElement).labels?.length
            ),
        )
        .map((e) => e.outerHTML.slice(0, 90)),
      h1: document.querySelectorAll('main h1').length,
    }));
    expect(state, path).toEqual({ wide: 0, broken: [], unnamed: [], h1: 1 });
  }
  expect(problems).toEqual([]);
});

test('shop, check out once, and keep the receipt', async ({ page }) => {
  await signIn(page);
  await page.goto('/products/29');
  await page.getByRole('button', { name: 'One more, Soy Sauce 500ml' }).click();
  await page.getByRole('button', { name: 'Add to basket' }).click();
  await expect(page.getByRole('button', { name: 'Basket, 2 items' })).toBeVisible();
  await page.goto('/recipes/11-beef-tacos');
  await page.getByRole('button', { name: /^Add 7 ingredients/ }).click();
  await expect(page.getByText('7 of 7 store ingredients')).toBeVisible();
  await page.getByRole('button', { name: /^Basket/ }).click();
  await page.getByRole('link', { name: 'Checkout' }).click();
  await page.getByLabel('Street and number').fill('12 Lantern Lane');
  await page.getByRole('button', { name: 'Place order' }).click();
  await expect(page).toHaveURL(/\/orders\/1001\/receipt$/);
  const paper = page.getByRole('article', { name: 'Receipt for order 1001' });
  await expect(paper.getByText('12 Lantern Lane')).toBeVisible();
  const [file] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: 'Download PDF' }).click(),
  ]);
  expect(file.suggestedFilename()).toBe('HAERIN-receipt-1001.pdf');
  await file.saveAs('test-results/receipt.pdf');
  await page.evaluate(() => {
    window.print = () => document.body.setAttribute('data-printed', 'yes');
  });
  await page.getByRole('button', { name: 'Print receipt' }).click();
  await expect(page.locator('body')).toHaveAttribute('data-printed', 'yes');
  await page.reload();
  await expect(paper).toBeVisible();

  // A new browser session finds the same receipt in the order history.
  await page.evaluate(() => sessionStorage.clear());
  await page.goto('/account');
  await page.getByRole('link', { name: 'Open receipt 1001' }).click();
  await expect(paper.getByText('12 Lantern Lane')).toBeVisible();
  const [again] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: 'Download PDF' }).click(),
  ]);
  expect(again.suggestedFilename()).toBe('HAERIN-receipt-1001.pdf');
  expect(problems).toEqual([]);
});

test('from the journal to the Studio', async ({ page, isMobile }) => {
  await page.goto('/atlas');
  await page.getByRole('link', { name: 'Open the journal' }).click();
  await expect(page.getByRole('heading', { name: 'South Korea' })).toBeVisible();
  await page.getByRole('button', { name: 'The Korean pantry' }).click();
  await page.waitForTimeout(1000);
  await page.getByRole('link', { name: 'Cook it in the Studio' }).nth(1).click();
  await expect(page).toHaveURL(/\/studio\/2-tteokbokki$/);
  await page.getByRole('button', { name: 'Add it' }).click();
  await page.getByRole('button', { name: 'Next step' }).click();
  await page.getByRole('button', { name: 'Add all 5' }).click();
  await expect(page.locator('.vessel .dish')).toHaveCount(5);
  // Every dish must sit inside the pan as drawn, on any screen.
  const out = await page.evaluate(() => {
    const area = document.querySelector('.stage')!.getBoundingClientRect();
    return [...document.querySelectorAll('.vessel .dish')].filter((d) => {
      const r = d.getBoundingClientRect();
      return (
        r.left < area.left || r.right > area.right || r.top < area.top || r.bottom > area.bottom
      );
    }).length;
  });
  expect(out).toBe(0);
  if (!isMobile) await expect(page.getByText('Step 2 of 4')).toBeVisible();
});

test('works from the keyboard alone', async ({ page, isMobile }) => {
  test.skip(isMobile);
  await page.goto('/shop');
  await expect(page.getByRole('heading', { name: 'All groceries' })).toBeVisible();
  await page.keyboard.press('Tab');
  await expect(page.getByRole('link', { name: 'Skip to the page' })).toBeFocused();
  await page.keyboard.press('Enter');
  await expect(page.locator('main')).toBeFocused();
  await page.getByRole('button', { name: 'Basket, 0 items' }).focus();
  await page.keyboard.press('Enter');
  await expect(page.getByRole('dialog', { name: 'Your basket' })).toBeVisible();
  await page.keyboard.press('Escape');
  await expect(page.getByRole('button', { name: 'Basket, 0 items' })).toBeFocused();
});

test('the phone menu leads everywhere', async ({ page, isMobile }) => {
  test.skip(!isMobile);
  await page.goto('/');
  await page.getByRole('button', { name: 'Menu' }).click();
  await page
    .getByRole('dialog', { name: 'Menu' })
    .getByRole('link', { name: 'Culinary Atlas' })
    .click();
  await expect(page).toHaveURL(/\/atlas$/);
});

test('a page opened by its address starts at the top', async ({ page }) => {
  await page.goto('/recipes');
  await expect(page.locator('.rc').first()).toBeVisible();
  await page.evaluate(() => window.scrollTo(0, 500));
  await page.goto('/studio');
  await expect(page.locator('.rc').first()).toBeVisible();
  expect(await page.evaluate(() => window.scrollY)).toBe(0);
});

test('the store fills the first screen and the arrow leads down', async ({ page, isMobile }) => {
  const sizes = isMobile
    ? [
        [390, 844],
        [360, 640],
        [844, 390],
      ]
    : [
        [1920, 1080],
        [1366, 768],
        [1024, 768],
        [820, 1180],
      ];
  for (const [width, height] of sizes as [number, number][]) {
    await page.setViewportSize({ width, height });
    await page.goto('/');
    expect(await page.locator('.hero').boundingBox()).toEqual({ x: 0, y: 0, width, height });
    await expect(page.locator('.doors')).not.toBeInViewport();
    await expect(page.getByRole('link', { name: 'Explore the market' })).toBeInViewport();
    const down = page.getByRole('button', { name: 'Scroll down to the departments' });
    await expect(down).toBeInViewport({ ratio: 1 });
    await down.click();
    await expect(page.locator('.doors')).toBeInViewport();
    // The cards end up right below the bar, which is 56px high by then.
    await expect.poll(() => page.evaluate(() => Math.round(window.scrollY))).toBe(height - 56);
    // The shop remembers the place on a page, as after a refresh.
    await page.evaluate(() => window.scrollTo(0, 0));
    await expect(page.locator('.doors')).not.toBeInViewport();
  }
  expect(problems).toEqual([]);
});
