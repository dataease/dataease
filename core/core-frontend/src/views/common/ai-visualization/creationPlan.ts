import type { AuthoringChartType, AuthoringField } from '@/api/visualization/authoringTypes'

export const chartTypes: AuthoringChartType[] = [
  'indicator',
  'bar',
  'line',
  'pie',
  'funnel',
  'table',
  'detail',
  'dual'
]

export function aggregationsFor(field?: AuthoringField) {
  if (!field) return []
  if (field.agg) return ['none']
  if (field.id === '-1') return ['count']
  return field.deType === 2 || field.deType === 3
    ? ['sum', 'avg', 'min', 'max', 'count', 'count_distinct']
    : ['count_distinct', 'count']
}
