import { authRequest, withQuery } from './client';

const NOTIFICATIONS_PATH = '/notification-service/api/v1/notifications';

export const notificationApi = {
  /** Your notifications, newest first, with unreadCount over all of them. */
  getNotifications: ({ unread, page = 0, size = 20 } = {}) =>
    authRequest(withQuery(NOTIFICATIONS_PATH, { unread, page, size })),

  markRead: (id, read = true) => authRequest(`${NOTIFICATIONS_PATH}/${id}`, { method: 'PATCH', body: { read } }),

  markAllRead: () => authRequest(NOTIFICATIONS_PATH, { method: 'PATCH', body: { read: true } }),

  getReminders: ({ groupByAppointment = false, appointmentId, page = 0, size = 20 } = {}) =>
    authRequest(withQuery(`${NOTIFICATIONS_PATH}/reminders`, { groupByAppointment, appointmentId, page, size })),

  createReminder: (values) => authRequest(`${NOTIFICATIONS_PATH}/reminders`, { method: 'POST', body: values }),

  updateReminder: (id, values, scope) => authRequest(withQuery(`${NOTIFICATIONS_PATH}/reminders/${id}`, { scope }),
    { method: 'PUT', body: values }),

  deleteReminder: (id, scope) => authRequest(withQuery(`${NOTIFICATIONS_PATH}/reminders/${id}`, { scope }), { method: 'DELETE' }),
};
