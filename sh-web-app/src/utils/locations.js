// Every country and its cities, from the country-state-city package. Its city list is several megabytes, so
// it is loaded on first use, by the forms that need it, rather than with the rest of the app.

let locations = null;

/** Resolves to { countries, citiesOf(isoCode) }; countries are sorted by name. */
export function loadLocations() {
  locations ??= import('country-state-city').then(({ Country, City }) => ({
    countries: Country.getAllCountries()
      .map(({ isoCode, name, flag }) => ({ isoCode, name, flag }))
      .sort((a, b) => a.name.localeCompare(b.name)),
    // Some countries list a city twice, once per region.
    citiesOf: (isoCode) => [...new Set((City.getCitiesOfCountry(isoCode) ?? []).map((city) => city.name))]
      .sort((a, b) => a.localeCompare(b)),
  }));
  return locations;
}

/** The country of the browser's language, such as KZ for ru-KZ, or null when the language names none. */
export function browserCountry() {
  try {
    return new Intl.Locale(navigator.language).maximize().region ?? null;
  } catch {
    return null;
  }
}

/** Such as 🇰🇿 for KZ: the two regional indicator letters that make up a flag emoji. */
export function flagOf(isoCode) {
  return String.fromCodePoint(...[...isoCode.toUpperCase()].map((letter) => 0x1f1e6 + letter.charCodeAt(0) - 65));
}
