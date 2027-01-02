import { isCanvasArtwork } from './artworkReference'
import { sanitizeRichTextHtml } from '@/custom-component/rich-text/richTextHtml'
import { cloneDeep, escape, isEqual } from 'lodash-es'
import { useI18n } from '@/hooks/web/useI18n'
import {
  type AuthoringCanvasType,
  type NativeEditChange,
  type NativeInsertionBindings,
  type NativeInsertionEntry,
  type NativeInsertionValues
} from '@/api/visualization/authoringTypes'
import { findById } from '@/api/visualization/dataVisualization'
import { getFieldByDQ, type Field } from '@/api/chart'
import {
  applyAuthoringAxis,
  applyAuthoringDataset,
  authoringAxisRules,
  editableAuthoringAxes,
  validAuthoringAxisCombination
} from './authoringChartAxes'
import {
  axisFor,
  buildFilters,
  applyAuthoringLimit,
  applyMetricFormats,
  isCountMetric
} from './authoringChartOptions'
import { deepCopyTabItemHelper } from '@/store/modules/data-visualization/copy'
import { useAppearanceStoreWithOut } from '@/store/modules/appearance'
import { materialCapabilities, materialContext, materialList } from '@/api/material'
import { MATERIAL_LIBRARY_ENTRY_ENABLED } from '@/config/material'
import { isMaterialReference } from '@/components/material/useMaterialLibrary'
import { chartAccentAvailable } from '@/components/material/cardPictures'
import { useAppStoreWithOut } from '@/store/modules/app'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { loadViewCategory } from '@/views/component/plugins-handler/viewCategoryApi'
import { CHART_TYPE_CONFIGS, selectableCharts } from '@/views/chart/components/editor/util/chart'
import { CANVAS_MATERIAL } from '@/custom-component/common/ComponentConfig'
import components, { findNewComponentFromList } from '@/custom-component/component-list'
import { createQueryView, createUserView } from '@/views/chart/components/editor/util/newChartView'
import { normalizeChartConfig } from '@/views/chart/components/js/panel/common/config'
import { adaptComponentTheme } from '@/utils/canvasStyle'
import { groupStyleRevert } from '@/utils/style'
import { historyAdaptor } from '@/utils/canvasUtils'
import { changeComponentSizeWithScale } from '@/utils/changeComponentsSizeWithScale'
import { forEachCanvasComponent } from '@/utils/canvasComponentTree'
import { guid } from '@/views/visualized/data/dataset/form/util'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { copyNativeChartFilter } from './nativeChartFilterTree'
import {
  initializeChartPresentation,
  initializeQueryActions,
  creationAppearance,
  materialBackground
} from './creationAppearance'

type Item = NativeCanvasSnapshot['componentData'][number]
interface Definition extends NativeInsertionEntry {
  render?: string
  staticMap?: object
}
export interface NativeInsertionCatalog {
  type: AuthoringCanvasType
  entries: NativeInsertionEntry[]
  definitions: Map<string, Definition>
}
interface ReuseSource {
  items: Item[]
  views: Record<string, ChartObj>
  name: string
  scale: number
  version: string
}
export interface NativeInsertionSources {
  chartAccent?: string
  catalog: NativeInsertionCatalog
  resources: Map<string, ReuseSource>
  fields: Map<string, Field[]>
}
const invalid = (): never => {
  throw new Error(useI18n('ai_authoring').t('outdated'))
}
const key = (component: string, type: string) => component + '&' + type
export const insertionDatasetFields = (
  sources: NativeInsertionSources,
  datasetId: string,
  type: string
) => sources.fields.get(key(datasetId, type))
const changesToInsert = (changes: NativeEditChange[]) =>
  changes.flatMap(c => (c.op === 'addComponent' ? [c.values] : []))

