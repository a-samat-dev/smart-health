import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';
import { clinicApi } from '../api/clinicApi';
import { doctorApi } from '../api/doctorApi';
import { tokenStorage } from '../api/tokenStorage';
import { useAuth } from '../auth/AuthContext';
import Avatar from '../components/Avatar';
import ErrorMessage from '../components/ErrorMessage';
import MembershipRequestItem from '../components/MembershipRequestItem';
import Reviews from '../components/Reviews';
import { Stars } from '../components/StarRating';
import StatusActions from '../components/StatusActions';
import StatusBadge from '../components/StatusBadge';
import WorkingHoursEditor, { describeHours } from '../components/WorkingHoursEditor';
import { doctorPath } from '../utils/doctors';
import { t } from '../i18n';

/** A doctor at the clinic. Its admins change the doctor's hours there or remove them; patients book them here. */
function ClinicDoctor({ clinic, membership, isManager, canBook, onChanged, onRemoved }) {
  const userId = tokenStorage.getUserId();
  const [editing, setEditing] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [firstName, ...lastNames] = membership.doctorName.split(' ');
  const isYou = membership.doctorId === userId;

  async function remove() {
    setBusy(true);
    setError(null);
    try {
      await clinicApi.removeDoctor(clinic.id, membership.doctorId);
      onRemoved(membership.doctorId);
    } catch (removeError) {
      setError(removeError);
      setBusy(false);
    }
  }

  return (
    <li className="item">
      <div className="feedback-header item-main">
        <Avatar userId={membership.doctorId} firstName={firstName} lastName={lastNames.join(' ') || ' '} />
        <div className="feedback-who">
          <Link to={doctorPath(membership.doctorId)} className="feedback-name">{t('Dr. {name}', { name: membership.doctorName })}</Link>
          <span className="feedback-date">{membership.specializations.split(', ').map((name) => t(name)).join(', ')}</span>
          <span className="feedback-date">{describeHours(membership)}</span>
        </div>
      </div>
      <div className="actions">
        {clinic.status === 'ACTIVE' && !isYou && canBook && (
          <Link to={`/doctors/${membership.doctorId}/book?clinic=${clinic.id}`} className="button">{t('Book here')}</Link>
        )}
        {isYou && <Link to="/profile#clinics" className="button button-secondary">{t('Your hours here')}</Link>}
        {isManager && !editing && !confirming && (
          <>
            <button type="button" className="button button-secondary" onClick={() => setEditing(true)}>{t('Edit hours')}</button>
            <button type="button" className="button button-secondary" onClick={() => setConfirming(true)}>{t('Remove')}</button>
          </>
        )}
      </div>
      {editing && (
        <div className="item-main">
          <WorkingHoursEditor membership={membership} onCancel={() => setEditing(false)}
                              onSave={async (hours) => {
                                onChanged(await clinicApi.updateWorkingHours(clinic.id, membership.doctorId, hours));
                                setEditing(false);
                              }} />
        </div>
      )}
      {confirming && (
        <div className="confirm item-main">
          <p>{t('Remove Dr. {name} from {clinic}? They are told, and patients can no longer book them here.', { name: membership.doctorName, clinic: clinic.name })}</p>
          <div className="actions">
            <button type="button" className="button button-danger" disabled={busy} onClick={remove}>
              {busy ? t('Removing…') : t('Remove')}
            </button>
            <button type="button" className="button button-secondary" disabled={busy} onClick={() => setConfirming(false)}>
              {t('Keep')}
            </button>
          </div>
        </div>
      )}
      <ErrorMessage error={error} />
    </li>
  );
}

