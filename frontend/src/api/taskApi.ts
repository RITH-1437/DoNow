import { http } from './http'
import type { IsoInstant, UUID } from '@/types/api'
import type { TaskPriority, TaskStatus } from '@/types/domain'

export interface TaskDto {
  id: UUID
  ownerId: UUID
  projectId: UUID | null
  title: string
  description: string | null
  status: TaskStatus
  priority: TaskPriority
  dueDate: IsoInstant | null
  completedAt: IsoInstant | null
  createdAt: IsoInstant
  updatedAt: IsoInstant
}

export interface CreateTaskPayload {
  title: string
  description?: string
  projectId?: UUID | null
  status?: TaskStatus
  priority?: TaskPriority
  dueDate?: IsoInstant | null
}

export interface UpdateTaskPayload {
  title?: string
  description?: string
  projectId?: UUID | null
  clearProject?: boolean
  status?: TaskStatus
  priority?: TaskPriority
  dueDate?: IsoInstant | null
}

export const taskApi = {
  list(projectId?: UUID): Promise<TaskDto[]> {
    const params = projectId ? { projectId } : undefined
    return http.get<TaskDto[]>('/tasks', { params }).then((response) => response.data)
  },

  create(payload: CreateTaskPayload): Promise<TaskDto> {
    return http.post<TaskDto>('/tasks', payload).then((response) => response.data)
  },

  update(taskId: UUID, payload: UpdateTaskPayload): Promise<TaskDto> {
    return http.put<TaskDto>(`/tasks/${taskId}`, payload).then((response) => response.data)
  },

  updateStatus(taskId: UUID, status: TaskStatus): Promise<TaskDto> {
    return http
      .patch<TaskDto>(`/tasks/${taskId}/status`, { status })
      .then((response) => response.data)
  },

  remove(taskId: UUID): Promise<void> {
    return http.delete<void>(`/tasks/${taskId}`).then(() => undefined)
  },
}
