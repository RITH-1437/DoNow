<script setup lang="ts">
withDefaults(
  defineProps<{
    message?: string | null
    tone?: 'error' | 'success' | 'info'
  }>(),
  { message: null, tone: 'error' },
)
</script>

<template>
  <p v-if="message" class="banner" :class="`banner-${tone}`" role="alert">
    {{ message }}
  </p>
</template>

<style scoped>
.banner {
  margin: 0;
  padding: 11px 14px;
  border-radius: var(--radius-sm);
  font-size: 0.86rem;
  line-height: 1.45;
  border: 1px solid transparent;
}

.banner-error {
  background: var(--danger-soft);
  border-color: #fecaca;
  color: var(--danger);
}

.banner-success {
  background: var(--success-soft);
  border-color: #a7f3d0;
  color: var(--success);
}

.banner-info {
  background: var(--brand-soft);
  border-color: #c7d2fe;
  color: var(--brand-strong);
}
</style>
