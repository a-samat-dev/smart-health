import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { guardianshipApi } from '../api/guardianshipApi';
import { tokenStorage } from '../api/tokenStorage';
import Avatar from '../components/Avatar';
import ErrorMessage from '../components/ErrorMessage';
import { formatDate } from '../utils/dates';
import { MAX_DEPENDENTS, age, asGuardian, fullName } from '../utils/guardianships';
import { plural, t } from '../i18n';

/**
 * For guardians: the patients under 18 they act for, and requests to become a guardian. A guardian books a
 * dependent's appointments, sees their medical history and gets their notifications, and can end it at any time.
 */
export default function DependentsPage() {
  const userId = tokenStorage.getUserId();
  const [guardianships, setGuardianships] = useState(null);
  const [error, setError] = useState(null);
  const [busyId, setBusyId] = useState(null);
  const [ending, setEnding] = useState(null);

  async function load() {
    try {
      setGuardianships(asGuardian(await guardianshipApi.getGuardianships(), userId));
    } catch (e) {
      setError(e);
    }
  }

  useEffect(() => {
    load();
  }, []);

  async function act(id, action) {
    setBusyId(id);
    setError(null);
    try {
      await action();
      setEnding(null);
      await load();
    } catch (e) {
      setError(e);
    } finally {
      setBusyId(null);
    }
  }

  const requests = guardianships?.filter((item) => item.status === 'PENDING') ?? [];
  const dependents = guardianships?.filter((item) => item.status === 'ACCEPTED') ?? [];
  return (
    <div className="stack">
      <section className="card">
        <div className="card-header">
          <div>
            <h1>{t('Dependents')}</h1>
            <p className="hint-flush">
              {t('Patients under 18 you are a guardian of: you book their appointments and see their medical history and notifications.')}
            </p>
          </div>
          <span className="hint-flush">{t('{count} of {max}', { count: dependents.length, max: MAX_DEPENDENTS })}</span>
        </div>
        <ErrorMessage error={error} />
        {!guardianships && !error && <p className="hint">{t('Loading…')}</p>}
        {guardianships && dependents.length === 0 && (
          <div className="empty-state">
            <p>{t('You have no dependents.')}</p>
            <p className="hint-flush">{t('A patient under 18 finds you by your name or email and asks you to be their guardian.')}</p>
          </div>
        )}
        {dependents.length > 0 && (
          <ul className="item-list">
            {dependents.map(({ id, dependent }) => (
              <li key={id} className="item">
                <Avatar userId={dependent.id} firstName={dependent.firstName} lastName={dependent.lastName} />
                <div className="item-main">
                  <p className="item-title">{fullName(dependent)}</p>
                  <p className="item-meta">
                    {dependent.dateOfBirth && plural(age(dependent.dateOfBirth), '{count} year old', '{count} years old')}
                  </p>
                  {ending === id && (
                    <div className="confirm">
                      <p>{t('Stop being the guardian of {name}? You will no longer see their appointments, history and notifications.', { name: fullName(dependent) })}</p>
                      <div className="actions">
                        <button type="button" className="button button-danger" disabled={busyId === id}
                                onClick={() => act(id, () => guardianshipApi.remove(id))}>
                          {t('Yes, stop')}
                        </button>
                        <button type="button" className="button button-secondary" onClick={() => setEnding(null)}>{t('Keep it')}</button>
                      </div>
                    </div>
                  )}
                </div>
                {ending !== id && (
                  <div className="actions">
                    <Link to={`/doctors?patient=${dependent.id}`} className="button">{t('Book an appointment')}</Link>
                    <Link to={`/appointments?view=list&patient=${dependent.id}`} className="button button-secondary">{t('Appointments')}</Link>
                    <Link to={`/visits?patient=${dependent.id}`} className="button button-secondary">{t('Medical history')}</Link>
                    <button type="button" className="button button-secondary" onClick={() => setEnding(id)}>{t('Stop being guardian')}</button>
                  </div>
                )}
              </li>
            ))}
          </ul>
        )}
      </section>

      {requests.length > 0 && (
        <section className="card">
          <h2>{t('Guardian requests')}</h2>
          <ul className="item-list">
            {requests.map(({ id, dependent, createdAt }) => (
              <li key={id} className="item">
                <Avatar userId={dependent.id} firstName={dependent.firstName} lastName={dependent.lastName} />
                <div className="item-main">
                  <p className="item-title">{t('{name} asks you to be their guardian', { name: fullName(dependent) })}</p>
                  <p className="item-meta">
                    {formatDate(createdAt)}
                    {dependent.dateOfBirth && ` · ${plural(age(dependent.dateOfBirth), '{count} year old', '{count} years old')}`}
                  </p>
                </div>
                <div className="actions">
                  <button type="button" className="button" disabled={busyId === id}
                          onClick={() => act(id, () => guardianshipApi.accept(id))}>
                    {t('Accept')}
                  </button>
                  <button type="button" className="button button-secondary" disabled={busyId === id}
                          onClick={() => act(id, () => guardianshipApi.remove(id))}>
                    {t('Decline')}
                  </button>
                </div>
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}
