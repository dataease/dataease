import { cloneDeep } from 'lodash-es'
import { mixColor } from '@/utils/color'
import { findNewComponentFromList } from '@/custom-component/component-list'
import { sanitizeRichTextHtml } from '@/custom-component/rich-text/richTextHtml'
import { createUserView } from '@/views/chart/components/editor/util/newChartView'
import type {
  AuthoringChart,
  AuthoringPlan,
  ReferenceAppearance,
  ReferencePart,
  ReferenceBox
} from '@/api/visualization/authoringTypes'
import { pageHeaderKey, reportPictureKey, type Position } from './creationGeometry'
import { adaptAuthoringLabelPosition } from './chartOptionFilter'
import { bannerTreatment, materialBackground } from './creationAppearance'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { areaFill, colorHex, lightness, surfaceColor } from './referenceImage'
import { type ReferenceLayout, screenRect } from './referenceLayout'
import type { PageReference } from './referenceSelection'
import { colorContrast } from './renderContrast'
import { sectorColors } from './referencePaint'
import { protectReferenceReading } from './referenceReview'
import { inner } from './referenceBlueprint'
import { recordSource } from './referenceAlignment'
import { registerGroups } from './referenceGroups'
import { bindReportFrames, fitReferenceRing } from './referenceContent'
import { titleUnits, type Zone } from './referenceZones'

type Page = NativeCanvasSnapshot & { componentIds: Record<string, string> }
type Item = NativeCanvasSnapshot['componentData'][number]
type Tokens = Record<string, unknown>
const bound = (n: number, min: number, max: number) => Math.max(min, Math.min(max, Math.round(n)))
const number = (value: unknown) =>
  typeof value === 'number' && Number.isFinite(value) ? value : undefined
const color = (value: unknown) => (typeof value === 'string' ? colorHex(value) : undefined)
const artPath = (src?: string) =>
  src && /^\/static-resource\/[\w-]{1,150}\.(png|jpe?g|svg)$/i.test(src) ? src : undefined
const darkInk = '#182540'
const lightInk = '#f0f6ff'

function legible(value: unknown, fill: string, preferred?: string) {
  for (const ink of [color(value), color(preferred)]) {
    if (ink && (colorContrast(ink, fill) || 0) >= 4.25) return ink
  }
  return (colorContrast(lightInk, fill) || 0) > (colorContrast(darkInk, fill) || 0)
    ? lightInk
    : darkInk
}

function nativeBackground(
  item: Item,
  part: ReferencePart | undefined,
  art: boolean,
  colors: boolean
) {
  const bg = item.commonBackground
  const panel = part?.appearance.panel
  const picture = art ? artPath(part?.artwork) : undefined
  const board = art ? panel?.innerImage : undefined
  const selected = panel?.backgroundColorSelect
  if (art) {
    Object.assign(bg, {
      backgroundImageEnable: !!(picture || board),
      backgroundType: picture ? 'outerImage' : 'innerImage',
      outerImage: picture || null,
      borderRadius: { mode: 'uniform', topLeft: bound(number(panel?.borderRadius) ?? 0, 0, 64) }
    })
    if (board) {
      bg.innerImage = board
      if (colors && panel?.innerImageColor) bg.innerImageColor = panel.innerImageColor
    }
    delete bg.illustration
    const edge = part?.appearance.edge
    if (edge?.borderActive === true) {
      item.style.borderActive = true
      item.style.borderWidth = bound(number(edge.borderWidth) ?? 1, 1, 8)
      if (colors && color(edge.borderColor)) item.style.borderColor = color(edge.borderColor)
      if (['dashed', 'solid', 'dotted'].includes(String(edge.borderStyle)))
        item.style.borderStyle = edge.borderStyle
    }
  }
  if (colors && selected != null) {
    const fill = panel?.backgroundColor
    bg.backgroundColorSelect = !!selected && !!color(fill)
    bg.backgroundColor = bg.backgroundColorSelect ? fill : 'rgba(0,0,0,0)'
  }
  if (
    !part ||
    (picture && selected == null) ||
    (art && selected === false && part.box.role === 'header')
  ) {
    Object.assign(bg, { backgroundColorSelect: false, backgroundColor: 'rgba(0,0,0,0)' })
  }
  return picture
}

