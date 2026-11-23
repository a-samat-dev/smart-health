import { useState } from 'react';
import ErrorMessage from './ErrorMessage';
import { t } from '../i18n';

/**
 * For administrators: the buttons that change a doctor's or clinic's status. A new one is activated or rejected,
 * an active one deactivated, and a deactivated one reactivated. onSetStatus(status) saves the change.
 */
export default function StatusActions({ status, onSetStatus }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  async function change(next) {
    setBusy(true);
    setError(null);
    try {
      await onSetStatus(next);
    } catch (changeError) {
      setError(changeError);
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      {status !== 'ACTIVE' && (
        <button type="button" className="button" disabled={busy} onClick={() => change('ACTIVE')}>
          {status === 'PENDING' ? t('Activate') : t('Reactivate')}
        </button>
      )}
      {status !== 'INACTIVE' && (
        <button type="button" className="button button-danger" disabled={busy} onClick={() => change('INACTIVE')}>
          {status === 'PENDING' ? t('Reject') : t('Deactivate')}
        </button>
      )}
      <ErrorMessage error={error} />
    </>
  );
}
