import { computed, ref } from 'vue'

export type ThemeMode = 'light' | 'dark'

const THEME_KEY = 'donow.theme'
const TRANSITION_CLASS = 'theme-transition'
const TRANSITION_MS = 380

const theme = ref<ThemeMode>('light')
let initialized = false
let transitionTimer: number | null = null

function applyTheme(mode: ThemeMode, animate = false): void {
  if (typeof document === 'undefined') {
    return
  }
  const root = document.documentElement
  if (animate) {
    root.classList.add(TRANSITION_CLASS)
    if (transitionTimer !== null) {
      window.clearTimeout(transitionTimer)
    }
    // Force style flush so the transition starts cleanly from the previous theme values.
    void root.offsetWidth
    transitionTimer = window.setTimeout(() => {
      root.classList.remove(TRANSITION_CLASS)
      transitionTimer = null
    }, TRANSITION_MS)
  }
  root.dataset.theme = mode
}

export function initializeTheme(): void {
  if (initialized || typeof window === 'undefined') {
    return
  }
  let stored: string | null = null
  try {
    stored = localStorage.getItem(THEME_KEY)
  } catch {
    stored = null
  }
  theme.value = stored === 'dark' ? 'dark' : 'light'
  applyTheme(theme.value)
  initialized = true
}

export function useTheme() {
  initializeTheme()

  const isDark = computed(() => theme.value === 'dark')

  function toggle(): void {
    theme.value = isDark.value ? 'light' : 'dark'
    applyTheme(theme.value, true)
    try {
      localStorage.setItem(THEME_KEY, theme.value)
    } catch {
      // Storage can be unavailable; the theme still applies for this session.
    }
  }

  return { theme, isDark, toggle }
}
