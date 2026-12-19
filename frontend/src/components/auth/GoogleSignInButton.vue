<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Loader2 } from '@lucide/vue'

import { useGoogleSignIn } from '@/composables/useGoogleSignIn'
import { useTheme } from '@/composables/useTheme'
import type { GoogleAccountsId, GoogleButtonConfiguration } from '@/types/google-gsi'

const props = withDefaults(
  defineProps<{
    /** Button label variant rendered by Google. */
    text?: NonNullable<GoogleButtonConfiguration['text']>
    /** Shows an overlay spinner while the parent exchanges the ID token. */
    loading?: boolean
    disabled?: boolean
  }>(),
  { text: 'continue_with', loading: false, disabled: false },
)

const emit = defineEmits<{
  /** Google ID token (JWT) to send to `POST /api/auth/google`. */
  credential: [idToken: string]
  error: [message: string]
}>()

const { clientId, isConfigured, load } = useGoogleSignIn()
const { isDark } = useTheme()

const host = ref<HTMLDivElement | null>(null)
const container = ref<HTMLDivElement | null>(null)
const status = ref<'loading' | 'ready' | 'failed'>('loading')
const loadError = ref<string | null>(null)

let gsi: GoogleAccountsId | null = null
let resizeObserver: ResizeObserver | null = null
let lastWidth = 0

const blocked = computed(() => props.loading || props.disabled)

function renderButton(): void {
  if (!gsi || !host.value || !container.value) {
    return
  }
  // GIS buttons accept a width between 200 and 400 px.
  const width = Math.round(Math.min(Math.max(container.value.clientWidth, 200), 400))
  lastWidth = width
  host.value.innerHTML = ''
  gsi.renderButton(host.value, {
    type: 'standard',
    theme: isDark.value ? 'filled_black' : 'outline',
    size: 'large',
    text: props.text,
    shape: 'pill',
    logo_alignment: 'center',
    width,
  })
}

async function setup(): Promise<void> {
  if (!isConfigured) {
    return
  }
  status.value = 'loading'
  loadError.value = null
  try {
    gsi = await load()
    gsi.initialize({
      client_id: clientId,
      callback: (response) => {
        if (response?.credential) {
          emit('credential', response.credential)
        } else {
          emit('error', 'Google did not return a credential. Please try again.')
        }
      },
      ux_mode: 'popup',
      auto_select: false,
      cancel_on_tap_outside: true,
      context: props.text === 'signup_with' ? 'signup' : 'signin',
      itp_support: true,
    })
    status.value = 'ready'
    await nextTick()
    renderButton()
  } catch (caught) {
    status.value = 'failed'
    loadError.value = caught instanceof Error ? caught.message : 'Unable to load Google Sign-In.'
  }
}

onMounted(() => {
  void setup()
  if (typeof ResizeObserver !== 'undefined' && container.value) {
    resizeObserver = new ResizeObserver(() => {
      const width = container.value?.clientWidth ?? 0
      if (status.value === 'ready' && Math.abs(Math.min(Math.max(width, 200), 400) - lastWidth) > 8) {
        renderButton()
      }
    })
    resizeObserver.observe(container.value)
  }
})

onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  gsi?.cancel()
})

watch(isDark, () => {
  if (status.value === 'ready') {
    renderButton()
  }
})
</script>

