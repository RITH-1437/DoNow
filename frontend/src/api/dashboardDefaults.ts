import type { KpiDelta, SparklineSet, ThroughputPoint, TimeRange } from '@/types/domain'

/**
 * No demo records are seeded. These empty defaults keep the dashboard
 * renderable until the live project, task and notification APIs are connected.
 */
function emptySparklineSet(): SparklineSet {
  return { total: [], completed: [], inProgress: [], rate: [] }
}

function emptyDelta(): KpiDelta {
  return { total: 0, completed: 0, inProgress: 0, rate: 0 }
}

export const throughputByRange: Record<TimeRange, ThroughputPoint[]> = {
  '7d': [],
  '30d': [],
  all: [],
}

export const sparklinesByRange: Record<TimeRange, SparklineSet> = {
  '7d': emptySparklineSet(),
  '30d': emptySparklineSet(),
  all: emptySparklineSet(),
}

export const deltasByRange: Record<TimeRange, KpiDelta> = {
  '7d': emptyDelta(),
  '30d': emptyDelta(),
  all: emptyDelta(),
}

export const timeRangeOptions = [
  { value: '7d' as TimeRange, label: '7 days' },
  { value: '30d' as TimeRange, label: '30 days' },
  { value: 'all' as TimeRange, label: 'All time' },
]
