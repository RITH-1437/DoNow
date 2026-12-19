<script setup lang="ts">
import { computed, ref } from 'vue'
import type { EChartsOption } from 'echarts'

import EChartBox from '@/components/charts/EChartBox.vue'

const props = defineProps<{
  todo: number
  inProgress: number
  done: number
}>()

const hidden = ref<Set<string>>(new Set())

const segments = computed(() => [
  { key: 'DONE', label: 'Done', value: props.done, color: '#65A30D' },
  { key: 'IN_PROGRESS', label: 'In progress', value: props.inProgress, color: '#0D9488' },
  { key: 'TODO', label: 'To do', value: props.todo, color: '#64748B' },
])

const total = computed(() => props.todo + props.inProgress + props.done)
const rate = computed(() =>
  total.value === 0 ? 0 : Math.round((props.done / total.value) * 100),
)

const visibleSegments = computed(() =>
  segments.value.filter((segment) => !hidden.value.has(segment.key)),
)

const option = computed<EChartsOption>(() => ({
  animationDuration: 650,
  animationEasing: 'cubicOut',
  animationDurationUpdate: 420,
  title: {
    text: `${rate.value}%`,
    subtext: 'complete',
    left: 'center',
    top: '35%',
    textStyle: {
      color: '#84CC16',
      fontSize: 30,
      fontWeight: 800,
      fontFamily: 'Plus Jakarta Sans, Inter, sans-serif',
    },
    subtextStyle: { color: '#64748B', fontSize: 11, fontWeight: 600 },
  },
  tooltip: {
    trigger: 'item',
    backgroundColor: '#0F172A',
    borderWidth: 0,
    textStyle: { color: '#F8FAFC', fontSize: 12 },
    formatter: '{b}: {c} tasks ({d}%)',
  },
  series: [
    {
      type: 'pie',
      radius: ['60%', '82%'],
      center: ['50%', '48%'],
      avoidLabelOverlap: true,
      itemStyle: {
        borderRadius: 8,
        borderColor: 'rgba(148, 163, 184, 0.14)',
        borderWidth: 2,
      },
      label: { show: false },
      labelLine: { show: false },
      emphasis: { scale: true, scaleSize: 5 },
      data: visibleSegments.value.map((segment) => ({
        name: segment.label,
        value: segment.value,
        itemStyle: { color: segment.color },
      })),
    },
  ],
}))

function toggle(key: string): void {
  const next = new Set(hidden.value)
  if (next.has(key)) {
    next.delete(key)
  } else {
    next.add(key)
  }
  hidden.value = next
}
</script>

<template>
  <div class="donut">
    <EChartBox :option="option" height="210px" aria-label="Task state distribution donut chart" />
    <div class="donut-legend">
      <button
        v-for="segment in segments"
        :key="segment.key"
        type="button"
        class="legend-pill"
        :class="{ 'is-hidden': hidden.has(segment.key) }"
        :aria-pressed="!hidden.has(segment.key)"
        @click="toggle(segment.key)"
      >
        <span class="legend-dot" :style="{ background: segment.color }"></span>
        {{ segment.label }}
        <span class="legend-count tabular">{{ segment.value }}</span>
      </button>
    </div>
  </div>
</template>

<style scoped>
.donut {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.donut-legend {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 7px;
}

.legend-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 10px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: var(--surface);
  color: var(--ink-soft);
  font-size: 0.7rem;
  font-weight: 650;
  cursor: pointer;
  transition: opacity 0.16s ease, border-color 0.16s ease, background 0.16s ease;
}

.legend-pill:hover {
  border-color: var(--lime);
  background: var(--lime-tint-soft);
}

.legend-pill.is-hidden {
  opacity: 0.42;
}

.legend-dot {
  width: 8px;
  height: 8px;
  border-radius: 3px;
}

.legend-count {
  color: var(--muted);
  font-weight: 800;
}
</style>