<template>
  <div ref="container" class="google-signin" :class="{ 'is-blocked': blocked }">
    <p v-if="!isConfigured" class="google-hint" role="note">
      <svg class="google-glyph" viewBox="0 0 48 48" aria-hidden="true">
        <path fill="#FFC107" d="M43.6 20.5H42V20H24v8h11.3C33.7 32.7 29.2 36 24 36c-6.6 0-12-5.4-12-12s5.4-12 12-12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 12.9 4 4 12.9 4 24s8.9 20 20 20 20-8.9 20-20c0-1.3-.1-2.4-.4-3.5z" />
        <path fill="#FF3D00" d="m6.3 14.7 6.6 4.8C14.7 15.1 19 12 24 12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 16.3 4 9.7 8.3 6.3 14.7z" />
        <path fill="#4CAF50" d="M24 44c5.2 0 9.9-2 13.4-5.2l-6.2-5.2C29.2 35.1 26.7 36 24 36c-5.2 0-9.6-3.3-11.3-7.9l-6.5 5C9.5 39.6 16.2 44 24 44z" />
        <path fill="#1976D2" d="M43.6 20.5H42V20H24v8h11.3c-.8 2.2-2.2 4.2-4.1 5.6l6.2 5.2C37 39.2 44 34 44 24c0-1.3-.1-2.4-.4-3.5z" />
      </svg>
      Google sign-in is not configured
      <span class="google-hint-detail">Set <code>VITE_GOOGLE_CLIENT_ID</code> to enable it.</span>
    </p>

    <template v-else>
      <div v-if="status === 'loading'" class="google-skeleton" aria-hidden="true" />
      <p v-else-if="status === 'failed'" class="google-hint google-hint-error" role="alert">
        {{ loadError }}
        <button type="button" class="google-retry" @click="setup">Retry</button>
      </p>
      <div v-show="status === 'ready'" ref="host" class="google-host" />

      <div v-if="loading" class="google-overlay" role="status" aria-live="polite">
        <Loader2 :size="18" class="spin" />
        <span>Signing in with Google…</span>
      </div>
    </template>
  </div>
</template>

<style scoped>
.google-signin {
  position: relative;
  display: flex;
  justify-content: center;
  width: 100%;
  min-height: 44px;
}

.google-signin.is-blocked .google-host {
  pointer-events: none;
  opacity: 0.55;
}

.google-host {
  display: flex;
  justify-content: center;
  width: 100%;
  max-width: 100%;
  min-height: 44px;
  overflow: hidden;
  /* Prevents Chrome from painting a white iframe box behind the pill in dark mode. */
  color-scheme: light;
}

.google-host :deep(iframe) {
  border-radius: 999px;
  color-scheme: light;
}

.google-skeleton {
  width: 100%;
  max-width: 400px;
  height: 44px;
  border-radius: 999px;
  border: 1px solid var(--line);
  background: linear-gradient(90deg, var(--surface-muted), var(--surface), var(--surface-muted));
  background-size: 200% 100%;
  animation: google-shimmer 1.4s ease-in-out infinite;
}

.google-hint {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: 6px 8px;
  width: 100%;
  margin: 0;
  padding: 11px 14px;
  border: 1px dashed var(--line);
  border-radius: 999px;
  background: var(--surface-muted);
  color: var(--muted);
  font-size: 0.86rem;
  font-weight: 600;
  text-align: center;
}

.google-hint-detail {
  font-weight: 500;
  opacity: 0.85;
}

.google-hint code {
  font-size: 0.8rem;
}

.google-hint-error {
  border-style: solid;
  border-color: color-mix(in srgb, var(--danger) 30%, var(--line));
  background: var(--danger-soft);
  color: var(--danger);
}

.google-retry {
  border: 0;
  background: none;
  color: inherit;
  font: inherit;
  font-weight: 700;
  text-decoration: underline;
  cursor: pointer;
}

.google-glyph {
  width: 18px;
  height: 18px;
  filter: grayscale(0.6);
  opacity: 0.8;
}

.google-overlay {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  max-width: 400px;
  margin: 0 auto;
  border-radius: 999px;
  background: color-mix(in srgb, var(--surface) 88%, transparent);
  color: var(--ink);
  font-size: 0.9rem;
  font-weight: 600;
  backdrop-filter: blur(2px);
}

@keyframes google-shimmer {
  0% {
    background-position: 100% 0;
  }
  100% {
    background-position: -100% 0;
  }
}

@media (prefers-reduced-motion: reduce) {
  .google-skeleton {
    animation: none;
  }
}
</style>
