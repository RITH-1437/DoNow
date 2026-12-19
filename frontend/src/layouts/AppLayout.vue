<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  Bell,
  FolderKanban,
  LayoutDashboard,
  ListTodo,
  LogOut,
  Menu,
  UserRound,
  X,
} from '@lucide/vue'

import AppLogo from '@/components/AppLogo.vue'
import AvatarBadge from '@/components/AvatarBadge.vue'
import { useAuthStore } from '@/stores/auth'
import { useUserStore } from '@/stores/user'

const auth = useAuthStore()
const users = useUserStore()
const route = useRoute()
const router = useRouter()

const mobileOpen = ref(false)

const navItems = [
  { name: 'dashboard', label: 'Dashboard', icon: LayoutDashboard },
  { name: 'profile', label: 'Profile', icon: UserRound },
] as const

const upcomingItems = [
  { label: 'Projects', icon: FolderKanban },
  { label: 'Tasks', icon: ListTodo },
  { label: 'Notifications', icon: Bell },
]

const displayName = computed(
  () => users.profile?.displayName || auth.user?.displayName || 'DoNow user',
)
const email = computed(
  () => users.profile?.email || auth.user?.email || auth.account?.email || '',
)
const avatarUrl = computed(() => users.profile?.avatarUrl ?? null)
const pageTitle = computed(() => route.meta.title ?? 'DoNow')

onMounted(() => {
  if (!users.profile) {
    users.fetchProfile().catch(() => undefined)
  }
})

watch(
  () => route.fullPath,
  () => {
    mobileOpen.value = false
  },
)

async function handleLogout(): Promise<void> {
  await auth.logout()
  await router.replace({ name: 'login' })
}
</script>

<template>
  <div class="app-shell">
    <div v-if="mobileOpen" class="scrim" @click="mobileOpen = false"></div>

    <aside class="sidebar" :class="{ open: mobileOpen }">
      <div class="sidebar-head">
        <RouterLink to="/dashboard" class="brand-link" aria-label="DoNow dashboard">
          <AppLogo />
        </RouterLink>
        <button
          class="icon-btn close-btn"
          type="button"
          aria-label="Close navigation"
          @click="mobileOpen = false"
        >
          <X :size="18" />
        </button>
      </div>

      <nav class="nav" aria-label="Main navigation">
        <RouterLink
          v-for="item in navItems"
          :key="item.name"
          :to="{ name: item.name }"
          class="nav-link"
          active-class="is-active"
        >
          <component :is="item.icon" :size="18" />
          <span>{{ item.label }}</span>
        </RouterLink>

        <p class="nav-label">Coming next</p>

        <button
          v-for="item in upcomingItems"
          :key="item.label"
          class="nav-link nav-link-disabled"
          type="button"
          disabled
        >
          <component :is="item.icon" :size="18" />
          <span>{{ item.label }}</span>
          <span class="soon">Soon</span>
        </button>
      </nav>

      <div class="sidebar-foot">
        <div class="user-chip">
          <AvatarBadge :name="displayName" :src="avatarUrl" size="sm" />
          <div class="user-meta">
            <strong>{{ displayName }}</strong>
            <span>{{ email }}</span>
          </div>
        </div>
        <button class="icon-btn" type="button" aria-label="Sign out" title="Sign out" @click="handleLogout">
          <LogOut :size="18" />
        </button>
      </div>
    </aside>

    <div class="main">
      <header class="topbar">
        <button
          class="icon-btn menu-btn"
          type="button"
          aria-label="Open navigation"
          @click="mobileOpen = true"
        >
          <Menu :size="20" />
        </button>

        <div class="topbar-title">
          <span>Workspace</span>
          <h1>{{ pageTitle }}</h1>
        </div>

        <RouterLink :to="{ name: 'profile' }" class="topbar-user" aria-label="Open profile">
          <AvatarBadge :name="displayName" :src="avatarUrl" size="sm" />
          <span class="topbar-name">{{ displayName }}</span>
        </RouterLink>
      </header>

      <main class="content">
        <RouterView />
      </main>
    </div>
  </div>
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
  background: var(--bg);
}

