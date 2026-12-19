<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { CalendarDays, Flag, FolderKanban, Loader2, Pencil, Save, Trash2, UserRound } from '@lucide/vue'

import AvatarBadge from '@/components/AvatarBadge.vue'
import PriorityBadge from '@/components/ui/PriorityBadge.vue'
import ProgressBar from '@/components/ui/ProgressBar.vue'
import SlideOver from '@/components/ui/SlideOver.vue'
import StatusBadge from '@/components/ui/StatusBadge.vue'
import { usePreviewStore } from '@/stores/preview'
import type { PreviewTask, TaskPriority, TaskStatus } from '@/types/domain'
import { toApiError } from '@/utils/errors'
import { formatDue, formatShortDate, formatTimeAgo, isOverdue } from '@/utils/format'

const props = defineProps<{
  open: boolean
  task: PreviewTask | null
}>()

const emit = defineEmits<{ close: [] }>()
const preview = usePreviewStore()
const deleting = ref(false)
const editing = ref(false)
const saving = ref(false)
const editError = ref<string | null>(null)
const titleInput = ref<HTMLInputElement | null>(null)

const liveTask = computed(() =>
  props.task ? (preview.tasks.find((item) => item.id === props.task?.id) ?? props.task) : null,
)

const form = reactive({
  title: '',
  description: '',
  projectId: '',
  priority: 'MEDIUM' as TaskPriority,
  status: 'TODO' as TaskStatus,
  dueDate: '',
})

const selectedProject = computed(() =>
  preview.projects.find((project) => project.id === form.projectId),
)

function populateForm(task: PreviewTask): void {
  form.title = task.title
  form.description = task.description ?? ''
  form.projectId = task.projectId || ''
  form.priority = task.priority
  form.status = task.status
  form.dueDate = task.dueDate ? task.dueDate.slice(0, 10) : ''
  editError.value = null
}

watch(
  () => [props.open, props.task?.id] as const,
  () => {
    editing.value = false
    editError.value = null
    if (liveTask.value) {
      populateForm(liveTask.value)
    }
  },
)

async function startEdit(): Promise<void> {
  if (!liveTask.value) return
  populateForm(liveTask.value)
  editing.value = true
  await nextTick()
  titleInput.value?.focus()
}

function cancelEdit(): void {
  editing.value = false
  editError.value = null
  if (liveTask.value) {
    populateForm(liveTask.value)
  }
}

async function saveEdit(): Promise<void> {
  if (!liveTask.value || saving.value) return
  editError.value = null
  if (!form.title.trim()) {
    editError.value = 'Task title is required.'
    titleInput.value?.focus()
    return
  }

  saving.value = true
  try {
    const dueDate = form.dueDate
      ? new Date(`${form.dueDate}T17:00:00`).toISOString()
      : undefined

    await preview.updateTask(liveTask.value.id, {
      title: form.title.trim(),
      description: form.description.trim(),
      projectId: form.projectId || null,
      clearProject: !form.projectId,
      priority: form.priority,
      status: form.status,
      dueDate,
    })
    editing.value = false
  } catch (caught) {
    editError.value = toApiError(caught).message
  } finally {
    saving.value = false
  }
}

const overdue = computed(() =>
  liveTask.value ? isOverdue(liveTask.value.dueDate, liveTask.value.status) : false,
)
const due = computed(() => {
  if (!liveTask.value) {
    return null
  }
  return liveTask.value.status === 'DONE'
    ? { label: formatShortDate(liveTask.value.dueDate), overdue: false }
    : formatDue(liveTask.value.dueDate)
})

const statuses: { value: TaskStatus; label: string }[] = [
  { value: 'TODO', label: 'To do' },
  { value: 'IN_PROGRESS', label: 'In progress' },
  { value: 'DONE', label: 'Completed' },
]

async function setStatus(status: TaskStatus): Promise<void> {
  if (liveTask.value) {
    await preview.updateTaskStatus(liveTask.value.id, status)
  }
}

