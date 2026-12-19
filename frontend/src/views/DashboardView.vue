<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  AlarmClock,
  ArrowRight,
  Check,
  CheckCircle2,
  Circle,
  ListTodo,
  Plus,
  Target,
  Timer,
} from '@lucide/vue'

import AvatarBadge from '@/components/AvatarBadge.vue'
import ThroughputChart from '@/components/charts/ThroughputChart.vue'
import StatusDonutChart from '@/components/charts/StatusDonutChart.vue'
import PriorityBarChart from '@/components/charts/PriorityBarChart.vue'
import TaskFormDrawer from '@/components/tasks/TaskFormDrawer.vue'
import ErrorBanner from '@/components/ErrorBanner.vue'
import PriorityBadge from '@/components/ui/PriorityBadge.vue'
import ProgressBar from '@/components/ui/ProgressBar.vue'
import SegmentedToggle from '@/components/ui/SegmentedToggle.vue'
import StatCard from '@/components/ui/StatCard.vue'
import StateCard from '@/components/ui/StateCard.vue'
import StatusBadge from '@/components/ui/StatusBadge.vue'
import {
  deltasByRange,
  sparklinesByRange,
  throughputByRange,
  timeRangeOptions,
} from '@/api/dashboardDefaults'
import { useAuthStore } from '@/stores/auth'
import { usePreviewStore } from '@/stores/preview'
import { useUserStore } from '@/stores/user'
import type { PreviewTask, TaskPriority, TimeRange } from '@/types/domain'
import { formatDue, formatLongDate, formatShortDate, greeting, isOverdue } from '@/utils/format'

const auth = useAuthStore()
const users = useUserStore()
const preview = usePreviewStore()
const router = useRouter()

const range = ref<TimeRange>('7d')
const taskDrawerOpen = ref(false)
const toast = ref<string | null>(null)
let toastTimer: number | undefined

onMounted(() => {
  if (!users.profile) {
    users.fetchProfile().catch(() => undefined)
  }
  preview.loadWorkspace().catch(() => undefined)
})

onBeforeUnmount(() => {
  if (toastTimer) {
    window.clearTimeout(toastTimer)
  }
})

const displayName = computed(
  () => users.profile?.displayName || auth.user?.displayName || 'there',
)
const firstName = computed(() => displayName.value.split(' ')[0])
const todayLabel = computed(() => formatLongDate(new Date()))
const rangeLabel = computed(
  () => timeRangeOptions.find((option) => option.value === range.value)?.label ?? '7 days',
)

function setRange(value: string): void {
  range.value = value as TimeRange
}

function rangeStart(): number {
  if (range.value === 'all') {
    return 0
  }
  const days = range.value === '7d' ? 7 : 30
  const cutoff = new Date()
  cutoff.setDate(cutoff.getDate() - days)
  return cutoff.getTime()
}

const filteredTasks = computed(() =>
  preview.tasks.filter((task) => new Date(task.updatedAt).getTime() >= rangeStart()),
)

const stats = computed(() => {
  const list = filteredTasks.value
  const done = list.filter((task) => task.status === 'DONE').length
  const inProgress = list.filter((task) => task.status === 'IN_PROGRESS').length
  const todo = list.filter((task) => task.status === 'TODO').length
  const overdue = list.filter((task) => isOverdue(task.dueDate, task.status)).length
  const total = list.length
  return {
    total,
    done,
    inProgress,
    todo,
    overdue,
    rate: total === 0 ? 0 : Math.round((done / total) * 100),
  }
})

function share(count: number): number {
  return stats.value.total === 0 ? 0 : Math.round((count / stats.value.total) * 100)
}

const kpis = computed(() => {
  const delta = deltasByRange[range.value]
  const sparks = sparklinesByRange[range.value]
  return [
    {
      label: 'Total tasks',
      value: stats.value.total,
      icon: ListTodo,
      delta: delta.total,
      sparkline: sparks.total,
      tone: 'lime' as const,
    },
    {
      label: 'Completed',
      value: stats.value.done,
      icon: CheckCircle2,
      delta: delta.completed,
      sparkline: sparks.completed,
      tone: 'teal' as const,
    },
    {
      label: 'In progress',
      value: stats.value.inProgress,
      icon: Timer,
      delta: delta.inProgress,
      sparkline: sparks.inProgress,
      tone: 'amber' as const,
    },
    {
      label: 'Completion rate',
      value: stats.value.rate,
      icon: Target,
      delta: delta.rate,
      sparkline: sparks.rate,
      tone: 'lime' as const,
      suffix: '%',
      progress: stats.value.total > 0 ? stats.value.rate : undefined,
    },
  ]
})

