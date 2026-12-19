import type { NotificationItem } from '@/types/notification'

export interface NotificationStreamHandlers {
  onConnected?: (unreadCount: number) => void
  onNotification?: (notification: NotificationItem, unreadCount: number) => void
  onUnreadCount?: (unreadCount: number) => void
  onUnauthorized?: () => void
  onError?: (error: Error) => void
}

const API_BASE = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:1437/api').replace(/\/+$/, '')

/**
 * Connects to `GET /api/notifications/stream` using `fetch()` + `ReadableStream`
 * so the Bearer JWT stays in the `Authorization` header (never in URLs or logs).
 */
export async function connectNotificationStream(
  accessToken: string,
  signal: AbortSignal,
  handlers: NotificationStreamHandlers,
): Promise<void> {
  const response = await fetch(`${API_BASE}/notifications/stream`, {
    method: 'GET',
    headers: {
      Authorization: `Bearer ${accessToken}`,
      Accept: 'text/event-stream',
      'Cache-Control': 'no-cache',
    },
    signal,
  })

  if (response.status === 401) {
    handlers.onUnauthorized?.()
    return
  }

  if (!response.ok || !response.body) {
    throw new Error(`SSE stream failed with HTTP ${response.status}`)
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''

  try {
    while (!signal.aborted) {
      const { value, done } = await reader.read()
      if (done) {
        break
      }
      buffer += decoder.decode(value, { stream: true })
      const blocks = buffer.split(/\r?\n\r?\n/)
      buffer = blocks.pop() ?? ''

      for (const block of blocks) {
        dispatchBlock(block, handlers)
      }
    }
  } finally {
    try {
      await reader.cancel()
    } catch {
      // Stream already closed
    }
  }
}

function dispatchBlock(block: string, handlers: NotificationStreamHandlers): void {
  const lines = block.split(/\r?\n/)
  let eventName = 'message'
  const dataLines: string[] = []

  for (const line of lines) {
    if (!line || line.startsWith(':')) {
      continue
    }
    if (line.startsWith('event:')) {
      eventName = line.slice(6).trim()
    } else if (line.startsWith('data:')) {
      dataLines.push(line.slice(5).trimStart())
    }
  }

  if (dataLines.length === 0) {
    return
  }

  try {
    const payload = JSON.parse(dataLines.join('\n')) as Record<string, unknown>
    if (eventName === 'connected' && typeof payload.unreadCount === 'number') {
      handlers.onConnected?.(payload.unreadCount)
    } else if (eventName === 'unread-count' && typeof payload.unreadCount === 'number') {
      handlers.onUnreadCount?.(payload.unreadCount)
    } else if (
      eventName === 'notification' &&
      payload.notification &&
      typeof payload.unreadCount === 'number'
    ) {
      handlers.onNotification?.(payload.notification as NotificationItem, payload.unreadCount)
    }
  } catch {
    // Ignore malformed event payloads
  }
}
