<script setup lang="ts">
import { computed } from 'vue'

import type { TaskStatus } from '@/types/domain'

const props = defineProps<{
  status: TaskStatus
  overdue?: boolean
}>()

const meta = {
  TODO: { label: 'To do', className: 'is-todo' },
  IN_PROGRESS: { label: 'In progress', className: 'is-progress' },
  DONE: { label: 'Completed', className: 'is-done' },
} as const

const resolved = computed(() =>
  props.overdue && props.status !== 'DONE'
    ? { label: 'Overdue', className: 'is-overdue' }
    : meta[props.status],
)
</script>

<template>
  <span class="status-badge" :class="resolved.className">
    <span class="dot"></span>
    {{ resolved.label }}
  </span>
</template>

<style scoped>
.status-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 9px;
  border-radius: 999px;
  font-size: 0.7rem;
  font-weight: 700;
  white-space: nowrap;
}

.dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
}

.is-todo {
  background: var(--surface-muted);
  color: var(--todo);
}

.is-progress {
  background: color-mix(in srgb, #0d9488 12%, transparent);
  color: var(--progress);
}

.is-done {
  background: var(--lime-tint);
  color: var(--done);
}

.is-overdue {
  background: color-mix(in srgb, #e11d48 12%, transparent);
  color: var(--urgent);
}

[data-theme='dark'] .is-todo {
  color: #cbd5e1;
}

[data-theme='dark'] .is-progress {
  color: #5eead4;
}
</style>
