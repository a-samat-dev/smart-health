import { authRequest, withQuery } from './client';

const NOTIFICATIONS_PATH = '/notification-service/api/v1/notifications';

export const notificationApi = {
  /** Your notifications, newest first, with unreadCount over all of them. */
  getNotifications: ({ unread, page = 0, size = 20 } = {}) =>
    authRequest(withQuery(NOTIFICATIONS_PATH, { unread, page, size })),

  markRead: (id, read = true) => authRequest(`${NOTIFICATIONS_PATH}/${id}`, { method: 'PATCH', body: { read } }),

  markAllRead: () => authRequest(NOTIFICATIONS_PATH, { method: 'PATCH', body: { read: true } }),
};
