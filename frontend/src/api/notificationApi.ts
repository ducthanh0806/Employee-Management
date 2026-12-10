import { requestJson } from './employeeApi';
import type { NotificationItem, NotificationListResponse } from '../types/notification';

export const NOTIFICATIONS_REFRESH_EVENT = 'notifications:refresh';

export function emitNotificationsRefresh(): void {
  window.dispatchEvent(new Event(NOTIFICATIONS_REFRESH_EVENT));
}

export async function fetchNotifications(limit = 30): Promise<NotificationListResponse> {
  return requestJson<NotificationListResponse>(`/notifications?limit=${limit}`);
}

export async function markNotificationRead(id: number): Promise<NotificationItem> {
  return requestJson<NotificationItem>(`/notifications/${id}/read`, {
    method: 'PUT',
  });
}

export async function markAllNotificationsRead(): Promise<void> {
  await requestJson<void>('/notifications/read-all', {
    method: 'PUT',
  });
}

export async function deleteNotification(id: number): Promise<void> {
  await requestJson<void>(`/notifications/${id}`, {
    method: 'DELETE',
  });
}
