<script setup lang="ts">
import { computed } from 'vue'
import type { EChartsOption } from 'echarts'

import EChartBox from '@/components/charts/EChartBox.vue'

const props = withDefaults(
  defineProps<{
    data: number[]
    color?: string
  }>(),
  { color: '#84CC16' },
)

const option = computed<EChartsOption>(() => ({
  animationDuration: 600,
  animationEasing: 'cubicOut',
  grid: { left: 0, right: 0, top: 3, bottom: 0 },
  xAxis: {
    type: 'category',
    show: false,
    boundaryGap: false,
    data: props.data.map((_, index) => index),
  },
  yAxis: {
    type: 'value',
    show: false,
    min: 'dataMin',
    max: 'dataMax',
  },
  series: [
    {
      type: 'line',
      data: props.data,
      smooth: 0.45,
      showSymbol: false,
      lineStyle: { width: 2, color: props.color },
      areaStyle: {
        color: {
          type: 'linear',
          x: 0,
          y: 0,
          x2: 0,
          y2: 1,
          colorStops: [
            { offset: 0, color: `${props.color}59` },
            { offset: 1, color: `${props.color}00` },
          ],
        },
      },
    },
  ],
}))
</script>

<template>
  <EChartBox :option="option" height="46px" aria-label="Trend sparkline" />
</template>
