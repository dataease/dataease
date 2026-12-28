import { cloneDeep, merge } from 'lodash-es'
import { getFieldByDQ, type Field } from '@/api/chart'
import { newMetric } from '@/custom-component/metric-board/model'
import {
  authoringAxisNames,
  type NativeAxisRule,
  type NativeEditChange
} from '@/api/visualization/authoringTypes'
import { chartSortPriority } from '@/views/chart/components/editor/util/sortPriority'
import chartViewManager from '@/views/chart/components/js/panel'
import {
  getAxisFieldError,
  getChartAxisErrors
} from '@/views/chart/components/js/panel/common/axis'

export { authoringAxisNames } from '@/api/visualization/authoringTypes'
type BindingAxis = (typeof authoringAxisNames)[number]
type Source = { datasetId: string; fields: Field[]; counts?: Set<string> }
export type AuthoringChartFields = Record<string, Source>

export function isAuthoringAxisPath(path: string) {
  return authoringAxisNames.some(axis => path === '/' + axis)
}

export function editableAuthoringAxes(
  chart: ChartObj | Pick<Chart, 'render' | 'type'>
): BindingAxis[] {
  const axes = chartViewManager.getChartView(chart.render, chart.type)?.axis || []
  return authoringAxisNames.filter(axis => {
    if (axis === 'drillFields') return axes.includes('drill')
    if (axis === 'extBubble') return axes.includes('extBubble') || axes.includes('xAxisExtRight')
    return axes.includes(axis)
  })
}

// Mirror acceptsField() and the native empty-chart check. Rules are only hints for generation
// and validation. The renderer rechecks the live field directory when applying the result.
export function authoringAxisRules(chart: Pick<Chart, 'render' | 'type'>) {
  const definition = chartViewManager.getChartView(chart.render, chart.type)
  const rules: Record<string, NativeAxisRule> = {}
  for (const axis of editableAuthoringAxes(chart)) {
    const spec = definition?.axisConfig[axis]
    const rule: NativeAxisRule = {}
    if (axis === 'drillFields') rule.type = 'd'
    else if (axis === 'extLabel' || axis === 'extTooltip') rule.type = 'q'
    else if (spec?.type) rule.type = spec.type
    if (spec) {
      if (!spec.allowEmpty) rule.required = true
      if (spec.duplicate) rule.duplicate = true
      if (spec.limit) rule.limit = spec.limit
      if (spec.limitWhen) {
        rule.limitAxis = '/' + spec.limitWhen.axis
        rule.limitWhen = spec.limitWhen.limit
      }
      if (spec.sameTypeAs) rule.sameTypeAs = '/' + spec.sameTypeAs
      const filter = spec.fieldFilter
      if (filter?.deTypes) rule.deTypes = [...filter.deTypes]
      if (filter?.excludeCount) rule.excludeCount = true
      if (filter?.excludeIds) rule.excludeIds = filter.excludeIds.map(String)
      if (filter?.alternatives) {
        rule.alternatives = filter.alternatives.map(({ type, deTypes }) => ({
          type,
          ...(deTypes && { deTypes: [...deTypes] })
        }))
      }
      if (definition.summary !== false && Array.isArray(spec.summary) && spec.summary.length)
        rule.summaries = [...spec.summary]
    }
    if (Object.keys(rule).length) rules['/' + axis] = rule
  }
  return rules
}

// Load metadata for changed bindings and for the two sides of each linkage shown in the preview.
// The chart-specific endpoint enforces column permissions and includes its local calculated fields.
export async function hydrateAuthoringChartAxes(
  views: Record<string, ChartObj>,
  changes: NativeEditChange[]
): Promise<AuthoringChartFields> {
  const byId = new Map<string, Record<string, unknown>>()
  const linked = new Set<string>()
  for (const change of changes) {
    if (!change.id || change.scope !== 'canvasViewInfo') continue
    if (change.op === 'reviseChart') {
      const binding = change.values['/bindings']
      byId.set(change.id, {
        ...byId.get(change.id),
        '/type': change.values['/type'],
        '/tableId': binding.datasetId
      })
      continue
    }
    if (change.op !== 'set') continue
    const targets = change.values['/linkages']
    if (Array.isArray(targets)) {
      linked.add(change.id)
      for (const target of targets) {
        if (typeof target?.targetId !== 'string') continue
        linked.add(target.targetId)
        if (!byId.has(target.targetId)) byId.set(target.targetId, {})
      }
    }
    const values = byId.get(change.id) || {}
    Object.assign(values, change.values)
    byId.set(change.id, values)
  }
  const result: AuthoringChartFields = {}
  await Promise.all(
    Array.from(byId, async ([id, values]) => {
      if (
        !linked.has(id) &&
        !('/tableId' in values) &&
        !('/pivotFormulas' in values) &&
        !Object.keys(values).some(isAuthoringAxisPath)
      )
        return
      const chart = views[id]
      if (!chart) return
      const datasetId = String(values['/tableId'] ?? chart.tableId ?? '')
      if (!/^[1-9]\d*$/.test(datasetId)) return
      const { dimensionList, quotaList } = await getFieldByDQ(datasetId, id, {
        type: values['/type'] ?? chart.type
      })
      result[id] = { datasetId, fields: [...dimensionList, ...quotaList] }
    })
  )
  return result
}

