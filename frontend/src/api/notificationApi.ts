import { http } from './http'
import type { Page, UUID } from '@/types/api'
import type {
  NotificationItem,
  NotificationQuery,
  ReadAllResponse,
  UnreadCountResponse,
} from '@/types/notification'

export const notificationApi = {
  getNotifications(query: NotificationQuery = {}): Promise<Page<NotificationItem>> {
    const params: Record<string, string | number | boolean> = {
      page: query.page ?? 0,
      size: query.size ?? 20,
      unreadOnly: query.unreadOnly ?? false,
    }
    if (query.type) {
      params.type = query.type
    }
    return http
      .get<Page<NotificationItem>>('/notifications', { params })
      .then((response) => response.data)
  },

  getUnreadCount(): Promise<UnreadCountResponse> {
    return http
      .get<UnreadCountResponse>('/notifications/unread-count')
      .then((response) => response.data)
  },

  markAsRead(notificationId: UUID): Promise<NotificationItem> {
    return http
      .patch<NotificationItem>(`/notifications/${notificationId}/read`)
      .then((response) => response.data)
  },

  markAllAsRead(): Promise<ReadAllResponse> {
    return http
      .patch<ReadAllResponse>('/notifications/read-all')
      .then((response) => response.data)
  },

  deleteNotification(notificationId: UUID): Promise<void> {
    return http
      .delete<void>(`/notifications/${notificationId}`)
      .then(() => undefined)
  },
}
