import { useCallback, useState } from 'react';
import { Link } from 'react-router';
import { notificationApi } from '../api/notificationApi';
import ErrorMessage from '../components/ErrorMessage';
import ConfiguredNotifications from '../components/ConfiguredNotifications';
import { useAuth } from '../auth/AuthContext';
import { formatDateTime } from '../utils/dates';
import { usePagedList } from '../utils/usePagedList';
import { t } from '../i18n';


// Tells the bell in the header to count again.
const announce = () => window.dispatchEvent(new Event('notifications-changed'));

/** What other people and the platform told you, newest first: clinic invitations, answers, approvals. */
export default function NotificationsPage() {
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [configured, setConfigured] = useState(false);
  const { isPatient } = useAuth();
  const showConfigured = configured && isPatient;
  const load = useCallback((page) => notificationApi.getNotifications({ unread: unreadOnly, page }), [unreadOnly]);
  const list = usePagedList(load);
  const [error, setError] = useState(null);

  async function markRead(notification) {
    if (notification.read) return;
    try {
      list.changed(await notificationApi.markRead(notification.id));
      announce();
    } catch (markError) {
      setError(markError);
    }
  }

  async function markAllRead() {
    setError(null);
    try {
      await notificationApi.markAllRead();
      list.items.forEach((notification) => list.changed({ ...notification, read: true }));
      announce();
    } catch (markError) {
      setError(markError);
    }
  }

  return (
    <section className="card">
      <div className="card-header">
        <div>
          <h1>{t('Notifications')}</h1>
          {isPatient && <div className="segmented" role="group" aria-label={t('Notification view')}>
            <button type="button" aria-pressed={!configured} onClick={() => setConfigured(false)}>{t('Inbox')}</button>
            <button type="button" aria-pressed={configured} onClick={() => setConfigured(true)}>{t('Configured')}</button>
          </div>}
          {!showConfigured && <div className="segmented" role="group" aria-label={t('Show')}>
            <button type="button" aria-pressed={!unreadOnly} onClick={() => setUnreadOnly(false)}>{t('All')}</button>
            <button type="button" aria-pressed={unreadOnly} onClick={() => setUnreadOnly(true)}>{t('Unread')}</button>
          </div>}
        </div>
        {!showConfigured && <button type="button" className="button button-secondary" onClick={markAllRead}
                disabled={!list.items?.some((notification) => !notification.read)}>
          {t('Mark all read')}
        </button>}
      </div>
      {showConfigured ? <ConfiguredNotifications /> : <>
        <ErrorMessage error={list.error ?? error} />
        {!list.items && !list.error && <p className="hint">{t('Loading notifications…')}</p>}
        {list.items?.length === 0 && (
          <div className="empty-state">
            <p>{unreadOnly ? t('Nothing unread.') : t('No notifications yet.')}</p>
            <p className="hint-flush">{t('Clinic invitations, answers to your requests and approvals appear here.')}</p>
          </div>
        )}
        {list.items?.length > 0 && (
          <ul className="item-list">
            {list.items.map((notification) => (
              <li key={notification.id} className={`item${notification.read ? '' : ' is-unread'}`}>
                <div className="item-main">
                  <p className="item-title">
                    {notification.link
                      ? <Link to={notification.link} onClick={() => markRead(notification)}>{notification.title}</Link>
                      : notification.title}
                  </p>
                  <p className="feedback-text">{notification.message}</p>
                  <p className="item-meta">{formatDateTime(notification.createdAt)}</p>
                </div>
                {!notification.read && (
                  <button type="button" className="link-button" onClick={() => markRead(notification)}>{t('Mark read')}</button>
                )}
              </li>
            ))}
          </ul>
        )}
        {list.hasMore && (
          <div className="pager">
            <button type="button" className="button button-secondary" disabled={list.loadingMore} onClick={list.loadMore}>
              {list.loadingMore ? t('Loading…') : t('Load more')}
            </button>
          </div>
        )}
      </>}
    </section>
  );
}
