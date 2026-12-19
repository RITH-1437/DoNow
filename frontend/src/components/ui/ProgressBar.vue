<script setup lang="ts">
import { computed } from 'vue'

type Tone = 'lime' | 'teal' | 'amber' | 'todo' | 'progress' | 'done' | 'overdue'

const props = withDefaults(
  defineProps<{
    value: number
    height?: number
    tone?: Tone
  }>(),
  { height: 6, tone: 'lime' },
)

const width = computed(() => `${Math.max(0, Math.min(100, props.value))}%`)
</script>

<template>
  <div
    class="progress-track"
    :class="`tone-${tone}`"
    :style="{ height: `${height}px` }"
    role="progressbar"
    :aria-valuenow="Math.round(value)"
    aria-valuemin="0"
    aria-valuemax="100"
  >
    <span class="progress-fill" :style="{ width }"></span>
  </div>
</template>

<style scoped>
.progress-track {
  width: 100%;
  overflow: hidden;
  border-radius: 999px;
  background: var(--surface-muted);
}

.progress-fill {
  display: block;
  height: 100%;
  border-radius: inherit;
  transition: width 0.65s cubic-bezier(0.22, 1, 0.36, 1);
  transform-origin: left center;
  animation: fill-sweep 0.8s cubic-bezier(0.22, 1, 0.36, 1) both;
}

.tone-lime .progress-fill,
.tone-done .progress-fill {
  background: linear-gradient(90deg, var(--lime), var(--lime-bright));
}

.tone-teal .progress-fill,
.tone-progress .progress-fill {
  background: linear-gradient(90deg, #0d9488, #2dd4bf);
}

.tone-amber .progress-fill {
  background: linear-gradient(90deg, #d97706, #fbbf24);
}

.tone-todo .progress-fill {
  background: linear-gradient(90deg, #64748b, #94a3b8);
}

.tone-overdue .progress-fill {
  background: linear-gradient(90deg, #e11d48, #fb7185);
}

@keyframes fill-sweep {
  from {
    clip-path: inset(0 100% 0 0);
  }
  to {
    clip-path: inset(0 0 0 0);
  }
}

@media (prefers-reduced-motion: reduce) {
  .progress-fill {
    animation: none;
    transition: none;
  }
}
</style>
