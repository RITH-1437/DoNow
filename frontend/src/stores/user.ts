import { ref } from 'vue'
import { defineStore } from 'pinia'

import { userApi } from '@/api/userApi'
import type { UpdateProfileRequest, UserProfile } from '@/types/api'
import { toApiError } from '@/utils/errors'

export const useUserStore = defineStore('user', () => {
  const profile = ref<UserProfile | null>(null)
  const loading = ref(false)
  const saving = ref(false)
  const error = ref<string | null>(null)

  async function fetchProfile(): Promise<UserProfile> {
    loading.value = true
    error.value = null
    try {
      profile.value = await userApi.getMe()
      return profile.value
    } catch (caught) {
      error.value = toApiError(caught).message
      throw caught
    } finally {
      loading.value = false
    }
  }

  async function updateProfile(payload: UpdateProfileRequest): Promise<UserProfile> {
    saving.value = true
    error.value = null
    try {
      profile.value = await userApi.updateMe(payload)
      return profile.value
    } catch (caught) {
      error.value = toApiError(caught).message
      throw caught
    } finally {
      saving.value = false
    }
  }

  function reset(): void {
    profile.value = null
    loading.value = false
    saving.value = false
    error.value = null
  }

  return {
    profile,
    loading,
    saving,
    error,
    fetchProfile,
    updateProfile,
    reset,
  }
})
