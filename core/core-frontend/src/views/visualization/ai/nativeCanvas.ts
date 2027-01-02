import { cloneDeep, defaultsDeep, isEqual } from 'lodash-es'
import { useI18n } from '@/hooks/web/useI18n'
import { getFieldByDQ, type Field } from '@/api/chart'
import type {
  AuthoringCanvasType,
  AuthoringChart,
  AuthoringDataset,
  AuthoringPlan,
  AuthoringQuery,
  PageMark,
  DashboardGrid,
  DashboardPlacement,
  DashboardRectangle,
  NativeInsertionPlacement,
  NativeEditContext,
  NativeEditChange
} from '@/api/visualization/authoringTypes'
import { rememberVerifiedGrid } from '@/utils/dashboardGridPosition'
import { guid } from '@/views/visualized/data/dataset/form/util'
import { findNewComponentFromList } from '@/custom-component/component-list'
import { infoFormat } from '@/custom-component/v-query/options'
import { createQueryView, createUserView } from '@/views/chart/components/editor/util/newChartView'
import {
  DEFAULT_CANVAS_STYLE_DATA_LIGHT,
  DEFAULT_CANVAS_STYLE_DATA_SCREEN_DARK
} from '@/views/chart/components/editor/util/dataVisualization'
import {
  applyAuthoringLimit,
  applyMetricFormats,
  axisFor,
  buildFilters,
  fieldFor
} from './authoringChartOptions'
import { adaptAuthoringLabelPosition } from './chartOptionFilter'
export { applyMetricFormats, authoringUnit } from './authoringChartOptions'
import { DEFAULT_BASIC_STYLE } from '@/views/chart/components/editor/util/chart'
import { adaptComponentTheme, adaptCurTheme, adaptTitleFontFamily } from '@/utils/canvasStyle'
import {
  getComponentRotatedStyle,
  groupItemStyleAdaptor,
  groupStyleRevert,
  syncShapeItemStyle
} from '@/utils/style'
import {
  createNativeInsertion,
  copyNativeInsertions,
  insertionDatasetFields,
  type NativeInsertionSources
} from './nativeInsertions'
import {
  initializeChartPresentation,
  initializeQueryActions,
  creationAppearance,
  materialBackground,
  sizeDashboardChart
} from './creationAppearance'
import { creationLayout } from './creationLayout'
import type { PageReference } from './referenceSelection'
import { styleReferenceQuery } from './referencePaint'
import { composeTemplate } from './templateComposition'
import { referenceLayout } from './referenceLayout'
import { referenceHeader, finishReference } from './referenceAppearance'
import { composeScreenReport } from './screenReport'
import { pageHeaderKey } from './creationGeometry'
import { removeNativeComponents } from './nativeRemoval'
import { dashboardRemovalRows } from './dashboardRemovalLayout'
import {
  dashboardLayerItems,
  validDashboardGrid,
  validDashboardRect
} from './dashboardGridValidation'
import {
  changedQueryFilters,
  includeNewQueryTargets,
  replaceQueryConditions
} from './authoringQueryEdits'
import { querySpace } from './authoringQueryLayout'
import type { NativeJumpState } from './nativeJumps'
import type { NativeTrackInfo } from './nativeLinkages'
import { isScreenDecoration } from './screenLayers'
import { applyNativeFields, nativeEditable, type NativeFieldSources } from './nativeEdit'
import { inheritAddedChartStyles, matchCardTypography } from './inspectionPeerStyle'

const fail = (key: string, title?: string): never => {
  const message = useI18n().t('ai_authoring.' + key)
  throw new Error(title ? title + ' – ' + message : message)
}

type NativeComponent = ReturnType<typeof findNewComponentFromList>
export interface NativeCanvasSnapshot {
  templateAssets?: import('@/api/visualization/authoringTypes').TemplateAssets
  removalTargets?: string[]
  savedResource?: boolean
  jumps?: NativeJumpState
  linkage?: NativeTrackInfo
  resource?: { name?: string; selfWatermarkStatus?: boolean; mobileLayout?: boolean }
  componentData: NativeComponent[]
  canvasStyleData: typeof DEFAULT_CANVAS_STYLE_DATA_LIGHT & {
    mobileSetting?: typeof import('./nativeMobile').defaultMobileBackground
  }
  canvasViewInfo: Record<string, ChartObj>
}

export function isAuthoringDataChart(component?: NativeComponent | null, view?: ChartObj) {
  if (component?.component !== 'UserView') return false
  if (!['rich-text', 'picture-group'].includes(view?.type || component.innerType)) return true
  // Rich text and picture groups can use static contents or query bound fields.
  return /^[1-9]\d*$/.test(String(view?.tableId)) || !!view?.xAxis?.length || !!view?.yAxis?.length
}

interface MaterializeOptions {
  reference?: PageReference
  componentIds?: Record<string, string>
  canvasStyleData?: NativeCanvasSnapshot['canvasStyleData']
  columns?: number
  gridCell?: EditorChangeTarget['gridCell']
}

/** Only approved fields survive hydration. Calculated expressions stay inside the native view. */
export async function hydrateAuthoringCatalog(plan: AuthoringPlan, catalog: AuthoringDataset[]) {
  const used = new Set([...plan.charts, ...plan.queries].map(item => item.datasetId))
  return Promise.all(
    catalog.map(async dataset => {
      if (!used.has(dataset.id)) return dataset
      const fields = await getFieldByDQ(dataset.id, '0', {})
      const native = new Map(
        [...fields.dimensionList, ...fields.quotaList].map(f => [String(f.id), f])
      )
      return {
        ...dataset,
        fields: dataset.fields.flatMap(field => {
          const entry = native.get(field.id)
          return entry ? [{ ...field, ...entry, id: field.id }] : []
        })
      }
    })
  )
}

export function authoringNativeType(spec: AuthoringChart) {
  const d = spec.dimensions.length
  const m = spec.metrics.length
  if (spec.type === 'detail') {
    if (d && !m) return 'table-info'
    return fail('incompatible', spec.title)
  }
  if (!m) fail('invalid_chart', spec.title)
  switch (spec.type) {
    case 'brief':
      if (m && !d) return 'rich-text'
      break
    case 'indicator':
      if (m === 1 && !d) return 'indicator'
      break
    case 'table':
      if (d && m) return 'table-normal'
      break
    case 'pie':
    case 'funnel':
      if (d === 1 && m === 1) return spec.type
      break
    case 'dual':
      if (d > 0 && d <= 2 && m === 2) return 'chart-mix-group'
      break
    case 'line':
    case 'bar':
      if (!d || d > 2) break
      if (d === 2 && m > 1) break
      if (m > 1 && new Set(spec.metrics.map(metric => metric.unit).filter(Boolean)).size > 1) break
      return spec.type === 'bar' && d === 2 ? 'bar-group' : spec.type
  }
  return fail('incompatible', spec.title)
}

function buildChart(
  spec: AuthoringChart,
  dataset: AuthoringDataset,
  id: string,
  style: NativeCanvasSnapshot['canvasStyleData'],
  previousType?: string,
  mark?: PageMark | 'bar-stack' | 'bar-stack-horizontal' | 'area-stack' | 'area',
  nativeTemplate = false
) {
  const compatible = authoringNativeType(spec)
  // The chart grammar describes a family. Editing a unit or another
  // binding must retain the orientation and shape chosen for this page.
  const stacked = mark === 'bar-stack' || mark === 'bar-stack-horizontal' || mark === 'area-stack'
  const type =
    stacked || mark === 'area'
      ? mark
      : compatible === 'bar' &&
        (mark === 'horizontal' || previousType === 'bar-horizontal') &&
        spec.metrics.length === 1
      ? 'bar-horizontal'
      : compatible === 'pie' && (mark === 'donut' || previousType === 'pie-donut')
      ? 'pie-donut'
      : spec.type === 'dual' && previousType === 'chart-mix-dual-line'
      ? previousType
      : compatible
  const component = findNewComponentFromList('UserView', type, {
    value: style.dashboard.themeColor
  })
  Object.assign(component, { id, name: spec.title, label: spec.title, state: 'ready' })
  Object.assign(component.commonBackground, cloneDeep(style.component.chartCommonStyle))
  // Some native chart factories share preset palette arrays. Theme adaptation mutates its input.
  const view = cloneDeep(createUserView(component))
  adaptCurTheme(view.customStyle, view.customAttr, style)
  adaptTitleFontFamily(style.fontFamily, view)
  // An explicit rank by measure replaces the implicit chronological order.
  // Keep this identical to the native server-side draft binder.
  const ordered = [...spec.dimensions, ...spec.metrics].some(field => field.sort != null)
  const dims = spec.dimensions.map(d => {
    const axis = axisFor(fieldFor(dataset, d.fieldId), d.dateStyle)
    if (ordered) axis.sort = d.sort ?? 'none'
    return axis
  })
  const metrics = spec.metrics.map(m => ({
    ...axisFor(fieldFor(dataset, m.fieldId), undefined, m),
    sort: m.sort ?? 'none'
  }))
  const mix = type.startsWith('chart-mix')
  const series =
    ['line', 'bar-group', 'chart-mix-group', 'chart-mix-dual-line'].includes(type) &&
    dims.length === 2
  applyAuthoringLimit(view, spec.limit, spec.title, !previousType && !nativeTemplate)
  Object.assign(view, {
    tableId: dataset.id,
    title: spec.title,
    xAxis: series || stacked ? dims.slice(0, 1) : dims,
    xAxisExt: series ? dims.slice(1) : [],
    ...(stacked ? { extStack: dims.slice(1) } : {}),
    extBubble: mix && series ? cloneDeep(dims.slice(1)) : [],
    yAxis: mix ? metrics.slice(0, 1) : metrics,
    yAxisExt: mix ? metrics.slice(1) : [],
    customFilter: buildFilters(spec.filters, dataset)
  })
  applyMetricFormats(view)
  return { component, view }
}

