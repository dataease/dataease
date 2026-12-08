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

export function detectAction(text: string, fallback: EditorAction): EditorAction {
  if (/检查|檢查|审查|審查|\b(check|inspect|review)\b/i.test(text)) return 'check'
  const add = /新增|新建|创建|創建|添加|加一[张張个個]|\b(add|create)\b/i.exec(text)
  if (add) {
    // The object being added distinguishes a new chart from a change to an existing chart.
    const tail = text.slice(add.index + add[0].length)
    const knownChart =
      /图表|圖表|[折柱饼餅条條線线面点點][图圖]|(?:折线|折線|柱状|柱狀|条形|條形|饼|餅|散点|散點|面积|面積|雷达|雷達)[图圖]|指标卡|指標卡|明细表|明細表|表格|\b(chart|graph|table|card)\b/i.exec(
        tail
      )
    const setting =
      /条件|條件|辅助线|輔助線|阈值|閾值|页签|頁籤|标签页|標籤頁|选项|選項|字段|欄位|维度|維度|指标轴|指標軸|外部参[数數]|外[链鏈]|联动|聯動|跳[转轉]|映射|\b(tab|condition|threshold|field|dimension|reference line|parameter|link|mapping)\b/i.exec(
        tail
      )
    const chartWords = CHART_TYPE_CONFIGS.flatMap(group => group.details.map(chart => chart.title))
    const chartIndex = Math.min(
      knownChart?.index ?? Infinity,
      ...chartWords
        .map(title => title && tail.toLowerCase().indexOf(title.toLowerCase()))
        .filter(index => typeof index === 'number' && index >= 0)
    )
    if (setting && setting.index < chartIndex) return 'layout'
    if (Number.isFinite(chartIndex)) return 'add'
    return fallback
  }
  if (
    /删除|刪除|删掉|刪掉|移除|不要了|移[至到]|放[在到].{0,3}(顶部|頂部|首行)|\b(remove|delete|move)\b/i.test(
      text
    )
  )
    return 'layout'
  if (
    /布局|佈局|排版|主题|主題|整页|整頁|整[体體]|颜色|顏色|字号|字號|表头|表頭|画布|畫布|宽度|寬度|\b(layout|theme|color|font|width|height)\b/i.test(
      text
    )
  )
    return 'layout'
  if (
    /维度|維度|聚合|数据集|資料集|去重|绑定|綁定|改成.*[图圖]|\b(aggregate|dimension|metric|dataset)\b/i.test(
      text
    )
  )
    return 'modify'
  if (
    fallback !== 'layout' &&
    /修改|当前图|當前圖|选中|選中|\b(modify|selected chart)\b/i.test(text)
  )
    return 'modify'
  return fallback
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
