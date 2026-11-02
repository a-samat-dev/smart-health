import { useEffect, useState } from 'react';
import { Link, useLocation, useParams } from 'react-router';
import { doctorApi } from '../api/doctorApi';
import { tokenStorage } from '../api/tokenStorage';
import Avatar from '../components/Avatar';
import DoctorFeedback from '../components/DoctorFeedback';
import ErrorMessage from '../components/ErrorMessage';
import LicenseCertificate from '../components/LicenseCertificate';
import { browserTimeZone, DAYS_OF_WEEK, formatDayOfWeek } from '../utils/dates';

/** Everything about one doctor: specializations, practice, contacts, working hours and license. */
export default function DoctorPage() {
  const { doctorId } = useParams();
  const location = useLocation();
  const [doctor, setDoctor] = useState(null);
  const [error, setError] = useState(null);
  const isYou = doctorId === tokenStorage.getUserId();
  // Back to the list the doctor was picked from, with its specialization and page.
  const backTo = location.state?.backTo ?? '/doctors';

  useEffect(() => {
    let current = true;
    setDoctor(null);
    setError(null);
    doctorApi.getDoctor(doctorId)
      .then((loaded) => current && setDoctor(loaded))
      .catch((loadError) => current && setError(loadError));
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
              <p className="hint"><Link to={backTo}>Back to the doctors</Link></p>
            </>
          )
          : <p className="hint">Loading the doctor's profile…</p>}
      </section>
    );
  }

  const { address, workingHours } = doctor;
  return (
    <section className="card card-wide">
      <div className="doctor-hero">
        <Avatar userId={doctor.userId} firstName={doctor.firstName} lastName={doctor.lastName} large />
        <div className="doctor-hero-text">
          <h1>Dr. {doctor.firstName} {doctor.lastName}</h1>
          <p className="hint-flush">{address.city}, {address.country}</p>
          <div className="chips chips-static">
            {doctor.specializations.map((specialization) => (
              <span key={specialization.id} className="chip">{specialization.name}</span>
            ))}
          </div>
        </div>
        <div className="actions doctor-hero-actions">
          {isYou
            ? <Link to="/doctor-profile/edit" className="button button-secondary">Edit doctor profile</Link>
            : <Link to={`/doctors/${doctor.userId}/book`} className="button">Book an appointment</Link>}
          <Link to={backTo} className="button button-secondary">Back</Link>
        </div>
      </div>

      <div className="doctor-page-grid">
        <div className="doctor-page-column">
          <section className="panel" aria-labelledby="practice-heading">
            <h2 id="practice-heading" className="panel-title">Practice and contacts</h2>
            <dl className="details">
              <dt>Address</dt>
              <dd>{address.street} {address.houseNumber}<br />{address.city}, {address.country}</dd>
              <dt>Email</dt>
              <dd><a href={`mailto:${doctor.contactEmail}`}>{doctor.contactEmail}</a></dd>
              <dt>Phone</dt>
              <dd><a href={`tel:${doctor.contactPhone.replace(/[^+\d]/g, '')}`}>{doctor.contactPhone}</a></dd>
            </dl>
          </section>

          <section className="panel" aria-labelledby="hours-heading">
            <h2 id="hours-heading" className="panel-title">Working hours</h2>
            <ul className="week-hours">
              {DAYS_OF_WEEK.map((day) => {
                const isDayOff = doctor.daysOff.includes(day);
                return (
                  <li key={day} className={isDayOff ? 'week-hours-off' : undefined}>
                    <span>{formatDayOfWeek(day)}</span>
                    <span>{isDayOff ? 'Day off' : `${workingHours.start} – ${workingHours.end}`}</span>
                  </li>
                );
              })}
            </ul>
            {doctor.timeZone !== browserTimeZone && (
              <p className="hint">Hours are in the doctor's time zone, {doctor.timeZone}.</p>
            )}
          </section>

          <p className="hint-flush">
            On Smart Health since {new Date(doctor.createdAt).toLocaleDateString([], { month: 'long', year: 'numeric' })}
          </p>
        </div>

        <LicenseCertificate doctor={doctor} />
      </div>

      <DoctorFeedback doctor={doctor} isYou={isYou} />
    </section>
  );
}
