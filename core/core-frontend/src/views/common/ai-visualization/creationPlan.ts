import { authoringNativeType } from '@/views/visualization/ai/nativeCanvas'
import type {
  AuthoringChart,
  AuthoringField,
  AuthoringChartType,
  AuthoringDataset,
  AuthoringPlan,
  AuthoringQuery
} from '@/api/visualization/authoringTypes'

export type CreationItem = AuthoringChart | AuthoringQuery
export const chartTypes: AuthoringChartType[] = ['indicator', 'bar', 'line', 'pie', 'table', 'dual']
export const isChart = (item: CreationItem): item is AuthoringChart => 'metrics' in item
export const itemsOf = (plan: AuthoringPlan): CreationItem[] => [...plan.queries, ...plan.charts]
export const itemType = (item: CreationItem) => (isChart(item) ? item.type : 'filter')

export function fitsType(chart: AuthoringChart, type: AuthoringChartType = chart.type) {
  try {
    authoringNativeType({ ...chart, type })
    return true
  } catch {
    return false
  }
}
export function aggregationsFor(field?: AuthoringField) {
  if (!field) return []
  if (field.agg) return ['none']
  if (field.id === '-1') return ['count']
  return field.deType === 2 || field.deType === 3
    ? ['sum', 'avg', 'min', 'max', 'count', 'count_distinct']
    : ['count_distinct', 'count']
}

export function issue(
  item: CreationItem,
  catalog: AuthoringDataset[],
  charts: AuthoringChart[]
): string {
  const dataset = catalog.find(d => d.id === item.datasetId)
  if (!dataset) return 'dataset_required'
  const fields = new Set(dataset.fields.map(f => f.id))
  if (isChart(item)) {
    if (
      item.questions?.length ||
      !item.title.trim() ||
      !fitsType(item) ||
      !item.dimensions.every(d => fields.has(d.fieldId)) ||
      !item.metrics.every(m =>
        aggregationsFor(dataset.fields.find(f => f.id === m.fieldId)).includes(m.aggregation)
      ) ||
      item.filters?.some(f => !fields.has(f.fieldId))
    )
      return 'invalid_chart'
  } else if (
    !item.title.trim() ||
    !fields.has(item.fieldId) ||
    (item.control === 'date-range' &&
      dataset.fields.find(f => f.id === item.fieldId)?.deType !== 1) ||
    !item.targets.length ||
    item.targets.some(key => !charts.some(c => c.key === key && c.datasetId === item.datasetId)) ||
    (item.control === 'date-range' &&
      item.defaults.length !== 0 &&
      (item.defaults.length !== 2 || item.defaults[0] > item.defaults[1]))
  )
    return 'invalid_query'
  return ''
}

export function retainedPlan(
  plan: AuthoringPlan,
  included: Set<string>,
  order: string[]
): AuthoringPlan {
  const items = new Map(itemsOf(plan).map(item => [item.key, item]))
  const kept = order
    .filter(key => included.has(key))
    .map(key => items.get(key))
    .filter((item): item is CreationItem => !!item)
  const charts = kept.filter(isChart)
  const keys = new Set(charts.map(chart => chart.key))
  return {
    ...plan,
    charts,
    queries: kept
      .filter((item): item is AuthoringQuery => !isChart(item))
      .map(query => ({
        ...query,
        targets: query.targets.filter(key => keys.has(key))
      }))
  }
}
