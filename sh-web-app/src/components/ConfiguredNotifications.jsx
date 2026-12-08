import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router';
import { appointmentApi } from '../api/appointmentApi';
import { notificationApi } from '../api/notificationApi';
import { usePagedList } from '../utils/usePagedList';
import { groupReminders } from '../utils/reminders';
import { formatDateTime } from '../utils/dates';
import Dialog from './Dialog';
import ErrorMessage from './ErrorMessage';
import ReminderEditor from './ReminderEditor';
import { currentLocale, t } from '../i18n';


function AppointmentHeading({ id }) {
  const [appointment, setAppointment] = useState(null);
  useEffect(() => {
    let current = true;
    setAppointment(null);
    appointmentApi.getAppointment(id).then((item) => current && setAppointment(item)).catch(() => {});
    return () => { current = false; };
  }, [id]);
  return <div className="notification-group-heading">
    <h2>{appointment ? `${t(appointment.specializationName)} · ${t('Dr. {name}', { name: appointment.doctorName })} · ${new Date(appointment.startTime).toLocaleDateString(currentLocale())}` : t('Appointment')}</h2>
    <Link to={`/visits/${id}`}>{t('Open medical record')}</Link>
  </div>;
}

export default function ConfiguredNotifications() {
  const [grouped, setGrouped] = useState(false);
  const [version, setVersion] = useState(0);
  const load = useCallback((page) => notificationApi.getReminders({ groupByAppointment: grouped, page }), [grouped, version]);
  const list = usePagedList(load);
  const [editor, setEditor] = useState(null);
  const [choice, setChoice] = useState(null);
  const [deletion, setDeletion] = useState(null);
  const [deleting, setDeleting] = useState(false);
  const [error, setError] = useState(null);

  function choose(notification, remove) {
    setError(null);
    if (notification.seriesId) setChoice({ notification, remove });
    else applyChoice({ notification, remove }, 'ONE');
  }

  function applyChoice(action, scope) {
    setChoice(null);
    if (action.remove) setDeletion({ notification: action.notification, scope });
    else setEditor({ notification: action.notification, scope });
  }

  async function remove() {
    setDeleting(true);
    try {
      await notificationApi.deleteReminder(deletion.notification.id, deletion.scope);
      setDeletion(null);
      setVersion((value) => value + 1);
      window.dispatchEvent(new Event('notifications-changed'));
    } catch (deleteError) {
      setError(deleteError);
      setDeletion(null);
    } finally { setDeleting(false); }
  }

  function notification(item) {
    return <li key={item.id} className="item">
      <div className="item-main">
        <p className="item-title">{item.title}</p>
        <p className="feedback-text">{item.message}</p>
        <p className="item-meta">{formatDateTime(item.scheduledAt)}{item.seriesId ? ` · ${t('Repeating series')}` : ''}</p>
        {!grouped && item.appointmentId && <Link to={`/visits/${item.appointmentId}`}>{t('Open medical record')}</Link>}
        <div className="notification-actions">
          <button type="button" className="link-button" onClick={() => choose(item, false)}>{t('Edit')}</button>
          <button type="button" className="link-button link-button-danger" onClick={() => choose(item, true)}>{t('Delete')}</button>
        </div>
      </div>
    </li>;
  }

  return <>
    <div className="reminder-toolbar">
      <button type="button" className="button" onClick={() => setEditor({ notification: null, scope: 'ONE' })}>{t('New notification')}</button>
      <label className="field-inline"><input type="checkbox" checked={grouped} onChange={(event) => setGrouped(event.target.checked)} /> {t('Group by appointment')}</label>
    </div>
    <p className="hint">{t('Upcoming reminders. Times use your browser’s time zone. Delivered notifications stay in the inbox.')}</p>
    <ErrorMessage error={list.error ?? error} />
    {!list.items && !list.error && <p className="hint">{t('Loading configured notifications…')}</p>}
    {list.items?.length === 0 && <div className="empty-state"><p>{t('No configured notifications.')}</p>
      <p className="hint-flush">{t('Create a reminder or analyze a specialist’s recommendation.')}</p></div>}
    {grouped ? groupReminders(list.items ?? []).map((group) => <div className="notification-group" key={group.appointmentId ?? 'personal'}>
      {group.appointmentId ? <AppointmentHeading id={group.appointmentId} /> : <h2>{t('Personal notifications')}</h2>}
      <ul className="item-list">{group.notifications.map(notification)}</ul>
    </div>) : <ul className="item-list">{list.items?.map(notification)}</ul>}
    {list.hasMore && <div className="pager"><button type="button" className="button button-secondary" disabled={list.loadingMore} onClick={list.loadMore}>
      {list.loadingMore ? t('Loading…') : t('Load more')}</button></div>}
    <Dialog open={editor != null} title={editor?.notification ? t('Edit notification') : t('New notification')} onClose={() => setEditor(null)}>
      {editor && <ReminderEditor notification={editor.notification} scope={editor.scope} onClose={() => setEditor(null)}
        onSaved={() => { setEditor(null); setVersion((value) => value + 1); }} />}
    </Dialog>
    <Dialog open={choice != null} title={choice?.remove ? t('Delete one notification or the series?') : t('Edit one notification or the series?')} onClose={() => setChoice(null)}>
      {choice && <div className="form">
        <button type="button" className="button button-secondary" onClick={() => applyChoice(choice, 'ONE')}>{t('Only this notification')}</button>
        <button type="button" className="button button-secondary" onClick={() => applyChoice(choice, 'SERIES')}>{t('All remaining in this series')}</button>
        <button type="button" className="link-button" onClick={() => setChoice(null)}>{t('Cancel')}</button>
      </div>}
    </Dialog>
    <Dialog open={deletion != null} title={t('Delete notification?')} onClose={() => { if (!deleting) setDeletion(null); }}>
      <p>{deletion?.scope === 'SERIES' ? t('All remaining notifications in this series will be deleted.') : t('This notification will no longer be sent.')}</p>
      <div className="notification-actions">
        <button type="button" className="button button-danger" disabled={deleting} onClick={remove}>{deleting ? t('Deleting…') : t('Delete')}</button>
        <button type="button" className="button button-secondary" disabled={deleting} onClick={() => setDeletion(null)}>{t('Keep it')}</button>
      </div>
    </Dialog>
  </>;
}
