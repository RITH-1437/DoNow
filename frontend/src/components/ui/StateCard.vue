<script setup lang="ts">
import { computed, type Component } from 'vue'
import { ArrowUpRight } from '@lucide/vue'

import ProgressBar from '@/components/ui/ProgressBar.vue'
import { useCountUp } from '@/composables/useCountUp'

type Tone = 'todo' | 'progress' | 'done' | 'overdue'

const props = defineProps<{
  label: string
  count: number
  share: number
  tone: Tone
  icon: Component
}>()

const emit = defineEmits<{ select: [] }>()

const animated = useCountUp(computed(() => props.count), { duration: 650 })
</script>

<template>
  <button class="state-card card" :class="`is-${tone}`" type="button" @click="emit('select')">
    <div class="state-top">
      <span class="state-icon">
        <component :is="icon" :size="17" />
      </span>
      <ArrowUpRight class="state-arrow" :size="16" />
    </div>

    <p class="state-count tabular">{{ Math.round(animated) }}</p>
    <p class="state-label">{{ label }}</p>

    <div class="state-share">
      <ProgressBar :value="share" :tone="tone" :height="5" />
      <span class="tabular">{{ share }}%</span>
    </div>
  </button>
</template>

<style scoped>
.state-card {
  display: flex;
  flex-direction: column;
  gap: 0;
  width: 100%;
  padding: 16px;
  text-align: left;
  cursor: pointer;
  transition: transform 0.2s ease, border-color 0.2s ease, box-shadow 0.2s ease;
}

.state-card:hover {
  transform: translateY(-2px);
  border-color: color-mix(in srgb, var(--lime) 50%, var(--line));
  box-shadow: var(--shadow-md);
}

.state-card:active {
  transform: scale(0.99);
}

.state-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.state-icon {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  border-radius: 10px;
}

.state-arrow {
  color: var(--muted);
  opacity: 0.45;
  transition: transform 0.18s ease, opacity 0.18s ease;
}

.state-card:hover .state-arrow {
  opacity: 1;
  transform: translate(1px, -1px);
}

.state-count {
  margin: 14px 0 0;
  color: var(--ink);
  font-size: 1.65rem;
  font-weight: 800;
  letter-spacing: -0.04em;
  line-height: 1;
}

.state-label {
  margin: 3px 0 12px;
  color: var(--muted);
  font-size: 0.78rem;
  font-weight: 600;
}

.state-share {
  display: flex;
  align-items: center;
  gap: 9px;
  margin-top: auto;
}

.state-share :deep(.progress-track) {
  flex: 1;
}

.state-share span {
  color: var(--muted);
  font-size: 0.7rem;
  font-weight: 700;
}

.todo .state-icon {
  background: color-mix(in srgb, #64748b 12%, transparent);
  color: var(--todo);
}

.progress .state-icon {
  background: color-mix(in srgb, #0d9488 12%, transparent);
  color: var(--progress);
}

.done .state-icon {
  background: var(--lime-tint);
  color: var(--done);
}

.overdue .state-icon {
  background: color-mix(in srgb, #e11d48 12%, transparent);
  color: var(--urgent);
}

[data-theme='dark'] .todo .state-icon {
  color: #cbd5e1;
}

[data-theme='dark'] .progress .state-icon {
  color: #5eead4;
}

@media (prefers-reduced-motion: reduce) {
  .state-card:hover {
    transform: none;
  }
}
</style>