export function referenceHeader(
  title: string,
  id: string,
  page: Page,
  part: ReferencePart,
  position: Position,
  reference: PageReference,
  dark: boolean,
  asset?: NonNullable<AuthoringPlan['design']>['asset']
) {
  const features = reference.design.features
  const c = findNewComponentFromList('UserView', 'rich-text', {
    value: page.canvasStyleData.dashboard.themeColor
  })
  Object.assign(c, { id, name: title, label: title, state: 'ready' })
  const view = cloneDeep(createUserView(c))
  view.title = title
  view.customStyle.text.show = false
  page.canvasViewInfo[id] = view
  const colors = features.includes('colors')
  nativeBackground(c, part, features.includes('art'), colors)
  const mast = features.includes('art') && artPath(part.artwork)
  if (mast) Object.assign(c.commonBackground, materialBackground(mast))
  else if (features.includes('art') && asset?.reference)
    Object.assign(c.commonBackground, materialBackground(asset.reference), {
      illustration: bannerTreatment(asset)
    })
  else if (reference.blueprint) {
    const fill = colors && reference.paint?.header?.fill
    Object.assign(c.commonBackground, {
      backgroundColorSelect: !!fill,
      backgroundColor: fill || 'rgba(0,0,0,0)'
    })
  }
  const center = part.appearance.center ?? reference.profile.heading !== 'left'
  const width = position.width
  const budget = width / Math.max(1, Array.from(title).length)
  const grid = position.sizeY != null
  const size = bound(
    mast
      ? Math.min(budget * (part.box.w < 850 ? 0.73 : 0.45), position.height * 0.5)
      : (features.includes('charts') && part.box.size) || (grid ? 32 : 38),
    14,
    Math.min(68, budget * 0.93, position.height * 0.66)
  )
  const line = document.createElement('p')
  line.style.textAlign = center ? 'center' : 'left'
  line.style.margin = '0'
  const label = document.createElement('strong')
  label.textContent = title.replaceAll('[', '［').replaceAll(']', '］')
  label.style.fontSize = size + 'px'
  if (mast && reference.blueprint?.motif === 'filigree') label.style.fontStyle = 'italic'
  const sample = colors ? color(part.box.color) : undefined
  const paper =
    (mast && colors && reference.paint?.header?.fill) ||
    (c.commonBackground.backgroundColorSelect && color(c.commonBackground.backgroundColor)) ||
    (colors && reference.paint?.page.fill) ||
    (dark ? '#08152a' : '#ffffff')
  // An image reader can return the colour of the sign itself. Contrast
  // belongs to the rendered title band, independent of the chart palette.
  label.style.color =
    asset?.reference && !mast
      ? sample || (dark ? lightInk : darkInk)
      : legible(sample, paper, reference.paint?.page.ink)
  line.append(label)
  c.propValue.textValue = sanitizeRichTextHtml(line.outerHTML)
  c.propValue.verticalAlign = 'center-align'
  c.commonBackground.innerPadding = { mode: 'uniform', top: center ? 0 : 8 }
  return c
}

function axis(
  target: object | undefined,
  source: Tokens | undefined,
  paper: string,
  colors: boolean,
  fonts: boolean
) {
  if (!target || !source) return
  const dest = target as Tokens
  for (const key of ['axisLabel', 'axisLine', 'splitLine']) {
    const prop = dest[key] as Tokens
    const from = source[key] as Tokens
    if (!from || !prop) continue
    if (key === 'axisLabel') {
      if (colors) prop.color = legible(from.color, paper, color(prop.color))
      if (fonts && number(from.fontSize)) prop.fontSize = bound(Number(from.fontSize), 11, 18)
      continue
    }
    if (typeof from.show === 'boolean') prop.show = from.show
    const line = from.lineStyle as Tokens
    const style = prop.lineStyle as Tokens
    if (!line || !style) continue
    if (colors && color(line.color)) style.color = line.color
    if (number(line.width)) style.width = bound(Number(line.width), 1, 3)
    if (['solid', 'dashed', 'dotted'].includes(String(line.style))) style.style = line.style
  }
}

// Transfer visual properties in the destination grammar only. In particular,
// legend entries, formatters, series bindings and totals always belong to the new query.
function chartStyle(
  view: ChartObj,
  source: ReferenceAppearance,
  colors: boolean,
  fonts: boolean,
  paper: string
) {
  const style = view.customStyle
  const attr = view.customAttr
  for (const key of ['xAxis', 'yAxis', 'yAxisExt'] as const)
    axis(style[key], source[key], paper, colors, fonts)
  const basic = attr.basicStyle
  const example = source.basic
  if (basic && example) {
    const fields: Tokens = {}
    for (const key of ['gradient', 'lineArea', 'lineSmooth', 'lineAreaGradient'])
      if (typeof example[key] === 'boolean') fields[key] = example[key]
    for (const [key, min, max] of [
      ['lineWidth', 1, 6],
      ['radius', 50, 99],
      ['innerRadius', 28, 85],
      ['columnWidthRatio', 20, 90]
    ] as const)
      if (number(example[key])) fields[key] = bound(Number(example[key]), min, max)
    if (colors && color(example.tableBorderColor))
      fields.tableBorderColor = example.tableBorderColor
    Object.assign(basic, fields)
  }
  if (view.type === 'pie-donut') {
    // A screenshot supplies no native centre settings. A template must
    // explicitly request a total before it displaces a small, readable ring.
    if (attr.centerContent && !source.centerValue) attr.centerContent.show = false
    if (basic && example) {
      // Older templates stored the hole as a percentage of the pie. Native
      // V3 uses the plotting area for both radii.
      basic.radius = Math.max(basic.radius, 76)
      basic.innerRadius = Math.min(basic.innerRadius, basic.radius - 21)
    }
  }
  for (const key of ['tableHeader', 'tableCell'] as const) {
    const target: Tokens = {}
    const fields = source[key]
    if (!attr[key] || !fields) continue
    for (const [name, value] of Object.entries(fields)) {
      if (colors && name.endsWith('Color') && color(value)) target[name] = value
      if (fonts && name.endsWith('FontSize') && number(value))
        target[name] = bound(Number(value), 11, 18)
      if (name.endsWith('Align') && ['left', 'center', 'right'].includes(String(value)))
        target[name] = value
    }
    const height = key === 'tableHeader' ? 'tableTitleHeight' : 'tableItemHeight'
    if (fonts && number(fields[height])) target[height] = bound(Number(fields[height]), 24, 48)
    Object.assign(attr[key], target)
  }
  const multi = !!(view.xAxisExt?.length || view.yAxisExt?.length || view.yAxis?.length > 1)
  const pie = view.type.startsWith('pie')
  if (style.legend) {
    if (colors) style.legend.color = legible(source.legend?.color, paper, style.legend.color)
    if (fonts && number(source.legend?.fontSize))
      style.legend.fontSize = bound(Number(source.legend.fontSize), 11, 18)
    if (
      source.legend?.position &&
      ['top', 'left', 'right', 'bottom'].includes(String(source.legend.position))
    )
      Object.assign(style.legend, { position: source.legend.position })
    if (pie || multi) style.legend.show = true
  }
  if (attr.label) {
    if (source.label?.show === false && !pie) attr.label.show = false
    if (source.label?.show === true && !multi) attr.label.show = true
    if (colors) attr.label.color = legible(source.label?.color, paper, attr.label.color)
    if (fonts && number(source.label?.fontSize))
      attr.label.fontSize = bound(Number(source.label.fontSize), 11, 18)
    adaptAuthoringLabelPosition(view)
    if (attr.label.show && !pie && !multi) bindLabelScale(view)
  }
  if (attr.tooltip && fonts && number(source.tooltip?.fontSize))
    Object.assign(attr.tooltip, { fontSize: bound(Number(source.tooltip.fontSize), 11, 18) })
}