export async function loadNativeInsertionCatalog(
  type: AuthoringCanvasType
): Promise<NativeInsertionCatalog> {
  const { t } = useI18n()
  const definitions = new Map<string, Definition>()
  const register = (
    component: string,
    innerType: string,
    label: string,
    extra?: Partial<Definition>
  ) => {
    const entry = { component, innerType, label, ...extra }
    if (component === 'UserView' && !['rich-text', 'picture-group'].includes(innerType)) {
      const chart = { type: innerType, render: extra?.render }
      entry.axes = editableAuthoringAxes(chart).map(axis => '/' + axis)
      entry.axisRules = authoringAxisRules(chart)
    }
    definitions.set(key(component, innerType), entry)
  }
  for (const group of CHART_TYPE_CONFIGS) {
    for (const chart of selectableCharts(group.details)) {
      // Rich text and picture groups are offered in the text and media menus.
      if (group.display === 'hidden' && !['rich-text', 'picture-group'].includes(chart.value))
        continue
      if (!chart['isPlugin'])
        register('UserView', chart.value, chart.title, { render: chart.render })
    }
  }
  if (useAppStoreWithOut().getXpackValid) {
    const plugins = await loadViewCategory()
    for (const chart of plugins || []) {
      if (
        chart.chartValue &&
        chart.staticMap &&
        !definitions.has(key('UserView', chart.chartValue))
      )
        register('UserView', chart.chartValue, chart.chartTitle, {
          render: chart.render,
          staticMap: chart.staticMap
        })
    }
  }
  const names = ['VQuery', 'Picture', 'DeVideo', 'DeStreamMedia', 'DeTabs', 'DeFrame']
  if (type === 'dataV') names.push('ScrollText', 'DeTimeClock')
  for (const name of names) {
    const item = components.find(c => c.component === name)
    if (item) register(name, name, item.name)
  }
  if (type === 'dataV') {
    for (const group of CANVAS_MATERIAL) {
      for (const item of group.details) {
        register(group.category, item.value, 'title' in item ? item.title : item.value)
      }
    }
  }
  register('DeDecoration', 'DePageHeader', t('ai_authoring.art.header'))
  register('reuse', 'reuse', t('visualization.multiplexing'))
  return {
    type,
    definitions,
    entries: [...definitions.values()].map(({ component, innerType, label, axes, axisRules }) => ({
      component,
      innerType,
      label,
      ...(axes && { axes, axisRules })
    }))
  }
}

async function readableSource(id: string, type: AuthoringCanvasType): Promise<ReuseSource> {
  if (!/^[1-9]\d{0,18}$/.test(id) || String(dvMainStoreWithOut().dvInfo?.id) === id)
    return invalid()
  const attach = { source: 'main', taskId: null, resourceTable: 'core', dvType: type }
  const response = await findById(id, type, attach)
  const info = response.data
  if (!info || String(info.id) !== id || info.type !== type) return invalid()
  const items = JSON.parse(info.componentData)
  const style = JSON.parse(info.canvasStyleData)
  if (!Array.isArray(items) || !style || typeof style !== 'object') return invalid()
  historyAdaptor(style, items, info, attach, info.version)
  const choices: Item[] = []
  const collectVisible = (layer: Item[]) => {
    for (const item of layer) {
      if (
        item.category === 'hidden' ||
        item.dashboardHidden ||
        !item.isShow ||
        item.component === 'GroupArea'
      )
        continue
      if (!info.canvasViewInfo?.[item.id]?.configError) choices.push(item)
      if (item.component === 'DeTabs') {
        for (const tab of item.propValue || []) {
          if (!tab.hidden) collectVisible(tab.componentData || [])
        }
      }
    }
  }
  if (type === 'dashboard') collectVisible(items)
  return {
    items: type === 'dashboard' ? choices : items,
    views: info.canvasViewInfo || {},
    name: info.name,
    scale: Number(style['scale']) || 100,
    version: [info.contentId, info.updateTime, info.version].map(v => v ?? '').join('/')
  }
}

const chartBackground = (values: NativeInsertionValues) =>
  values['/component'] === 'UserView' &&
  !['picture-group', 'rich-text'].includes(values['/innerType'] ?? '')

const analysisChart = (kind: string, type?: string) =>
  kind === 'UserView' &&
  !!type &&
  !['indicator', 'metric-board', 'liquid', 'gauge', 'picture-group', 'rich-text'].includes(type)

const canInheritAccent = (values: NativeInsertionValues) =>
  !values['/material'] &&
  !!values['/bindings'] &&
  analysisChart(values['/component'], values['/innerType'])

