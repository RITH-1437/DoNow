<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  Bell,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  FolderKanban,
  LayoutDashboard,
  ListTodo,
  LogOut,
  Menu,
  Moon,
  Search,
  Sun,
  UserRound,
  X,
} from '@lucide/vue'

import AppLogo from '@/components/AppLogo.vue'
import AvatarBadge from '@/components/AvatarBadge.vue'
import { useClickOutside } from '@/composables/useClickOutside'
import { useTheme } from '@/composables/useTheme'
import { useAuthStore } from '@/stores/auth'
import { useNotificationStore } from '@/stores/notification'
import { usePreviewStore } from '@/stores/preview'
import { useUserStore } from '@/stores/user'

const auth = useAuthStore()
const users = useUserStore()
const preview = usePreviewStore()
const notifications = useNotificationStore()
const route = useRoute()
const router = useRouter()
const { isDark, toggle: toggleTheme } = useTheme()

const mobileOpen = ref(false)
const collapsed = ref(false)
const search = ref('')
const searchInput = ref<HTMLInputElement | null>(null)
const userMenuOpen = ref(false)
const userMenu = ref<HTMLElement | null>(null)

const navItems = [
  { name: 'dashboard', label: 'Overview', icon: LayoutDashboard, showUnread: false },
  { name: 'projects', label: 'Projects', icon: FolderKanban, showUnread: false },
  { name: 'tasks', label: 'Tasks', icon: ListTodo, showUnread: false },
  { name: 'notifications', label: 'Notifications', icon: Bell, showUnread: true },
  { name: 'profile', label: 'Profile', icon: UserRound, showUnread: false },
]

const displayName = computed(
  () => users.profile?.displayName || auth.user?.displayName || 'DoNow user',
)
const email = computed(
  () => users.profile?.email || auth.user?.email || auth.account?.email || '',
)
const avatarUrl = computed(() => users.profile?.avatarUrl ?? null)
const unreadCount = computed(() => notifications.unreadCount)
const unreadBadge = computed(() => (unreadCount.value > 99 ? '99+' : String(unreadCount.value)))
const pageTitle = computed(() => route.meta.title ?? 'Overview')

onMounted(() => {
  if (!users.profile) {
    users.fetchProfile().catch(() => undefined)
  }
  preview.loadWorkspace().catch(() => undefined)
  notifications.startPolling()
  try {
    collapsed.value = localStorage.getItem('donow.sidebar') === 'collapsed'
  } catch {
    collapsed.value = false
  }
  window.addEventListener('keydown', onShortcut)
})

onBeforeUnmount(() => {
  notifications.stopPolling()
  window.removeEventListener('keydown', onShortcut)
})

useClickOutside(userMenu, () => {
  userMenuOpen.value = false
})

watch(
  () => route.fullPath,
  () => {
    mobileOpen.value = false
    userMenuOpen.value = false
  },
)

function onShortcut(event: KeyboardEvent): void {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    searchInput.value?.focus()
  }
}

function toggleCollapsed(): void {
  collapsed.value = !collapsed.value
  try {
    localStorage.setItem('donow.sidebar', collapsed.value ? 'collapsed' : 'expanded')
  } catch {
    // ignore storage failures
  }
}

function submitSearch(): void {
  const query = search.value.trim()
  if (!query) {
    return
  }
  router.push({ name: 'tasks', query: { search: query } })
  mobileOpen.value = false
}

async function handleLogout(): Promise<void> {
  await auth.logout()
  await router.replace({ name: 'login' })
}
</script>

