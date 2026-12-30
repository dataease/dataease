import { cloneDeep, get, isEqual, set } from 'lodash-es'
import { getComponentRotatedStyle } from '@/utils/style'
import { useI18n } from '@/hooks/web/useI18n'
import {
  authoringAxisNames,
  type AuthoringCanvasType,
  type AuthoringCheckFinding,
  type AuthoringCheckLayout,
  type AuthoringLayoutSuggestion,
  type AuthoringPlan,
  type AuthoringReadingSuggestion,
  type AuthoringDataset
} from '@/api/visualization/authoringTypes'
import chartViewManager from '@/views/chart/components/js/panel'
import { getChartAxisErrors } from '@/views/chart/components/js/panel/common/axis'
import { forEachCanvasComponent } from '@/utils/canvasComponentTree'
import { formatterItem } from '@/views/chart/components/js/formatter'
import { bindEditedTooltipSeries } from '@/views/chart/components/editor/util/tooltipSeries'
import { authoringUnit, isAuthoringDataChart, type NativeCanvasSnapshot } from './nativeCanvas'
import { inspectableComponents, inspectionWrites, type InspectionLocation } from './inspectionPeers'
import {
  inspectionPeerGroups,
  inspectPeerLayout,
  validPeerLayout,
  syncPeerPosition
} from './inspectionPeerLayout'
import { inspectAxisUnits } from './inspectionAxisUnits'
import {
  applyInspectionLayout,
  buildInspectionLayout,
  modelLayoutCandidates,
  validInspectionLayout
} from './inspectionLayoutReview'
import { inspectPeerStyle, selectedStylesMatch } from './inspectionPeerStyle'
import {
  applyInspectionPalette,
  genericInspectionTitle,
  hasInspectionTitle,
  inferInspectionTitle,
  inspectionPaletteRepair,
  inspectionPaletteSwatches
} from './inspectionChartRepairs'
import type { InspectionDifferenceRow } from './inspectionPeers'
export { inspectableComponents } from './inspectionPeers'

import { alternativeLayouts, type Issue } from './inspectionFinding'
export type { Issue } from './inspectionFinding'

