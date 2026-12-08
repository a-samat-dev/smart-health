import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { appointmentApi } from '../api/appointmentApi';
import { tokenStorage } from '../api/tokenStorage';
import ErrorMessage from '../components/ErrorMessage';
import { otherParty, roleClass } from '../utils/appointments';
import { usePatientName } from '../utils/usePatientName';
import { formatDatePart, formatTimeRange } from '../utils/dates';
import { t } from '../i18n';

const PAGE_SIZE = 10;

/**
 * The medical history: every visit that has started, latest first, as patient and as doctor, or a dependent's
 * with ?patient={id}. Each opens the visit's details and medical record.
 */
export default function VisitsPage() {
  const userId = tokenStorage.getUserId();
  const [searchParams] = useSearchParams();
  const patientId = searchParams.get('patient') ?? undefined;
  const patientName = usePatientName(patientId);
  // Fixed when the page opens, so the pages after the first one cut the same list.
  const [now] = useState(() => new Date());
  const [items, setItems] = useState([]);
  const [nextCursor, setNextCursor] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  async function load(cursor) {
    setLoading(true);
    setError(null);
    try {
      const page = await appointmentApi.getAppointments({ to: now, patientId, sort: 'startTime,desc', size: PAGE_SIZE, cursor });
      setItems((existing) => (cursor ? [...existing, ...page.items] : page.items));
      setNextCursor(page.nextCursor);
    } catch (e) {
      setError(e);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    load();
    // Loads the first page once per patient; later pages come from "Load more".
  }, [patientId]);

  return (
    <section className="card">
      <div className="card-header">
        <div>
          <h1>{patientId ? t('Medical history of {name}', { name: patientName ?? '…' }) : t('Medical history')}</h1>
          <p className="hint-flush">
            {patientId
              ? <Link to="/dependents">← {t('Dependents')}</Link>
              : t("Your visits, latest first, with the specialist's recommendations and documents")}
          </p>
        </div>
      </div>

      <ErrorMessage error={error} />
      {!loading && !error && items.length === 0 && (
        <div className="empty-state">
          <p>{t('You have no visits yet.')}</p>
          <p className="hint-flush">{t('After a visit starts, it appears here with its medical record.')}</p>
        </div>
      )}
      <ul className="appointment-rows">
        {items.map((appointment) => {
          const start = new Date(appointment.startTime);
          return (
            <li key={appointment.id}>
              <Link to={`/visits/${appointment.id}`} className={`appointment-row ${roleClass(appointment, userId)}`}>
                <span className="appointment-date">
                  <span className="appointment-day">{start.getDate()}</span>
                  <span className="appointment-month">
                    {formatDatePart(start, { month: 'short', year: 'numeric' })}
                  </span>
                </span>
                <span className="appointment-main">
                  <span className="appointment-who">{otherParty(appointment, userId)}</span>
                  <span className="appointment-when">
                    {formatDatePart(start, { weekday: 'long' })},{' '}
                    {formatTimeRange(start, new Date(appointment.endTime))}
                  </span>
                </span>
                <span className="chip">{t(appointment.specializationName)}</span>
              </Link>
            </li>
          );
        })}
      </ul>
      {loading && <p className="hint">{t('Loading your visits…')}</p>}
      {nextCursor && !loading && (
        <button type="button" className="button button-secondary button-block" onClick={() => load(nextCursor)}>
          {t('Load more')}
        </button>
      )}
    </section>
  );
}
