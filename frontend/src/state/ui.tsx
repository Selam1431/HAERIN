import { createContext, useCallback, useContext, useMemo, useRef, useState } from 'react';
import type { ReactNode } from 'react';

export type Drawer = '' | 'basket' | 'search' | 'menu';
export interface Toast {
  id: number;
  text: string;
  image?: string;
  basket?: boolean;
}
interface Ui {
  drawer: Drawer;
  open: (drawer: Drawer) => void;
  toast: Toast | null;
  say: (text: string, extra?: { image?: string; basket?: boolean }) => void;
  hush: () => void;
}
const Context = createContext<Ui | null>(null);

export function UiProvider({ children }: { children: ReactNode }) {
  const [drawer, open] = useState<Drawer>('');
  const [toast, setToast] = useState<Toast | null>(null);
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);
  const hush = useCallback(() => setToast(null), []);
  const say = useCallback<Ui['say']>((text, extra) => {
    clearTimeout(timer.current);
    setToast({ id: Date.now(), text, ...extra });
    timer.current = setTimeout(() => setToast(null), 4500);
  }, []);
  const value = useMemo(() => ({ drawer, open, toast, say, hush }), [drawer, toast, say, hush]);
  return <Context value={value}>{children}</Context>;
}
export const useUi = () => {
  const value = useContext(Context);
  if (!value) throw new Error('useUi needs UiProvider');
  return value;
};
