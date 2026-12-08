import { useEffect, useState } from 'react';
import { Link, useLocation, useParams } from 'react-router';
import { clinicApi } from '../api/clinicApi';
import { doctorApi } from '../api/doctorApi';
import { tokenStorage } from '../api/tokenStorage';
import { useAuth } from '../auth/AuthContext';
import Avatar from '../components/Avatar';
import ErrorMessage from '../components/ErrorMessage';
import LicenseCertificate from '../components/LicenseCertificate';
import Reviews from '../components/Reviews';
import { Stars } from '../components/StarRating';
import StatusActions from '../components/StatusActions';
import StatusBadge from '../components/StatusBadge';
import { describeHours } from '../components/WorkingHoursEditor';
import { browserTimeZone, DAYS_OF_WEEK, formatDatePart, formatDayOfWeek } from '../utils/dates';
import { t } from '../i18n';

/** For clinic admins: inviting the doctor to one of the active clinics they manage where the doctor does not work. */
function InviteToClinic({ doctor, clinicsOfDoctor }) {
  const [clinics, setClinics] = useState(null);
  const [clinicId, setClinicId] = useState('');
  const [sent, setSent] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    let current = true;
    clinicApi.getClinics({ managed: true, size: 100 })
      .then((page) => {
        if (!current) return;
        const open = page.items.filter((clinic) => clinic.status === 'ACTIVE'
          && !clinicsOfDoctor.some((membership) => membership.clinicId === clinic.id));
        setClinics(open);
        setClinicId(open[0]?.id ?? '');
      })
      .catch((loadError) => current && setError(loadError));
    return () => {
      current = false;
    };
  }, [clinicsOfDoctor]);

  async function invite(event) {
    event.preventDefault();
    setError(null);
    try {
      await clinicApi.createRequest(clinicId, doctor.userId, null);
      setSent(clinics.find((clinic) => clinic.id === clinicId).name);
    } catch (inviteError) {
      setError(inviteError);
    }
  }

  if (!clinics?.length) return error ? <ErrorMessage error={error} /> : null;
  return (
    <form className="panel form" onSubmit={invite}>
      <h2 className="panel-title">{t('Invite to your clinic')}</h2>
      {sent
        ? <p className="hint-flush">{t('Invitation sent from {clinic}. Dr. {name} is notified.', { clinic: sent, name: doctor.lastName })}</p>
        : (
          <div className="form-row form-row-wide-first">
            <label className="field">
              <span className="field-label">{t('Clinic')}</span>
              <select className="field-input" value={clinicId} onChange={(event) => setClinicId(event.target.value)}>
                {clinics.map((clinic) => <option key={clinic.id} value={clinic.id}>{clinic.name}</option>)}
              </select>
            </label>
            <button type="submit" className="button field-inline">{t('Invite')}</button>
          </div>
        )}
      <ErrorMessage error={error} />
    </form>
  );
}