export function applyAuthoringDataset(chart: ChartObj, datasetId: unknown, source?: Source) {
  if (typeof datasetId !== 'string') return false
  if (datasetId === '') {
    if (!['rich-text', 'picture-group'].includes(chart.type)) return false
  } else if (source?.datasetId !== datasetId || !source.fields.length) {
    return false
  }
  if (String(chart.tableId) === datasetId) return true
  chart.tableId = datasetId
  for (const key of authoringAxisNames) chart[key] = []
  chart.customFilter = {}
  chart.sortPriority = []
  chart.drillFilters = []
  chart.calParams = []
  chart.viewFields = []
  delete chart.chartExtRequest
  delete chart.data
  const attr = chart.customAttr
  if (attr?.label) attr.label.seriesLabelFormatter = []
  if (attr?.tooltip) attr.tooltip.seriesTooltipFormatter = []
  if (attr?.basicStyle) {
    attr.basicStyle.seriesColor = []
    attr.basicStyle.tableFieldWidth = []
  }
  for (const total of [attr?.tableTotal?.row, attr?.tableTotal?.col]) {
    if (!total) continue
    total.subTotalsDimensions = []
    total.totalSortField = ''
    if (total.calcTotals) total.calcTotals.cfg = []
    if (total.calcSubTotals) total.calcSubTotals.cfg = []
  }
  for (const key of ['gaugeMin', 'gaugeMax', 'liquidMax'] as const) {
    if (attr?.misc?.[`${key}Type`] === 'dynamic') {
      attr.misc[`${key}Type`] = 'fix'
      attr.misc[`${key}Field`] = { id: '', summary: '' }
    }
  }
  if (chart.senior?.assistLineCfg?.assistLine) {
    chart.senior.assistLineCfg.assistLine = chart.senior.assistLineCfg.assistLine.filter(
      line => !line.fieldId && !line.boundFieldId
    )
  }
  const threshold = chart.senior?.threshold
  if (threshold) {
    threshold.tableThreshold = []
    threshold.lineThreshold = []
    threshold.symbolicBubbleThreshold = []
  }
  return true
}

function acceptsField(chart: ChartObj, axis: BindingAxis, field: Field, spec?: AxisSpec) {
  if (field.desensitized && chart.type !== 'table-info') return false
  if (axis === 'drillFields') return field.groupType === 'd' && !field.agg
  if ((axis === 'extLabel' || axis === 'extTooltip') && field.groupType !== 'q') return false
  if (!spec) return true
  const { groupType, deType, originName } = field
  if (groupType !== 'd' && groupType !== 'q') return false
  // The final combination is checked after all axes in the proposal have been updated.
  return !getAxisFieldError({ id: String(field.id), groupType, deType, originName }, spec)
}

export function applyAuthoringAxis(
  chart: ChartObj,
  path: string,
  ids: unknown,
  source?: Source,
  formatter?: Partial<BaseFormatter>
) {
  const axis = editableAuthoringAxes(chart).find(name => '/' + name === path)
  if (!axis || !source || source.datasetId !== String(chart.tableId) || !Array.isArray(ids))
    return false
  const definition = chartViewManager.getChartView(chart.render, chart.type)
  const spec = definition?.axisConfig[axis]
  if (
    (spec?.limit && ids.length > spec.limit) ||
    (!spec?.duplicate && new Set(ids).size < ids.length)
  )
    return false
  const available = new Map(source.fields.map(field => [String(field.id), field]))
  const existing: Axis[] = [...(chart[axis] || [])]
  const fields: Axis[] = []
  for (const id of ids) {
    const original = available.get(id)
    if (!original) return false
    const counted =
      (axis === 'yAxis' || axis === 'yAxisExt') &&
      chart.type !== 'metric-board' &&
      spec?.type === 'q' &&
      !original.agg &&
      source.counts?.has(id)
    const field = counted ? { ...original, groupType: 'q' } : original
    if (!acceptsField(chart, axis, field, spec)) return false
    const index = existing.findIndex(bound => String(bound.id) === id)
    if (index >= 0) {
      const retained = existing.splice(index, 1)[0]
      fields.push(counted ? { ...retained, groupType: 'q' } : retained)
    } else {
      // 与原生拖入保持一致。仅新绑定的看板指标需要生成 uid，已有指标保留主副关系。
      const item =
        chart.type === 'metric-board' && axis === 'yAxis'
          ? newMetric(field as unknown as Axis)
          : (cloneDeep(field) as unknown as Axis)
      item.formatterCfg = merge({}, item.formatterCfg, formatter)
      fields.push(item)
    }
  }
  if (chart.type.includes('chart-mix') && ['yAxis', 'yAxisExt'].includes(axis)) {
    const opposite = chart[axis === 'yAxis' ? 'yAxisExt' : 'yAxis']?.[0]?.chartType
    if (opposite === 'bar' || opposite === 'line') {
      for (const field of fields)
        Object.assign(field, { chartType: opposite === 'line' ? 'bar' : 'line' })
    }
  }
  chart[axis] = fields
  definition?.onAxisChange?.(chart, axis)
  return true
}

export function validAuthoringAxisCombination(chart: ChartObj) {
  const definition = chartViewManager.getChartView(chart.render, chart.type)
  return !definition || getChartAxisErrors(chart, definition).length === 0
}

export function applyAuthoringSortPriority(chart: ChartObj, ids: unknown) {
  if (!Array.isArray(ids) || new Set(ids).size !== ids.length) return false
  if (!ids.length) {
    chart.sortPriority = []
    return true
  }
  const available = chartSortPriority(chart)
  const byId = new Map(available.map(field => [field.id, field]))
  if (!ids.every(id => typeof id === 'string' && byId.has(id))) return false
  // Moving a field to the front preserves the relative order of all unmentioned fields.
  chart.sortPriority = [
    ...ids.map(id => byId.get(id)),
    ...available.filter(f => !ids.includes(f.id))
  ]
  return true
}