function buildCondition(
  q: AuthoringQuery,
  plan: AuthoringPlan,
  catalog: AuthoringDataset[],
  ids: Record<string, string>
) {
  const dataset = catalog.find(ds => ds.id === q.datasetId) ?? fail('invalid_query', q.title)
  const field = fieldFor(dataset, q.fieldId)
  if (!q.targets.length) fail('invalid_query', q.title)
  const checked = q.targets.map(key => {
    const chart = plan.charts.find(c => c.key === key)
    if (!chart || chart.datasetId !== q.datasetId) fail('invalid_query', q.title)
    return ids[key]
  })
  const multi = q.control === 'multiple' || q.control === 'date-range'
  if (
    q.control === 'date-range' &&
    (field.deType !== 1 || (q.defaults.length && q.defaults.length !== 2))
  )
    fail('invalid_query', q.title)
  const source = infoFormat({
    id: field.id,
    name: field.name,
    datasetId: dataset.id,
    deType: field.deType,
    type: field.type || ''
  })
  const defaults = q.defaults || []
  const range = q.control === 'date-range'
  const control = range
    ? '7'
    : q.control === 'text'
    ? '8'
    : [2, 3, 4].includes(field.deType)
    ? '2'
    : '0'
  const nativeDefaults = range
    ? defaults.map(value => (/^\d{13}$/.test(value) ? Number(value) : value))
    : defaults
  return {
    ...source,
    id: ids[q.key],
    name: q.title,
    showError: false,
    dataset: { ...source.dataset, name: dataset.name },
    multiple: multi,
    displayType: control,
    timeGranularityMultiple:
      range && defaults.length && defaults.every(value => /^\d{4}-\d{2}$/.test(value))
        ? 'monthrange'
        : 'daterange',
    checkedFields: checked,
    checkedFieldsMap: Object.fromEntries(checked.map(id => [id, field.id])),
    defaultValueCheck: defaults.length > 0,
    defaultValue: multi ? [...nativeDefaults] : defaults[0],
    selectValue: multi ? [...nativeDefaults] : defaults[0],
    ...(q.control === 'text' && {
      conditionType: 0,
      defaultConditionValueOperatorF: 'like',
      defaultConditionValueF: defaults[0] || '',
      conditionValueF: defaults[0] || '',
      conditionValueOperatorF: 'like'
    })
  }
}

const themeColors = {
  business: {
    bg: '#f5f6f7',
    surface: '#ffffff',
    text: '#1f2329',
    colors: ['#3370ff', '#36aa9c', '#e99842', '#855bc8', '#df6680']
  },
  teal: {
    bg: '#eaf5f5',
    surface: '#faffff',
    text: '#133c44',
    colors: ['#16818a', '#397ec2', '#1b9f84', '#916ab5', '#cb8350']
  }
}

function styleChart(
  view: ChartObj,
  comp: NativeComponent,
  theme: string,
  size?: number,
  dashboardLayout = false
) {
  const colors = themeColors[theme as keyof typeof themeColors]
  const attr = view.customAttr
  const chartStyle = view.customStyle
  if (!attr || !chartStyle) return
  const font = size && Number.isInteger(size) && size >= 10 && size <= 72 ? size : undefined
  const fontStyle = (item, sizeKey: string, defaultSize: number, colorKey?: string) => {
    if (!item) return
    if (font || colors) item[sizeKey] = font || defaultSize
    if (colorKey && colors) item[colorKey] = colors.text
  }
  if (colors) {
    if (comp.commonBackground && !comp.commonBackground.backgroundImageEnable)
      comp.commonBackground.backgroundColor = colors.surface
    const palette = attr.basicStyle
    if (
      palette &&
      !palette.seriesColor?.length &&
      (!palette.colorScheme || palette.colorScheme === 'default') &&
      !view.senior?.threshold?.enable
    ) {
      // Native G2 fills missing slots from DEFAULT_BASIC_STYLE during rendering.
      // Include the identical tail in a dashboard proposal before it becomes an undo snapshot.
      palette.colors = dashboardLayout
        ? [...colors.colors, ...DEFAULT_BASIC_STYLE.colors.slice(colors.colors.length)]
        : [...colors.colors]
    }
  }
  fontStyle(chartStyle.text, 'fontSize', 16, 'color')
  fontStyle(chartStyle.legend, 'fontSize', 12, 'color')
  for (const axis of [chartStyle.xAxis, chartStyle.yAxis, chartStyle.yAxisExt]) {
    fontStyle(axis, 'fontSize', 12, 'color')
    fontStyle(axis?.axisLabel, 'fontSize', 12, 'color')
  }
  fontStyle(attr.label, 'fontSize', 12, 'color')
  if (view.type === 'indicator') {
    fontStyle(attr.indicator, 'fontSize', 20)
    fontStyle(attr.indicatorName, 'fontSize', 18, 'color')
  }
  if (view.type === 'table-normal' || view.type === 'table-info') {
    fontStyle(attr.tableCell, 'tableItemFontSize', 12, 'tableFontColor')
    for (const key of ['tableTitleFontSize', 'tableTitleCornerFontSize', 'tableTitleColFontSize'])
      fontStyle(attr.tableHeader, key, 12)
  }
}

export type ScreenPalette = keyof typeof themeColors

export function previewScreenPalette(
  source: NativeCanvasSnapshot,
  canvasId: string,
  theme: ScreenPalette
) {
  const canvas = cloneDeep(source)
  const items = canvasItems(canvas.componentData, canvasId) ?? fail('invalid_layout')
  const ids: string[] = []
  const originalItems = new Map(
    (canvasItems(source.componentData, canvasId) || []).map(item => [item.id, item])
  )
  if (canvasId === 'canvas-main' && !canvas.canvasStyleData.backgroundImageEnable) {
    canvas.canvasStyleData.backgroundColor = themeColors[theme].bg
    canvas.canvasStyleData.backgroundColorSelect = true
    canvas.canvasStyleData.color = themeColors[theme].text
  }
  const defaults = [DEFAULT_BASIC_STYLE.colors, ...Object.values(themeColors).map(p => p.colors)]
  for (const component of items) {
    const view = canvas.canvasViewInfo[component.id]
    if (!canStyleChart(component, canvas.canvasViewInfo) || !view?.customStyle || !view.customAttr)
      continue
    const original = source.canvasViewInfo[component.id]
    const palette = view.customAttr.basicStyle
    const colors = palette?.colors
    const customColors =
      colors?.length &&
      !defaults.some(series =>
        colors.every(
          (color, index) => color === (series[index] ?? DEFAULT_BASIC_STYLE.colors[index])
        )
      )
    styleChart(view, component, theme, undefined, true)
    // Legend visibility and styling, threshold colors and authored series colors carry meaning.
    if (original.customStyle.legend)
      view.customStyle.legend = cloneDeep(original.customStyle.legend)
    if (customColors && palette) palette.colors = colors
    if (component.commonBackground && !component.commonBackground.backgroundImageEnable)
      component.commonBackground.backgroundColorSelect = true
    if (
      !isEqual(view, original) ||
      !isEqual(component.commonBackground, originalItems.get(component.id)?.commonBackground)
    )
      ids.push(String(component.id))
  }
  return {
    canvas,
    ids,
    changed: ids.length > 0 || !isEqual(canvas.canvasStyleData, source.canvasStyleData)
  }
}

interface Rect {
  x: number
  y: number
  w: number
  h: number
}
const overlaps = (a: Rect, b: Rect) =>
  a.x < b.x + b.w && a.x + a.w > b.x && a.y < b.y + b.h && a.y + a.h > b.y
function rectOf(c: NativeComponent, target: AuthoringCanvasType): Rect {
  if (target === 'dashboard') return { x: c.x || 1, y: c.y || 1, w: c.sizeX || 1, h: c.sizeY || 1 }
  const actual = c.style.rotate ? getComponentRotatedStyle(c.style) : c.style
  return { x: actual.left || 0, y: actual.top || 0, w: actual.width || 1, h: actual.height || 1 }
}

