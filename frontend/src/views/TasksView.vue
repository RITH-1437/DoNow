<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { Columns3, GripVertical, Plus, Search } from '@lucide/vue'

import AvatarBadge from '@/components/AvatarBadge.vue'
import TaskDetailDrawer from '@/components/tasks/TaskDetailDrawer.vue'
import TaskFormDrawer from '@/components/tasks/TaskFormDrawer.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import PriorityBadge from '@/components/ui/PriorityBadge.vue'
import SegmentedToggle from '@/components/ui/SegmentedToggle.vue'
import StatusBadge from '@/components/ui/StatusBadge.vue'
import { usePreviewStore } from '@/stores/preview'
import type { PreviewTask, TaskStatus } from '@/types/domain'
import { formatDue, formatShortDate, isOverdue } from '@/utils/format'

const preview = usePreviewStore()
const route = useRoute()

onMounted(() => {
  preview.loadWorkspace().catch(() => undefined)
})

const view = ref<'board' | 'list'>('board')
const statusFilter = ref('ALL')
const priorityFilter = ref('ALL')
const projectFilter = ref('ALL')
const search = ref('')
const createOpen = ref(false)
const detailOpen = ref(false)
const selectedTask = ref<PreviewTask | null>(null)
const draggingId = ref<string | null>(null)
const dragOverColumn = ref<TaskStatus | null>(null)
const suppressClick = ref(false)

const viewOptions = [
  { label: 'Board', value: 'board' },
  { label: 'List', value: 'list' },
]

const statusFilters = [
  { value: 'ALL', label: 'All' },
  { value: 'TODO', label: 'To do' },
  { value: 'IN_PROGRESS', label: 'In progress' },
  { value: 'DONE', label: 'Completed' },
  { value: 'OVERDUE', label: 'Overdue' },
]

const priorityFilters = [
  { value: 'ALL', label: 'Any' },
  { value: 'LOW', label: 'Low' },
  { value: 'MEDIUM', label: 'Medium' },
  { value: 'HIGH', label: 'High' },
  { value: 'URGENT', label: 'Urgent' },
]

watch(
  () => route.query,
  (query) => {
    statusFilter.value = typeof query.status === 'string' ? query.status : 'ALL'
    projectFilter.value = typeof query.project === 'string' ? query.project : 'ALL'
    search.value = typeof query.search === 'string' ? query.search : ''
  },
  { immediate: true },
)

function setView(value: string): void {
  view.value = value === 'list' ? 'list' : 'board'
}

const filteredTasks = computed(() => {
  const term = search.value.trim().toLowerCase()
  return preview.tasks.filter((task) => {
    if (statusFilter.value === 'OVERDUE' && !isOverdue(task.dueDate, task.status)) {
      return false
    }
    if (
      statusFilter.value !== 'ALL' &&
      statusFilter.value !== 'OVERDUE' &&
      task.status !== (statusFilter.value as TaskStatus)
    ) {
      return false
    }
    if (priorityFilter.value !== 'ALL' && task.priority !== priorityFilter.value) {
      return false
    }
    if (projectFilter.value !== 'ALL' && task.projectId !== projectFilter.value) {
      return false
    }
    if (
      term &&
      !task.title.toLowerCase().includes(term) &&
      !task.projectName.toLowerCase().includes(term)
    ) {
      return false
    }
    return true
  })
})

const columns = computed(() => [
  {
    status: 'TODO' as TaskStatus,
    label: 'To do',
    color: 'var(--todo)',
    tasks: filteredTasks.value.filter((task) => task.status === 'TODO'),
  },
  {
    status: 'IN_PROGRESS' as TaskStatus,
    label: 'In progress',
    color: 'var(--progress)',
    tasks: filteredTasks.value.filter((task) => task.status === 'IN_PROGRESS'),
  },
  {
    status: 'DONE' as TaskStatus,
    label: 'Completed',
    color: 'var(--done)',
    tasks: filteredTasks.value.filter((task) => task.status === 'DONE'),
  },
])

const hasResults = computed(() => filteredTasks.value.length > 0)

function openTask(task: PreviewTask): void {
  if (suppressClick.value) {
    return
  }
  selectedTask.value = task
  detailOpen.value = true
}

