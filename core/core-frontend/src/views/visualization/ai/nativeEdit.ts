import { bindMissingSeriesLabels, syncStoredScale } from './authoringChartOptions'
import { isArtworkReference } from './artworkReference'
import { configureChartBinding } from './nativeInsertions'
import { headerInk } from '@/custom-component/de-decoration/page-header/headerInk'
import {
  bindEditedTooltipSeries,
  projectedTooltipRows
} from '@/views/chart/components/editor/util/tooltipSeries'
import {
  defaultMobileBackground,
  applyMobilePositions,
  desktopSection,
  mobilePlacements,
  mobileSource
} from './nativeMobile'
import { cloneDeep, get, isEqual, set } from 'lodash-es'
import editorCatalogText from '../../../../../../sdk/api/api-base/src/main/resources/ai/visual-edit-controls.json?raw'
import componentCatalogText from '../../../../../../sdk/api/api-base/src/main/resources/ai/visual-component-controls.json?raw'
import {
  pivotFormulaPath,
  projectPivotFormulas,
  applyPivotFormulas,
  pivotFormulaDifferences
} from './nativePivotFormulas'
import { chartSupportsJumps, projectNativeJumps } from './nativeJumps'
import { applyNativeLinkagePreview, projectNativeLinkages } from './nativeLinkages'
import { adaptAuthoringLabelPosition, makeChartOptionFilter } from './chartOptionFilter'
import { applyAuthoringChartType } from '@/views/chart/components/editor/util/changeChartType'
import {
  richTextStyles,
  richTextSelection,
  applyRichTextSelection,
  projectRichTextSelection
} from './nativeRichText'
import { sanitizeRichTextHtml } from '@/custom-component/rich-text/richTextHtml'
import { parseJson } from '@/views/chart/components/js/util'
import { guid } from '@/views/visualized/data/dataset/form/util'
import { sanitizeHtml } from '@/utils/utils'
import {
  applyAuthoringDataset,
  authoringAxisNames,
  validAuthoringAxisCombination,
  applyAuthoringSortPriority,
  applyAuthoringAxis,
  editableAuthoringAxes,
  hydrateAuthoringChartAxes,
  isAuthoringAxisPath,
  type AuthoringChartFields
} from './authoringChartAxes'
import {
  replaceQueryConditions,
  hydrateQuerySources,
  prepareQueryCondition,
  finishQueryCondition,
  splitQueryEdits,
  type QuerySources
} from './authoringQueryEdits'
import catalogText from '../../../../../../sdk/api/api-base/src/main/resources/ai/visual-edit-fields.json?raw'
import type {
  AuthoringCanvasType,
  NativeEditContext,
  NativeEditChange,
  NativeEditScope,
  NativeValues
} from '@/api/visualization/authoringTypes'
import { projectNativeChartFilter, applyNativeChartFilter } from './nativeChartFilterTree'
import { applyAuthoringPageTheme } from './nativePageTheme'
import {
  applyAuthoringThemeTemplate,
  hydrateAuthoringThemeTemplate,
  type AuthoringThemeTemplate
} from './authoringThemeTemplate'
import { nativeChartRuleRow } from './nativeChartRuleRows'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { hydrateGeoEdits, mapRegion, mapNames } from './authoringGeoAreas'
import { isEmbeddedTarget } from './authoringCanvasTargets'

type Item = NativeCanvasSnapshot['componentData'][number]
interface Field {
  scope: string
  path: string
  kind: string
  canvasTypes?: string[]
  componentTypes?: string[]
  chartTypes?: string[]
}
const fields: Field[] = [catalogText, editorCatalogText, componentCatalogText].flatMap(
  data => JSON.parse(data).fields
)
const rowFields = new Set(
  fields.filter(f => ['rows', 'groupRows'].includes(f.kind)).map(f => f.scope + ':' + f.path)
)
const isRows = (scope: NativeEditScope, path: string) =>
  rowFields.has(scope + ':' + path.replace(/\/\d+(?=\/|$)/g, '/*'))
const materialReference = (value: unknown) =>
  value &&
  typeof value === 'object' &&
  'materialName' in value &&
  'reference' in value &&
  typeof value.reference === 'string' &&
  isArtworkReference(value.reference)
    ? value.reference
    : value
const parts = (path: string) => path.slice(1).split('/')

function fieldEntries(
  source: object,
  keys: string[],
  prefix: string[],
  visit: (path: string, value: unknown, parent: Record<string, unknown>) => void
) {
  const [key, ...tail] = keys
  if (!source || typeof source !== 'object') return
  if (key === '*') {
    if (Array.isArray(source))
      source.forEach((entry, index) => fieldEntries(entry, tail, [...prefix, String(index)], visit))
    return
  }
  const path = [...prefix, key]
  const value = source[key]
  if (tail.length) fieldEntries(value, tail, path, visit)
  else visit('/' + path.join('/'), value, source as Record<string, unknown>)
}

