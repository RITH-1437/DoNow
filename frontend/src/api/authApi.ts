import { http } from './http'
import type {
  AuthAccount,
  AuthResponse,
  ChangePasswordRequest,
  GoogleLoginRequest,
  LoginRequest,
  RegisterRequest,
  TokenPair,
} from '@/types/api'

export const authApi = {
  register(payload: RegisterRequest): Promise<AuthResponse> {
    return http.post<AuthResponse>('/auth/register', payload).then((response) => response.data)
  },

  login(payload: LoginRequest): Promise<AuthResponse> {
    return http.post<AuthResponse>('/auth/login', payload).then((response) => response.data)
  },

  /** Exchanges a Google Identity Services ID token for a DoNow session (same shape as login). */
  loginWithGoogle(idToken: string): Promise<AuthResponse> {
    const payload: GoogleLoginRequest = { idToken }
    return http.post<AuthResponse>('/auth/google', payload).then((response) => response.data)
  },

  refresh(refreshToken: string): Promise<TokenPair> {
    return http
      .post<TokenPair>('/auth/refresh', { refreshToken })
      .then((response) => response.data)
  },

  logout(refreshToken?: string): Promise<void> {
    const body = refreshToken ? { refreshToken } : {}
    return http.post<void>('/auth/logout', body).then(() => undefined)
  },

  getMe(): Promise<AuthAccount> {
    return http.get<AuthAccount>('/auth/me').then((response) => response.data)
  },

  changePassword(payload: ChangePasswordRequest): Promise<void> {
    return http.put<void>('/auth/change-password', payload).then(() => undefined)
  },
}
