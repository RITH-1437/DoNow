import { computed, ref } from 'vue'
import { defineStore } from 'pinia'

import { projectApi, type ProjectDto } from '@/api/projectApi'
import { taskApi, type TaskDto, type UpdateTaskPayload } from '@/api/taskApi'
import { useAuthStore } from '@/stores/auth'
import { useUserStore } from '@/stores/user'
import type {
  NewProjectInput,
  NewTaskInput,
  Person,
  PreviewNotification,
  PreviewProject,
  PreviewTask,
  TaskStatus,
} from '@/types/domain'
import { toApiError } from '@/utils/errors'
import { initials } from '@/utils/format'

export const usePreviewStore = defineStore('preview', () => {
  const rawProjects = ref<ProjectDto[]>([])
  const rawTasks = ref<TaskDto[]>([])
  const notifications = ref<PreviewNotification[]>([])
  const loading = ref(false)
  const loaded = ref(false)
  const error = ref<string | null>(null)

  const auth = useAuthStore()
  const users = useUserStore()

  const currentOwner = computed<Person>(() => {
    const id = users.profile?.id ?? auth.user?.id ?? 'me'
    const name = users.profile?.displayName ?? auth.user?.displayName ?? 'You'
    return { id, name, initials: initials(name), color: '#84CC16' }
  })

  const projectNameById = computed(() => {
    const map = new Map<string, string>()
    for (const p of rawProjects.value) {
      map.set(p.id, p.name)
    }
    return map
  })

  const tasks = computed<PreviewTask[]>(() => {
    const owner = currentOwner.value
    const names = projectNameById.value
    return rawTasks.value.map((dto) => ({
      id: dto.id,
      title: dto.title,
      description: dto.description ?? undefined,
      projectId: dto.projectId ?? '',
      projectName: dto.projectId ? (names.get(dto.projectId) ?? 'Personal') : 'Personal',
      status: dto.status,
      priority: dto.priority,
      assignee: owner,
      createdBy: owner,
      dueDate: dto.dueDate ?? dto.createdAt,
      createdAt: dto.createdAt,
      updatedAt: dto.updatedAt,
      completedAt: dto.completedAt,
    }))
  })

  const projects = computed<PreviewProject[]>(() => {
    const owner = currentOwner.value
    return rawProjects.value.map((dto) => {
      const projectTasks = rawTasks.value.filter((t) => t.projectId === dto.id)
      const total = projectTasks.length
      const done = projectTasks.filter((t) => t.status === 'DONE').length
      const progress = total === 0 ? 0 : Math.round((done / total) * 100)
      return {
        id: dto.id,
        name: dto.name,
        description: dto.description ?? '',
        color: dto.color,
        progress,
        taskCount: total,
        members: [owner],
        updatedAt: dto.updatedAt,
      }
    })
  })

  const unreadCount = computed(
    () => notifications.value.filter((notification) => !notification.read).length,
  )

  async function loadWorkspace(force = false): Promise<void> {
    if (loading.value || (loaded.value && !force)) {
      return
    }
    loading.value = true
    error.value = null
    try {
      const [fetchedProjects, fetchedTasks] = await Promise.all([
        projectApi.list(),
        taskApi.list(),
      ])
      rawProjects.value = fetchedProjects
      rawTasks.value = fetchedTasks
      loaded.value = true
    } catch (caught) {
      error.value = toApiError(caught).message
    } finally {
      loading.value = false
    }
  }

  async function addProject(input: NewProjectInput): Promise<PreviewProject> {
    const created = await projectApi.create({
      name: input.name.trim(),
      description: input.description?.trim() || undefined,
      color: input.color || '#84CC16',
    })
    rawProjects.value = [created, ...rawProjects.value]
    return projects.value.find((p) => p.id === created.id)!
  }

  async function deleteProject(projectId: string): Promise<void> {
    await projectApi.remove(projectId)
    rawProjects.value = rawProjects.value.filter((p) => p.id !== projectId)
    rawTasks.value = rawTasks.value.map((t) =>
      t.projectId === projectId ? { ...t, projectId: null } : t,
    )
  }

  async function addTask(input: NewTaskInput): Promise<PreviewTask> {
    const created = await taskApi.create({
      title: input.title.trim(),
      description: input.description?.trim() || undefined,
      projectId: input.projectId ? input.projectId : null,
      priority: input.priority,
      status: input.status,
      dueDate: input.dueDate || null,
    })
    rawTasks.value = [created, ...rawTasks.value]
    return tasks.value.find((t) => t.id === created.id)!
  }

  async function updateTask(id: string, payload: UpdateTaskPayload): Promise<PreviewTask | null> {
    const updated = await taskApi.update(id, payload)
    const index = rawTasks.value.findIndex((t) => t.id === id)
    if (index >= 0) {
      rawTasks.value[index] = updated
    } else {
      rawTasks.value = [updated, ...rawTasks.value]
    }
    return tasks.value.find((t) => t.id === id) ?? null
  }

  async function updateTaskStatus(id: string, status: TaskStatus): Promise<PreviewTask | null> {
    const index = rawTasks.value.findIndex((t) => t.id === id)
    if (index < 0) {
      return null
    }
    const previous = rawTasks.value[index]
    const now = new Date().toISOString()
    rawTasks.value[index] = {
      ...previous,
      status,
      updatedAt: now,
      completedAt: status === 'DONE' ? now : null,
    }
    try {
      const updated = await taskApi.updateStatus(id, status)
      const currentIndex = rawTasks.value.findIndex((t) => t.id === id)
      if (currentIndex >= 0) {
        rawTasks.value[currentIndex] = updated
      }
      return tasks.value.find((t) => t.id === id) ?? null
    } catch (caught) {
      const currentIndex = rawTasks.value.findIndex((t) => t.id === id)
      if (currentIndex >= 0) {
        rawTasks.value[currentIndex] = previous
      }
      error.value = toApiError(caught).message
      return null
    }
  }

  async function moveTask(id: string, status: TaskStatus): Promise<PreviewTask | null> {
    return updateTaskStatus(id, status)
  }

  async function deleteTask(id: string): Promise<void> {
    await taskApi.remove(id)
    rawTasks.value = rawTasks.value.filter((t) => t.id !== id)
  }

  function markRead(id: string): void {
    const target = notifications.value.find((notification) => notification.id === id)
    if (target) {
      target.read = true
    }
  }

  function markAllRead(): void {
    notifications.value.forEach((notification) => {
      notification.read = true
    })
  }

  function reset(): void {
    rawProjects.value = []
    rawTasks.value = []
    notifications.value = []
    loaded.value = false
    error.value = null
  }

  return {
    tasks,
    projects,
    notifications,
    unreadCount,
    loading,
    loaded,
    error,
    loadWorkspace,
    addProject,
    deleteProject,
    addTask,
    updateTask,
    updateTaskStatus,
    moveTask,
    deleteTask,
    markRead,
    markAllRead,
    reset,
  }
})
