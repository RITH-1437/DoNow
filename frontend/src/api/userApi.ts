import { http } from './http'
import type {
  Page,
  UpdateProfileRequest,
  UserProfile,
  UserSummary,
} from '@/types/api'

export const userApi = {
  getMe(): Promise<UserProfile> {
    return http.get<UserProfile>('/users/me').then((response) => response.data)
  },

  updateMe(payload: UpdateProfileRequest): Promise<UserProfile> {
    return http.put<UserProfile>('/users/me', payload).then((response) => response.data)
  },

  getById(userId: string): Promise<UserSummary> {
    return http.get<UserSummary>(`/users/${userId}`).then((response) => response.data)
  },

  search(query: string, page = 0, size = 20): Promise<Page<UserSummary>> {
    return http
      .get<Page<UserSummary>>('/users/search', { params: { q: query, page, size } })
      .then((response) => response.data)
  },
}