function onDragStart(event: DragEvent, task: PreviewTask): void {
  draggingId.value = task.id
  dragOverColumn.value = null
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'move'
    event.dataTransfer.setData('text/plain', task.id)
  }
}

function onDragOver(event: DragEvent, status: TaskStatus): void {
  event.preventDefault()
  if (event.dataTransfer) {
    event.dataTransfer.dropEffect = 'move'
  }
  dragOverColumn.value = status
}

function onDragLeave(event: DragEvent, status: TaskStatus): void {
  const column = event.currentTarget as HTMLElement | null
  const next = event.relatedTarget as Node | null
  if (!column || (next && column.contains(next))) {
    return
  }
  if (dragOverColumn.value === status) {
    dragOverColumn.value = null
  }
}

function onDrop(event: DragEvent, status: TaskStatus): void {
  event.preventDefault()
  const id = draggingId.value ?? event.dataTransfer?.getData('text/plain') ?? null
  if (id) {
    preview.moveTask(id, status)
  }
  draggingId.value = null
  dragOverColumn.value = null
  suppressClick.value = true
  window.setTimeout(() => {
    suppressClick.value = false
  }, 0)
}

function onDragEnd(): void {
  draggingId.value = null
  dragOverColumn.value = null
  suppressClick.value = true
  window.setTimeout(() => {
    suppressClick.value = false
  }, 0)
}

function dueLabel(task: PreviewTask): string {
  return task.status === 'DONE' ? formatShortDate(task.dueDate) : formatDue(task.dueDate).label
}

function dueLate(task: PreviewTask): boolean {
  return task.status !== 'DONE' && formatDue(task.dueDate).overdue
}
</script>

