import { useEffect, useState } from 'react';
import { guardianshipApi } from '../api/guardianshipApi';
import { tokenStorage } from '../api/tokenStorage';
import Avatar from '../components/Avatar';
import ErrorMessage from '../components/ErrorMessage';
import { formatDate } from '../utils/dates';
import { MAX_GUARDIANS, asDependent, fullName } from '../utils/guardianships';
import { t } from '../i18n';

/**
 * For patients under 18, who cannot book appointments themselves: their guardians, and finding an adult to ask.
 * Once the adult accepts, they book for the patient.
 */
export default function GuardiansPage() {
  const userId = tokenStorage.getUserId();
  const [guardianships, setGuardianships] = useState(null);
  const [search, setSearch] = useState('');
  const [found, setFound] = useState(null);
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  async function load() {
    try {
      setGuardianships(asDependent(await guardianshipApi.getGuardianships(), userId));
    } catch (e) {
      setError(e);
    }
  }

  useEffect(() => {
    load();
  }, []);

  async function find(event) {
    event.preventDefault();
    setError(null);
    try {
      setFound(await guardianshipApi.findCandidates(search.trim()));
    } catch (e) {
      setError(e);
    }
  }

  async function act(action) {
    setBusy(true);
    setError(null);
    try {
      await action();
      await load();
    } catch (e) {
      setError(e);
    } finally {
      setBusy(false);
    }
  }

  const askedIds = guardianships?.map((item) => item.guardian.id) ?? [];
  const hasRoom = guardianships && guardianships.length < MAX_GUARDIANS;
  return (
    <div className="stack">
      <section className="card">
        <div className="card-header">
          <div>
            <h1>{t('My guardians')}</h1>
            <p className="hint-flush">
              {t('Patients under 18 book appointments through a guardian, who also sees their medical history and notifications.')}
            </p>
          </div>
          <span className="hint-flush">{t('{count} of {max}', { count: guardianships?.length ?? 0, max: MAX_GUARDIANS })}</span>
        </div>
        <ErrorMessage error={error} />
        {!guardianships && !error && <p className="hint">{t('Loading…')}</p>}
        {guardianships?.length === 0 && (
          <div className="empty-state">
            <p>{t('You have no guardians yet.')}</p>
            <p className="hint-flush">{t('Ask a parent or another adult you trust, below.')}</p>
          </div>
        )}
        {guardianships?.length > 0 && (
          <ul className="item-list">
            {guardianships.map(({ id, guardian, status, createdAt }) => (
              <li key={id} className="item">
                <Avatar userId={guardian.id} firstName={guardian.firstName} lastName={guardian.lastName} />
                <div className="item-main">
                  <p className="item-title">{fullName(guardian)}</p>
                  <p className="item-meta">
                    {status === 'ACCEPTED'
                      ? t('Your guardian')
                      : t('Asked on {date}, waiting for an answer', { date: formatDate(createdAt) })}
                  </p>
                </div>
                {status === 'PENDING' && (
                  <button type="button" className="button button-secondary" disabled={busy}
                          onClick={() => act(() => guardianshipApi.remove(id))}>
                    {t('Cancel request')}
                  </button>
                )}
              </li>
            ))}
          </ul>
        )}
      </section>

      {hasRoom && (
        <section className="card">
          <h2>{t('Find a guardian')}</h2>
          <form className="form-row form-row-wide-first" onSubmit={find}>
            <label className="field">
              <span className="field-label">{t('Name or email')}</span>
              <input className="field-input" type="search" required minLength={3} maxLength={255} value={search}
                     placeholder={t('Such as Omarova or parent@example.com')} onChange={(event) => setSearch(event.target.value)} />
            </label>
            <button type="submit" className="button button-secondary field-inline">{t('Search')}</button>
          </form>
          {found?.length === 0 && <p className="hint-flush">{t('No one found. Check the spelling, or search by email.')}</p>}
          {found?.length > 0 && (
            <ul className="item-list">
              {found.map((person) => (
                <li key={person.id} className="item">
                  <Avatar userId={person.id} firstName={person.firstName} lastName={person.lastName} />
                  <div className="item-main">
                    <p className="item-title">{fullName(person)}</p>
                  </div>
                  {askedIds.includes(person.id)
                    ? <span className="hint-flush">{t('Asked')}</span>
                    : (
                      <button type="button" className="button" disabled={busy}
                              onClick={() => act(() => guardianshipApi.requestGuardian(person.id))}>
                        {t('Ask to be my guardian')}
                      </button>
                    )}
                </li>
              ))}
            </ul>
          )}
        </section>
      )}
    </div>
  );
}
