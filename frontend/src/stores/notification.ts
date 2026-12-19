import { ref } from 'vue'
import { defineStore } from 'pinia'

import { refreshAccessToken } from '@/api/http'
import { notificationApi } from '@/api/notificationApi'
import { connectNotificationStream } from '@/api/notificationStream'
import type { NotificationItem } from '@/types/notification'
import { toApiError } from '@/utils/errors'
import { getAccessToken } from '@/utils/tokens'

const POLL_INTERVAL_MS = 30_000
const PAGE_SIZE = 20
const MAX_BACKOFF_MS = 60_000
const FALLBACK_AFTER_FAILURES = 3

export const useNotificationStore = defineStore('notification', () => {
  const items = ref<NotificationItem[]>([])
  const unreadCount = ref(0)
  const page = ref(0)
  const totalPages = ref(0)
  const loading = ref(false)
  const error = ref<string | null>(null)
  const unreadOnly = ref(false)
  const connected = ref(false)

  let active = false
  let streamController: AbortController | null = null
  let reconnectTimer: number | null = null
  let pollTimer: number | null = null
  let visibilityBound = false
  let consecutiveFailures = 0
  let refreshedOn401 = false

  async function fetchUnreadCount(): Promise<number> {
    try {
      const response = await notificationApi.getUnreadCount()
      unreadCount.value = response.unreadCount
      return response.unreadCount
    } catch {
      return unreadCount.value
    }
  }

  async function fetchNotifications(options?: {
    page?: number
    unreadOnly?: boolean
    append?: boolean
  }): Promise<void> {
    const targetPage = options?.page ?? 0
    const nextUnreadOnly = options?.unreadOnly ?? unreadOnly.value
    unreadOnly.value = nextUnreadOnly
    loading.value = true
    error.value = null
    try {
      const response = await notificationApi.getNotifications({
        page: targetPage,
        size: PAGE_SIZE,
        unreadOnly: nextUnreadOnly,
      })
      items.value = options?.append
        ? [...items.value, ...response.content]
        : response.content
      page.value = response.page
      totalPages.value = response.totalPages
    } catch (caught) {
      error.value = toApiError(caught).message
    } finally {
      loading.value = false
    }
  }

  async function markAsRead(id: string): Promise<void> {
    const existing = items.value.find((item) => item.id === id)
    if (existing?.read) {
      return
    }
    try {
      const updated = await notificationApi.markAsRead(id)
      if (unreadOnly.value) {
        items.value = items.value.filter((item) => item.id !== id)
      } else {
        items.value = items.value.map((item) => (item.id === id ? updated : item))
      }
      if (existing && !existing.read && unreadCount.value > 0) {
        unreadCount.value -= 1
      }
    } catch (caught) {
      error.value = toApiError(caught).message
    }
  }

  async function markAllAsRead(): Promise<void> {
    try {
      await notificationApi.markAllAsRead()
      const now = new Date().toISOString()
      if (unreadOnly.value) {
        items.value = []
      } else {
        items.value = items.value.map((item) =>
          item.read ? item : { ...item, read: true, readAt: now },
        )
      }
      unreadCount.value = 0
    } catch (caught) {
      error.value = toApiError(caught).message
    }
  }

  async function deleteNotification(id: string): Promise<void> {
    const existing = items.value.find((item) => item.id === id)
    try {
      await notificationApi.deleteNotification(id)
      items.value = items.value.filter((item) => item.id !== id)
      if (existing && !existing.read && unreadCount.value > 0) {
        unreadCount.value -= 1
      }
    } catch (caught) {
      error.value = toApiError(caught).message
    }
  }

  function startFallbackPolling(): void {
    if (typeof window === 'undefined' || pollTimer !== null) {
      return
    }
    pollTimer = window.setInterval(() => {
      if (typeof document === 'undefined' || !document.hidden) {
        void fetchUnreadCount()
      }
    }, POLL_INTERVAL_MS)
  }

  function stopFallbackPolling(): void {
    if (pollTimer !== null && typeof window !== 'undefined') {
      window.clearInterval(pollTimer)
      pollTimer = null
    }
  }

  function scheduleReconnect(): void {
    if (!active || typeof window === 'undefined') {
      return
    }
    consecutiveFailures += 1
    if (consecutiveFailures >= FALLBACK_AFTER_FAILURES) {
      startFallbackPolling()
    }
    const delay = Math.min(2_000 * 2 ** (consecutiveFailures - 1), MAX_BACKOFF_MS)
    if (reconnectTimer !== null) {
      window.clearTimeout(reconnectTimer)
    }
    reconnectTimer = window.setTimeout(() => {
      reconnectTimer = null
      if (active && (typeof document === 'undefined' || !document.hidden)) {
        void openStream()
      }
    }, delay)
  }

  async function openStream(): Promise<void> {
    if (!active || typeof window === 'undefined') {
      return
    }
    const token = getAccessToken()
    if (!token) {
      return
    }

    streamController?.abort()
    const controller = new AbortController()
    streamController = controller
    let unauthorized = false

    try {
      await connectNotificationStream(token, controller.signal, {
        onConnected(count) {
          connected.value = true
          unreadCount.value = count
          consecutiveFailures = 0
          refreshedOn401 = false
          stopFallbackPolling()
        },
        onNotification(incoming, count) {
          unreadCount.value = count
          const exists = items.value.some((item) => item.id === incoming.id)
          if (!exists && (!unreadOnly.value || !incoming.read)) {
            items.value = [incoming, ...items.value]
          }
        },
        onUnreadCount(count) {
          unreadCount.value = count
        },
        onUnauthorized() {
          unauthorized = true
        },
      })
    } catch {
      if (controller.signal.aborted) {
        return
      }
    } finally {
      if (streamController === controller) {
        streamController = null
      }
      connected.value = false
    }

    if (!active) {
      return
    }

    if (unauthorized && !refreshedOn401) {
      refreshedOn401 = true
      try {
        await refreshAccessToken()
        void openStream()
        return
      } catch {
        stopPolling()
        return
      }
    }

    scheduleReconnect()
  }

  function onVisibilityChange(): void {
    if (typeof document === 'undefined' || !active) {
      return
    }
    if (!document.hidden) {
      void fetchUnreadCount()
      if (!connected.value && !streamController) {
        void openStream()
      }
    }
  }

  function startPolling(): void {
    if (typeof window === 'undefined') {
      return
    }
    active = true
    void fetchUnreadCount()
    if (!visibilityBound && typeof document !== 'undefined') {
      document.addEventListener('visibilitychange', onVisibilityChange)
      visibilityBound = true
    }
    if (!streamController) {
      void openStream()
    }
  }

  function stopPolling(): void {
    active = false
    connected.value = false
    consecutiveFailures = 0
    refreshedOn401 = false
    streamController?.abort()
    streamController = null
    if (reconnectTimer !== null && typeof window !== 'undefined') {
      window.clearTimeout(reconnectTimer)
      reconnectTimer = null
    }
    stopFallbackPolling()
    if (visibilityBound && typeof document !== 'undefined') {
      document.removeEventListener('visibilitychange', onVisibilityChange)
      visibilityBound = false
    }
  }

  function reset(): void {
    stopPolling()
    items.value = []
    unreadCount.value = 0
    page.value = 0
    totalPages.value = 0
    loading.value = false
    error.value = null
    unreadOnly.value = false
  }

  return {
    items,
    unreadCount,
    page,
    totalPages,
    loading,
    error,
    unreadOnly,
    connected,
    fetchUnreadCount,
    fetchNotifications,
    markAsRead,
    markAllAsRead,
    deleteNotification,
    startPolling,
    stopPolling,
    reset,
  }
})
