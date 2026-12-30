import { createContext, useCallback, useContext, useMemo, useState } from 'react';
import type { ReactNode } from 'react';

// What the visitor says they have at home. It is sent with the request it
// belongs to and kept only while the page is open: food at home runs out, so
// last week's answer must never count as today's.
interface Kitchen {
  atHome: number[];
  toggle: (ingredientId: number) => void;
  clear: () => void;
}
const Context = createContext<Kitchen | null>(null);
export function KitchenProvider({ children }: { children: ReactNode }) {
  const [atHome, setAtHome] = useState<number[]>([]);
  const toggle = useCallback(
    (id: number) =>
      setAtHome((now) =>
        now.includes(id) ? now.filter((x) => x !== id) : [...now, id].slice(-100),
      ),
    [],
  );
  const clear = useCallback(() => setAtHome([]), []);
  const value = useMemo(() => ({ atHome, toggle, clear }), [atHome, toggle, clear]);
  return <Context value={value}>{children}</Context>;
}
export const useKitchen = () => {
  const value = useContext(Context);
  if (!value) throw new Error('useKitchen needs KitchenProvider');
  return value;
};
