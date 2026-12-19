<script setup lang="ts">
import { computed, type Component } from 'vue'
import { ArrowDownRight, ArrowUpRight } from '@lucide/vue'

import SparklineChart from '@/components/charts/SparklineChart.vue'
import ProgressBar from '@/components/ui/ProgressBar.vue'
import { useCountUp } from '@/composables/useCountUp'

type Tone = 'lime' | 'teal' | 'amber' | 'slate'

const props = withDefaults(
  defineProps<{
    label: string
    value: number
    icon: Component
    delta?: number
    deltaLabel?: string
    sparkline?: number[]
    suffix?: string
    decimals?: number
    progress?: number
    tone?: Tone
  }>(),
  {
    delta: 0,
    deltaLabel: 'vs previous period',
    sparkline: () => [],
    suffix: '',
    decimals: 0,
    progress: undefined,
    tone: 'lime',
  },
)

const toneColors: Record<Tone, string> = {
  lime: '#84CC16',
  teal: '#0D9488',
  amber: '#D97706',
  slate: '#64748B',
}

const animated = useCountUp(
  computed(() => props.value),
  { decimals: props.decimals, duration: 720 },
)

const display = computed(() =>
  animated.value.toLocaleString('en-US', {
    minimumFractionDigits: props.decimals,
    maximumFractionDigits: props.decimals,
  }),
)
const positive = computed(() => props.delta >= 0)
const sparkColor = computed(() => toneColors[props.tone])
</script>

<template>
  <article class="stat-card card hover-lift">
    <div class="stat-top">
      <span class="stat-icon" :class="`tone-${tone}`">
        <component :is="icon" :size="19" />
      </span>
      <span v-if="delta !== 0" class="stat-delta" :class="positive ? 'is-up' : 'is-down'">
        <component :is="positive ? ArrowUpRight : ArrowDownRight" :size="13" />
        {{ positive ? '+' : '' }}{{ delta.toFixed(1) }}%
      </span>
    </div>

    <p class="stat-label">{{ label }}</p>
    <p class="stat-value tabular">
      {{ display }}<span v-if="suffix" class="stat-suffix">{{ suffix }}</span>
    </p>

    <p v-if="delta !== 0" class="stat-foot muted">
      <span class="tabular">{{ positive ? 'Up' : 'Down' }} {{ Math.abs(delta).toFixed(1) }}%</span>
      {{ deltaLabel }}
    </p>

    <div v-if="sparkline.length" class="stat-spark">
      <SparklineChart :data="sparkline" :color="sparkColor" />
    </div>

    <ProgressBar v-if="progress !== undefined" :value="progress" class="stat-progress" />
  </article>
</template>

<style scoped>
.stat-card {
  position: relative;
  display: flex;
  flex-direction: column;
  min-height: 150px;
  padding: 18px;
  overflow: hidden;
  background: var(--surface);
}

.stat-card::after {
  content: '';
  position: absolute;
  inset: auto -30px -50px auto;
  width: 130px;
  height: 130px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(132, 204, 22, 0.12), transparent 68%);
  pointer-events: none;
}

.stat-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.stat-icon {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: 12px;
}

.tone-lime {
  background: var(--lime-tint);
  color: var(--lime-deep);
}

.tone-teal {
  background: color-mix(in srgb, #0d9488 12%, transparent);
  color: #0f766e;
}

.tone-amber {
  background: color-mix(in srgb, #d97706 12%, transparent);
  color: #b45309;
}

.tone-slate {
  background: var(--surface-muted);
  color: var(--muted);
}

[data-theme='dark'] .tone-teal {
  color: #5eead4;
}

[data-theme='dark'] .tone-amber {
  color: #fbbf24;
}

.stat-delta {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 3px 8px;
  border-radius: 999px;
  font-size: 0.7rem;
  font-weight: 800;
  font-variant-numeric: tabular-nums;
}

.stat-delta.is-up {
  background: var(--success-soft);
  color: var(--success);
}

.stat-delta.is-down {
  background: var(--danger-soft);
  color: var(--danger);
}

.stat-label {
  margin: 16px 0 2px;
  color: var(--muted);
  font-size: 0.8rem;
  font-weight: 600;
}

.stat-value {
  margin: 0;
  color: var(--ink);
  font-size: clamp(1.8rem, 2.4vw, 2.2rem);
  font-weight: 800;
  letter-spacing: -0.04em;
  line-height: 1.1;
}

.stat-suffix {
  margin-left: 2px;
  color: var(--muted);
  font-size: 0.55em;
  font-weight: 700;
}

.stat-foot {
  margin: 3px 0 0;
  font-size: 0.7rem;
}

.stat-foot .tabular {
  margin-right: 4px;
  color: var(--lime-mid);
  font-weight: 700;
}

.stat-spark {
  margin-top: auto;
  padding-top: 12px;
  opacity: 0.95;
}

.stat-progress {
  margin-top: 12px;
}

@media (prefers-reduced-motion: reduce) {
  .stat-card {
    min-height: 168px;
  }
}
</style>