async function sharedChartAccent(layer: readonly Item[]) {
  if (!MATERIAL_LIBRARY_ENTRY_ENABLED || !useAppStoreWithOut().getXpackValid) return
  const charts = layer.filter(item => analysisChart(item.component, item.innerType))
  if (charts.length < 2) return
  const counts = new Map<string, number>()
  for (const item of charts) {
    const bg = item.commonBackground
    if (!bg?.backgroundImageEnable || bg.backgroundType !== 'outerImage' || !bg.outerImage) continue
    const votes = (counts.get(bg.outerImage) || 0) + 1
    if (votes > charts.length / 2)
      return (await chartAccentAvailable(bg.outerImage, materialContext()))
        ? bg.outerImage
        : undefined
    counts.set(bg.outerImage, votes)
  }
}

async function validateMaterial(values: NativeInsertionValues) {
  const material = values['/material']
  if (!material) return
  if (
    values['/component'] !== 'Picture' &&
    values['/innerType'] !== 'DePageHeader' &&
    !chartBackground(values)
  )
    return invalid()
  await validateMaterialAsset(material)
}

export async function validateMaterialAsset(
  material: NonNullable<NativeInsertionValues['/material']>
) {
  if (isCanvasArtwork(material.reference)) return
  if (
    !isMaterialReference(material.reference) ||
    !MATERIAL_LIBRARY_ENTRY_ENABLED ||
    !useAppStoreWithOut().getXpackValid ||
    !(await materialCapabilities()).data?.available
  )
    return invalid()
  const query = { ...materialContext(), allSources: true, keyword: material.materialName }
  let page = 1
  while (true) {
    const { data } = await materialList(query, page, 100, false)
    if (
      data.records.some(
        item => item.name === material.materialName && item.reference === material.reference
      )
    )
      return
    if (!data.records.length || page * 100 >= Number(data.total)) return invalid()
    page++
  }
}

export async function hydrateNativeInsertions(
  catalog: NativeInsertionCatalog,
  changes: NativeEditChange[],
  stylePeers?: readonly Item[]
): Promise<NativeInsertionSources> {
  const resources = new Map<string, ReuseSource>()
  const insertions = changesToInsert(changes)
  const fields = new Map<string, Field[]>()
  for (const v of insertions) {
    const kind = v['/component']
    const reuse = kind === 'reuse'
    if (!catalog.definitions.has(key(kind, reuse ? 'reuse' : v['/innerType'] || '')))
      return invalid()
    const binding = v['/bindings']
    if (binding) {
      if (kind !== 'UserView' || !/^[1-9]\d{0,18}$/.test(binding.datasetId)) return invalid()
      const datasetKey = key(binding.datasetId, v['/innerType'])
      if (!fields.has(datasetKey)) {
        const data = await getFieldByDQ(binding.datasetId, '0', { type: v['/innerType'] })
        fields.set(datasetKey, [...data.dimensionList, ...data.quotaList])
      }
    }
    if (v['/material']) await validateMaterial(v)
    if (reuse) {
      const id = v['/resourceId']
      if (!id || !v['/sourceId']) return invalid()
      if (!resources.has(id)) resources.set(id, await readableSource(id, catalog.type))
      const source = resources.get(id)!
      const item = source.items.find(item => String(item.id) === v['/sourceId'])
      if (
        !item ||
        source.name !== v['/resourceName'] ||
        item.name !== v['/sourceName'] ||
        source.version !== v['/sourceVersion']
      )
        return invalid()
    }
  }
  const chartAccent =
    stylePeers && insertions.some(canInheritAccent)
      ? await sharedChartAccent(stylePeers)
      : undefined
  return { catalog, fields, resources, chartAccent }
}

export async function nativeInsertionsStillAvailable(
  sources: NativeInsertionSources,
  changes: NativeEditChange[]
) {
  const additions = changesToInsert(changes)
  if (!additions.length) return true
  const actual = await loadNativeInsertionCatalog(sources.catalog.type)
  if (
    !additions.every(v => {
      const id = key(v['/component'], v['/innerType'] || 'reuse')
      return (
        actual.definitions.has(id) &&
        isEqual(actual.definitions.get(id), sources.catalog.definitions.get(id))
      )
    })
  )
    return false
  if (sources.chartAccent && !(await chartAccentAvailable(sources.chartAccent, materialContext())))
    return false
  const check = await hydrateNativeInsertions(actual, changes)
  return isEqual(check.resources, sources.resources) && isEqual(check.fields, sources.fields)
}

