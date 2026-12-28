import { Moon, Sun } from 'lucide-react';
import { toggleTheme, useDarkMode } from '../../lib/theme';

export function ThemeToggle({ className = '' }: { className?: string }) {
  const dark = useDarkMode();
  return (
    <button
      type="button"
      className={'theme-toggle ' + className}
      aria-label="Dark mode"
      aria-pressed={dark}
      title={dark ? 'Switch to light mode' : 'Switch to dark mode'}
      onClick={toggleTheme}
    >
      {dark ? <Sun size={18} /> : <Moon size={18} />}
    </button>
  );
}
