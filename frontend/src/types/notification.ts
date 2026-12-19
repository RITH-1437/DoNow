import type { IsoInstant, UUID } from './api'

export type NotificationType =
  | 'TASK_ASSIGNED'
  | 'TASK_UPDATED'
  | 'TASK_DUE_SOON'
  | 'PROJECT_MEMBER_ADDED'

export interface NotificationItem {
  id: UUID
  recipientId: UUID
  actorId: UUID | null
  type: NotificationType
  title: string
  message: string
  projectId: UUID | null
  taskId: UUID | null
  read: boolean
  readAt: IsoInstant | null
  createdAt: IsoInstant
}

export interface UnreadCountResponse {
  unreadCount: number
}

export interface ReadAllResponse {
  updatedCount: number
}

export interface NotificationQuery {
  page?: number
  size?: number
  unreadOnly?: boolean
  type?: NotificationType
}
