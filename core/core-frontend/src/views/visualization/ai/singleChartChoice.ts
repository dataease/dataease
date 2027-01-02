import { aggregationsFor } from '@/views/common/ai-visualization/creationPlan'
import chartViewManager from '@/views/chart/components/js/panel'
import { getChartAxisErrors } from '@/views/chart/components/js/panel/common/axis'
import { authoringAxisNames } from '@/api/visualization/authoringTypes'
import type {
  AuthoringChart,
  AuthoringChartType,
  AuthoringDataset,
  AuthoringDimension,
  AuthoringMetric,
  AuthoringPlan,
  NativeInsertionBindings,
  NativeInsertionEntry
} from '@/api/visualization/authoringTypes'
import { authoringNativeType } from './nativeCanvas'
import { authoringUnit } from './authoringChartOptions'

export interface SingleChartChoice {
  type: string
  datasetId: string
  dimensions: AuthoringDimension[]
  metrics: AuthoringMetric[]
}

const basicTypes = new Map<string, AuthoringChartType>([
  ['bar', 'bar'],
  ['bar-group', 'bar'],
  ['line', 'line'],
  ['pie', 'pie'],
  ['funnel', 'funnel'],
  ['indicator', 'indicator'],
  ['table-normal', 'table'],
  ['table-info', 'detail'],
  ['chart-mix-group', 'dual'],
  ['chart-mix-dual-line', 'dual']
])
const grouped = new Set(['line', 'bar-group', 'chart-mix-group', 'chart-mix-dual-line'])
const mixed = new Set(['chart-mix-group', 'chart-mix-dual-line'])

function proposalBindings(
  plan?: AuthoringPlan,
  view?: ChartObj
): { type: string; binding: NativeInsertionBindings } | undefined {
  if (view?.type && view.tableId) {
    const axes = Object.fromEntries(
      authoringAxisNames.flatMap(axis => {
        const fields: Axis[] = view[axis] || []
        return fields.length ? [['/' + axis, fields.map(field => String(field.id))]] : []
      })
    )
    return { type: view.type, binding: { datasetId: String(view.tableId), axes } }
  }
  const action = plan?.changes?.length === 1 ? plan.changes[0] : undefined
  if (action?.op !== 'addComponent' || action.values['/component'] !== 'UserView') return
  const type = action.values['/innerType']
  const binding = action.values['/bindings']
  if (type && binding) return { type, binding }
}

export function singleChartChoice(
  plan: AuthoringPlan,
  view?: ChartObj,
  editing = false
): SingleChartChoice | undefined {
  if (plan.questions?.length || plan.queries?.length || plan.contextReads?.length || plan.route)
    return
  if (plan.charts?.length === 1 && !plan.changes) {
    const chart = plan.charts[0]
    if (chart.questions?.length) return
    return {
      type: authoringNativeType(chart),
      datasetId: chart.datasetId,
      dimensions: chart.dimensions.map(d => ({ ...d })),
      metrics: chart.metrics.map(m => ({ ...m }))
    }
  }
  const descriptor = proposalBindings(plan, editing ? view : undefined)
  const binding = descriptor?.binding
  const type = descriptor?.type
  if (!binding?.axes || !type) return
  const dims = [
    ...(binding.axes['/xAxis'] || []),
    ...(grouped.has(type) ? binding.axes['/xAxisExt'] || [] : [])
  ]
  const metrics = [
    ...(binding.axes['/yAxis'] || []),
    ...(mixed.has(type) ? binding.axes['/yAxisExt'] || [] : [])
  ]
  if (type === 'table-info' ? !dims.length || metrics.length : !metrics.length) return
  const viewDims = [...(view?.xAxis || []), ...(view?.xAxisExt || [])]
  const viewMetrics = [...(view?.yAxis || []), ...(view?.yAxisExt || [])]
  const resolvedMetrics: AuthoringMetric[] = []
  for (const fieldId of metrics) {
    const explicit = binding.metrics?.find(m => m.fieldId === fieldId)
    if (explicit) {
      resolvedMetrics.push({ ...explicit })
      continue
    }
    const field = viewMetrics.find(f => String(f.id) === fieldId) as
      | (Axis & { agg?: boolean })
      | undefined
    if (!field || (field.summary == null && !field.agg)) return
    const unit = authoringUnit(field.formatterCfg)
    resolvedMetrics.push({
      fieldId,
      aggregation: field.agg ? 'none' : field.summary || 'none',
      ...(unit && { unit })
    })
  }
  return {
    type,
    datasetId: binding.datasetId,
    dimensions: dims.map(fieldId => {
      const d = binding.dimensions?.find(f => f.fieldId === fieldId)
      if (d) return { ...d }
      const field = viewDims.find(f => String(f.id) === fieldId) as
        | (Axis & { dateStyle?: string })
        | undefined
      return field?.deType === 1 && field.dateStyle
        ? { fieldId, dateStyle: field.dateStyle }
        : { fieldId }
    }),
    metrics: resolvedMetrics
  }
}