function mediaUrl(value: string): string {
  if (
    typeof value !== 'string' ||
    value !== value.trim() ||
    value.length > 2048 ||
    !/^https?:\/\//i.test(value) ||
    /[\s\\]/.test(value)
  )
    return invalid()
  try {
    const url = new URL(value)
    if (url.hostname && !url.username && !url.password) return value
  } catch {
    // Use the same invalid-proposal feedback as native edits.
  }
  return invalid()
}

function initializeMedia(component: Item, values: NativeInsertionValues) {
  const kind = component.component
  const url = values['/url']
  const material = values['/material']
  if (material && !chartBackground(values)) {
    if (kind !== 'Picture' || url !== undefined) return invalid()
    component.propValue.url = material.reference
  }
  if (url !== undefined) {
    const location = mediaUrl(url)
    if (kind === 'Picture') component.propValue.url = location
    else if (kind === 'DeFrame')
      Object.assign(component.frameLinks, { src: location, isApp: false })
    else if (kind === 'DeVideo') {
      component.videoLinks.videoType = 'web'
      component.videoLinks.web.src = location
    } else if (kind === 'DeStreamMedia') {
      component.streamMediaLinks.videoType = 'flv'
      component.streamMediaLinks.flv.url = location
    } else return invalid()
  }
  const images = values['/images']
  const carousel = values['/carousel']
  const interval = values['/interval']
  if (images === undefined && carousel === undefined && interval === undefined) return
  if (component.innerType !== 'picture-group') return invalid()
  if (images !== undefined) {
    if (!Array.isArray(images) || !images.length || images.length > 10) return invalid()
    component.propValue.urlList = images.map(row => {
      if (!row || typeof row.name !== 'string' || !row.name.trim() || row.name.length > 128)
        return invalid()
      return { name: row.name, url: mediaUrl(row.url) }
    })
  }
  if (carousel !== undefined) {
    if (typeof carousel !== 'boolean') return invalid()
    component.carousel.enable = carousel
  }
  if (interval !== undefined) {
    if (!Number.isInteger(interval) || interval < 1 || interval > 3600) return invalid()
    component.carousel.time = interval
  }
}

function invalidBinding(view: ChartObj): never {
  const { t } = useI18n('ai_authoring')
  throw new Error(t('invalid_binding', { chart: view.title || view.type }))
}

function initializeNumericScale(view: ChartObj, range?: NativeInsertionBindings['range']) {
  const gauge = view.type === 'gauge'
  const liquid = view.type === 'liquid'
  if (range) {
    const { min = 0, max } = range
    if (
      (!gauge && !liquid) ||
      !Number.isFinite(max) ||
      max <= 0 ||
      !Number.isFinite(min) ||
      min >= max ||
      (liquid && min !== 0)
    )
      return invalidBinding(view)
    const misc = view.customAttr.misc
    if (gauge) {
      misc.gaugeMinType = misc.gaugeMaxType = 'fix'
      misc.gaugeMin = min
      misc.gaugeMax = max
    } else {
      misc.liquidMaxType = 'fix'
      misc.liquidMax = max
    }
  }
  if (liquid) {
    // The native automatic upper bound can be the metric itself. Without an
    // actual target a "100%" caption would not describe a business result.
    view.customAttr.label.showQuota = true
    view.customAttr.label.showProportion = !!range
  }
}

