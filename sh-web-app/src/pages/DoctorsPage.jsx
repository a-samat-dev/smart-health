import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router';
import { doctorApi } from '../api/doctorApi';
import { tokenStorage } from '../api/tokenStorage';
import { useAuth } from '../auth/AuthContext';
import DoctorCard from '../components/DoctorCard';
import ErrorMessage from '../components/ErrorMessage';
import { flagOf } from '../utils/locations';
import { currentLanguage, plural, t } from '../i18n';

const FILTERS = ['name', 'specializationId', 'country', 'city'];

// How long typing in the name box pauses before the list is searched again.
const SEARCH_DELAY_MS = 300;

const englishCountryNames = new Intl.DisplayNames(['en'], { type: 'region' });

// The flag of a country from its English name, when the browser knows the name, such as 🇰🇿 for Kazakhstan.
const FLAGS = new Map(
  Array.from({ length: 26 * 26 }, (_, i) => String.fromCharCode(65 + Math.floor(i / 26), 65 + (i % 26)))
    .map((code) => [englishCountryNames.of(code), code])
    .filter(([name, code]) => name && name !== code),
);
const flagFor = (country) => (FLAGS.has(country) ? `${flagOf(FLAGS.get(country))} ` : '');

// Countries are saved by their English names; this shows one in the app's language.
const countryLabel = (country) => (FLAGS.has(country) && currentLanguage() !== 'en'
  ? new Intl.DisplayNames([currentLanguage()], { type: 'region' }).of(FLAGS.get(country)) ?? country
  : country);

/**
 * Doctors, searched by name and filtered by specialization, country and city. The filters and the page live in
 * the URL, so going back from a doctor's page or a booking returns to the same list.
 */
export default function DoctorsPage() {
  const { isPatient } = useAuth();
  const [searchParams, setSearchParams] = useSearchParams();
  const filters = Object.fromEntries(FILTERS.map((key) => [key, searchParams.get(key) ?? '']));
  const page = Number(searchParams.get('page') ?? 0);
  const [nameDraft, setNameDraft] = useState(filters.name);
  const [specializations, setSpecializations] = useState([]);
  const [locations, setLocations] = useState([]);
  const [doctors, setDoctors] = useState(null);
  const [error, setError] = useState(null);

  // A guardian booking for a dependent keeps ?patient={id} while filtering.
  const patient = searchParams.get('patient') ?? '';

  // Sets some filters and goes back to the first page, dropping empty values from the URL.
  const show = (changes) => setSearchParams(Object.fromEntries(
    Object.entries({ ...filters, page, patient, ...changes }).filter(([, value]) => value !== '' && value !== 0)), { replace: true });

  useEffect(() => {
    doctorApi.getSpecializations().then(setSpecializations).catch(setError);
    doctorApi.getLocations().then(setLocations).catch(setError);
  }, []);

  // Searches once typing pauses, rather than on every key.
  useEffect(() => {
    if (nameDraft.trim() === filters.name) {
      return undefined;
    }
    const timer = setTimeout(() => show({ name: nameDraft.trim(), page: 0 }), SEARCH_DELAY_MS);
    return () => clearTimeout(timer);
    // Only typing restarts the wait; the filters it reads are those of the moment it fires.
  }, [nameDraft]);

  const query = searchParams.toString();
  useEffect(() => {
    let current = true;
    setDoctors(null);
    setError(null);
    doctorApi.getDoctors({ ...filters, page })
      .then((loaded) => current && setDoctors(loaded))
      .catch((loadError) => current && setError(loadError));
    return () => {
      current = false;
    };
    // The query string holds every filter and the page, so it is all that has to be watched.
  }, [query]);

  const cities = locations.find((location) => location.country === filters.country)?.cities ?? [];
  const isFiltered = FILTERS.some((key) => filters[key]);

  function clearFilters() {
    setNameDraft('');
    setSearchParams(patient ? { patient } : {}, { replace: true });
  }

  return (
    <section className="card card-wide">
      <div className="card-header">
        <div>
          <h1>{t('Find a specialist')}</h1>
          <p className="hint-flush">
            {doctors
              ? isFiltered
                ? plural(doctors.totalItems, '{count} specialist matches', '{count} specialists match')
                : plural(doctors.totalItems, '{count} specialist', '{count} specialists')
              : ' '}
          </p>
        </div>
      </div>

      <div className="filters" role="search">
        <label className="field filter-name">
          <span className="field-label">{t('Name')}</span>
          <input className="field-input" type="search" placeholder={t('Search by first or last name')} value={nameDraft}
                 maxLength={100} onChange={(event) => setNameDraft(event.target.value)} />
        </label>
        <label className="field">
          <span className="field-label">{t('Specialization')}</span>
          <select className="field-input" value={filters.specializationId}
                  onChange={(event) => show({ specializationId: event.target.value, page: 0 })}>
            <option value="">{t('All specializations')}</option>
            {specializations.map((specialization) => (
              <option key={specialization.id} value={specialization.id}>{t(specialization.name)}</option>
            ))}
          </select>
        </label>
        <label className="field">
          <span className="field-label">{t('Country')}</span>
          <select className="field-input" value={filters.country}
                  onChange={(event) => show({ country: event.target.value, city: '', page: 0 })}>
            <option value="">{t('All countries')}</option>
            {filters.country && !locations.some((location) => location.country === filters.country) && (
              <option value={filters.country}>{filters.country}</option>
            )}
            {locations.map((location) => (
              <option key={location.country} value={location.country}>{flagFor(location.country)}{countryLabel(location.country)}</option>
            ))}
          </select>
        </label>
        <label className="field">
          <span className="field-label">{t('City')}</span>
          <select className="field-input" value={filters.city} disabled={!filters.country}
                  onChange={(event) => show({ city: event.target.value, page: 0 })}>
            <option value="">{filters.country ? t('All cities') : t('Choose a country first')}</option>
            {filters.city && !cities.includes(filters.city) && <option value={filters.city}>{filters.city}</option>}
            {cities.map((city) => <option key={city} value={city}>{city}</option>)}
          </select>
        </label>
        {isFiltered && (
          <button type="button" className="button button-ghost filter-clear" onClick={clearFilters}>{t('Clear filters')}</button>
        )}
      </div>

      <ErrorMessage error={error} />
      {!doctors && !error && <p className="hint">{t('Loading specialists…')}</p>}
      {doctors?.items.length === 0 && (
        <div className="empty-state">
          <p>{t('No specialists match these filters.')}</p>
          {isFiltered && <button type="button" className="link-button" onClick={clearFilters}>{t('Clear filters')}</button>}
        </div>
      )}
      {doctors?.items.length > 0 && (
        <>
          <div className="doctor-grid">
            {doctors.items.map((doctor) => (
              <DoctorCard key={doctor.userId} doctor={doctor} isYou={doctor.userId === tokenStorage.getUserId()}
                          canBook={isPatient} />
            ))}
          </div>
          {doctors.totalPages > 1 && (
            <div className="pager">
              <button type="button" className="button button-secondary" disabled={page === 0}
                      onClick={() => show({ page: page - 1 })}>{t('Previous')}</button>
              <span className="hint-flush">{t('Page {page} of {total}', { page: page + 1, total: doctors.totalPages })}</span>
              <button type="button" className="button button-secondary" disabled={page + 1 >= doctors.totalPages}
                      onClick={() => show({ page: page + 1 })}>{t('Next')}</button>
            </div>
          )}
        </>
      )}
    </section>
  );
}
