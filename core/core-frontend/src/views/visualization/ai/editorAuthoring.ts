import { nativeComponentType, nativeEditable } from './nativeEdit'
import { CHART_TYPE_CONFIGS } from '@/views/chart/components/editor/util/chart'
import { authoringAxisNames } from './authoringChartAxes'
import { nativeRemovalMetadata } from './nativeRemoval'
import { cloneDeep, isEqual } from 'lodash-es'
import type {
  AuthoringAction,
  AuthoringCanvasType,
  AuthoringChart,
  AuthoringDataset,
  AuthoringPlan
} from '@/api/visualization/authoringTypes'
import {
  applyMetricFormats,
  canvasDesignBounds,
  filterTargetIds,
  isAuthoringDataChart,
  authoringUnit,
  type NativeCanvasSnapshot
} from './nativeCanvas'

type Item = NativeCanvasSnapshot['componentData'][number]

export function changedQueryBindings(before: Item[], after: Item[]) {
  const original = new Map(before.map(item => [String(item.id), item]))
  return after.flatMap(item => {
    if (item.component !== 'VQuery') return []
    const old = original.get(String(item.id))
    if (old && isEqual(old.propValue, item.propValue)) return []
    const conditions: { name: string; fieldName: string; targets: string[] }[] = (
      Array.isArray(item.propValue) ? item.propValue : []
    ).map(condition => ({
      name: String(condition.name || ''),
      fieldName: String(condition.field?.name || ''),
      targets: Array.isArray(condition.checkedFields) ? condition.checkedFields.map(String) : []
    }))
    return [{ id: String(item.id), conditions }]
  })
}

export type EditorAction = Exclude<AuthoringAction, 'create'>
export type Issue = {
  kind: 'required' | 'recommended' | 'unchecked'
  reason:
    | 'bounds'
    | 'source'
    | 'fields'
    | 'binding'
    | 'small'
    | 'unit'
    | 'business'
    | 'title'
    | 'colors'
  id?: string
  title?: string
  size?: number
  fix?: 'font' | 'yuan'
  fieldIds?: string[]
}

const axes = (view?: ChartObj) =>
  view
    ? [
        ...(view.xAxis || []),
        ...(view.xAxisExt || []),
        ...(view.yAxis || []),
        ...(view.yAxisExt || [])
      ]
    : []

export function describeComponents(
  items: Item[],
  views: Record<string, ChartObj>,
  native = false,
  snapshot?: NativeCanvasSnapshot,
  type?: AuthoringCanvasType,
  canvasId = 'canvas-main'
) {
  const removal = snapshot && nativeRemovalMetadata(snapshot)
  const filterTargets = snapshot && type && filterTargetIds(snapshot, canvasId, type)
  return items.map(item => {
    const view = views[item.id]
    const bindings = Object.fromEntries(
      authoringAxisNames.flatMap(axis => {
        const fields = (view?.[axis] || []).map(field => {
          const dateStyle = (field as Axis & { dateStyle?: string }).dateStyle
          return {
            fieldId: String(field.id),
            ...(field.summary
              ? { aggregation: field.summary }
              : field.groupType === 'q' && 'agg' in field && field.agg
              ? { aggregation: 'none' }
              : {}),
            ...(field.deType === 1 && dateStyle ? { dateStyle } : {})
          }
        })
        return fields.length ? [['/' + axis, fields]] : []
      })
    )
    return {
      id: String(item.id),
      title: String(item.name || view?.title || item.component),
      type: nativeComponentType(item, view),
      ...(filterTargets && { filterTarget: filterTargets.has(String(item.id)) }),
      locked: native ? !nativeEditable(item) : !!(item.isLock || item.freeze),
      ...(removal && removal(item)),
      ...(type && { top: type === 'dashboard' ? item.y : item.style?.top }),
      datasetId: view?.tableId ? String(view.tableId) : undefined,
      fieldIds: [...new Set(axes(view).map(f => String(f.id)))],
      ...(view?.tableId && { hasFixedFilters: !!view.customFilter?.items?.length }),
      ...(Object.keys(bindings).length && { axes: bindings }),
      fontSize: Number(view?.customStyle?.text?.fontSize) || undefined
    }
  })
}

