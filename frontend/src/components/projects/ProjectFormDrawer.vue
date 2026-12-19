<script setup lang="ts">
import { nextTick, reactive, ref, watch } from 'vue'
import { FolderPlus, Loader2 } from '@lucide/vue'

import SlideOver from '@/components/ui/SlideOver.vue'
import { usePreviewStore } from '@/stores/preview'
import type { PreviewProject } from '@/types/domain'
import { toApiError } from '@/utils/errors'

const props = defineProps<{ open: boolean }>()
const emit = defineEmits<{ close: []; created: [project: PreviewProject] }>()

const preview = usePreviewStore()
const nameInput = ref<HTMLInputElement | null>(null)
const saving = ref(false)
const error = ref<string | null>(null)

const swatches = [
  '#84CC16',
  '#0D9488',
  '#3B82F6',
  '#8B5CF6',
  '#F59E0B',
  '#E11D48',
]

const form = reactive({
  name: '',
  description: '',
  color: swatches[0],
})

function reset(): void {
  form.name = ''
  form.description = ''
  form.color = swatches[0]
  error.value = null
  saving.value = false
}

watch(
  () => props.open,
  async (open) => {
    if (open) {
      reset()
      await nextTick()
      nameInput.value?.focus()
    }
  },
)

async function submit(): Promise<void> {
  error.value = null
  if (!form.name.trim()) {
    error.value = 'Give your project a short, clear name.'
    nameInput.value?.focus()
    return
  }

  saving.value = true
  try {
    const created = await preview.addProject({
      name: form.name,
      description: form.description,
      color: form.color,
    })
    emit('created', created)
    emit('close')
  } catch (caught) {
    error.value = toApiError(caught).message
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <SlideOver
    :open="open"
    title="Create a project"
    subtitle="Group related personal tasks in one place."
    @close="emit('close')"
  >
    <form id="project-create-form" class="project-form" @submit.prevent="submit">
      <div class="field">
        <label for="project-name" class="label">Project name</label>
        <input
          id="project-name"
          ref="nameInput"
          v-model="form.name"
          class="input"
          type="text"
          maxlength="100"
          placeholder="e.g. Home renovation, Exam prep, Side project"
          :aria-invalid="Boolean(error)"
        />
        <p v-if="error" class="field-error">{{ error }}</p>
      </div>

      <div class="field">
        <label for="project-description" class="label">
          Description <span class="optional">optional</span>
        </label>
        <textarea
          id="project-description"
          v-model="form.description"
          class="textarea"
          rows="3"
          maxlength="500"
          placeholder="What are you working towards?"
        ></textarea>
      </div>

      <div class="field">
        <span class="label">Accent color</span>
        <div class="swatch-row" role="radiogroup" aria-label="Project color">
          <button
            v-for="swatch in swatches"
            :key="swatch"
            type="button"
            class="swatch"
            :class="{ 'is-selected': form.color === swatch }"
            :style="{ background: swatch }"
            :aria-label="`Select color ${swatch}`"
            :aria-checked="form.color === swatch"
            role="radio"
            @click="form.color = swatch"
          ></button>
        </div>
      </div>
    </form>

    <template #footer>
      <button class="btn btn-ghost" type="button" :disabled="saving" @click="emit('close')">
        Cancel
      </button>
      <button
        class="btn btn-primary"
        type="submit"
        form="project-create-form"
        :disabled="saving"
      >
        <Loader2 v-if="saving" :size="16" class="spin" />
        <FolderPlus v-else :size="16" />
        {{ saving ? 'Creating…' : 'Create project' }}
      </button>
    </template>
  </SlideOver>
</template>

<style scoped>
.project-form {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.optional {
  color: var(--muted);
  font-weight: 500;
}

.swatch-row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  padding-top: 4px;
}

.swatch {
  width: 30px;
  height: 30px;
  border: 2px solid transparent;
  border-radius: 999px;
  cursor: pointer;
  transition: transform 0.16s ease, box-shadow 0.16s ease;
}

.swatch:hover {
  transform: scale(1.08);
}

.swatch.is-selected {
  box-shadow: 0 0 0 2px var(--surface), 0 0 0 4px var(--ink);
  transform: scale(1.08);
}
</style>