<template>
  <div class="page tasks-page">
    <header class="page-head">
      <div>
        <div class="eyebrow-row">
          <span class="eyebrow">Workspace</span>
        </div>
        <h1 class="page-title">Tasks</h1>
        <p class="page-subtitle">Plan, move and finish work across every active project.</p>
      </div>

      <div class="head-actions">
        <SegmentedToggle
          :model-value="view"
          :options="viewOptions"
          aria-label="Task view"
          size="sm"
          @update:model-value="setView"
        />
        <button
          class="btn btn-primary"
          type="button"
          :disabled="preview.projects.length === 0"
          :title="preview.projects.length === 0 ? 'Create a project before adding tasks' : undefined"
          @click="createOpen = true"
        >
          <Plus :size="17" />
          New task
        </button>
      </div>
    </header>

    <template v-if="preview.tasks.length">
    <section class="filter-bar card">
      <div class="filter-group">
        <span class="filter-label">Status</span>
        <button
          v-for="filter in statusFilters"
          :key="filter.value"
          type="button"
          class="chip"
          :class="{ 'is-active': statusFilter === filter.value }"
          @click="statusFilter = filter.value"
        >
          {{ filter.label }}
        </button>
      </div>

      <div class="filter-group">
        <span class="filter-label">Priority</span>
        <button
          v-for="filter in priorityFilters"
          :key="filter.value"
          type="button"
          class="chip"
          :class="{ 'is-active': priorityFilter === filter.value }"
          @click="priorityFilter = filter.value"
        >
          {{ filter.label }}
        </button>
      </div>

      <div class="filter-tail">
        <label class="select-inline">
          <span class="filter-label">Project</span>
          <select v-model="projectFilter" class="select select-sm">
            <option value="ALL">All projects</option>
            <option v-for="project in preview.projects" :key="project.id" :value="project.id">
              {{ project.name }}
            </option>
          </select>
        </label>

        <label class="search-inline">
          <Search :size="15" />
          <input v-model="search" type="search" placeholder="Filter tasks…" aria-label="Filter tasks" />
        </label>
      </div>
    </section>

    <section v-if="view === 'board'" class="board-wrap">
      <div class="board-hint">
        <GripVertical :size="14" />
        Drag a card into another column to change its status.
      </div>

      <div class="kanban">
        <article
          v-for="column in columns"
          :key="column.status"
          class="kanban-column"
          :class="{ 'is-drop-target': dragOverColumn === column.status }"
          @dragover="onDragOver($event, column.status)"
          @dragleave="onDragLeave($event, column.status)"
          @drop="onDrop($event, column.status)"
        >
          <header class="column-head">
            <span class="column-dot" :style="{ background: column.color }"></span>
            <h2>{{ column.label }}</h2>
            <span class="column-count tabular">{{ column.tasks.length }}</span>
          </header>

          <TransitionGroup name="task-list" tag="div" class="kanban-stack">
            <button
              v-for="task in column.tasks"
              :key="task.id"
              type="button"
              class="task-card card hover-lift"
              :class="{ 'is-dragging': draggingId === task.id }"
              draggable="true"
              title="Drag to move between columns"
              @dragstart="onDragStart($event, task)"
              @dragend="onDragEnd"
              @click="openTask(task)"
            >
              <div class="task-card-top">
                <PriorityBadge :priority="task.priority" />
                <span class="task-due" :class="{ 'is-late': dueLate(task) }">
                  {{ dueLabel(task) }}
                </span>
              </div>
              <h3>{{ task.title }}</h3>
              <p class="task-project">{{ task.projectName }}</p>
              <footer class="task-card-foot">
                <AvatarBadge :name="task.assignee.name" :color="task.assignee.color" size="sm" />
                <span>{{ task.assignee.name }}</span>
              </footer>
            </button>

            <p v-if="column.tasks.length === 0" key="empty" class="column-empty">
              Drop a task here
            </p>
          </TransitionGroup>
        </article>
      </div>
    </section>

    <section v-else class="list-panel card">
      <div v-if="hasResults" class="table-wrap">
        <table class="table">
          <thead>
            <tr>
              <th>Task</th>
              <th>Project</th>
              <th>Status</th>
              <th>Priority</th>
              <th>Assignee</th>
              <th>Due</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="task in filteredTasks"
              :key="task.id"
              class="task-row"
              @click="openTask(task)"
            >
              <td>
                <span class="list-title">{{ task.title }}</span>
              </td>
              <td><span class="list-project">{{ task.projectName }}</span></td>
              <td><StatusBadge :status="task.status" :overdue="isOverdue(task.dueDate, task.status)" /></td>
              <td><PriorityBadge :priority="task.priority" /></td>
              <td>
                <span class="assignee-cell">
                  <AvatarBadge :name="task.assignee.name" :color="task.assignee.color" size="sm" />
                  {{ task.assignee.name.split(' ')[0] }}
                </span>
              </td>
              <td>
                <span class="due-cell" :class="{ 'is-late': dueLate(task) }">
                  {{ dueLabel(task) }}
                </span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div v-else class="list-empty">
        <Columns3 :size="22" />
        <p>No tasks match those filters.</p>
      </div>
    </section>
    </template>

    <EmptyState
      v-else
      :icon="Columns3"
      title="No tasks yet"
      description="Tasks will appear here once the Tasks API is connected."
    />

    <TaskFormDrawer :open="createOpen" @close="createOpen = false" />
    <TaskDetailDrawer
      :open="detailOpen"
      :task="selectedTask"
      @close="detailOpen = false"
    />
  </div>
</template>

<style scoped>
.head-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.eyebrow-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.filter-bar {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-bottom: 18px;
  padding: 14px;
}

.filter-group {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.filter-label {
  margin-right: 3px;
  color: var(--muted);
  font-size: 0.66rem;
  font-weight: 800;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  white-space: nowrap;
}

.filter-tail {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  padding-top: 4px;
  border-top: 1px dashed var(--line);
}

.select-inline {
  display: flex;
  align-items: center;
  gap: 7px;
}

.select-sm {
  width: auto;
  height: 34px;
  padding-right: 30px;
  border-radius: 999px;
  font-size: 0.78rem;
}

.search-inline {
  display: flex;
  align-items: center;
  gap: 7px;
  flex: 1;
  min-width: 180px;
  height: 34px;
  padding: 0 10px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: var(--surface);
  color: var(--muted);
}

.search-inline:focus-within {
  border-color: var(--lime);
}

.search-inline input {
  width: 100%;
  border: 0;
  outline: 0;
  background: transparent;
  color: var(--ink);
  font-size: 0.8rem;
}

.kanban {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
  align-items: start;
}

.board-hint {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 0 4px 10px;
  color: var(--muted);
  font-size: 0.72rem;
}

.kanban-column {
  min-width: 0;
  border-radius: 14px;
  transition: background 0.18s ease, box-shadow 0.18s ease;
}

.kanban-column.is-drop-target {
  background: var(--lime-tint-soft);
  box-shadow: inset 0 0 0 1.5px var(--lime);
}

.column-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
  padding: 0 4px;
}

