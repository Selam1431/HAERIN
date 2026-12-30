import { api } from '../api';
import type { ProductFilter } from '../types/api';
import { useQuery } from './useQuery';

export const useProducts = (filter: ProductFilter = {}) =>
  useQuery(`products:${JSON.stringify(filter)}`, (signal) => api.products(filter, signal), {
    keep: true,
  });
