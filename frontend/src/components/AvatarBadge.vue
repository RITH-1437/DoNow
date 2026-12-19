<script setup lang="ts">
import { computed, ref, watch } from 'vue'

const props = withDefaults(
  defineProps<{
    name?: string | null
    src?: string | null
    size?: 'sm' | 'md' | 'lg'
    color?: string | null
  }>(),
  { name: 'DoNow User', src: null, size: 'md', color: null },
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

const colorStyle = computed(() => {
  if (!props.color) {
    return undefined
  }
  return {
    background: `${props.color}1f`,
    color: props.color,
    borderColor: `${props.color}40`,
  }
})
</script>

<template>
  <span class="avatar" :class="`avatar-${size}`" :style="colorStyle">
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
  flex: none;
  overflow: hidden;
  border: 1px solid color-mix(in srgb, var(--lime) 26%, var(--line));
  border-radius: 50%;
  background: var(--lime-tint);
  color: var(--lime-deep);
  font-weight: 750;
  letter-spacing: 0.02em;
}

.avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.avatar-sm {
  width: 32px;
  height: 32px;
  font-size: 0.68rem;
}

.avatar-md {
  width: 42px;
  height: 42px;
  font-size: 0.8rem;
}

.avatar-lg {
  width: 88px;
  height: 88px;
  font-size: 1.55rem;
}
</style>
