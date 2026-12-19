<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { KeyRound, Loader2, Save, ShieldCheck } from '@lucide/vue'

import AvatarBadge from '@/components/AvatarBadge.vue'
import ErrorBanner from '@/components/ErrorBanner.vue'
import PasswordField from '@/components/PasswordField.vue'
import { useAuthStore } from '@/stores/auth'
import { useUserStore } from '@/stores/user'
import type { ApiError } from '@/types/api'
import { fieldErrorsToRecord, toApiError } from '@/utils/errors'

const auth = useAuthStore()
const users = useUserStore()

const form = reactive({
  displayName: '',
  avatarUrl: '',
  bio: '',
  timezone: 'UTC',
})
const profileErrors = ref<Record<string, string>>({})
const profileMessage = ref<string | null>(null)
const profileSuccess = ref<string | null>(null)
const saving = ref(false)

const passwordForm = reactive({
  currentPassword: '',
  newPassword: '',
  confirmPassword: '',
})
const passwordErrors = ref<Record<string, string>>({})
const passwordMessage = ref<string | null>(null)
const passwordSuccess = ref<string | null>(null)
const changingPassword = ref(false)

const timezones = [
  'UTC',
  'Africa/Cairo',
  'Africa/Johannesburg',
  'America/Chicago',
  'America/Denver',
  'America/Los_Angeles',
  'America/New_York',
  'America/Sao_Paulo',
  'Asia/Dubai',
  'Asia/Jakarta',
  'Asia/Kolkata',
  'Asia/Singapore',
  'Asia/Tokyo',
  'Australia/Sydney',
  'Europe/Berlin',
  'Europe/London',
  'Europe/Madrid',
  'Europe/Paris',
  'Europe/Warsaw',
  'Pacific/Auckland',
]

onMounted(async () => {
  if (!users.profile) {
    try {
      await users.fetchProfile()
    } catch {
      // The error banner is rendered from users.error.
    }
  }
})

watch(() => users.profile, syncForm, { immediate: true })

function syncForm(): void {
  const profile = users.profile
  if (!profile) return
  form.displayName = profile.displayName
  form.avatarUrl = profile.avatarUrl ?? ''
  form.bio = profile.bio ?? ''
  form.timezone = profile.timezone || 'UTC'
}

const initialsName = computed(
  () => form.displayName.trim() || users.profile?.displayName || 'DoNow user',
)
const previewUrl = computed(() => form.avatarUrl.trim())
const email = computed(
  () => users.profile?.email || auth.user?.email || auth.account?.email || '',
)
const memberSince = computed(() => {
  const createdAt = users.profile?.createdAt
  if (!createdAt) return '-'
  return new Date(createdAt).toLocaleDateString(undefined, {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
  })
})

async function saveProfile(): Promise<void> {
  profileMessage.value = null
  profileSuccess.value = null

  const errors: Record<string, string> = {}
  const displayName = form.displayName.trim()
  const avatarUrl = form.avatarUrl.trim()
  const timezone = form.timezone.trim()

  if (!displayName) {
    errors.displayName = 'Display name is required'
  } else if (displayName.length > 80) {
    errors.displayName = 'Display name must be 80 characters or fewer'
  }
  if (avatarUrl && !/^https?:\/\//i.test(avatarUrl)) {
    errors.avatarUrl = 'Use an absolute http(s) URL'
  }
  if (form.bio.length > 500) {
    errors.bio = 'Bio must be 500 characters or fewer'
  }
  if (!timezone) {
    errors.timezone = 'Timezone is required'
  }

  profileErrors.value = errors
  if (Object.keys(errors).length > 0) {
    return
  }

  saving.value = true
  try {
    await users.updateProfile({
      displayName,
      avatarUrl,
      bio: form.bio.trim(),
      timezone,
    })
    profileSuccess.value = 'Profile updated.'
  } catch (caught) {
    const apiError: ApiError = toApiError(caught)
    profileMessage.value = apiError.message
    profileErrors.value = fieldErrorsToRecord(apiError)
  } finally {
    saving.value = false
  }
}