function place(
  components: NativeComponent[],
  fixed: NativeComponent[],
  target: AuthoringCanvasType,
  style: NativeCanvasSnapshot['canvasStyleData'],
  layout: string,
  deferScreenLayout?: () => void
) {
  const grid = target === 'dashboard'
  const cols = 18 * (Number(style.dashboard.matrixBase) || 4)
  const gap = grid ? 0 : 12
  const unit = style.width / cols
  const rowHeight = style.height / (cols / 2)
  const used = fixed.map(c => rectOf(c, target))
  const ordered = [...components]
  const groupedLayout = layout === 'trend' || layout === 'overview'
  const rank = (c: NativeComponent) =>
    c.component === 'VQuery'
      ? -1
      : layout === 'trend'
      ? Number(!String(c.innerType).includes('line'))
      : Number(c.innerType !== 'indicator')
  if (groupedLayout) ordered.sort((a, b) => rank(a) - rank(b))
  let minY = grid ? 1 : gap
  let sectionEnd = minY
  let lastRank: number | undefined
  for (const c of ordered) {
    const query = c.component === 'VQuery'
    const indicator = c.innerType === 'indicator'
    const wide = layout === 'trend' && String(c.innerType).includes('line')
    const span = query || wide ? cols : Math.floor(cols / (indicator ? 3 : 2))
    const h = query ? Math.max(4, Math.ceil(c.propValue.length / 4) * 3) : indicator ? 7 : 14
    if (!grid && style.width - 2 * gap < (indicator ? 180 : 320)) fail('layout_limit', c.name)
    const w = grid
      ? span
      : Math.min(
          style.width - gap * 2,
          Math.max(indicator ? 180 : 320, Math.floor(((style.width - gap) * span) / cols) - gap)
        )
    const height = grid
      ? h
      : query
      ? Math.max(72, Math.ceil(c.propValue.length / 4) * 46)
      : indicator
      ? Math.max(90, Math.round(style.height * 0.12))
      : Math.max(190, Math.round(style.height * 0.23))
    const low = grid ? 1 : gap
    if (groupedLayout && lastRank !== rank(c)) {
      minY = sectionEnd
      lastRank = rank(c)
    }
    const maxX = grid ? cols + 1 : style.width - gap
    const maxY = grid ? Infinity : style.height - gap
    const xs = [...new Set([low, ...used.map(r => r.x + r.w + gap)])].sort((a, b) => a - b)
    const ys = [...new Set([minY, ...used.map(r => r.y + r.h + gap)])]
      .filter(y => y >= minY)
      .sort((a, b) => a - b)
    let found: Rect | undefined
    for (const y of ys) {
      for (const x of xs) {
        const rect = { x, y, w, h: height }
        if (x + w <= maxX && y + height <= maxY && !used.some(other => overlaps(rect, other))) {
          found = rect
          break
        }
      }
      if (found) break
    }
    // A filled screen still accepts a chart. Pass a bounded placeholder to the same
    // arrangement pass as native component additions. It must not reach the editor.
    if (!found && !grid && deferScreenLayout && height <= style.height) {
      deferScreenLayout()
      found = { x: (style.width - w) / 2, y: (style.height - height) / 2, w, h: height }
    }
    if (!found) fail('layout_limit', c.name)
    used.push(found)
    sectionEnd = Math.max(sectionEnd, found.y + found.h + gap)
    if (grid) Object.assign(c, { x: found.x, y: found.y, sizeX: found.w, sizeY: found.h })
    Object.assign(
      c.style,
      grid
        ? {
            left: (found.x - 1) * unit,
            top: (found.y - 1) * rowHeight,
            width: found.w * unit,
            height: found.h * rowHeight
          }
        : { left: found.x, top: found.y, width: found.w, height: found.h }
    )
  }
}

function newQueryComponent(
  style: NativeCanvasSnapshot['canvasStyleData'],
  id: string,
  canvasId: string
) {
  const component = findNewComponentFromList('VQuery', 'VQuery', {
    value: style.dashboard.themeColor
  })
  return Object.assign(component, { id, canvasId, propValue: [] })
}

export function materializePage(
  plan: AuthoringPlan,
  catalog: AuthoringDataset[],
  target: AuthoringCanvasType,
  options: MaterializeOptions = {}
) {
  const canvasStyleData = cloneDeep(
    options.canvasStyleData ??
      (target === 'dataV' ? DEFAULT_CANVAS_STYLE_DATA_SCREEN_DARK : DEFAULT_CANVAS_STYLE_DATA_LIGHT)
  )
  canvasStyleData.dvType = target
  const design = plan.design?.version === 1 ? plan.design : undefined
  const { reference } = options
  const colors = reference?.design.features.includes('colors')
  const appearance = creationAppearance(
    target,
    (colors && reference.profile.theme) || plan.theme,
    design
  )
  const columns = options.columns ?? 18 * canvasStyleData.dashboard.matrixBase
  const cell = options.gridCell ?? {
    width: canvasStyleData.width / columns,
    height: canvasStyleData.height / (columns / 2)
  }
  const layout =
    reference &&
    !reference.native &&
    referenceLayout(reference, plan, target, canvasStyleData.width, canvasStyleData.height, {
      columns,
      cell
    })
  const base = appearance.dark
    ? DEFAULT_CANVAS_STYLE_DATA_SCREEN_DARK
    : DEFAULT_CANVAS_STYLE_DATA_LIGHT
  canvasStyleData.themeId = base.themeId
  canvasStyleData.dashboard.themeColor = base.dashboard.themeColor
  canvasStyleData.component = cloneDeep(base.component)
  appearance.canvas(canvasStyleData)
  const componentData: NativeComponent[] = []
  const canvasViewInfo: Record<string, ChartObj> = {}
  const componentIds: Record<string, string> = Object.create(null)
  const id = (key: string) => {
    if (!key || Object.hasOwn(componentIds, key)) fail('spec_error')
    return (componentIds[key] = options.componentIds?.[key] || guid())
  }
  if (!plan.charts.length) fail('empty_chart')
  for (const spec of plan.charts) {
    const dataset =
      catalog.find(ds => ds.id === spec.datasetId) ?? fail('invalid_chart', spec.title)
    const { component, view } = buildChart(
      spec,
      dataset,
      id(spec.key),
      canvasStyleData,
      undefined,
      reference?.native ? undefined : layout?.marks.get(spec.key) ?? design?.marks[spec.key],
      !!reference?.native
    )
    // Keep any requested measure ordering, top-N and template semantics.
    // Carry only the ordering policy, never member values from the preview.
    if (
      !reference &&
      !spec.limit &&
      ['bar', 'line', 'bar-group'].includes(view.type) &&
      spec.metrics.every(m => !m.sort)
    ) {
      const category = view.xAxisExt?.[0] ?? view.xAxis?.[0]
      if (
        category?.deType === 0 &&
        (category.sort === 'asc' || (view.xAxisExt?.length && category.sort === 'none'))
      )
        Object.assign(category, { ordinalLabels: true })
    }
    if (!reference?.native && spec.type !== 'brief')
      appearance.chart(view, spec, component.commonBackground, !!reference)
    if (!reference?.native && plan.fontSize) styleChart(view, component, 'keep', plan.fontSize)
    componentData.push(component)
    canvasViewInfo[component.id] = view
  }
  if (plan.queries.length) {
    const c = newQueryComponent(canvasStyleData, id('__query_container'), 'canvas-main')
    Object.assign(c.commonBackground, cloneDeep(canvasStyleData.component.chartCommonStyle))
    plan.queries.forEach(q => id(q.key))
    c.propValue = plan.queries.map(q => buildCondition(q, plan, catalog, componentIds))
    const view = createQueryView(c, canvasStyleData.component.filterStyle, c.name)
    appearance.query(view.customStyle.component)
    if (reference?.paint)
      styleReferenceQuery(reference.paint, view.customStyle.component, c.commonBackground)
    componentData.unshift(c)
    canvasViewInfo[c.id] = view as unknown as ChartObj
  }
  if (reference?.native)
    return composeTemplate(
      { canvasStyleData, componentData, canvasViewInfo, componentIds },
      plan,
      reference,
      id,
      columns,
      cell
    )
  const finish = <T extends NativeCanvasSnapshot & { componentIds: Record<string, string> }>(
    page: T
  ): T =>
    layout && reference ? finishReference(page, plan, reference, layout, id, appearance.dark) : page
  if (target === 'dataV' && design?.report) {
    return finish(
      composeScreenReport(
        plan,
        design.report,
        { componentData, canvasStyleData, canvasViewInfo, componentIds },
        id,
        appearance.dark,
        layout,
        reference
      )
    )
  }
  const positions =
    layout?.positions ??
    creationLayout(
      plan,
      target,
      canvasStyleData.width,
      canvasStyleData.height,
      options.columns ?? 18 * canvasStyleData.dashboard.matrixBase,
      options.gridCell,
      !reference
    )
  if (!positions) fail('layout_limit')
  const heading = positions.find(position => position.key === pageHeaderKey)
  const section = layout?.parts.get(pageHeaderKey)
  if (heading && section && reference) {
    componentData.unshift(
      referenceHeader(
        plan.name,
        id(pageHeaderKey),
        { componentData, canvasStyleData, canvasViewInfo, componentIds },
        section.part,
        heading,
        reference,
        appearance.dark,
        layout?.primary || layout?.sections?.some(section => section.group.frame.radial)
          ? undefined
          : plan.design?.asset
      )
    )
  } else if (heading) {
    const header = findNewComponentFromList('DeDecoration', 'DePageHeader', {
      value: canvasStyleData.dashboard.themeColor
    })
    header.id = id(pageHeaderKey)
    appearance.header(
      header,
      plan.name,
      positions.some(position => position.hero)
    )
    componentData.unshift(header)
  }
  const byId = new Map(componentData.map(c => [c.id, c]))
  for (const spec of plan.charts) {
    const layer = spec.slot?.overlay
    if (!layer) continue
    appearance.inset(
      byId.get(componentIds[spec.key])!.commonBackground,
      byId.get(componentIds[layer.host])!.commonBackground,
      layer.corner
    )
  }
  // On a summary made entirely of tall metrics, move short titles closer
  // to their values. Cap the inset for the same page at smaller widths.
  const metricSummary =
    target === 'dashboard' &&
    !reference &&
    plan.charts.length > 1 &&
    plan.charts.every(chart => chart.type === 'indicator' && chart.title?.length <= 8)
  const ordered = positions.map(
    ({ key, left, top, width, height, hero, compact, queryInput, ...grid }) => {
      const c = byId.get(componentIds[key])!
      Object.assign(c.style, { left, top, width, height })
      Object.assign(c, grid)
      const tight = compact && !reference
      if (queryInput && c.component === 'VQuery') {
        const query = canvasViewInfo[c.id] as unknown as ReturnType<typeof createQueryView>
        query.customStyle.component.queryConditionWidth = queryInput
      }
      if (tight && c.component === 'VQuery') {
        c.commonBackground.innerPadding = {
          mode: 'per_edge',
          top: 3,
          bottom: 3,
          left: 12,
          right: 12
        }
      }
      if (!plan.fontSize && c.component === 'UserView') {
        const view = canvasViewInfo[c.id]
        if (target === 'dashboard' && options.gridCell && options.columns && grid.sizeY) {
          sizeDashboardChart(
            view,
            width,
            height,
            canvasStyleData.scale,
            grid.sizeY,
            options.columns
          )
          if (view.type === 'indicator') {
            const lead =
              plan.design?.effects?.block === 'panorama' &&
              grid.y === 1 &&
              positions.some(p => p.key === pageHeaderKey && p.height === height)
            // Keep 108px for the number, title and gaps on a 960×540 viewport.
            const shortHeight = (grid.sizeY * 540) / (options.columns / 2)
            const tall = metricSummary && !lead && shortHeight >= 144 && width >= 224
            const inset = tall ? Math.min(32, Math.round((shortHeight - 108) / 2)) : 0
            if (tall && view.customStyle.text?.show)
              view.customStyle.text.fontSize = Math.max(view.customStyle.text.fontSize || 0, 24)
            c.commonBackground.innerPadding = {
              mode: 'per_edge',
              top: lead ? Math.min(60, Math.round(height * 0.16)) : inset || 6,
              bottom: lead ? Math.min(40, Math.round(height * 0.1)) : Math.round(inset / 2) || 2,
              left: 12,
              right: 12
            }
          }
        }
        if (hero) appearance.headlineMetric(view, c.commonBackground, height, width)
        else if (target === 'dataV' && view.type === 'indicator') {
          appearance.sizeScreenIndicator(view, c.commonBackground, height)
          if (tight && height < 100) {
            appearance.narrowChart(view, width)
            c.commonBackground.innerPadding = { mode: 'uniform', top: 5 }
          }
        } else if (
          (tight && (height <= 220 || width <= 320)) ||
          // A regular-size screen can still have a shallow plot after
          // several bands or a wrapped query. Keep space for the data.
          (target === 'dataV' &&
            !reference &&
            height <= 210 &&
            ['line', 'bar-horizontal', 'bar', 'bar-group'].includes(view.type))
        ) {
          appearance.narrowChart(view, width, true)
          if (c.commonBackground.innerPadding?.mode === 'uniform')
            c.commonBackground.innerPadding = {
              mode: 'per_edge',
              top: 3,
              bottom: 3,
              left: 6,
              right: 6
            }
        } else if (target === 'dataV' && width < 320) appearance.narrowChart(view, width)
      }
      return c
    }
  )
  return finish({ componentData: ordered, canvasStyleData, canvasViewInfo, componentIds })
}