async function handleDelete(): Promise<void> {
  if (!liveTask.value || deleting.value) return
  deleting.value = true
  try {
    await preview.deleteTask(liveTask.value.id)
    emit('close')
  } finally {
    deleting.value = false
  }
}
</script>

<template>
  <SlideOver
    :open="open"
    :title="editing ? 'Edit task' : (liveTask?.title ?? 'Task details')"
    :subtitle="liveTask?.projectName"
    @close="emit('close')"
  >
    <form v-if="liveTask && editing" id="task-edit-form" class="edit-form" @submit.prevent="saveEdit">
      <div class="field">
        <label for="edit-task-title" class="label">Task title</label>
        <input
          id="edit-task-title"
          ref="titleInput"
          v-model="form.title"
          class="input"
          type="text"
          maxlength="200"
          placeholder="Task title"
          :aria-invalid="Boolean(editError)"
        />
        <p v-if="editError" class="field-error">{{ editError }}</p>
      </div>

      <div class="field">
        <label for="edit-task-description" class="label">
          Description <span class="optional">optional</span>
        </label>
        <textarea
          id="edit-task-description"
          v-model="form.description"
          class="textarea"
          rows="4"
          maxlength="2000"
          placeholder="Add details or notes"
        ></textarea>
      </div>

      <div class="field">
        <label for="edit-task-project" class="label">
          Project <span class="optional">optional</span>
        </label>
        <div class="select-wrap">
          <select id="edit-task-project" v-model="form.projectId" class="select">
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
          <label for="edit-task-priority" class="label"><Flag :size="13" /> Priority</label>
          <select id="edit-task-priority" v-model="form.priority" class="select">
            <option value="LOW">Low</option>
            <option value="MEDIUM">Medium</option>
            <option value="HIGH">High</option>
            <option value="URGENT">Urgent</option>
          </select>
        </div>

        <div class="field">
          <label for="edit-task-due" class="label"><CalendarDays :size="13" /> Due date</label>
          <input id="edit-task-due" v-model="form.dueDate" class="input" type="date" />
        </div>
      </div>

      <div class="field">
        <label for="edit-task-status" class="label">Status</label>
        <select id="edit-task-status" v-model="form.status" class="select">
          <option value="TODO">To do</option>
          <option value="IN_PROGRESS">In progress</option>
          <option value="DONE">Completed</option>
        </select>
      </div>
    </form>

    <div v-else-if="liveTask" class="task-detail">
      <div class="detail-top">
        <StatusBadge :status="liveTask.status" :overdue="overdue" />
        <PriorityBadge :priority="liveTask.priority" />
      </div>

      <p v-if="liveTask.description" class="detail-description">{{ liveTask.description }}</p>
      <p v-else class="detail-description is-empty">No description yet.</p>

      <dl class="detail-grid">
        <div>
          <dt><FolderKanban :size="14" /> Project</dt>
          <dd>{{ liveTask.projectName }}</dd>
        </div>
        <div>
          <dt><CalendarDays :size="14" /> Due</dt>
          <dd :class="{ 'is-late': due?.overdue }">{{ due?.label }}</dd>
        </div>
        <div>
          <dt><Flag :size="14" /> Priority</dt>
          <dd><PriorityBadge :priority="liveTask.priority" /></dd>
        </div>
        <div>
          <dt><UserRound :size="14" /> Owner</dt>
          <dd class="assignee">
            <AvatarBadge :name="liveTask.assignee.name" :color="liveTask.assignee.color" size="sm" />
            {{ liveTask.assignee.name }}
          </dd>
        </div>
      </dl>

      <div class="status-block">
        <p class="status-title">Move task</p>
        <div class="status-options">
          <button
            v-for="status in statuses"
            :key="status.value"
            type="button"
            class="status-option"
            :class="{ 'is-active': liveTask.status === status.value }"
            @click="setStatus(status.value)"
          >
            {{ status.label }}
          </button>
        </div>
      </div>

      <div class="detail-progress">
        <div class="progress-label">
          <span>Progress</span>
          <span class="tabular">{{ liveTask.status === 'DONE' ? 100 : liveTask.status === 'IN_PROGRESS' ? 55 : 10 }}%</span>
        </div>
        <ProgressBar
          :value="liveTask.status === 'DONE' ? 100 : liveTask.status === 'IN_PROGRESS' ? 55 : 10"
          :tone="liveTask.status === 'DONE' ? 'done' : 'progress'"
          :height="7"
        />
      </div>

      <p class="detail-meta">Updated {{ formatTimeAgo(liveTask.updatedAt) }}</p>
    </div>

    <template #footer>
      <template v-if="liveTask && editing">
        <button class="btn btn-ghost" type="button" :disabled="saving" @click="cancelEdit">
          Cancel
        </button>
        <button
          class="btn btn-primary"
          type="submit"
          form="task-edit-form"
          :disabled="saving"
        >
          <Loader2 v-if="saving" :size="16" class="spin" />
          <Save v-else :size="16" />
          {{ saving ? 'Saving…' : 'Save changes' }}
        </button>
      </template>

      <template v-else>
        <button
          v-if="liveTask"
          class="btn btn-danger-ghost"
          type="button"
          :disabled="deleting"
          @click="handleDelete"
        >
          <Trash2 :size="16" />
          {{ deleting ? 'Deleting…' : 'Delete' }}
        </button>
        <button
          v-if="liveTask"
          class="btn btn-primary"
          type="button"
          @click="startEdit"
        >
          <Pencil :size="15" />
          Edit task
        </button>
        <button class="btn btn-ghost" type="button" @click="emit('close')">Close</button>
      </template>
    </template>
  </SlideOver>
