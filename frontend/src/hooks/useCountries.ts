import { api } from '../api';
import { useQuery } from './useQuery';

export const useCountries = () => useQuery('countries', api.countries);
