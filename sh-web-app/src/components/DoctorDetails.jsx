import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { doctorApi } from '../api/doctorApi';
import { DAYS_OF_WEEK, formatDayOfWeek } from '../utils/dates';
import ErrorMessage from './ErrorMessage';
import StatusBadge from './StatusBadge';
import { t } from '../i18n';

/** The signed-in doctor's own profile, with their license file. */
export default function DoctorDetails({ userId }) {
  const [doctor, setDoctor] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    let current = true;
    doctorApi.getDoctor(userId)
      .then((loaded) => current && setDoctor(loaded))
      .catch((loadError) => current && setError(loadError));
    return () => {
      current = false;
    };
  }, [userId]);

  async function openLicense() {
    setError(null);
    try {
      const url = URL.createObjectURL(await doctorApi.getLicenseFile(userId));
      window.open(url, '_blank', 'noopener');
      // The new tab has loaded the file by then.
      setTimeout(() => URL.revokeObjectURL(url), 60 * 1000);
    } catch (openError) {
      setError(openError);
    }
  }

  // Signed up as a doctor but has not added the license and practice yet.
  if (!doctor && error?.status === 404) {
    return (
      <div className="card-header">
        <div>
          <h2>{t('Finish your specialist registration')}</h2>
          <p className="hint hint-flush">{t('Add your license and working hours so patients can book appointments with you.')}</p>
        </div>
        <Link to="/doctor-registration" className="button">{t('Register as a specialist')}</Link>
      </div>
    );
  }
  if (!doctor) {
    return error ? <ErrorMessage error={error} /> : <p className="hint">{t('Loading your specialist profile…')}</p>;
  }
  const workingDays = DAYS_OF_WEEK.filter((day) => !doctor.daysOff.includes(day)).map((day) => formatDayOfWeek(day));
  return (
    <>
      <div className="card-header">
        <h2>{t('Specialist profile')} {doctor.status !== 'ACTIVE' && <StatusBadge status={doctor.status} />}</h2>
        <Link to="/doctor-profile/edit" className="button button-secondary">{t('Edit specialist profile')}</Link>
      </div>
      {doctor.status === 'PENDING' && (
        <p className="notice">{t('An administrator is checking your license. Patients can find and book you once it is approved.')}</p>
      )}
      {doctor.status === 'INACTIVE' && (
        <p className="notice">{t('Your profile was deactivated: patients cannot find or book you. Contact support to find out why.')}</p>
      )}
      <div className="chips chips-static">
        {doctor.specializations.map((specialization) => (
          <span key={specialization.id} className="chip">{t(specialization.name)}</span>
        ))}
      </div>
      <dl className="details">
        <dt>{t('License number')}</dt>
        <dd>
          {doctor.licenseNumber}{' '}
          <button type="button" className="link-button" onClick={openLicense}>{t('View license')}</button>
        </dd>
        <dt>{t('Practice')}</dt>
        <dd>{doctor.address.street} {doctor.address.houseNumber}, {doctor.address.city}, {doctor.address.country}</dd>
        <dt>{t('Contact')}</dt>
        <dd>{doctor.contactEmail} · {doctor.contactPhone}</dd>
        <dt>{t('Working hours')}</dt>
        <dd>{doctor.workingHours.start} – {doctor.workingHours.end} ({doctor.timeZone})</dd>
        <dt>{t('Working days')}</dt>
        <dd>{workingDays.join(', ')}</dd>
      </dl>
      <ErrorMessage error={error} />
    </>
  );
}
