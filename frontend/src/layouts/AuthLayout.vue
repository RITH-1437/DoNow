<script setup lang="ts">
import { Bell, Check, FolderKanban, ListTodo, Moon, Sparkles, Sun } from '@lucide/vue'

import AppLogo from '@/components/AppLogo.vue'
import FlowLines from '@/components/landing/FlowLines.vue'
import { useTheme } from '@/composables/useTheme'

const { isDark, toggle } = useTheme()

const chips = [
  { icon: FolderKanban, label: 'Projects' },
  { icon: ListTodo, label: 'Tasks' },
  { icon: Bell, label: 'Notifications' },
]
</script>

<template>
  <div class="auth-shell" :class="{ 'is-dark': isDark }">
    <aside class="auth-aside">
      <div class="aside-glow" aria-hidden="true"></div>
      <FlowLines class="aside-flow" />

      <RouterLink to="/" class="brand-link" aria-label="DoNow home">
        <AppLogo image-src="/images/logo.png" />
      </RouterLink>

      <div class="aside-content">
        <div class="aside-copy">
          <span class="aside-eyebrow">
            <Sparkles :size="14" />
            Focused by default
          </span>
          <h1>Projects, tasks,<br /><em>done.</em></h1>
          <p class="aside-lede">
            DoNow gives small product teams one calm place to plan the week and finish
            the work that matters.
          </p>

          <div class="aside-chips" aria-label="What is inside DoNow">
            <span v-for="chip in chips" :key="chip.label" class="aside-chip">
              <component :is="chip.icon" :size="14" />
              {{ chip.label }}
            </span>
          </div>
        </div>

        <div class="aside-visual">
          <figure class="photo-main">
            <img
              src="/images/team-planning.jpg"
              alt="A product team planning the week together around a table"
              width="1200"
              height="800"
            />
            <span class="flow-pill">
              <span class="flow-dot"></span>
              Plan → Move → Done
            </span>
          </figure>

          <figure class="photo-small">
            <img
              src="/images/desk-focus.jpg"
              alt="A calm, focused desk with a laptop and warm daylight"
              width="900"
              height="600"
              loading="lazy"
            />
          </figure>

          <div class="float-card">
            <span class="float-check"><Check :size="14" /></span>
            <div>
              <strong>Weekly planning</strong>
              <span>Task completed · just now</span>
            </div>
          </div>
        </div>
      </div>

      <p class="aside-foot">A calmer way to ship · Photos via Unsplash</p>
    </aside>

    <main class="auth-main">
      <div class="auth-topbar">
        <button
          class="icon-btn theme-toggle-btn"
          type="button"
          :aria-label="isDark ? 'Switch to light theme' : 'Switch to dark theme'"
          :title="isDark ? 'Light mode' : 'Dark mode'"
          @click="toggle"
        >
          <Transition name="theme-icon" mode="out-in">
            <component :is="isDark ? Sun : Moon" :key="isDark ? 'sun' : 'moon'" :size="18" />
          </Transition>
        </button>
      </div>

      <div class="auth-mobile-brand">
        <AppLogo image-src="/images/logo.png" />
      </div>

      <div class="auth-mobile-visual" aria-hidden="true">
        <img src="/images/desk-focus.jpg" alt="" width="900" height="600" />
        <span class="mobile-visual-label">
          <span class="flow-dot"></span>
          Plan → Move → Done
        </span>
      </div>

      <div class="auth-card card">
        <RouterView />
      </div>
    </main>
  </div>
</template>

<style scoped>
.auth-shell {
  position: relative;
  isolation: isolate;
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  min-height: 100vh;
  background-color: var(--canvas);
  transition: background-color 0.2s ease;
}

.auth-shell::before {
  content: '';
  position: fixed;
  inset: 0;
  z-index: -1;
  background-image: url('/images/bg.png');
  background-position: center;
  background-size: min(92vw, 1360px) auto;
  background-repeat: no-repeat;
  opacity: 0.16;
  pointer-events: none;
  transition: opacity 0.2s ease, filter 0.2s ease;
}

.auth-shell.is-dark::before {
  opacity: 0.11;
  filter: brightness(0) invert(1);
}