<template>
  <div class="app-shell" :class="{ 'is-collapsed': collapsed }">
    <div v-if="mobileOpen" class="scrim" @click="mobileOpen = false"></div>

    <aside class="sidebar" :class="{ open: mobileOpen }">
      <div class="sidebar-brand">
        <RouterLink :to="{ name: 'dashboard' }" class="brand-link" aria-label="DoNow overview">
          <AppLogo />
        </RouterLink>
        <button
          class="icon-btn mobile-close"
          type="button"
          aria-label="Close navigation"
          @click="mobileOpen = false"
        >
          <X :size="18" />
        </button>
      </div>

      <nav class="nav" aria-label="Primary navigation">
        <RouterLink
          v-for="item in navItems"
          :key="item.name"
          :to="{ name: item.name }"
          class="nav-item"
          active-class="is-active"
          :title="collapsed ? item.label : undefined"
        >
          <component :is="item.icon" :size="18" class="nav-icon" />
          <span class="nav-label">{{ item.label }}</span>
          <span
            v-if="item.showUnread && unreadCount > 0"
            class="nav-badge tabular"
          >
            {{ unreadBadge }}
          </span>
        </RouterLink>
      </nav>

      <div class="sidebar-foot">
        <div class="user-chip">
          <AvatarBadge :name="displayName" :src="avatarUrl" size="sm" />
          <div class="user-meta">
            <strong>{{ displayName }}</strong>
            <span>Personal account</span>
          </div>
        </div>
        <button
          class="icon-btn logout-btn"
          type="button"
          aria-label="Sign out"
          title="Sign out"
          @click="handleLogout"
        >
          <LogOut :size="17" />
        </button>
      </div>
    </aside>

    <div class="main">
      <header class="topbar">
        <button
          class="icon-btn mobile-menu"
          type="button"
          aria-label="Open navigation"
          @click="mobileOpen = true"
        >
          <Menu :size="20" />
        </button>

        <button
          class="icon-btn collapse-btn"
          type="button"
          :aria-label="collapsed ? 'Expand sidebar' : 'Collapse sidebar'"
          @click="toggleCollapsed"
        >
          <component :is="collapsed ? ChevronRight : ChevronLeft" :size="18" />
        </button>

        <div class="topbar-title">
          <span>Workspace</span>
          <h1>{{ pageTitle }}</h1>
        </div>

        <form class="search-box" role="search" @submit.prevent="submitSearch">
          <Search :size="16" class="search-icon" />
          <input
            ref="searchInput"
            v-model="search"
            type="search"
            placeholder="Search tasks and projects…"
            aria-label="Global search"
          />
          <kbd>Ctrl K</kbd>
        </form>

        <div class="topbar-actions">
          <RouterLink
            :to="{ name: 'notifications' }"
            class="icon-btn notification-btn"
            aria-label="Notifications"
            title="Notifications"
          >
            <Bell :size="19" />
            <span v-if="unreadCount > 0" class="notification-dot tabular">{{ unreadBadge }}</span>
          </RouterLink>

          <button
            class="icon-btn"
            type="button"
            :aria-label="isDark ? 'Switch to light theme' : 'Switch to dark theme'"
            :title="isDark ? 'Light mode' : 'Dark mode'"
            @click="toggleTheme"
          >
            <component :is="isDark ? Sun : Moon" :size="18" />
          </button>

          <div ref="userMenu" class="user-menu">
            <button
              class="user-trigger"
              type="button"
              :aria-expanded="userMenuOpen"
              aria-haspopup="menu"
              @click="userMenuOpen = !userMenuOpen"
            >
              <AvatarBadge :name="displayName" :src="avatarUrl" size="sm" />
              <span class="user-trigger-name">{{ displayName }}</span>
              <ChevronDown :size="14" class="user-chevron" />
            </button>

            <Transition name="modal-fade">
              <div v-if="userMenuOpen" class="user-dropdown" role="menu">
                <div class="dropdown-head">
                  <strong>{{ displayName }}</strong>
                  <span>{{ email }}</span>
                </div>
                <RouterLink :to="{ name: 'profile' }" class="dropdown-item" role="menuitem">
                  <UserRound :size="16" /> Profile
                </RouterLink>
                <button class="dropdown-item logout-btn" type="button" role="menuitem" @click="handleLogout">
                  <LogOut :size="16" /> Sign out
                </button>
              </div>
            </Transition>
          </div>
        </div>
      </header>

      <main class="content">
        <RouterView v-slot="{ Component }">
          <Transition name="route-fade" mode="out-in">
            <component :is="Component" :key="route.path" />
          </Transition>
        </RouterView>
      </main>
    </div>
  </div>
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
  background: var(--canvas);
}

.scrim {
  position: fixed;
  inset: 0;
  z-index: 45;
  background: rgba(15, 23, 42, 0.42);
  backdrop-filter: blur(2px);
}

.sidebar {
  position: fixed;
  inset: 0 auto 0 0;
  z-index: 50;
  display: flex;
  flex-direction: column;
  width: 264px;
  padding: 18px 14px 14px;
  border-right: 1px solid var(--line);
  background: var(--surface);
  transition: width 0.24s cubic-bezier(0.22, 1, 0.36, 1), transform 0.24s ease;
}

.sidebar-brand {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 44px;
  padding: 0 6px;
}

.brand-link {
  display: inline-flex;
  color: inherit;
}

.mobile-close {
  display: none;
}

.nav {
  display: flex;
  flex-direction: column;
  gap: 3px;
  flex: 1;
  margin-top: 26px;
}

