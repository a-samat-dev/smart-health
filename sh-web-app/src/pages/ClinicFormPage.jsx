import { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router';
import { clinicApi } from '../api/clinicApi';
import { useAuth } from '../auth/AuthContext';
import CityInput from '../components/CityInput';
import CountrySelect from '../components/CountrySelect';
import ErrorMessage from '../components/ErrorMessage';
import FormField from '../components/FormField';
import PhoneInput from '../components/PhoneInput';
import { browserTimeZone, TIME_ZONES } from '../utils/dates';
import { loadLocations } from '../utils/locations';
import { t } from '../i18n';

const EMPTY_FORM = {
  name: '',
  description: '',
  country: '',
  city: '',
  street: '',
  houseNumber: '',
  contactEmail: '',
  contactPhone: '',
  website: '',
  timeZone: browserTimeZone,
};

const toForm = (clinic) => ({ ...clinic, ...clinic.address, website: clinic.website ?? '' });

const toRequest = (form) => ({
  name: form.name,
  description: form.description,
  address: { country: form.country, city: form.city, street: form.street, houseNumber: form.houseNumber },
  contactEmail: form.contactEmail,
  contactPhone: form.contactPhone,
  website: form.website.trim() || null,
  timeZone: form.timeZone,
});

/** Registering a clinic (/clinics/new), or editing one you manage (/clinics/:clinicId/edit). */
export default function ClinicFormPage() {
  const { clinicId } = useParams();
  const navigate = useNavigate();
  const { reloadProfile } = useAuth();
  const [form, setForm] = useState(clinicId ? null : EMPTY_FORM);
  const [locations, setLocations] = useState(null);
  const [error, setError] = useState(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    loadLocations().then(setLocations).catch(setError);
  }, []);

  useEffect(() => {
    if (!clinicId) return undefined;
    let current = true;
    clinicApi.getClinic(clinicId)
      .then((clinic) => current && setForm(toForm(clinic)))
      .catch((loadError) => current && setError(loadError));
    return () => {
      current = false;
    };
  }, [clinicId]);

  const update = (event) => setForm({ ...form, [event.target.name]: event.target.value });
  const countryCode = locations?.countries.find((country) => country.name === form?.country)?.isoCode;
  const cities = countryCode ? locations.citiesOf(countryCode) : [];

  async function handleSubmit(event) {
    event.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const saved = clinicId
        ? await clinicApi.updateClinic(clinicId, toRequest(form))
        : await clinicApi.createClinic(toRequest(form));
      // Creating a clinic makes you a clinic admin, which the menu shows.
      await reloadProfile();
      navigate(`/clinics/${saved.id}`, { replace: true });
    } catch (saveError) {
      setError(saveError);
      setSaving(false);
    }
  }

  if (!form) {
    return <section className="card">{error ? <ErrorMessage error={error} /> : <p className="hint">{t('Loading the clinic…')}</p>}</section>;
  }
  return (
    <section className="card">
      <h1>{clinicId ? t('Edit clinic') : t('Register a clinic')}</h1>
      {!clinicId && (
        <p className="hint hint-top">
          {t('You manage the clinic. An administrator approves it before patients can find it and specialists can join.')}
        </p>
      )}
      <form className="form" onSubmit={handleSubmit}>
        <fieldset className="fieldset">
          <legend>{t('About the clinic')}</legend>
          <FormField label={t('Name')} name="name" required maxLength={200} value={form.name} onChange={update} />
          <label className="field">
            <span className="field-label">{t('Description')}</span>
            <textarea className="field-input feedback-textarea" name="description" required maxLength={2000}
                      placeholder={t('What the clinic offers, its equipment, languages spoken…')}
                      value={form.description} onChange={update} />
          </label>
        </fieldset>
        <fieldset className="fieldset">
          <legend>{t('Address and contacts')}</legend>
          <div className="form-row">
            <CountrySelect countries={locations?.countries ?? []} value={form.country} required
                           onChange={(country) => setForm({ ...form, country: country?.name ?? '', city: '' })} />
            <CityInput cities={cities} value={form.city} required disabled={!form.country}
                       onChange={(city) => setForm({ ...form, city })} />
          </div>
          <div className="form-row form-row-wide-first">
            <FormField label={t('Street')} name="street" required maxLength={200} value={form.street} onChange={update} />
            <FormField label={t('House number')} name="houseNumber" required maxLength={20} value={form.houseNumber} onChange={update} />
          </div>
          <FormField label={t('Contact email')} name="contactEmail" type="email" required maxLength={255}
                     value={form.contactEmail} onChange={update} />
          <PhoneInput label={t('Contact phone')} required value={form.contactPhone} defaultCountry={countryCode}
                      onChange={(contactPhone) => setForm((current) => ({ ...current, contactPhone }))} />
          <FormField label={t('Website (optional)')} name="website" type="url" maxLength={300} placeholder="https://"
                     value={form.website} onChange={update} />
          <label className="field">
            <span className="field-label">{t("Time zone, for specialists' hours at the clinic")}</span>
            <select className="field-input" name="timeZone" value={form.timeZone} onChange={update}>
              {TIME_ZONES.map((zone) => <option key={zone} value={zone}>{zone}</option>)}
            </select>
          </label>
        </fieldset>
        <ErrorMessage error={error} />
        <div className="actions">
          <button type="submit" className="button" disabled={saving}>
            {saving ? t('Saving…') : clinicId ? t('Save') : t('Register clinic')}
          </button>
          <button type="button" className="button button-secondary" disabled={saving} onClick={() => navigate(-1)}>
            {t('Cancel')}
          </button>
        </div>
      </form>
    </section>
  );
}