.scrim {
  position: fixed;
  inset: 0;
  z-index: 30;
  background: rgba(15, 23, 42, 0.42);
  backdrop-filter: blur(2px);
}

.sidebar {
  position: fixed;
  inset: 0 auto 0 0;
  z-index: 40;
  width: 272px;
  display: flex;
  flex-direction: column;
  gap: 26px;
  padding: 22px 16px 18px;
  background: var(--surface);
  border-right: 1px solid var(--line);
  transform: translateX(-100%);
  transition: transform 0.24s ease;
}

.sidebar.open {
  transform: translateX(0);
}

.sidebar-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 2px 6px;
}

.brand-link {
  text-decoration: none;
}

.close-btn {
  display: inline-grid;
}

.nav {
  display: flex;
  flex-direction: column;
  gap: 4px;
  flex: 1;
}

.nav-link {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 10px 12px;
  border: 0;
  border-radius: 10px;
  background: transparent;
  color: var(--ink-soft);
  font: inherit;
  font-size: 0.9rem;
  font-weight: 500;
  text-decoration: none;
  cursor: pointer;
  transition: background 0.15s ease, color 0.15s ease;
}

.nav-link:hover {
  background: var(--surface-muted);
  color: var(--ink);
}

.nav-link.is-active {
  background: var(--brand-soft);
  color: var(--brand-strong);
  font-weight: 600;
}

.nav-link-disabled {
  color: #94a3b8;
  cursor: not-allowed;
}

.nav-link-disabled:hover {
  background: transparent;
  color: #94a3b8;
}

.soon {
  margin-left: auto;
  padding: 2px 7px;
  border-radius: 999px;
  background: var(--surface-muted);
  border: 1px solid var(--line);
  font-size: 0.66rem;
  font-weight: 600;
  letter-spacing: 0.04em;
  text-transform: uppercase;
  color: var(--muted);
}

.nav-label {
  margin: 18px 12px 6px;
  font-size: 0.68rem;
  font-weight: 700;
  letter-spacing: 0.12em;
  text-transform: uppercase;
  color: #94a3b8;
}

.sidebar-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-top: 16px;
  border-top: 1px solid var(--line);
}

.user-chip {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.user-meta {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.user-meta strong {
  font-size: 0.85rem;
  font-weight: 600;
  color: var(--ink);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 150px;
}

.user-meta span {
  font-size: 0.73rem;
  color: var(--muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 150px;
}

.main {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}

.topbar {
  position: sticky;
  top: 0;
  z-index: 20;
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 14px clamp(18px, 3vw, 32px);
  background: rgba(246, 247, 251, 0.88);
  backdrop-filter: blur(12px);
  border-bottom: 1px solid var(--line);
}

.menu-btn {
  display: inline-grid;
}

.topbar-title {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}

.topbar-title span {
  font-size: 0.66rem;
  font-weight: 700;
  letter-spacing: 0.14em;
  text-transform: uppercase;
  color: #94a3b8;
}

.topbar-title h1 {
  margin: 2px 0 0;
  font-size: 1.12rem;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--ink);
}

.topbar-user {
  display: flex;
  align-items: center;
  gap: 9px;
  margin-left: auto;
  padding: 5px 10px 5px 6px;
  border-radius: 999px;
  border: 1px solid var(--line);
  background: var(--surface);
  text-decoration: none;
  color: var(--ink-soft);
}

.topbar-user:hover {
  border-color: #c7d2fe;
  color: var(--brand-strong);
}

.topbar-name {
  font-size: 0.83rem;
  font-weight: 600;
  max-width: 150px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.content {
  width: 100%;
  max-width: 1160px;
  margin: 0 auto;
  padding: 30px clamp(18px, 3vw, 36px) 56px;
}

@media (max-width: 640px) {
  .topbar-name {
    display: none;
  }
}

@media (min-width: 1024px) {
  .sidebar {
    transform: none;
  }

  .main {
    margin-left: 272px;
  }

  .close-btn,
  .menu-btn,
  .scrim {
    display: none;
  }
}
</style>