</template>

<style scoped>
.task-detail,
.edit-form {
  display: flex;
  flex-direction: column;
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

.detail-top {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 16px;
}

.detail-description {
  margin: 0 0 20px;
  color: var(--body);
  font-size: 0.9rem;
  line-height: 1.6;
  white-space: pre-wrap;
}

.detail-description.is-empty {
  color: var(--muted);
  font-style: italic;
}

.detail-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
  margin: 0 0 22px;
}

.detail-grid > div {
  padding: 12px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: var(--surface-2);
}

dt {
  display: flex;
  align-items: center;
  gap: 5px;
  color: var(--muted);
  font-size: 0.7rem;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.06em;
}

dd {
  margin: 7px 0 0;
  color: var(--ink);
  font-size: 0.85rem;
  font-weight: 600;
}

dd.is-late {
  color: var(--urgent);
}

.assignee {
  display: flex;
  align-items: center;
  gap: 7px;
}

.status-block {
  margin-bottom: 22px;
}

.status-title {
  margin: 0 0 9px;
  color: var(--muted);
  font-size: 0.72rem;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.08em;
}

.status-options {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}

.status-option {
  height: 38px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--surface-2);
  color: var(--ink-soft);
  font-size: 0.78rem;
  font-weight: 650;
  cursor: pointer;
  transition: border-color 0.16s ease, background 0.16s ease, color 0.16s ease;
}

.status-option:hover {
  border-color: var(--lime);
}

.status-option.is-active {
  border-color: var(--lime);
  background: var(--lime-tint);
  color: var(--lime-deep);
}

.detail-progress {
  margin-bottom: 18px;
}

.progress-label {
  display: flex;
  justify-content: space-between;
  margin-bottom: 8px;
  color: var(--muted);
  font-size: 0.76rem;
  font-weight: 650;
}

.detail-meta {
  margin: 0;
  color: var(--muted);
  font-size: 0.75rem;
}

@media (max-width: 440px) {
  .form-grid,
  .detail-grid {
    grid-template-columns: 1fr;
  }
}
</style>