// Assemble once, keeping the editor's resolution and the component identities of a pending page.
// Both the isolated preview and the editor consume this exact change.
export function prepareEditorPage(
  plan: AuthoringPlan,
  catalog: AuthoringDataset[],
  target: AuthoringCanvasType,
  current: NativeCanvasSnapshot,
  options: Pick<EditorChangeTarget, 'canvasId' | 'dashboardGrid' | 'gridCell'>,
  componentIds?: Record<string, string>,
  reference?: PageReference
): ReturnType<typeof prepareEditorChange> {
  if (options.canvasId !== 'canvas-main' || current.componentData.length) return fail('outdated')
  const page = materializePage(plan, catalog, target, {
    canvasStyleData: current.canvasStyleData,
    columns: options.dashboardGrid?.columns,
    gridCell: options.gridCell,
    componentIds,
    reference
  })
  if (target === 'dashboard') {
    const { dashboardGrid, gridCell } = options
    if (
      !gridCell ||
      !dashboardGrid ||
      !validDashboardGrid(page.componentData, dashboardGrid.columns)
    )
      return fail('invalid_layout')
    for (const item of page.componentData) syncShapeItemStyle(item, gridCell.width, gridCell.height)
    rememberVerifiedGrid(page.canvasStyleData, options.canvasId, page.componentData)
  }
  return {
    ...current,
    ...page,
    affectedIds: page.componentData.map(item => item.id),
    skippedIds: [],
    removedIds: [],
    calcIds: undefined,
    refresh: 'calcData'
  }
}

interface CanvasScope {
  items: NativeComponent[]
  container?: NativeComponent
  tab?: { componentData?: NativeComponent[] }
}
function visibleFilterMember(item: NativeComponent, type: AuthoringCanvasType) {
  return (
    item.isShow !== false &&
    item.category !== 'hidden' &&
    (type !== 'dashboard' || !item.dashboardHidden)
  )
}

function locateCanvas(
  items: NativeComponent[],
  canvasId: string,
  visibleFor?: AuthoringCanvasType
): CanvasScope | undefined {
  if (canvasId === 'canvas-main') return { items }
  for (const c of items) {
    if (
      c.isLock ||
      c.freeze ||
      c.isShow === false ||
      (visibleFor && !visibleFilterMember(c, visibleFor))
    )
      continue
    if (c.component === 'Group' && Array.isArray(c.propValue)) {
      if (canvasId === 'Group-' + c.id) return { items: c.propValue, container: c }
      const found = locateCanvas(c.propValue, canvasId, visibleFor)
      if (found) return found
    }
    if (['DeTabs', 'DeScreen'].includes(c.component) && Array.isArray(c.propValue)) {
      for (const tab of c.propValue) {
        if (tab.hidden) continue
        if (canvasId === c.id + '--' + tab.name)
          return { items: tab.componentData || [], container: c, tab }
        const found = locateCanvas(tab.componentData || [], canvasId, visibleFor)
        if (found) return found
      }
    }
  }
}

export function canvasItems(items: NativeComponent[], canvasId: string) {
  return locateCanvas(items, canvasId)?.items
}

export function filterTargetIds(
  canvas: NativeCanvasSnapshot,
  canvasId: string,
  type: AuthoringCanvasType
) {
  const members = locateCanvas(canvas.componentData, canvasId, type)?.items || []
  return new Set<string>(
    members
      .filter(item => {
        const view = canvas.canvasViewInfo[item.id]
        return (
          visibleFilterMember(item, type) &&
          isAuthoringDataChart(item, view) &&
          /^[1-9]\d*$/.test(String(view?.tableId))
        )
      })
      .map(item => String(item.id))
  )
}

export function canvasDesignBounds(canvas: NativeCanvasSnapshot, canvasId: string) {
  const parent = locateCanvas(canvas.componentData, canvasId)?.container
  if (!parent) return { width: canvas.canvasStyleData.width, height: canvas.canvasStyleData.height }
  return {
    width: parent.style.width,
    height: parent.style.height - (parent.style.showTabTitle ? 46 : 0)
  }
}

// Derive children from their saved proportional positions using the proposed container size.
// The mounted editor still has the previous DOM size while this preview is being prepared.
function resizeNativeChildren(parent: NativeComponent) {
  const tab = ['DeTabs', 'DeScreen'].includes(parent.component)
  if (parent.component !== 'Group' && !tab) return
  const bounds = {
    width: parent.style.width,
    height: parent.style.height - (tab && parent.style.showTabTitle ? 46 : 0)
  }
  const children: NativeComponent[] = tab
    ? parent.propValue.flatMap(page => page.componentData || [])
    : parent.propValue
  for (const child of children) {
    groupItemStyleAdaptor(child, bounds)
    resizeNativeChildren(child)
  }
}

function mergeAxis(previous: Axis[] = [], next: Axis[] = [], dates: Set<string>) {
  return next.map(field => {
    const old = previous.find(f => String(f.id) === String(field.id))
    if (!old) return field
    const merged = { ...old }
    if (field.summary !== undefined) merged.summary = field.summary
    const dateStyle = (field as Axis & { dateStyle?: string }).dateStyle
    if (dates.has(String(field.id)) && field.deType === 1 && dateStyle)
      Object.assign(merged, { dateStyle })
    if (field.formatterCfg?.type === 'value' || field.formatterCfg?.type === 'percent') {
      merged.formatterCfg = { ...merged.formatterCfg, ...field.formatterCfg }
      if (!field.formatterCfg.explicitUnitLanguage) delete merged.formatterCfg.explicitUnitLanguage
      if (!field.formatterCfg.sourceUnit) delete merged.formatterCfg.sourceUnit
      if (!field.formatterCfg.wholeCountTicks) delete merged.formatterCfg.wholeCountTicks
    }
    return merged
  })
}

export { dashboardLayerItems }

function canStyleChart(c: NativeComponent, views: NativeCanvasSnapshot['canvasViewInfo']) {
  return (
    isAuthoringDataChart(c, views[c.id]) &&
    !c.isLock &&
    !c.freeze &&
    !c.style.rotate &&
    c.isShow !== false
  )
}

export function describeDashboardGrid(
  items: NativeComponent[],
  views: NativeCanvasSnapshot['canvasViewInfo'],
  columns: number,
  native = false
): DashboardGrid {
  return {
    columns,
    items: items.map(c => ({
      id: String(c.id),
      x: c.x,
      y: c.y,
      sizeX: c.sizeX,
      sizeY: c.sizeY,
      movable: c.category !== 'hidden' && (native ? nativeEditable(c) : canStyleChart(c, views)),
      indicator: (views[c.id]?.type || c.innerType) === 'indicator'
    }))
  }
}

const sameGridPosition = (a: DashboardPlacement, b: DashboardPlacement) =>
  a.x === b.x && a.y === b.y && a.sizeX === b.sizeX && a.sizeY === b.sizeY