/** For the clinic's admins: requests waiting for an answer, and inviting doctors found by name. */
function ManageRequests({ clinic, members, onJoined }) {
  const [requests, setRequests] = useState(null);
  const [error, setError] = useState(null);
  const [search, setSearch] = useState('');
  const [found, setFound] = useState(null);
  const [invited, setInvited] = useState([]);

  const load = useCallback(() => {
    clinicApi.getRequests({ clinicId: clinic.id, status: 'PENDING' })
      .then((page) => setRequests(page.items))
      .catch(setError);
  }, [clinic.id]);

  useEffect(load, [load]);

  async function find(event) {
    event.preventDefault();
    setError(null);
    try {
      setFound((await doctorApi.getDoctors({ name: search.trim(), size: 8 })).items);
    } catch (findError) {
      setError(findError);
    }
  }

  async function invite(doctorId) {
    setError(null);
    try {
      await clinicApi.createRequest(clinic.id, doctorId, null);
      setInvited([...invited, doctorId]);
      load();
    } catch (inviteError) {
      setError(inviteError);
    }
  }

  const pendingDoctorIds = (requests ?? []).map((request) => request.doctorId);
  return (
    <section className="panel" aria-labelledby="manage-heading">
      <h2 id="manage-heading" className="panel-title">{t('Requests')}</h2>
      {clinic.status !== 'ACTIVE' && (
        <p className="hint">{t('Specialists can join once an administrator approves the clinic.')}</p>
      )}
      {requests?.length === 0 && <p className="hint-flush">{t('No requests waiting for an answer.')}</p>}
      {requests?.length > 0 && (
        <ul className="item-list">
          {requests.map((request) => (
            <MembershipRequestItem key={request.id} request={request} side="clinic"
                                   onDecided={(decided) => {
                                     load();
                                     if (decided.status === 'ACCEPTED') onJoined();
                                   }} />
          ))}
        </ul>
      )}

      {clinic.status === 'ACTIVE' && (
        <>
          <h3 className="panel-title">{t('Invite a specialist')}</h3>
          <form className="form-row form-row-wide-first" onSubmit={find}>
            <label className="field">
              <span className="field-label">{t("Specialist's name")}</span>
              <input className="field-input" type="search" required value={search} maxLength={100}
                     placeholder={t('Such as Nurlanova')} onChange={(event) => setSearch(event.target.value)} />
            </label>
            <button type="submit" className="button button-secondary field-inline">{t('Search')}</button>
          </form>
          {found?.length === 0 && <p className="hint-flush">{t('No specialists found.')}</p>}
          {found?.length > 0 && (
            <ul className="item-list">
              {found.map((doctor) => {
                const isMember = members.some((member) => member.doctorId === doctor.userId);
                const isPending = pendingDoctorIds.includes(doctor.userId) || invited.includes(doctor.userId);
                return (
                  <li key={doctor.userId} className="item">
                    <div className="item-main">
                      <p className="item-title"><Link to={doctorPath(doctor.userId)}>{t('Dr. {name}', { name: `${doctor.firstName} ${doctor.lastName}` })}</Link></p>
                      <p className="item-meta">
                        {doctor.specializations.map((s) => t(s.name)).join(', ')} · {doctor.address.city}
                      </p>
                    </div>
                    {isMember && <span className="hint-flush">{t('Works here')}</span>}
                    {!isMember && isPending && <span className="hint-flush">{t('Invited')}</span>}
                    {!isMember && !isPending && (
                      <button type="button" className="button" onClick={() => invite(doctor.userId)}>{t('Invite')}</button>
                    )}
                  </li>
                );
              })}
            </ul>
          )}
        </>
      )}
      <ErrorMessage error={error} />
    </section>
  );
}

/** For a doctor who does not work here: asking to join, or answering the clinic's invitation. */
function JoinClinic({ clinic, onJoined }) {
  const userId = tokenStorage.getUserId();
  const [pending, setPending] = useState(undefined);
  const [message, setMessage] = useState('');
  const [asking, setAsking] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  useEffect(() => {
    let current = true;
    clinicApi.getRequests({ doctorId: userId, status: 'PENDING' })
      .then((page) => current && setPending(page.items.find((request) => request.clinicId === clinic.id) ?? null))
      .catch((loadError) => current && setError(loadError));
    return () => {
      current = false;
    };
  }, [clinic.id, userId]);

  async function ask(event) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      setPending(await clinicApi.createRequest(clinic.id, userId, message.trim() || null));
      setAsking(false);
    } catch (askError) {
      setError(askError);
    } finally {
      setBusy(false);
    }
  }

  if (pending === undefined) return null;
  return (
    <div className="panel">
      {pending
        ? (
          <ul className="item-list">
            <MembershipRequestItem request={pending} side="doctor"
                                   onDecided={(decided) => {
                                     setPending(null);
                                     if (decided.status === 'ACCEPTED') onJoined();
                                   }} />
          </ul>
        )
        : asking
          ? (
            <form className="form" onSubmit={ask}>
              <label className="field">
                <span className="field-label">{t('A note for {clinic} (optional)', { clinic: clinic.name })}</span>
                <textarea className="field-input" rows={3} maxLength={500} value={message}
                          placeholder={t('Your experience, the hours you could work there…')}
                          onChange={(event) => setMessage(event.target.value)} />
              </label>
              <div className="actions">
                <button type="submit" className="button" disabled={busy}>{busy ? t('Sending…') : t('Send request')}</button>
                <button type="button" className="button button-secondary" disabled={busy} onClick={() => setAsking(false)}>
                  {t('Cancel')}
                </button>
              </div>
            </form>
          )
          : (
            <div className="panel-header">
              <p className="hint-flush">{t('Work at {clinic}? Its admins accept or decline your request.', { clinic: clinic.name })}</p>
              <button type="button" className="button" onClick={() => setAsking(true)}>{t('Ask to join')}</button>
            </div>
          )}
      <ErrorMessage error={error} />
    </div>
  );
}