// A source template can enable labels that our authoring defaults hid. Native
// renderers read different formatter fields. Bind the *new* field, including
// percentage-point convention and unit, before enabling such labels.
export function bindLabelScale(view: ChartObj) {
  const field = view.yAxis?.[0]
  const label = view.customAttr.label
  if (!field?.formatterCfg || !label) return
  label.labelFormatter = cloneDeep(field.formatterCfg)
  if (!['line', 'bar', 'bar-horizontal', 'area'].includes(view.type)) return
  const horizontal = view.type === 'bar-horizontal'
  label.position = horizontal ? 'right' : 'top'
  label.outsideGap = horizontal ? 8 : 12
  label.seriesLabelFormatter = [
    {
      ...cloneDeep(field),
      seriesId: field.id,
      axisType: 'yAxis',
      position: label.position,
      show: true,
      color: label.color,
      fontSize: label.fontSize,
      showExtremum: false
    }
  ]
}

// Retain the original hue on a different panel background. White on a pale
// gradient and dark blue on navy both need a contrast adjustment.
function metricInk(ink: string | undefined, paper: string, fallback: string, minimum = 3) {
  if (!ink) return legible(fallback, paper)
  if ((colorContrast(ink, paper) ?? 0) >= minimum) return ink
  const dark = lightness(paper) < 135
  const rgb = [1, 3, 5].map(i => parseInt(ink.slice(i, i + 2), 16))
  if (Math.max(...rgb) - Math.min(...rgb) < 34) return legible(fallback, paper)
  for (const t of [0.12, 0.24, 0.36, 0.48, 0.6]) {
    const shade =
      '#' +
      rgb
        .map(n =>
          Math.round(n * (1 - t) + (dark ? 255 : 0) * t)
            .toString(16)
            .padStart(2, '0')
        )
        .join('')
    if ((colorContrast(shade, paper) ?? 0) >= minimum) return shade
  }
  return legible(fallback, paper)
}

function cardStyle(
  view: ChartObj,
  c: Item,
  source: Zone,
  titleLength: number,
  paper: string,
  colors: boolean,
  fonts: boolean,
  picture: boolean,
  screen: boolean
) {
  const metric = view.customAttr.indicator
  const title = view.customStyle.text
  if (!metric || !title) return
  const b = source.part.box
  const sample = b.type === 'indicator' ? source.part.appearance.indicator : undefined
  const { width, height } = c.style
  // In a screenshot panel the detected text size belongs to the heading
  // strip. Scale its KPI from the usable panel area, like a native frame.
  const primary = source.box.type === 'primary'
  const section = source.strip || source.frame || (screen && source.part.trim === 'strip')
  if (colors) {
    const ink = color(b.color) || color(sample?.color)
    const accent = lightness(paper) < 135 ? lightInk : darkInk
    const imageInk = picture && ink && (colorContrast(ink, paper) || 0) >= 3 ? ink : undefined
    const value = imageInk || metricInk(ink, paper, picture ? darkInk : accent)
    Object.assign(metric, { color: value, suffixColor: value })
    if (!section)
      title.color =
        imageInk ||
        legible(
          b.type === 'indicator' ? source.part.appearance.title?.color : undefined,
          paper,
          value
        )
  }
  if (fonts) {
    const target = primary
      ? height * 0.55
      : source.groupCard
      ? height * 0.34
      : source.part.inset
      ? Math.min((source.badgeWidth ?? width) / 8, height * 0.25)
      : section || b.role !== 'metric'
      ? Math.min(width / 8.7, height * 0.27)
      : number(sample?.fontSize) || b.size || height * 0.27
    const size = bound(
      target,
      14,
      Math.min(
        primary ? 110 : 50,
        (width - (source.strip ? 56 : 16)) / (screen && width < 240 ? 7 : 6.5),
        height * (primary ? 0.58 : 0.36)
      )
    )
    Object.assign(metric, {
      fontSize: size,
      hPosition: 'center',
      vPosition: 'center',
      isBolder: true,
      formatUnitAsSuffix: true,
      suffixEnable: true,
      suffixFontSize: bound(size * 0.48, 11, primary ? 44 : 18)
    })
    if (!section)
      Object.assign(title, {
        hPosition: 'center',
        fontSize: bound(
          size * 0.58,
          12,
          Math.min(primary ? 25 : screen ? 17 : 16, Math.floor((width - 14) / titleLength))
        )
      })
    const name = source.part.appearance.indicatorName
    const label = view.customAttr.indicatorName
    const field = view.yAxis?.[0]
    if (
      !section &&
      name?.show === true &&
      !source.titledByRibbon &&
      label &&
      field &&
      source.part.appearance.title?.show === false
    ) {
      // Match the template's label position using the new display alias.
      field.chartShowName = view.title
      title.show = false
      Object.assign(label, {
        show: true,
        namePosition: name.namePosition === 'top' ? 'top' : 'bottom',
        nameValueSpacing: bound(number(name.nameValueSpacing) ?? 6, 1, Math.max(2, height * 0.09)),
        fontSize: bound(
          number(name.fontSize) ?? title.fontSize,
          11,
          Math.min(title.fontSize, height * 0.2)
        ),
        isBolder: name.isBolder === true
      })
      if (colors)
        label.color = source.groupCard
          ? color(name.color) || title.color
          : legible(name.color, paper, title.color)
    }
  }
}