function project(
  scope: NativeEditScope,
  source: object,
  type: AuthoringCanvasType,
  componentType?: string,
  chartType?: string,
  series?: Record<string, string>
): NativeValues {
  const values: NativeValues = {}
  const chart =
    scope === 'canvasViewInfo' && componentType === 'UserView' ? (source as ChartObj) : undefined
  const chartOption = chart && makeChartOptionFilter(chart)
  const projected: Record<string, unknown> =
    type === 'dashboard' ? mobileSource(source) : { ...source }
  if (chart) {
    for (const key of ['customAttr', 'customAttrMobile'] as const) {
      const attr = projected[key] as CustomAttr | undefined
      if (attr && typeof attr === 'object' && attr.tooltip)
        projected[key] = { ...attr, tooltip: projectedTooltipRows(chart, attr.tooltip) }
    }
  }
  if (type === 'dashboard' && scope === 'canvasStyleData' && !projected['mobileSetting'])
    projected['mobileSetting'] = defaultMobileBackground
  const axes = chart ? new Set<string>(editableAuthoringAxes(chart)) : undefined
  for (const field of fields) {
    if (
      field.scope !== scope ||
      (chartOption &&
        !chartOption(field.path.replace(/^\/(customStyle|customAttr)Mobile\//, '/$1/'))) ||
      (field.canvasTypes && !field.canvasTypes.includes(type)) ||
      (field.componentTypes && !field.componentTypes.includes(componentType || '')) ||
      (field.chartTypes && !field.chartTypes.includes(chartType || ''))
    )
      continue
    const keys = parts(field.path)
    if (
      chart &&
      (isAuthoringAxisPath('/' + keys[0]) || keys[0] === 'tableId') &&
      (!axes || (keys[0] !== 'tableId' && !axes.has(keys[0])))
    )
      continue
    fieldEntries(projected, keys, [], (path, value, parent) => {
      if (path === richTextSelection) {
        values[path] = projectRichTextSelection(source['propValue']?.textValue || '')
      } else if (path === '/propValue/textValue') {
        values[path] = null
      } else if (path === pivotFormulaPath && chart) {
        values[path] = projectPivotFormulas(chart)
      } else if (path === '/outerParams') return
      else if (path === '/subjectTemplate' && field.scope === 'canvasStyleData') {
        values[path] = null
      } else if (path === '/tabs' && field.scope === 'componentData') {
        const tabs = source['propValue']
        values[path] = Array.isArray(tabs) ? tabs.map((_, i) => i) : []
      } else if (field.kind === 'areaMappings') {
        const region = chart?.customAttr?.map?.id
        const entries = region ? Object.entries(chart?.senior?.areaMapping?.[region] || {}) : []
        values[path] = entries.slice(0, 64).map(([name, value]) => ({ name, value }))
      } else if (field.kind === 'canvasTarget') {
        values[path] = value == null ? null : String(value)
      } else if (field.kind === 'filterTree') {
        values[path] = projectNativeChartFilter(
          (value || {}) as Parameters<typeof projectNativeChartFilter>[0]
        )
      } else if (
        field.kind === 'bindingsListMap' &&
        value &&
        typeof value === 'object' &&
        !Array.isArray(value)
      ) {
        values[path] = Object.fromEntries(
          Object.entries(value)
            .filter(([, ids]) => Array.isArray(ids))
            .map(([id, ids]) => [id, ids.map(v => String(v))])
        )
      } else if (field.kind === 'queryConditions') {
        const original = source['propValue']
        values[path] = Array.isArray(original) ? original.map((_, index) => ({ index })) : []
      } else if (['rows', 'groupRows'].includes(field.kind)) {
        values[path] = Array.isArray(value) ? value.map((_, i) => i) : []
      } else if (field.kind === 'fieldIds' && Array.isArray(value)) {
        values[path] = value.map(entry => String(entry?.id ?? entry)).filter(id => id.length)
      } else if (
        field.kind === 'bindingsMap' &&
        value &&
        !Array.isArray(value) &&
        typeof value === 'object'
      ) {
        values[path] = Object.fromEntries(
          Object.entries(value)
            .filter(([, id]) => typeof id === 'string' || typeof id === 'number')
            .map(([key, id]) => [key, String(id)])
        )
      } else if (
        field.kind === 'url' ||
        field.kind === 'asset' ||
        field.kind === 'orderValues' ||
        field.kind === 'scalarList' ||
        (componentType === 'VQuery' && /\/default(?:Num|Condition)Value/.test(path))
      ) {
        // Existing media URLs can carry signatures; filter defaults can contain row values.
        // Their slots remain writable without putting the old values into a model request.
        values[path] = null
      } else if (field.kind === 'fieldIds' && value == null) {
        values[path] = []
      } else if (value == null) {
        values[path] = null
      } else if (['string', 'number', 'boolean'].includes(typeof value)) {
        values[path] = keys.at(-1) === 'id' || path === '/tableId' ? String(value) : value
      } else if (
        ['colors', 'strings', 'numbers'].includes(field.kind) &&
        Array.isArray(value) &&
        value.every(v => typeof v === 'string' || typeof v === 'number')
      ) {
        values[path] = cloneDeep(value)
      }
      if (
        series &&
        /\/(?:subSeriesColor|seriesColor)\/\d+\/color$/.test(path) &&
        typeof parent.name === 'string'
      ) {
        series[path] = parent.name
      }
    })
  }
  return values
}

export interface NativeFieldSources {
  charts: AuthoringChartFields
  subjectTemplate?: AuthoringThemeTemplate
  geography?: Awaited<ReturnType<typeof hydrateGeoEdits>>
  queries: QuerySources
}

export async function hydrateNativeEditFields(
  snapshot: NativeCanvasSnapshot,
  changes: NativeEditChange[]
): Promise<NativeFieldSources> {
  const [charts, queries, subjectTemplate, geography] = await Promise.all([
    hydrateAuthoringChartAxes(snapshot.canvasViewInfo, changes),
    hydrateQuerySources(snapshot, changes),
    hydrateAuthoringThemeTemplate(snapshot, changes),
    hydrateGeoEdits(snapshot.canvasViewInfo, changes)
  ])
  return { charts, queries, subjectTemplate, geography }
}

export function nativeComponentType(item: Item, chart?: ChartObj) {
  if (chart?.type) return chart.type
  if (item.component === 'DeDecoration' && item.innerType === 'DePageHeader') return item.innerType
  if (item.component === 'UserView' && ['rich-text', 'picture-group'].includes(item.innerType))
    return item.innerType
  return item.component
}

const metricSeriesIdPath =
  /^\/customAttr\/(?:tooltip\/seriesTooltipFormatter|label\/seriesLabelFormatter)\/\d+\/id$/

// Verification metadata for a selected chart's display unit. Only advertise rows
// that can be tied to one plotted measure; names are not binding identifiers.
function projectMetricSeriesIds(chart: ChartObj, values: NativeValues) {
  const axes = chart.yAxis
  if (!axes?.length) return
  for (const [section, rows] of [
    ['tooltip/seriesTooltipFormatter', chart.customAttr?.tooltip?.seriesTooltipFormatter],
    ['label/seriesLabelFormatter', chart.customAttr?.label?.seriesLabelFormatter]
  ] as const) {
    rows?.forEach((row, index) => {
      const path = '/customAttr/' + section + '/' + index
      if (!Object.hasOwn(values, path + '/formatterCfg/unit') || !row?.id) return
      if (typeof row.id === 'number' && !Number.isSafeInteger(row.id)) return
      const id = String(row.id)
      if (!/^[1-9]\d{0,18}$/.test(id) || axes.filter(field => String(field.id) === id).length !== 1)
        return
      if (row.axisType && row.axisType !== 'yAxis') return
      const key = id + '-yAxis'
      if (String(row.seriesId) === key) {
        if (rows.filter(other => String(other?.seriesId) === key).length !== 1) return
      } else if (
        (row.seriesId && String(row.seriesId) !== id) ||
        rows.filter(other => String(other?.id) === id).length !== 1 ||
        authoringAxisNames.some(
          axis => axis !== 'yAxis' && chart[axis]?.some(field => String(field.id) === id)
        )
      )
        return
      values[path + '/id'] = id
    })
  }
}

export function nativeEditContext(
  snapshot: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  items: Item[],
  bounds: { width: number; height: number },
  root: boolean
): NativeEditContext {
  const mobile = type === 'dashboard' && mobilePlacements(items, root)
  return {
    ...bounds,
    canvas: root
      ? {
          ...project('canvasStyleData', snapshot.canvasStyleData, type),
          ...(snapshot.savedResource && { '/outerParams': null })
        }
      : {},
    ...(root &&
      snapshot.resource && {
        resource: Object.fromEntries(
          Object.entries(snapshot.resource)
            .filter(([, value]) => value !== undefined)
            .map(([key, value]) => ['/' + key, value])
        )
      }),
    items: items.map(item => {
      const id = String(item.id)
      const kind = item.component
      const chart = snapshot.canvasViewInfo[id]
      const chartType = nativeComponentType(item, chart)
      const threshold = chart?.senior?.threshold
      const colorThreshold = !!(
        threshold?.enable &&
        (chartType === 'indicator'
          ? threshold.labelThreshold?.length
          : chartType.startsWith('table-')
          ? threshold.tableThreshold?.some(rule => rule.conditions?.length)
          : chartType === 'gauge'
          ? threshold.gaugeThreshold
          : chartType === 'liquid'
          ? threshold.liquidThreshold
          : threshold.lineThreshold?.some(rule => rule.conditions?.length))
      )
      const series: Record<string, string> = {}
      const values = project('componentData', item, type, kind, chartType)
      if (mobile) {
        Object.assign(values, mobile.get(id))
        if (!root) delete values['/inMobile']
      }
      const view = chart ? project('canvasViewInfo', chart, type, kind, chartType, series) : {}
      if (kind === 'UserView' && chart) projectMetricSeriesIds(chart, view)
      if (chart && pivotFormulaPath in view)
        view[pivotFormulaPath] = projectPivotFormulas(
          chart,
          type === 'dashboard' && snapshot.resource?.mobileLayout === true
        )
      if (
        snapshot.savedResource &&
        chart &&
        chart.tableId &&
        kind === 'UserView' &&
        chartSupportsJumps(chart)
      ) {
        view['/jumps'] = projectNativeJumps(id, snapshot.jumps)
        view['/jumpActive'] = chart.jumpActive === true
      } else {
        delete view['/jumps']
        delete view['/jumpActive']
      }
      if (snapshot.linkage && kind === 'UserView' && /^[1-9]\d*$/.test(String(chart?.tableId))) {
        view['/linkages'] = projectNativeLinkages(snapshot.linkage, id)
        view['/linkageActive'] = chart.linkageActive === true
      } else {
        delete view['/linkages']
        delete view['/linkageActive']
      }
      return {
        id,
        kind,
        chartType,
        values,
        view,
        ...(colorThreshold && { colorThreshold: true }),
        ...(Object.keys(series).length && { series })
      }
    })
  }
}

export function nativeEditable(item: Item) {
  return !item.isLock && !item.freeze && item.isShow !== false && !item.isPlayer
}

// Apply only paths advertised for this exact object on this revision. Numeric array segments
// refer to the original, unreordered native array (e.g. a specific series' color).
function syncMetricFormat(view: ChartObj, root: string) {
  const keys = parts(root)
  const format = get(view, keys)
  if (!format || typeof format !== 'object') return
  const measures = view.yAxis || []
  // A shared formatter can only use a source scale when it has one binding.
  if (keys[0] === 'yAxis' || keys[0] === 'yAxisExt') {
    syncStoredScale(view[keys[0]]?.[Number(keys[1])], format)
  } else if (keys.at(-1) === 'formatterCfg') {
    const series = get(view, keys.slice(0, -1))
    const candidates = series?.axisType === 'yAxisExt' ? view.yAxisExt || [] : measures
    const matched = candidates.filter(value => value.id && String(value.id) === String(series?.id))
    if (matched.length === 1) syncStoredScale(matched[0], format)
  } else if (measures.length === 1 && !view.yAxisExt?.length) {
    syncStoredScale(measures[0], format)
  }
}

export function applyNativeFields(
  snapshot: NativeCanvasSnapshot,
  items: Item[],
  context: NativeEditContext,
  changes: NativeEditChange[],
  invalid: () => never,
  sources?: NativeFieldSources,
  refinedQueryId?: string
): { affected: Set<string>; resized: Set<string>; calc: Set<string> } {
  if (changes.some(change => change.op === 'reviseChart')) {
    const combined = {
      affected: new Set<string>(),
      resized: new Set<string>(),
      calc: new Set<string>()
    }
    let segment: NativeEditChange[] = []
    const applySegment = () => {
      if (!segment.length) return
      const part = applyNativeFields(
        snapshot,
        items,
        context,
        segment,
        invalid,
        sources,
        refinedQueryId
      )
      for (const key of ['affected', 'resized', 'calc'] as const)
        for (const id of part[key]) combined[key].add(id)
      segment = []
    }
    for (const change of changes) {
      if (change.op !== 'reviseChart') {
        segment.push(change)
        continue
      }
      applySegment()
      const { id, values } = change
      const { '/type': type, '/bindings': binding } = values
      const item = items.find(candidate => String(candidate.id) === id)
      const chart = snapshot.canvasViewInfo[id]
      const source = sources?.charts[id]
      if (
        !chart ||
        !item ||
        item.component !== 'UserView' ||
        !nativeEditable(item) ||
        context.items.length !== 1 ||
        context.items[0].id !== id ||
        !Object.hasOwn(context.items[0].view, '/type') ||
        !source ||
        binding.datasetId !== String(chart.tableId) ||
        source.datasetId !== binding.datasetId ||
        !binding.axes ||
        binding.filters ||
        !binding.metrics?.length
      )
        return invalid()
      const oldType = chart.type
      if (type !== oldType) {
        if (!applyAuthoringChartType(item, chart, type)) return invalid()
        adaptAuthoringLabelPosition(chart)
      }
      const axes = { ...binding.axes }
      for (const axis of editableAuthoringAxes(chart)) {
        if (
          ['xAxis', 'yAxis', 'xAxisExt', 'yAxisExt', 'extBubble'].includes(axis) &&
          !('/' + axis in axes)
        )
          axes['/' + axis] = []
      }
      if (!configureChartBinding(chart, { ...binding, axes }, source.fields, true)) return invalid()
      combined.affected.add(id)
      combined.calc.add(id)
    }
    applySegment()
    return combined
  }
  const index = new Map(items.map(item => [String(item.id), item]))
  const schema = new Map(context.items.map(meta => [meta.id, meta]))
  const affected = new Set<string>()
  const resized = new Set<string>()
  const calc = new Set<string>()
  const rebound = new Set<string>()
  const displayEdits = new Map<string, Set<string>>()
  const labelEdits = new Set<string>()
  // Model changes can arrive in any key order. Apply dataset/type before new axes, then options.
  const ordered = changes.flatMap(change =>
    change.op === 'set'
      ? Object.entries(change.values).map(([path, value]) => ({
          ...change,
          values: { [path]: value }
        }))
      : ([change] as NativeEditChange[])
  )
  const priority = (change: NativeEditChange) => {
    if (change.op !== 'set' || change.scope !== 'canvasViewInfo') return 3
    const [path] = Object.keys(change.values)
    return path === '/type' ? 0 : path === '/tableId' ? 1 : isAuthoringAxisPath(path) ? 2 : 3
  }
  ordered.sort((a, b) => priority(a) - priority(b))
  const templateChange = changes.find(
    c => c.op === 'set' && c.scope === 'canvasStyleData' && '/subjectTemplate' in c.values
  )
  if (templateChange?.op === 'set') {
    const template = sources?.subjectTemplate
    if (
      !Object.hasOwn(context.canvas, '/subjectTemplate') ||
      !template ||
      templateChange.values['/subjectTemplate'] !== template.id
    )
      return invalid()
    const changed = applyAuthoringThemeTemplate(snapshot, template)
    if (!changed) return invalid()
    changed.forEach(id => affected.add(id))
  }
  const pageTheme = changes.find(
    c => c.op === 'set' && c.scope === 'canvasStyleData' && '/dashboard/themeColor' in c.values
  )
  if (pageTheme?.op === 'set' && Object.hasOwn(context.canvas, '/dashboard/themeColor'))
    applyAuthoringPageTheme(snapshot, pageTheme.values['/dashboard/themeColor'])
  const queryEdits = splitQueryEdits(changes, index)
  for (const edit of queryEdits) prepareQueryCondition(edit, sources?.queries, invalid)
  const initiallyEditable = new Set(items.filter(nativeEditable).map(item => String(item.id)))
  for (const change of ordered) {
    const id = change.id
    if (change.scope === 'dvInfo') {
      if (id || change.op !== 'set' || !snapshot.resource) return invalid()
      for (const [path, value] of Object.entries(change.values)) {
        if (!Object.hasOwn(context.resource || {}, path)) return invalid()
        if (path === '/selfWatermarkStatus' && typeof value === 'boolean')
          snapshot.resource.selfWatermarkStatus = value
        else if (path === '/mobileLayout' && typeof value === 'boolean')
          snapshot.resource.mobileLayout = value
        else if (
          path === '/name' &&
          typeof value === 'string' &&
          value.trim() &&
          value.trim().length <= 64
        )
          snapshot.resource.name = value
        else return invalid()
      }
      continue
    }
    const item = id ? index.get(id) : undefined
    const meta = id ? schema.get(id) : undefined
    if (change.scope !== 'canvasStyleData') {
      if (!item || !meta || item.isPlayer) return invalid()
      if (!initiallyEditable.has(id!)) {
        const restore =
          change.scope === 'componentData' &&
          change.op === 'set' &&
          Object.entries(change.values).every(
            ([path, value]) =>
              ((path === '/isLock' || path === '/freeze') && value === false) ||
              (path === '/isShow' && value === true)
          )
        if (!restore) return invalid()
      }
    }
    if (change.op === 'reorder') {
      const anchor = index.get(change.relativeTo)
      if (
        change.scope !== 'componentData' ||
        !item ||
        !anchor ||
        !schema.has(change.relativeTo) ||
        item === anchor ||
        !['before', 'after'].includes(change.place)
      )
        return invalid()
      const from = items.indexOf(item)
      items.splice(from, 1)
      const to = items.indexOf(anchor) + Number(change.place === 'after')
      items.splice(to, 0, item)
      if (to !== from) affected.add(id!)
      continue
    }
    if (change.op !== 'set') return invalid()
    const canvas = change.scope === 'canvasStyleData'
    const component = change.scope === 'componentData'
    const allowed = canvas ? context.canvas : component ? meta?.values : meta?.view
    const target = canvas
      ? snapshot.canvasStyleData
      : component
      ? item
      : snapshot.canvasViewInfo[id!]
    if (!target || !allowed || (canvas && id)) return invalid()
    for (const [path, value] of Object.entries(change.values)) {
      if (!Object.prototype.hasOwnProperty.call(allowed, path) || metricSeriesIdPath.test(path))
        return invalid()
      if (canvas && path === '/outerParams' && context.canvas && snapshot.savedResource) continue
      if (canvas && path === '/subjectTemplate') continue
      const keys = parts(path)
      if (keys.some(key => ['__proto__', 'constructor', 'prototype'].includes(key)))
        return invalid()
      const chart = id && snapshot.canvasViewInfo[id]
      const view = change.scope === 'canvasViewInfo' && chart
      if (view && id && (path === '/customAttr/label/show' || path === '/type')) labelEdits.add(id)
      if (
        view &&
        id &&
        /\/(?:formatterCfg|axisLabelFormatter|tooltipFormatter|labelFormatter)\/(?:unit|unitLanguage|suffix|type)$/.test(
          path
        )
      ) {
        if (!displayEdits.has(id)) displayEdits.set(id, new Set())
        displayEdits.get(id).add(path.slice(0, path.lastIndexOf('/')))
      }
      if (component && item?.component === 'VQuery' && path === '/conditions') {
        if (queryEdits.some(edit => edit.itemId === id)) return invalid()
        const previousTargets = new Set<string>(
          refinedQueryId === id ? (item.propValue || []).flatMap(c => c.checkedFields || []) : []
        )
        replaceQueryConditions(
          item,
          value,
          snapshot,
          sources?.queries,
          invalid,
          undefined,
          refinedQueryId === id
        )
        for (const viewId of previousTargets)
          if (snapshot.canvasViewInfo[viewId]) {
            affected.add(viewId)
            calc.add(viewId)
          }
      } else if (component && item && path === richTextSelection) {
        if (
          ordered.some(
            other =>
              other.id === id &&
              other.scope === change.scope &&
              other.op === 'set' &&
              Object.hasOwn(other.values, '/propValue/textValue')
          )
        )
          return invalid()
        item.propValue.textValue = applyRichTextSelection(item.propValue.textValue, value, invalid)
      } else if (view && path === pivotFormulaPath) {
        applyPivotFormulas(
          view,
          value,
          sources?.charts[id!],
          snapshot.resource?.mobileLayout === true,
          invalid
        )
        calc.add(id!)
      } else if (view && path === '/jumps') {
        if (!Array.isArray(value)) return invalid()
        affected.add(id!)
      } else if (view && path === '/linkages') {
        if (!snapshot.linkage || !id) return invalid()
        applyNativeLinkagePreview(snapshot.linkage, id, value, invalid)
        if (
          !('/linkageActive' in change.values) &&
          Array.isArray(value) &&
          value.some(target => target.active)
        )
          view.linkageActive = true
      } else if (view && path === '/customFilter') {
        view.customFilter = applyNativeChartFilter(view.customFilter, value)
        calc.add(id!)
      } else if (isRows(change.scope, path)) {
        const tabs = component && path === '/tabs'
        const original = (tabs ? item!.propValue : get(target, keys)) || []
        if (
          !Array.isArray(original) ||
          !Array.isArray(value) ||
          ordered.some(
            other =>
              other.id === id &&
              other.scope === change.scope &&
              other.op === 'set' &&
              Object.keys(other.values).some(p => p.startsWith((tabs ? '/propValue' : path) + '/'))
          )
        )
          return invalid()
        const retained = new Set<number>()
        const rows = value.map(row => {
          if (typeof row !== 'number') {
            if (!row || Array.isArray(row) || typeof row !== 'object') return invalid()
            if (tabs) {
              if (typeof row.title !== 'string' || !row.title.trim()) return invalid()
              return {
                name: guid(),
                title: row.title,
                hidden: !!row.hidden,
                closable: true,
                ...(item!.component === 'DeTabs' ? { componentData: [] } : { screenId: null })
              }
            }
            if (view && path.startsWith('/senior/'))
              return nativeChartRuleRow(view, path, row, invalid)
            if (path === '/propValue/urlList')
              return { ...cloneDeep(row), url: materialReference(row.url) }
            return cloneDeep(row)
          }
          if (!Number.isSafeInteger(row) || !Object.hasOwn(original, row) || retained.has(row))
            return invalid()
          retained.add(row)
          return original[row]
        })
        if (tabs) {
          if (
            !rows.length ||
            original.some(
              (tab, i) => !retained.has(i) && (tab.componentData?.length || tab.screenId)
            )
          )
            return invalid()
          item!.propValue = rows
        } else {
          if (path === '/propValue/urlList') {
            if (rows.length > 10) return invalid()
            const imageUrls = new Set(rows.map(row => row.url))
            const removed = new Set(
              original.map(row => row.url).filter(url => url && !imageUrls.has(url))
            )
            if (removed.size && chart?.senior) {
              const senior = parseJson(chart.senior)
              for (const field of senior.threshold?.tableThreshold || []) {
                for (const condition of field.conditions || []) {
                  if (removed.has(condition.url)) condition.url = ''
                }
              }
              chart.senior = senior
            }
          }
          set(target, keys, rows)
        }
      } else if (view && path === '/type') {
        if (view.type === value) continue
        if (typeof value !== 'string' || !applyAuthoringChartType(item!, view, value))
          return invalid()
        calc.add(id!)
      } else if (view && (path === mapRegion || path === mapNames)) {
        const geo = sources?.geography?.[id!]
        if (!geo) return invalid()
        if (path === mapRegion && geo.area) view.customAttr.map = cloneDeep(geo.area)
        else if (path === mapNames && geo.mapping) {
          view.senior.areaMapping = { ...view.senior.areaMapping, [geo.id]: cloneDeep(geo.mapping) }
          view.senior.useGlobalAreaMapping = false
        } else return invalid()
      } else if (view && path === '/tableId') {
        if (String(view.tableId) === value) continue
        if (!applyAuthoringDataset(view, value, sources?.charts[id!])) return invalid()
        calc.add(id!)
      } else if (view && isAuthoringAxisPath(path)) {
        const format = snapshot.canvasStyleData.component.formatterItem
        const language = format?.unitLanguage
        const axisFormat =
          format && (language === 'ch' || language === 'en')
            ? { ...format, unitLanguage: language as 'ch' | 'en' }
            : undefined
        // A type change runs first. An axis declared on the original chart may now
        // be absent (e.g. the measures of a summary table switching to detail).
        const axis = authoringAxisNames.find(name => '/' + name === path)
        const source = sources?.charts[id!]
        if (
          axis &&
          meta?.chartType &&
          meta.chartType !== view.type &&
          !editableAuthoringAxes(view).includes(axis) &&
          source?.datasetId === String(view.tableId) &&
          Array.isArray(value) &&
          value.length === 0
        ) {
          view[axis] = []
        } else if (!applyAuthoringAxis(view, path, value, source, axisFormat)) return invalid()
        rebound.add(id!)
        calc.add(id!)
      } else if (view && path === '/sortPriority') {
        if (!applyAuthoringSortPriority(view, value)) return invalid()
        calc.add(id!)
      } else {
        if (canvas && keys[0] === 'mobileSetting' && !snapshot.canvasStyleData.mobileSetting)
          snapshot.canvasStyleData.mobileSetting = { ...defaultMobileBackground }
        const desktop = desktopSection(keys[0])
        if (desktop && !target[keys[0]]) target[keys[0]] = cloneDeep(target[desktop] || {})
        if (
          view &&
          /^\/customAttr(?:Mobile)?\/tooltip\/seriesTooltipFormatter\/\d+\/formatterCfg\//.test(
            path
          )
        ) {
          const rows = get(target, keys.slice(0, 3))
          const tooltip = get(target, keys.slice(0, 2))
          if (rows && bindEditedTooltipSeries(view, rows, rows[Number(keys[3])], tooltip))
            affected.add(id!)
        }
        if (path.endsWith('/customSort')) {
          if (
            !Array.isArray(value) ||
            value.length > 128 ||
            !value.every(v => v === null || ['string', 'number', 'boolean'].includes(typeof v))
          )
            return invalid()
          set(
            target,
            [...keys.slice(0, -1), 'sort'],
            keys.includes('legend') ? 'custom' : 'custom_sort'
          )
        }
        if (!path.endsWith('/customSort') && isEqual(get(target, keys), value)) continue
        let nextValue =
          isEmbeddedTarget(path) && value === '' ? null : cloneDeep(materialReference(value))
        if (typeof value === 'string') {
          if (path === '/propValue/textValue') nextValue = sanitizeRichTextHtml(value)
          if (item?.component === 'ScrollText' && path === '/propValue')
            nextValue = sanitizeHtml(value)
        }
        set(target, keys, nextValue)
        if (
          view &&
          (isAuthoringAxisPath('/' + keys[0]) ||
            ['resultMode', 'resultCount', 'sortPriority', 'customFilter', 'aggregate'].includes(
              keys[0]
            ))
        )
          calc.add(id!)
        const pageHeader = item?.innerType === 'DePageHeader' && component
        if (
          pageHeader &&
          path === '/propValue/night' &&
          !changes.some(
            c =>
              c.op === 'set' &&
              c.id === id &&
              c.scope === 'componentData' &&
              '/style/color1' in c.values
          )
        )
          set(item, 'style.color1', headerInk(value === true))
        if (pageHeader && path === '/name') item.propValue.title = value
        if (
          item &&
          ((view && path === '/title') ||
            (component && path === '/name') ||
            (pageHeader && path === '/propValue/title' && value))
        ) {
          item.name = value
          item.label = value
          if (chart) chart.title = String(value)
          if (chart?.type === 'VQuery') set(chart, 'customStyle.component.title', value)
        }
      }
      if (
        view &&
        id &&
        (path.startsWith('/senior/threshold/') || path.startsWith('/senior/assistLineCfg/'))
      ) {
        // Dynamic thresholds/lines are computed by the chart handler. Re-fetch when an active
        // aggregate or its binding changes; purely visual row edits use the usual redraw.
        const rules = view.senior
        if (
          (rules?.assistLineCfg?.enable &&
            rules.assistLineCfg.assistLine?.some(r => r.field === '1')) ||
          (rules?.threshold?.enable &&
            rules.threshold.tableThreshold?.some(group =>
              group.conditions?.some(r => r.type === 'dynamic')
            ))
        )
          calc.add(id)
      }
      if (
        view &&
        (path === '/type' ||
          path === '/customAttr/basicStyle/layout' ||
          path.startsWith('/customAttr/label/'))
      )
        adaptAuthoringLabelPosition(view)
      if (id) affected.add(id)
      if (
        id &&
        component &&
        ['/style/width', '/style/height', '/style/top', '/style/left'].includes(path)
      )
        resized.add(id)
    }
  }
  for (const [id, roots] of displayEdits) {
    const view = snapshot.canvasViewInfo[id]
    if (view) for (const root of roots) syncMetricFormat(view, root)
  }
  for (const id of new Set([...labelEdits, ...displayEdits.keys(), ...rebound])) {
    const view = snapshot.canvasViewInfo[id]
    if (view) bindMissingSeriesLabels(view)
  }
  for (const id of rebound) {
    const view = snapshot.canvasViewInfo[id]
    if (!validAuthoringAxisCombination(view)) return invalid()
    if (view.tableId && editableAuthoringAxes(view).some(axis => view[axis]?.length))
      index.get(id)!.state = 'ready'
  }
  for (const edit of queryEdits) {
    finishQueryCondition(edit, snapshot, sources?.queries, invalid)
    affected.add(edit.itemId)
  }
  for (const id of affected) {
    const item = index.get(id)
    if (item && ['DeTabs', 'DeScreen'].includes(item.component) && Array.isArray(item.propValue)) {
      const shown = item.propValue.filter(tab => !tab.hidden)
      if (!shown.length) return invalid()
      if (!shown.some(tab => tab.name === item.editableTabsValue))
        item.editableTabsValue = shown[0].name
    }
  }
  const changedFreeze = changes.some(change => change.op === 'set' && '/freeze' in change.values)
  if (
    changedFreeze &&
    snapshot.componentData.filter(item => item.component === 'VQuery' && item.freeze).length > 1
  )
    return invalid()
  applyMobilePositions(
    items,
    new Map(context.items.map(item => [item.id, item.values])),
    changes,
    invalid
  )
  return { affected, resized, calc }
}

export function nativeDifferences(
  changes: NativeEditChange[],
  before: NativeCanvasSnapshot,
  after: NativeCanvasSnapshot,
  oldItems: Item[],
  newItems: Item[],
  template?: AuthoringThemeTemplate,
  targetNames?: Map<string, string>
) {
  const result: { id?: string; path: string; from: unknown; to: unknown }[] = []
  const originalIds = new Set(oldItems.map(item => item.id))
  const newItemsInOrder = newItems.filter(item => !originalIds.has(item.id))
  for (const change of changes) {
    const id = change.id
    if (change.op === 'delete') {
      const item = oldItems.find(c => String(c.id) === id)
      if (item && !newItems.some(c => String(c.id) === id))
        result.push({ id, path: '/delete', from: item.name || item.component, to: undefined })
      continue
    }
    if (change.op === 'addQuery' || change.op === 'addComponent') {
      const query = newItemsInOrder.shift()
      if (query) {
        result.push({
          id: String(query.id),
          path: change.op === 'addQuery' ? '/addQuery' : '/addComponent',
          from: undefined,
          to: query.name
        })
        const placement = change.values['/placement']
        if (placement === 'top' || typeof placement === 'object')
          result.push({ id: String(query.id), path: '/placement', from: undefined, to: placement })
        if (
          query.component === 'VQuery' &&
          Array.isArray(query.propValue) &&
          query.propValue.length
        )
          result.push({
            id: String(query.id),
            path: '/conditions',
            from: [],
            to: query.propValue.map(c => c.name)
          })
      }
      continue
    }
    if (change.op === 'reorder') {
      const from = oldItems.findIndex(i => String(i.id) === id) + 1
      const to = newItems.findIndex(i => String(i.id) === id) + 1
      if (from !== to) result.push({ id, path: '', from, to })
      continue
    }
    const scope = (s: NativeCanvasSnapshot, items: Item[]) =>
      change.scope === 'dvInfo'
        ? s.resource
        : change.scope === 'canvasStyleData'
        ? s.canvasStyleData
        : change.scope === 'canvasViewInfo'
        ? s.canvasViewInfo[id!]
        : items.find(c => String(c.id) === id)
    for (const path of Object.keys(change.values)) {
      if (
        path === '/subjectTemplate' &&
        template &&
        before.canvasStyleData.themeId !== after.canvasStyleData.themeId
      ) {
        result.push({ path, from: template.previousTitle, to: template.title })
        continue
      }
      if (path === richTextSelection && id) {
        const summary = (items: Item[], applied: boolean) =>
          richTextStyles(
            items.find(item => String(item.id) === id)?.propValue?.textValue || '',
            change.values[path],
            applied
          )
        const old = summary(oldItems, false)
        summary(newItems, true).forEach((next, i) => {
          if (!isEqual(old[i]?.value, next.value))
            result.push({ id, path: next.path, from: old[i]?.value, to: next.value })
        })
        continue
      }
      if (path === pivotFormulaPath && id) {
        const old = pivotFormulaDifferences(before.canvasViewInfo[id], change.values[path])
        const next = pivotFormulaDifferences(after.canvasViewInfo[id], change.values[path])
        next.forEach((row, index) => {
          if (row.value !== old[index]?.value)
            result.push({ id, path: row.path, from: old[index]?.value, to: row.value })
        })
        continue
      }
      const mappings = change.values[path]
      if (path === mapNames && id && Array.isArray(mappings)) {
        const area = after.canvasViewInfo[id]?.customAttr?.map?.id
        if (area) {
          const beforeMap = before.canvasViewInfo[id]?.senior?.areaMapping?.[area]
          const afterMap = after.canvasViewInfo[id]?.senior?.areaMapping?.[area]
          for (const { name } of mappings) {
            const from = beforeMap?.[name] ?? name
            const to = afterMap?.[name]
            if (from !== to) result.push({ id, path: path + ' / ' + name, from, to })
          }
        }
        continue
      }
      const at = (value: unknown) => {
        if (isEmbeddedTarget(path)) return targetNames?.get(String(get(value, parts(path))))
        if (path === '/tabs') return get(value, 'propValue', []).map(t => t.title)
        if (path === '/conditions') return get(value, 'propValue', []).map(c => c.name)
        const native = get(value, parts(path))
        return isAuthoringAxisPath(path) && Array.isArray(native)
          ? native.map(f => f.chartShowName || f.name || f.id)
          : native
      }
      const relationLabels = (snapshot: NativeCanvasSnapshot) =>
        projectNativeLinkages(snapshot.linkage || {}, id!).map(row => {
          const source = snapshot.canvasViewInfo[id!]
          const target = snapshot.canvasViewInfo[row.targetId]
          const name = (view: ChartObj | undefined, fieldId: string) =>
            (view &&
              editableAuthoringAxes(view)
                .flatMap(axis => view[axis] || [])
                .find(field => String(field.id) === fieldId)?.name) ||
            fieldId
          return (
            (target?.title || row.targetId) +
            ' (' +
            row.fields
              .map(f => name(source, f.sourceField) + ' → ' + name(target, f.targetField))
              .join('、') +
            ')'
          )
        })
      const from = path === '/linkages' ? relationLabels(before) : at(scope(before, oldItems))
      const to = path === '/linkages' ? relationLabels(after) : at(scope(after, newItems))
      if (!isEqual(from, to)) result.push({ id, path, from, to })
    }
  }
  if (
    changes.some(
      c =>
        c.op === 'delete' ||
        ((c.op === 'addQuery' || c.op === 'addComponent') && c.values['/placement'] === 'top')
    )
  ) {
    for (const next of newItems) {
      const original = oldItems.find(item => item.id === next.id)
      if (
        original &&
        next.y !== original.y &&
        !result.some(row => row.id === String(next.id) && row.path === '/y')
      ) {
        result.push({ id: String(next.id), path: '/y', from: original.y, to: next.y })
      }
    }
  }
  return result
}
