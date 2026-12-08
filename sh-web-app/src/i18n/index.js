// The language the app is shown in: English or Russian. Texts are written in English and looked up in ru.js;
// one without a translation stays English. The choice is remembered on this device and on the user's account.

import ru from './ru.js';

const LANGUAGE_KEY = 'sh.language';

export const LANGUAGES = [
  { code: 'en', name: 'English' },
  { code: 'ru', name: 'Русский' },
];

const DICTIONARIES = { ru };

export function storedLanguage() {
  try {
    const language = localStorage.getItem(LANGUAGE_KEY);
    return LANGUAGES.some((known) => known.code === language) ? language : null;
  } catch {
    return null;
  }
}

/** Russian until the user picks English, on this device or on their account. */
let current = storedLanguage() ?? 'ru';

export const currentLanguage = () => current;

/** Switches the texts t() returns; I18nProvider re-renders the app with them. */
export function setCurrentLanguage(language) {
  current = language;
  document.documentElement.lang = language;
  try {
    localStorage.setItem(LANGUAGE_KEY, language);
  } catch {
    // The language still applies for this visit.
  }
}

/**
 * The text in the current language, with each {name} replaced by values.name, such as
 * t('{count} unread', { count: 3 }).
 */
export function t(text, values) {
  const found = DICTIONARIES[current]?.[text];
  const translated = typeof found === 'string' ? found : text;
  return values ? translated.replace(/\{(\w+)\}/g, (match, name) => (name in values ? values[name] : match)) : translated;
}

/**
 * The text for count things, such as plural(3, '{count} specialist', '{count} specialists'). In ru.js the English plural
 * maps to the Russian forms, { one, few, many }: 1 специалист, 2 специалиста, 5 специалистов.
 */
export function plural(count, one, other) {
  const forms = DICTIONARIES[current]?.[other];
  const text = typeof forms === 'object'
    ? forms[new Intl.PluralRules('ru').select(count)] ?? forms.many
    : t(count === 1 ? one : other);
  return text.replace('{count}', count);
}

/** The locale dates and numbers are formatted in, such as ru-RU, or the browser's own English one. */
export function currentLocale() {
  if (current === 'ru') return 'ru-RU';
  const browser = globalThis.navigator?.language;
  return browser?.toLowerCase().startsWith('en') ? browser : 'en-GB';
}

/** The API names languages EN and RU. */
export const toApiLanguage = (language) => language.toUpperCase();
export const fromApiLanguage = (language) => (language === 'EN' ? 'en' : 'ru');
