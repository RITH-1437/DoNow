<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { CalendarDays, Flag, Loader2, UserRound } from '@lucide/vue'

import AvatarBadge from '@/components/AvatarBadge.vue'
import SlideOver from '@/components/ui/SlideOver.vue'
import { useAuthStore } from '@/stores/auth'
import { usePreviewStore } from '@/stores/preview'
import { useUserStore } from '@/stores/user'
import type { Person, PreviewTask, TaskPriority, TaskStatus } from '@/types/domain'
import { toApiError } from '@/utils/errors'
import { initials } from '@/utils/format'

const props = defineProps<{ open: boolean }>()
const emit = defineEmits<{ close: []; created: [task: PreviewTask] }>()

const preview = usePreviewStore()
const users = useUserStore()
const auth = useAuthStore()
const titleInput = ref<HTMLInputElement | null>(null)
const saving = ref(false)
const error = ref<string | null>(null)

const currentPerson = computed<Person | null>(() => {
  const id = users.profile?.id ?? auth.user?.id
  if (!id) {
    return null
  }
  const name = users.profile?.displayName ?? auth.user?.displayName ?? 'You'
  return { id, name, initials: initials(name), color: '#84CC16' }
})

const canCreate = computed(() => Boolean(currentPerson.value))

function dateInput(daysFromNow: number): string {
  const date = new Date()
  date.setDate(date.getDate() + daysFromNow)
  return date.toISOString().slice(0, 10)
}

const form = reactive({
  title: '',
  description: '',
  projectId: preview.projects[0]?.id ?? '',
  priority: 'MEDIUM' as TaskPriority,
  status: 'TODO' as TaskStatus,
  dueDate: dateInput(3),
  assigneeId: currentPerson.value?.id ?? '',
})

function reset(): void {
  form.title = ''
  form.description = ''
  form.projectId = preview.projects[0]?.id ?? ''
  form.priority = 'MEDIUM'
  form.status = 'TODO'
  form.dueDate = dateInput(3)
  form.assigneeId = currentPerson.value?.id ?? ''
  error.value = null
  saving.value = false
}

watch(
  () => props.open,
  async (open) => {
    if (open) {
      reset()
      await nextTick()
      titleInput.value?.focus()
    }
  },
)

const selectedProject = computed(() =>
  preview.projects.find((project) => project.id === form.projectId),
)

async function submit(): Promise<void> {
  error.value = null
  if (!currentPerson.value) {
    error.value = 'Sign in before creating tasks.'
    return
  }
  if (!form.title.trim()) {
    error.value = 'Give the task a short, clear title.'
    titleInput.value?.focus()
    return
  }

  saving.value = true
  const dueDate = form.dueDate
    ? new Date(`${form.dueDate}T17:00:00`).toISOString()
    : undefined

  try {
    const created = await preview.addTask({
      title: form.title,
      description: form.description,
      projectId: form.projectId || undefined,
      priority: form.priority,
      status: form.status,
      dueDate,
      assigneeId: form.assigneeId,
      assignee: currentPerson.value,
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
    title="Create a task"
    subtitle="Add a personal task to your board."
    @close="emit('close')"
  >
    <form class="task-form" @submit.prevent="submit">

      <div class="field">
        <label for="task-title" class="label">Task title</label>
        <input
          id="task-title"
          ref="titleInput"
          v-model="form.title"
          class="input"
          type="text"
          maxlength="200"
          placeholder="e.g. Draft the launch checklist"
          :aria-invalid="Boolean(error)"
        />
        <p v-if="error" class="field-error">{{ error }}</p>
      </div>

      <div class="field">
        <label for="task-description" class="label">Description <span class="optional">optional</span></label>
        <textarea
          id="task-description"
          v-model="form.description"
          class="textarea"
          rows="3"
          maxlength="2000"
          placeholder="Add context, links or acceptance notes"
        ></textarea>
      </div>

      <div class="field">
        <label for="task-project" class="label">
          Project <span class="optional">optional</span>
        </label>
        <div class="select-wrap">
          <select id="task-project" v-model="form.projectId" class="select">
            <option value="">No project (Personal)</option>
            <option v-for="project in preview.projects" :key="project.id" :value="project.id">
              {{ project.name }}
            </option>
          </select>
          <span
            class="project-dot"
            :style="{ background: selectedProject?.color ?? 'var(--muted)' }"
          ></span>
        </div>
      </div>

      <div class="form-grid">
        <div class="field">
          <label for="task-priority" class="label"><Flag :size="13" /> Priority</label>
          <select id="task-priority" v-model="form.priority" class="select">
            <option value="LOW">Low</option>
            <option value="MEDIUM">Medium</option>
            <option value="HIGH">High</option>
            <option value="URGENT">Urgent</option>
          </select>
        </div>

        <div class="field">
          <label for="task-due" class="label"><CalendarDays :size="13" /> Due date</label>
          <input id="task-due" v-model="form.dueDate" class="input" type="date" />
        </div>
      </div>

      <div class="form-grid">
        <div class="field">
          <label for="task-status" class="label">Status</label>
          <select id="task-status" v-model="form.status" class="select">
            <option value="TODO">To do</option>
            <option value="IN_PROGRESS">In progress</option>
            <option value="DONE">Completed</option>
          </select>
        </div>

        <div class="field">
          <label for="task-assignee" class="label"><UserRound :size="13" /> Assignee</label>
          <select id="task-assignee" v-model="form.assigneeId" class="select" :disabled="!currentPerson">
            <option v-if="currentPerson" :value="currentPerson.id">{{ currentPerson.name }}</option>
            <option v-else value="">Sign in to assign</option>
          </select>
        </div>
      </div>

      <div class="assignee-preview">
        <AvatarBadge
          :name="currentPerson?.name"
          :color="currentPerson?.color"
          size="sm"
        />
        <span v-if="currentPerson">Assigned to {{ currentPerson.name }}</span>
        <span v-else>Sign in to assign this task</span>
      </div>
    </form>

    <template #footer>
      <button class="btn btn-ghost" type="button" @click="emit('close')">Cancel</button>
      <button class="btn btn-primary" type="button" :disabled="saving || !canCreate" @click="submit">
        <Loader2 v-if="saving" :size="16" class="spin" />
        {{ saving ? 'Creating…' : 'Create task' }}
      </button>
    </template>
  </SlideOver>
</template>

<style scoped>
.task-form {
  display: flex;
  flex-direction: column;
}

.form-note {
  margin: 0 0 18px;
  padding: 9px 11px;
  border: 1px dashed var(--line);
  border-radius: 10px;
  font-size: 0.72rem;
  line-height: 1.5;
}

.optional {
  color: var(--muted);
  font-weight: 500;
}

.label {
  display: flex;
  align-items: center;
  gap: 5px;
}

.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.select-wrap {
  position: relative;
}

.select-wrap .select {
  padding-left: 30px;
}

.project-dot {
  position: absolute;
  top: 50%;
  left: 12px;
  width: 9px;
  height: 9px;
  border-radius: 3px;
  transform: translateY(-50%);
}

.assignee-preview {
  display: flex;
  align-items: center;
  gap: 9px;
  margin-top: 4px;
  padding: 10px 12px;
  border: 1px dashed var(--line);
  border-radius: 12px;
  color: var(--muted);
  font-size: 0.76rem;
}

@media (max-width: 440px) {
  .form-grid {
    grid-template-columns: 1fr;
  }
}
</style>
