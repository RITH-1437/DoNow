<script setup lang="ts">
import { type Component } from 'vue'
import { Inbox } from '@lucide/vue'

withDefaults(
  defineProps<{
    title: string
    description?: string
    icon?: Component
  }>(),
  { description: '', icon: Inbox },
)
</script>

<template>
  <div class="empty-state">
    <span class="empty-icon">
      <component :is="icon" :size="24" />
    </span>
    <h3>{{ title }}</h3>
    <p v-if="description">{{ description }}</p>
    <div v-if="$slots.action" class="empty-action">
      <slot name="action" />
    </div>
  </div>
</template>

<style scoped>
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 44px 20px;
  text-align: center;
}

.empty-icon {
  display: grid;
  place-items: center;
  width: 58px;
  height: 58px;
  margin-bottom: 14px;
  border-radius: 18px;
  background: var(--lime-tint-soft);
  color: var(--lime-mid);
}

h3 {
  margin: 0 0 4px;
  font-size: 1rem;
  font-weight: 750;
}

p {
  max-width: 42ch;
  margin: 0;
  color: var(--muted);
  font-size: 0.85rem;
}

.empty-action {
  margin-top: 16px;
}
</style>
