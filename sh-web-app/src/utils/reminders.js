import { browserTimeZone } from './dates.js';
import { t } from '../i18n/index.js';

/** Keeps a single appointment header even when more pages add occurrences to an existing group. */
export function groupReminders(items) {
  const groups = new Map();
  for (const item of items) {
    const key = item.appointmentId ?? null;
    if (!groups.has(key)) groups.set(key, []);
    groups.get(key).push(item);
  }
  return [...groups].map(([appointmentId, notifications]) => ({ appointmentId, notifications }));
}

export function localDateTimeInput(iso) {
  const date = new Date(iso);
  const pad = (value) => String(value).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

export function reminderValues(form, notification = null) {
  const scheduledAt = new Date(form.when);
  if (!form.title.trim() || !form.message.trim()) throw new Error(t('Enter a title and message.'));
  if (Number.isNaN(scheduledAt.getTime()) || scheduledAt <= new Date()) throw new Error(t('Choose a future date and time.'));
  if (!notification && Number(form.repeat) > 0 && (!form.until || form.until < form.when.slice(0, 10))) {
    throw new Error(t('The repeat end date must be on or after the start date.'));
  }
  return {
    title: form.title.trim(), message: form.message.trim(), scheduledAt: scheduledAt.toISOString(),
    timeZone: browserTimeZone, appointmentId: notification?.appointmentId ?? (form.appointmentId || null),
    ...(!notification && Number(form.repeat) > 0 ? { repeatUntil: form.until, repeatEveryDays: Number(form.repeat) } : {}),
  };
}