.auth-aside {
  position: relative;
  display: none;
  flex-direction: column;
  justify-content: space-between;
  overflow: hidden;
  padding: clamp(28px, 3.6vw, 52px);
  border-right: 1px solid color-mix(in srgb, var(--line) 65%, transparent);
  background: transparent;
}

.aside-glow {
  position: absolute;
  top: -180px;
  right: -160px;
  width: 560px;
  height: 560px;
  border-radius: 50%;
  background:
    radial-gradient(circle at 42% 42%, rgba(163, 230, 53, 0.32), transparent 62%),
    radial-gradient(circle at 62% 58%, rgba(108, 124, 34, 0.16), transparent 66%);
  filter: blur(4px);
  pointer-events: none;
}

.aside-flow {
  position: absolute;
  right: -60px;
  bottom: -30px;
  z-index: 0;
  width: 118%;
  height: 54%;
  opacity: 0.55;
}

.brand-link {
  position: relative;
  z-index: 2;
  display: inline-flex;
  color: inherit;
}

.aside-content {
  position: relative;
  z-index: 2;
  display: flex;
  flex-direction: column;
  gap: clamp(20px, 3vh, 34px);
  margin: clamp(18px, 3.5vh, 40px) 0;
}

.aside-eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 10px;
  border: 1px solid color-mix(in srgb, var(--lime) 34%, var(--line));
  border-radius: 999px;
  background: var(--lime-tint-soft);
  color: var(--lime-deep);
  font-size: 0.68rem;
  font-weight: 800;
  letter-spacing: 0.09em;
  text-transform: uppercase;
}

.aside-copy h1 {
  margin: 18px 0 14px;
  color: var(--ink);
  font-size: clamp(2.55rem, 3.7vw, 3.55rem);
  font-weight: 800;
  letter-spacing: -0.05em;
  line-height: 1.02;
}

.aside-copy h1 em {
  color: var(--lime-mid);
  font-style: normal;
}

.aside-lede {
  max-width: 42ch;
  margin: 0;
  color: var(--muted);
  font-size: 0.93rem;
  line-height: 1.62;
}

.aside-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
  margin-top: 18px;
}

.aside-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 10px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: var(--surface-2);
  color: var(--ink-soft);
  font-size: 0.72rem;
  font-weight: 650;
}

.aside-chip svg {
  color: var(--lime-mid);
}

.aside-visual {
  position: relative;
  width: min(570px, 100%);
  height: clamp(220px, 27vh, 300px);
  margin-top: 4px;
  padding-bottom: 18px;
}

.photo-main {
  position: absolute;
  inset: 0 20% 18px 0;
  overflow: hidden;
  margin: 0;
  border: 1px solid var(--line);
  border-radius: 22px;
  background: var(--surface-muted);
  box-shadow: var(--shadow-lg);
}

.photo-main::after {
  content: '';
  position: absolute;
  inset: 0;
  background: linear-gradient(180deg, transparent 38%, rgba(12, 17, 13, 0.68) 100%);
}

.photo-main img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transform: scale(1.02);
}

.flow-pill {
  position: absolute;
  top: 12px;
  left: 12px;
  z-index: 3;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 9px;
  border: 1px solid color-mix(in srgb, var(--lime) 38%, transparent);
  border-radius: 999px;
  background: color-mix(in srgb, var(--surface) 92%, transparent);
  color: var(--ink);
  font-size: 0.64rem;
  font-weight: 750;
  letter-spacing: 0.02em;
  backdrop-filter: blur(6px);
}

.flow-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--lime);
  box-shadow: 0 0 0 3px rgba(163, 230, 53, 0.18);
}

.photo-small {
  position: absolute;
  right: 0;
  bottom: 0;
  width: 38%;
  height: 64%;
  overflow: hidden;
  margin: 0;
  border: 5px solid var(--surface);
  border-radius: 18px;
  background: var(--surface-muted);
  box-shadow: var(--shadow-md);
}

.photo-small img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.float-card {
  position: absolute;
  bottom: -2px;
  left: 18px;
  z-index: 4;
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 9px 13px;
  border: 1px solid var(--line);
  border-radius: 13px;
  background: var(--surface);
  box-shadow: var(--shadow-md);
  animation: float-card 6s ease-in-out infinite;
}