// When a graph becomes a native detail table, the chart's unused table
// defaults are not design evidence. Match the panel and axis colours instead.
function adaptedTable(view: ChartObj, paper: string, palette: string[] | undefined) {
  const { tableHeader, tableCell, basicStyle } = view.customAttr
  if (!tableHeader || !tableCell) return
  const dark = lightness(paper) < 135
  const stripe = mixColor(paper, dark ? '#000000' : palette?.[1] || '#2a4c70', dark ? 78 : 91)
  const title = legible(palette?.[1], stripe, dark ? lightInk : darkInk)
  const ink = legible(undefined, paper)
  Object.assign(tableHeader, {
    tableHeaderBgColor: stripe,
    tableHeaderFontColor: title,
    tableTitleHeight: Math.min(tableHeader.tableTitleHeight || 36, 38)
  })
  Object.assign(tableCell, {
    tableFontColor: ink,
    tableItemBgColor: paper,
    tableItemSubBgColor: stripe,
    tableItemHeight: Math.min(tableCell.tableItemHeight || 34, 36)
  })
  if (basicStyle) basicStyle.tableBorderColor = mixColor(paper, ink, 80)
}

function configureView(
  c: Item,
  view: ChartObj,
  z: Zone,
  ref: PageReference,
  plan: AuthoringPlan,
  chart: AuthoringChart,
  dark: boolean,
  frame: boolean,
  screen: boolean
) {
  const { features } = ref.design
  const { key } = chart
  const length = Math.max(1, titleUnits(chart))
  const colors = features.includes('colors')
  const charts = features.includes('charts')
  const art = features.includes('art')
  const fonts = charts && !plan.fontSize
  const metric = view.type === 'indicator'
  const part = z.part
  const source = part.appearance
  const heading = art && frame && z.strip
  const bg = c.commonBackground
  const panel = art && frame && z.frame
  const compact = screen && c.style.width < 250
  const plain =
    panel || (heading && (part.box.role === 'picture' || part.box.role === 'label' || metric))
  const picture = nativeBackground(c, plain ? undefined : part, art, colors)
  if (plan.design?.cardImages?.[key])
    Object.assign(bg, materialBackground(plan.design.cardImages[key].reference))
  if (panel || z.badgeWidth || heading || charts) {
    const padding = bound(number(source.panel?.innerPadding) ?? 8, 3, 16)
    if (panel) {
      const top = z.frameTop ?? padding
      const left = bound(c.style.width * 0.05 + 10, compact ? 22 : 32, 54)
      bg.innerPadding = {
        mode: 'per_edge',
        left,
        right: compact ? 6 : 12,
        top,
        bottom: Math.min(top + 2, 34)
      }
    } else if (heading) {
      const height = (c.style.height * heading.box.h) / z.box.h
      const top = bound((height - 22) / 2, 4, 18)
      bg.innerPadding = {
        mode: 'per_edge',
        left: Math.min(46, Math.ceil(c.style.width * 0.09)),
        right: compact ? 6 : 12,
        top,
        bottom: 8
      }
    } else if (metric) {
      // Small grouped text cards often sit on a luminous base in the
      // lower third. Leave that part of the illustration clear of digits.
      const base = z.groupCard && picture && part.box.type === 'rich-text' && c.style.height >= 94
      const top = z.badgeWidth
        ? 2
        : bound(c.style.height * (base || c.style.height < 115 ? 0.05 : 0.12), 3, 18)
      const bottom = base
        ? bound(c.style.height * 0.31, 22, 58)
        : !screen && picture && z.groupCard && z.box.type === 'primary'
        ? bound(c.style.height * 0.16, 10, 42)
        : 2
      bg.innerPadding = { mode: 'per_edge', left: 6, right: 6, top, bottom }
    } else bg.innerPadding = { mode: 'uniform', top: padding }
  }
  const ground = (colors && ref.profile.palette?.[0]) || (dark ? '#08152a' : '#ffffff')
  const paper =
    (picture && ref.picture && areaFill(ref.picture, part.box)) ||
    (bg.backgroundColorSelect && surfaceColor(bg.backgroundColor, ground)) ||
    (colors && source.panel?.backgroundColor) ||
    ground
  const title = view.customStyle.text
  if (title) {
    title.show = !z.titledByRibbon && (part.box.type !== 'primary' || source.title?.show !== false)
    if (colors)
      title.color = legible(z.caption?.box.color || source.title?.color, paper, title.color)
    if (fonts) {
      // A template title can be much shorter than the new measure names.
      // Budget the actual native title row after the frame and title icon.
      const pad = bg.innerPadding
      const usable =
        c.style.width -
        (pad?.mode === 'per_edge' ? (pad.left ?? 0) + (pad.right ?? 0) : 2 * (pad?.top ?? 0))
      const fit = Math.floor((usable - 2) / length)
      const ceiling = screen ? Math.min(compact ? 14 : 22, fit) : 22
      const size = heading ? heading.box.size || 18 : source.title?.fontSize || 16
      Object.assign(title, {
        fontSize: bound(panel ? Math.max(size, c.style.height * 0.024) : size, 13, ceiling),
        isBolder: heading ? true : source.title?.isBolder ?? true,
        hPosition: heading || panel ? 'left' : source.title?.hPosition || 'left'
      })
    }
  }
  if (metric) {
    cardStyle(view, c, z, length, paper, colors, fonts, !!picture, screen)
    if (z.titledByRibbon && view.customAttr.indicatorName) {
      view.customAttr.indicatorName.show = false
      if (title) title.show = false
    }
    if (z.groupCard && title && colors) {
      const text = color(source.title?.color)
      if (text) title.color = legible(text, paper, title.color)
      if (c.style.width > 120) title.hPosition = 'center'
      const value = color(source.indicator?.color)
      if (value && view.customAttr.indicator) {
        // A reference accent may have been sampled from an outline. Keep
        // the hue, but check it against the surface behind the new value.
        const ink = metricInk(value, paper, view.customAttr.indicator.color, 4.5)
        Object.assign(view.customAttr.indicator, { color: ink, suffixColor: ink })
      }
    }
    return
  }
  if (charts) chartStyle(view, source, colors, fonts, paper)
  if (colors && view.type.startsWith('table') && !source.tableHeader?.tableHeaderBgColor)
    adaptedTable(view, paper, ref.profile.palette)
  const basic = view.customAttr.basicStyle
  if (!colors || !basic) return
  const sample =
    part.box.role === 'metric' || part.box.role === 'map' || part.box.role === 'label'
      ? undefined
      : source.colors
  const palette = [
    ...new Set(
      [
        ...(sample || []),
        ...(ref.paint?.page.graph ?? ref.profile.palette?.slice(1) ?? []),
        ...(ref.blueprint ? [] : basic.colors)
      ]
        .map(color)
        .filter((s): s is string => !!s && (colorContrast(s, paper) ?? 0) > (dark ? 2.8 : 1.34))
    )
  ]
  if (palette.length)
    basic.colors = view.type.startsWith('pie') ? sectorColors(palette, paper) : palette.slice(0, 12)
  if (view.type.startsWith('chart-mix')) {
    // The secondary axis uses its own palette. Never paint a line the same
    // colour as the column underneath it, including on a dark card.
    const first = basic.colors[0]
    const accents = [...(source.subColors || []), ...palette.slice(1), ...(basic.subColors || [])]
      .map(color)
      .filter((x): x is string => !!x && (colorContrast(x, paper) || 0) > (dark ? 2.8 : 1.36))
    const lead =
      accents.find(c => (colorContrast(c, first) || 0) > 1.45) ?? accents.find(c => c !== first)
    if (lead) basic.subColors = [...new Set([lead, ...accents])].slice(0, 12)
  }
  if (charts && part.box.type?.startsWith('area') && view.type === 'line')
    Object.assign(basic, { lineArea: true, lineAreaGradient: true })
}