const gridKeys = ['x', 'y', 'sizeX', 'sizeY'] as const
function checkedGridRect(p: DashboardRectangle, columns: number): Rect {
  if (!validDashboardRect(p, columns)) return fail('invalid_layout')
  return { x: p.x, y: p.y, w: p.sizeX, h: p.sizeY }
}

function applyDashboardPlacements(
  items: NativeComponent[],
  grid: DashboardGrid,
  placements: DashboardPlacement[] | undefined,
  cell: { width: number; height: number }
) {
  if (
    !placements ||
    placements.length !== items.length ||
    placements.length !== grid.items.length ||
    !validDashboardGrid(placements, grid.columns)
  )
    return fail('invalid_layout')
  const original = new Map(grid.items.map(item => [item.id, item]))
  const elements = new Map(items.map(item => [String(item.id), item]))
  let moved = false
  for (const p of placements) {
    const before = original.get(p.id)
    const component = elements.get(p.id)
    if (!before || !component) return fail('invalid_layout')
    if (!sameGridPosition(before, p)) {
      if (!before.movable) return fail('invalid_layout')
      moved = true
      Object.assign(component, { x: p.x, y: p.y, sizeX: p.sizeX, sizeY: p.sizeY })
      syncShapeItemStyle(component, cell.width, cell.height)
    }
    original.delete(p.id)
  }
  return moved
}

// Test existing rectangle edges so inserting a component never moves its neighbours.
function freePosition(
  used: Rect[],
  w: number,
  h: number,
  low: number,
  width: number,
  height: number
) {
  const xs = [...new Set([low, ...used.map(r => r.x + r.w)])].sort((a, b) => a - b)
  const ys = [...new Set([low, ...used.map(r => r.y + r.h)])].sort((a, b) => a - b)
  for (const y of ys) {
    if (y < low || y + h > height + low) continue
    for (const x of xs) {
      if (x < low || x + w > width + low) continue
      const rect = { x, y, w, h }
      if (!used.some(other => overlaps(rect, other))) return rect
    }
  }
}
interface InsertionLayout {
  deferScreenLayout?: () => void
  placed: Set<string>
  pinned: Set<string>
  reserved: Rect[]
  removed: NativeComponent[]
  affected: Set<string>
}

// The compact single-chart preview and a native addComponent can both
// append the only plot in a new row. Fill that row without moving peers.
function fillNewPlotRow(component: NativeComponent, fixed: NativeComponent[], columns: number) {
  if (
    component.component === 'UserView' &&
    component.x === 1 &&
    fixed.some(c => c.innerType === 'DePageHeader' && c.sizeX === columns) &&
    fixed.every(c => c.y + c.sizeY <= component.y) &&
    [
      'bar',
      'bar-horizontal',
      'bar-group',
      'bar-stack',
      'line',
      'area',
      'table-info',
      'table-normal'
    ].includes(component.innerType)
  )
    component.sizeX = columns
}

// A single automatic filter on a generated dashboard belongs next to the
// summary, not below a scrolling stack of plots. Existing controls, pinned
// positions and locked siblings keep their current insertion policy.
function dashboardFilterPrefix(layer: NativeComponent[], columns: number, intent: InsertionLayout) {
  if (
    intent.removed.length ||
    intent.reserved.length ||
    intent.pinned.size ||
    layer.some(c => !nativeEditable(c) || c.category === 'hidden' || c.component === 'VQuery')
  )
    return
  const header = layer.find(
    c => c.innerType === 'DePageHeader' && c.y === 1 && c.x === 1 && c.sizeX === columns
  )
  if (!header) return
  const first = header.y + header.sizeY
  const cards = layer.filter(c => c.y === first && c.innerType === 'indicator')
  if (
    cards.length &&
    (cards.some(c => c.sizeY !== cards[0].sizeY) ||
      cards.reduce((sum, c) => sum + c.sizeX, 0) !== columns)
  )
    return
  return new Set([header, ...cards].map(c => String(c.id)))
}

// Reserve the first row; only push down neighbours intersecting the new rectangle
// or a displaced neighbour. Locked items retain their exact native geometry.
function reserveTopRow(
  layer: NativeComponent[],
  w: number,
  h: number,
  grid: { columns: number; cell: { width: number; height: number } },
  intent: InsertionLayout
) {
  const fixed = layer.filter(
    c =>
      !nativeEditable(c) ||
      c.category === 'hidden' ||
      intent.placed.has(String(c.id)) ||
      intent.pinned.has(String(c.id))
  )
  const occupied = [...intent.reserved, ...fixed.map(c => rectOf(c, 'dashboard'))]
  const reserved = fixed
    .filter(c => intent.placed.has(String(c.id)))
    .map(c => rectOf(c, 'dashboard'))
  const row = freePosition(reserved, w, h, 1, grid.columns, Number.MAX_SAFE_INTEGER)?.y
  if (!row) return fail('invalid_layout')
  const xs = [...new Set([1, ...occupied.map(r => r.x + r.w)])].sort((a, b) => a - b)
  const x = xs.find(
    x => x + w - 1 <= grid.columns && !occupied.some(r => overlaps(r, { x, y: row, w, h }))
  )
  if (x === undefined) return fail('invalid_layout')
  const at = { x, y: row, w, h }
  occupied.push(at)
  const movable = layer.filter(c => !fixed.includes(c)).sort((a, b) => a.y - b.y || a.x - b.x)
  for (const c of movable) {
    const rect = rectOf(c, 'dashboard')
    let conflicts: Rect[]
    while ((conflicts = occupied.filter(r => overlaps(r, rect))).length) {
      rect.y = Math.max(...conflicts.map(r => r.y + r.h))
      if (!Number.isSafeInteger(rect.y + rect.h)) return fail('invalid_layout')
    }
    if (c.y !== rect.y) {
      c.y = rect.y
      syncShapeItemStyle(c, grid.cell.width, grid.cell.height)
      intent.affected.add(String(c.id))
    }
    occupied.push(rect)
  }
  return at
}
// Only independent illustrations use this placement. Try an empty space, then a
// wide header or an editable row with enough spare width. Never cover a chart.
function screenIllustration(
  layer: NativeComponent[],
  bounds: { width: number; height: number },
  ratio: number,
  affected: Set<string>,
  bounded: boolean
): Rect {
  const visible = layer.filter(c => c.isShow !== false && c.category !== 'hidden')
  const content = visible.filter(
    c => !isScreenDecoration(c) || (c.component === 'Picture' && c.style.width < bounds.width)
  )
  const used = content.map(c => rectOf(c, 'dataV'))
  for (const fraction of ratio > 5 ? [0.92, 0.7, 0.5] : [0.34, 0.25, 0.18, 0.12]) {
    const w = Math.round(Math.min(bounds.width * fraction, bounds.height * 0.8 * ratio))
    const h = Math.max(1, Math.round(w / ratio))
    const center = {
      x: Math.round((bounds.width - w) / 2),
      y: Math.round((bounds.height - h) / 2),
      w,
      h
    }
    if (!used.some(other => overlaps(center, other))) return center
    const space = freePosition(used, w, h, 0, bounds.width, bounds.height)
    if (space) return space
  }
  for (const header of content) {
    if (header.innerType !== 'DePageHeader' || header.style.rotate || !nativeEditable(header))
      continue
    const r = rectOf(header, 'dataV')
    const gap = Math.max(6, Math.round(bounds.width / 120))
    const w = Math.floor(Math.min(r.w * 0.49, r.h * ratio))
    const h = Math.min(r.h, Math.round(w / ratio))
    const rest = r.w - w - gap
    const at = { x: r.x + r.w - w, y: r.y + Math.floor((r.h - h) / 2), w, h }
    if (
      rest <
        Math.max(
          bounds.width * 0.42,
          String(header.propValue.title || '').length * r.h * 0.34 + r.h
        ) ||
      w < 48 ||
      h < 24 ||
      at.x < 0 ||
      at.y < 0 ||
      at.x + w > bounds.width ||
      at.y + h > bounds.height ||
      content.some(c => c !== header && overlaps(at, rectOf(c, 'dataV')))
    )
      continue
    header.style.width = rest
    if (bounded) groupStyleRevert(header, bounds)
    affected.add(String(header.id))
    return at
  }
  // An already full screen without a title can share a regular row with the
  // picture. All changes stay on this draft and are part of the same undo.
  const scale = Math.min(2, bounds.width / 1920, bounds.height / 1080)
  const gap = Math.max(8, Math.round(16 * scale))
  const rows = new Map<number, NativeComponent[]>()
  for (const c of content) {
    if (c.component !== 'UserView' || c.style.rotate || !nativeEditable(c)) continue
    const row = rows.get(c.style.top) || []
    row.push(c)
    rows.set(c.style.top, row)
  }
  for (const row of rows.values()) {
    row.sort((a, b) => a.style.left - b.style.left)
    const first = rectOf(row[0], 'dataV')
    const last = rectOf(row.at(-1)!, 'dataV')
    const span = last.x + last.w - first.x
    if (
      span < bounds.width * 0.65 ||
      first.h < 64 ||
      first.x < 0 ||
      first.y < 0 ||
      first.x + span > bounds.width ||
      first.y + first.h > bounds.height ||
      row.some(c => c.style.height !== first.h) ||
      content.some(c => !row.includes(c) && overlaps({ ...first, w: span }, rectOf(c, 'dataV')))
    )
      continue
    const w = Math.floor(Math.min(span / (row.length + 1), span * 0.3, first.h * ratio))
    const h = Math.floor(w / ratio)
    if (w < 96 || h < 48) continue
    const rest = span - gap * row.length - w
    const remaining = row.reduce((total, c) => total + c.style.width, 0)
    if (remaining <= 0) continue
    const widths = row.map(c => Math.floor((c.style.width * rest) / remaining))
    if (
      widths.some(
        (width, i) =>
          width <
          (row[i].innerType === 'indicator'
            ? Math.max(168, Math.round(240 * scale))
            : Math.max(260, Math.round(400 * scale)))
      )
    )
      continue
    let x = first.x
    for (const [index, item] of row.entries()) {
      const width = index === row.length - 1 ? first.x + span - w - gap - x : widths[index]
      Object.assign(item.style, { left: x, width })
      if (bounded) groupStyleRevert(item, bounds)
      affected.add(String(item.id))
      x += width + gap
    }
    return { x, y: first.y + Math.floor((first.h - h) / 2), w, h }
  }
  return fail('screen_picture_space')
}

