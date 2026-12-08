import { cloneDeep } from 'lodash-es'
import { getComponentRotatedStyle } from '@/utils/style'
import { useI18n } from '@/hooks/web/useI18n'
import {
  authoringAxisNames,
  type AuthoringCanvasType,
  type AuthoringCheckFinding,
  type AuthoringDataset
} from '@/api/visualization/authoringTypes'
import chartViewManager from '@/views/chart/components/js/panel'
import { getChartAxisErrors } from '@/views/chart/components/js/panel/common/axis'
import { forEachCanvasComponent } from '@/utils/canvasComponentTree'
import { formatterItem } from '@/views/chart/components/js/formatter'
import { bindEditedTooltipSeries } from '@/views/chart/components/editor/util/tooltipSeries'
import { authoringUnit, isAuthoringDataChart, type NativeCanvasSnapshot } from './nativeCanvas'
import { nativeEditable } from './nativeEdit'

type Item = NativeCanvasSnapshot['componentData'][number]
export type Issue = {
  kind: AuthoringCheckFinding['kind']
  reason: AuthoringCheckFinding['reason']
  id?: string
  title?: string
  size?: number
  fix?: 'font' | 'yuan'
  fieldIds?: string[]
  datasetId?: string
  canvasId?: string
  canvasType?: AuthoringCanvasType
  layerNames?: string[]
  locked?: boolean
}
interface InspectionLocation {
  item: Item
  index: number
  canvasId: string
  layerNames: string[]
  locked: boolean
  parent?: Item
  tabs: { container: Item; name: string }[]
}

export function inspectableComponents(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType
): InspectionLocation[] {
  const locations: InspectionLocation[] = []
  function visit(
    items: Item[],
    canvasId: string,
    layerNames: string[],
    tabs: InspectionLocation['tabs'],
    parent?: InspectionLocation
  ) {
    items.forEach((item, index) => {
      if (
        item.isShow === false ||
        item.category === 'hidden' ||
        (type === 'dashboard' && item.dashboardHidden)
      )
        return
      const entry = {
        item,
        index,
        canvasId,
        layerNames,
        tabs,
        locked: !!parent?.locked || !nativeEditable(item),
        parent: parent?.item
      }
      locations.push(entry)
      if (!Array.isArray(item.propValue)) return
      const next = [...layerNames, String(item.name || item.component)]
      if (item.component === 'Group') visit(item.propValue, 'Group-' + item.id, next, tabs, entry)
      if (item.component === 'DeTabs' || item.component === 'DeScreen') {
        for (const page of item.propValue) {
          if (!page.hidden && Array.isArray(page.componentData))
            visit(
              page.componentData,
              item.id + '--' + page.name,
              [...next, String(page.title || page.name)],
              [...tabs, { container: item, name: String(page.name) }],
              entry
            )
        }
      }
    })
  }
  visit(canvas.componentData, 'canvas-main', [], [])
  return locations
}

function outOfBounds(
  { item, parent }: InspectionLocation,
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType
) {
  if (type === 'dashboard' && parent?.component !== 'Group') {
    const { x, y, sizeX, sizeY } = item
    const columns = 18 * (Number(canvas.canvasStyleData.dashboard?.matrixBase) || 4)
    return ![x, y, sizeX, sizeY].every(n => Number.isInteger(n) && n > 0) || x + sizeX - 1 > columns
  }
  const bounds = parent ? parent.style : canvas.canvasStyleData
  const width = Number(bounds?.width)
  const tabHeight = parent?.style?.showTabTitle && parent.component !== 'Group' ? 46 : 0
  const height = Number(bounds?.height) - tabHeight
  const relative = parent && item.groupStyle
  const rect =
    relative && Number.isFinite(relative.width) && Number.isFinite(relative.height)
      ? {
          left: relative.left * width,
          top: relative.top * height,
          width: relative.width * width,
          height: relative.height * height
        }
      : item.style
  if (
    !rect ||
    ![rect.left, rect.top, rect.width, rect.height].every(Number.isFinite) ||
    rect.width <= 0 ||
    rect.height <= 0
  )
    return true
  const rotated = getComponentRotatedStyle({ ...rect, rotate: Number(item.style?.rotate) || 0 })
  return (
    rotated.left < -1e-6 ||
    rotated.top < -1e-6 ||
    rotated.right > width + 1e-6 ||
    rotated.bottom > height + 1e-6
  )
}

