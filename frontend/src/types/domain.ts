export type TaskStatus = 'TODO' | 'IN_PROGRESS' | 'DONE'
export type TaskPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT'
export type NotificationType =
  | 'TASK_ASSIGNED'
  | 'TASK_UPDATED'
  | 'TASK_DUE_SOON'
  | 'PROJECT_MEMBER_ADDED'

export interface Person {
  id: string
  name: string
  initials: string
  color: string
}

export interface PreviewProject {
  id: string
  name: string
  description: string
  color: string
  progress: number
  taskCount: number
  members: Person[]
  updatedAt: string
}

export interface PreviewTask {
  id: string
  title: string
  description?: string
  projectId: string
  projectName: string
  status: TaskStatus
  priority: TaskPriority
  assignee: Person
  createdBy: Person
  dueDate: string
  createdAt: string
  updatedAt: string
  completedAt: string | null
}

export interface PreviewNotification {
  id: string
  type: NotificationType
  title: string
  message: string
  actor?: Person
  read: boolean
  createdAt: string
}

export interface ThroughputPoint {
  label: string
  created: number
  completed: number
}

export type TimeRange = '7d' | '30d' | 'all'

export interface SparklineSet {
  total: number[]
  completed: number[]
  inProgress: number[]
  rate: number[]
}

export interface KpiDelta {
  total: number
  completed: number
  inProgress: number
  rate: number
}

export interface NewProjectInput {
  name: string
  description?: string
  color?: string
}

export interface NewTaskInput {
  title: string
  projectId?: string
  priority: TaskPriority
  status: TaskStatus
  dueDate?: string
  assigneeId?: string
  assignee?: Person
  description?: string
}