async function changePassword(): Promise<void> {
  passwordMessage.value = null
  passwordSuccess.value = null

  const errors: Record<string, string> = {}
  if (!passwordForm.currentPassword) {
    errors.currentPassword = 'Current password is required'
  }
  if (!passwordForm.newPassword) {
    errors.newPassword = 'New password is required'
  } else if (passwordForm.newPassword.length < 8) {
    errors.newPassword = 'Password must be at least 8 characters'
  } else if (passwordForm.newPassword.length > 72) {
    errors.newPassword = 'Password must be 72 characters or fewer'
  } else if (passwordForm.newPassword === passwordForm.currentPassword) {
    errors.newPassword = 'New password must be different from the current password'
  }
  if (passwordForm.confirmPassword !== passwordForm.newPassword) {
    errors.confirmPassword = 'Passwords do not match'
  }

  passwordErrors.value = errors
  if (Object.keys(errors).length > 0) {
    return
  }

  changingPassword.value = true
  try {
    await auth.changePassword(passwordForm.currentPassword, passwordForm.newPassword)
    passwordSuccess.value = 'Password changed. Other sessions have been signed out.'
    passwordForm.currentPassword = ''
    passwordForm.newPassword = ''
    passwordForm.confirmPassword = ''
  } catch (caught) {
    const apiError: ApiError = toApiError(caught)
    passwordMessage.value = apiError.message
    passwordErrors.value = fieldErrorsToRecord(apiError)
  } finally {
    changingPassword.value = false
  }
}
</script>

<template>
  <div class="page profile-page">
    <header class="page-head">
      <div>
        <div class="eyebrow-row">
          <span class="eyebrow">Account</span>
          <span class="badge badge-live">Live API</span>
        </div>
        <h1 class="page-title">Profile</h1>
        <p class="page-subtitle">Your personal account details across DoNow.</p>
      </div>
    </header>

    <ErrorBanner :message="users.error" />

    <div class="profile-layout">
      <section class="card profile-card">
        <div class="avatar-row">
          <AvatarBadge :name="initialsName" :src="previewUrl || null" size="lg" />
          <div class="avatar-copy">
            <h2>{{ initialsName }}</h2>
            <p>{{ email }}</p>
            <span class="badge badge-soft">Personal account</span>
          </div>
          <div class="avatar-hint">
            <span class="hint-dot"></span>
            Changes save to the live profile API
          </div>
        </div>

        <ErrorBanner :message="profileMessage" />
        <ErrorBanner :message="profileSuccess" tone="success" />

        <form novalidate class="profile-form" @submit.prevent="saveProfile">
          <div class="form-grid">
            <div class="field">
              <label for="profile-name" class="label">Display name</label>
              <input
                id="profile-name"
                v-model="form.displayName"
                class="input"
                type="text"
                autocomplete="name"
                placeholder="Your name"
                :aria-invalid="Boolean(profileErrors.displayName)"
              />
              <p v-if="profileErrors.displayName" class="field-error">{{ profileErrors.displayName }}</p>
            </div>

            <div class="field">
              <label for="profile-timezone" class="label">Timezone</label>
              <input
                id="profile-timezone"
                v-model="form.timezone"
                class="input"
                type="text"
                list="timezone-options"
                placeholder="Europe/London"
                :aria-invalid="Boolean(profileErrors.timezone)"
              />
              <datalist id="timezone-options">
                <option v-for="zone in timezones" :key="zone" :value="zone"></option>
              </datalist>
              <p v-if="profileErrors.timezone" class="field-error">{{ profileErrors.timezone }}</p>
              <p v-else class="field-hint">Any valid IANA timezone.</p>
            </div>
          </div>

          <div class="field">
            <label for="profile-avatar" class="label">Avatar URL</label>
            <input
              id="profile-avatar"
              v-model="form.avatarUrl"
              class="input"
              type="url"
              placeholder="https://example.com/avatar.png"
              :aria-invalid="Boolean(profileErrors.avatarUrl)"
            />
            <p v-if="profileErrors.avatarUrl" class="field-error">{{ profileErrors.avatarUrl }}</p>
            <p v-else class="field-hint">Leave blank to use your initials. http(s) URLs only.</p>
          </div>

          <div class="field">
            <div class="label-row">
              <label for="profile-bio" class="label">Bio</label>
              <span class="counter tabular">{{ form.bio.length }}/500</span>
            </div>
            <textarea
              id="profile-bio"
              v-model="form.bio"
              class="textarea"
              rows="4"
              maxlength="500"
              placeholder="A sentence about what you do."
            ></textarea>
            <p v-if="profileErrors.bio" class="field-error">{{ profileErrors.bio }}</p>
          </div>

          <div class="form-actions">
            <button class="btn btn-primary" type="submit" :disabled="saving">
              <Loader2 v-if="saving" :size="17" class="spin" />
              <Save v-else :size="17" />
              {{ saving ? 'Saving…' : 'Save changes' }}
            </button>
          </div>
        </form>
      </section>

      <aside class="profile-side">
        <section class="card account-card">
          <div class="side-head">
            <h2 class="card-title">Account</h2>
            <span class="badge">Read only</span>
          </div>
          <dl class="account-list">
            <div>
              <dt>Email</dt>
              <dd>{{ email }}</dd>
            </div>
            <div>
              <dt>Member since</dt>
              <dd>{{ memberSince }}</dd>
            </div>
          </dl>
          <p class="account-note">Your email is linked to your sign-in method.</p>
        </section>

        <section class="card password-card">
          <div class="password-head">
            <span class="password-icon"><ShieldCheck :size="19" /></span>
            <div>
              <h2 class="card-title">Change password</h2>
              <p class="card-subtitle">Use at least 8 characters.</p>
            </div>
          </div>

          <ErrorBanner :message="passwordMessage" />
          <ErrorBanner :message="passwordSuccess" tone="success" />

          <form novalidate @submit.prevent="changePassword">
            <PasswordField
              id="current-password"
              v-model="passwordForm.currentPassword"
              label="Current password"
              autocomplete="current-password"
              :error="passwordErrors.currentPassword"
            />
            <PasswordField
              id="new-password"
              v-model="passwordForm.newPassword"
              label="New password"
              autocomplete="new-password"
              :error="passwordErrors.newPassword"
            />
            <PasswordField
              id="confirm-new-password"
              v-model="passwordForm.confirmPassword"
              label="Confirm new password"
              autocomplete="new-password"
              :error="passwordErrors.confirmPassword"
            />

            <button class="btn btn-ghost btn-block" type="submit" :disabled="changingPassword">
              <Loader2 v-if="changingPassword" :size="17" class="spin" />
              <KeyRound v-else :size="17" />
              {{ changingPassword ? 'Updating…' : 'Update password' }}
            </button>
          </form>
        </section>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.eyebrow-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.profile-layout {
  display: grid;
  grid-template-columns: minmax(0, 1.35fr) minmax(300px, 0.85fr);
  gap: 16px;
  align-items: start;
  margin-top: 4px;
}

