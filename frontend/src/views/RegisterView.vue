<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Loader2, UserPlus } from '@lucide/vue'

import ErrorBanner from '@/components/ErrorBanner.vue'
import PasswordField from '@/components/PasswordField.vue'
import { useAuthStore } from '@/stores/auth'
import type { ApiError } from '@/types/api'
import { EMAIL_PATTERN, fieldErrorsToRecord, toApiError } from '@/utils/errors'

const auth = useAuthStore()
const router = useRouter()

const form = reactive({
  displayName: '',
  email: '',
  password: '',
  confirmPassword: '',
})
const fieldErrors = ref<Record<string, string>>({})
const error = ref<string | null>(null)
const submitting = ref(false)

function validate(): boolean {
  const errors: Record<string, string> = {}

  if (!form.displayName.trim()) {
    errors.displayName = 'Display name is required'
  } else if (form.displayName.trim().length > 80) {
    errors.displayName = 'Display name must be 80 characters or fewer'
  }

  if (!form.email.trim()) {
    errors.email = 'Email is required'
  } else if (!EMAIL_PATTERN.test(form.email.trim())) {
    errors.email = 'Enter a valid email address'
  }

  if (!form.password) {
    errors.password = 'Password is required'
  } else if (form.password.length < 8) {
    errors.password = 'Password must be at least 8 characters'
  } else if (form.password.length > 72) {
    errors.password = 'Password must be 72 characters or fewer'
  }

  if (form.confirmPassword !== form.password) {
    errors.confirmPassword = 'Passwords do not match'
  }

  fieldErrors.value = errors
  return Object.keys(errors).length === 0
}

async function submit(): Promise<void> {
  error.value = null
  if (!validate()) {
    return
  }

  submitting.value = true
  try {
    await auth.register(form.displayName.trim(), form.email.trim(), form.password)
    await router.replace({ name: 'dashboard' })
  } catch (caught) {
    const apiError: ApiError = toApiError(caught)
    error.value = apiError.message
    fieldErrors.value = fieldErrorsToRecord(apiError)
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="auth-form">
    <header class="form-head">
      <p class="eyebrow">Get started</p>
      <h2 class="form-title">Create your DoNow account</h2>
      <p class="form-subtitle">A calmer way to run projects and finish tasks.</p>
    </header>

    <ErrorBanner :message="error" />

    <form novalidate @submit.prevent="submit">
      <div class="field">
        <label for="register-name" class="label">Display name</label>
        <input
          id="register-name"
          v-model="form.displayName"
          class="input"
          type="text"
          name="displayName"
          autocomplete="name"
          placeholder="Ada Lovelace"
          :aria-invalid="Boolean(fieldErrors.displayName)"
        />
        <p v-if="fieldErrors.displayName" class="field-error">{{ fieldErrors.displayName }}</p>
      </div>

      <div class="field">
        <label for="register-email" class="label">Email</label>
        <input
          id="register-email"
          v-model="form.email"
          class="input"
          type="email"
          name="email"
          autocomplete="email"
          placeholder="you@company.com"
          :aria-invalid="Boolean(fieldErrors.email)"
        />
        <p v-if="fieldErrors.email" class="field-error">{{ fieldErrors.email }}</p>
      </div>

      <PasswordField
        id="register-password"
        v-model="form.password"
        label="Password"
        autocomplete="new-password"
        placeholder="At least 8 characters"
        :error="fieldErrors.password"
      />

      <PasswordField
        id="register-confirm"
        v-model="form.confirmPassword"
        label="Confirm password"
        autocomplete="new-password"
        placeholder="Repeat your password"
        :error="fieldErrors.confirmPassword"
      />

      <button class="btn btn-primary btn-block" type="submit" :disabled="submitting">
        <Loader2 v-if="submitting" :size="18" class="spin" />
        <UserPlus v-else :size="18" />
        {{ submitting ? 'Creating account…' : 'Create account' }}
      </button>
    </form>

    <p class="form-footer">
      Already have an account?
      <RouterLink :to="{ name: 'login' }">Sign in</RouterLink>
    </p>
  </div>
</template>
