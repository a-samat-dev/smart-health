import { useEffect, useRef, useState } from 'react';
import {
  AsYouType, getCountries, getCountryCallingCode, getExampleNumber, isValidPhoneNumber, parsePhoneNumber,
} from 'libphonenumber-js';
import examples from 'libphonenumber-js/mobile/examples';
import { browserCountry, flagOf } from '../utils/locations';
import { currentLanguage, t } from '../i18n';

const countryName = (isoCode) => new Intl.DisplayNames([currentLanguage()], { type: 'region' }).of(isoCode) ?? isoCode;

// Every country with a calling code, by name in the app's language, such as "Kazakhstan +7".
const countriesWithCodes = () => getCountries()
  .map((isoCode) => ({ isoCode, name: countryName(isoCode), code: getCountryCallingCode(isoCode) }))
  .sort((a, b) => a.name.localeCompare(b.name, currentLanguage()));

/** Drops the "+7" from "+7 701 589 6111": what is written after the country code. */
const afterCode = (international, country) => international.replace(`+${getCountryCallingCode(country)}`, '').trim();

/**
 * Formats the digits typed after the country code the way they are written after it, such as "701 589 6111"
 * for Kazakhstan or "212 555 0123" for the US. A trunk prefix typed out of habit, such as the 8 in
 * "8 701 589 6111" or the 0 in "07911 123456", is dropped once the number is complete.
 */
function formatAfterCode(typed, country) {
  let digits = typed.replace(/\D/g, '');
  if (isValidPhoneNumber(digits, country)) {
    digits = parsePhoneNumber(digits, country).nationalNumber;
  }
  return digits ? afterCode(new AsYouType().input(`+${getCountryCallingCode(country)}${digits}`), country) : '';
}

/** The number with its country code, such as "+77015896111", for checking and saving. */
const withCode = (number, country) => `+${getCountryCallingCode(country)}${number.replace(/\D/g, '')}`;

/** The country and the part after the code of a saved international number, such as "+7 701 589 6111". */
function split(value) {
  try {
    const phone = parsePhoneNumber(value);
    return phone.country
      ? { country: phone.country, number: afterCode(phone.formatInternational(), phone.country) }
      : { country: null, number: '' };
  } catch {
    return { country: null, number: '' };
  }
}

/**
 * A phone number as a country code, chosen from the list, plus the rest of the number after it. Gives
 * onChange the number in international format, such as "+7 701 123 4567", or '' when it is empty, and blocks
 * the form with a message while the number is not a valid one for the country.
 */
export default function PhoneInput({ label, value, onChange, required = false, defaultCountry }) {
  // Only the value the form starts with is split; after that this input is the one that sets it.
  const [initial] = useState(() => split(value));
  const [country, setCountry] = useState(initial.country ?? defaultCountry ?? browserCountry() ?? 'KZ');
  const [number, setNumber] = useState(initial.number);
  const [countryChosen, setCountryChosen] = useState(Boolean(initial.country));
  const inputRef = useRef(null);
  // The app starts over when its language changes, so the names are built once per language.
  const [countries] = useState(countriesWithCodes);

  // Until the user picks a code or types a number, the code follows the form's country, such as the practice's.
  useEffect(() => {
    if (defaultCountry && !countryChosen && !number) {
      setCountry(defaultCountry);
    }
  }, [defaultCountry, countryChosen, number]);

  const isValid = !number.trim() || isValidPhoneNumber(withCode(number, country));

  useEffect(() => {
    inputRef.current?.setCustomValidity(isValid ? '' : t('Enter a valid phone number for the chosen country.'));
  }, [isValid]);

  // Saves "+7 701 589 6111"; a number that is not valid yet is kept as typed, and the form will not submit.
  function emit(nextCountry, nextNumber) {
    const full = withCode(nextNumber, nextCountry);
    if (!nextNumber.trim()) {
      onChange('');
    } else if (isValidPhoneNumber(full)) {
      onChange(parsePhoneNumber(full).formatInternational());
    } else {
      onChange(`+${getCountryCallingCode(nextCountry)} ${nextNumber.trim()}`);
    }
  }

  return (
    <div className="field">
      <span className="field-label">{label}</span>
      <div className="phone-input">
        <select className="field-input phone-country" value={country} aria-label={t('{label}: country code', { label })}
                onChange={(event) => {
                  const nextCountry = event.target.value;
                  const formatted = formatAfterCode(number, nextCountry);
                  setCountry(nextCountry);
                  setCountryChosen(true);
                  setNumber(formatted);
                  emit(nextCountry, formatted);
                }}>
          {countries.map((option) => (
            <option key={option.isoCode} value={option.isoCode}>
              {flagOf(option.isoCode)} {option.name} +{option.code}
            </option>
          ))}
        </select>
        <input ref={inputRef} className="field-input" type="tel" autoComplete="tel-national" required={required}
               aria-label={t('{label}: number', { label })} aria-invalid={!isValid}
               placeholder={afterCode(getExampleNumber(country, examples)?.formatInternational() ?? '', country) || t('Number')}
               value={number}
               onChange={(event) => {
                 // Deleting is left alone, so backspace can remove a space the formatting added.
                 const typed = event.target.value;
                 const formatted = typed.length < number.length ? typed : formatAfterCode(typed, country);
                 setNumber(formatted);
                 emit(country, formatted);
               }} />
      </div>
      {!isValid && <span className="field-error">{t('Not a valid {country} number', { country: countryName(country) })}</span>}
    </div>
  );
}
