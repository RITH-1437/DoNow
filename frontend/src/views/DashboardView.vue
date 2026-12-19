<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { ArrowRight, Bell, CheckCircle2, FolderKanban, ListTodo, Sparkles } from '@lucide/vue'

import AvatarBadge from '@/components/AvatarBadge.vue'
import { useAuthStore } from '@/stores/auth'
import { useUserStore } from '@/stores/user'

const auth = useAuthStore()
const users = useUserStore()

onMounted(() => {
  if (!users.profile) {
    users.fetchProfile().catch(() => undefined)
  }
})

const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 12) return 'Good morning'
  if (hour < 18) return 'Good afternoon'
  return 'Good evening'
})

const displayName = computed(
  () => users.profile?.displayName || auth.user?.displayName || 'there',
)
const firstName = computed(() => displayName.value.split(' ')[0])
const avatarUrl = computed(() => users.profile?.avatarUrl ?? null)

const completion = computed(() => {
  const profile = users.profile
  if (!profile) return 0
  let completed = 1
  if (profile.avatarUrl) completed += 1
  if (profile.bio) completed += 1
  if (profile.timezone) completed += 1
  return Math.round((completed / 4) * 100)
})

const cards = [
  {
    title: 'Projects',
    description: 'Group related work into focused spaces with the people who own it.',
    icon: FolderKanban,
    accent: 'indigo',
  },
  {
    title: 'Tasks',
    description: 'Capture, prioritise and complete the next meaningful piece of work.',
    icon: ListTodo,
    accent: 'violet',
  },
  {
    title: 'Notifications',
    description: 'Stay in the loop on assignments and updates that need your attention.',
    icon: Bell,
    accent: 'amber',
  },
]
</script>

<template>
  <div class="page">
    <section class="welcome card">
      <div class="welcome-copy">
        <p class="eyebrow">Dashboard</p>
        <h1 class="page-title">{{ greeting }}, {{ firstName }}.</h1>
        <p class="page-subtitle">
          Your workspace is ready. Projects, tasks and notifications arrive in the next slice.
        </p>

        <div class="welcome-actions">
          <RouterLink :to="{ name: 'profile' }" class="btn btn-primary">
            Complete your profile
            <ArrowRight :size="17" />
          </RouterLink>
          <span class="welcome-hint">
            <Sparkles :size="15" />
            Small steps, visible progress
          </span>
        </div>
      </div>

      <div class="welcome-profile">
        <AvatarBadge :name="displayName" :src="avatarUrl" size="lg" />
        <p class="welcome-name">{{ displayName }}</p>
        <p class="welcome-email">{{ users.profile?.email || auth.user?.email }}</p>

        <div class="completion">
          <div class="completion-head">
            <span>Profile completion</span>
            <strong>{{ completion }}%</strong>
          </div>
          <div class="completion-track">
            <span class="completion-fill" :style="{ width: `${completion}%` }"></span>
          </div>
        </div>
      </div>
    </section>

    <section class="summary-grid">
      <article v-for="card in cards" :key="card.title" class="card summary-card">
        <div class="summary-head">
          <span class="summary-icon" :class="`tone-${card.accent}`">
            <component :is="card.icon" :size="20" />
          </span>
          <span class="badge">Slice 3</span>
        </div>
        <h2>{{ card.title }}</h2>
        <p>{{ card.description }}</p>
        <div class="summary-empty">
          <CheckCircle2 :size="16" />
          <span>Nothing here yet — ready when you are.</span>
        </div>
      </article>
    </section>

    <section class="card next-step">
      <div>
        <h2>Make DoNow yours</h2>
        <p>
          Add a photo, a short bio and your timezone so teammates know who they are working with.
        </p>
      </div>
      <RouterLink :to="{ name: 'profile' }" class="btn btn-ghost">
        Edit profile
        <ArrowRight :size="16" />
      </RouterLink>
    </section>
  </div>
</template>

<style scoped>
.welcome {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 26px;
  padding: clamp(24px, 4vw, 36px);
  background:
    radial-gradient(circle at 100% 0%, rgba(79, 70, 229, 0.08), transparent 48%),
    var(--surface);
}

.welcome-copy .page-title {
  margin: 10px 0 10px;
}

.welcome-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 16px;
  margin-top: 24px;
}

.welcome-hint {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  font-size: 0.8rem;
  color: var(--muted);
}

.welcome-profile {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  justify-content: center;
  padding: 22px;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  background: var(--surface-muted);
}

.welcome-name {
  margin: 14px 0 2px;
  font-weight: 700;
  color: var(--ink);
}

.welcome-email {
  margin: 0;
  font-size: 0.8rem;
  color: var(--muted);
  word-break: break-all;
}

.completion {
  width: 100%;
  margin-top: 20px;
}

.completion-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 0.76rem;
  color: var(--muted);
  margin-bottom: 7px;
}

.completion-head strong {
  color: var(--ink);
}

.completion-track {
  height: 8px;
  border-radius: 999px;
  background: #e2e8f0;
  overflow: hidden;
}

.completion-fill {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: linear-gradient(90deg, var(--brand), #8b5cf6);
  transition: width 0.4s ease;
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
  gap: 18px;
  margin-top: 22px;
}

.summary-card {
  padding: 22px;
}

.summary-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.summary-icon {
  display: grid;
  place-items: center;
  width: 42px;
  height: 42px;
  border-radius: 12px;
}

.tone-indigo {
  background: #eef2ff;
  color: #4338ca;
}

.tone-violet {
  background: #f5f3ff;
  color: #6d28d9;
}

.tone-amber {
  background: #fffbeb;
  color: #b45309;
}

.summary-card h2 {
  margin: 0 0 6px;
  font-size: 1rem;
  letter-spacing: -0.01em;
}

.summary-card p {
  margin: 0;
  font-size: 0.86rem;
  line-height: 1.55;
  color: var(--muted);
}

.summary-empty {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 18px;
  padding-top: 14px;
  border-top: 1px dashed var(--line);
  font-size: 0.78rem;
  color: #94a3b8;
}

.next-step {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  flex-wrap: wrap;
  margin-top: 22px;
  padding: 22px 24px;
}

.next-step h2 {
  margin: 0 0 5px;
  font-size: 1rem;
}

.next-step p {
  margin: 0;
  font-size: 0.86rem;
  color: var(--muted);
  max-width: 56ch;
}

@media (min-width: 900px) {
  .welcome {
    grid-template-columns: minmax(0, 1.5fr) minmax(240px, 0.8fr);
    align-items: stretch;
  }
}
</style>
