import axios, {
  AxiosError,
  AxiosHeaders,
  type InternalAxiosRequestConfig,
} from 'axios'

import type { ApiError, TokenPair } from '@/types/api'
import {
  clearTokens,
  getAccessToken,
  getRefreshToken,
  setTokens,
} from '@/utils/tokens'

const baseURL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:1437/api'

export const http = axios.create({
  baseURL,
  headers: { 'Content-Type': 'application/json' },
})

// These endpoints must never trigger the refresh flow (avoids loops and hides real 401s).
const NO_REFRESH_PATHS = [
  '/auth/login',
  '/auth/google',
  '/auth/register',
  '/auth/refresh',
  '/auth/change-password',
]

http.interceptors.request.use((config) => {
  const accessToken = getAccessToken()
  if (accessToken) {
    config.headers.set('Authorization', `Bearer ${accessToken}`)
  }
  return config
})

type RetryableRequest = InternalAxiosRequestConfig & { _retry?: boolean }

let refreshPromise: Promise<string> | null = null

export async function refreshAccessToken(): Promise<string> {
  if (!refreshPromise) {
    const refreshToken = getRefreshToken()
    if (!refreshToken) {
      return Promise.reject(new Error('No refresh token available'))
    }
    refreshPromise = axios
      .post<TokenPair>(`${baseURL}/auth/refresh`, { refreshToken })
      .then((response) => {
        setTokens(response.data)
        return response.data.accessToken
      })
      .finally(() => {
        refreshPromise = null
      })
  }
  return refreshPromise
}

function redirectToLogin(): void {
  if (typeof window === 'undefined' || window.location.pathname === '/login') {
    return
  }
  const redirect = `${window.location.pathname}${window.location.search}`
  window.location.assign(`/login?redirect=${encodeURIComponent(redirect)}`)
}

http.interceptors.response.use(
  (response) => response,
  async (error: AxiosError<ApiError>) => {
    const original = error.config as RetryableRequest | undefined
    const requestUrl = original?.url ?? ''
    const skipRefresh = NO_REFRESH_PATHS.some((path) => requestUrl.startsWith(path))

    if (!original || error.response?.status !== 401 || original._retry || skipRefresh) {
      return Promise.reject(error)
    }

    original._retry = true
    try {
      const accessToken = await refreshAccessToken()
      original.headers = AxiosHeaders.from(original.headers)
      original.headers.set('Authorization', `Bearer ${accessToken}`)
      return http.request(original)
    } catch (refreshError) {
      clearTokens()
      redirectToLogin()
      return Promise.reject(refreshError)
    }
  },
)

export default http
