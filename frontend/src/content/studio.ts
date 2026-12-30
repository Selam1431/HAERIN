// How each recipe looks in the Cooking Studio. Only presentation lives here:
// quantities, instructions, timers, packages and stock always come from the API.
//
// Keys are the backend's recipe slugs, and ingredients are named as the backend
// names them. "uses" lists what a step's own instruction mentions, so that the
// right dishes come to the counter. If a recipe's steps change in the database,
// review its entry here. A recipe with no entry still works: its steps are
// shown in order with every ingredient on the board.
export type Vessel = 'bowl' | 'pan' | 'pot' | 'board' | 'plate' | 'oven';

export interface StageLook {
  vessel: Vessel;
  uses: string[];
  /** Keep what the previous step left in the vessel. */
  keep?: boolean;
  /** A real cooking clip in public/clips. */
  clip?: 'pot' | 'egg-pan';
}
export interface Cutout {
  ingredient: string;
  image: string;
  /** Centre and width in percent of the bowl, and turn in degrees. */
  x: number;
  y: number;
  width: number;
  turn: number;
  say: string;
}
export interface StudioLook {
  /** By step number. */
  stages: Record<number, StageLook>;
  /** Only for recipes whose toppings all have a real cut-out photograph. */
  assembly?: { cutouts: Cutout[]; empty: string; complete: string; servedNote: string };
}

