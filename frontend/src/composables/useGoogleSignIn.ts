import type { GoogleAccountsId } from '@/types/google-gsi'

const GSI_SRC = 'https://accounts.google.com/gsi/client'
const LOAD_TIMEOUT_MS = 15_000

let loadPromise: Promise<GoogleAccountsId> | null = null

/** Public Google OAuth client ID, or an empty string when Google Sign-In is not configured. */
export const googleClientId: string = (import.meta.env.VITE_GOOGLE_CLIENT_ID ?? '').trim()

export const isGoogleSignInConfigured = googleClientId.length > 0

/**
 * Loads the Google Identity Services script exactly once (singleton) and resolves with
 * `google.accounts.id`. Safe to call from many components; failed loads can be retried.
 */
export function loadGoogleIdentityServices(): Promise<GoogleAccountsId> {
  if (typeof window === 'undefined') {
    return Promise.reject(new Error('Google Sign-In is only available in the browser.'))
  }
  if (window.google?.accounts?.id) {
    return Promise.resolve(window.google.accounts.id)
  }
  if (loadPromise) {
    return loadPromise
  }

  loadPromise = new Promise<GoogleAccountsId>((resolve, reject) => {
    let script = document.querySelector<HTMLScriptElement>(`script[src="${GSI_SRC}"]`)
    const timer = window.setTimeout(() => fail('Google Sign-In took too long to load.'), LOAD_TIMEOUT_MS)

    function done(): void {
      window.clearTimeout(timer)
      if (window.google?.accounts?.id) {
        resolve(window.google.accounts.id)
      } else {
        fail('Google Sign-In failed to initialise.')
      }
    }

    function fail(message: string): void {
      window.clearTimeout(timer)
      loadPromise = null
      script?.remove()
      reject(new Error(message))
    }

    if (!script) {
      script = document.createElement('script')
      script.src = GSI_SRC
      script.async = true
      script.defer = true
      document.head.appendChild(script)
    }
    script.addEventListener('load', done, { once: true })
    script.addEventListener(
      'error',
      () => fail('Unable to load Google Sign-In. Check your connection or ad blocker.'),
      { once: true },
    )
  })

  return loadPromise
}

export function useGoogleSignIn() {
  return {
    clientId: googleClientId,
    isConfigured: isGoogleSignInConfigured,
    load: loadGoogleIdentityServices,
  }
}