export function configureChartBinding(
  view: ChartObj,
  binding: NativeInsertionBindings,
  fields: Field[],
  existingChart = false
) {
  const dataset = {
    id: binding.datasetId,
    name: view.title || '',
    fields: fields.map(field => ({ ...field, id: String(field.id) }))
  }
  const metrics = binding.metrics || []
  const counts = new Set(metrics.filter(isCountMetric).map(metric => metric.fieldId))
  const source = { datasetId: binding.datasetId, fields, counts }
  if (!applyAuthoringDataset(view, binding.datasetId, source)) return invalid()
  const axes = Object.entries(binding.axes || {})
  for (const [path, ids] of axes) {
    if (!applyAuthoringAxis(view, path, ids, source)) return invalidBinding(view)
  }
  const dimensions = binding.dimensions || []
  const ordered = [...dimensions, ...metrics].some(option => option.sort != null)
  applyAuthoringLimit(view, binding.limit, view.title || view.type, !existingChart)
  const used = new Set<(typeof dimensions)[number] | (typeof metrics)[number]>()
  for (const axis of editableAuthoringAxes(view)) {
    for (const field of view[axis] || []) {
      const matches = metrics.filter(m => m.fieldId === String(field.id))
      // Match full-page binding. An explicit measure order supersedes the default date order.
      if (ordered && !existingChart) field.sort = 'none'
      const dimension = dimensions.find(d => d.fieldId === String(field.id))
      if (dimension && (!matches.length || field.groupType === 'd')) {
        if (dimension.dateStyle) {
          if (field.deType !== 1) return invalid()
          Object.assign(field, { dateStyle: dimension.dateStyle })
        }
        if (dimension.sort != null) field.sort = dimension.sort
        used.add(dimension)
      } else if (matches.length) {
        const metric = matches.find(item => !used.has(item)) || matches[0]
        const spec = dataset.fields.find(f => f.id === String(field.id))
        if (!spec) return invalid()
        const options = axisFor(spec, undefined, metric)
        field.summary = options.summary
        if (metric.sort != null) field.sort = metric.sort
        if (!existingChart && metric.unit)
          Object.assign(field, { formatterCfg: options.formatterCfg })
        used.add(metric)
      }
    }
  }
  if ([...dimensions, ...metrics].some(field => !used.has(field))) return invalid()
  if (binding.filters?.length)
    Object.assign(view, { customFilter: buildFilters(binding.filters, dataset) })
  if (!existingChart) {
    initializeNumericScale(view, binding.range)
    if (binding.pointMode) {
      if (view.type !== 'multi-scatter') return invalidBinding(view)
      Object.assign(view.customAttr.misc, { scatterPointMode: binding.pointMode })
    }
  }
  if (!existingChart && metrics.some(metric => metric.unit)) applyMetricFormats(view)
  const populated = axes.some(([, ids]) => ids.length)
  if (populated && !validAuthoringAxisCombination(view)) return invalidBinding(view)
  return populated
}

