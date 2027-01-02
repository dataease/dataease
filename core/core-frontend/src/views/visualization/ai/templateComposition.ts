import { cloneDeep, pick } from 'lodash-es'
import { useI18n } from '@/hooks/web/useI18n'
import { findNewComponentFromList } from '@/custom-component/component-list'
import { createQueryView, createUserView } from '@/views/chart/components/editor/util/newChartView'
import { normalizeCanvasStyle } from '@/utils/normalizeCanvasStyle'
import { adaptCurTheme, adaptTitleFontFamily } from '@/utils/canvasStyle'
import type { AuthoringPlan, ReferenceBox } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { PageReference } from './referenceSelection'
import type { TemplateLayer } from './templateDesign'
import chartViewManager from '@/views/chart/components/js/panel'
import { validAuthoringAxisCombination } from './authoringChartAxes'
import { abbreviatedTitle, annualCaption, missingTemplateData } from './templateHeadings'
import { restoreTemplateChartStyle } from './templateStyleBinding'
import { templateText } from './templateAppearance'
import { groupSizeStyleAdaptor, groupItemStyleAdaptor } from '@/utils/style'
import { useAppearanceStoreWithOut } from '@/store/modules/appearance'
import {
  CHART_FONT_FAMILY_MAP,
  CHART_TYPE_CONFIGS
} from '@/views/chart/components/editor/util/chart'
import { applyMetricFormats } from './authoringChartOptions'

type Page = NativeCanvasSnapshot & { componentIds: Record<string, string> }
type Component = Page['componentData'][number]
type Tab = { name: string; title: string; componentData: Component[]; closable?: boolean }
type MakeId = (key: string) => string

// An approved chart supplies only fields, query scope and ordering. Keep
// the renderer, styles and axes of the destination, never demo data or IDs.
function bindFields(view: ChartObj, base: ChartObj, layer: TemplateLayer) {
  const { type } = layer
  const dimensions = cloneDeep([
    ...(base.xAxis || []),
    ...(base.xAxisExt || []),
    ...(base.extStack || [])
  ])
  const values = cloneDeep([...(base.yAxis || []), ...(base.yAxisExt || [])])
  if (type === 'table-info') {
    const all = [...dimensions, ...values].filter(f => String(f.id) !== '-1' && !f.agg)
    view.xAxis = Array.from(new Map(all.map(f => [f.id, f])).values())
    if (!view.xAxis.length) return false
    for (const f of view.xAxis) f.summary = ''
    view.yAxis = []
  } else {
    const mix = type.startsWith('chart-mix')
    const stack = type.includes('stack')
    const split = stack || mix || type === 'line' || type === 'bar-group' || type === 'sankey'
    view.xAxis = split ? dimensions.slice(0, 1) : dimensions
    view.xAxisExt = split && !stack && type !== 'chart-mix' ? dimensions.slice(1) : []
    view.extStack = stack ? dimensions.slice(1) : []
    view.extBubble = mix ? cloneDeep(dimensions.slice(1)) : []
    const dual = mix || type === 'progress-bar' || type === 'bidirectional-bar'
    view.yAxis = dual ? values.slice(0, 1) : values
    view.yAxisExt = dual ? values.slice(1) : []
    if (mix) {
      for (const axis of ['yAxis', 'yAxisExt'] as const) {
        view[axis].forEach((field, i) => {
          const kind = layer.plot?.fieldStyles?.[axis]?.[i]?.chartType
          field.chartType =
            kind === 'line' || kind === 'bar' ? kind : axis === 'yAxis' ? 'bar' : 'line'
        })
      }
    }
  }
  Object.assign(view, cloneDeep(pick(base, 'tableId', 'customFilter', 'resultMode', 'resultCount')))
  applyMetricFormats(view)
  return true
}

function registeredChart(type: string) {
  return CHART_TYPE_CONFIGS.flatMap(group => group.details).find(chart => chart.value === type)
}

function makeComponent(layer: TemplateLayer, theme: string) {
  const { source } = layer
  const c: Component =
    findNewComponentFromList(source.component, source.innerType || source.component, {
      value: theme
    }) || {}
  // This is the server's presentation-only projection. Never copy sample
  // actions, filters, linkages or arbitrary keys into an editor component.
  Object.assign(
    c,
    cloneDeep(
      pick(
        source,
        'component',
        'innerType',
        'groupStyle',
        'render',
        'category',
        'formatInfo',
        'titleBackground',
        'carousel',
        'matrixStyle',
        'x',
        'y',
        'sizeX',
        'sizeY',
        'isShow'
      )
    )
  )
  // Older marketplace exports can pair a native type with a retired
  // renderer. Without a view instance no data request is ever started.
  if (c.component === 'UserView' && !chartViewManager.getChartView(c.render, c.innerType)) {
    const renderer = registeredChart(c.innerType)?.render
    if (renderer) c.render = renderer
  }
  c.style = Object.assign(c.style || {}, cloneDeep(source.style))
  c.commonBackground = Object.assign(c.commonBackground || {}, cloneDeep(source.commonBackground))
  // Native shape labels are scalar strings. Assigning image options to a
  // boxed string turns it into a character map on snapshot / redo.
  const decorationOptions =
    layer.kind === 'decoration' &&
    (c.propValue == null || (typeof c.propValue === 'object' && !Array.isArray(c.propValue)))
  if (decorationOptions || layer.type === 'rich-text') {
    c.propValue = Object.assign(
      c.propValue || {},
      cloneDeep(
        pick(
          source.propValue,
          'url',
          'flip',
          'format',
          'fontFamily',
          'fontSize',
          'fontWeight',
          'color',
          'verticalAlign'
        )
      )
    )
  }
  return c
}