type FontSlot = { label: string; size: number; set(size: number): void }
function fontSlots(view: ChartObj) {
  const result: FontSlot[] = []
  const properties = chartViewManager.getChartView(view.render, view.type)?.properties || []
  function slot<T extends object, K extends keyof T>(
    property: EditorProperty,
    label: string,
    style: T,
    key: K
  ) {
    if (!properties.includes(property) || !style || ('show' in style && style.show === false))
      return
    const size = Number(style[key])
    if (size > 0 && Number.isFinite(size))
      result.push({
        label,
        size,
        set(n) {
          Object.assign(style, { [key]: n })
        }
      })
  }
  const style = view.customStyle
  slot('title-selector', 'chart.title', style?.text, 'fontSize')
  if (style?.xAxis?.show) slot('x-axis-selector', 'chart.x_axis', style.xAxis.axisLabel, 'fontSize')
  if (style?.yAxis?.show) {
    const property = properties.includes('dual-y-axis-selector')
      ? 'dual-y-axis-selector'
      : 'y-axis-selector'
    slot(property, 'chart.y_axis', style.yAxis.axisLabel, 'fontSize')
  }
  if (style?.yAxisExt?.show)
    slot('dual-y-axis-selector', 'chart.right_axis', style.yAxisExt.axisLabel, 'fontSize')
  slot('legend-selector', 'chart.legend', style?.legend, 'fontSize')
  slot('indicator-value-selector', 'chart.indicator_value', view.customAttr?.indicator, 'fontSize')
  slot('indicator-name-selector', 'chart.quota', view.customAttr?.indicatorName, 'fontSize')
  slot('table-cell-selector', 'chart.table_cell', view.customAttr?.tableCell, 'tableItemFontSize')
  slot(
    'table-header-selector',
    'chart.table_header',
    view.customAttr?.tableHeader,
    'tableTitleFontSize'
  )
  return result
}

// Match the persisted positive Long references without coercing a Snowflake ID to Number.
function bindingId(value: unknown): string | undefined {
  if (typeof value !== 'string' && typeof value !== 'number') return
  const id = /^\+?0*([1-9]\d*)$/.exec(String(value))?.[1]
  if (id && (id.length < 19 || (id.length === 19 && id <= '9223372036854775807'))) return id
}

function hasExternalChartData(view?: ChartObj) {
  return !!view && (view.isPlugin || String(view['dataFrom']).toLowerCase() === 'template')
}

// A target can be in an inactive Tab or hidden layer. Only its existence and any
// native dataset-backed chart bindings matter here, not whether it has a visible finding.
function queryTargets(canvas: NativeCanvasSnapshot) {
  const targets = new Map<string, ChartObj | undefined>()
  forEachCanvasComponent(canvas.componentData, item => {
    const id = bindingId(item.id)
    if (!id) return
    const view = canvas.canvasViewInfo[id]
    const nativeChart =
      item.component === 'UserView' &&
      item.innerType !== 'VQuery' &&
      !hasExternalChartData(view) &&
      bindingId(view?.tableId)
    targets.set(id, nativeChart ? view : undefined)
  })
  return targets
}