.column-dot {
  width: 8px;
  height: 8px;
  border-radius: 3px;
}

.column-head h2 {
  margin: 0;
  font-size: 0.85rem;
  font-weight: 750;
}

.column-count {
  display: inline-grid;
  place-items: center;
  min-width: 20px;
  height: 20px;
  margin-left: auto;
  padding: 0 6px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: var(--surface);
  color: var(--muted);
  font-size: 0.66rem;
  font-weight: 700;
}

.kanban-stack {
  position: relative;
  display: grid;
  gap: 10px;
}

.task-card {
  display: block;
  width: 100%;
  padding: 14px;
  border-radius: 14px;
  text-align: left;
  background: var(--surface);
  cursor: grab;
  user-select: none;
}

.task-card:active {
  cursor: grabbing;
}

.task-card.is-dragging {
  opacity: 0.42;
  transform: scale(0.98) rotate(0.6deg);
  box-shadow: none;
}

.task-list-move {
  transition: transform 0.3s cubic-bezier(0.22, 1, 0.36, 1);
}

.task-list-enter-active {
  transition: opacity 0.2s ease, transform 0.2s ease;
}

.task-list-leave-active {
  transition: opacity 0.14s ease;
}

.task-list-enter-from,
.task-list-leave-to {
  opacity: 0;
  transform: translateY(6px) scale(0.98);
}

.task-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.task-due {
  color: var(--muted);
  font-size: 0.68rem;
  white-space: nowrap;
}

.task-due.is-late {
  color: var(--urgent);
  font-weight: 650;
}

.task-card h3 {
  margin: 10px 0 3px;
  color: var(--ink);
  font-size: 0.87rem;
  font-weight: 680;
  line-height: 1.35;
}

.task-project {
  margin: 0 0 12px;
  color: var(--muted);
  font-size: 0.7rem;
}

.task-card-foot {
  display: flex;
  align-items: center;
  gap: 7px;
  padding-top: 10px;
  border-top: 1px dashed var(--line);
  color: var(--muted);
  font-size: 0.7rem;
}

.column-empty {
  margin: 0;
  padding: 20px 12px;
  border: 1px dashed var(--line);
  border-radius: 12px;
  color: var(--muted);
  font-size: 0.75rem;
  text-align: center;
}

.list-panel {
  padding: 6px 4px;
}

.table-wrap {
  overflow-x: auto;
  -webkit-overflow-scrolling: touch;
}

.list-title {
  color: var(--ink);
  font-size: 0.84rem;
  font-weight: 650;
  white-space: nowrap;
}

.list-project {
  color: var(--muted);
  font-size: 0.78rem;
  white-space: nowrap;
}

.task-row {
  cursor: pointer;
}

.assignee-cell {
  display: flex;
  align-items: center;
  gap: 7px;
  color: var(--ink-soft);
  font-size: 0.78rem;
  white-space: nowrap;
}

.due-cell {
  color: var(--muted);
  font-size: 0.76rem;
  white-space: nowrap;
}

.due-cell.is-late {
  color: var(--urgent);
  font-weight: 650;
}

.list-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 40px;
  color: var(--muted);
  font-size: 0.85rem;
}

.list-empty p {
  margin: 0;
}

@media (max-width: 1000px) {
  .kanban {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 640px) {
  .tasks-actions {
    width: 100%;
    flex-wrap: wrap;
    justify-content: space-between;
    gap: 10px;
  }

  .tasks-actions .btn {
    flex: 1;
  }

  .filter-tail {
    flex-direction: column;
    align-items: stretch;
  }

  .select-inline {
    justify-content: space-between;
  }

  .select-sm {
    flex: 1;
    min-width: 0;
  }

  .search-inline {
    min-width: 0;
    width: 100%;
  }
}
</style>
