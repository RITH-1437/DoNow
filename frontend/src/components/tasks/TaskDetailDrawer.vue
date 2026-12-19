<script setup lang="ts">
import { computed, ref } from 'vue'
import { CalendarDays, Flag, FolderKanban, Trash2, UserRound } from '@lucide/vue'

import AvatarBadge from '@/components/AvatarBadge.vue'
import PriorityBadge from '@/components/ui/PriorityBadge.vue'
import ProgressBar from '@/components/ui/ProgressBar.vue'
import SlideOver from '@/components/ui/SlideOver.vue'
import StatusBadge from '@/components/ui/StatusBadge.vue'
import { usePreviewStore } from '@/stores/preview'
import type { PreviewTask, TaskStatus } from '@/types/domain'
import { formatDue, formatShortDate, formatTimeAgo, isOverdue } from '@/utils/format'

const props = defineProps<{
  open: boolean
  task: PreviewTask | null
}>()

const emit = defineEmits<{ close: [] }>()
const preview = usePreviewStore()
const deleting = ref(false)

const liveTask = computed(() =>
  props.task ? (preview.tasks.find((item) => item.id === props.task?.id) ?? props.task) : null,
)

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
    :title="liveTask?.title ?? 'Task details'"
    :subtitle="liveTask?.projectName"
    @close="emit('close')"
  >
    <div v-if="liveTask" class="task-detail">
      <div class="detail-top">
        <StatusBadge :status="liveTask.status" :overdue="overdue" />
        <PriorityBadge :priority="liveTask.priority" />
      </div>

      <p v-if="liveTask.description" class="detail-description">{{ liveTask.description }}</p>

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
      <button
        v-if="liveTask"
        class="btn btn-danger-ghost"
        type="button"
        :disabled="deleting"
        @click="handleDelete"
      >
        <Trash2 :size="16" />
        {{ deleting ? 'Deleting…' : 'Delete task' }}
      </button>
      <button class="btn btn-ghost" type="button" @click="emit('close')">Close</button>
    </template>
  </SlideOver>
</template>

<style scoped>
.task-detail {
  display: flex;
  flex-direction: column;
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
  font-weight: 650;
  text-transform: uppercase;
  letter-spacing: 0.06em;
}

dd {
  margin: 6px 0 0;
  color: var(--ink);
  font-size: 0.85rem;
  font-weight: 650;
}

dd.is-late {
  color: var(--urgent);
}

dd.assignee {
  display: flex;
  align-items: center;
  gap: 7px;
}

.status-block {
  margin-bottom: 20px;
}

.status-title {
  margin: 0 0 8px;
  color: var(--muted);
  font-size: 0.72rem;
  font-weight: 700;
  letter-spacing: 0.06em;
  text-transform: uppercase;
}

.status-options {
  display: flex;
  gap: 7px;
  flex-wrap: wrap;
}

.status-option {
  height: 34px;
  padding: 0 12px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: var(--surface);
  color: var(--ink-soft);
  font-size: 0.76rem;
  font-weight: 650;
  cursor: pointer;
  transition: background 0.16s ease, border-color 0.16s ease, color 0.16s ease;
}

.status-option:hover {
  border-color: var(--lime);
  color: var(--lime-deep);
}

.status-option.is-active {
  border-color: transparent;
  background: var(--lime-tint);
  color: var(--lime-deep);
}

.detail-progress {
  padding: 12px;
  border: 1px dashed var(--line);
  border-radius: 12px;
}

.progress-label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 7px;
  color: var(--muted);
  font-size: 0.75rem;
  font-weight: 650;
}

.detail-meta {
  margin: 16px 0 0;
  color: var(--muted);
  font-size: 0.72rem;
}

@media (max-width: 420px) {
  .detail-grid {
    grid-template-columns: 1fr;
  }
}
</style>