function invalidQuery(
  condition,
  targets: ReturnType<typeof queryTargets>,
  catalog?: AuthoringDataset[]
) {
  if (!condition || condition.auto || String(condition.displayType) === '9') return false
  function missingField(dataset: string, field: string, owner?: ChartObj) {
    if (!catalog || catalog.find(d => d.id === dataset)?.fields.some(f => f.id === field))
      return false
    // Per-chart calculated fields do not belong to the shared dataset directory.
    return (
      !owner?.viewFields?.some(
        f => String(f.id) === field && String(f.chartId) === String(owner.id)
      ) &&
      !authoringAxisNames.some(axis =>
        owner?.[axis]?.some(
          f => String(f.id) === field && 'chartId' in f && String(f.chartId) === String(owner.id)
        )
      )
    )
  }
  if (
    Number(condition.optionValueSource) === 1 &&
    ['0', '2', '5'].includes(String(condition.displayType))
  ) {
    const dataset = bindingId(condition.dataset?.id),
      field = bindingId(condition.field?.id),
      ownerId = bindingId(condition.field?.chartId)
    const owner = ownerId && targets.get(ownerId)
    if (
      dataset &&
      field &&
      (!ownerId || (owner && String(owner.tableId) === dataset)) &&
      missingField(dataset, field, owner || undefined)
    )
      return true
  }
  if (!Array.isArray(condition.checkedFields)) return false
  const parameters = new Set(
    (Array.isArray(condition.parameters) ? condition.parameters : [])
      .map(parameter => bindingId(parameter?.id))
      .filter(Boolean)
  )
  for (const key of condition.checkedFields) {
    const id = bindingId(key),
      field = bindingId(condition.checkedFieldsMap?.[key])
    if (!id || !field || parameters.has(field) || condition.parametersArr?.[key]?.length) continue
    if (!targets.has(id)) return true
    const view = targets.get(id)
    if (!view) continue
    const dataset = String(view.tableId)
    if (missingField(dataset, field, view)) return true
    for (const range of [
      condition.checkedFieldsMapArr?.[key],
      condition.checkedFieldsMapArrNum?.[key]
    ]) {
      if (
        Array.isArray(range) &&
        range.some(endpoint => {
          const fieldId = bindingId(endpoint)
          return fieldId && !parameters.has(fieldId) && missingField(dataset, fieldId, view)
        })
      )
        return true
    }
  }
  return false
}
// Only a recorded base currency can justify a scale conversion. A title such as
// "sales amount" or an existing display multiplier says nothing about the raw data.
function declaredYuan(field?: AuthoringDataset['fields'][number]) {
  if (!field || field.percentPoints != null || ![2, 3].includes(field.deType)) return false
  const texts = [field.name, field.description, field.semantic].filter(Boolean)
  const yuan = /^(?:人民币|人民幣)?元$/
  if (
    texts.some(
      text =>
        /(?:[万萬亿億千百美欧歐港日]元|USD|EUR|百分比|%)/i.test(text) ||
        [...text.matchAll(/(?:单位|單位)\s*[:：=为為]\s*([^，,；;。\s)）]+)/g)].some(
          match => !yuan.test(match[1])
        )
    )
  )
    return false
  return texts.some(
    text =>
      /[（(【]\s*(?:人民币|人民幣)?元\s*[）)】]$/.test(text.trim()) ||
      /^(?:原始|数据|資料|金额|金額|金额原始|原始金额)?(?:单位|單位)\s*[:：=为為]?\s*(?:人民币|人民幣)?元[。.]?$/.test(
        text.trim()
      ) ||
      /(?:^|[，,；;。\s])(?:单位|單位)\s*[:：=]\s*(?:人民币|人民幣)?元(?:$|[，,；;。])/.test(text)
  )
}

const metricAxes = ['yAxis', 'yAxisExt'] as const
const monetaryTypes = new Set(['bar', 'line', 'pie', 'indicator', 'table-normal'])
const eligibleMetric = (f: Axis) =>
  !f.hide && [2, 3].includes(f.deType) && ['sum', 'avg', 'max', 'min', ''].includes(f.summary ?? '')
const plainFormat = (format?: Partial<BaseFormatter>) =>
  (!format?.type || ['auto', 'value'].includes(format.type)) &&
  !format?.suffix &&
  (!format?.unit || Number(format.unit) === 1)

function fixableMetric(view: ChartObj) {
  const metrics = metricAxes.flatMap(key => view[key] || [])
  if (
    metrics.length !== 1 ||
    !monetaryTypes.has(view.type) ||
    view.extTooltip?.length ||
    view.extLabel?.length
  )
    return
  const field = view.yAxis?.[0]
  if (!field || !eligibleMetric(field) || !plainFormat(field.formatterCfg)) return
  const label = view.customAttr?.label
  const tooltip = view.customAttr?.tooltip
  const formatters = [
    view.customStyle?.yAxis?.axisLabelFormatter,
    label?.labelFormatter,
    tooltip?.tooltipFormatter
  ]
  for (const row of [
    ...(label?.seriesLabelFormatter || []),
    ...(tooltip?.seriesTooltipFormatter || [])
  ]) {
    if (row.show === false) continue
    if (
      String(row.id) !== String(field.id) ||
      (row.seriesId &&
        ![String(field.id), String(field.id) + '-yAxis'].includes(String(row.seriesId)))
    )
      return
    formatters.push(row.formatterCfg)
  }
  if (formatters.every(plainFormat)) return field
}