const stateCards = computed(() => [
  {
    label: 'To do',
    count: stats.value.todo,
    share: share(stats.value.todo),
    tone: 'todo' as const,
    icon: Circle,
    status: 'TODO',
  },
  {
    label: 'In progress',
    count: stats.value.inProgress,
    share: share(stats.value.inProgress),
    tone: 'progress' as const,
    icon: Timer,
    status: 'IN_PROGRESS',
  },
  {
    label: 'Completed',
    count: stats.value.done,
    share: share(stats.value.done),
    tone: 'done' as const,
    icon: CheckCircle2,
    status: 'DONE',
  },
  {
    label: 'Overdue',
    count: stats.value.overdue,
    share: share(stats.value.overdue),
    tone: 'overdue' as const,
    icon: AlarmClock,
    status: 'OVERDUE',
  },
])

const priorityCounts = computed<Record<TaskPriority, number>>(() => {
  const counts: Record<TaskPriority, number> = { LOW: 0, MEDIUM: 0, HIGH: 0, URGENT: 0 }
  filteredTasks.value.forEach((task) => {
    counts[task.priority] += 1
  })
  return counts
})

const recentTasks = computed(() =>
  [...filteredTasks.value]
    .sort((a, b) => new Date(b.updatedAt).getTime() - new Date(a.updatedAt).getTime())
    .slice(0, 6),
)

const activeProjects = computed(() => preview.projects.slice(0, 3))

function openStatus(status: string): void {
  router.push({ name: 'tasks', query: { status } })
}

function toggleDone(task: PreviewTask): void {
  preview.updateTaskStatus(task.id, task.status === 'DONE' ? 'TODO' : 'DONE')
}

function dueLabel(task: PreviewTask): string {
  return task.status === 'DONE' ? formatShortDate(task.dueDate) : formatDue(task.dueDate).label
}

function dueLate(task: PreviewTask): boolean {
  return task.status !== 'DONE' && formatDue(task.dueDate).overdue
}

function onTaskCreated(task: PreviewTask): void {
  toast.value = `Preview task “${task.title}” added`
  if (toastTimer) {
    window.clearTimeout(toastTimer)
  }
  toastTimer = window.setTimeout(() => {
    toast.value = null
  }, 2800)
}
</script>