function compatibleShape(choice: SingleChartChoice, nativeType?: string) {
  const type = basicTypes.get(choice.type)
  if (!type) return !!choice.metrics.length && nativeType === choice.type
  try {
    const chart: AuthoringChart = { ...choice, type, key: 'selectedChart', title: '' }
    const native = authoringNativeType(chart)
    return choice.type !== 'bar-group' || native === 'bar-group'
  } catch {
    return false
  }
}

function keptAxes(old: ReturnType<typeof proposalBindings>) {
  const axes = old?.binding.axes
  if (!old || !axes) return []
  const kind = old.type
  return Object.entries(axes)
    .filter(
      ([axis, ids]) =>
        ids.length &&
        axis !== '/xAxis' &&
        axis !== '/yAxis' &&
        !(grouped.has(kind) && axis === '/xAxisExt') &&
        !(mixed.has(kind) && ['/extBubble', '/yAxisExt'].includes(axis))
    )
    .map(([axis]) => axis)
}

// A native type originally delivered for this proposal can be selected again if the current
// fields fit it. Reassemble the same axes used by the server when leaving a grouped or mixed chart.
function fitsOriginalChart(initial: ChartObj, current: ChartObj) {
  const definition = chartViewManager.getChartView(initial.render, initial.type)
  if (!definition) return false
  const target: ChartObj = { ...current, render: initial.render, type: initial.type }
  if (grouped.has(current.type)) {
    target.xAxis = [...(current.xAxis || []), ...(current.xAxisExt || [])]
    target.xAxisExt = []
  }
  if (mixed.has(current.type)) {
    target.yAxis = [...(current.yAxis || []), ...(current.yAxisExt || [])]
    target.yAxisExt = []
    target.extBubble = []
  }
  const missingFields = Object.entries(definition.axisConfig || {}).some(
    ([axis, spec]) => !spec.allowEmpty && (target[axis]?.length || 0) < (spec.limit || 1)
  )
  return !missingFields && !getChartAxisErrors(target, definition).length
}

export function singleChartTypes(
  choice: SingleChartChoice,
  menu: NativeInsertionEntry[],
  plan?: AuthoringPlan,
  views?: { initial: ChartObj; current: ChartObj; edited?: ChartObj }
): { value: string; label: string; requiresOriginal?: boolean }[] {
  const native = proposalBindings(plan, views?.edited ? views.current : undefined)
  const preserved = keptAxes(native)
  const same = native?.binding.datasetId === choice.datasetId
  return menu.flatMap(item => {
    if (item.component !== 'UserView') return []
    const type = item.innerType
    const isReturn = !basicTypes.has(type) && native?.type !== type
    const returnView = views?.edited?.type === type ? views.edited : views?.initial
    if (
      isReturn &&
      (!native ||
        !views ||
        returnView?.type !== type ||
        !fitsOriginalChart(returnView, views.current))
    )
      return []
    const requiresOriginal = isReturn && views?.edited?.type !== type
    if (!compatibleShape({ ...choice, type }, isReturn ? type : native?.type)) return []
    if (same && preserved.some(axis => !item.axes?.includes(axis))) return []
    if (!same && preserved.length && !basicTypes.has(type)) return []
    // The two axis-specific variants have the same legacy representation.
    if (!native && type === 'chart-mix-dual-line') return []
    return [{ value: type, label: item.label, ...(requiresOriginal && { requiresOriginal }) }]
  })
}

export function validSingleChartChoice(
  choice: SingleChartChoice,
  dataset?: AuthoringDataset,
  plan?: AuthoringPlan,
  currentType?: string
) {
  if (
    !dataset ||
    choice.datasetId !== dataset.id ||
    !compatibleShape(choice, proposalBindings(plan)?.type || currentType) ||
    choice.dimensions.length > 16 ||
    choice.metrics.length > 16
  )
    return false
  const original = proposalBindings(plan)
  if (
    original &&
    !basicTypes.has(choice.type) &&
    original.binding.datasetId !== choice.datasetId &&
    keptAxes(original).length
  )
    return false
  const fields = new Map(dataset.fields.map(f => [f.id, f]))
  const dims = choice.dimensions.map(d => d.fieldId)
  if (
    new Set(dims).size !== dims.length ||
    new Set(choice.metrics.map(m => m.fieldId)).size !== choice.metrics.length
  )
    return false
  return (
    choice.dimensions.every(d => {
      const field = fields.get(d.fieldId)
      return field && field.id !== '-1' && !field.agg && (!d.dateStyle || field.deType === 1)
    }) && choice.metrics.every(m => aggregationsFor(fields.get(m.fieldId)).includes(m.aggregation))
  )
}