function hasInvalidAxes(view: ChartObj) {
  const definition = chartViewManager.getChartView(view.render, view.type)
  if (!definition?.axisConfig) return false
  if (['bubble-map', 'map'].includes(view.type) && !view.customAttr?.map?.id) return true
  if (
    Object.entries(definition.axisConfig).some(
      ([axis, spec]) => !spec.allowEmpty && (view[axis]?.length || 0) < (spec.limit || 1)
    )
  )
    return true
  return getChartAxisErrors(view, definition).length > 0
}

export function inspectCanvas(
  _items: Item[],
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  catalog?: AuthoringDataset[]
): Issue[] {
  const issues: Issue[] = []
  const targets = queryTargets(canvas)
  for (const location of inspectableComponents(canvas, type)) {
    const { item: c, locked, canvasId, layerNames } = location
    const view = canvas.canvasViewInfo[c.id]
    const at = {
      id: String(c.id),
      title: String(view?.title || c.name || c.component),
      locked,
      canvasId,
      canvasType: type,
      layerNames
    }
    if (outOfBounds(location, canvas, type))
      issues.push({ ...at, kind: 'required', reason: 'bounds' })
    if (c.component === 'VQuery') {
      if (!Array.isArray(c.propValue) || !c.propValue.length)
        issues.push({ ...at, kind: 'recommended', reason: 'emptyQuery' })
      else if (c.propValue.some(q => invalidQuery(q, targets, catalog)))
        issues.push({ ...at, kind: 'required', reason: 'binding' })
      continue
    }
    if (!isAuthoringDataChart(c, view)) continue
    const external = c.isPlugin || hasExternalChartData(view)
    const ds = external ? undefined : catalog?.find(d => d.id === String(view?.tableId))
    if (!external && (!bindingId(view?.tableId) || (catalog && !ds)))
      issues.push({ ...at, kind: 'required', reason: 'source' })
    if (!view) continue
    const bound = authoringAxisNames.flatMap(axis => view[axis] || [])
    if (
      ds &&
      bound.some(
        f =>
          String(f.id) !== '-1' &&
          !('chartId' in f && f.chartId) &&
          !ds.fields.some(d => d.id === String(f.id))
      )
    )
      issues.push({ ...at, kind: 'required', reason: 'fields' })
    if (!external && hasInvalidAxes(view))
      issues.push({ ...at, kind: 'required', reason: 'binding' })
    if (!view.title?.trim() || /^(未命名(圖表|图表)|untitled( chart)?)$/i.test(view.title.trim()))
      issues.push({ ...at, kind: 'recommended', reason: 'title' })
    const colors = view.customAttr?.basicStyle?.colors
    if (
      Array.isArray(colors) &&
      colors.length > 1 &&
      new Set(colors.map(v => String(v).toLowerCase().trim())).size === 1
    )
      issues.push({ ...at, kind: 'recommended', reason: 'colors' })
    const fonts = fontSlots(view).filter(f => f.size < 12)
    if (fonts.length)
      issues.push({
        ...at,
        kind: 'recommended',
        reason: 'small',
        size: Math.min(...fonts.map(f => f.size)),
        fix: locked ? undefined : 'font'
      })
    if (
      metricAxes.some(axis =>
        view[axis]?.some(f => eligibleMetric(f) && !authoringUnit(f.formatterCfg))
      )
    ) {
      const candidate = fixableMetric(view)
      const verified =
        candidate && declaredYuan(ds?.fields.find(f => f.id === String(candidate.id)))
      issues.push({
        ...at,
        kind: 'recommended',
        reason: 'unit',
        datasetId: ds?.id,
        fieldIds: verified ? [String(candidate.id)] : [],
        fix: !locked && verified ? 'yuan' : undefined
      })
    }
  }
  if (!catalog) issues.push({ kind: 'unchecked', reason: 'catalog' })
  issues.push({ kind: 'unchecked', reason: 'query' }, { kind: 'unchecked', reason: 'business' })
  return issues
}

