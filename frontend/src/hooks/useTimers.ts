import { useEffect, useState } from 'react';

export interface Timer {
  left: number;
  /** When it ends, while it runs. */
  until: number | null;
  done: boolean;
}
/** Kitchen timers that keep true time even when the tab sleeps. */
export function useTimers() {
  const [timers, setTimers] = useState<Record<number, Timer>>({});
  const running = Object.values(timers).some((t) => t.until);
  useEffect(() => {
    if (!running) return;
    const tick = () =>
      setTimers((all) =>
        Object.fromEntries(
          Object.entries(all).map(([key, t]) => {
            if (!t.until) return [key, t];
            const left = Math.max(0, Math.ceil((t.until - Date.now()) / 1000));
            return [key, { left, until: left ? t.until : null, done: !left }];
          }),
        ),
      );
    const id = setInterval(tick, 500);
    return () => clearInterval(id);
  }, [running]);
  const press = (key: number, seconds: number) =>
    setTimers((all) => {
      const t = all[key];
      if (t?.until) return { ...all, [key]: { ...t, until: null } };
      const left = t && !t.done && t.left > 0 ? t.left : seconds;
      return { ...all, [key]: { left, until: Date.now() + left * 1000, done: false } };
    });
  return { timers, press };
}
