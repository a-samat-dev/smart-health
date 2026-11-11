import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { clinicApi } from '../api/clinicApi';
import { feedbackApi } from '../api/feedbackApi';
import { useAuth } from '../auth/AuthContext';
import ErrorMessage from '../components/ErrorMessage';
import { Stars } from '../components/StarRating';

const SEARCH_DELAY_MS = 300;

/** A clinic in the list; the whole card opens its page. */
function ClinicCard({ clinic }) {
  const [rating, setRating] = useState(null);

  useEffect(() => {
    let current = true;
    feedbackApi.getClinicRating(clinic.id).then((loaded) => current && setRating(loaded)).catch(() => {});
    return () => {
      current = false;
    };
  }, [clinic.id]);

  return (
    <Link to={`/clinics/${clinic.id}`} className="clinic-card">
      <span className="clinic-mark" aria-hidden="true">{clinic.name.charAt(0)}</span>
      <h2>{clinic.name}</h2>
      <span className="doctor-meta">{clinic.address.city}, {clinic.address.country}</span>
      {rating && <Stars value={rating.average} count={rating.count} />}
      <span className="doctor-meta">{clinic.doctorCount} {clinic.doctorCount === 1 ? 'doctor' : 'doctors'}</span>
    </Link>
  );
}

/** Active clinics, searched by name and city. */
export default function ClinicsPage() {
  const { hasRole } = useAuth();
  const [nameDraft, setNameDraft] = useState('');
  const [cityDraft, setCityDraft] = useState('');
  const [filters, setFilters] = useState({ name: '', city: '' });
  const [page, setPage] = useState(0);
  const [clinics, setClinics] = useState(null);
  const [error, setError] = useState(null);

  // Searches once typing pauses, rather than on every key.
  useEffect(() => {
    const timer = setTimeout(() => {
      setFilters({ name: nameDraft.trim(), city: cityDraft.trim() });
      setPage(0);
    }, SEARCH_DELAY_MS);
    return () => clearTimeout(timer);
  }, [nameDraft, cityDraft]);

  useEffect(() => {
    let current = true;
    setClinics(null);
    setError(null);
    clinicApi.getClinics({ ...filters, page })
      .then((loaded) => current && setClinics(loaded))
      .catch((loadError) => current && setError(loadError));
    return () => {
      current = false;
    };
  }, [filters, page]);

  return (
    <section className="card card-wide">
      <div className="card-header">
        <div>
          <h1>Clinics</h1>
          <p className="hint-flush">
            {clinics ? `${clinics.totalItems} ${clinics.totalItems === 1 ? 'clinic' : 'clinics'}` : ' '}
            {hasRole('DOCTOR') && ' · Open a clinic to ask to join it'}
          </p>
        </div>
        {!hasRole('ADMIN') && <Link to="/clinics/new" className="button button-secondary">Register a clinic</Link>}
      </div>

      <div className="filters" role="search">
        <label className="field filter-name">
          <span className="field-label">Name</span>
          <input className="field-input" type="search" placeholder="Search by name" value={nameDraft} maxLength={100}
                 onChange={(event) => setNameDraft(event.target.value)} />
        </label>
        <label className="field">
          <span className="field-label">City</span>
          <input className="field-input" type="search" placeholder="Any city" value={cityDraft} maxLength={100}
                 onChange={(event) => setCityDraft(event.target.value)} />
        </label>
      </div>

      <ErrorMessage error={error} />
      {!clinics && !error && <p className="hint">Loading clinics…</p>}
      {clinics?.items.length === 0 && <p className="empty-state">No clinics match.</p>}
      {clinics?.items.length > 0 && (
        <div className="clinic-grid">
          {clinics.items.map((clinic) => <ClinicCard key={clinic.id} clinic={clinic} />)}
        </div>
      )}
      {clinics?.totalPages > 1 && (
        <div className="pager">
          <button type="button" className="button button-secondary" disabled={page === 0} onClick={() => setPage(page - 1)}>
            Previous
          </button>
          <span className="hint-flush">Page {page + 1} of {clinics.totalPages}</span>
          <button type="button" className="button button-secondary" disabled={page + 1 >= clinics.totalPages}
                  onClick={() => setPage(page + 1)}>Next</button>
        </div>
      )}
    </section>
  );
}