export function createNativeInsertion(
  values: NativeInsertionValues,
  canvas: NativeCanvasSnapshot,
  canvasId: string,
  sources: NativeInsertionSources,
  originalViews: NativeCanvasSnapshot['canvasViewInfo'] = canvas.canvasViewInfo
) {
  const { type, definitions } = sources.catalog
  const kind = values['/component']
  const innerType = values['/innerType']
  const definition = definitions.get(key(kind, innerType || ''))
  if (!definition || !innerType || kind === 'reuse') return invalid()
  const component = findNewComponentFromList(
    kind === 'DeGraphical' ? innerType : kind,
    innerType,
    { value: canvas.canvasStyleData.dashboard.themeColor },
    definition.staticMap
  )
  if (!component) return invalid()
  Object.assign(component, { id: guid(), canvasId })
  if (kind === 'UserView') {
    component.name = component.label = definition.label
    component.render = definition.render
  }
  if (values['/name']) component.name = component.label = values['/name']
  if (values['/text'] !== undefined) {
    const html = escape(values['/text']).replace(/\r\n|\r|\n/g, '<br>')
    if (innerType === 'rich-text') {
      const size = values['/fontSize']
      const color = values['/fontColor']
      const weight = values['/fontWeight']
      if (size !== undefined && (!Number.isInteger(size) || size < 8 || size > 144))
        return invalid()
      if (color !== undefined && (typeof color !== 'string' || !/^#[0-9a-fA-F]{6}$/.test(color)))
        return invalid()
      if (weight !== undefined && weight !== 'normal' && weight !== 'bold') return invalid()
      const styles = [
        size && 'font-size: ' + size + 'px',
        color && 'color: ' + color,
        weight && 'font-weight: ' + weight
      ].filter(Boolean)
      component.propValue.textValue = styles.length
        ? sanitizeRichTextHtml('<span style="' + styles.join('; ') + '">' + html + '</span>')
        : html
    } else if (kind === 'ScrollText') component.propValue = html
    else return invalid()
  }
  const header = kind === 'DeDecoration' && innerType === 'DePageHeader'
  if (!header) initializeMedia(component, values)
  if (kind === 'VQuery') {
    component.propValue = []
    const queryView = createQueryView(
      component,
      canvas.canvasStyleData.component.filterStyle,
      component.name
    )
    initializeQueryActions(queryView.customStyle.component)
    canvas.canvasViewInfo[component.id] = queryView as unknown as ChartObj
  }
  if (kind === 'UserView') {
    const font = useAppearanceStoreWithOut().fontList.find(f => f.isDefault)
    const view = createUserView(component, font)
    const binding = values['/bindings']
    if (binding) {
      const fields = sources.fields.get(key(binding.datasetId, innerType))
      if (!fields) return invalid()
      if (configureChartBinding(view, binding, fields)) component.state = 'ready'
      if (binding.filterSource != null) {
        const source = originalViews[binding.filterSource]
        if (!source || String(source.tableId) !== binding.datasetId || binding.filters?.length)
          return invalid()
        view.customFilter =
          copyNativeChartFilter(
            source.customFilter,
            new Set(fields.map(field => String(field.id)))
          ) ?? invalid()
      }
    }
    canvas.canvasViewInfo[component.id] = view
  }
  if (kind === 'DeTabs') {
    const titles = values['/tabs']
    if (titles !== undefined) {
      if (
        !Array.isArray(titles) ||
        !titles.length ||
        titles.length > 128 ||
        titles.some(t => typeof t !== 'string' || !t.trim() || t.length > 128)
      )
        return invalid()
      component.propValue = titles.map(title => ({
        name: guid(),
        title,
        hidden: false,
        componentData: [],
        closable: true
      }))
    }
    component.editableTabsValue = component.propValue[0].name
  }
  if (kind === 'DeDecoration')
    Object.assign(component.style, {
      borderWidth: 0,
      innerPadding: { mode: 'uniform', top: 0, right: 0, bottom: 0, left: 0 }
    })
  if (type === 'dataV') changeComponentSizeWithScale(component, canvas.canvasStyleData.scale)
  adaptComponentTheme(component, canvas.canvasStyleData, canvas.canvasViewInfo, type)
  if (kind === 'UserView') initializeChartPresentation(canvas.canvasViewInfo[component.id])
  if (chartBackground(values) && values['/material']) {
    Object.assign(component.commonBackground, materialBackground(values['/material'].reference))
  } else if (
    sources.chartAccent &&
    canInheritAccent(values) &&
    component.commonBackground &&
    !component.commonBackground.backgroundImageEnable
  ) {
    Object.assign(component.commonBackground, materialBackground(sources.chartAccent))
  }
  if (header) {
    const art = values['/artwork']
    const appearance = creationAppearance(type, canvas.canvasStyleData.dashboard.themeColor, {
      version: 1,
      pattern: art?.pattern ?? 'flow',
      composition: 'balanced',
      intensity: art?.intensity ?? 82,
      accent: art?.accent,
      caption: art?.caption,
      effects: art && { block: art.block, icon: art.icon, motion: art.motion },
      asset: values['/material'],
      marks: {}
    })
    appearance.header(component, values['/name'] || definition.label)
    component.canvasId = canvasId
  }
  return component
}

export function copyNativeInsertions(
  additions: NativeInsertionValues[],
  sources: NativeInsertionSources,
  canvas: NativeCanvasSnapshot,
  canvasId: string,
  columns: number
) {
  const copies = new Map<NativeInsertionValues, Item>()
  for (const [resourceId, source] of sources.resources) {
    const selections = additions.filter(
      v => v['/component'] === 'reuse' && v['/resourceId'] === resourceId
    )
    // A selected Tab and a separately selected descendant must receive independent
    // copies. Disjoint selections share an ID map so filters can target their copied charts.
    const batches: { rows: NativeInsertionValues[]; members: Set<string> }[] = []
    for (const selection of selections) {
      const root =
        source.items.find(item => String(item.id) === selection['/sourceId']) || invalid()
      const members: string[] = []
      forEachCanvasComponent([root], item => members.push(String(item.id)))
      const batch = batches.find(group => members.every(id => !group.members.has(id))) || {
        rows: [],
        members: new Set<string>()
      }
      if (!batch.rows.length) batches.push(batch)
      batch.rows.push(selection)
      members.forEach(id => batch.members.add(id))
    }
    for (const { rows: batch } of batches) {
      const roots = batch.map(v =>
        cloneDeep(source.items.find(item => String(item.id) === v['/sourceId']) || invalid())
      )
      const ids: Record<string, string> = Object.create(null)
      forEachCanvasComponent(roots, c => {
        ids[String(c.id)] = guid()
        if (c.component === 'VQuery') {
          if (!Array.isArray(c.propValue)) c.propValue = []
          for (const row of c.propValue as { id: string }[]) ids[row.id] = guid()
        }
      })
      // Use the copy/paste ID and mobile-state rules, then remap only structural
      // query references. Plain text or field IDs that contain another ID stay intact.
      const cloned = deepCopyTabItemHelper(canvasId, roots, ids)
      for (const [oldId, newId] of Object.entries(ids)) {
        const view = source.views[oldId]
        if (view)
          canvas.canvasViewInfo[newId] = {
            ...normalizeChartConfig(view),
            id: newId,
            linkageActive: false,
            jumpActive: false
          }
      }
      const repair = (
        component: Item,
        parent: string,
        parentStyle?: { width: number; height: number }
      ) => {
        component.canvasId = parent
        if (
          sources.catalog.type === 'dataV' &&
          parentStyle &&
          !['left', 'top', 'width', 'height'].every(key =>
            Number.isFinite(component.groupStyle?.[key])
          )
        ) {
          component.groupStyle ||= {}
          groupStyleRevert(component, parentStyle)
        }
        if (component.component === 'Group')
          component.propValue.forEach(child =>
            repair(child, 'Group-' + component.id, component.style)
          )
        if (['DeTabs', 'DeScreen'].includes(component.component))
          for (const tab of component.propValue) {
            if (!Array.isArray(tab.componentData)) continue
            const parentId = component.id + '--' + tab.name
            if (component.component === 'DeScreen')
              tab.componentData = deepCopyTabItemHelper(parentId, tab.componentData, ids)
            const bounds = {
              width: component.style.width,
              height: Math.max(1, component.style.height - (component.style.showTabTitle ? 46 : 0))
            }
            tab.componentData.forEach(child => repair(child, parentId, bounds))
          }
        if (component.component !== 'VQuery') return
        if (!canvas.canvasViewInfo[component.id]) {
          canvas.canvasViewInfo[component.id] = createQueryView(
            component,
            canvas.canvasStyleData.component.filterStyle,
            component.name
          ) as unknown as ChartObj
        }
        for (const row of component.propValue) {
          row.checkedFields = (row.checkedFields || [])
            .filter(id => Object.hasOwn(ids, id))
            .map(id => ids[id])
          for (const prop of Object.keys(row).filter(k => k.startsWith('checkedFieldsMap'))) {
            if (!row[prop] || Array.isArray(row[prop]) || typeof row[prop] !== 'object') continue
            row[prop] = Object.fromEntries(
              Object.entries(row[prop]).flatMap(([id, value]) =>
                Object.hasOwn(ids, id) ? [[ids[id], value]] : []
              )
            )
          }
          if (row.field?.chartId) row.field.chartId = ids[row.field.chartId]
        }
        if (Array.isArray(component.cascade)) {
          component.cascade = component.cascade.filter(
            chain =>
              Array.isArray(chain) &&
              chain.every(c => ids[c.queryId || c.datasetId?.split('--')[1]])
          )
          for (const chain of component.cascade)
            for (const row of chain) {
              if (row.queryId) row.queryId = ids[row.queryId]
              if (row.datasetId) {
                const parts = row.datasetId.split('--')
                if (parts.length > 1) parts[1] = ids[parts[1]] || parts[1]
                row.datasetId = parts.join('--')
              }
            }
        }
      }
      cloned.forEach((item, i) => {
        repair(item, canvasId)
        item.category = 'base'
        const style = canvas.canvasStyleData
        const scale = Number(style.scale) || 100
        const adapt = batch[i]['/adaptTheme'] ?? dvMainStoreWithOut().multiplexingStyleAdapt
        if (adapt) {
          item.sizeX = Math.max(1, Math.floor(columns / 2))
          item.sizeY = 14
          item.style.width = (style.width * scale) / 300
          item.style.height = (style.height * scale) / 300
          adaptComponentTheme(item, style, canvas.canvasViewInfo, sources.catalog.type)
        } else {
          item.style.width *= scale / source.scale
          item.style.height *= scale / source.scale
        }
        copies.set(batch[i], item)
      })
    }
  }
  return copies
}
