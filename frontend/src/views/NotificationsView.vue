<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { Bell, Check, CheckCheck, Clock, Loader2, RefreshCw, Trash2, UserPlus, Users } from '@lucide/vue'

import ErrorBanner from '@/components/ErrorBanner.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import { useNotificationStore } from '@/stores/notification'
import type { NotificationItem, NotificationType } from '@/types/notification'
import { formatTimeAgo } from '@/utils/format'

const router = useRouter()
const notifications = useNotificationStore()

const icons: Record<NotificationType, typeof Clock> = {
  TASK_ASSIGNED: UserPlus,
  TASK_UPDATED: RefreshCw,
  TASK_DUE_SOON: Clock,
  PROJECT_MEMBER_ADDED: Users,
}

const hasMore = computed(() => notifications.page + 1 < notifications.totalPages)

onMounted(() => {
  void Promise.all([
    notifications.fetchNotifications({ page: 0, unreadOnly: notifications.unreadOnly }),
    notifications.fetchUnreadCount(),
  ])
})

function setFilter(unreadOnly: boolean): void {
  if (notifications.unreadOnly === unreadOnly) {
    return
  }
  void notifications.fetchNotifications({ page: 0, unreadOnly })
}

function loadMore(): void {
  if (notifications.loading || !hasMore.value) {
    return
  }
  void notifications.fetchNotifications({
    page: notifications.page + 1,
    unreadOnly: notifications.unreadOnly,
    append: true,
  })
}

async function openNotification(item: NotificationItem): Promise<void> {
  if (!item.read) {
    await notifications.markAsRead(item.id)
  }
  if (item.projectId) {
    await router.push({ name: 'tasks', query: { project: item.projectId } })
  } else if (item.taskId) {
    await router.push({ name: 'tasks' })
  }
}
</script>

<template>
  <div class="page notifications-page">
    <header class="page-head">
      <div>
        <div class="eyebrow-row">
          <span class="eyebrow">Inbox</span>
        </div>
        <h1 class="page-title">Notifications</h1>
        <p class="page-subtitle">Live task updates, reminders, and project alerts.</p>
      </div>

      <button
        class="btn btn-ghost"
        type="button"
        :disabled="notifications.unreadCount === 0"
        @click="notifications.markAllAsRead()"
      >
        <CheckCheck :size="16" />
        Mark all read
      </button>
    </header>

    <ErrorBanner :message="notifications.error" />

    <div class="filter-bar" role="tablist" aria-label="Filter notifications">
      <button
        type="button"
        role="tab"
        class="filter-pill"
        :class="{ 'is-active': !notifications.unreadOnly }"
        :aria-selected="!notifications.unreadOnly"
        @click="setFilter(false)"
      >
        All
      </button>
      <button
        type="button"
        role="tab"
        class="filter-pill"
        :class="{ 'is-active': notifications.unreadOnly }"
        :aria-selected="notifications.unreadOnly"
        @click="setFilter(true)"
      >
        Unread
        <span v-if="notifications.unreadCount > 0" class="pill-count tabular">
          {{ notifications.unreadCount > 99 ? '99+' : notifications.unreadCount }}
        </span>
      </button>
    </div>

    <div v-if="notifications.items.length" class="notification-layout">
      <div class="feed">
        <article
          v-for="item in notifications.items"
          :key="item.id"
          class="notification-item card"
          :class="{ 'is-read': item.read, 'is-clickable': Boolean(item.projectId || item.taskId) }"
          @click="openNotification(item)"
        >
          <span class="notification-icon" :class="{ 'is-unread': !item.read }">
            <component :is="icons[item.type]" :size="17" />
          </span>

          <div class="notification-copy">
            <div class="notification-head">
              <strong>{{ item.title }}</strong>
              <span class="notification-time">{{ formatTimeAgo(item.createdAt) }}</span>
            </div>
            <p>{{ item.message }}</p>
          </div>

          <div class="notification-actions" @click.stop>
            <span v-if="!item.read" class="unread-dot" aria-label="Unread"></span>
            <button
              v-if="!item.read"
              type="button"
              class="action-btn"
              title="Mark as read"
              aria-label="Mark as read"
              @click="notifications.markAsRead(item.id)"
            >
              <Check :size="15" />
            </button>
            <button
              type="button"
              class="action-btn action-delete"
              title="Delete notification"
              aria-label="Delete notification"
              @click="notifications.deleteNotification(item.id)"
            >
              <Trash2 :size="15" />
            </button>
          </div>
        </article>
      </div>

      <div v-if="hasMore" class="load-more-row">
        <button
          type="button"
          class="btn btn-ghost"
          :disabled="notifications.loading"
          @click="loadMore"
        >
          <Loader2 v-if="notifications.loading" :size="16" class="spin" />
          {{ notifications.loading ? 'Loading…' : 'Load more' }}
        </button>
      </div>
    </div>

    <div v-else-if="notifications.loading" class="loading-state">
      <Loader2 :size="20" class="spin" />
      <span>Loading notifications…</span>
    </div>

    <EmptyState
      v-else
      :icon="Bell"
      :title="notifications.unreadOnly ? 'No unread notifications' : 'All caught up'"
      :description="
        notifications.unreadOnly
          ? 'You have read all of your notifications.'
          : 'New task updates and due-date reminders will appear here.'
      "
    />
  </div>