type FormatSlot = {
  label: string
  format: Partial<BaseFormatter>
  set(format: BaseFormatter): void
}
function currencySlots(view: ChartObj) {
  const field = view.yAxis?.[0]
  const slots: FormatSlot[] = []
  if (!field) return slots
  const { t } = useI18n()
  const fieldName = field.chartShowName || field.name || String(field.id)
  function slot<T extends object, K extends keyof T>(label: string, object: T, key: K) {
    if (object)
      slots.push({
        label,
        format: object[key] as Partial<BaseFormatter>,
        set(format) {
          Object.assign(object, { [key]: format })
        }
      })
  }
  slot(fieldName, field, 'formatterCfg')
  const definition = chartViewManager.getChartView(view.render, view.type)
  if (definition?.properties.includes('y-axis-selector'))
    slot(t('chart.y_axis'), view.customStyle?.yAxis, 'axisLabelFormatter')
  const label = view.customAttr?.label
  if (definition?.properties.includes('label-selector') && label?.show) {
    slot(t('chart.label'), label, 'labelFormatter')
    for (const row of label.seriesLabelFormatter || [])
      if (row.show !== false && String(row.id) === String(field.id))
        slot(t('chart.label') + ' · ' + fieldName, row, 'formatterCfg')
  }
  const tooltip = view.customAttr?.tooltip
  if (definition?.properties.includes('tooltip-selector') && tooltip?.show) {
    slot(t('chart.tooltip'), tooltip, 'tooltipFormatter')
    for (const row of tooltip.seriesTooltipFormatter || [])
      if (row.show !== false && String(row.id) === String(field.id))
        slot(t('chart.tooltip') + ' · ' + fieldName, row, 'formatterCfg')
  }
  return slots
}

export function fixSelectedIssues(canvas: NativeCanvasSnapshot, chosen: Issue[]) {
  const next = cloneDeep(canvas)
  const affected = new Set<string>()
  const editable = new Set(
    inspectableComponents(next, chosen[0]?.canvasType || 'dashboard')
      .filter(c => !c.locked)
      .map(c => String(c.item.id))
  )
  for (const issue of chosen) {
    if (!issue.id || !editable.has(issue.id)) continue
    const view = next.canvasViewInfo[issue.id]
    if (!view) continue
    if (issue.fix === 'font')
      for (const font of fontSlots(view)) {
        if (font.size >= 12) continue
        font.set(12)
        affected.add(issue.id)
      }
    if (issue.fix === 'yuan' && String(view.tableId) === issue.datasetId) {
      const field = fixableMetric(view)
      if (!field || !issue.fieldIds?.includes(String(field.id))) continue
      for (const slot of currencySlots(view)) {
        slot.set({
          ...formatterItem,
          ...slot.format,
          type: 'value',
          unitLanguage: 'ch',
          explicitUnitLanguage: true,
          unit: 10000,
          suffix: '元'
        })
      }
      const rows = view.customAttr?.tooltip?.seriesTooltipFormatter || []
      for (const row of rows)
        if (row.show !== false && String(row.id) === String(field.id))
          bindEditedTooltipSeries(view, rows, row)
      affected.add(issue.id)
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

export function inspectionFixDiff(
  before: NativeCanvasSnapshot,
  after: NativeCanvasSnapshot,
  issue: Issue
): { label: string; before: string; after: string }[] {
  const a = before.canvasViewInfo[issue.id],
    b = after.canvasViewInfo[issue.id]
  if (!a || !b) return []
  const { t } = useI18n()
  const entries = (view: ChartObj) =>
    issue.fix === 'font'
      ? fontSlots(view).map(s => ({ label: t(s.label), value: s.size + ' px' }))
      : issue.fix === 'yuan'
      ? currencySlots(view).map(s => ({
          label: s.label,
          value: authoringUnit(s.format) || t('chart.unit_none')
        }))
      : []
  const old = entries(a)
  return entries(b).flatMap((row, i) =>
    old[i] && old[i].value !== row.value
      ? [{ label: row.label, before: old[i].value, after: row.value }]
      : []
  )
}

export function fixFontSizes(canvas: NativeCanvasSnapshot, chosen: string[]) {
  return fixSelectedIssues(
    canvas,
    chosen.map(id => ({ id, kind: 'recommended', reason: 'small', fix: 'font' }))
  )
}
