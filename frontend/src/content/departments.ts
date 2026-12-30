// The backend has three categories. The shop front shows six departments, so
// each one is a list of the backend's own subcategories. A subcategory that is
// not listed still appears, under the department that holds its category.
import type { Product } from '../types/api';

export interface Department {
  slug: string;
  name: string;
  subCategories: string[];
  /** Category that catches anything not listed anywhere. */
  fallbackCategory?: number;
  door: [image: string, position: string];
  banner: [image: string, position: string];
}

export const DEPARTMENTS: Department[] = [
  {
    slug: 'produce',
    name: 'Fruit & vegetables',
    subCategories: ['Fruit', 'Vegetables', 'Aromatics', 'Herbs'],
    fallbackCategory: 1,
    door: ['market', '60% 60%'],
    banner: ['wall', '0% 20%'],
  },
  {
    slug: 'meat',
    name: 'Meat',
    subCategories: ['Meat'],
    door: ['steak-s', '40% 40%'],
    banner: ['butcher', '50% 62%'],
  },
  {
    slug: 'dairy',
    name: 'Dairy, eggs & chilled',
    subCategories: ['Dairy', 'Eggs', 'Cheese', 'Chilled'],
    fallbackCategory: 2,
    door: ['s-cheese', '30% 40%'],
    banner: ['s-cheese', '50% 40%'],
  },
  {
    slug: 'grains',
    name: 'Rice, noodles & baking',
    subCategories: ['Grains & Noodles', 'Bread', 'Baking'],
    door: ['dough', '50% 60%'],
    banner: ['dough', '50% 60%'],
  },
  {
    slug: 'pantry',
    name: 'International pantry',
    subCategories: ['Sauces', 'Oils & Vinegars', 'Beans & Lentils', 'Canned', 'Nuts'],
    fallbackCategory: 3,
    door: ['s-cellar', '40% 60%'],
    banner: ['shelves', '50% 50%'],
  },
  {
    slug: 'spices',
    name: 'Spices',
    subCategories: ['Spices'],
    door: ['s-spices', '50% 60%'],
    banner: ['s-spices', '50% 60%'],
  },
];

export const departmentBySlug = (slug: string | undefined) =>
  DEPARTMENTS.find((d) => d.slug === slug);

export const departmentOf = (product: Product) =>
  DEPARTMENTS.find((d) => product.subCategory && d.subCategories.includes(product.subCategory)) ??
  DEPARTMENTS.find((d) => d.fallbackCategory === product.categoryId);
