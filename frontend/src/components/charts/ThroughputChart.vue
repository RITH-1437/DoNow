<script setup lang="ts">
import { computed } from 'vue'
import type { EChartsOption } from 'echarts'

import EChartBox from '@/components/charts/EChartBox.vue'
import type { ThroughputPoint } from '@/types/domain'

const props = defineProps<{ data: ThroughputPoint[] }>()

const option = computed<EChartsOption>(() => ({
  animationDuration: 650,
  animationEasing: 'cubicOut',
  animationDurationUpdate: 450,
  grid: { left: 8, right: 30, top: 40, bottom: 6, containLabel: true },
  legend: {
    top: 0,
    right: 0,
    itemWidth: 10,
    itemHeight: 10,
    icon: 'roundRect',
    itemGap: 18,
    textStyle: { color: '#64748B', fontSize: 11, fontWeight: 600 },
    data: ['Completed', 'Created'],
  },
  tooltip: {
    trigger: 'axis',
    backgroundColor: '#0F172A',
    borderWidth: 0,
    padding: [10, 12],
    textStyle: { color: '#F8FAFC', fontSize: 12 },
    axisPointer: {
      type: 'line',
      lineStyle: { color: 'rgba(132, 204, 22, 0.35)', width: 1 },
    },
  },
  xAxis: {
    type: 'category',
    boundaryGap: false,
    data: props.data.map((point) => point.label),
    axisLine: { show: false },
    axisTick: { show: false },
    axisLabel: { color: '#64748B', fontSize: 11, margin: 12 },
  },
  yAxis: {
    type: 'value',
    splitLine: {
      lineStyle: { type: 'dashed', color: 'rgba(100, 116, 139, 0.2)' },
    },
    axisLabel: { color: '#64748B', fontSize: 11 },
  },
  series: [
    {
      name: 'Completed',
      type: 'line',
      data: props.data.map((point) => point.completed),
      smooth: 0.4,
      showSymbol: false,
      symbol: 'circle',
      symbolSize: 7,
      lineStyle: { width: 3, color: '#84CC16' },
      itemStyle: { color: '#84CC16', borderColor: '#F7F8F5', borderWidth: 2 },
      emphasis: { focus: 'series', scale: 1.4 },
      areaStyle: {
        color: {
          type: 'linear',
          x: 0,
          y: 0,
          x2: 0,
          y2: 1,
          colorStops: [
            { offset: 0, color: 'rgba(132, 204, 22, 0.34)' },
            { offset: 1, color: 'rgba(132, 204, 22, 0)' },
          ],
        },
      },
    },
    {
      name: 'Created',
      type: 'line',
      data: props.data.map((point) => point.created),
      smooth: 0.4,
      showSymbol: false,
      lineStyle: { width: 2, type: 'dashed', color: '#94A3B8' },
      itemStyle: { color: '#94A3B8' },
      emphasis: { focus: 'series' },
    },
  ],
}))
</script>

<template>
  <EChartBox :option="option" height="300px" aria-label="Task throughput and completion chart" />
</template>
