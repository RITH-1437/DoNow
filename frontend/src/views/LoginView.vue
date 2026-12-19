<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Loader2, LogIn } from '@lucide/vue'

import ErrorBanner from '@/components/ErrorBanner.vue'
import PasswordField from '@/components/PasswordField.vue'
import GoogleSignInButton from '@/components/auth/GoogleSignInButton.vue'
import { useAuthStore } from '@/stores/auth'
import type { ApiError } from '@/types/api'
import { EMAIL_PATTERN, fieldErrorsToRecord, toApiError } from '@/utils/errors'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const form = reactive({ email: '', password: '' })
const fieldErrors = ref<Record<string, string>>({})
const error = ref<string | null>(null)
const submitting = ref(false)
const googleSubmitting = ref(false)

function validate(): boolean {
  const errors: Record<string, string> = {}
  if (!form.email.trim()) {
    errors.email = 'Email is required'
  } else if (!EMAIL_PATTERN.test(form.email.trim())) {
    errors.email = 'Enter a valid email address'
  }
  if (!form.password) {
    errors.password = 'Password is required'
  }
  fieldErrors.value = errors
  return Object.keys(errors).length === 0
}

function safeRedirect(): string {
  const redirect = route.query.redirect
  if (typeof redirect === 'string' && redirect.startsWith('/') && !redirect.startsWith('//')) {
    return redirect
  }
  return '/dashboard'
}

async function submit(): Promise<void> {
  error.value = null
  if (!validate()) {
    return
  }

  submitting.value = true
  try {
    await auth.login(form.email.trim(), form.password)
    await router.replace(safeRedirect())
  } catch (caught) {
    const apiError: ApiError = toApiError(caught)
    error.value = apiError.message
    fieldErrors.value = fieldErrorsToRecord(apiError)
  } finally {
    submitting.value = false
  }
}

async function onGoogleCredential(idToken: string): Promise<void> {
  if (googleSubmitting.value || submitting.value) {
    return
  }
  error.value = null
  fieldErrors.value = {}
  googleSubmitting.value = true
  try {
    await auth.loginWithGoogle(idToken)
    await router.replace(safeRedirect())
  } catch (caught) {
    error.value = toApiError(caught).message
  } finally {
    googleSubmitting.value = false
  }
}

function onGoogleError(message: string): void {
  error.value = message
}
</script>

<template>
  <div class="auth-form">
    <div class="form-badge" aria-hidden="true">
      <LogIn :size="21" />
    </div>

    <header class="form-head">
      <p class="eyebrow">Welcome back</p>
      <h2 class="form-title">Sign in to DoNow</h2>
      <p class="form-subtitle">Pick up right where your team left off.</p>
    </header>

    <ErrorBanner :message="error" />

    <form novalidate @submit.prevent="submit">
      <div class="field">
        <label for="login-email" class="label">Email</label>
        <input
          id="login-email"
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
        id="login-password"
        v-model="form.password"
        label="Password"
        autocomplete="current-password"
        placeholder="Your password"
        :error="fieldErrors.password"
      />

      <button class="btn btn-primary btn-block" type="submit" :disabled="submitting || googleSubmitting">
        <Loader2 v-if="submitting" :size="18" class="spin" />
        <LogIn v-else :size="18" />
        {{ submitting ? 'Signing in…' : 'Sign in' }}
      </button>
    </form>

    <div class="auth-divider" role="separator">or continue with</div>

    <GoogleSignInButton
      text="signin_with"
      :loading="googleSubmitting"
      :disabled="submitting"
      @credential="onGoogleCredential"
      @error="onGoogleError"
    />

    <p class="form-footer">
      New to DoNow?
      <RouterLink :to="{ name: 'register' }">Create an account</RouterLink>
    </p>
  </div>
</template>
