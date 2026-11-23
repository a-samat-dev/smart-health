import { currentLanguage, t } from '../i18n';

/** The country's name in the app's language; the English name is what is saved. */
function countryName({ isoCode, name }) {
  return currentLanguage() === 'en' ? name : new Intl.DisplayNames([currentLanguage()], { type: 'region' }).of(isoCode) ?? name;
}

/**
 * A country from the full list, by name. A saved name that is not in the list, typed before there was one, is
 * kept as an extra option so editing does not lose it.
 */
export default function CountrySelect({ countries, value, onChange, required }) {
  const isKnown = countries.some((country) => country.name === value);
  return (
    <label className="field">
      <span className="field-label">{t('Country')}</span>
      <select className="field-input" value={value} required={required} autoComplete="country-name"
              onChange={(event) => onChange(countries.find((country) => country.name === event.target.value) ?? null)}>
        <option value="">{t('Choose a country')}</option>
        {value && !isKnown && <option value={value}>{value}</option>}
        {countries.map((country) => (
          <option key={country.isoCode} value={country.name}>{country.flag} {countryName(country)}</option>
        ))}
      </select>
    </label>
  );
}