export function composeTemplate(
  page: Page,
  plan: AuthoringPlan,
  ref: PageReference,
  makeId: MakeId,
  columns: number,
  grid: { width: number; height: number }
): Page {
  const native = ref.native
  const { style, layers, slots, assets, assignments } = native
  const { componentIds, canvasStyleData: canvas } = page
  const { t } = useI18n('ai_authoring')
  function missingLabel(layer: TemplateLayer) {
    const reason = missingTemplateData(layer)
    if (reason) return reason
    if (layer.type === 'rich-text') return useI18n().t('components.rich_text')
    return registeredChart(layer.type)?.title || t('reference.unbound')
  }
  const screen = canvas.dvType === 'dataV'
  Object.assign(
    canvas,
    cloneDeep(
      pick(
        style,
        'themeId',
        'backgroundColor',
        'backgroundColorSelect',
        'backgroundImageEnable',
        'background',
        'backgroundType',
        'opacity',
        'color',
        'fontFamily',
        'fontSize',
        'component',
        'openCommonStyle'
      )
    )
  )
  Object.assign(
    canvas.dashboard,
    cloneDeep(pick(style.dashboard, 'themeColor', 'gapMode', 'gap', 'backgroundColor', 'showGrid'))
  )
  if (screen)
    Object.assign(canvas, {
      width: native.width,
      height: native.height,
      scale: 100,
      scaleWidth: 100,
      scaleHeight: 100
    })
  normalizeCanvasStyle(canvas, canvas.dvType)
  const scale = screen ? 1 : columns / native.width
  const views: Record<string, ChartObj> = {}
  const placed = new Map<string, ReferenceBox>()
  const bySource = new Map(layers.map(l => [l.source, l]))
  const bound = new Set<string>()
  const query = page.componentData.find(c => c.component === 'VQuery')
  const main = layers.find(l => l.kind === 'heading')
  const missing = new Map<string, string>()
  const fonts = useAppearanceStoreWithOut().fontList
  native.readouts = new Map()
  function build(source: Component, canvasId: string): Component[] {
    const layer = bySource.get(source)
    if (!layer) return []
    const { kind, type, index, rect } = layer
    const c = makeComponent(layer, canvas.dashboard.themeColor)
    const key = assignments.get(index)?.[0]
    const original = componentIds[key]
    const base = page.canvasViewInfo[original]
    const querySlot = kind === 'query' && query && !views[query.id]
    c.id = querySlot
      ? query.id
      : base && !bound.has(original)
      ? original
      : makeId(layer === main ? '__page_header' : '__template_layer_' + index)
    c.canvasId = canvasId
    c.state = 'ready'
    if (!screen && !layer.group && scale !== 1) {
      const x = Math.round(rect.left * scale)
      c.x = x + 1
      c.sizeX = Math.max(1, Math.round((rect.left + rect.width) * scale) - x)
    }
    if (kind === 'container') {
      if (type === 'Group')
        c.propValue = source.propValue.flatMap((child: Component) => build(child, 'Group-' + c.id))
      else {
        c.propValue = source.propValue.map((tab: Tab, i: number) => {
          const name = makeId('__template_tab_' + index + '_' + i)
          const componentData = tab.componentData.flatMap(child => build(child, c.id + '--' + name))
          const anchor = slots.find(l => l.tab?.parent === index && l.tab.position === i)
          const chartKey = anchor && assignments.get(anchor.index)?.[0]
          const spec = plan.charts.find(x => x.key === chartKey)
          const current = componentData.find(child => views[child.id]?.tableId)
          const chart = views[current?.id]
          const field = chart?.yAxis?.[0]?.name?.split(/[（(]/)[0]
          const category = chart?.xAxis?.[0]?.name
          const title =
            anchor?.box.role === 'share' && field && category
              ? i === 0
                ? category
                : field
              : spec
              ? abbreviatedTitle(spec.title, native.captions?.get(anchor.index))
              : componentData[0]?.name
          if (screen) {
            // Native tabs measure their content box with clientWidth/clientHeight.
            const parent = {
              width: Math.round(c.style.width),
              height: Math.round(c.style.height) - (c.style.showTabTitle ? 46 : 0)
            }
            componentData.forEach((child, j) => {
              if (child.groupStyle?.width && child.groupStyle?.height)
                groupItemStyleAdaptor(child, parent)
              if (child.component === 'Group') groupSizeStyleAdaptor(child)
              if (!i) child._dragId = j
            })
          }
          return {
            name,
            title: title || t('reference.unbound'),
            componentData,
            closable: tab.closable
          }
        })
        c.editableTabsValue = c.propValue[0]?.name
      }
      if (type === 'Group' && screen) groupSizeStyleAdaptor(c)
    } else if (kind === 'query') {
      c.propValue = querySlot ? cloneDeep(query.propValue) : []
      views[c.id] = querySlot
        ? page.canvasViewInfo[query.id]
        : (createQueryView(c, canvas.component.filterStyle, c.name) as unknown as ChartObj)
    } else if (c.component === 'UserView') {
      const view = cloneDeep(createUserView(c))
      adaptCurTheme(view.customStyle, view.customAttr, canvas)
      adaptTitleFontFamily(canvas.fontFamily, view)
      // Validate before installing the bindings. An unsupported axis
      // cannot leave a partial tableId, filter or series in the preview.
      const candidate = base && cloneDeep(view)
      const active =
        candidate &&
        chartViewManager.getChartView(candidate.render, candidate.type) &&
        bindFields(candidate, base, layer) &&
        validAuthoringAxisCombination(candidate)
      if (active) {
        Object.assign(view, candidate)
        bound.add(original)
      } else if (kind === 'data') {
        missing.set(c.id, missingLabel(layer))
        // Native empty-view icons contain illustrative numbers or maps.
        // Keep the original chart editable, but never present such artwork
        // as data in an AI-generated template.
        Object.assign(c, { awaitingTemplateData: true })
      }
      const title =
        kind === 'heading'
          ? plan.name
          : kind === 'caption'
          ? native.sections?.get(index) || t('reference.indicatorGroup')
          : active
          ? type === 'table-info' && base.type !== 'table-info'
            ? t('reference.detailFields', {
                fields: view.xAxis.map(field => field.name.split(/[（(]/)[0]).join(' · ')
              })
            : annualCaption(base.title)
          : missingTemplateData(layer) || t('reference.unbound')
      c.label = c.name = view.title = title
      restoreTemplateChartStyle(view, layer)
      const text = view.customStyle.text
      if (
        text?.fontFamily &&
        !CHART_FONT_FAMILY_MAP[text.fontFamily] &&
        !fonts.some(f => f.name === text.fontFamily)
      )
        text.fontFamily = fonts.find(f => f.isDefault)?.name || canvas.fontFamily
      if (type === 'rich-text') {
        const pad = c.commonBackground?.innerPadding
        const inset = pad?.mode === 'uniform' ? 2 * pad.top : (pad?.left || 0) + (pad?.right || 0)
        const width = Math.max(1, rect.width * (screen ? 1 : grid.width) - (inset || 0))
        Object.assign(c.propValue, { innerType: view.type, render: view.render })
        if (active)
          native.readouts.set(c.id, {
            index,
            width,
            formats: view.yAxis.map(axis => cloneDeep(axis.formatterCfg))
          })
        c.propValue.textValue = templateText(layer, native, view, width)
      }
      views[c.id] = view
    }
    if (kind === 'data' || kind === 'heading' || kind === 'query')
      placed.set(c.id, {
        ...layer.box,
        x: rect.left * scale,
        y: rect.top,
        w: rect.width * scale,
        h: rect.height
      })
    return [c]
  }
  const final = native.roots.flatMap(c => build(c, 'canvas-main'))
  ref.placed = placed
  ref.adapted = false
  ref.underlays = new Set(
    final.filter(c => c.component !== 'UserView' && c.component !== 'VQuery').map(c => c.id)
  )
  ref.frames = new Map([...placed].map(([id, { x, y, w, h }]) => [id, { x, y, w, h }]))
  ref.limits = new Map(ref.frames)
  native.summary = {
    total: slots.length,
    retained: slots.length - missing.size,
    updated: missing.size,
    omittedImages: native.omittedImages,
    repeated: slots.length - missing.size - bound.size,
    pending: [...new Set(missing.values())].join(t('editor.list_separator')),
    decoration: layers.filter(l => l.kind === 'decoration').length
  }
  const materialBundle = assets.materialBundle
  const used = new Set(
    JSON.stringify([canvas, final]).match(/material-file:\/\/[a-zA-Z0-9-]+/g) || []
  )
  const files = materialBundle?.files.filter(f => used.has(f.reference))
  return {
    ...page,
    componentData: final,
    canvasViewInfo: views,
    templateAssets: {
      ...assets,
      materialBundle: files?.length ? { ...materialBundle, files } : undefined
    }
  }
}
