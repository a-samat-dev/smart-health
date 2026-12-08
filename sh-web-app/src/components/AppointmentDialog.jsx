import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { appointmentApi } from '../api/appointmentApi';
import { useAuth } from '../auth/AuthContext';
import { formatDateTime, formatLongDate, formatTimeRange } from '../utils/dates';
import { otherParty } from '../utils/appointments';
import { doctorPath } from '../utils/doctors';
import Dialog from './Dialog';
import ErrorMessage from './ErrorMessage';
import { t } from '../i18n';

/**
 * An appointment's details, with rescheduling and cancelling while it is still ahead, and a link to its
 * medical record once it has started.
 */
export default function AppointmentDialog({ appointment, userId, onClose, onCancelled }) {
  const { isMinor } = useAuth();
  const [confirming, setConfirming] = useState(false);
  const [cancelling, setCancelling] = useState(false);
  const [error, setError] = useState(null);

  useEffect(() => {
    setConfirming(false);
    setError(null);
  }, [appointment?.id]);

  async function cancel() {
    setCancelling(true);
    setError(null);
    try {
      await appointmentApi.deleteAppointment(appointment.id);
      onCancelled();
    } catch (e) {
      setError(e);
    } finally {
      setCancelling(false);
    }
  }

  const start = appointment && new Date(appointment.startTime);
  const isAhead = start > new Date();
  return (
    <Dialog open={Boolean(appointment)} title={appointment && otherParty(appointment, userId)} onClose={onClose}>
      {appointment && (
        <>
          <dl className="details">
            <dt>{t('When')}</dt>
            <dd>{formatLongDate(start)}<br />{formatTimeRange(start, new Date(appointment.endTime))}</dd>
            <dt>{t('Specialization')}</dt>
            <dd>{t(appointment.specializationName)}</dd>
            <dt>{t('Where')}</dt>
            <dd>
              {appointment.clinicId
                ? <Link to={`/clinics/${appointment.clinicId}`}>{appointment.clinicName}</Link>
                : t("The specialist's own practice")}
            </dd>
            {appointment.doctorId !== userId && (
              <>
                <dt>{t('Specialist')}</dt>
                <dd><Link to={doctorPath(appointment.doctorId)}>{t('Dr. {name}', { name: appointment.doctorName })}</Link></dd>
              </>
            )}
            {/* The doctor sees who comes; a guardian sees which dependent. */}
            {appointment.clientId !== userId && (
              <>
                <dt>{t('Patient')}</dt>
                <dd>{appointment.clientName}</dd>
              </>
            )}
            <dt>{t('Notes')}</dt>
            <dd>{appointment.notes ?? <span className="empty">{t('None')}</span>}</dd>
            <dt>{t('Booked')}</dt>
            <dd>{formatDateTime(appointment.createdAt)}</dd>
          </dl>
          <ErrorMessage error={error} />
          {!isAhead && (
            <>
              <p className="hint">{t('This visit has already started, so it can no longer be changed.')}</p>
              <div className="actions">
                <Link to={`/visits/${appointment.id}`} className="button">
                  {appointment.doctorId === userId ? t('Fill in the medical record') : t('Open the medical record')}
                </Link>
              </div>
            </>
          )}
          {isAhead && appointment.doctorId === userId && (
            <p className="hint">{t('You can fill in the medical record once the visit has started.')}</p>
          )}
          {isAhead && !confirming && (
            <div className="actions">
              {/* Patients under 18 only cancel; their guardian reschedules. */}
              {!(isMinor && appointment.clientId === userId) && (
                <Link to={`/doctors/${appointment.doctorId}/book?appointment=${appointment.id}`} className="button">
                  {t('Reschedule')}
                </Link>
              )}
              <button type="button" className="button button-danger" onClick={() => setConfirming(true)}>
                {t('Cancel appointment')}
              </button>
            </div>
          )}
          {isAhead && confirming && (
            <div className="confirm">
              <p>{t('Cancel this appointment? Its slot becomes free for others.')}</p>
              <div className="actions">
                <button type="button" className="button button-danger" disabled={cancelling} onClick={cancel}>
                  {cancelling ? t('Cancelling…') : t('Yes, cancel it')}
                </button>
                <button type="button" className="button button-secondary" disabled={cancelling}
                        onClick={() => setConfirming(false)}>
                  {t('Keep it')}
                </button>
              </div>
            </div>
          )}
        </>
      )}
    </Dialog>
  );
}
