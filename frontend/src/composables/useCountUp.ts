import { onBeforeUnmount, watch, type Ref, ref, onMounted } from 'vue'

/**
 * Animated count-up for KPI values. Respects prefers-reduced-motion and
 * only updates a numeric ref (React-style state), never the layout.
 */
export function useCountUp(
  source: Ref<number>,
  options: { duration?: number; decimals?: number } = {},
) {
  const duration = options.duration ?? 700
  const decimals = options.decimals ?? 0
  let frame: number | null = null

  const reducedMotion =
    typeof window !== 'undefined' &&
    typeof window.matchMedia === 'function' &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches

  const display = ref(reducedMotion ? source.value : 0)

  function cancel(): void {
    if (frame !== null) {
      cancelAnimationFrame(frame)
      frame = null
    }
  }

  function animateTo(target: number): void {
    cancel()
    if (reducedMotion) {
      display.value = target
      return
    }
    const start = display.value
    const delta = target - start
    if (delta === 0) {
      return
    }
    const startedAt = performance.now()
    const step = (now: number): void => {
      const progress = Math.min((now - startedAt) / duration, 1)
      const eased = 1 - Math.pow(1 - progress, 3)
      display.value = Number((start + delta * eased).toFixed(decimals))
      if (progress < 1) {
        frame = requestAnimationFrame(step)
      } else {
        display.value = target
        frame = null
      }
    }
    frame = requestAnimationFrame(step)
  }

  watch(source, (value) => animateTo(value), { immediate: false })

  onMounted(() => animateTo(source.value))

  onBeforeUnmount(cancel)

  return display
}
