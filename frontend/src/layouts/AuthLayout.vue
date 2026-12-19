<script setup lang="ts">
import { Bell, FolderKanban, ListTodo } from '@lucide/vue'

import AppLogo from '@/components/AppLogo.vue'

const highlights = [
  {
    icon: FolderKanban,
    title: 'Projects',
    text: 'Keep every initiative in one calm, shared workspace.',
  },
  {
    icon: ListTodo,
    title: 'Tasks',
    text: 'Prioritise, assign, and finish the work that matters.',
  },
  {
    icon: Bell,
    title: 'Notifications',
    text: 'Only the updates you actually need to act on.',
  },
]
</script>

<template>
  <div class="auth-shell">
    <section class="auth-panel">
      <RouterLink to="/" class="brand-link" aria-label="DoNow home">
        <AppLogo />
      </RouterLink>

      <div class="auth-card">
        <RouterView />
      </div>

      <p class="auth-caption">Focused work, without the noise.</p>
    </section>

    <aside class="auth-aside">
      <div class="aside-inner">
        <span class="aside-eyebrow">DoNow workspace</span>
        <h1>Everything your team needs to <em>do now.</em></h1>
        <p class="aside-lede">
          Projects, tasks, and the signal that keeps everyone moving — together in one place.
        </p>

        <ul class="aside-list">
          <li v-for="item in highlights" :key="item.title">
            <span class="aside-icon">
              <component :is="item.icon" :size="18" />
            </span>
            <div>
              <strong>{{ item.title }}</strong>
              <p>{{ item.text }}</p>
            </div>
          </li>
        </ul>

        <p class="aside-note">No setup, no clutter. Sign in and get to work.</p>
      </div>
    </aside>
  </div>
</template>

<style scoped>
.auth-shell {
  min-height: 100vh;
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  background:
    radial-gradient(circle at 12% 10%, rgba(79, 70, 229, 0.1), transparent 42%),
    radial-gradient(circle at 88% 82%, rgba(124, 58, 237, 0.09), transparent 46%),
    var(--bg);
}

.auth-panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 22px;
  padding: 40px 20px;
}

.brand-link {
  text-decoration: none;
  color: inherit;
}

.auth-card {
  width: 100%;
  max-width: 452px;
  padding: clamp(24px, 4vw, 38px);
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-md);
}

.auth-caption {
  margin: 0;
  font-size: 0.8rem;
  color: var(--muted);
}

.auth-aside {
  display: none;
}

.aside-eyebrow {
  display: inline-block;
  font-size: 0.72rem;
  font-weight: 700;
  letter-spacing: 0.16em;
  text-transform: uppercase;
  color: rgba(224, 231, 255, 0.75);
}

.aside-inner h1 {
  margin: 18px 0 14px;
  font-size: clamp(2rem, 3.2vw, 2.75rem);
  line-height: 1.1;
  letter-spacing: -0.03em;
  color: #f8fafc;
}

.aside-inner h1 em {
  font-style: normal;
  color: #c7d2fe;
}

.aside-lede {
  margin: 0 0 32px;
  max-width: 34ch;
  color: rgba(224, 231, 255, 0.78);
  line-height: 1.6;
}

.aside-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 20px;
}

.aside-list li {
  display: flex;
  gap: 14px;
  align-items: flex-start;
}

.aside-icon {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.1);
  border: 1px solid rgba(255, 255, 255, 0.14);
  color: #e0e7ff;
  flex: none;
}

.aside-list strong {
  display: block;
  color: #f8fafc;
  font-size: 0.94rem;
}

.aside-list p {
  margin: 4px 0 0;
  font-size: 0.86rem;
  line-height: 1.5;
  color: rgba(224, 231, 255, 0.72);
}

.aside-note {
  margin: 40px 0 0;
  font-size: 0.78rem;
  color: rgba(224, 231, 255, 0.6);
}

@media (min-width: 1024px) {
  .auth-shell {
    grid-template-columns: minmax(0, 1.05fr) minmax(0, 0.95fr);
  }

  .auth-aside {
    display: flex;
    align-items: center;
    padding: clamp(40px, 5vw, 72px);
    background: linear-gradient(155deg, #0f172a 0%, #312e81 58%, #4338ca 100%);
  }

  .aside-inner {
    max-width: 460px;
  }
}
</style>