.profile-card {
  padding: clamp(20px, 3vw, 28px);
}

.avatar-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 18px;
  margin-bottom: 22px;
  padding-bottom: 22px;
  border-bottom: 1px solid var(--line);
}

.avatar-copy {
  min-width: 0;
  flex: 1;
}

.avatar-copy h2 {
  margin: 0 0 2px;
  font-size: 1.1rem;
  font-weight: 750;
}

.avatar-copy p {
  margin: 0 0 7px;
  overflow: hidden;
  color: var(--muted);
  font-size: 0.8rem;
  text-overflow: ellipsis;
}

.avatar-hint {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 9px;
  border: 1px solid var(--line);
  border-radius: 999px;
  color: var(--muted);
  font-size: 0.66rem;
  font-weight: 600;
}

.hint-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--lime);
}

.profile-form {
  display: block;
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.label-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.counter {
  color: var(--muted);
  font-size: 0.7rem;
}

.form-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 8px;
}

.profile-side {
  display: grid;
  gap: 16px;
}

.account-card,
.password-card {
  padding: 20px;
}

.side-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.account-list {
  display: grid;
  gap: 13px;
  margin: 16px 0 0;
}

.account-list div {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 11px;
  border-bottom: 1px dashed var(--line);
}

.account-list div:last-child {
  padding-bottom: 0;
  border-bottom: 0;
}

.account-list dt {
  color: var(--muted);
  font-size: 0.76rem;
}

.account-list dd {
  margin: 0;
  color: var(--ink);
  font-size: 0.82rem;
  font-weight: 650;
  text-align: right;
  word-break: break-all;
}

.account-note {
  margin: 16px 0 0;
  color: var(--muted);
  font-size: 0.72rem;
  line-height: 1.5;
}

.password-head {
  display: flex;
  align-items: flex-start;
  gap: 11px;
  margin-bottom: 16px;
}

.password-head h2 {
  margin: 0 0 2px;
}

.password-icon {
  display: grid;
  place-items: center;
  flex: none;
  width: 38px;
  height: 38px;
  border-radius: 11px;
  background: var(--lime-tint);
  color: var(--lime-deep);
}

@media (max-width: 1000px) {
  .profile-layout {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 560px) {
  .form-grid {
    grid-template-columns: 1fr;
  }

  .avatar-row {
    flex-direction: column;
    align-items: flex-start;
  }

  .avatar-hint {
    display: none;
  }
}
</style>
