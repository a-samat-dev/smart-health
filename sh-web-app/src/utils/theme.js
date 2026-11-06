// Light or dark colors. The choice is remembered on this device; until the user makes one, the system's is used.

const THEME_KEY = 'sh.theme';

export function storedTheme() {
  try {
    return localStorage.getItem(THEME_KEY);
  } catch {
    return null;
  }
}

export const systemTheme = () => (window.matchMedia?.('(prefers-color-scheme: dark)').matches ? 'dark' : 'light');

/** Sets data-theme on the page, which switches the color tokens in index.css. */
export function applyTheme(theme) {
  document.documentElement.dataset.theme = theme;
}

export function saveTheme(theme) {
  applyTheme(theme);
  try {
    localStorage.setItem(THEME_KEY, theme);
  } catch {
    // The theme still applies for this visit.
  }
}
