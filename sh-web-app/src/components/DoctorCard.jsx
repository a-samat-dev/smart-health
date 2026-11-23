import { Link, useLocation } from 'react-router';
import { DAYS_OF_WEEK, formatDayOfWeek } from '../utils/dates';
import { doctorPath } from '../utils/doctors';
import Avatar from './Avatar';
import { t } from '../i18n';

/**
 * A doctor in a list. The whole card opens the doctor's page; it also links to booking an appointment,
 * unless it is the signed-in user or canBook is false, such as for an administrator.
 */
export default function DoctorCard({ doctor, isYou, canBook = true }) {
  const { pathname, search } = useLocation();
  // A guardian who came to book for a dependent (?patient={id}) keeps booking for them.
  const patientId = new URLSearchParams(search).get('patient');
  const workingDays = DAYS_OF_WEEK.filter((day) => !doctor.daysOff.includes(day))
    .map((day) => formatDayOfWeek(day, 'short'));
  return (
    <article className="doctor-card">
      <div className="doctor-card-header">
        <Avatar userId={doctor.userId} firstName={doctor.firstName} lastName={doctor.lastName} />
        <div>
          <h2 className="doctor-name">
            {/* Stretched over the card by CSS, so a click anywhere on the card follows it. */}
            <Link to={doctorPath(doctor.userId)} state={{ backTo: pathname + search }} className="doctor-card-link">
              {t('Dr. {name}', { name: `${doctor.firstName} ${doctor.lastName}` })}
            </Link>
          </h2>
          <p className="doctor-meta">{doctor.address.city}, {doctor.address.country}</p>
        </div>
      </div>
      <div className="chips chips-static">
        {doctor.specializations.map((specialization) => (
          <span key={specialization.id} className="chip">{t(specialization.name)}</span>
        ))}
      </div>
      <p className="doctor-meta">
        {workingDays.join(', ')} · {doctor.workingHours.start} – {doctor.workingHours.end}
      </p>
      {isYou && <p className="doctor-meta doctor-you">{t('This is you')}</p>}
      {!isYou && canBook && <Link to={`/doctors/${doctor.userId}/book${patientId ? `?patient=${patientId}` : ''}`} className="button">{t('Book an appointment')}</Link>}
    </article>
  );
}
