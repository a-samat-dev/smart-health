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
      <h1 className="notifications-title">{t('Notifications')}</h1>
      {isPatient && (
        <div className="page-tabs" role="group" aria-label={t('Notification view')}>
          <button type="button" aria-pressed={!configured} onClick={() => setConfigured(false)}>{t('Inbox')}</button>
          <button type="button" aria-pressed={configured} onClick={() => setConfigured(true)}>{t('Configured')}</button>
        </div>
      )}
      {!showConfigured && (
        <div className="notifications-toolbar">
          <div className="segmented segmented-small" role="group" aria-label={t('Show')}>
            <button type="button" aria-pressed={!unreadOnly} onClick={() => setUnreadOnly(false)}>{t('All')}</button>
            <button type="button" aria-pressed={unreadOnly} onClick={() => setUnreadOnly(true)}>{t('Unread')}</button>
          </div>
          {/* Shown only when there is something to mark, instead of a button that does nothing. */}
          {list.items?.some((notification) => !notification.read) && (
            <button type="button" className="link-button" onClick={markAllRead}>{t('Mark all read')}</button>
          )}
        </div>
      )}
      {showConfigured ? <ConfiguredNotifications /> : <>
        <ErrorMessage error={list.error ?? error} />
        {!list.items && !list.error && <p className="hint">{t('Loading notifications…')}</p>}
        {list.items?.length === 0 && (
          <div className="empty-state notifications-empty">
            <svg className="notifications-empty-icon" viewBox="0 0 24 24" aria-hidden="true">
              <path d="M6 8a6 6 0 1 1 12 0c0 7 3 9 3 9H3s3-2 3-9" />
              <path d="M10.3 21a1.94 1.94 0 0 0 3.4 0" />
            </svg>
            <p className="notifications-empty-title">{unreadOnly ? t('Nothing unread.') : t('No notifications yet.')}</p>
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
