import { useSyncExternalStore } from 'react';

const key = 'flow.appearance';
type Theme = 'light' | 'dark';
const listeners = new Set<() => void>();

function readPreference(): Theme {
  try {
    return localStorage.getItem(key) === 'dark' ? 'dark' : 'light';
  } catch {
    return 'light';
  }
}

let current = readPreference();

function apply(theme: Theme) {
  current = theme;
  document.documentElement.dataset.theme = theme;
  document
    .querySelector('meta[name="theme-color"]')
    ?.setAttribute('content', theme === 'dark' ? '#121418' : '#f5f5f3');
  listeners.forEach((notify) => notify());
}

function subscribe(notify: () => void) {
  listeners.add(notify);
  return () => {
    listeners.delete(notify);
  };
}

export function useDarkMode() {
  return useSyncExternalStore(subscribe, () => current === 'dark');
}

export function toggleTheme() {
  apply(current === 'dark' ? 'light' : 'dark');
  try {
    localStorage.setItem(key, current);
  } catch {
    // Private browsers may still allow us to change this page's appearance.
  }
}

apply(current);
window.addEventListener('storage', (event) => {
  if (event.key === key || event.key === null) apply(readPreference());
});
