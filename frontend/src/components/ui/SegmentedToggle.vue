<script setup lang="ts">
import { computed } from 'vue'

interface Option {
  label: string
  value: string
}

const props = withDefaults(
  defineProps<{
    modelValue: string
    options: Option[]
    ariaLabel?: string
    size?: 'sm' | 'md'
  }>(),
  { ariaLabel: 'Options', size: 'md' },
)

const emit = defineEmits<{ 'update:modelValue': [value: string] }>()

const activeIndex = computed(() =>
  Math.max(0, props.options.findIndex((option) => option.value === props.modelValue)),
)

const indicatorStyle = computed(() => ({
  width: `${100 / Math.max(1, props.options.length)}%`,
  transform: `translateX(${activeIndex.value * 100}%)`,
}))
</script>

<template>
  <div class="segmented" :class="`size-${size}`" role="tablist" :aria-label="ariaLabel">
    <span class="segmented-indicator" :style="indicatorStyle" aria-hidden="true"></span>
    <button
      v-for="option in options"
      :key="option.value"
      type="button"
      role="tab"
      class="segmented-option"
      :class="{ 'is-active': option.value === modelValue }"
      :aria-selected="option.value === modelValue"
      @click="emit('update:modelValue', option.value)"
    >
      {{ option.label }}
    </button>
  </div>
</template>

<style scoped>
.segmented {
  position: relative;
  display: inline-grid;
  grid-auto-flow: column;
  grid-auto-columns: 1fr;
  padding: 3px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: var(--surface-muted);
}

.segmented-indicator {
  position: absolute;
  top: 3px;
  bottom: 3px;
  left: 3px;
  border-radius: 9px;
  background: var(--surface);
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.12);
  transition: transform 0.24s cubic-bezier(0.22, 1, 0.36, 1);
}

.segmented-option {
  position: relative;
  z-index: 1;
  padding: 0 10px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--muted);
  font-size: 0.76rem;
  font-weight: 650;
  white-space: nowrap;
  cursor: pointer;
  transition: color 0.16s ease;
}

.segmented-option:hover {
  color: var(--ink);
}

.segmented-option.is-active {
  color: var(--lime-deep);
  font-weight: 750;
}

.size-md .segmented-option {
  height: 32px;
}

.size-sm {
  padding: 2px;
}

.size-sm .segmented-indicator {
  top: 2px;
  bottom: 2px;
  left: 2px;
}

.size-sm .segmented-option {
  height: 28px;
  padding: 0 9px;
  font-size: 0.72rem;
}

@media (prefers-reduced-motion: reduce) {
  .segmented-indicator {
    transition: none;
  }
}
</style>