export function selectedPlan(view: ChartObj, name: string): AuthoringPlan | undefined {
  const types: Record<string, AuthoringChart['type']> = {
    indicator: 'indicator',
    bar: 'bar',
    'bar-group': 'bar',
    line: 'line',
    pie: 'pie',
    'table-normal': 'table',
    'chart-mix-group': 'dual',
    'chart-mix-dual-line': 'dual'
  }
  const type = types[view.type]
  if (!type || !view.tableId) return
  const dimensions = [...(view.xAxis || []), ...(view.xAxisExt || [])].map(f => ({
    fieldId: String(f.id),
    dateStyle: f.deType === 1 ? (f as Axis & { dateStyle?: string }).dateStyle : undefined
  }))
  const metrics = [...(view.yAxis || []), ...(view.yAxisExt || [])].map(f => ({
    fieldId: String(f.id),
    aggregation: f.summary || 'none',
    unit: authoringUnit(f.formatterCfg) || undefined,
    ...(f.formatterCfg?.type === 'percent'
      ? { percentPoints: false }
      : f.formatterCfg?.suffix === '%'
      ? { percentPoints: true }
      : {})
  }))
  if (!metrics.length) return
  return {
    name,
    layout: 'keep',
    theme: 'keep',
    queries: [],
    questions: [],
    advice: [],
    charts: [
      {
        key: String(view.id),
        title: view.title || name,
        datasetId: String(view.tableId),
        type,
        dimensions,
        metrics
      }
    ]
  }
}

function fontSlots(view: ChartObj) {
  const result: { object: object; key: string; size: number }[] = []
  const slot = (style: object, key: string) => {
    if (!style || ('show' in style && !style.show)) return
    const size = Number(style[key])
    if (size > 0 && size < 12) result.push({ object: style, key, size })
  }
  const style = view.customStyle
  slot(style?.text, 'fontSize')
  for (const axis of [style?.xAxis, style?.yAxis, style?.yAxisExt]) {
    if (axis?.show) slot(axis.axisLabel, 'fontSize')
  }
  slot(style?.legend, 'fontSize')
  if (view.type === 'indicator') {
    slot(view.customAttr?.indicator, 'fontSize')
    slot(view.customAttr?.indicatorName, 'fontSize')
  }
  if (view.type === 'table-normal') {
    slot(view.customAttr?.tableCell, 'tableItemFontSize')
    slot(view.customAttr?.tableHeader, 'tableTitleFontSize')
  }
  return result
}

function queryBindingsValid(condition, canvas: NativeCanvasSnapshot, catalog: AuthoringDataset[]) {
  // Native parameter and range-parameter controls have their own validation and can have no source field.
  if (condition.parameters?.length || ['9', '22'].includes(condition.displayType)) return true
  const targets = condition.checkedFields
  if (!Array.isArray(targets) || !targets.length) return false
  if (condition.optionValueSource === 0 && ['0', '2', '5'].includes(condition.displayType)) {
    const source = catalog.find(ds => ds.id === String(condition.dataset?.id))
    if (!source?.fields.some(f => f.id === String(condition.field?.id))) return false
  }
  return targets.every(id => {
    const target = canvas.canvasViewInfo[id]
    if (!target) return false
    if (
      condition.checkedFieldsMapArr?.[id]?.length ||
      condition.checkedFieldsMapArrNum?.[id]?.length
    )
      return true
    const ds = catalog.find(d => d.id === String(target.tableId))
    return ds?.fields.some(f => f.id === String(condition.checkedFieldsMap?.[id]))
  })
}

const hasYuanBase = (field: AuthoringDataset['fields'][number]) =>
  [field.name, field.description, field.semantic].some(
    text =>
      text &&
      /(?:[（(【]\s*(?:人民币)?元\s*[）)】]|(?:金额单位|单位|幣別|單位)\s*[:：=为為]?\s*(?:人民币)?元(?:[\s，。；;,.)）]|$))/.test(
        text
      )
  )

const supported = new Set([
  'indicator',
  'bar',
  'bar-group',
  'line',
  'pie',
  'table-normal',
  'chart-mix-group',
  'chart-mix-dual-line'
])