.nav-item {
  position: relative;
  display: flex;
  align-items: center;
  gap: 11px;
  height: 44px;
  padding: 0 12px;
  border-radius: 12px;
  color: var(--ink-soft);
  font-size: 0.875rem;
  font-weight: 600;
  white-space: nowrap;
  transition: background 0.16s ease, color 0.16s ease;
}

.nav-item:hover {
  background: var(--surface-muted);
  color: var(--ink);
}

.nav-item.is-active {
  background: var(--lime-tint);
  color: var(--lime-deep);
}

.nav-item.is-active::before {
  content: '';
  position: absolute;
  top: 11px;
  bottom: 11px;
  left: -14px;
  width: 4px;
  border-radius: 0 4px 4px 0;
  background: var(--lime);
}

.nav-icon {
  flex: none;
}

.nav-label {
  overflow: hidden;
  text-overflow: ellipsis;
}

.nav-badge {
  display: inline-grid;
  place-items: center;
  min-width: 19px;
  height: 19px;
  margin-left: auto;
  padding: 0 5px;
  border-radius: 999px;
  background: var(--lime);
  color: #0f172a;
  font-size: 0.64rem;
  font-weight: 800;
}

.sidebar-foot {
  display: flex;
  align-items: center;
  gap: 8px;
  padding-top: 14px;
  border-top: 1px solid var(--line);
}

.user-chip {
  display: flex;
  align-items: center;
  gap: 9px;
  min-width: 0;
  flex: 1;
  overflow: hidden;
}

.user-meta {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
  overflow: hidden;
}