function positionAddedComponent(
  component: NativeComponent,
  layer: NativeComponent[],
  grid: { columns: number; cell: { width: number; height: number } } | undefined,
  bounds: { width: number; height: number },
  placement: NativeInsertionPlacement | undefined,
  intent: InsertionLayout,
  conditionCount?: number,
  illustrationRatio?: number,
  bounded = false
) {
  if (illustrationRatio && component.component === 'Picture') {
    component.style.adaptation = 'equiratio'
    if (!grid) {
      intent.affected.add(String(component.id))
      const at = screenIllustration(layer, bounds, illustrationRatio, intent.affected, bounded)
      Object.assign(component.style, { left: at.x, top: at.y, width: at.w, height: at.h })
      return
    }
    component.sizeX = illustrationRatio > 5 ? grid.columns : Math.ceil(grid.columns / 3)
    component.sizeY = Math.max(
      1,
      Math.round((component.sizeX * grid.cell.width) / grid.cell.height / illustrationRatio)
    )
  }
  const header = component.innerType === 'DePageHeader'
  const top = placement === 'top' || (header && typeof placement !== 'object') ? intent : undefined
  if (grid) {
    const query = component.component === 'VQuery'
    const width =
      query || header
        ? grid.columns
        : Math.min(
            grid.columns,
            Math.max(1, Math.round(Number(component.sizeX) || grid.columns / 2))
          )
    const minimum = query
      ? Math.max(3, Math.ceil((conditionCount ?? component.propValue.length) / 4) * 3)
      : 1
    let height = header
      ? Math.max(Math.ceil(grid.columns / 18), Math.ceil(66 / grid.cell.height))
      : Math.max(minimum, Math.round(Number(component.sizeY) || 14))
    if (top && query) {
      const freed = top.removed.find(
        c => c.x === 1 && c.y === 1 && c.sizeX === width && c.sizeY >= minimum && c.sizeY < height
      )
      if (freed) height = freed.sizeY
    }
    const at =
      typeof placement === 'object'
        ? checkedGridRect(placement, grid.columns)
        : top
        ? reserveTopRow(layer, width, height, grid, top)
        : freePosition(
            [...intent.reserved, ...layer.map(c => rectOf(c, 'dashboard'))],
            width,
            height,
            1,
            grid.columns,
            Number.MAX_SAFE_INTEGER
          )
    if (!at || !Number.isSafeInteger(at.y + at.h)) return fail('invalid_layout')
    Object.assign(component, { x: at.x, y: at.y, sizeX: at.w, sizeY: at.h })
    syncShapeItemStyle(component, grid.cell.width, grid.cell.height)
    return
  }
  const w = header ? bounds.width : Math.min(component.style.width, bounds.width)
  const h = header
    ? Math.round(bounds.height * 0.135)
    : Math.min(component.style.height, bounds.height)
  if (![w, h].every(v => Number.isFinite(v) && v > 0)) return fail('invalid_layout')
  const center = { x: (bounds.width - w) / 2, y: (bounds.height - h) / 2, w, h }
  const content = isScreenDecoration(component)
    ? []
    : layer.filter(c => c.isShow !== false && c.category !== 'hidden' && !isScreenDecoration(c))
  const used = content.map(c => rectOf(c, 'dataV'))
  // A provisional collision may only be passed to the layout specialist, never to the editor.
  const defer = (at: Rect) => {
    if (!intent.deferScreenLayout) return fail('invalid_layout')
    intent.deferScreenLayout()
    return at
  }
  if (top) {
    const reserved = content.filter(c => top.placed.has(String(c.id))).map(c => rectOf(c, 'dataV'))
    const y = freePosition(reserved, w, h, 0, bounds.width, bounds.height)?.y ?? 0
    const xs = [
      ...new Set([center.x, 0, bounds.width - w, ...used.flatMap(r => [r.x + r.w, r.x - w])])
    ]
      .filter(x => x >= 0 && x + w <= bounds.width)
      .sort((a, b) => Math.abs(a - center.x) - Math.abs(b - center.x))
    const x =
      xs.find(x => !used.some(r => overlaps(r, { x, y, w, h }))) ?? defer({ ...center, y }).x
    Object.assign(component.style, { left: x, top: y, width: w, height: h })
    return
  }
  const at = used.some(r => overlaps(r, center))
    ? freePosition(used, w, h, 0, bounds.width, bounds.height) || defer(center)
    : center
  Object.assign(component.style, { left: at.x, top: at.y, width: w, height: h })
}