type Item = NativeCanvasSnapshot['componentData'][number]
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
  catalog?: AuthoringDataset[],
  stylePeerGroups?: AuthoringPlan['stylePeerGroups']
): (Issue & { reason: AuthoringCheckFinding['reason'] })[] {
  const issues: (Issue & { reason: AuthoringCheckFinding['reason'] })[] = []
  const targets = queryTargets(canvas)
  const locations = inspectableComponents(canvas, type)
  for (const location of locations) {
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
    if (genericInspectionTitle(view.title)) {
      const suggestedTitle = inferInspectionTitle(view, c, catalog)
      if (suggestedTitle)
        issues.push({
          ...at,
          kind: 'recommended',
          reason: 'title',
          suggestedTitle,
          fix: locked ? undefined : 'title'
        })
    }
    const palette = !c.isPlugin && inspectionPaletteRepair(view)
    if (palette)
      issues.push({
        ...at,
        kind: 'recommended',
        reason: 'colors',
        ...palette,
        fix: locked ? undefined : 'palette'
      })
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
  const groups = inspectionPeerGroups(canvas, type, locations)
  const comparisons = [
    ...inspectAxisUnits(canvas, type, locations),
    ...inspectPeerStyle(canvas, type, locations, stylePeerGroups),
    ...inspectPeerLayout(canvas, type, groups, locations)
  ]
  for (const { target, differences } of comparisons) {
    const id = String(target.item.id)
    const title = String(
      canvas.canvasViewInfo[id]?.title || target.item.name || target.item.component
    )
    for (const peer of differences) {
      issues.push({
        id,
        title,
        kind: 'recommended',
        reason: peer.unit
          ? 'peerAxisUnit'
          : peer.position
          ? 'peerAlignment'
          : peer.comparisonOnly
          ? 'peerStyleDifference'
          : 'peerStyle',
        peer,
        canvasType: type,
        canvasId: target.canvasId,
        layerNames: target.layerNames,
        locked: target.locked,
        fix: target.locked || peer.manual ? undefined : 'peer'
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

export function withReviewedTitles(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  rules: Issue[],
  suggestions: AuthoringReadingSuggestion[] = []
): Issue[] {
  const titles = suggestions.filter(
    note => (note.basis === 'visibleTitle' || note.basis === 'title') && note.suggestedTitle
  )
  if (!titles.length) return rules
  const locations = new Map(
    inspectableComponents(canvas, type).map(loc => [String(loc.item.id), loc])
  )
  const issues = [...rules]
  for (const note of titles) {
    const id = note.componentId
    const at = locations.get(id)
    const view = canvas.canvasViewInfo[id]
    const proposed = note.suggestedTitle.trim()
    if (
      !at ||
      !view ||
      !hasInspectionTitle(view, at.item) ||
      !proposed ||
      proposed.length > 100 ||
      proposed === view.title?.trim()
    )
      continue
    const issue: Issue = {
      kind: 'recommended',
      reason: 'title',
      id,
      title: view.title,
      suggestedTitle: proposed,
      fix: at.locked ? undefined : 'title',
      locked: at.locked,
      canvasType: type,
      canvasId: at.canvasId,
      layerNames: at.layerNames
    }
    const index = issues.findIndex(entry => entry.id === id && entry.reason === 'title')
    if (index < 0) issues.push(issue)
    else issues[index] = issue
  }
  return issues
}

export function modelLayoutIssues(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  review: AuthoringCheckLayout | undefined,
  suggestions: AuthoringLayoutSuggestion[] = [],
  verifiedGridIds: string[] = []
): Issue[] {
  if (!review || (!suggestions.length && !verifiedGridIds.length)) return []
  const proposed = new Map(suggestions.map(s => [s.candidateId, s]))
  // Whole-page inspections also show measured grid gaps that the server verified for this
  // resource. A focused conversation only shows options actually recommended for that question.
  const verified =
    type === 'dashboard'
      ? verifiedGridIds.filter(id =>
          review.candidates.some(c => c.id === id && c.kind === 'fillGrid')
        )
      : []
  const candidates = Array.from(new Set([...verified, ...proposed.keys()]))
    .map(key => review.candidates.find(c => c.id === key))
    .filter((candidate): candidate is NonNullable<typeof candidate> => !!candidate)
  return layoutIssues(canvas, type, review.layers, candidates, proposed).slice(0, 8)
}

/** Run after the model responds, and again against the current draft when applying. */
export function reviewedLayoutIssues(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  plan: AuthoringPlan | undefined,
  includeGridChecks: boolean,
  requestLayout: AuthoringCheckLayout | undefined
): Issue[] {
  if (!plan || !requestLayout) return []
  const spatialFocus = plan.checkFocus === 'all' || plan.checkFocus === 'layout'
  const sourceIds = requestLayout.layers.flatMap(layer => layer.items.map(rect => rect.id))
  if (!requestLayout.modelFirst) {
    // Older sessions signed candidate IDs. Require the same original geometry and placements.
    const review = buildInspectionLayout(canvas, type, new Set(sourceIds))
    if (!isEqual(review.layers, requestLayout.layers)) return []
    review.candidates = review.candidates.filter(candidate =>
      requestLayout.candidates.some(original => isEqual(candidate, original))
    )
    return modelLayoutIssues(
      canvas,
      type,
      review,
      plan.layoutSuggestions,
      includeGridChecks && spatialFocus ? plan.verifiedGridCandidateIds : undefined
    )
  }

  if (!spatialFocus || !plan.verifiedLayoutComponentIds?.length) return []
  const observed = new Set(
    (plan.readingSuggestions || [])
      .filter(note => note.basis === 'layoutGeometry')
      .map(note => note.componentId)
  )
  const suggestions = plan.layoutSuggestions || []
  if (!suggestions.length && !observed.size && !(includeGridChecks && type === 'dashboard'))
    return []
  const authorized = new Set(plan.verifiedLayoutComponentIds)
  const inputLayers = requestLayout.layers.filter(layer =>
    layer.items.every(rect => authorized.has(rect.id))
  )
  const allowed = new Set(inputLayers.flatMap(layer => layer.items.map(rect => rect.id)))
  const review = buildInspectionLayout(
    canvas,
    type,
    allowed,
    includeGridChecks ? undefined : observed,
    true
  )
  // Viewport rows and writable IDs describe how the model may use an input layer.
  // Current geometry is measured independently and must still match that exact layer.
  const stableLayers = inputLayers.filter(({ unit, width, height, items }) =>
    review.layers.some(layer => isEqual(layer, { unit, width, height, items }))
  )
  const stableIds = new Set(stableLayers.flatMap(layer => layer.items.map(rect => rect.id)))
  const candidates = review.candidates.filter(candidate => {
    if (
      !candidate.references.every(id => stableIds.has(id)) ||
      !candidate.placements.every(rect => stableIds.has(rect.id))
    )
      return false
    // The model identified components, not a particular fix. A targeted request may
    // reference neighboring cards but must not move components outside its observations.
    if (includeGridChecks) {
      return (
        (type === 'dashboard' && candidate.kind === 'fillGrid') ||
        candidate.placements.some(rect => observed.has(rect.id))
      )
    }
    return candidate.placements.every(rect => observed.has(rect.id))
  })
  const proposed = modelLayoutCandidates(canvas, type, stableLayers, suggestions)
  const model = layoutIssues(
    canvas,
    type,
    stableLayers,
    proposed,
    new Map(suggestions.map(s => [s.candidateId, s]))
  )
  const local = layoutIssues(canvas, type, stableLayers, candidates)
  return [...model, ...local.filter(issue => !model.some(m => alternativeLayouts(m, issue)))].slice(
    0,
    8
  )
}

function layoutIssues(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  reviewedLayers: AuthoringCheckLayout['layers'],
  candidates: AuthoringCheckLayout['candidates'],
  proposed?: Map<string, AuthoringLayoutSuggestion>
): Issue[] {
  if (!candidates.length) return []
  const locations = new Map(
    inspectableComponents(canvas, type).map(loc => [String(loc.item.id), loc])
  )
  const layers = new Map(
    reviewedLayers.flatMap(layer => layer.items.map(rect => [rect.id, layer] as const))
  )
  const issues: Issue[] = []
  for (const candidate of candidates) {
    if (!candidate.placements.length) continue
    const suggestion = proposed?.get(candidate.id)
    const id = candidate.placements[0].id
    const location = locations.get(id)
    const layer = layers.get(id)
    if (
      !location ||
      !layer ||
      !candidate.placements.every(
        p =>
          layers.get(p.id) === layer &&
          locations.get(p.id)?.canvasId === location.canvasId &&
          !locations.get(p.id)?.locked
      )
    )
      continue
    const grid = layer.unit === 'grid'
    const before = candidate.placements.map(p => layer.items.find(r => r.id === p.id)!)
    let rightGap: NonNullable<Issue['layout']>['rightGap']
    if (grid && candidate.kind === 'fillGrid') {
      const edge = candidate.placements.find(p => p.x + p.w === layer.width)
      if (edge) {
        const band = layer.items.filter(r => r.y < edge.y + edge.h && r.y + r.h > edge.y)
        const previousEnd = Math.max(0, ...band.map(r => r.x + r.w))
        const columns = layer.width - Math.max(edge.x, previousEnd)
        if (columns > 0)
          rightGap = { id: edge.id, startRow: edge.y + 1, endRow: edge.y + edge.h, columns }
      }
    }
    issues.push({
      kind: 'recommended',
      reason: 'modelLayout',
      fix: 'layout',
      id,
      canvasId: location.canvasId,
      canvasType: type,
      layerNames: location.layerNames,
      layout: {
        candidate,
        before,
        suggestion,
        rightGap,
        grid
      }
    })
  }
  return issues
}

export function fixSelectedIssues(
  canvas: NativeCanvasSnapshot,
  chosen: Issue[],
  gridCell?: (canvasId: string) => { width: number; height: number }
) {
  const next = cloneDeep(canvas)
  const affected = new Set<string>()
  const type = chosen[0]?.canvasType || 'dashboard'
  const locations = new Map(
    inspectableComponents(next, type).map(loc => [String(loc.item.id), loc])
  )
  const moved = new Set<string>()
  const peers = chosen.filter(issue => issue.fix === 'peer' && issue.peer)
  const conflict = () => Error(useI18n('ai_authoring').t('review.conflict'))
  const layouts = chosen.filter(i => i.layout)
  if (
    layouts.some((issue, index) =>
      layouts.slice(0, index).some(other => alternativeLayouts(issue, other))
    )
  )
    throw conflict()
  const layoutIds = new Set(layouts.flatMap(i => i.layout.candidate.placements.map(p => p.id)))
  const layoutRefs = new Set(layouts.flatMap(i => i.layout.candidate.references))
  if (
    peers.some(
      ({ id, peer }) =>
        peer.position &&
        (layoutIds.has(id) ||
          layoutRefs.has(id) ||
          peer.referenceIds.some(ref => layoutIds.has(ref)))
    )
  )
    throw conflict()
  // Two selected corrections must not move a reference edge (or restyle its reference)
  // out from underneath the comparison that the author saw.
  for (const issue of peers) {
    const peer = issue.peer!
    if (
      peers.some(other => {
        if (other === issue || other.peer!.scope !== peer.scope) return false
        const otherPath = other.peer!.path
        const overlap = peer.path
          .slice(0, Math.min(peer.path.length, otherPath.length))
          .every((key, index) => key === otherPath[index])
        return (
          (issue.id === other.id && overlap) ||
          (peer.referenceIds.includes(other.id) &&
            (peer.property === other.peer!.property || overlap))
        )
      }) ||
      (peer.unit &&
        chosen.some(
          other =>
            other.fix === 'yuan' && (other.id === issue.id || peer.referenceIds.includes(other.id))
        ))
    )
      throw conflict()
  }
  // Apply the minimum readable font first, then a peer's exact size where both are selected.
  for (const issue of [...chosen.filter(issue => issue.fix !== 'peer'), ...peers]) {
    const location = locations.get(issue.id)
    if (!location || location.locked) continue
    const view = next.canvasViewInfo[issue.id]
    if (issue.layout) {
      applyInspectionLayout(next, type, issue.layout.candidate, gridCell)
      for (const p of issue.layout.candidate.placements) affected.add(p.id)
      continue
    }
    if (issue.fix === 'peer') {
      const peer = issue.peer!
      const owner = peer.scope === 'view' ? view : location.item
      if (!owner || peer.manual) throw conflict()
      for (const { path, value } of inspectionWrites(peer)) {
        if (
          !path.length ||
          path.some(key => ['__proto__', 'prototype', 'constructor'].includes(key))
        )
          throw conflict()
        set(owner, path, cloneDeep(value))
      }
      if (peer.position) moved.add(issue.id)
      affected.add(issue.id)
      continue
    }
    if (!view) continue
    if (issue.fix === 'title' && issue.suggestedTitle) {
      view.title = issue.suggestedTitle
      location.item.name = issue.suggestedTitle
      location.item.title = issue.suggestedTitle
      affected.add(issue.id)
    }
    if (issue.fix === 'palette' && issue.suggestedPalette) {
      const repair = inspectionPaletteRepair(view)
      if (!repair || !isEqual(repair.suggestedPalette, issue.suggestedPalette)) throw conflict()
      applyInspectionPalette(view, repair.suggestedPalette)
      affected.add(issue.id)
    }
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
  for (const id of moved) {
    const location = locations.get(id)!
    syncPeerPosition(
      location,
      type,
      type === 'dashboard' ? gridCell?.(location.canvasId) : undefined
    )
  }
  // A peer correction must not silently replace the scheme selected on the duplicate-color card.
  for (const issue of chosen.filter(i => i.fix === 'palette' && affected.has(i.id))) {
    const basic = next.canvasViewInfo[issue.id]?.customAttr?.basicStyle
    if (
      basic?.colorScheme !== issue.suggestedPalette?.scheme ||
      !isEqual(basic?.colors, issue.suggestedPalette?.colors)
    )
      throw conflict()
  }
  if (!selectedStylesMatch(next, type, locations, peers)) throw conflict()
  if (layouts.length && !validInspectionLayout(canvas, next, type, [...layoutIds, ...moved]))
    throw conflict()
  if (moved.size && !validPeerLayout(canvas, next, type, [...moved])) throw conflict()
  for (const issue of peers) {
    const peer = issue.peer!
    const owner =
      peer.scope === 'view' ? next.canvasViewInfo[issue.id] : locations.get(issue.id)?.item
    if (!inspectionWrites(peer).every(({ path, value }) => isEqual(get(owner, path), value)))
      throw conflict()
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
): InspectionDifferenceRow[] {
  if (issue.fix === 'peer' && issue.peer) {
    const { label, before, after, previewAfter, swatches } = issue.peer
    return [
      {
        label,
        before,
        after: previewAfter ?? after,
        ...(swatches && { swatches })
      },
      ...(issue.peer.details || [])
    ]
  }
  const a = before.canvasViewInfo[issue.id],
    b = after.canvasViewInfo[issue.id]
  if (!a || !b) return []
  const { t } = useI18n()
  if (issue.fix === 'title' && a.title !== b.title)
    return [
      {
        label: t('chart.title'),
        before: a.title?.trim() || t('ai_authoring.review.empty_title'),
        after: b.title
      }
    ]
  if (issue.fix === 'palette') {
    const swatches = { before: inspectionPaletteSwatches(a), after: inspectionPaletteSwatches(b) }
    return [
      {
        label: t('chart.color_case'),
        before: swatches.before.join(' · '),
        after: swatches.after.join(' · '),
        swatches
      }
    ]
  }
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
