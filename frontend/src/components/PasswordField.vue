<script setup lang="ts">
import { ref } from 'vue'
import { Eye, EyeOff } from '@lucide/vue'

withDefaults(
  defineProps<{
    modelValue: string
    label: string
    id: string
    error?: string
    autocomplete?: string
    placeholder?: string
  }>(),
  { error: '', autocomplete: 'current-password', placeholder: '' },
)

const emit = defineEmits<{ 'update:modelValue': [value: string] }>()

const visible = ref(false)
</script>

<template>
  <div class="field">
    <label :for="id" class="label">{{ label }}</label>
    <div class="password-wrap">
      <input
        :id="id"
        class="input input-password"
        :type="visible ? 'text' : 'password'"
        :value="modelValue"
        :autocomplete="autocomplete"
        :placeholder="placeholder"
        @input="emit('update:modelValue', ($event.target as HTMLInputElement).value)"
      />
      <button
        type="button"
        class="password-toggle"
        :aria-label="visible ? 'Hide password' : 'Show password'"
        @click="visible = !visible"
      >
        <component :is="visible ? EyeOff : Eye" :size="18" />
      </button>
    </div>
    <p v-if="error" class="field-error">{{ error }}</p>
  </div>
</template>

<style scoped>
.password-wrap {
  position: relative;
}

.input-password {
  padding-right: 44px;
}

.password-toggle {
  position: absolute;
  top: 50%;
  right: 6px;
  transform: translateY(-50%);
  display: grid;
  place-items: center;
  width: 32px;
  height: 32px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
}

.password-toggle:hover {
  background: var(--surface-muted);
  color: var(--ink);
}
</style>
