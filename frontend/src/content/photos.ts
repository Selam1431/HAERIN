// Which photographs exist. The backend names a file for every product but holds
// no pictures, so its file name is matched against the ones bundled here. A
// product without a true photograph gets a plain card, never a look-alike.
const PRODUCT_PHOTOS = new Set(
  (
    'bananas chicken-thighs ground-beef ground-pork red-onions carrots napa-cabbage spinach garlic ' +
    'ginger scallions cilantro basil limes avocados large-eggs butter mozzarella dumpling-wrappers ' +
    'korean-rice-cakes injera jasmine-rice ramen-noodles spaghetti 00-flour corn-tortillas soy-sauce ' +
    'gochujang mirin olive-oil dried-red-chiles berbere roasted-peanuts red-lentils black-beans ' +
    'crushed-tomatoes instant-yeast saffron pancetta pecorino-romano rice-vinegar taco-spice-blend ' +
    'chicken-broth cornstarch sesame-oil'
  ).split(' '),
);

export const photoKey = (imageUrl: string | null | undefined): string | null => {
  const name =
    imageUrl
      ?.split('/')
      .pop()
      ?.replace(/\.\w+$/, '') ?? '';
  return PRODUCT_PHOTOS.has(name) ? name : null;
};
export const photo = (key: string) => `/images/products/${key}.webp`;
export const smallPhoto = (key: string) => `/images/products/small/${key}.webp`;
export const scene = (name: string) => `/images/scenes/${name}.webp`;

/** Finished dishes, by recipe slug. */
const DISHES: Record<string, [alt: string, position: string]> = {
  bibimbap: ['Bibimbap from above with egg, carrots, greens, sprouts and beef', '50% 55%'],
  tteokbokki: ['Rice cakes in a glossy red sauce', '50% 60%'],
  'kung-pao-chicken': ['Kung pao chicken with dried chiles and peanuts', '50% 55%'],
  'pork-dumplings': ['A plate of folded dumplings', '50% 55%'],
  'doro-wat': ['Ethiopian chicken stew with a boiled egg', '50% 60%'],
  'misir-wat': ['Red lentil stew', '50% 50%'],
  'shoyu-ramen': ['A bowl of ramen with egg and scallions', '58% 50%'],
  'chicken-teriyaki': ['Glazed chicken over rice', '55% 50%'],
  carbonara: ['Spaghetti carbonara with pepper and grated cheese', '50% 55%'],
  'margherita-pizza': ['A margherita pizza with basil', '50% 50%'],
  'beef-tacos': ['Tacos with beef and cilantro', '60% 50%'],
  'chicken-burrito-bowl': ['A burrito bowl with rice, beans and avocado', '55% 50%'],
};
export const dishPhoto = (slug: string) => {
  const found = DISHES[slug];
  return found
    ? {
        src: `/images/dishes/${slug}.webp`,
        small: `/images/dishes/${slug}-s.webp`,
        alt: found[0],
        position: found[1],
      }
    : null;
};

/** A product page takes the pale tone of its food. Neutral foods keep the plain ground. */
const HUES: Record<string, number> = {
  bananas: 96,
  carrots: 58,
  'napa-cabbage': 105,
  spinach: 145,
  garlic: 335,
  ginger: 20,
  scallions: 135,
  cilantro: 140,
  basil: 145,
  limes: 118,
  avocados: 118,
  gochujang: 18,
  mirin: 95,
  berbere: 48,
  'red-onions': 350,
  'red-lentils': 48,
  'crushed-tomatoes': 30,
  saffron: 30,
  'taco-spice-blend': 40,
  'sesame-oil': 52,
};
export const toneOf = (key: string | null): Record<string, string> => {
  const hue = key ? HUES[key] : undefined;
  if (hue === undefined) return {};
  return {
    '--tone': `oklch(.905 ${hue > 55 && hue < 130 ? 0.05 : 0.024} ${hue})`,
    '--deep': hue > 50 && hue < 250 ? 'var(--ink)' : `oklch(.36 .1 ${hue})`,
  };
};
