import type {
  AuthoringTemplate,
  ReferenceBox,
  ReferenceRole,
  TemplateAssets,
  TemplatePlot
} from '@/api/visualization/authoringTypes'
import { historyAdaptor } from '@/utils/canvasUtils'
import { templateTextParts } from './templateRichText'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { PageReference, TemplateChoice } from './referenceSelection'
import { lightness, surfaceColor } from './referenceImage'

export interface TemplateRect {
  left: number
  top: number
  width: number
  height: number
}

export interface TemplateLayer {
  index: number
  kind: 'decoration' | 'caption' | 'data' | 'query' | 'heading' | 'container'
  type: string
  source: NativeCanvasSnapshot['componentData'][number]
  plot?: TemplatePlot
  text?: ReturnType<typeof templateTextParts>
  font?: number
  rect: TemplateRect
  box: ReferenceBox
  group?: number
  tab?: { parent: number; position: number }
}

export interface TemplateComposition {
  theme: 'light' | 'dark'
  paper?: string
  assets: TemplateAssets
  style: NativeCanvasSnapshot['canvasStyleData']
  width: number
  height: number
  layers: TemplateLayer[]
  slots: TemplateLayer[]
  omittedImages?: number
  summary?: {
    omittedImages?: number
    total: number
    retained: number
    updated: number
    decoration: number
    pending?: string
    repeated?: number
  }
  roots: NativeCanvasSnapshot['componentData']
  assignments?: Map<number, string[]>
  captions?: Map<number, string>
  sections?: Map<number, string>
  readouts?: Map<string, { index: number; width: number; formats: Axis['formatterCfg'][] }>
}

export const centerX = (r: TemplateRect) => r.left + r.width / 2
export const centerY = (r: TemplateRect) => r.top + r.height / 2
export function coverage(region: TemplateRect, target: TemplateRect) {
  const w =
    Math.min(region.left + region.width, target.left + target.width) -
    Math.max(region.left, target.left)
  const h =
    Math.min(region.top + region.height, target.top + target.height) -
    Math.max(region.top, target.top)
  return (Math.max(w, 0) * Math.max(h, 0)) / (target.width * target.height)
}

function role(type: string): ReferenceRole {
  if (['indicator', 'rich-text', 'gauge', 'liquid', 'indicator-simple'].includes(type))
    return 'metric'
  if (type.startsWith('table')) return 'table'
  if (['map', 'bubble-map', 'flow-map', 'symbol-map'].includes(type)) return 'map'
  if (type.includes('pie') || ['rose', 'treemap', 'tree-map'].includes(type)) return 'share'
  if (/^(line|area|chart-mix)/.test(type)) return 'trend'
  if (type.includes('horizontal') || type === 'progress-bar' || type === 'bidirectional-bar')
    return 'rank'
  return 'plot'
}

function normalized(r: TemplateRect, width: number, height: number, type: string): ReferenceBox {
  const x = Math.max(0, Math.min(999, Math.round((1000 * r.left) / width)))
  const y = Math.max(0, Math.min(999, Math.round((1000 * r.top) / height)))
  return {
    x,
    y,
    w: Math.min(1000 - x, Math.max(1, Math.round((1000 * r.width) / width))),
    h: Math.min(1000 - y, Math.max(1, Math.round((1000 * r.height) / height))),
    role: role(type),
    type: /^[a-z][a-z0-9-]{0,31}$/.test(type) ? type : undefined
  }
}

function collect(
  data: AuthoringTemplate,
  style: TemplateComposition['style'],
  roots: NativeCanvasSnapshot['componentData']
) {
  const screen = data.type === 'dataV'
  const width = screen ? style.width : 18 * style.dashboard.matrixBase
  const height = screen
    ? style.height
    : Math.max(1, ...roots.map(c => Number(c.y) - 1 + Number(c.sizeY)))
  if (!Number.isFinite(width) || !Number.isFinite(height) || width < 1 || height < 1) throw Error()
  const layers: TemplateLayer[] = []
  let sequence = 0
  function visit(
    source: NativeCanvasSnapshot['componentData'][number],
    parent?: TemplateRect,
    group?: number,
    tab?: TemplateLayer['tab']
  ) {
    if (
      source.isShow === false ||
      source.category === 'hidden' ||
      source.isPlugin ||
      (!screen && source.dashboardHidden)
    )
      return
    const index = ++sequence
    const { component, propValue, groupStyle: g } = source
    const rect: TemplateRect =
      group && parent && g && g.width > 0 && g.height > 0
        ? {
            left: parent.left + parent.width * g.left,
            top: parent.top + parent.height * g.top,
            width: parent.width * g.width,
            height: parent.height * g.height
          }
        : screen
        ? {
            left: (parent?.left || 0) + Number(source.style.left),
            top: (parent?.top || 0) + Number(source.style.top),
            width: Number(source.style.width),
            height: Number(source.style.height)
          }
        : {
            left: source.x - 1,
            top: source.y - 1,
            width: Number(source.sizeX),
            height: Number(source.sizeY)
          }
    if (!Object.values(rect).every(Number.isFinite) || rect.width <= 0 || rect.height <= 0) return
    const plot = data.plots[String(source.id)]
    const type = component === 'UserView' ? plot?.type || source.innerType : component
    const box = normalized(rect, width, height, type)
    const layer: TemplateLayer = { index, kind: 'data', source, plot, type, rect, box, group, tab }
    layers.push(layer)
    if (component === 'Group') {
      layer.kind = 'container'
      for (const child of propValue) visit(child, rect, index, tab)
    } else if (component === 'DeTabs' || component === 'DeScreen') {
      layer.kind = 'container'
      for (const [position, page] of propValue.entries()) {
        for (const child of page.componentData)
          visit(child, rect, undefined, { parent: index, position })
      }
    } else if (component === 'VQuery') {
      layer.kind = 'query'
      box.role = 'query'
    } else if (component === 'UserView' && type === 'rich-text') {
      const html = propValue?.textValue || ''
      layer.text = templateTextParts(html)
      layer.font =
        Math.max(0, ...Array.from(html.matchAll(/font-size:\s*([\d.]+)px/gi), m => Number(m[1]))) ||
        16
      if (!layer.text.values) {
        layer.kind =
          box.y < 66 && (box.w >= 180 || (layer.font >= 32 && box.y < 28)) ? 'heading' : 'caption'
        if (layer.kind === 'heading') box.role = 'header'
      } else if (layer.font >= 60) box.type = 'primary'
    } else if (component !== 'UserView') layer.kind = 'decoration'
  }
  for (const source of roots) visit(source)
  const mast = layers
    .filter(l => l.kind === 'heading')
    .sort((a, b) => b.rect.width * b.font - a.rect.width * a.font)[0]
  for (const l of layers) {
    if (l.kind === 'heading' && l !== mast && coverage(mast.rect, l.rect) < 0.8) l.kind = 'caption'
  }
  return { layers, width, height }
}

