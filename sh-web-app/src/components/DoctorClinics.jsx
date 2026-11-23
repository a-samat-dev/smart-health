import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router';
import { clinicApi } from '../api/clinicApi';
import { tokenStorage } from '../api/tokenStorage';
import { formatDate } from '../utils/dates';
import ErrorMessage from './ErrorMessage';
import MembershipRequestItem from './MembershipRequestItem';
import StatusBadge from './StatusBadge';
import WorkingHoursEditor, { describeHours } from './WorkingHoursEditor';
import { t } from '../i18n';

/** One clinic the doctor works at: their hours there, which they can change, and leaving it. */
function Membership({ membership, onChanged, onLeft }) {
  const [editing, setEditing] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const { clinicAddress: address } = membership;

  async function leave() {
    setBusy(true);
    setError(null);
    try {
      await clinicApi.removeDoctor(membership.clinicId, membership.doctorId);
      onLeft(membership.clinicId);
    } catch (leaveError) {
      setError(leaveError);
      setBusy(false);
    }
  }

  return (
    <div className="panel">
      <div className="panel-header">
        <div>
          <h3 className="panel-title"><Link to={`/clinics/${membership.clinicId}`}>{membership.clinicName}</Link></h3>
          <p className="hint-flush">{address.street} {address.houseNumber}, {address.city}, {address.country}</p>
        </div>
        {membership.clinicStatus !== 'ACTIVE' && <StatusBadge status={membership.clinicStatus} />}
      </div>
      {editing
        ? (
          <WorkingHoursEditor membership={membership} onCancel={() => setEditing(false)}
                              onSave={async (hours) => {
                                onChanged(await clinicApi.updateWorkingHours(membership.clinicId, membership.doctorId, hours));
                                setEditing(false);
                              }} />
        )
        : (
          <dl className="details">
            <dt>{t('Your hours here')}</dt>
            <dd>{describeHours(membership)} ({membership.timeZone})</dd>
            <dt>{t('Joined')}</dt>
            <dd>{formatDate(membership.createdAt)}</dd>
          </dl>
        )}
      {!editing && !confirming && (
        <div className="actions">
          <button type="button" className="button button-secondary" onClick={() => setEditing(true)}>{t('Change hours')}</button>
          <button type="button" className="button button-secondary" onClick={() => setConfirming(true)}>{t('Leave clinic')}</button>
        </div>
      )}
      {confirming && (
        <div className="confirm">
          <p>{t('Leave {clinic}? Its admins are told, and patients can no longer book you there.', { clinic: membership.clinicName })}</p>
          <div className="actions">
            <button type="button" className="button button-danger" disabled={busy} onClick={leave}>
              {busy ? t('Leaving…') : t('Leave')}
            </button>
            <button type="button" className="button button-secondary" disabled={busy} onClick={() => setConfirming(false)}>
              {t('Stay')}
            </button>
          </div>
        </div>
      )}
      <ErrorMessage error={error} />
    </div>
  );
}

/**
 * The clinics the signed-in doctor works at, one at a time with a switcher, and the invitations and requests
 * waiting for an answer.
 */
export default function DoctorClinics() {
  const userId = tokenStorage.getUserId();
  const [memberships, setMemberships] = useState(null);
  const [requests, setRequests] = useState(null);
  const [selectedId, setSelectedId] = useState(null);
  const [error, setError] = useState(null);

  const load = useCallback(() => {
    clinicApi.getDoctorClinics(userId)
      .then((loaded) => {
        setMemberships(loaded);
        setSelectedId((current) => (loaded.some((m) => m.clinicId === current) ? current : loaded[0]?.clinicId ?? null));
      })
      .catch(setError);
    clinicApi.getRequests({ doctorId: userId, status: 'PENDING' }).then((page) => setRequests(page.items)).catch(setError);
  }, [userId]);

  useEffect(load, [load]);

  const selected = memberships?.find((membership) => membership.clinicId === selectedId);
  return (
    <>
      <div className="card-header">
        <div>
          <h2>{t('My clinics')}</h2>
          <p className="hint hint-flush">{t('Patients can book you at each clinic in the hours you set there.')}</p>
        </div>
        <Link to="/clinics" className="button button-secondary">{t('Find clinics to join')}</Link>
      </div>
      <ErrorMessage error={error} />
      {!memberships && !error && <p className="hint">{t('Loading your clinics…')}</p>}
      {memberships?.length === 0 && <p className="hint-flush">{t('You do not work at any clinic yet.')}</p>}
      {memberships?.length > 1 && (
        <div className="place-picker" role="group" aria-label={t('Clinic')}>
          {memberships.map((membership) => (
            <button key={membership.clinicId} type="button" aria-pressed={membership.clinicId === selectedId}
                    onClick={() => setSelectedId(membership.clinicId)}>
              {membership.clinicName}
              <small>{membership.clinicAddress.city}</small>
            </button>
          ))}
        </div>
      )}
      {selected && (
        <Membership key={selected.clinicId} membership={selected}
                    onChanged={(changed) => setMemberships(memberships.map((m) => (m.clinicId === changed.clinicId ? changed : m)))}
                    onLeft={load} />
      )}
      {requests?.length > 0 && (
        <>
          <h3 className="panel-title">{t('Waiting for an answer')}</h3>
          <ul className="item-list">
            {requests.map((request) => (
              <MembershipRequestItem key={request.id} request={request} side="doctor" onDecided={load} />
            ))}
          </ul>
        </>
      )}
    </>
  );
}
