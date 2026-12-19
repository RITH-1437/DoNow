<script setup lang="ts">
import { computed } from 'vue'
import { CheckCheck, Clock, RefreshCw, UserPlus, Users } from '@lucide/vue'

import AvatarBadge from '@/components/AvatarBadge.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import { usePreviewStore } from '@/stores/preview'
import type { NotificationType } from '@/types/domain'
import { formatTimeAgo } from '@/utils/format'

const preview = usePreviewStore()

const icons: Record<NotificationType, typeof Clock> = {
  TASK_ASSIGNED: UserPlus,
  TASK_UPDATED: RefreshCw,
  TASK_DUE_SOON: Clock,
  PROJECT_MEMBER_ADDED: Users,
}

const unread = computed(() => preview.notifications.filter((item) => !item.read))
const read = computed(() => preview.notifications.filter((item) => item.read))
</script>

<template>
  <div class="page notifications-page">
    <header class="page-head">
      <div>
        <div class="eyebrow-row">
          <span class="eyebrow">Inbox</span>
        </div>
        <h1 class="page-title">Notifications</h1>
        <p class="page-subtitle">The updates that need your attention, nothing else.</p>
      </div>

      <button
        class="btn btn-ghost"
        type="button"
        :disabled="unread.length === 0"
        @click="preview.markAllRead()"
      >
        <CheckCheck :size="16" />
        Mark all read
      </button>
    </header>

    <div v-if="preview.notifications.length" class="notification-layout">
      <section v-if="unread.length" class="feed-group">
        <h2 class="group-title">
          Unread
          <span class="group-count tabular">{{ unread.length }}</span>
        </h2>
        <div class="feed">
          <button
            v-for="notification in unread"
            :key="notification.id"
            type="button"
            class="notification-item card"
            @click="preview.markRead(notification.id)"
          >
            <span class="notification-icon">
              <component :is="icons[notification.type]" :size="17" />
            </span>
            <div class="notification-copy">
              <div class="notification-head">
                <strong>{{ notification.title }}</strong>
                <span class="notification-time">{{ formatTimeAgo(notification.createdAt) }}</span>
              </div>
              <p>{{ notification.message }}</p>
            </div>
            <span class="unread-dot" aria-label="Unread"></span>
          </button>
        </div>
      </section>

      <section v-if="read.length" class="feed-group">
        <h2 class="group-title">Earlier</h2>
        <div class="feed">
          <button
            v-for="notification in read"
            :key="notification.id"
            type="button"
            class="notification-item card is-read"
            @click="preview.markRead(notification.id)"
          >
            <span class="notification-icon">
              <AvatarBadge
                v-if="notification.actor"
                :name="notification.actor.name"
                :color="notification.actor.color"
                size="sm"
              />
              <component v-else :is="icons[notification.type]" :size="17" />
            </span>
            <div class="notification-copy">
              <div class="notification-head">
                <strong>{{ notification.title }}</strong>
                <span class="notification-time">{{ formatTimeAgo(notification.createdAt) }}</span>
              </div>
              <p>{{ notification.message }}</p>
            </div>
          </button>
        </div>
      </section>
    </div>

    <EmptyState
      v-else
      :icon="Clock"
      title="All caught up"
      description="New assignments and due-date reminders will appear here."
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

.notification-layout {
  display: flex;
  flex-direction: column;
  gap: 26px;
  max-width: 880px;
}

.feed-group {
  min-width: 0;
}

.group-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0 0 10px;
  color: var(--muted);
  font-size: 0.7rem;
  font-weight: 800;
  letter-spacing: 0.1em;
  text-transform: uppercase;
}

.group-count {
  display: inline-grid;
  place-items: center;
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
  border-radius: 999px;
  background: var(--lime-tint);
  color: var(--lime-deep);
  font-size: 0.65rem;
}

.feed {
  display: grid;
  gap: 8px;
}

.notification-item {
  position: relative;
  display: flex;
  align-items: flex-start;
  gap: 13px;
  width: 100%;
  padding: 15px 16px;
  border-radius: 14px;
  text-align: left;
  cursor: pointer;
  transition: transform 0.18s ease, border-color 0.18s ease, box-shadow 0.18s ease;
}

.notification-item:hover {
  transform: translateY(-1px);
  border-color: color-mix(in srgb, var(--lime) 42%, var(--line));
  box-shadow: var(--shadow-sm);
}

.notification-item.is-read {
  background: var(--surface-2);
}

.notification-icon {
  display: grid;
  place-items: center;
  flex: none;
  width: 38px;
  height: 38px;
  border-radius: 11px;
  background: var(--lime-tint-soft);
  color: var(--lime-deep);
}

.notification-copy {
  min-width: 0;
  flex: 1;
}

.notification-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}

.notification-head strong {
  color: var(--ink);
  font-size: 0.86rem;
  font-weight: 700;
}

.notification-time {
  flex: none;
  color: var(--muted);
  font-size: 0.68rem;
  white-space: nowrap;
}

.notification-copy p {
  margin: 3px 0 0;
  color: var(--muted);
  font-size: 0.8rem;
  line-height: 1.5;
}

.unread-dot {
  flex: none;
  width: 8px;
  height: 8px;
  margin-top: 6px;
  border-radius: 50%;
  background: var(--lime);
  animation: dot-pulse 2.4s ease-out infinite;
}

@media (max-width: 560px) {
  .notification-head {
    flex-direction: column;
    gap: 2px;
  }

  .notification-item {
    padding: 13px;
  }
}
</style>