<template>
  <div class="page dashboard">
    <header class="dash-head">
      <div class="dash-intro">
        <div class="eyebrow-row">
          <span class="eyebrow">Overview</span>
        </div>
        <h1 class="page-title">{{ greeting() }}, {{ firstName }}.</h1>
        <p class="page-subtitle">{{ todayLabel }} · Here is what needs your attention.</p>
      </div>

      <div class="dash-actions">
        <SegmentedToggle
          :model-value="range"
          :options="timeRangeOptions"
          aria-label="Dashboard timeframe"
          @update:model-value="setRange"
        />
        <button
          class="btn btn-primary"
          type="button"
          :disabled="preview.projects.length === 0"
          :title="preview.projects.length === 0 ? 'Create a project before adding tasks' : undefined"
          @click="taskDrawerOpen = true"
        >
          <Plus :size="17" />
          New task
        </button>
      </div>
    </header>

    <ErrorBanner :message="users.error" />

    <section class="kpi-grid">
      <StatCard
        v-for="(card, index) in kpis"
        :key="card.label"
        v-bind="card"
        class="stagger-item"
        :style="{ animationDelay: `${index * 55}ms` }"
      />
    </section>

    <section class="charts-grid">
      <article class="panel card span-8">
        <div class="section-head">
          <div>
            <h2 class="card-title">Task throughput</h2>
            <p class="card-subtitle">Completed work against newly created tasks.</p>
          </div>
          <span class="badge badge-soft">{{ rangeLabel }}</span>
        </div>
        <ThroughputChart v-if="throughputByRange[range].length" :data="throughputByRange[range]" />
        <div v-else class="panel-empty">No throughput data yet. Connect the Tasks API to populate this chart.</div>
      </article>

      <article class="panel card span-4">
        <div class="section-head">
          <div>
            <h2 class="card-title">State distribution</h2>
            <p class="card-subtitle">Where the workload sits right now.</p>
          </div>
        </div>
        <StatusDonutChart
          v-if="stats.total > 0"
          :todo="stats.todo"
          :in-progress="stats.inProgress"
          :done="stats.done"
        />
        <div v-else class="panel-empty">No tasks yet. Task states will appear here.</div>
      </article>
    </section>

    <section class="state-grid">
      <div class="state-cards">
        <StateCard
          v-for="(card, index) in stateCards"
          :key="card.label"
          :label="card.label"
          :count="card.count"
          :share="card.share"
          :tone="card.tone"
          :icon="card.icon"
          class="stagger-item"
          :style="{ animationDelay: `${140 + index * 45}ms` }"
          @select="openStatus(card.status)"
        />
      </div>

      <article class="panel card priority-card">
        <div class="section-head">
          <div>
            <h2 class="card-title">Tasks by priority</h2>
            <p class="card-subtitle">Urgent work first, always.</p>
          </div>
        </div>
        <PriorityBarChart v-if="stats.total > 0" v-bind="priorityCounts" />
        <div v-else class="panel-empty">No priority data yet.</div>
      </article>
    </section>

    <section class="bottom-grid">
      <article class="panel card">
        <div class="section-head">
          <div>
            <h2 class="card-title">Recent tasks</h2>
            <p class="card-subtitle">The latest movement across your projects.</p>
          </div>
          <RouterLink :to="{ name: 'tasks' }" class="text-link">
            View all
            <ArrowRight :size="14" />
          </RouterLink>
        </div>

        <div v-if="recentTasks.length" class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>Task</th>
                <th>Status</th>
                <th>Priority</th>
                <th>Assignee</th>
                <th>Due</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="task in recentTasks" :key="task.id">
                <td>
                  <div class="task-cell">
                    <button
                      type="button"
                      class="task-check"
                      :class="{ 'is-done': task.status === 'DONE' }"
                      :aria-label="task.status === 'DONE' ? 'Reopen task' : 'Complete task'"
                      @click="toggleDone(task)"
                    >
                      <Check v-if="task.status === 'DONE'" :size="12" />
                    </button>
                    <div class="task-copy">
                      <span class="task-name">{{ task.title }}</span>
                      <span class="task-project">
                        <span class="project-dot" :style="{ background: preview.projects.find((p) => p.id === task.projectId)?.color }"></span>
                        {{ task.projectName }}
                      </span>
                    </div>
                  </div>
                </td>
                <td><StatusBadge :status="task.status" :overdue="isOverdue(task.dueDate, task.status)" /></td>
                <td><PriorityBadge :priority="task.priority" /></td>
                <td>
                  <span class="assignee">
                    <AvatarBadge :name="task.assignee.name" :color="task.assignee.color" size="sm" />
                    <span>{{ task.assignee.name.split(' ')[0] }}</span>
                  </span>
                </td>
                <td>
                  <span class="due" :class="{ 'is-late': dueLate(task) }">
                    {{ dueLabel(task) }}
                  </span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-else class="panel-empty">No recent tasks yet.</div>
      </article>

      <article class="panel card">
        <div class="section-head">
          <div>
            <h2 class="card-title">Active projects</h2>
            <p class="card-subtitle">Momentum at a glance.</p>
          </div>
          <RouterLink :to="{ name: 'projects' }" class="text-link">
            All
            <ArrowRight :size="14" />
          </RouterLink>
        </div>

        <div v-if="activeProjects.length" class="project-list">
          <RouterLink
            v-for="project in activeProjects"
            :key="project.id"
            :to="{ name: 'tasks', query: { project: project.id } }"
            class="project-row"
          >
            <span class="project-stripe" :style="{ background: project.color }"></span>
            <div class="project-copy">
              <strong>{{ project.name }}</strong>
              <span>{{ project.taskCount }} tasks · {{ project.progress }}% complete</span>
            </div>
            <div class="project-progress">
              <ProgressBar :value="project.progress" :height="5" />
            </div>
          </RouterLink>
        </div>
        <div v-else class="panel-empty">No projects yet. Active projects will appear here.</div>
      </article>
    </section>

    <TaskFormDrawer
      :open="taskDrawerOpen"
      @close="taskDrawerOpen = false"
      @created="onTaskCreated"
    />

    <Transition name="modal-fade">
      <div v-if="toast" class="toast card" role="status">{{ toast }}</div>
    </Transition>
  </div>
</template>