export function inspectCanvas(
  items: Item[],
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  catalog: AuthoringDataset[]
): Issue[] {
  const issues: Issue[] = []
  const style = canvas.canvasStyleData
  const grid = type === 'dashboard'
  const bounds = canvasDesignBounds(canvas, items[0]?.canvasId || 'canvas-main')
  for (const c of items) {
    const at = { id: String(c.id), title: String(c.name || c.component) }
    if (c.isShow === false) continue
    const outside = grid
      ? !(
          c.x >= 1 &&
          c.y >= 1 &&
          c.sizeX >= 1 &&
          c.sizeY >= 1 &&
          c.x + c.sizeX - 1 <= 18 * (Number(style.dashboard.matrixBase) || 4)
        )
      : !(
          c.style.left >= 0 &&
          c.style.top >= 0 &&
          c.style.width > 0 &&
          c.style.height > 0 &&
          c.style.left + c.style.width <= bounds.width &&
          c.style.top + c.style.height <= bounds.height
        )
    if (outside) issues.push({ ...at, kind: 'required', reason: 'bounds' })
    if (c.component === 'VQuery') {
      if (!c.propValue?.length || c.propValue.some(q => !queryBindingsValid(q, canvas, catalog))) {
        issues.push({ ...at, kind: 'required', reason: 'binding' })
      }
      continue
    }
    const view = canvas.canvasViewInfo[c.id]
    if (!isAuthoringDataChart(c, view)) continue
    const ds = catalog.find(d => d.id === String(view?.tableId))
    if (!ds) issues.push({ ...at, kind: 'required', reason: 'source' })
    if (!view) continue
    const bound = [
      ...axes(view),
      ...(view.extStack || []),
      ...(view.extBubble || []),
      ...(view.extLabel || []),
      ...(view.extTooltip || []),
      ...(view.drillFields || [])
    ]
    if (
      ds &&
      bound.some(f => !('chartId' in f && f.chartId) && !ds.fields.some(d => d.id === String(f.id)))
    ) {
      issues.push({ ...at, kind: 'required', reason: 'fields' })
    }
    if (
      supported.has(view.type) &&
      (!view.yAxis?.length ||
        (view.type !== 'indicator' && !view.xAxis?.length) ||
        (view.type.startsWith('chart-mix') && !view.yAxisExt?.length))
    ) {
      issues.push({ ...at, kind: 'required', reason: 'binding' })
    }
    const title = (view.title || '').trim()
    if (!title || /^(未命名(圖表|图表)|untitled( chart)?)$/i.test(title)) {
      issues.push({ ...at, kind: 'recommended', reason: 'title' })
    }
    const colors = view.customAttr?.basicStyle?.colors
    if (
      Array.isArray(colors) &&
      colors.length > 1 &&
      new Set(colors.map(v => String(v).toLowerCase().trim())).size === 1
    ) {
      issues.push({ ...at, kind: 'recommended', reason: 'colors' })
    }
    const locked = c.freeze || c.isLock
    const fonts = fontSlots(view)
    if (fonts.length)
      issues.push({
        ...at,
        kind: 'recommended',
        reason: 'small',
        size: Math.min(...fonts.map(f => f.size)),
        fix: locked ? undefined : 'font'
      })
    const missing = [...(view.yAxis || []), ...(view.yAxisExt || [])].filter(
      f => !['count', 'count_distinct'].includes(f.summary) && !authoringUnit(f.formatterCfg)
    )
    if (missing.length) {
      const knownYuan = missing
        .filter(f => {
          const original = ds?.fields.find(d => d.id === String(f.id))
          return original && [2, 3].includes(original.deType) && hasYuanBase(original)
        })
        .map(f => f.id)
      issues.push({
        ...at,
        kind: 'recommended',
        reason: 'unit',
        fieldIds: knownYuan,
        fix: !locked && knownYuan.length ? 'yuan' : undefined
      })
    }
  }
  issues.push({ kind: 'unchecked', reason: 'business' })
  return issues
}

export function fixSelectedIssues(canvas: NativeCanvasSnapshot, chosen: Issue[]) {
  const next = cloneDeep(canvas)
  const affected = new Set<string>()
  const editable = new Set<string>()
  const collect = (items: Item[]) =>
    items.forEach(c => {
      if (c.isLock || c.freeze || c.isShow === false) return
      if (c.component === 'UserView') editable.add(String(c.id))
      if (c.component === 'Group' && Array.isArray(c.propValue)) collect(c.propValue)
      if (c.component === 'DeTabs' && Array.isArray(c.propValue))
        c.propValue.forEach(t => {
          if (!t.hidden) collect(t.componentData || [])
        })
    })
  collect(next.componentData)
  for (const issue of chosen) {
    if (!issue.id || !editable.has(issue.id)) continue
    const view = next.canvasViewInfo[issue.id]
    if (!view) continue
    if (issue.fix === 'font') {
      for (const slot of fontSlots(view)) {
        slot.object[slot.key] = 12
        affected.add(issue.id)
      }
    }
    if (issue.fix === 'yuan') {
      const fields = [...(view.yAxis || []), ...(view.yAxisExt || [])]
      const changedFields = new Set<Axis>()
      for (const f of fields) {
        if (!issue.fieldIds?.includes(f.id) || authoringUnit(f.formatterCfg)) continue
        f.formatterCfg = {
          ...f.formatterCfg,
          type: 'value',
          unitLanguage: 'ch',
          explicitUnitLanguage: true,
          unit: 10000,
          suffix: '元',
          decimalCount: 2,
          thousandSeparator: true
        }
        affected.add(issue.id)
        changedFields.add(f)
      }
      if (changedFields.size) applyMetricFormats(view, changedFields)
    }
  }
  return {
    ...next,
    componentIds: {},
    affectedIds: [...affected],
    skippedIds: [] as string[],
    removedIds: [] as string[],
    calcIds: [] as string[],
    refresh: 'renderChart' as const
  }
}

export function fixFontSizes(canvas: NativeCanvasSnapshot, chosen: string[]) {
  return fixSelectedIssues(
    canvas,
    chosen.map(id => ({ id, kind: 'recommended', reason: 'small', fix: 'font' }))
  )
}
