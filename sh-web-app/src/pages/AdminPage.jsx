import { useCallback, useState } from 'react';
import { Link } from 'react-router';
import { clinicApi } from '../api/clinicApi';
import { doctorApi } from '../api/doctorApi';
import ErrorMessage from '../components/ErrorMessage';
import StatusActions from '../components/StatusActions';
import StatusBadge from '../components/StatusBadge';
import { doctorPath } from '../utils/doctors';
import { usePagedList } from '../utils/usePagedList';
import { t } from '../i18n';

const STATUSES = [['PENDING', 'Activation requests'], ['ACTIVE', 'Active'], ['INACTIVE', 'Deactivated']];

const EMPTY = {
  PENDING: 'No requests waiting.',
  ACTIVE: 'None active.',
  INACTIVE: 'None deactivated.',
};

/** Opens a doctor's license PDF in a new tab, for checking it before activating them. */
async function openLicense(userId) {
  const url = URL.createObjectURL(await doctorApi.getLicenseFile(userId));
  window.open(url, '_blank', 'noopener');
  setTimeout(() => URL.revokeObjectURL(url), 60 * 1000);
}

/** A doctor or clinic in a list, with the buttons that change its status. */
function ModeratedItem({ title, meta, status, onSetStatus, extra }) {
  return (
    <li className="item">
      <div className="item-main">
        <p className="item-title">{title}</p>
        <p className="item-meta">{meta}</p>
        {extra}
      </div>
      <div className="actions">
        <StatusBadge status={status} />
        <StatusActions status={status} onSetStatus={onSetStatus} />
      </div>
    </li>
  );
}

/** The clinics or doctors with one status, a page at a time. Changing one's status moves it out of the list. */
function ModeratedList({ title, status, load, idOf, renderItem }) {
  const list = usePagedList(load, idOf);

  return (
    <section className="panel" aria-label={title}>
      <h2 className="panel-title">{title} {list.items && <span className="count">{list.totalItems}</span>}</h2>
      <ErrorMessage error={list.error} />
      {!list.items && !list.error && <p className="hint">{t('Loading…')}</p>}
      {list.items?.length === 0 && <p className="hint-flush">{t(EMPTY[status])}</p>}
      {list.items?.length > 0 && <ul className="item-list">{list.items.map((item) => renderItem(item, list))}</ul>}
      {list.hasMore && (
        <div className="pager">
          <button type="button" className="button button-secondary" disabled={list.loadingMore} onClick={list.loadMore}>
            {list.loadingMore ? t('Loading…') : t('Load more')}
          </button>
        </div>
      )}
    </section>
  );
}

/**
 * For administrators: the clinics and doctors waiting to be activated, which they activate or reject, and the
 * active and deactivated ones, which they deactivate or reactivate.
 */
export default function AdminPage() {
  const [status, setStatus] = useState('PENDING');
  const loadClinics = useCallback((page) => clinicApi.getClinics({ status, page, size: 20 }), [status]);
  const loadDoctors = useCallback((page) => doctorApi.getDoctors({ status, page, size: 20 }), [status]);

  return (
    <section className="card card-wide">
      <div className="card-header">
        <div>
          <h1>{t('Activation requests')}</h1>
          <p className="hint-flush">
            {t('New clinics and specialists stay hidden from patients until you activate them. Rejecting or deactivating hides them; their admins or the specialist are notified either way.')}
          </p>
        </div>
      </div>
      <div className="filters">
        <div className="segmented" role="group" aria-label={t('Status')}>
          {STATUSES.map(([value, label]) => (
            <button key={value} type="button" aria-pressed={status === value} onClick={() => setStatus(value)}>{t(label)}</button>
          ))}
        </div>
      </div>

      <ModeratedList title={t('Clinics')} status={status} load={loadClinics} idOf={(clinic) => clinic.id}
                     renderItem={(clinic, list) => (
                       <ModeratedItem key={clinic.id} status={clinic.status}
                                      title={<Link to={`/clinics/${clinic.id}`}>{clinic.name}</Link>}
                                      meta={`${clinic.address.city}, ${clinic.address.country} · ${clinic.contactEmail}`}
                                      extra={<p className="description">{clinic.description}</p>}
                                      onSetStatus={async (next) => {
                                        await clinicApi.updateStatus(clinic.id, next);
                                        list.removed(clinic.id);
                                      }} />
                     )} />

      <ModeratedList title={t('Specialists')} status={status} load={loadDoctors} idOf={(doctor) => doctor.userId}
                     renderItem={(doctor, list) => (
                       <ModeratedItem key={doctor.userId} status={doctor.status}
                                      title={<Link to={doctorPath(doctor.userId)}>{t('Dr. {name}', { name: `${doctor.firstName} ${doctor.lastName}` })}</Link>}
                                      meta={`${doctor.specializations.map((s) => t(s.name)).join(', ')} · ${doctor.address.city}, ${doctor.address.country} · ${t('license {number}', { number: doctor.licenseNumber })}`}
                                      extra={<button type="button" className="link-button" onClick={() => openLicense(doctor.userId)}>{t('View license')}</button>}
                                      onSetStatus={async (next) => {
                                        await doctorApi.updateStatus(doctor.userId, next);
                                        list.removed(doctor.userId);
                                      }} />
                     )} />
    </section>
  );
}