/** A clinic's profile, doctors and reviews; its admins manage it here, and administrators approve it. */
export default function ClinicPage() {
  const { clinicId } = useParams();
  const { hasRole, isPatient } = useAuth();
  const userId = tokenStorage.getUserId();
  const [clinic, setClinic] = useState(null);
  const [doctors, setDoctors] = useState(null);
  const [rating, setRating] = useState(null);
  const [error, setError] = useState(null);

  const loadDoctors = useCallback(() => {
    clinicApi.getClinicDoctors(clinicId).then(setDoctors).catch(setError);
  }, [clinicId]);

  useEffect(() => {
    let current = true;
    setClinic(null);
    setRating(null);
    setError(null);
    clinicApi.getClinic(clinicId)
      .then((loaded) => current && setClinic(loaded))
      .catch((loadError) => current && setError(loadError));
    loadDoctors();
    return () => {
      current = false;
    };
  }, [clinicId, loadDoctors]);

  if (!clinic) {
    return (
      <section className="card card-wide">
        {error ? <><ErrorMessage error={error} /><p className="hint"><Link to="/clinics">{t('Back to clinics')}</Link></p></> : <p className="hint">{t('Loading the clinic…')}</p>}
      </section>
    );
  }

  const isManager = clinic.adminIds.includes(userId);
  // Administrators check and activate clinics here, and manage every clinic as its admins do; they do not book
  // or review. A clinic admin manages only their own clinics.
  const isAdmin = hasRole('ADMIN');
  const canManage = isManager || isAdmin;
  const isMember = doctors?.some((member) => member.doctorId === userId);
  const { address } = clinic;
  return (
    <section className="card card-wide">
      <div className="doctor-hero">
        <span className="clinic-mark avatar-large" aria-hidden="true">{clinic.name.charAt(0)}</span>
        <div className="doctor-hero-text">
          <h1>{clinic.name}</h1>
          <p className="hint-flush">{address.city}, {address.country}</p>
          <div className="actions">
            {clinic.status !== 'ACTIVE' && <StatusBadge status={clinic.status} />}
            {rating && <Stars value={rating.average} count={rating.count} />}
          </div>
        </div>
        <div className="actions doctor-hero-actions">
          {canManage && <Link to={`/clinics/${clinic.id}/edit`} className="button button-secondary">{t('Edit clinic')}</Link>}
          {isAdmin && (
            <StatusActions status={clinic.status}
                           onSetStatus={async (status) => setClinic(await clinicApi.updateStatus(clinicId, status))} />
          )}
          {isAdmin
            ? <Link to="/admin" className="button button-secondary">{t('Activation requests')}</Link>
            : <Link to="/clinics" className="button button-secondary">{t('All clinics')}</Link>}
        </div>
      </div>

      {hasRole('DOCTOR') && !isMember && doctors && clinic.status === 'ACTIVE' && (
        <JoinClinic clinic={clinic} onJoined={loadDoctors} />
      )}

      <div className="doctor-page-grid">
        <div className="doctor-page-column">
          <section className="panel" aria-labelledby="about-heading">
            <h2 id="about-heading" className="panel-title">{t('About')}</h2>
            <p className="description">{clinic.description}</p>
          </section>
          <section className="panel" aria-labelledby="contacts-heading">
            <h2 id="contacts-heading" className="panel-title">{t('Address and contacts')}</h2>
            <dl className="details">
              <dt>{t('Address')}</dt>
              <dd>{address.street} {address.houseNumber}<br />{address.city}, {address.country}</dd>
              <dt>{t('Email')}</dt>
              <dd><a href={`mailto:${clinic.contactEmail}`}>{clinic.contactEmail}</a></dd>
              <dt>{t('Phone')}</dt>
              <dd><a href={`tel:${clinic.contactPhone.replace(/[^+\d]/g, '')}`}>{clinic.contactPhone}</a></dd>
              {clinic.website && (
                <>
                  <dt>{t('Website')}</dt>
                  <dd><a href={clinic.website} target="_blank" rel="noopener noreferrer">{clinic.website}</a></dd>
                </>
              )}
              <dt>{t('Time zone')}</dt>
              <dd>{clinic.timeZone}</dd>
            </dl>
          </section>
        </div>

        <section className="panel" aria-labelledby="doctors-heading">
          <h2 id="doctors-heading" className="panel-title">
            {t('Specialists')} {doctors && <span className="count">{doctors.length}</span>}
          </h2>
          {!doctors && <p className="hint">{t('Loading specialists…')}</p>}
          {doctors?.length === 0 && <p className="hint-flush">{t('No specialists work here yet.')}</p>}
          {doctors?.length > 0 && (
            <ul className="item-list">
              {doctors.map((membership) => (
                <ClinicDoctor key={membership.doctorId} clinic={clinic} membership={membership} isManager={canManage}
                              canBook={isPatient}
                              onChanged={(changed) => setDoctors(doctors.map((d) => (d.doctorId === changed.doctorId ? changed : d)))}
                              onRemoved={(doctorId) => setDoctors(doctors.filter((d) => d.doctorId !== doctorId))} />
              ))}
            </ul>
          )}
        </section>
      </div>

      {canManage && doctors && <ManageRequests clinic={clinic} members={doctors} onJoined={loadDoctors} />}

      {clinic.status === 'ACTIVE' && <Reviews about={{ clinicId: clinic.id }} name={clinic.name} canReview={!isManager && isPatient}
                                                    canModerate={isAdmin}
                                                    onRating={setRating} />}
    </section>
  );
}
