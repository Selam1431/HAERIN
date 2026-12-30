// Display only. No price, package count or total is ever worked out here.
import type { DietaryTag, Difficulty, Order } from '../types/api';

export const money = (value: number) =>
  value.toLocaleString('en-US', { style: 'currency', currency: 'USD' });
export const plural = (n: number, word: string) => `${n} ${word}${n === 1 ? '' : 's'}`;
export const duration = (minutes: number) =>
  minutes < 60
    ? `${minutes} min`
    : `${Math.floor(minutes / 60)} hr${minutes % 60 ? ` ${minutes % 60} min` : ''}`;
export const clock = (seconds: number) => {
  const h = Math.floor(seconds / 3600);
  const m = Math.floor((seconds % 3600) / 60);
  const s = String(seconds % 60).padStart(2, '0');
  return h ? `${h}:${String(m).padStart(2, '0')}:${s}` : `${m}:${s}`;
};

export const HEAT = ['Not spicy', 'A little warmth', 'Medium heat', 'Hot', 'Very hot', 'Fierce'];
export const heat = (level: number) => HEAT[Math.min(level, HEAT.length - 1)] ?? '';
export const DIFFICULTY: Record<Difficulty, string> = {
  EASY: 'Easy',
  MEDIUM: 'Some practice',
  HARD: 'Takes patience',
};
export const TAGS: Record<DietaryTag, string> = {
  MEAT: 'Meat',
  BEEF: 'Beef',
  PORK: 'Pork',
  POULTRY: 'Poultry',
  FISH: 'Fish',
  SHELLFISH: 'Shellfish',
  DAIRY: 'Dairy',
  EGG: 'Egg',
  GLUTEN: 'Gluten',
  SOY: 'Soy',
  PEANUT: 'Peanut',
  TREE_NUT: 'Tree nut',
  SESAME: 'Sesame',
  ALCOHOL: 'Alcohol',
  ANIMAL_RENNET: 'Animal rennet',
};

const FRACTIONS: [number, string][] = [
  [0.25, '¼'],
  [0.33, '⅓'],
  [0.5, '½'],
  [0.67, '⅔'],
  [0.75, '¾'],
];
const number = (value: number, fractions: boolean) => {
  if (fractions) {
    const whole = Math.floor(value + 0.02);
    const rest = value - whole;
    if (rest < 0.04) return String(whole);
    const near = FRACTIONS.find(([f]) => Math.abs(f - rest) < 0.045);
    if (near) return `${whole || ''}${near[1]}`;
  }
  return value.toLocaleString('en-US', { maximumFractionDigits: value < 10 ? 2 : 0 });
};
/** A quantity as a cook would read it. */
export const quantity = (value: number, unit: string) => {
  const u = unit.toLowerCase();
  if (u === 'each' || u === 'whole') return number(value, true);
  if (u === 'g' && value >= 1000) return `${number(value / 1000, false)} kg`;
  if (u === 'ml' && value >= 1000) return `${number(value / 1000, false)} L`;
  if (u === 'g' || u === 'ml') return `${number(value, false)} ${u}`;
  const single = value <= 1 && /s$/.test(u) ? u.slice(0, -1) : u;
  return `${number(value, true)} ${single}`;
};
/** The recipe's own amount at another number of servings, for reading only. */
export const scaled = (value: number, servings: number, original: number) =>
  (value * servings) / original;

export const orderDate = (order: Order) => {
  // The backend sends UTC without saying so.
  const date = new Date(/[Z+]/.test(order.date) ? order.date : `${order.date}Z`);
  return Number.isNaN(date.getTime())
    ? order.date
    : date.toLocaleString('en-US', {
        month: 'long',
        day: 'numeric',
        year: 'numeric',
        hour: 'numeric',
        minute: '2-digit',
      });
};

export const productPath = (p: { productId: number }) => `/products/${p.productId}`;
export const recipePath = (r: { recipeId: number; slug: string }) =>
  `/recipes/${r.recipeId}-${r.slug}`;
export const studioPath = (r: { recipeId: number; slug: string }) =>
  `/studio/${r.recipeId}-${r.slug}`;
/** The number at the start of "1-bibimbap", or null. */
export const idFrom = (param: string | undefined) => {
  const match = /^(\d{1,9})(?:-|$)/.exec(param ?? '');
  return match ? Number(match[1]) : null;
};
