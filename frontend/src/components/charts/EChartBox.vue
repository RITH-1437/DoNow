<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts/core'
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import {
  GridComponent,
  LegendComponent,
  TitleComponent,
  TooltipComponent,
} from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import type { EChartsOption } from 'echarts'

echarts.use([
  LineChart,
  BarChart,
  PieChart,
  GridComponent,
  LegendComponent,
  TitleComponent,
  TooltipComponent,
  CanvasRenderer,
])

const props = withDefaults(
  defineProps<{
    option: EChartsOption
    height?: string
    ariaLabel?: string
  }>(),
  { height: '300px', ariaLabel: 'Chart' },
)

const container = ref<HTMLDivElement | null>(null)
let chart: ReturnType<typeof echarts.init> | null = null
let observer: ResizeObserver | null = null
let resizeFrame: number | null = null

onMounted(() => {
  if (!container.value) {
    return
  }
  chart = echarts.init(container.value, undefined, { renderer: 'canvas' })
  chart.setOption(props.option)

  observer = new ResizeObserver(() => {
    if (resizeFrame !== null) {
      cancelAnimationFrame(resizeFrame)
    }
    resizeFrame = requestAnimationFrame(() => {
      chart?.resize({ animation: { duration: 180 } })
    })
  })
  observer.observe(container.value)
})

watch(
  () => props.option,
  (option) => {
    chart?.setOption(option, { notMerge: false, lazyUpdate: true })
  },
  { deep: true },
)

onBeforeUnmount(() => {
  if (resizeFrame !== null) {
    cancelAnimationFrame(resizeFrame)
  }
  observer?.disconnect()
  chart?.dispose()
  chart = null
})
</script>

<template>
  <div
    ref="container"
    class="chart-box"
    :style="{ height }"
    role="img"
    :aria-label="ariaLabel"
  ></div>
</template>

<style scoped>
.chart-box {
  width: 100%;
  min-height: 60px;
}
</style>
