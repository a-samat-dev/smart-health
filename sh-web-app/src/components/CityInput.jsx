import { useId } from 'react';
import { t } from '../i18n';

/**
 * A city of the chosen country: typing suggests the cities the list knows, and any other town can still be
 * typed in full.
 */
export default function CityInput({ cities, value, onChange, required, disabled }) {
  const listId = useId();
  return (
    <label className="field">
      <span className="field-label">{t('City')}</span>
      <input className="field-input" list={listId} value={value} required={required} disabled={disabled}
             maxLength={100} autoComplete="address-level2"
             placeholder={disabled ? t('Choose a country first') : t('Start typing to search')}
             onChange={(event) => onChange(event.target.value)} />
      <datalist id={listId}>
        {cities.map((city) => <option key={city} value={city} />)}
      </datalist>
    </label>
  );
}