.float-check {
  display: grid;
  place-items: center;
  flex: none;
  width: 27px;
  height: 27px;
  border-radius: 9px;
  background: var(--lime-tint);
  color: var(--lime-deep);
}

.float-card strong {
  display: block;
  color: var(--ink);
  font-size: 0.74rem;
  font-weight: 750;
}

.float-card span {
  color: var(--muted);
  font-size: 0.65rem;
}

.aside-foot {
  position: relative;
  z-index: 2;
  margin: 0;
  color: var(--muted);
  font-size: 0.7rem;
}

.auth-main {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 20px;
  padding: 42px 20px 34px;
}

.auth-topbar {
  position: absolute;
  top: 18px;
  right: 20px;
  z-index: 3;
}

.auth-mobile-brand {
  display: inline-flex;
}

.auth-mobile-visual {
  position: relative;
  width: 100%;
  max-width: 440px;
  height: 126px;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 18px;
  box-shadow: var(--shadow-sm);
}

.auth-mobile-visual img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.auth-mobile-visual::after {
  content: '';
  position: absolute;
  inset: 0;
  background: linear-gradient(180deg, transparent 38%, rgba(12, 17, 13, 0.62) 100%);
}

.mobile-visual-label {
  position: absolute;
  right: 14px;
  bottom: 11px;
  left: 14px;
  z-index: 2;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: #f8faf5;
  font-size: 0.7rem;
  font-weight: 700;
}

.auth-topbar .icon-btn {
  background: color-mix(in srgb, var(--surface) 88%, transparent);
  border-color: var(--line);
  color: var(--ink-soft);
  backdrop-filter: blur(10px);
}

.theme-icon-enter-active,
.theme-icon-leave-active {
  transition: transform 0.22s cubic-bezier(0.22, 1, 0.36, 1), opacity 0.22s ease;
}

.theme-icon-enter-from {
  opacity: 0;
  transform: rotate(-45deg) scale(0.7);
}

.theme-icon-leave-to {
  opacity: 0;
  transform: rotate(45deg) scale(0.7);
}

.auth-card {
  position: relative;
  width: 100%;
  max-width: 440px;
  padding: clamp(24px, 4vw, 36px);
  overflow: hidden;
  background: color-mix(in srgb, var(--surface) 92%, transparent);
  backdrop-filter: blur(14px);
  box-shadow: var(--shadow-md);
}

.auth-card::before {
  content: '';
  position: absolute;
  top: 0;
  right: 28px;
  left: 28px;
  height: 2px;
  border-radius: 999px;
  background: linear-gradient(90deg, transparent, var(--lime), transparent);
}

@keyframes float-card {
  0%,
  100% {
    transform: translateY(0);
  }
  50% {
    transform: translateY(-5px);
  }
}

@media (min-width: 1000px) {
  .auth-shell {
    grid-template-columns: minmax(0, 1.08fr) minmax(0, 0.92fr);
  }

  .auth-aside {
    display: flex;
  }

  .auth-mobile-brand {
    display: none;
  }

  .auth-mobile-visual {
    display: none;
  }

  .auth-main {
    padding: 48px;
  }
}

@media (min-width: 1000px) and (max-height: 860px) {
  .aside-content {
    gap: 18px;
    margin: 16px 0;
  }

  .aside-copy h1 {
    font-size: clamp(2.3rem, 3vw, 2.9rem);
  }

  .aside-lede {
    font-size: 0.87rem;
  }

  .aside-visual {
    height: 210px;
  }

  .aside-chip {
    padding: 4px 9px;
  }
}

@media (max-width: 480px) {
  .auth-main {
    gap: 14px;
    padding: calc(16px + env(safe-area-inset-top)) 14px calc(24px + env(safe-area-inset-bottom));
  }

  .auth-topbar {
    top: calc(12px + env(safe-area-inset-top));
    right: 14px;
  }

  .auth-mobile-visual {
    height: 86px;
    border-radius: 14px;
  }

  .auth-card {
    padding: 20px 16px;
  }
}

@media (max-width: 480px) and (max-height: 700px) {
  .auth-mobile-visual {
    display: none;
  }
}

@media (prefers-reduced-motion: reduce) {
  .float-card {
    animation: none;
  }
}
</style>