<style scoped>
.panel-empty {
  display: grid;
  place-items: center;
  min-height: 120px;
  padding: 22px 14px;
  border: 1px dashed var(--line);
  border-radius: 12px;
  color: var(--muted);
  font-size: 0.82rem;
  text-align: center;
}

.dash-head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18px;
  margin-bottom: 24px;
}

.eyebrow-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.dash-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.charts-grid {
  display: grid;
  grid-template-columns: repeat(12, minmax(0, 1fr));
  gap: 16px;
  margin-top: 16px;
}

.span-8 {
  grid-column: span 8;
}

.span-4 {
  grid-column: span 4;
}

.state-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.45fr) minmax(290px, 0.75fr);
  gap: 16px;
  align-items: start;
  margin-top: 16px;
}

.state-cards {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  align-items: start;
}

.priority-card {
  display: flex;
  flex-direction: column;
}

.bottom-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.55fr) minmax(280px, 0.85fr);
  gap: 16px;
  align-items: start;
  margin-top: 16px;
}

.table-wrap {
  overflow-x: auto;
}

.task-cell {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 220px;
}

.task-check {
  display: grid;
  place-items: center;
  flex: none;
  width: 20px;
  height: 20px;
  border: 1.5px solid var(--line);
  border-radius: 6px;
  background: var(--surface);
  color: transparent;
  cursor: pointer;
  transition: background 0.16s ease, border-color 0.16s ease, color 0.16s ease,
    transform 0.16s ease;
}

.task-check:hover {
  border-color: var(--lime);
}

.task-check.is-done {
  border-color: var(--lime);
  background: var(--lime-tint);
  color: var(--lime-deep);
}

.task-check:active {
  transform: scale(0.9);
}

.task-copy {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.task-name {
  color: var(--ink);
  font-size: 0.82rem;
  font-weight: 650;
}

.task-project {
  display: flex;
  align-items: center;
  gap: 5px;
  margin-top: 2px;
  color: var(--muted);
  font-size: 0.68rem;
}

.project-dot {
  width: 6px;
  height: 6px;
  border-radius: 2px;
  background: var(--lime);
}

.assignee {
  display: flex;
  align-items: center;
  gap: 7px;
  color: var(--ink-soft);
  font-size: 0.78rem;
  white-space: nowrap;
}

.due {
  color: var(--muted);
  font-size: 0.76rem;
  white-space: nowrap;
}

.due.is-late {
  color: var(--urgent);
  font-weight: 650;
}

.text-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--lime-mid);
  font-size: 0.76rem;
  font-weight: 700;
  white-space: nowrap;
}

.text-link:hover {
  color: var(--lime-deep);
}

.project-list {
  display: grid;
  gap: 8px;
}

.project-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px;
  border: 1px solid transparent;
  border-radius: 12px;
  color: inherit;
  transition: background 0.16s ease, border-color 0.16s ease;
}

.project-row:hover {
  border-color: var(--line);
  background: var(--surface-muted);
}

.project-stripe {
  flex: none;
  width: 5px;
  height: 36px;
  border-radius: 999px;
}

.project-copy {
  display: flex;
  flex-direction: column;
  min-width: 0;
  flex: 1;
}

.project-copy strong {
  overflow: hidden;
  color: var(--ink);
  font-size: 0.8rem;
  font-weight: 650;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.project-copy span {
  margin-top: 2px;
  color: var(--muted);
  font-size: 0.68rem;
}

.project-progress {
  width: 96px;
  flex: none;
}

.toast {
  position: fixed;
  right: 24px;
  bottom: 24px;
  z-index: 120;
  padding: 12px 16px;
  border-color: color-mix(in srgb, var(--lime) 45%, var(--line));
  background: var(--surface);
  color: var(--ink);
  font-size: 0.82rem;
  font-weight: 600;
  box-shadow: var(--shadow-lg);
}

@media (max-width: 1180px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .span-8,
  .span-4 {
    grid-column: span 12;
  }

  .state-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .state-cards {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }

  .bottom-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 760px) {
  .state-cards {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .dash-actions {
    width: 100%;
    flex-wrap: wrap;
    justify-content: space-between;
    gap: 10px;
  }
}

@media (max-width: 560px) {
  .kpi-grid,
  .state-cards {
    grid-template-columns: minmax(0, 1fr);
  }

  .dash-actions .btn {
    flex: 1;
  }

  .project-progress {
    display: none;
  }

  .toast {
    right: 14px;
    bottom: calc(14px + env(safe-area-inset-bottom));
    left: 14px;
  }
}
</style>
