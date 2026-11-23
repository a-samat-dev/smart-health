import { createContext, useCallback, useContext, useMemo, useState } from 'react';
import { currentLanguage, setCurrentLanguage } from './index';

const I18nContext = createContext(null);

/** Holds the language; App starts its pages over when it changes, so every t() text is read again. */
export function I18nProvider({ children }) {
  const [language, setLanguageState] = useState(currentLanguage);

  const setLanguage = useCallback((next) => {
    if (next === currentLanguage()) return;
    setCurrentLanguage(next);
    setLanguageState(next);
  }, []);

  const value = useMemo(() => ({ language, setLanguage }), [language, setLanguage]);
  return <I18nContext value={value}>{children}</I18nContext>;
}

export function useLanguage() {
  return useContext(I18nContext);
}
