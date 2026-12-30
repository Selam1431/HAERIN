import { departmentOf } from '../content/departments';
import type { Product } from '../types/api';

/** Plain words over names, kinds and descriptions. The product API has no text search. */
export const findProducts = (products: Product[], text: string) => {
  const words = text
    .trim()
    .toLowerCase()
    .split(/\s+/)
    .filter(Boolean)
    .map((w) => w.replace(/(oes|s)$/, '').replace(/^chilli?$/, 'chil'));
  if (!words.length) return products;
  const first = words[0] ?? '';
  return products
    .filter((p) => {
      const all =
        `${p.name} ${p.subCategory ?? ''} ${departmentOf(p)?.name ?? ''} ${p.description ?? ''}`.toLowerCase();
      return words.every((w) => all.includes(w));
    })
    .sort(
      (a, b) =>
        Number(b.name.toLowerCase().includes(first)) - Number(a.name.toLowerCase().includes(first)),
    );
};
