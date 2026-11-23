import { useState } from 'react';
import { DAYS_OF_WEEK, formatDayOfWeek } from '../utils/dates';
import ErrorMessage from './ErrorMessage';
import { t } from '../i18n';

const toggle = (values, value) => (values.includes(value) ? values.filter((v) => v !== value) : [...values, value]);

/**
 * A doctor's hours at one clinic, in the clinic's time zone. onSave({ workingHours, daysOff }) saves them; the
 * form stays open after a failure to show why.
 */
export default function WorkingHoursEditor({ membership, onSave, onCancel }) {
  const [start, setStart] = useState(membership.workingHours.start);
  const [end, setEnd] = useState(membership.workingHours.end);
  const [daysOff, setDaysOff] = useState(membership.daysOff);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);

  async function save(event) {
    event.preventDefault();
    if (daysOff.length === DAYS_OF_WEEK.length) {
      setError({ message: t('Leave at least one working day.') });
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await onSave({ workingHours: { start, end }, daysOff });
    } catch (saveError) {
      setError(saveError);
      setSaving(false);
    }
  }

  return (
    <form className="form" onSubmit={save}>
      <div className="form-row">
        <label className="field">
          <span className="field-label">{t('From')}</span>
          <input className="field-input" type="time" required value={start} onChange={(event) => setStart(event.target.value)} />
        </label>
        <label className="field">
          <span className="field-label">{t('To')}</span>
          <input className="field-input" type="time" required value={end} onChange={(event) => setEnd(event.target.value)} />
        </label>
      </div>
      <span className="field-label">{t('Days off ({zone})', { zone: membership.timeZone })}</span>
      <div className="chips">
        {DAYS_OF_WEEK.map((day) => (
          <button key={day} type="button" className="chip" aria-pressed={daysOff.includes(day)}
                  onClick={() => setDaysOff(toggle(daysOff, day))}>
            {formatDayOfWeek(day)}
          </button>
        ))}
      </div>
      <ErrorMessage error={error} />
      <div className="actions">
        <button type="submit" className="button" disabled={saving}>{saving ? t('Saving…') : t('Save hours')}</button>
        <button type="button" className="button button-secondary" disabled={saving} onClick={onCancel}>{t('Cancel')}</button>
      </div>
    </form>
  );
}

/** Such as "Mon – Fri, 09:00 – 17:00". */
export function describeHours(membership) {
  const workingDays = DAYS_OF_WEEK.filter((day) => !membership.daysOff.includes(day))
    .map((day) => formatDayOfWeek(day, 'short'));
  return `${workingDays.join(', ')} · ${membership.workingHours.start} – ${membership.workingHours.end}`;
}
