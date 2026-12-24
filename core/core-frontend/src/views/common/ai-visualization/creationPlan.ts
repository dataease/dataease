import { authoringNativeType } from '@/views/visualization/ai/nativeCanvas'
import type {
  AuthoringChart,
  AuthoringField,
  AuthoringControl,
  AuthoringChartType,
  AuthoringDataset,
  AuthoringPlan,
  AuthoringQuery
} from '@/api/visualization/authoringTypes'

export type CreationItem = AuthoringChart | AuthoringQuery
export const chartTypes: AuthoringChartType[] = [
  'indicator',
  'bar',
  'line',
  'pie',
  'table',
  'detail',
  'dual'
]
export const isChart = (item: CreationItem): item is AuthoringChart => 'metrics' in item
export function itemsOf(plan: AuthoringPlan): CreationItem[] {
  const queryRow = plan.queries[0]?.row
  if (!queryRow) return [...plan.queries, ...plan.charts]
  const after = plan.charts.findIndex(chart => (chart.slot?.row ?? 1) > queryRow)
  const index = after === -1 ? plan.charts.length : after
  return [...plan.charts.slice(0, index), ...plan.queries, ...plan.charts.slice(index)]
}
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

export function queryControls(field?: AuthoringField): AuthoringControl[] {
  if (!field || field.id === '-1' || field.agg) return []
  switch (field.deType) {
    case 0:
    case 5:
      return ['single', 'multiple', 'text']
    case 1:
      return ['date-range']
    case 2:
    case 3:
      return ['single', 'multiple']
    default:
      return []
  }
}

export function queryInputDate(value = '') {
  if (/^\d{13}$/.test(value)) return new Date(Number(value)).toISOString().slice(0, 10)
  const iso = /^\d{4}$/.test(value)
    ? value + '-01-01'
    : /^\d{4}-\d{2}$/.test(value)
    ? value + '-01'
    : value
  if (!/^\d{4}-\d{2}-\d{2}$/.test(iso)) return ''
  const time = Date.parse(iso)
  return Number.isFinite(time) && new Date(time).toISOString().slice(0, 10) === iso ? iso : ''
}

export function validQueryDates(values: string[]) {
  if (!values.length) return true
  const start = queryInputDate(values[0])
  const end = queryInputDate(values[1])
  return values.length === 2 && !!start && !!end && start <= end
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
    !queryControls(dataset.fields.find(f => f.id === item.fieldId)).includes(item.control) ||
    !item.targets.length ||
    item.targets.some(key => !charts.some(c => c.key === key && c.datasetId === item.datasetId)) ||
    (item.control === 'date-range' && !validQueryDates(item.defaults))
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
  // A manual reorder moves a chart into its destination slot. Unchecking an item
  // removes its slot and leaves the other rows available to expand naturally.
  const original = plan.charts.filter(chart => included.has(chart.key))
  const ordered = kept.filter(isChart)
  const charts = ordered.map((chart, index) => {
    const destination = original[index]?.slot
    if (!destination) return { ...chart, slot: undefined }
    const { row, weight, focus } = destination
    const layer = chart.slot?.overlay
    // Keep layers bound by key across same-row reorders. Never transfer them to a different chart.
    const host = layer ? ordered.findIndex(c => c.key === layer.host) : -1
    const keepLayer =
      chart.type === 'indicator' &&
      host >= 0 &&
      ordered[host].type !== 'indicator' &&
      original[host].slot?.row === row
    return { ...chart, slot: { row, weight, focus, ...(keepLayer && { overlay: layer }) } }
  })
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
