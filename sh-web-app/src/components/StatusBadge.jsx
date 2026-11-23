import { t } from '../i18n';
const LABELS = { PENDING: 'Awaiting approval', ACTIVE: 'Active', INACTIVE: 'Deactivated' };

/** Whether a doctor or clinic is waiting for an administrator, active, or deactivated. */
export default function StatusBadge({ status }) {
  return <span className={`status status-${status.toLowerCase()}`}>{LABELS[status] ? t(LABELS[status]) : status}</span>;
}
