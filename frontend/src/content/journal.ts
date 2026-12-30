// The Atlas's own writing and pictures, by the ISO code the backend sends. The
// names, headlines, dishes and products on each page come from the API. A
// country without an entry here still gets a full chapter, in plain paper.
export interface JournalEntry {
  /** The country's name in its own language, and that language. */
  native: string;
  lang: string;
  story: string;
  pantry: string;
  table: { alt: string; position: string };
  place: { image: string; alt: string };
}

export const JOURNAL: Record<string, JournalEntry> = {
  KR: {
    native: '한국',
    lang: 'ko',
    story:
      'A Korean table is set all at once. Rice in the middle, small dishes around it, and a jar of something fermented within reach.',
    pantry: 'Rice, greens and fermented chile. A spoon of gochujang does most of the talking.',
    table: {
      alt: 'A Korean table from above: bibimbap in a stone bowl, kimchi and small side dishes',
      position: '50% 45%',
    },
    place: {
      image: 'm-kr',
      alt: 'A cook behind her counter in a Korean market, lit by bare bulbs',
    },
  },
  JP: {
    native: '日本',
    lang: 'ja',
    story:
      'Two bottles do much of the work: soy sauce for depth, mirin for shine. The rest is timing.',
    pantry: 'Soy, mirin and patience. Broth made slowly, glaze made quickly.',
    table: {
      alt: 'A Japanese set meal from above: rice, soup, fried chicken, salad and small dishes on a black tray',
      position: '55% 50%',
    },
    place: { image: 'm-jp', alt: 'Two people at a fish stall under a paper lantern in Japan' },
  },
  CN: {
    native: '中国',
    lang: 'zh',
    story:
      'A country of many kitchens. We begin with the dried chiles of the southwest and the folded dumplings of the north.',
    pantry: 'Sichuan heat on one side of the table, dumplings folded by the dozen on the other.',
    table: { alt: 'Dim sum in bamboo steamers on a dark table', position: '45% 50%' },
    place: { image: 'a-cn', alt: 'The Great Wall crossing autumn hills' },
  },
  ET: {
    native: 'ኢትዮጵያ',
    lang: 'am',
    story:
      'Injera is the plate, the bread and the spoon, and everyone eats from the same round. Afterwards comes coffee, roasted and ground by hand, and nobody hurries it.',
    pantry: 'Stews built on slow-cooked onions and berbere, eaten by hand from shared injera.',
    table: {
      alt: 'A shared Ethiopian platter: stews and vegetables on one round of injera, a hand reaching in',
      position: '50% 50%',
    },
    place: { image: 'm-et', alt: 'Woven baskets for sale at a market in Ethiopia' },
  },
  IT: {
    native: 'Italia',
    lang: 'it',
    story:
      'Short shopping lists, bought carefully. When a dish has five ingredients, every one of them shows.',
    pantry: 'Very few ingredients, so each one has to be good.',
    table: {
      alt: 'Pasta in a wooden bowl with tomatoes, basil and bottles of oil',
      position: '50% 55%',
    },
    place: { image: 'm-it', alt: 'An alimentari with plants and a bicycle by the door in Italy' },
  },
  MX: {
    native: 'México',
    lang: 'es',
    story:
      'Corn first. Then lime, dried chiles and something from the fire. The burrito bowl is a later arrival, from north of the border.',
    pantry: 'Corn, lime, chile and smoke.',
    table: {
      alt: 'A Mexican table from above: a red chicken soup with tostadas, lime, onion and shredded lettuce in clay dishes',
      position: '50% 50%',
    },
    place: {
      image: 'a-mx',
      alt: 'A cobbled street of ochre and red houses in San Miguel de Allende',
    },
  },
};

export const COFFEE = [
  {
    image: 'b-set',
    title: 'You have been invited',
    text: 'In Ethiopia coffee is not something you grab. Cups are set out, incense is lit, and time is made.',
    alt: 'A decorated jebena with matching cups on a woven tray, incense burning behind',
    position: '50% 60%',
  },
  {
    image: 'b-pound',
    title: 'Roasted, then pounded',
    text: 'The beans are roasted in front of you and pounded by hand. The smell arrives before the coffee does.',
    alt: 'A woman pounding coffee in a wooden mortar, a bowl of dark beans beside her on cut grass',
    position: '40% 60%',
  },
  {
    image: 'b-steam',
    title: 'The jebena',
    text: 'A round clay pot with a long neck. It sits on the heat until it tells you it is ready.',
    alt: 'Steam rising from a black clay jebena on a small stove',
    position: '50% 45%',
  },
  {
    image: 'b-pour',
    title: 'Poured from a height',
    text: 'A thin, steady line, without a splash. It takes years and looks like nothing.',
    alt: 'Coffee being poured from a jebena into a small cup',
    position: '50% 60%',
  },
  {
    image: 'b-cup',
    title: 'Three cups',
    text: 'You stay for all of them. Each has a name.',
    alt: 'A small patterned cup of black coffee with a sprig of herb',
    position: '60% 50%',
  },
];