</template>

<style scoped>
.eyebrow-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.filter-bar {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 18px;
  padding: 4px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: var(--surface);
}

.filter-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 32px;
  padding: 0 14px;
  border: 0;
  border-radius: 999px;
  background: transparent;
  color: var(--muted);
  font-size: 0.8rem;
  font-weight: 650;
  cursor: pointer;
  transition: background 0.18s ease, color 0.18s ease;
}

.filter-pill:hover {
  color: var(--ink);
}

.filter-pill.is-active {
  background: var(--lime-tint);
  color: var(--lime-deep);
}

.pill-count {
  display: inline-grid;
  place-items: center;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 999px;
  background: var(--lime);
  color: #0f172a;
  font-size: 0.64rem;
  font-weight: 800;
}

.notification-layout {
  display: flex;
  flex-direction: column;
  gap: 18px;
  max-width: 880px;
}

.feed {
  display: grid;
  gap: 8px;
}

.notification-item {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 15px 16px;
  transition: border-color 0.16s ease, background 0.16s ease, transform 0.16s ease;
}

.notification-item.is-clickable {
  cursor: pointer;
}

.notification-item.is-clickable:hover {
  border-color: color-mix(in srgb, var(--lime) 45%, var(--line));
}

.notification-item.is-read {
  opacity: 0.78;
}

.notification-icon {
  display: grid;
  place-items: center;
  flex: none;
  width: 38px;
  height: 38px;
  border-radius: 11px;
  background: var(--surface-muted);
  color: var(--muted);
}

.notification-icon.is-unread {
  background: var(--lime-tint);
  color: var(--lime-deep);
}

.notification-copy {
  flex: 1;
  min-width: 0;
}

.notification-head {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
}

.notification-head strong {
  color: var(--ink);
  font-size: 0.88rem;
  font-weight: 700;
}

.notification-time {
  color: var(--muted);
  font-size: 0.72rem;
}

.notification-copy p {
  margin: 3px 0 0;
  color: var(--body);
  font-size: 0.82rem;
  line-height: 1.45;
}

.notification-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: none;
}

.unread-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--lime);
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--lime) 20%, transparent);
}

.action-btn {
  display: inline-grid;
  place-items: center;
  width: 30px;
  height: 30px;
  padding: 0;
  border: 1px solid transparent;
  border-radius: 8px;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
  transition: background 0.16s ease, color 0.16s ease, border-color 0.16s ease;
}

.action-btn:hover {
  border-color: var(--line);
  background: var(--surface-muted);
  color: var(--ink);
}

.action-delete:hover {
  border-color: color-mix(in srgb, var(--danger) 30%, transparent);
  background: var(--danger-soft);
  color: var(--danger);
}

.load-more-row {
  display: flex;
  justify-content: center;
}

.loading-state {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  padding: 24px 0;
  color: var(--muted);
  font-size: 0.88rem;
}

@media (max-width: 560px) {
  .page-head .btn {
    width: 100%;
  }

  .notification-item {
    align-items: flex-start;
    gap: 10px;
    padding: 13px 12px;
  }

  .notification-icon {
    width: 34px;
    height: 34px;
  }

  .notification-actions {
    flex-direction: column;
    gap: 4px;
  }
}
</style>
