import { useState } from 'react';
import { Link } from 'react-router';
import { clinicApi } from '../api/clinicApi';
import { formatDate } from '../utils/dates';
import { doctorPath } from '../utils/doctors';
import ErrorMessage from './ErrorMessage';
import { t } from '../i18n';

const REQUEST_STATUSES = { ACCEPTED: 'accepted', DECLINED: 'declined', CANCELLED: 'cancelled' };

/**
 * A request between a clinic and a doctor, seen by one side (side is "clinic" or "doctor"). The side that was
 * asked accepts or declines; the side that asked can cancel while it is pending.
 */
export default function MembershipRequestItem({ request, side, onDecided }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const askedByClinic = request.direction === 'INVITATION';
  const isAsked = askedByClinic ? side === 'doctor' : side === 'clinic';

  async function decide(status) {
    setBusy(true);
    setError(null);
    try {
      onDecided(await clinicApi.decideRequest(request.id, status));
    } catch (decideError) {
      setError(decideError);
      setBusy(false);
    }
  }

  const title = side === 'clinic'
    ? <>{askedByClinic && `${t('Invited')} `}<Link to={doctorPath(request.doctorId)}>{t('Dr. {name}', { name: request.doctorName })}</Link>{!askedByClinic && ` ${t('asks to join')}`}</>
    : <><Link to={`/clinics/${request.clinicId}`}>{request.clinicName}</Link>{askedByClinic ? ` ${t('invites you to join')}` : `: ${t('you asked to join')}`}</>;

  return (
    <li className="item">
      <div className="item-main">
        <p className="item-title">{title}</p>
        <p className="item-meta">
          {formatDate(request.createdAt)}
          {request.status !== 'PENDING' && ` · ${t(REQUEST_STATUSES[request.status] ?? request.status.toLowerCase())}`}
        </p>
        {request.message && <p className="feedback-text">“{request.message}”</p>}
        <ErrorMessage error={error} />
      </div>
      {request.status === 'PENDING' && (
        <div className="actions">
          {isAsked
            ? (
              <>
                <button type="button" className="button" disabled={busy} onClick={() => decide('ACCEPTED')}>{t('Accept')}</button>
                <button type="button" className="button button-secondary" disabled={busy} onClick={() => decide('DECLINED')}>
                  {t('Decline')}
                </button>
              </>
            )
            : (
              <button type="button" className="button button-secondary" disabled={busy} onClick={() => decide('CANCELLED')}>
                {askedByClinic ? t('Withdraw invitation') : t('Cancel request')}
              </button>
            )}
        </div>
      )}
    </li>
  );
}