.user-meta strong {
  max-width: 100%;
  overflow: hidden;
  color: var(--ink);
  font-size: 0.82rem;
  font-weight: 650;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.user-meta span {
  max-width: 100%;
  overflow: hidden;
  color: var(--muted);
  font-size: 0.7rem;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sidebar-foot .icon-btn {
  flex: none;
}

.main {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  margin-left: 264px;
  transition: margin-left 0.24s cubic-bezier(0.22, 1, 0.36, 1);
}

.topbar {
  position: sticky;
  top: 0;
  z-index: 30;
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 72px;
  padding: 12px clamp(16px, 3vw, 32px);
  border-bottom: 1px solid var(--line);
  background: var(--topbar-bg);
  backdrop-filter: blur(16px);
}

.mobile-menu,
.mobile-close {
  display: none;
}

.topbar-title {
  display: flex;
  flex-direction: column;
  min-width: 0;
  line-height: 1.2;
}

.topbar-title span {
  color: var(--muted);
  font-size: 0.64rem;
  font-weight: 800;
  letter-spacing: 0.13em;
  text-transform: uppercase;
}

.topbar-title h1 {
  margin: 2px 0 0;
  overflow: hidden;
  font-size: 1.08rem;
  font-weight: 750;
  letter-spacing: -0.02em;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.search-box {
  position: relative;
  display: flex;
  align-items: center;
  width: min(340px, 28vw);
  height: 40px;
  margin-left: auto;
  padding: 0 10px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: var(--surface);
  transition: border-color 0.16s ease, box-shadow 0.16s ease;
}

.search-box:focus-within {
  border-color: var(--lime);
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--lime) 18%, transparent);
}

.search-icon {
  flex: none;
  color: var(--muted);
}

.search-box input {
  width: 100%;
  height: 100%;
  padding: 0 8px;
  border: 0;
  outline: 0;
  background: transparent;
  color: var(--ink);
  font-size: 0.82rem;
}

.search-box input::placeholder {
  color: var(--muted);
  opacity: 0.8;
}

.search-box kbd {
  flex: none;
  padding: 2px 5px;
  border: 1px solid var(--line);
  border-radius: 5px;
  background: var(--surface-muted);
  color: var(--muted);
  font-family: inherit;
  font-size: 0.62rem;
  font-weight: 700;
}

.topbar-actions {
  display: flex;
  align-items: center;
  gap: 4px;
  margin-left: auto;
}

.notification-btn {
  position: relative;
}

.notification-dot {
  position: absolute;
  top: 4px;
  right: 3px;
  display: grid;
  place-items: center;
  min-width: 15px;
  height: 15px;
  padding: 0 3px;
  border: 2px solid var(--surface);
  border-radius: 999px;
  background: var(--lime);
  color: #0f172a;
  font-size: 0.55rem;
  font-weight: 800;
}

.user-menu {
  position: relative;
  margin-left: 4px;
}

.user-trigger {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 40px;
  padding: 0 8px 0 5px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: var(--surface);
  color: var(--ink-soft);
  cursor: pointer;
  transition: border-color 0.16s ease, background 0.16s ease;
}

.user-trigger:hover {
  border-color: var(--lime);
  background: var(--lime-tint-soft);
}

.user-trigger-name {
  max-width: 130px;
  overflow: hidden;
  font-size: 0.78rem;
  font-weight: 650;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.user-chevron {
  color: var(--muted);
}

.user-dropdown {
  position: absolute;
  top: calc(100% + 8px);
  right: 0;
  z-index: 60;
  min-width: 220px;
  padding: 6px;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--surface);
  box-shadow: var(--shadow-md);
}

.dropdown-head {
  display: flex;
  flex-direction: column;
  padding: 10px 10px 11px;
  border-bottom: 1px solid var(--line);
  margin-bottom: 4px;
}

.dropdown-head strong {
  color: var(--ink);
  font-size: 0.82rem;
}

.dropdown-head span {
  overflow: hidden;
  color: var(--muted);
  font-size: 0.7rem;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dropdown-item {
  display: flex;
  align-items: center;
  gap: 9px;
  width: 100%;
  height: 38px;
  padding: 0 10px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--ink-soft);
  font-size: 0.82rem;
  font-weight: 600;
  text-align: left;
  cursor: pointer;
  transition: background 0.16s ease, color 0.16s ease;
}

.dropdown-item:hover {
  background: var(--lime-tint-soft);
  color: var(--lime-deep);
}

.icon-btn.logout-btn:hover,
.dropdown-item.logout-btn:hover {
  border-color: color-mix(in srgb, var(--danger) 30%, transparent);
  background: var(--danger-soft);
  color: var(--danger);
}

.content {
  width: 100%;
  max-width: 1320px;
  margin: 0 auto;
  padding: 28px clamp(16px, 3vw, 34px) 56px;
}

.is-collapsed .sidebar {
  width: 84px;
  padding-inline: 12px;
}

.is-collapsed .main {
  margin-left: 84px;
}

.is-collapsed .sidebar-brand {
  justify-content: center;
  padding: 0;
}

.is-collapsed :deep(.logo-word),
.is-collapsed .nav-label,
.is-collapsed .nav-badge,
.is-collapsed .user-meta {
  display: none;
}

.is-collapsed .nav-item {
  justify-content: center;
  padding: 0;
}

.is-collapsed .nav-item.is-active::before {
  left: -12px;
}

.is-collapsed .sidebar-foot {
  flex-direction: column;
}

.is-collapsed .user-chip {
  justify-content: center;
}

@media (max-width: 1180px) {
  .search-box {
    width: 250px;
  }

  .user-trigger-name {
    display: none;
  }
}

@media (max-width: 1023px) {
  .sidebar {
    width: min(280px, 86vw);
    height: 100dvh;
    transform: translateX(-100%);
    box-shadow: var(--shadow-lg);
  }

  .sidebar.open {
    transform: translateX(0);
  }

  .main,
  .is-collapsed .main {
    margin-left: 0;
  }

  .is-collapsed .sidebar {
    width: 280px;
  }

  .is-collapsed :deep(.logo-word) {
    display: inline;
  }

  .is-collapsed .nav-label {
    display: inline;
  }

  .is-collapsed .nav-badge {
    display: inline-grid;
  }

  .is-collapsed .user-meta {
    display: flex;
  }

  .is-collapsed .user-chip {
    justify-content: flex-start;
  }

  .is-collapsed .nav-item {
    justify-content: flex-start;
    padding: 0 12px;
  }

  .is-collapsed .sidebar-foot {
    flex-direction: row;
  }

  .mobile-close,
  .mobile-menu {
    display: inline-grid;
  }

  .collapse-btn {
    display: none;
  }
}

@media (max-width: 820px) {
  .search-box {
    display: none;
  }
}

@media (max-width: 560px) {
  .topbar {
    gap: 6px;
    padding-inline: 12px;
  }

  .topbar-title {
    flex: 1;
    min-width: 0;
  }

  .topbar-title span {
    display: none;
  }

  .topbar-title h1 {
    font-size: 0.98rem;
  }

  .topbar-actions {
    gap: 2px;
    margin-left: 0;
  }

  .topbar .icon-btn {
    width: 36px;
    height: 36px;
  }

  .user-trigger {
    height: 36px;
    padding: 0 6px 0 4px;
    gap: 4px;
  }

  .user-dropdown {
    min-width: 200px;
    max-width: calc(100vw - 24px);
  }

  .content {
    padding: 18px 14px calc(40px + env(safe-area-inset-bottom));
  }
}
</style>
