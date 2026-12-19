import { computed, ref } from 'vue'
import { defineStore } from 'pinia'

import { authApi } from '@/api/authApi'
import { useNotificationStore } from '@/stores/notification'
import { usePreviewStore } from '@/stores/preview'
import { useUserStore } from '@/stores/user'
import type { AuthAccount, AuthResponse, AuthUser, TokenPair } from '@/types/api'
import { clearTokens, getRefreshToken, setTokens } from '@/utils/tokens'

let hydrationPromise: Promise<void> | null = null

export const useAuthStore = defineStore('auth', () => {
  const accessToken = ref<string | null>(null)
  const refreshToken = ref<string | null>(getRefreshToken())
  const user = ref<AuthUser | null>(null)
  const account = ref<AuthAccount | null>(null)
  const initialized = ref(false)

  const isAuthenticated = computed(() => Boolean(accessToken.value))

  function applyTokens(tokens: TokenPair): void {
    setTokens(tokens)
    accessToken.value = tokens.accessToken
    refreshToken.value = tokens.refreshToken
  }

  function clearSession(): void {
    clearTokens()
    accessToken.value = null
    refreshToken.value = null
    user.value = null
    account.value = null
    useUserStore().reset()
    usePreviewStore().reset()
    useNotificationStore().reset()
  }

  async function init(): Promise<void> {
    if (initialized.value) {
      return
    }
    if (!hydrationPromise) {
      hydrationPromise = (async () => {
        const storedRefreshToken = getRefreshToken()
        if (storedRefreshToken) {
          try {
            const tokens = await authApi.refresh(storedRefreshToken)
            applyTokens(tokens)
            try {
              account.value = await authApi.getMe()
            } catch {
              account.value = null
            }
          } catch {
            clearSession()
          }
        }
        initialized.value = true
      })().finally(() => {
        hydrationPromise = null
      })
    }
    await hydrationPromise
  }

  async function login(email: string, password: string): Promise<AuthResponse> {
    const response = await authApi.login({ email, password })
    return startSession(response)
  }

  async function loginWithGoogle(idToken: string): Promise<AuthResponse> {
    const response = await authApi.loginWithGoogle(idToken)
    return startSession(response)
  }

  function startSession(response: AuthResponse): AuthResponse {
    applyTokens(response)
    user.value = response.user
    account.value = null
    return response
  }

  async function register(
    displayName: string,
    email: string,
    password: string,
  ): Promise<AuthResponse> {
    const response = await authApi.register({ displayName, email, password })
    applyTokens(response)
    user.value = response.user
    account.value = null
    return response
  }

  async function logout(): Promise<void> {
    const token = getRefreshToken()
    try {
      if (token) {
        await authApi.logout(token)
      }
    } catch {
      // Best effort: local state is cleared regardless.
    }
    clearSession()
  }

  async function changePassword(currentPassword: string, newPassword: string): Promise<void> {
    await authApi.changePassword({ currentPassword, newPassword })
  }

  return {
    accessToken,
    refreshToken,
    user,
    account,
    initialized,
    isAuthenticated,
    init,
    login,
    loginWithGoogle,
    register,
    logout,
    changePassword,
  }
})
