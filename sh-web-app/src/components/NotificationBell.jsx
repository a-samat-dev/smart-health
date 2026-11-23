import { useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router';
import { notificationApi } from '../api/notificationApi';
import { t } from '../i18n';

// How often the unread count is checked while the page is open.
const POLL_MS = 60 * 1000;

/** A bell linking to the notifications page, with how many are unread. Checked on every page and each minute. */
export default function NotificationBell() {
  const [unread, setUnread] = useState(0);
  const { pathname } = useLocation();

  useEffect(() => {
    let current = true;
    const check = () => notificationApi.getNotifications({ unread: true, size: 1 })
      .then((page) => current && setUnread(page.unreadCount))
      .catch(() => {});
    check();
    const timer = setInterval(check, POLL_MS);
    // The notifications page tells the bell when it marks some read.
    window.addEventListener('notifications-changed', check);
    return () => {
      current = false;
      clearInterval(timer);
      window.removeEventListener('notifications-changed', check);
    };
  }, [pathname]);

  return (
    <Link to="/notifications" className="bell" aria-label={unread ? t('Notifications, {count} unread', { count: unread }) : t('Notifications')}>
      <svg viewBox="0 0 24 24" aria-hidden="true">
        <path d="M6 16V11a6 6 0 1 1 12 0v5l2 2H4zM10 20a2 2 0 0 0 4 0" />
      </svg>
      {unread > 0 && <span className="bell-badge">{unread > 99 ? '99+' : unread}</span>}
    </Link>
  );
}
