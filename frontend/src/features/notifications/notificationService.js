import api from '../../lib/axios';

// STU-A09 in-app inbox. Every endpoint is scoped to the signed-in user on the
// server (the recipient is derived from the JWT, never from a parameter), so there
// is deliberately no userId argument anywhere in this module.

export async function getNotifications() {
  const res = await api.get('/notifications');
  return res.data;
}

export async function getUnreadNotificationCount() {
  const res = await api.get('/notifications/unread-count');
  return res.data;
}

export async function markNotificationRead(notificationId) {
  const res = await api.post(`/notifications/${notificationId}/read`);
  return res.data;
}

export async function markAllNotificationsRead() {
  const res = await api.post('/notifications/read-all');
  return res.data;
}
