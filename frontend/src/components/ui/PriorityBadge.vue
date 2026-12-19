<script setup lang="ts">
import type { TaskPriority } from '@/types/domain'

defineProps<{ priority: TaskPriority }>()

const meta = {
  LOW: { label: 'Low', className: 'is-low' },
  MEDIUM: { label: 'Medium', className: 'is-medium' },
  HIGH: { label: 'High', className: 'is-high' },
  URGENT: { label: 'Urgent', className: 'is-urgent' },
} as const
</script>

<template>
  <span class="priority" :class="meta[priority].className">
    <span class="dot"></span>
    {{ meta[priority].label }}
  </span>
</template>

<style scoped>
.priority {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: var(--muted);
  font-size: 0.7rem;
  font-weight: 650;
  white-space: nowrap;
}

.dot {
  width: 7px;
  height: 7px;
  border-radius: 2px;
  background: currentColor;
}

.is-low {
  color: var(--todo);
}

.is-medium {
  color: var(--progress);
}

.is-high {
  color: var(--high);
}

.is-urgent {
  color: var(--urgent);
}
</style>