// Rebuild repeated light bands as independent native decorations. The source
// image is never sliced into the page, even when the heading contains numbers.
function titleDecoration(
  page: Page,
  part: ReferencePart,
  component: Item,
  position: Position,
  id: (key: string) => string,
  colors: boolean
): Item | undefined {
  const bg = component.commonBackground
  if (!part.trim || (bg.backgroundImageEnable && bg.outerImage)) return
  const headline = part.trim === 'headline'
  const { width, height, left, top } = position
  if (width < 170 || height < (headline ? 46 : 108)) return
  const ink = (colors && color(part.appearance.panel?.innerImageColor)) || '#168fcc'
  const style = page.canvasStyleData
  const art = findNewComponentFromList('DeDecoration', headline ? 'DeDecoration5' : 'DeBoard10', {
    value: style.dashboard.themeColor
  })
  const view = page.canvasViewInfo[component.id]
  const title = view?.customStyle?.text
  if (!headline && !title?.show) return
  const font = number(title?.fontSize) ?? 16
  const h = headline ? Math.round(height * 0.48) : bound(font + 18, 28, 44)
  const span = headline ? Math.round(style.width * 0.97) : width - 6
  Object.assign(art, { id: id('__reference_trim_' + position.key), state: 'ready' })
  Object.assign(art.style, {
    left: headline ? Math.floor((style.width - span) / 2) : left + 3,
    top: headline ? top + height - h : top + 1,
    width: span,
    height: h,
    color0: mixColor(ink, '#03132b', headline ? 56 : 41),
    color1: mixColor(ink, '#03132b', 90)
  })
  nativeBackground(art, undefined, true, true)
  art.commonBackground.innerPadding = { mode: 'uniform', top: 0 }
  nativeBackground(component, undefined, true, true)
  if (!headline) {
    title.hPosition = 'left'
    bg.innerPadding = {
      mode: 'per_edge',
      left: 17,
      right: 8,
      top: Math.max(4, Math.round((h - font * 1.35) / 2)),
      bottom: 8
    }
  }
  return art
}

