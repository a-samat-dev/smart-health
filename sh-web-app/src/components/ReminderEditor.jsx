import { useEffect, useRef, useState } from 'react';
import { appointmentApi } from '../api/appointmentApi';
import { notificationApi } from '../api/notificationApi';
import { tokenStorage } from '../api/tokenStorage';
import { browserTimeZone } from '../utils/dates';
import { localDateTimeInput, reminderValues } from '../utils/reminders';
import ErrorMessage from './ErrorMessage';
import FormField from './FormField';
import { currentLocale, t } from '../i18n';

function AppointmentSelect({ value, onChange, disabled }) {
  const [query, setQuery] = useState('');
  const [items, setItems] = useState([]);
  const [cursor, setCursor] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const version = useRef(0);

  async function load(more, current = version.current) {
    setLoading(true);
    setError(null);
    try {
      const page = await appointmentApi.getAppointments({ size: 20, sort: 'startTime,desc', specialization: query,
        cursor: more ? cursor : undefined });
      if (current !== version.current) return;
      const patients = page.items.filter((item) => item.clientId === tokenStorage.getUserId());
      setItems((existing) => more ? [...existing, ...patients] : patients);
      setCursor(page.nextCursor);
    } catch (loadError) {
      if (current === version.current) setError(loadError);
    } finally {
      if (current === version.current) setLoading(false);
    }
  }

  useEffect(() => {
    const current = ++version.current;
    setCursor(null);
    setItems([]);
    setLoading(true);
    setError(null);
    const timer = setTimeout(() => load(false, current), 300);
    return () => { clearTimeout(timer); version.current++; };
  }, [query]);

  return (
    <fieldset className="fieldset" disabled={disabled}>
      <legend>{t('Appointment (optional)')}</legend>
      <FormField label={t('Search appointments by specialization')} value={query} onChange={(event) => setQuery(event.target.value)} />
      <label className="field">
        <span className="field-label">{t('Link to an appointment')}</span>
        <select className="field-input" value={value} onChange={(event) => onChange(event.target.value)}>
          <option value="">{t('Personal notification')}</option>
          {value && !items.some((item) => item.id === value) && <option value={value}>{t('Selected appointment')}</option>}
          {items.map((item) => <option key={item.id} value={item.id}>
            {t(item.specializationName)} · {t('Dr. {name}', { name: item.doctorName })} · {new Date(item.startTime).toLocaleDateString(currentLocale())}
          </option>)}
        </select>
      </label>
      <ErrorMessage error={error} />
      {loading && <p className="hint">{t('Loading appointments…')}</p>}
      {cursor && <button type="button" className="link-button" disabled={loading} onClick={() => load(true)}>{t('Load more appointments')}</button>}
    </fieldset>
  );
}

export default function ReminderEditor({ notification, scope, onSaved, onClose }) {
  const [form, setForm] = useState(() => {
    const when = localDateTimeInput(notification?.scheduledAt ?? Date.now() + 3600000);
    return { title: notification?.title ?? '', message: notification?.message ?? '', when,
      repeat: '0', until: when.slice(0, 10), appointmentId: '' };
  });
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);
  const set = (name, value) => setForm((existing) => ({ ...existing, [name]: value }));

  async function save(event) {
    event.preventDefault();
    setError(null);
    setSaving(true);
    try {
      const values = reminderValues(form, notification);
      if (notification) await notificationApi.updateReminder(notification.id, values, scope);
      else await notificationApi.createReminder(values);
      onSaved();
    } catch (saveError) {
      setError(saveError);
      setSaving(false);
    }
  }

  return (
    <form className="form" onSubmit={save}>
      {scope === 'SERIES' && <p className="hint-flush">{t('Changes apply to all remaining notifications in this series.')}</p>}
      <FormField label={t('Title')} required maxLength={200} value={form.title} disabled={saving} onChange={(event) => set('title', event.target.value)} />
      <label className="field"><span className="field-label">{t('Message')}</span>
        <textarea className="field-input" required maxLength={1000} rows={3} value={form.message} disabled={saving}
                  onChange={(event) => set('message', event.target.value)} />
      </label>
      <FormField label={t('Date and time')} type="datetime-local" required value={form.when} disabled={saving}
                 onChange={(event) => set('when', event.target.value)} />
      <p className="hint-flush">{t('Times use {zone}. Repeating reminders keep this local clock time.', { zone: browserTimeZone })}</p>
      {!notification && <>
        <label className="field"><span className="field-label">{t('Repeat')}</span>
          <select className="field-input" value={form.repeat} disabled={saving} onChange={(event) => set('repeat', event.target.value)}>
            <option value="0">{t('Once')}</option><option value="1">{t('Daily')}</option><option value="7">{t('Weekly')}</option>
          </select>
        </label>
        {form.repeat !== '0' && <>
          <FormField label={t('Repeat through')} type="date" required min={form.when.slice(0, 10)} value={form.until} disabled={saving}
                     onChange={(event) => set('until', event.target.value)} />
          <p className="hint-flush">{t('The end date is included. At most 1000 notifications.')}</p>
        </>}
        <AppointmentSelect value={form.appointmentId} onChange={(value) => set('appointmentId', value)} disabled={saving} />
      </>}
      <ErrorMessage error={error} />
      <div className="notification-actions">
        <button className="button" disabled={saving}>{saving ? t('Saving…') : t('Save notification')}</button>
        <button type="button" className="button button-secondary" disabled={saving} onClick={onClose}>{t('Cancel')}</button>
      </div>
    </form>
  );
}