/** Everything about one doctor: specializations, practice, clinics, contacts, working hours, license and reviews. */
export default function DoctorPage() {
  const { doctorId } = useParams();
  const location = useLocation();
  const [doctor, setDoctor] = useState(null);
  const [error, setError] = useState(null);
  const [clinics, setClinics] = useState([]);
  const [rating, setRating] = useState(null);
  const { hasRole, isPatient } = useAuth();
  const isYou = doctorId === tokenStorage.getUserId();
  // Administrators check and activate doctors here and remove reviews; they do not book or review them.
  const isAdmin = hasRole('ADMIN');
  // Back to the list the doctor was picked from, with its specialization and page.
  const backTo = location.state?.backTo ?? (isAdmin ? '/admin' : '/doctors');

  useEffect(() => {
    let current = true;
    setDoctor(null);
    setRating(null);
    setError(null);
    doctorApi.getDoctor(doctorId)
      .then((loaded) => current && setDoctor(loaded))
      .catch((loadError) => current && setError(loadError));
    clinicApi.getDoctorClinics(doctorId).then((loaded) => current && setClinics(loaded)).catch(() => {});
    return () => {
      current = false;
    };
  }, [doctorId]);

  if (!doctor) {
    return (
      <section className="card card-wide">
        {error
          ? (
            <>
              <ErrorMessage error={error} />
              <p className="hint"><Link to={backTo}>{t('Back to the specialists')}</Link></p>
            </>
          )
          : <p className="hint">{t("Loading the specialist's profile…")}</p>}
      </section>
    );
  }

  const { address, workingHours } = doctor;
  return (
    <section className="card card-wide">
      <div className="doctor-hero">
        <Avatar userId={doctor.userId} firstName={doctor.firstName} lastName={doctor.lastName} large />
        <div className="doctor-hero-text">
          <h1>{t('Dr. {name}', { name: `${doctor.firstName} ${doctor.lastName}` })}</h1>
          <p className="hint-flush">{address.city}, {address.country}</p>
          <div className="actions">
            {doctor.status !== 'ACTIVE' && <StatusBadge status={doctor.status} />}
            {rating && <Stars value={rating.average} count={rating.count} />}
          </div>
          <div className="chips chips-static">
            {doctor.specializations.map((specialization) => (
              <span key={specialization.id} className="chip">{t(specialization.name)}</span>
            ))}
          </div>
        </div>
        <div className="actions doctor-hero-actions">
          {isAdmin && (
            <StatusActions status={doctor.status}
                           onSetStatus={async (status) => setDoctor(await doctorApi.updateStatus(doctor.userId, status))} />
          )}
          {isYou && <Link to="/doctor-profile/edit" className="button button-secondary">{t('Edit specialist profile')}</Link>}
          {!isYou && isPatient && <Link to={`/doctors/${doctor.userId}/book`} className="button">{t('Book an appointment')}</Link>}
          <Link to={backTo} className="button button-secondary">{t('Back')}</Link>
        </div>
      </div>

      <div className="doctor-page-grid">
        <div className="doctor-page-column">
          <section className="panel" aria-labelledby="practice-heading">
            <h2 id="practice-heading" className="panel-title">{t('Practice and contacts')}</h2>
            <dl className="details">
              <dt>{t('Address')}</dt>
              <dd>{address.street} {address.houseNumber}<br />{address.city}, {address.country}</dd>
              <dt>{t('Email')}</dt>
              <dd><a href={`mailto:${doctor.contactEmail}`}>{doctor.contactEmail}</a></dd>
              <dt>{t('Phone')}</dt>
              <dd><a href={`tel:${doctor.contactPhone.replace(/[^+\d]/g, '')}`}>{doctor.contactPhone}</a></dd>
            </dl>
          </section>

          {clinics.length > 0 && (
            <section className="panel" aria-labelledby="clinics-heading">
              <h2 id="clinics-heading" className="panel-title">{t('Also sees patients at')}</h2>
              <ul className="item-list">
                {clinics.map((membership) => (
                  <li key={membership.clinicId} className="item">
                    <div className="item-main">
                      <p className="item-title"><Link to={`/clinics/${membership.clinicId}`}>{membership.clinicName}</Link></p>
                      <p className="item-meta">{membership.clinicAddress.street} {membership.clinicAddress.houseNumber}, {membership.clinicAddress.city}</p>
                      <p className="item-meta">{describeHours(membership)}</p>
                    </div>
                    {!isYou && isPatient && membership.clinicStatus === 'ACTIVE' && (
                      <Link to={`/doctors/${doctor.userId}/book?clinic=${membership.clinicId}`} className="button button-secondary">
                        {t('Book here')}
                      </Link>
                    )}
                  </li>
                ))}
              </ul>
            </section>
          )}

          {!isYou && hasRole('CLINIC_ADMIN') && doctor.status === 'ACTIVE' && (
            <InviteToClinic doctor={doctor} clinicsOfDoctor={clinics} />
          )}

          <section className="panel" aria-labelledby="hours-heading">
            <h2 id="hours-heading" className="panel-title">{t('Hours at their own practice')}</h2>
            <ul className="week-hours">
              {DAYS_OF_WEEK.map((day) => {
                const isDayOff = doctor.daysOff.includes(day);
                return (
                  <li key={day} className={isDayOff ? 'week-hours-off' : undefined}>
                    <span>{formatDayOfWeek(day)}</span>
                    <span>{isDayOff ? t('Day off') : `${workingHours.start} – ${workingHours.end}`}</span>
                  </li>
                );
              })}
            </ul>
            {doctor.timeZone !== browserTimeZone && (
              <p className="hint">{t("Hours are in the specialist's time zone, {zone}.", { zone: doctor.timeZone })}</p>
            )}
          </section>

          <p className="hint-flush">
            {t('On Smart Health since {date}', { date: formatDatePart(new Date(doctor.createdAt), { month: 'long', year: 'numeric' }) })}
          </p>
        </div>

        <LicenseCertificate doctor={doctor} />
      </div>

      {doctor.status === 'ACTIVE' && (
        <Reviews about={{ doctorId: doctor.userId }} name={t('Dr. {name}', { name: doctor.lastName })} canReview={!isYou && isPatient} canModerate={isAdmin}
                 onRating={setRating} />
      )}
    </section>
  );
}