export function finishReference<T extends Page>(
  page: T,
  plan: AuthoringPlan,
  ref: PageReference,
  layout: ReferenceLayout,
  id: (key: string) => string,
  dark: boolean
): T {
  const { features } = ref.design
  const { canvas } = ref.scene
  const style = page.canvasStyleData
  const screen = style.dvType === 'dataV'
  const art = features.includes('art')
  const colors = features.includes('colors')
  const surface = surfaceColor(canvas.fill, dark ? '#08152a' : '#ffffff')
  const fill = surface && lightness(surface) < 135 === dark ? surface : ref.profile.palette?.[0]
  if (colors && fill && lightness(fill) < 135 === dark)
    Object.assign(style, { backgroundColorSelect: true, backgroundColor: fill })
  if (art) {
    const backdrop = artPath(layout.sections ? ref.paint?.layers.paper : canvas.background)
    if (backdrop || (layout.positions && !layout.primary)) {
      Object.assign(style, { backgroundImageEnable: !!backdrop, background: backdrop || '' })
    }
    if (!screen && canvas.gap != null && layout.positions)
      Object.assign(style.dashboard, {
        gap: canvas.gap ? 'yes' : 'no',
        gapSize: canvas.gap
      })
  }
  const report = plan.design?.report
  if (report && !layout.positions) return page
  const owners = report && bindReportFrames(ref, report, page.componentIds)
  const address = (key: string) => owners?.get(key) ?? page.componentIds[key]
  const byId = new Map(page.componentData.map(c => [c.id, c]))
  const extra: ReferencePart[] = []
  const links = new Map<ReferencePart, { owner: string; kind: 'badge' | 'rule' }>()
  ref.ornaments = new Map()
  ref.limits = new Map()
  const headings: Item[] = []
  if (layout.sections && layout.positions && ref.paint && !report) {
    const paint = ref.paint
    const layers = paint.layers
    const placed = new Map(layout.positions.map(p => [p.key, p]))
    const add = (
      artwork: string | undefined,
      box: ReferenceBox,
      owner: string,
      kind: 'badge' | 'rule'
    ) => {
      if (
        !screen ||
        !art ||
        !artwork ||
        extra.length + layout.art.length + page.componentData.length + layout.sections!.length >= 61
      )
        return
      const part = { box, appearance: {}, artwork }
      extra.push(part)
      links.set(part, { owner, kind })
    }
    for (const [index, s] of layout.sections.entries()) {
      const { frame, primary } = s.group
      const { x, y, w, h } = frame
      const ink = paint.page.ink
      if (
        screen &&
        art &&
        !frame.plain &&
        s.title &&
        page.componentData.length + headings.length < 53
      ) {
        const tab = frame.stepped
        const span = tab ? w : Math.round(w * (primary ? 0.54 : w > 320 ? 0.58 : 0.86))
        const height = Math.min(39, Math.round(h * (primary ? 0.115 : 0.104)))
        const box: ReferenceBox = {
          role: 'header',
          x: x + Math.round((w - span) / 2),
          y: tab ? y : primary ? Math.max(0, y - Math.round(height * 0.34)) : y + 10,
          w: span,
          h: height,
          size: primary ? 22 : 19,
          color: ink
        }
        const bounds = screenRect(box, style.width, style.height)
        // A floating section heading may straddle its own decorative frame,
        // but it must leave both the masthead and the first native data row clear.
        const mast = placed.get(pageHeaderKey)
        const start = Math.min(...s.items.map(item => placed.get(item.chart.key)!.top))
        const above =
          mast && mast.left < bounds.left + bounds.width && mast.left + mast.width > bounds.left
            ? mast.top + mast.height + 3
            : 0
        bounds.top = Math.max(above, Math.min(bounds.top, start - bounds.height - 2))
        bounds.height = Math.min(bounds.height, start - bounds.top - 2)
        const position = { key: '__section_' + index, ...bounds }
        // Keep both decorative ends clear. A long native caption can
        // outlive a failed naming pass. Leave its full title on the chart.
        const units = tab
          ? Math.max(4, Math.floor((position.width * 0.55 - 24) / (box.size ?? 19)))
          : Math.max(6, Math.floor((position.width * 0.76) / 14))
        const characters = Array.from(s.title)
        const heading =
          characters.length > units ? characters.slice(0, units - 1).join('') + '…' : s.title
        if (bounds.height >= 21) {
          const title = referenceHeader(
            heading,
            id(position.key),
            page,
            { box, appearance: { center: !tab }, artwork: layers.ribbon },
            position,
            ref,
            dark
          )
          if (tab)
            title.commonBackground.innerPadding = {
              mode: 'per_edge',
              left: 14,
              right: 4,
              top: 0,
              bottom: 0
            }
          Object.assign(title.style, bounds)
          headings.push(title)
          // Suppress only a verbatim duplicate on a single reading or the
          // lead metric. Keep live period labels, units and truncated names.
          const lead = primary
            ? s.items.find(item => item.box.type === 'primary')
            : s.items.length === 1
            ? s.items[0]
            : undefined
          if (
            lead &&
            heading === lead.chart.title &&
            !lead.chart.filters?.some(f => f.latestCompleteYear?.length)
          ) {
            const section = layout.parts.get(lead.chart.key)
            if (section) section.titledByRibbon = true
          }
        }
      }
      for (const entry of s.items) {
        const zone = layout.parts.get(entry.chart.key)!
        const position = placed.get(entry.chart.key)!
        const value = entry.chart.type === 'indicator'
        const owner = page.componentIds[entry.chart.key]
        if (screen) {
          const clip = screenRect(inner(frame, primary), style.width, style.height)
          ref.limits.set(owner, {
            x: Math.min(clip.left, position.left),
            y: Math.min(clip.top, position.top),
            w:
              Math.max(clip.left + clip.width, position.left + position.width) -
              Math.min(clip.left, position.left),
            h:
              Math.max(clip.top + clip.height, position.top + position.height) -
              Math.min(clip.top, position.top)
          })
        }
        zone.groupCard = value
        if (!art || !zone.part.appearance.panel) continue
        const panel = zone.part.appearance.panel
        if (
          screen &&
          layers.sections[index] &&
          (!frame.plain || frame.radial || panel.backgroundColor === paint.panels[index].fill)
        )
          panel.backgroundColorSelect = false
        if ((frame.raised || entry.box.type === 'medallion') && value && layers.medallion) {
          zone.part.artwork = layers.medallion
          continue
        }
        if (frame.focalY && !screen && layers.sections[index])
          zone.part.artwork = layers.sections[index]
        if (frame.focalY && screen && layers.sections[index]) {
          zone.part.appearance.panel.backgroundColorSelect = false
          zone.part.appearance.panel.innerPadding = 2
        }
        if (
          frame.plain &&
          layout.sections.some(section => section.group.frame.focalY) &&
          !frame.focalY
        ) {
          if (value && layers.card) zone.part.artwork = layers.readout ?? layers.card
          else if (!value && layers.rule) {
            const label = Math.ceil((1000 * (titleUnits(entry.chart) * 20 + 45)) / style.width)
            const left = Math.round((1000 * position.left) / style.width)
            const top = Math.round((1000 * position.top) / style.height)
            const span = Math.floor((1000 * position.width) / style.width) - label
            if (span > 35)
              add(
                layers.rule,
                { role: 'feature', x: left + label, y: top + 8, w: span, h: 14 },
                owner,
                'rule'
              )
          }
        }
        if (frame.plain) continue
        if (!screen && primary && entry.box.type === 'primary' && layers.sections[index]) {
          zone.part.artwork = layers.sections[index]
          continue
        }
        const b = {
          role: 'feature' as const,
          x: Math.round((position.left * 1000) / style.width),
          y: Math.round((position.top * 1000) / style.height),
          w: Math.floor((position.width * 1000) / style.width),
          h: Math.floor((position.height * 1000) / style.height)
        }
        const badge =
          screen &&
          !primary &&
          value &&
          w < 340 &&
          position.width > 167 &&
          position.height > 84 &&
          !!layers.badge
        if (badge) {
          const side = Math.min(38, Math.round(b.w * 0.21), Math.round(b.h * 0.36))
          zone.badgeWidth = side
          const mark = plan.design?.marks?.[entry.chart.key]
          const symbol =
            mark === 'rate' || entry.chart.metrics[0]?.unit === '%'
              ? layers.ratio
              : mark === 'orders' || mark === 'people' || mark === 'stock'
              ? layers.stack
              : mark === 'amount'
              ? layers.volume
              : layers.badge
          add(
            symbol ?? layers.badge,
            {
              ...b,
              x: b.x + 3,
              y: b.y + Math.floor((b.h - side * 1.78) / 2),
              w: side,
              h: Math.floor(side * 1.78)
            },
            owner,
            'badge'
          )
        } else if (!primary && value && layers.card && (screen || position.height <= 152)) {
          zone.part.artwork = layers.card
        } else if (!value && layers.rule && !zone.titledByRibbon) {
          const label = titleUnits(entry.chart) * 20 + 48
          const shift = Math.ceil((label * 1000) / style.width)
          if (b.w > shift + 35)
            add(
              layers.rule,
              { ...b, x: b.x + shift, w: b.w - shift, h: 18, y: b.y + 6 },
              owner,
              'rule'
            )
        }
      }
    }
  }
  for (const chart of plan.charts) {
    const c = byId.get(page.componentIds[chart.key])
    const part = layout.parts.get(chart.key)
    if (report || !c || chart.type === 'brief') continue
    const view = page.canvasViewInfo[c.id]
    if (part && ref.design.mode !== 'palette') {
      configureView(c, view, part, ref, plan, chart, dark, !!layout.positions, screen)
      if (layout.positions && features.includes('charts'))
        fitReferenceRing(view, c.style.width, c.style.height)
      if (
        layout.sections &&
        ref.paint?.layers.medallion &&
        part.part.artwork === ref.paint.layers.medallion &&
        !plan.fontSize
      ) {
        const shortSide = Math.min(c.style.width, c.style.height)
        const label = view.customAttr.indicatorName
        const metric = view.customAttr.indicator
        if (label)
          label.fontSize = bound(
            shortSide * 0.087,
            11,
            Math.min(17, Math.floor((c.style.width * 0.76) / Math.max(1, titleUnits(chart))))
          )
        if (metric) {
          metric.fontSize = bound(shortSide * 0.164, 15, Math.min(42, c.style.width * 0.119))
          metric.suffixFontSize = bound(metric.fontSize * 0.5, 10, 18)
        }
        c.commonBackground.innerPadding = { mode: 'uniform', top: 3 }
      }
      // Repeat the full period in the editable chart title. When the same
      // annual prefix already appears in the masthead, reserve one line in
      // the compact native label for the actual measure and its units.
      const name = view.customAttr?.indicatorName
      const field = view.yAxis?.[0]
      const year = chart.title.match(/^[0-9]{4}年/)?.[0]
      if (
        layout.sections &&
        layout.parts.has(pageHeaderKey) &&
        field &&
        name?.show &&
        year &&
        plan.name.includes(year.slice(0, -1)) &&
        !chart.filters?.some(f => f.latestCompleteYear?.length) &&
        plan.charts.every(c => c.title.startsWith(year)) &&
        field.chartShowName === chart.title &&
        chart.title.length > year.length
      )
        field.chartShowName = chart.title.slice(year.length).trim()
      const stage = layout.sections?.find(
        s => s.group.frame.focalY && s.items.some(item => item.chart.key === chart.key)
      )
      if (stage && screen && view.customAttr.indicator && !plan.fontSize) {
        const metric = view.customAttr.indicator
        metric.fontSize = bound(Math.min(c.style.height * 0.32, c.style.width / 9.5), 16, 58)
        metric.suffixFontSize = bound(metric.fontSize * 0.49, 11, 25)
        if (name?.show)
          name.fontSize = bound(c.style.width / Math.max(10, titleUnits(chart) + 3), 12, 19)
      }
      if (layout.sections && screen && part.badgeWidth) {
        const left = Math.round((part.badgeWidth * style.width) / 1000) + 9
        c.commonBackground.innerPadding = { mode: 'per_edge', left, right: 4, top: 10, bottom: 3 }
        const metric = view.customAttr.indicator
        if (metric && !plan.fontSize) {
          metric.fontSize = Math.min(
            metric.fontSize,
            Math.max(16, Math.floor((c.style.width - left) / 6.3))
          )
          const title = name?.show ? name : view.customStyle.text
          const text = (name?.show && field?.chartShowName) || chart.title
          if (title)
            title.fontSize = Math.min(
              title.fontSize,
              Math.max(
                11,
                Math.floor(
                  (c.style.width - left - 11) / Math.max(1, titleUnits({ ...chart, title: text }))
                )
              )
            )
        }
      }
    } else if (colors) {
      const palette = ref.profile.palette?.filter(
        s => (colorContrast(s, color(fill) || style.backgroundColor) || 0) > 1.6
      )
      if (palette?.length) {
        if (view.type === 'indicator')
          Object.assign(view.customAttr.indicator, { color: palette[0], suffixColor: palette[0] })
        else view.customAttr.basicStyle.colors = [...palette, ...view.customAttr.basicStyle.colors]
      }
    }
  }
  if (!layout.positions) return page
  const placed = new Map<string, ReferenceBox>()
  for (const p of layout.positions) {
    const assigned = layout.parts.get(p.key)
    if (!assigned) continue
    const owner = address(p.key)
    if (!owner) continue
    placed.set(owner, {
      role: assigned.box.role,
      type: assigned.box.type,
      x: p.x != null ? p.x - 1 : p.left,
      y: p.y != null ? p.y - 1 : p.top,
      w: p.sizeX ?? p.width,
      h: p.sizeY ?? p.height
    })
  }
  ref.placed = placed
  recordSource(ref, layout, address)
  if (screen) {
    const pictures = layout.primary ? [...layout.art, layout.primary] : [...layout.art, ...extra]
    const layers = pictures.flatMap((artwork, index) => {
      const url = artPath(artwork.artwork)
      if (!url) return []
      const component = findNewComponentFromList('Picture', 'Picture', {
        value: style.dashboard.themeColor
      })
      const primary = artwork === layout.primary
      Object.assign(component, {
        id: id(primary ? reportPictureKey : '__reference_art_' + index),
        state: 'ready'
      })
      if (primary && plan.design?.asset) {
        ref.focalImage = component.id
        component.name = plan.design.asset.materialName
        component.style.adaptation = 'adaptation'
      }
      if (layout.sections) component.style.adaptation = 'adaptation'
      const link = links.get(artwork)
      if (link) ref.ornaments?.set(component.id, link)
      component.propValue.url = url
      Object.assign(component.style, screenRect(artwork.box, style.width, style.height))
      nativeBackground(component, undefined, true, true)
      component.commonBackground.innerPadding = { mode: 'uniform', top: 0 }
      return [component]
    })
    if (!report && !layout.sections && art && dark && ref.scene.parts.some(p => p.trim)) {
      ref.anchoredTitles = new Set()
      for (const position of layout.positions) {
        if (layers.length + page.componentData.length >= 62) break
        const part = layout.parts.get(position.key)?.part
        const c = byId.get(page.componentIds[position.key])
        if (!part?.trim || !c) continue
        const trim = titleDecoration(page, part, c, position, id, colors)
        if (trim) {
          layers.push(trim)
          if (part.trim === 'headline') ref.anchoredTitles.add(c.id)
          else ref.ornaments.set(trim.id, { owner: c.id, kind: 'rule' })
        }
      }
    }
    layers.push(...headings)
    ref.underlays = new Set(layers.map(layer => layer.id))
    page.componentData.unshift(...layers)
  }
  registerGroups(page, ref, layout)
  protectReferenceReading(page, ref)
  return page
}
