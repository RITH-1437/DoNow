<script setup lang="ts">
import { computed } from 'vue'
import type { EChartsOption } from 'echarts'

import EChartBox from '@/components/charts/EChartBox.vue'
import type { TaskPriority } from '@/types/domain'

const props = defineProps<{
  LOW: number
  MEDIUM: number
  HIGH: number
  URGENT: number
}>()

const colors: Record<TaskPriority, string> = {
  LOW: '#94A3B8',
  MEDIUM: '#84CC16',
  HIGH: '#D97706',
  URGENT: '#E11D48',
}

const labels: Record<TaskPriority, string> = {
  LOW: 'Low',
  MEDIUM: 'Medium',
  HIGH: 'High',
  URGENT: 'Urgent',
}

const option = computed<EChartsOption>(() => ({
  animationDuration: 650,
  animationEasing: 'cubicOut',
  grid: { left: 4, right: 4, top: 20, bottom: 0, containLabel: true },
  tooltip: {
    trigger: 'axis',
    axisPointer: { type: 'shadow', shadowStyle: { color: 'rgba(132, 204, 22, 0.08)' } },
    backgroundColor: '#0F172A',
    borderWidth: 0,
    textStyle: { color: '#F8FAFC', fontSize: 12 },
  },
  xAxis: {
    type: 'category',
    data: (Object.keys(labels) as TaskPriority[]).map((priority) => labels[priority]),
    axisLine: { show: false },
    axisTick: { show: false },
    axisLabel: { color: '#64748B', fontSize: 11, margin: 10 },
  },
  yAxis: {
    type: 'value',
    minInterval: 1,
    splitLine: { lineStyle: { type: 'dashed', color: 'rgba(100, 116, 139, 0.18)' } },
    axisLabel: { color: '#64748B', fontSize: 11 },
  },
  series: [
    {
      type: 'bar',
      data: (Object.keys(labels) as TaskPriority[]).map((priority) => ({
        value: props[priority],
        itemStyle: { color: colors[priority], borderRadius: [7, 7, 0, 0] },
      })),
      barMaxWidth: 42,
      label: {
        show: true,
        position: 'top',
        color: '#64748B',
        fontSize: 11,
        fontWeight: 700,
      },
      emphasis: { itemStyle: { opacity: 0.85 } },
    },
  ],
}))
</script>

<template>
  <EChartBox :option="option" height="220px" aria-label="Tasks by priority bar chart" />
</template>