// The legacy density adapter visits children recursively, and so does the
// history walk. Present each template layer to it exactly once. A second
// conversion can make a tab wider than its editor grid before the first undo.
function adaptTemplateHistory(
  data: AuthoringTemplate,
  style: TemplateComposition['style'],
  roots: NativeCanvasSnapshot['componentData']
) {
  const adapt = (items: typeof roots) =>
    historyAdaptor(
      style,
      items,
      { type: data.type },
      { resourceTable: 'snapshot', dvType: data.type },
      data.version
    )
  if (data.type !== 'dashboard' || (data.version && data.version !== 2)) return adapt(roots)

  type Item = (typeof roots)[number]
  const flat: Item[] = []
  const nested = new Map<Item, Item['propValue']>()
  function visit(item: Item) {
    flat.push(item)
    if (!Array.isArray(item.propValue) || !['Group', 'DeTabs'].includes(item.component)) return
    const children = item.propValue
    nested.set(item, children)
    item.propValue = []
    if (item.component === 'Group') children.forEach(visit)
    else for (const tab of children) tab.componentData?.forEach(visit)
  }
  try {
    roots.forEach(visit)
    adapt(flat)
  } finally {
    nested.forEach((value, item) => {
      item.propValue = value
    })
  }
}

export function readNativeTemplate(
  data: AuthoringTemplate,
  template: TemplateChoice,
  automatic: boolean
): PageReference {
  const style = JSON.parse(data.canvasStyleData) as TemplateComposition['style']
  const roots = JSON.parse(data.componentData) as NativeCanvasSnapshot['componentData']
  if (!Array.isArray(roots) || !style.dashboard || !style.component) throw Error()
  adaptTemplateHistory(data, style, roots)
  const { layers, width, height } = collect(data, style, roots)
  const slots = layers
    .filter(l => l.kind === 'data')
    .sort((a, b) => (Math.abs(a.box.y - b.box.y) < 15 ? a.box.x - b.box.x : a.box.y - b.box.y))
  if (!slots.length || slots.length > 40) throw Error()
  const header = layers.find(l => l.kind === 'heading')
  const query = layers.find(l => l.kind === 'query')
  const regions = slots.map(l => l.box)
  if (header && regions.length < 40) regions.unshift(header.box)
  if (query && regions.length < 40) regions.unshift(query.box)
  const night = style.dashboard.themeColor === 'dark'
  const fill = surfaceColor(style.backgroundColor, night ? '#090F1A' : '#FFFFFF')
  const theme = (fill && !style.backgroundImageEnable ? lightness(fill) < 123 : night)
    ? 'dark'
    : 'light'
  const assets = {
    materialBundle: data.materialBundle ?? undefined,
    materialSourceTemplateId: data.materialSourceTemplateId ?? undefined
  }
  return {
    name: template.name,
    template,
    automatic,
    scene: { canvas: { theme, fill }, parts: [] },
    profile: { theme, density: slots.length > 10 ? 'dense' : 'balanced' },
    design: {
      source: template.source,
      mode: 'layout',
      nativeLayout: true,
      features: ['layout', 'charts', 'colors', 'art'],
      regions
    },
    native: {
      theme,
      style,
      roots,
      layers,
      slots,
      width,
      height,
      assets,
      omittedImages: data.omittedImages
    }
  }
}

export function templateInventory(ref: PageReference) {
  const counts = new Map<string, number>()
  for (const slot of ref.native.slots) {
    const key = slot.box.role === 'metric' ? 'metric' : slot.type
    counts.set(key, (counts.get(key) || 0) + 1)
  }
  const kinds = [...counts].map(([k, v]) => k + '×' + v)
  const maxDimensions = Math.max(...ref.native.slots.map(s => s.plot?.dimensions || 0))
  const maxMetrics = Math.max(...ref.native.slots.map(s => s.plot?.measures || 0))
  return [
    ref.name,
    ref.profile.theme,
    '原生图表 ' + ref.native.slots.length,
    '维度≤' + maxDimensions,
    '度量≤' + maxMetrics,
    ...kinds
  ]
    .join(' ')
    .replace(/[\r\n\t]+/g, ' ')
    .slice(0, 124)
    .trim()
}
