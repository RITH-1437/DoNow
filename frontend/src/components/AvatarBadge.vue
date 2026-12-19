<script setup lang="ts">
import { computed, ref, watch } from 'vue'

const props = withDefaults(
  defineProps<{
    name?: string | null
    src?: string | null
    size?: 'sm' | 'md' | 'lg'
  }>(),
  { name: 'DoNow User', src: null, size: 'md' },
)

const imageFailed = ref(false)

watch(
  () => props.src,
  () => {
    imageFailed.value = false
  },
)

const initials = computed(() => {
  const parts = (props.name ?? '').trim().split(/\s+/).filter(Boolean)
  if (parts.length === 0) {
    return 'DN'
  }
  const letters = parts
    .slice(0, 2)
    .map((part) => part.charAt(0).toUpperCase())
    .join('')
  return letters || 'DN'
})

const showImage = computed(() => Boolean(props.src) && !imageFailed.value)
</script>

<template>
  <span class="avatar" :class="`avatar-${size}`">
    <img
      v-if="showImage"
      :src="src ?? ''"
      :alt="name ?? 'User avatar'"
      @error="imageFailed = true"
    />
    <span v-else aria-hidden="true">{{ initials }}</span>
  </span>
</template>

<style scoped>
.avatar {
  display: inline-grid;
  place-items: center;
  overflow: hidden;
  flex: none;
  border-radius: 50%;
  background: var(--brand-soft);
  color: var(--brand-strong);
  font-weight: 700;
  letter-spacing: 0.02em;
  border: 1px solid rgba(79, 70, 229, 0.16);
}

.avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.avatar-sm {
  width: 34px;
  height: 34px;
  font-size: 0.72rem;
}

.avatar-md {
  width: 44px;
  height: 44px;
  font-size: 0.85rem;
}

.avatar-lg {
  width: 88px;
  height: 88px;
  font-size: 1.6rem;
}
</style>