export const STUDIO: Record<string, StudioLook> = {
  bibimbap: {
    stages: {
      1: { vessel: 'pot', uses: ['Jasmine rice', 'Water'], clip: 'pot' },
      2: { vessel: 'bowl', uses: ['Spinach', 'Salt', 'Toasted sesame oil'] },
      3: { vessel: 'pan', uses: ['Neutral oil', 'Carrot', 'Salt'] },
      4: { vessel: 'pan', uses: ['Ground beef', 'Garlic', 'Soy sauce', 'Sugar'] },
      5: { vessel: 'bowl', uses: ['Gochujang', 'Sugar', 'Toasted sesame oil', 'Water'] },
      6: { vessel: 'pan', uses: ['Neutral oil', 'Egg'], clip: 'egg-pan' },
      7: {
        vessel: 'plate',
        uses: ['Jasmine rice', 'Ground beef', 'Spinach', 'Carrot', 'Egg', 'Gochujang'],
      },
    },
    assembly: {
      empty: 'An empty bowl. Start with the rice.',
      complete: 'That is the classic. Mix it at the table.',
      servedNote: 'A finished bowl. This one has cucumber and sprouts as well.',
      cutouts: [
        {
          ingredient: 'Jasmine rice',
          image: 'b-rice',
          x: 50,
          y: 51,
          width: 80,
          turn: 0,
          say: 'Rice goes down first. Press it lightly, so everything else has somewhere to sit.',
        },
        {
          ingredient: 'Carrot',
          image: 'b-carrots',
          x: 29,
          y: 33,
          width: 34,
          turn: -4,
          say: 'Carrots to one side, in a loose bundle.',
        },
        {
          ingredient: 'Spinach',
          image: 'b-spinach',
          x: 67,
          y: 29,
          width: 34,
          turn: -6,
          say: 'Spinach, squeezed dry, or it will water down the bowl.',
        },
        {
          ingredient: 'Ground beef',
          image: 'b-beef',
          x: 62,
          y: 70,
          width: 43,
          turn: -6,
          say: 'Beef while it is still hot.',
        },
        {
          ingredient: 'Egg',
          image: 'b-egg',
          x: 49,
          y: 47,
          width: 34,
          turn: 0,
          say: 'The egg goes in the middle. Always.',
        },
        {
          ingredient: 'Gochujang',
          image: 'b-gochujang',
          x: 29,
          y: 67,
          width: 19,
          turn: -14,
          say: 'Gochujang last, a small spoon. You can add more, never less.',
        },
      ],
    },
  },
  tteokbokki: {
    stages: {
      1: { vessel: 'pot', uses: ['Egg'] },
      2: { vessel: 'pan', uses: ['Water', 'Gochujang', 'Soy sauce', 'Sugar', 'Garlic'] },
      3: { vessel: 'pan', uses: ['Korean rice cake'], keep: true },
      4: { vessel: 'pan', uses: ['Scallion', 'Egg'], keep: true },
    },
  },
  'kung-pao-chicken': {
    stages: {
      1: { vessel: 'bowl', uses: ['Chicken thigh', 'Soy sauce', 'Cornstarch'] },
      2: { vessel: 'bowl', uses: ['Soy sauce', 'Cornstarch', 'Rice vinegar', 'Sugar', 'Water'] },
      3: { vessel: 'pan', uses: ['Neutral oil', 'Dried red chile'] },
      4: { vessel: 'pan', uses: ['Chicken thigh'], keep: true },
      5: { vessel: 'pan', uses: ['Garlic', 'Ginger', 'Scallion'], keep: true },
      6: { vessel: 'pan', uses: ['Roasted peanut'], keep: true },
    },
  },
  'pork-dumplings': {
    stages: {
      1: { vessel: 'bowl', uses: ['Napa cabbage', 'Salt'] },
      2: {
        vessel: 'bowl',
        uses: ['Ground pork', 'Scallion', 'Ginger', 'Toasted sesame oil', 'Soy sauce'],
        keep: true,
      },
      3: { vessel: 'board', uses: ['Dumpling wrapper'] },
      4: { vessel: 'pan', uses: ['Neutral oil', 'Dumpling wrapper'] },
      5: { vessel: 'pan', uses: ['Water'], keep: true },
      6: { vessel: 'plate', uses: ['Dumpling wrapper', 'Soy sauce'] },
    },
  },
  'doro-wat': {
    stages: {
      1: { vessel: 'pot', uses: ['Red onion'] },
      2: { vessel: 'pot', uses: ['Butter', 'Berbere'], keep: true },
      3: { vessel: 'pot', uses: ['Garlic', 'Ginger', 'Salt'], keep: true },
      4: { vessel: 'pot', uses: ['Chicken thigh', 'Water'], keep: true },
      5: { vessel: 'pot', uses: ['Egg'] },
      6: { vessel: 'plate', uses: ['Injera', 'Egg'] },
    },
  },
  'misir-wat': {
    stages: {
      1: { vessel: 'pot', uses: ['Neutral oil', 'Red onion'] },
      2: { vessel: 'pot', uses: ['Berbere', 'Garlic', 'Ginger'], keep: true },
      3: { vessel: 'pot', uses: ['Red lentil', 'Water'], keep: true },
      4: { vessel: 'pot', uses: [], keep: true },
      5: { vessel: 'plate', uses: ['Injera', 'Salt'] },
    },
  },
  'shoyu-ramen': {
    stages: {
      1: { vessel: 'pot', uses: ['Egg'] },
      2: { vessel: 'pot', uses: ['Neutral oil', 'Ground pork', 'Soy sauce'] },
      3: { vessel: 'pot', uses: ['Garlic', 'Ginger'] },
      4: { vessel: 'pot', uses: ['Chicken broth', 'Mirin', 'Soy sauce'], keep: true },
      5: { vessel: 'pot', uses: ['Ramen noodle'] },
      6: { vessel: 'bowl', uses: ['Ramen noodle', 'Ground pork', 'Egg', 'Scallion'] },
    },
  },
  'chicken-teriyaki': {
    stages: {
      1: { vessel: 'pot', uses: ['Jasmine rice', 'Water'], clip: 'pot' },
      2: { vessel: 'bowl', uses: ['Soy sauce', 'Mirin', 'Sugar', 'Ginger', 'Cornstarch', 'Water'] },
      3: { vessel: 'pan', uses: ['Neutral oil', 'Chicken thigh'] },
      4: { vessel: 'pan', uses: ['Soy sauce', 'Mirin', 'Ginger'], keep: true },
      5: { vessel: 'pan', uses: ['Cornstarch'], keep: true },
    },
  },
  carbonara: {
    stages: {
      1: { vessel: 'pot', uses: ['Water', 'Salt', 'Spaghetti'] },
      2: { vessel: 'pan', uses: ['Pancetta'] },
      3: { vessel: 'bowl', uses: ['Egg', 'Pecorino Romano', 'Black pepper'] },
      4: { vessel: 'pan', uses: ['Pancetta', 'Spaghetti'] },
      5: { vessel: 'pan', uses: ['Egg', 'Pecorino Romano'], keep: true },
    },
  },
  'margherita-pizza': {
    stages: {
      1: { vessel: 'bowl', uses: ['00 flour', 'Instant yeast', 'Water', 'Salt'] },
      2: { vessel: 'bowl', uses: [], keep: true },
      3: { vessel: 'oven', uses: [] },
      4: { vessel: 'board', uses: ['Crushed tomato', 'Salt', '00 flour'] },
      5: { vessel: 'board', uses: ['Mozzarella'], keep: true },
      6: { vessel: 'board', uses: ['Basil', 'Olive oil'], keep: true },
    },
  },
  'beef-tacos': {
    stages: {
      1: { vessel: 'pan', uses: ['Neutral oil', 'Red onion'] },
      2: { vessel: 'pan', uses: ['Ground beef'], keep: true },
      3: { vessel: 'pan', uses: ['Taco spice blend', 'Water'], keep: true },
      4: { vessel: 'pan', uses: ['Corn tortilla'] },
      5: {
        vessel: 'board',
        uses: ['Corn tortilla', 'Ground beef', 'Avocado', 'Cilantro', 'Red onion', 'Lime'],
      },
    },
  },
  'chicken-burrito-bowl': {
    stages: {
      1: { vessel: 'pot', uses: ['Jasmine rice', 'Water', 'Salt'], clip: 'pot' },
      2: { vessel: 'bowl', uses: ['Chicken thigh', 'Taco spice blend'] },
      3: { vessel: 'pan', uses: ['Neutral oil', 'Chicken thigh'] },
      4: { vessel: 'pot', uses: ['Black bean'] },
      5: { vessel: 'bowl', uses: ['Jasmine rice', 'Cilantro', 'Lime'] },
      6: {
        vessel: 'plate',
        uses: ['Jasmine rice', 'Chicken thigh', 'Black bean', 'Avocado', 'Lime'],
      },
    },
  },
};

export const VESSEL_NAMES: Record<Vessel, string> = {
  bowl: 'In a bowl',
  pan: 'In the pan',
  pot: 'In the pot',
  board: 'On the board',
  plate: 'To serve',
  oven: 'In the oven',
};
/** There is no photograph of an open pot from above, so pots borrow the pan. */
export const VESSEL_IMAGES: Record<Vessel, string> = {
  bowl: '/images/vessels/bowl.webp',
  pan: '/images/vessels/pan.webp',
  pot: '/images/vessels/pan.webp',
  board: '/images/vessels/board.webp',
  plate: '/images/vessels/plate.webp',
  oven: '/images/vessels/board.webp',
};
