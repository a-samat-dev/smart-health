import { useCallback } from 'react';
import { Link } from 'react-router';
import { clinicApi } from '../api/clinicApi';
import { useAuth } from '../auth/AuthContext';
import ErrorMessage from '../components/ErrorMessage';
import StatusBadge from '../components/StatusBadge';
import { usePagedList } from '../utils/usePagedList';

/** The clinics you manage, whatever their status, and where to register one or to find clinics to join. */
export default function MyClinicsPage() {
  const { hasRole } = useAuth();
  const load = useCallback((page) => clinicApi.getClinics({ managed: true, page, size: 20 }), []);
  const list = usePagedList(load);

  return (
    <div className="stack">
      <section className="card">
        <div className="card-header">
          <div>
            <h1>My clinics</h1>
            <p className="hint-flush">Clinics you manage: their profile, doctors and requests to join</p>
          </div>
          <Link to="/clinics/new" className="button">Register a clinic</Link>
        </div>
        <ErrorMessage error={list.error} />
        {!list.items && !list.error && <p className="hint">Loading your clinics…</p>}
        {list.items?.length === 0 && (
          <div className="empty-state">
            <p>You do not manage any clinics.</p>
            <p className="hint-flush">Register one: an administrator approves it, and then you can invite doctors.</p>
          </div>
        )}
        {list.items?.length > 0 && (
          <ul className="item-list">
            {list.items.map((clinic) => (
              <li key={clinic.id} className="item">
                <div className="item-main">
                  <p className="item-title"><Link to={`/clinics/${clinic.id}`}>{clinic.name}</Link></p>
                  <p className="item-meta">
                    {clinic.address.city}, {clinic.address.country} · {clinic.doctorCount} {clinic.doctorCount === 1 ? 'doctor' : 'doctors'}
                  </p>
                </div>
                <StatusBadge status={clinic.status} />
              </li>
            ))}
          </ul>
        )}
        {list.hasMore && (
          <div className="pager">
            <button type="button" className="button button-secondary" disabled={list.loadingMore} onClick={list.loadMore}>
              {list.loadingMore ? 'Loading…' : 'Load more'}
            </button>
          </div>
        )}
      </section>
      {hasRole('DOCTOR') && (
        <section className="card">
          <div className="card-header">
            <div>
              <h2>Clinics you work at</h2>
              <p className="hint-flush">Your hours at each, invitations and your requests to join are on your profile.</p>
            </div>
            <div className="actions">
              <Link to="/profile#clinics" className="button button-secondary">Open my clinics</Link>
              <Link to="/clinics" className="button button-secondary">Find clinics</Link>
            </div>
          </div>
        </section>
      )}
    </div>
  );
}