export interface EditorChangeTarget {
  illustrationRatio?: number
  detachQueryTargets?: boolean
  inheritChartStyles?: boolean
  deferScreenLayout?: () => void
  action: 'add' | 'modify' | 'layout'
  selectedId?: string
  chartEditTarget?: string
  canvasId?: string
  dashboardGrid?: DashboardGrid
  gridCell?: { width: number; height: number }
  nativeEdit?: NativeEditContext
  insertions?: NativeInsertionSources
  nativeFields?: NativeFieldSources
  refinedQueryId?: string
}
export function prepareEditorChange(
  plan: AuthoringPlan,
  catalog: AuthoringDataset[],
  target: AuthoringCanvasType,
  current: NativeCanvasSnapshot,
  options: EditorChangeTarget
) {
  const result = {
    ...cloneDeep(current),
    componentIds: {} as Record<string, string>,
    affectedIds: [] as string[],
    skippedIds: [] as string[],
    removedIds: [] as string[],
    calcIds: undefined as string[] | undefined,
    refresh: 'renderChart' as 'calcData' | 'renderChart'
  }
  const canvasId = options.canvasId || 'canvas-main'
  const scope = locateCanvas(result.componentData, canvasId) ?? fail('spec_error')
  const items = scope.items
  const matchNewCard = (view: ChartObj) => {
    const peers = items
      .filter(
        item => item.canvasId === canvasId && item.isShow !== false && item.category !== 'hidden'
      )
      .map(item => current.canvasViewInfo[item.id])
    matchCardTypography(view, peers)
  }
  const rootStyle = result.canvasStyleData
  const bounded = target === 'dataV' && scope.container
  const style = bounded ? { ...rootStyle, ...canvasDesignBounds(result, canvasId) } : rootStyle
  const placeHere = (moving: NativeComponent[], fixed: NativeComponent[], layout: string) => {
    place(
      moving,
      fixed,
      target,
      style,
      layout,
      options.action === 'add' ? options.deferScreenLayout : undefined
    )
    if (bounded) moving.forEach(c => groupStyleRevert(c, style))
  }
  if (options.nativeEdit || options.action === 'layout') {
    let layer = target === 'dashboard' ? dashboardLayerItems(items, canvasId) : items
    if (options.nativeEdit) {
      if (!plan.changes) return fail('invalid_layout')
      if (options.chartEditTarget) {
        const id = options.chartEditTarget
        const context = options.nativeEdit
        const component = layer.find(item => String(item.id) === id)
        const invalid = () => fail('invalid_layout')
        if (
          options.action !== 'modify' ||
          id !== options.selectedId ||
          context.items.length !== 1 ||
          context.items[0].id !== id ||
          component?.component !== 'UserView' ||
          !nativeEditable(component) ||
          !result.canvasViewInfo[id]?.tableId ||
          !plan.changes.length
        )
          return invalid()
        for (const change of plan.changes) {
          if (change.id !== id) return invalid()
          if (change.op === 'reviseChart' && change.scope === 'canvasViewInfo') continue
          if (change.op !== 'set' || !Object.keys(change.values).length) return invalid()
          for (const path of Object.keys(change.values)) {
            if (
              change.scope === 'canvasViewInfo' &&
              ![
                '/tableId',
                '/linkages',
                '/linkageActive',
                '/jumps',
                '/jumpActive',
                '/outerParams',
                '/pivotFormulas'
              ].includes(path)
            )
              continue
            if (
              change.scope === 'componentData' &&
              (path === '/name' ||
                path.startsWith('/commonBackground/') ||
                (path.startsWith('/style/') &&
                  ![
                    '/style/left',
                    '/style/top',
                    '/style/height',
                    '/style/width',
                    '/style/rotate'
                  ].includes(path)))
            )
              continue
            return invalid()
          }
        }
        // This proposal owns only the selected native chart. The surrounding dashboard's layout
        // is intentionally absent from its receipt, so no placements or sibling state are replayed.
        const { affected, resized, calc } = applyNativeFields(
          result,
          [component],
          context,
          plan.changes,
          invalid,
          options.nativeFields
        )
        if (resized.size || [...affected].some(changed => changed !== id)) return invalid()
        result.affectedIds = [...affected]
        result.calcIds = [...calc]
        if (calc.size) result.refresh = 'calcData'
        return result
      }
      if (plan.changes.some(change => change.op === 'reviseChart')) return fail('invalid_layout')
      const additions = plan.changes.filter(
        (change): change is Extract<NativeEditChange, { op: 'addQuery' | 'addComponent' }> =>
          change.op === 'addQuery' || change.op === 'addComponent'
      )
      const deletes = plan.changes.filter(
        (c): c is Extract<NativeEditChange, { op: 'delete' }> => c.op === 'delete'
      )
      const deleted = new Set(deletes.map(c => c.id))
      if (
        deleted.size !== deletes.length ||
        deletes.some(
          c =>
            c.scope !== 'componentData' ||
            c.values != null ||
            !options.nativeEdit.items.some(item => item.id === c.id)
        ) ||
        plan.changes.some(
          c =>
            c.op !== 'delete' &&
            (deleted.has(c.id) || (c.op === 'reorder' && deleted.has(c.relativeTo)))
        ) ||
        additions.some(c => {
          const placement = c.values['/placement']
          if (placement === undefined) return deleted.size > 0
          if (placement === 'top' || placement === 'auto') return false
          return (
            target !== 'dashboard' ||
            !placement ||
            typeof placement !== 'object' ||
            Object.keys(placement).length !== gridKeys.length ||
            !gridKeys.every(key => Object.hasOwn(placement, key))
          )
        })
      )
        return fail('invalid_layout')
      const removal = removeNativeComponents(
        result,
        items,
        deleted,
        () => fail('invalid_layout'),
        options.detachQueryTargets
      )
      result.removedIds = [...removal.removedIds]
      layer = target === 'dashboard' ? dashboardLayerItems(items, canvasId) : items
      const { affected, resized, calc } = applyNativeFields(
        result,
        items,
        options.nativeEdit,
        plan.changes.filter(
          change =>
            change.op !== 'delete' && change.op !== 'addQuery' && change.op !== 'addComponent'
        ),
        () => fail('invalid_layout'),
        options.nativeFields,
        options.refinedQueryId
      )
      for (const id of deleted) affected.add(id)
      for (const id of removal.refresh) {
        if (result.canvasViewInfo[id]) {
          affected.add(id)
          calc.add(id)
        } else if (items.some(item => String(item.id) === id && item.component === 'VQuery'))
          affected.add(id)
      }
      const bounds = canvasDesignBounds(result, canvasId)
      const requestedPositions = new Set(
        plan.changes.flatMap(change =>
          change.op === 'set' &&
          change.scope === 'componentData' &&
          change.id &&
          gridKeys.some(key => Object.hasOwn(change.values, '/' + key))
            ? [change.id]
            : []
        )
      )
      let gridMoved = false
      let insertionGrid: Parameters<typeof positionAddedComponent>[2]
      if (target === 'dashboard') {
        if (!options.dashboardGrid || !options.gridCell) return fail('invalid_layout')
        const placements = layer.map(c => ({
          id: String(c.id),
          x: c.x,
          y: c.y,
          sizeX: c.sizeX,
          sizeY: c.sizeY
        }))
        const originalBase = Number(current.canvasStyleData.dashboard?.matrixBase) || 4
        const finalBase = Number(rootStyle.dashboard?.matrixBase) || 4
        // The live editor's column count also bounds a historical template's grid.
        // A narrower saved template must fit before its candidate is shown.
        const initialGrid = {
          ...options.dashboardGrid,
          items: options.dashboardGrid.items.filter(i => !deleted.has(i.id))
        }
        const grid =
          finalBase === originalBase
            ? initialGrid
            : {
                ...initialGrid,
                columns: Math.min(options.dashboardGrid.columns, 18 * finalBase)
              }
        if (!Number.isSafeInteger(grid.columns) || grid.columns < 1) return fail('invalid_layout')
        insertionGrid = { columns: grid.columns, cell: options.gridCell }
        gridMoved = applyDashboardPlacements(layer, grid, placements, options.gridCell)
      } else {
        const canvasResized =
          bounds.width !== options.nativeEdit.width || bounds.height !== options.nativeEdit.height
        for (const component of layer) {
          if (!canvasResized && !resized.has(String(component.id))) continue
          const { left, top, width, height } = component.style
          if (
            ![left, top, width, height].every(Number.isFinite) ||
            left < 0 ||
            top < 0 ||
            width <= 0 ||
            height <= 0 ||
            left + width > bounds.width ||
            top + height > bounds.height
          )
            return fail('invalid_layout')
          if (bounded && resized.has(String(component.id))) groupStyleRevert(component, bounds)
          if (resized.has(String(component.id))) resizeNativeChildren(component)
        }
      }
      if (additions.length) {
        const allowedTargets = filterTargetIds(result, canvasId, target)
        const values = additions.flatMap(change =>
          change.op === 'addComponent' ? [change.values] : []
        )
        const sources = options.insertions
        if (values.length && !sources) return fail('invalid_layout')
        const copied =
          sources &&
          copyNativeInsertions(values, sources, result, canvasId, insertionGrid?.columns || 72)
        const layout: InsertionLayout = {
          deferScreenLayout: options.deferScreenLayout,
          placed: new Set(),
          pinned: new Set([
            ...requestedPositions,
            ...(options.dashboardGrid?.items.filter(item => !item.movable).map(item => item.id) ||
              [])
          ]),
          reserved: [],
          removed: removal.removed,
          affected
        }
        if (insertionGrid) {
          // Keep exact rectangles available even when an automatic insertion appears first in the same proposal.
          const occupied = layer.map(c => rectOf(c, 'dashboard'))
          for (const addition of additions) {
            const placement = addition.values['/placement']
            if (typeof placement !== 'object') continue
            const rect = checkedGridRect(placement, insertionGrid.columns)
            if (occupied.some(other => overlaps(rect, other))) return fail('invalid_layout')
            occupied.push(rect)
            layout.reserved.push(rect)
          }
        }
        const newChartFields: { id: string; datasetId: string; fields: Field[] }[] = []
        const deferredQueries: { component: NativeComponent; rows: unknown[] }[] = []
        for (const change of additions) {
          if (change.id != null || change.scope !== 'componentData') return fail('invalid_layout')
          let component: NativeComponent
          if (change.op === 'addQuery') {
            if (
              Object.keys(change.values).some(
                k => !['/conditions', '/placement', '/name', '/includeNewCharts'].includes(k)
              ) ||
              ('/includeNewCharts' in change.values &&
                change.values['/includeNewCharts'] !== true) ||
              !Array.isArray(change.values['/conditions'])
            )
              return fail('invalid_layout')
            component = newQueryComponent(rootStyle, guid(), canvasId)
            if ('/name' in change.values) {
              const name = change.values['/name']
              if (typeof name !== 'string' || !name.trim() || name.length > 100)
                return fail('invalid_layout')
              component.name = name
            }
            if (change.values['/includeNewCharts'])
              deferredQueries.push({ component, rows: change.values['/conditions'] })
            else
              replaceQueryConditions(
                component,
                change.values['/conditions'],
                result,
                options.nativeFields?.queries,
                () => fail('invalid_layout'),
                allowedTargets
              )
            const queryView = createQueryView(
              component,
              rootStyle.component.filterStyle,
              component.name
            )
            initializeQueryActions(queryView.customStyle.component)
            result.canvasViewInfo[component.id] = queryView as unknown as ChartObj
            adaptComponentTheme(component, rootStyle, result.canvasViewInfo, target)
          } else {
            component =
              copied?.get(change.values) ||
              createNativeInsertion(
                change.values,
                result,
                canvasId,
                sources!,
                current.canvasViewInfo
              )
            const binding = change.values['/bindings']
            const view = result.canvasViewInfo[component.id]
            if (change.values['/material'] && view?.type === 'indicator') matchNewCard(view)
            if (
              binding &&
              sources &&
              component.state === 'ready' &&
              isAuthoringDataChart(component, view) &&
              String(view?.tableId) === binding.datasetId
            ) {
              const fields = insertionDatasetFields(sources, binding.datasetId, component.innerType)
              if (fields)
                newChartFields.push({
                  id: String(component.id),
                  datasetId: binding.datasetId,
                  fields
                })
            }
          }
          let placement = change.values['/placement']
          if (
            change.op === 'addQuery' &&
            plan.changes.length === 1 &&
            insertionGrid &&
            (placement === 'auto' || placement === undefined)
          ) {
            const prefix = dashboardFilterPrefix(layer, insertionGrid.columns, layout)
            if (prefix) {
              layout.placed = prefix
              placement = 'top'
            }
          }
          positionAddedComponent(
            component,
            layer,
            insertionGrid,
            bounds,
            placement,
            layout,
            change.op === 'addQuery' ? change.values['/conditions'].length : undefined,
            options.illustrationRatio,
            bounded
          )
          if (
            insertionGrid &&
            plan.changes.length === 1 &&
            change.op === 'addComponent' &&
            (placement === undefined || placement === 'auto')
          ) {
            const width = component.sizeX
            fillNewPlotRow(component, layer, insertionGrid.columns)
            if (component.sizeX !== width)
              syncShapeItemStyle(component, insertionGrid.cell.width, insertionGrid.cell.height)
          }
          if (placement === 'top' || component.innerType === 'DePageHeader')
            layout.placed.add(String(component.id))
          if (typeof placement === 'object') layout.pinned.add(String(component.id))
          if (bounded) groupStyleRevert(component, bounds)
          if (target === 'dataV') resizeNativeChildren(component)
          items.push(component)
          if (layer !== items) layer.push(component)
          affected.add(component.id)
        }
        if (scope.tab && !scope.tab.componentData) scope.tab.componentData = items
        if (options.inheritChartStyles)
          inheritAddedChartStyles(
            result,
            target,
            new Set(newChartFields.map(chart => chart.id)),
            result.removedIds.length ? current : undefined
          )
        if (deferredQueries.length) {
          const ready = filterTargetIds(result, canvasId, target)
          const charts = newChartFields.filter(chart => ready.has(chart.id))
          const sources = new Map(options.nativeFields?.queries)
          const invalid = () => fail('invalid_layout')
          for (const { component, rows } of deferredQueries) {
            const conditions = includeNewQueryTargets(rows, charts, sources, invalid)
            replaceQueryConditions(component, conditions, result, sources, invalid, ready)
          }
        }
      }
      // Appending a date range can wrap the entire button group even when the
      // original query has not moved. Only a verified arrangement may displace siblings.
      if (options.deferScreenLayout) {
        const changedQueries = new Set(
          plan.changes.flatMap(change =>
            change.op === 'set' &&
            change.scope === 'componentData' &&
            change.id &&
            Object.hasOwn(change.values, '/conditions')
              ? [change.id]
              : []
          )
        )
        for (const component of layer) {
          const id = String(component.id)
          if (
            component.component !== 'VQuery' ||
            !affected.has(id) ||
            (!changedQueries.has(id) && !additions.some(change => change.op === 'addQuery'))
          )
            continue
          const space = querySpace(
            result,
            component,
            insertionGrid?.columns ?? 72,
            insertionGrid ? undefined : bounds.width
          )
          const height = insertionGrid ? component.sizeY : component.style.height
          if (space && space.queryMinHeight > height) {
            options.deferScreenLayout()
            break
          }
        }
      }
      if (insertionGrid && (gridMoved || deleted.size || additions.length)) {
        // Signed positions and new components are already in place and serve as fixed supports.
        if (deleted.size && plan.deletionMovableIds?.length) {
          const authorized = new Set(plan.deletionMovableIds)
          const movable = new Set(
            options.dashboardGrid.items
              .filter(i => i.movable && authorized.has(i.id) && !requestedPositions.has(i.id))
              .map(i => i.id)
          )
          for (const item of layer) {
            if (!nativeEditable(item) || item.category === 'hidden') movable.delete(String(item.id))
          }
          const rows = dashboardRemovalRows(layer, removal.removed, movable)
          for (const item of layer) {
            const id = String(item.id)
            const y = rows.get(id)
            if (y === undefined) continue
            item.y = y
            syncShapeItemStyle(item, insertionGrid.cell.width, insertionGrid.cell.height)
            affected.add(id)
          }
        }
        if (!validDashboardGrid(layer, insertionGrid.columns)) return fail('invalid_layout')
        rememberVerifiedGrid(rootStyle, canvasId, layer)
      }
      for (const id of changedQueryFilters(current, result, target).keys()) {
        if (!current.canvasViewInfo[id] || !result.canvasViewInfo[id]) continue
        affected.add(id)
        calc.add(id)
      }
      result.calcIds = [...calc]
      if (calc.size) result.refresh = 'calcData'
      result.affectedIds = [...affected]
      return result
    }
    const movable = layer.filter(c => canStyleChart(c, result.canvasViewInfo))
    const fixed = layer.filter(c => !movable.includes(c))
    result.skippedIds.push(...fixed.map(c => c.id))
    if (target === 'dashboard') {
      if (!options.dashboardGrid || !options.gridCell) return fail('invalid_layout')
      if (
        applyDashboardPlacements(layer, options.dashboardGrid, plan.placements, options.gridCell)
      ) {
        rememberVerifiedGrid(rootStyle, canvasId, layer)
      }
    } else if (plan.layout && plan.layout !== 'keep') {
      placeHere(movable, fixed, plan.layout)
    }
    const theme = themeColors[plan.theme as keyof typeof themeColors]
    if (theme && canvasId === 'canvas-main') {
      style.backgroundColor = theme.bg
      if (target === 'dashboard') style.backgroundColorSelect = true
    }
    for (const c of movable) {
      const view = result.canvasViewInfo[c.id]
      if (view) {
        styleChart(view, c, plan.theme, plan.fontSize, target === 'dashboard')
        if (target === 'dashboard' && theme) {
          if (c.commonBackground && !c.commonBackground.backgroundImageEnable)
            c.commonBackground.backgroundColorSelect = true
          if (
            view.type === 'indicator' &&
            view.customAttr?.indicator &&
            !view.senior?.threshold?.enable
          ) {
            view.customAttr.indicator.color = theme.colors[0]
            view.customAttr.indicator.suffixColor = theme.colors[0]
          }
        }
      }
    }
    result.affectedIds = movable
      .filter(
        c =>
          !isEqual(
            c,
            canvasItems(current.componentData, canvasId)?.find(v => v.id === c.id)
          ) || !isEqual(result.canvasViewInfo[c.id], current.canvasViewInfo[c.id])
      )
      .map(c => c.id)
    return result
  }
  if (plan.charts.length !== 1) fail('invalid_chart')
  const spec = plan.charts[0]
  const ds = catalog.find(ds => ds.id === spec.datasetId) ?? fail('invalid_chart', spec.title)
  const old = options.action === 'modify' ? items.find(c => c.id === options.selectedId) : undefined
  if (
    options.action === 'modify' &&
    (!old ||
      !isAuthoringDataChart(old, result.canvasViewInfo[old.id]) ||
      old.isLock ||
      old.freeze ||
      String(result.canvasViewInfo[old.id]?.tableId) !== ds.id)
  )
    fail('invalid_chart', spec.title)
  const id = old?.id || guid()
  const { component, view } = buildChart(
    spec,
    ds,
    id,
    style,
    old && result.canvasViewInfo[old.id].type
  )
  result.componentIds[spec.key] = id
  if (!old) {
    styleChart(view, component, plan.theme, plan.fontSize)
    initializeChartPresentation(view)
    const picture = plan.design?.cardImages?.[spec.key]
    if (picture) {
      Object.assign(component.commonBackground, materialBackground(picture.reference))
      if (!plan.fontSize) matchNewCard(view)
    }
    component.canvasId = canvasId
    const fixed =
      target === 'dashboard'
        ? dashboardLayerItems(items, canvasId)
        : items.filter(
            item => item.isShow !== false && item.category !== 'hidden' && !isScreenDecoration(item)
          )
    placeHere([component], fixed, 'keep')
    if (target === 'dashboard') {
      const layer = [...fixed, component]
      const columns =
        options.dashboardGrid?.columns ?? 18 * (Number(rootStyle.dashboard?.matrixBase) || 4)
      fillNewPlotRow(component, fixed, columns)
      if (!validDashboardGrid(layer, columns)) return fail('invalid_layout')
      if (options.gridCell)
        syncShapeItemStyle(component, options.gridCell.width, options.gridCell.height)
      rememberVerifiedGrid(rootStyle, canvasId, layer)
    }
    items.push(component)
    result.canvasViewInfo[id] = view
    result.refresh = 'calcData'
  } else {
    const before = result.canvasViewInfo[id]
    const wasType = before.type
    if (wasType !== view.type) {
      // Preserve user settings, including conditional styles and native interactions.
      Object.assign(before, {
        type: view.type,
        render: view.render,
        customAttr: defaultsDeep(cloneDeep(before.customAttr), view.customAttr),
        customStyle: defaultsDeep(cloneDeep(before.customStyle), view.customStyle)
      })
    }
    const keys = ['xAxis', 'xAxisExt', 'extBubble', 'yAxis', 'yAxisExt'] as const
    const dates = new Set(spec.dimensions.filter(d => d.dateStyle).map(d => d.fieldId))
    const priorMetrics = new Map(
      (['yAxis', 'yAxisExt'] as const).flatMap(key =>
        (before[key] || []).map(field => [field.id + '-' + key, field.formatterCfg] as const)
      )
    )
    for (const key of keys) {
      const merged = mergeAxis(before[key], view[key], dates)
      if (!isEqual(merged, before[key] || [])) {
        const queryBinding = (fields: Axis[]) =>
          fields?.map(f => [f.id, f.summary, (f as Axis & { dateStyle?: string }).dateStyle])
        if (!isEqual(queryBinding(before[key]), queryBinding(merged))) result.refresh = 'calcData'
        before[key] = merged
      }
    }
    const changedFields = new Set(
      (['yAxis', 'yAxisExt'] as const).flatMap(key =>
        (before[key] || []).filter(
          field => !isEqual(priorMetrics.get(field.id + '-' + key), field.formatterCfg)
        )
      )
    )
    if (wasType !== view.type) {
      adaptAuthoringLabelPosition(before)
      applyMetricFormats(before)
    } else if (changedFields.size) applyMetricFormats(before, changedFields)
    if (spec.filters?.length && !isEqual(before.customFilter, view.customFilter)) {
      // Existing filter trees can contain OR and nested rules; grouping preserves their logic.
      const prior = before.customFilter as { items?: unknown[] }
      before.customFilter = prior?.items?.length
        ? {
            logic: 'and',
            items: [
              { type: 'tree', subTree: prior },
              ...(view.customFilter as { items: unknown[] }).items
            ]
          }
        : view.customFilter
      result.refresh = 'calcData'
    }
    Object.assign(old, {
      name: spec.title,
      label: spec.title,
      state: 'ready',
      innerType: view.type,
      render: view.render
    })
    before.title = spec.title
    styleChart(before, old, plan.theme, plan.fontSize)
    if (wasType !== view.type) result.refresh = 'calcData'
  }
  result.affectedIds.push(id)
  return result
}
