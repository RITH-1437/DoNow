import { http } from './http'
import type { IsoInstant, UUID } from '@/types/api'

export interface ProjectDto {
  id: UUID
  ownerId: UUID
  name: string
  description: string | null
  color: string
  createdAt: IsoInstant
  updatedAt: IsoInstant
}

export interface CreateProjectPayload {
  name: string
  description?: string
  color?: string
}

export interface UpdateProjectPayload {
  name?: string
  description?: string
  color?: string
}

export const projectApi = {
  list(): Promise<ProjectDto[]> {
    return http.get<ProjectDto[]>('/projects').then((response) => response.data)
  },

  create(payload: CreateProjectPayload): Promise<ProjectDto> {
    return http.post<ProjectDto>('/projects', payload).then((response) => response.data)
  },

  update(projectId: UUID, payload: UpdateProjectPayload): Promise<ProjectDto> {
    return http.put<ProjectDto>(`/projects/${projectId}`, payload).then((response) => response.data)
  },

  remove(projectId: UUID): Promise<void> {
    return http.delete<void>(`/projects/${projectId}`).then(() => undefined)
  },
}
