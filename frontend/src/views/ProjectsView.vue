<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { FolderKanban, Plus, Search, Trash2 } from '@lucide/vue'

import AvatarBadge from '@/components/AvatarBadge.vue'
import ErrorBanner from '@/components/ErrorBanner.vue'
import ProjectFormDrawer from '@/components/projects/ProjectFormDrawer.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import ProgressBar from '@/components/ui/ProgressBar.vue'
import { usePreviewStore } from '@/stores/preview'
import { formatTimeAgo } from '@/utils/format'

const preview = usePreviewStore()

const search = ref('')
const filter = ref<'all' | 'active' | 'completed'>('all')
const createOpen = ref(false)
const deletingId = ref<string | null>(null)

onMounted(() => {
  preview.loadWorkspace().catch(() => undefined)
})

async function handleDelete(event: Event, projectId: string): Promise<void> {
  event.preventDefault()
  event.stopPropagation()
  if (deletingId.value) return
  deletingId.value = projectId
  try {
    await preview.deleteProject(projectId)
  } finally {
    deletingId.value = null
  }
}

const filters = [
  { value: 'all', label: 'All' },
  { value: 'active', label: 'Active' },
  { value: 'completed', label: 'Completed' },
] as const

const projects = computed(() => {
  const term = search.value.trim().toLowerCase()
  return preview.projects.filter((project) => {
    if (filter.value === 'active' && project.progress >= 100) {
      return false
    }
    if (filter.value === 'completed' && project.progress < 100) {
      return false
    }
    if (
      term &&
      !project.name.toLowerCase().includes(term) &&
      !project.description.toLowerCase().includes(term)
    ) {
      return false
    }
    return true
  })
})
</script>

<template>
  <div class="page projects-page">
    <header class="page-head">
      <div>
        <div class="eyebrow-row">
          <span class="eyebrow">Workspace</span>
        </div>
        <h1 class="page-title">Projects</h1>
        <p class="page-subtitle">Organize your personal projects and track progress in one place.</p>
      </div>
      <button class="btn btn-primary" type="button" @click="createOpen = true">
        <Plus :size="17" />
        New project
      </button>
    </header>

    <ErrorBanner :message="preview.error" />

    <section v-if="preview.projects.length" class="projects-toolbar">
      <div class="filter-chips">
        <button
          v-for="option in filters"
          :key="option.value"
          type="button"
          class="chip"
          :class="{ 'is-active': filter === option.value }"
          @click="filter = option.value"
        >
          {{ option.label }}
        </button>
      </div>

      <label class="search-inline">
        <Search :size="15" />
        <input
          v-model="search"
          type="search"
          placeholder="Search projects…"
          aria-label="Search projects"
        />
      </label>
    </section>

    <section v-if="projects.length" class="project-grid">
      <RouterLink
        v-for="(project, index) in projects"
        :key="project.id"
        :to="{ name: 'tasks', query: { project: project.id } }"
        class="project-card card hover-lift stagger-item"
        :style="{ animationDelay: `${index * 50}ms` }"
      >
        <span class="project-accent" :style="{ background: project.color }"></span>

        <div class="project-top">
          <span class="project-icon" :style="{ background: `${project.color}1f`, color: project.color }">
            <FolderKanban :size="18" />
          </span>
          <div class="project-top-right">
            <span class="project-meta">Updated {{ formatTimeAgo(project.updatedAt) }}</span>
            <button
              class="project-delete-btn"
              type="button"
              aria-label="Delete project"
              title="Delete project"
              :disabled="deletingId === project.id"
              @click="handleDelete($event, project.id)"
            >
              <Trash2 :size="15" />
            </button>
          </div>
        </div>

        <h2>{{ project.name }}</h2>
        <p class="project-description">{{ project.description }}</p>

        <div class="project-progress">
          <div class="progress-head">
            <span>{{ project.progress }}% complete</span>
            <span class="tabular">{{ project.taskCount }} tasks</span>
          </div>
          <ProgressBar :value="project.progress" :height="6" />
        </div>

        <footer class="project-foot">
          <div class="member-stack" :aria-label="`${project.members.length} members`">
            <AvatarBadge
              v-for="member in project.members"
              :key="member.id"
              :name="member.name"
              :color="member.color"
              size="sm"
              class="member"
            />
          </div>
          <span class="project-open">Open board</span>
        </footer>
      </RouterLink>
    </section>

    <EmptyState
      v-else
      :icon="FolderKanban"
      :title="preview.projects.length ? 'No projects match' : 'No projects yet'"
      :description="
        preview.projects.length
          ? 'Try a different search term or filter.'
          : 'Create your first project to organize related tasks.'
      "
    >
      <button
        v-if="!preview.projects.length"
        class="btn btn-primary"
        type="button"
        @click="createOpen = true"
      >
        <Plus :size="16" />
        Create project
      </button>
    </EmptyState>

    <ProjectFormDrawer :open="createOpen" @close="createOpen = false" />
  </div>
</template>

<style scoped>
.eyebrow-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.project-top-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.project-delete-btn {
  display: inline-grid;
  place-items: center;
  width: 28px;
  height: 28px;
  padding: 0;
  border: 1px solid transparent;
  border-radius: 8px;
  background: transparent;
  color: var(--muted);
  cursor: pointer;
  transition: background 0.16s ease, color 0.16s ease, border-color 0.16s ease;
}

.project-delete-btn:hover {
  border-color: color-mix(in srgb, var(--danger) 30%, transparent);
  background: var(--danger-soft);
  color: var(--danger);
}

.projects-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 18px;
}

.filter-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.search-inline {
  display: flex;
  align-items: center;
  gap: 7px;
  width: min(280px, 100%);
  height: 38px;
  padding: 0 11px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: var(--surface);
  color: var(--muted);
}

.search-inline:focus-within {
  border-color: var(--lime);
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--lime) 18%, transparent);
}

.search-inline input {
  width: 100%;
  border: 0;
  outline: 0;
  background: transparent;
  color: var(--ink);
  font-size: 0.82rem;
}

.project-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(280px, 100%), 1fr));
  gap: 16px;
}

.project-card {
  position: relative;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding: 20px;
  color: inherit;
  text-decoration: none;
}

.project-accent {
  position: absolute;
  inset: 0 0 auto;
  height: 4px;
}

.project-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 14px;
}

.project-icon {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  border-radius: 11px;
}

.project-meta {
  color: var(--muted);
  font-size: 0.68rem;
}

.project-card h2 {
  margin: 0 0 5px;
  font-size: 1rem;
  font-weight: 750;
}

.project-description {
  display: -webkit-box;
  overflow: hidden;
  margin: 0 0 18px;
  color: var(--muted);
  font-size: 0.8rem;
  line-height: 1.55;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.project-progress {
  margin-top: auto;
}

.progress-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 7px;
  color: var(--muted);
  font-size: 0.7rem;
  font-weight: 600;
}

.progress-head .tabular {
  color: var(--ink-soft);
}

.project-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px solid var(--line);
}

.member-stack {
  display: flex;
  align-items: center;
  padding-left: 2px;
}

.member-stack .member {
  margin-left: -8px;
  box-shadow: 0 0 0 2px var(--surface);
}

.member-stack .member:first-child {
  margin-left: 0;
}

.project-open {
  color: var(--lime-mid);
  font-size: 0.72rem;
  font-weight: 700;
}

@media (max-width: 560px) {
  .page-head .btn {
    width: 100%;
  }

  .projects-toolbar {
    flex-direction: column;
    align-items: stretch;
  }

  .search-inline {
    width: 100%;
  }
}
</style>
