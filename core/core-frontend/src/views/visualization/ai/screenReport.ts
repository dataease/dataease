import { cloneDeep, isEqual } from 'lodash-es'
import { panelAddress, fitReferenceRing } from './referenceContent'
import type { ReferenceLayout } from './referenceLayout'
import type { PageReference } from './referenceSelection'
import { materialBackground, reportPalette, type ReportPalette } from './creationAppearance'
import { findNewComponentFromList } from '@/custom-component/component-list'
import type { AuthoringPlan, ScreenPanel, ScreenReport } from '@/api/visualization/authoringTypes'
import { adaptTitleFontFamily } from '@/utils/canvasStyle'
import { createUserView } from '@/views/chart/components/editor/util/newChartView'
import { pageHeaderKey, reportPictureKey } from './creationGeometry'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { hasMiniDetails, reportMasthead, reportPanel } from './screenRichText'
import { controlWidths, screenQuerySpace } from './authoringQueryLayout'
import { reportUnitHints } from './authoringChartOptions'

type Item = NativeCanvasSnapshot['componentData'][number]
type Page = NativeCanvasSnapshot & { componentIds: Record<string, string> }
interface Rect {
  left: number
  top: number
  width: number
  height: number
}

function clearPanel(c: Item, view?: ChartObj) {
  Object.assign(c.commonBackground, {
    backgroundColorSelect: false,
    backgroundImageEnable: false,
    backgroundColor: 'rgba(0,0,0,0)',
    innerPadding: { mode: 'uniform', top: 0 },
    borderRadius: { mode: 'uniform', topLeft: 0 }
  })
  if (view?.customStyle?.text) view.customStyle.text.show = false
}

function stylePlot(
  view: ChartObj,
  ink: { dark: boolean; scale: number; tones?: ReportPalette },
  panel: ScreenPanel
) {
  const ring = panel.kind === 'mix'
  const { customAttr: attr, customStyle: style } = view
  if (ring) {
    const colors = ink.tones?.colors.slice(0, 3) ?? ['#31dcf9', '#2b77dd', '#ffbd58']
    const labels = panel.values.slice(0, 3).map(v => v.label || '')
    const linked = panel.linkedLegend && labels.every(Boolean) && new Set(labels).size === 3
    Object.assign(attr.basicStyle, {
      // A reordered result must not reassign series colours. Reserve neutral
      // colours for any new members added after the first verified query.
      colors: linked ? ['#879bac', '#9da7bc', '#6488a7'] : colors,
      seriesColor: linked ? labels.map((name, i) => ({ id: name, name, color: colors[i] })) : [],
      innerRadius: 78,
      radius: 98
    })
    if (attr.centerContent) attr.centerContent.show = false
    attr.label.show = false
    style.legend.show = !linked
    if (!linked)
      Object.assign(style.legend, {
        position: 'bottom',
        color: ink.tones?.secondary ?? (ink.dark ? '#c8ddf7' : '#183c60'),
        fontSize: Math.max(11, Math.round(12 * ink.scale))
      })
  }
  if (view.type !== 'bar-horizontal' || view.yAxis.length !== 1 || view.xAxisExt?.length) return
  const label = ink.tones?.ink ?? (ink.dark ? '#d0e6f8' : '#193e62')
  const size = Math.max(10, Math.round(13 * ink.scale))
  const field = view.yAxis[0]
  const format = cloneDeep(field.formatterCfg)
  if (format.type !== 'percent' && (field.name.endsWith('（%）') || field.name.endsWith('(%)'))) {
    Object.assign(format, { type: 'auto', unit: 1, suffix: '%' })
    field.formatterCfg = cloneDeep(format)
  }
  style.legend.show = false
  style.xAxis.show = false
  Object.assign(style.yAxis.axisLabel, {
    color: label,
    fontSize: size,
    showTick: false,
    lengthLimit: 20
  })
  style.yAxis.axisLine.show = false
  style.yAxis.splitLine.show = false
  Object.assign(attr.basicStyle, {
    colors: [ink.tones?.colors[0] ?? '#2bd7f9'],
    gradient: true,
    rankBands: {
      top: panel.rank?.top ?? 2,
      accent: panel.rank?.accent ?? ink.tones?.subColors[0] ?? (ink.dark ? '#ffc154' : '#bd6505'),
      track: ink.tones?.grid ?? (ink.dark ? '#142a42' : '#d6e8f7')
    },
    columnWidthRatio: 46,
    radiusColumnBar: 'roundAngle',
    columnBarRightAngleRadius: 6
  })
  Object.assign(attr.label, {
    show: true,
    color: label,
    position: 'right',
    outsideGap: 7,
    fontSize: size,
    seriesLabelFormatter: [
      {
        ...cloneDeep(field),
        seriesId: field.id,
        axisType: 'yAxis',
        show: true,
        showExtremum: false,
        position: 'right',
        color: label,
        fontSize: size,
        formatterCfg: format
      }
    ]
  })
}

// Report charts live inside rich text frames and bypass the normal
// narrow-chart pass. Match automatic axes, data labels and markers to
// the same canvas scale as the surrounding heading.
function fitCompactPlot(view: ChartObj, scale: number) {
  if (
    scale >= 1 ||
    !['line', 'area', 'bar', 'chart-mix-group', 'pie', 'pie-donut'].includes(view.type)
  )
    return
  const { customAttr: attr, customStyle: style } = view
  const font = Math.max(10, Math.round(16 * scale))
  for (const item of [
    style.xAxis?.axisLabel,
    style.yAxis?.axisLabel,
    style.yAxisExt?.axisLabel,
    style.legend,
    attr.label,
    ...(attr.label?.seriesLabelFormatter ?? [])
  ]) {
    if (item?.fontSize && item.fontSize > font) item.fontSize = font
  }
  const series = attr.basicStyle
  if (series.lineSymbolSize)
    series.lineSymbolSize = Math.min(series.lineSymbolSize, Math.max(2, Math.round(6 * scale)))
  if (series.lineWidth)
    series.lineWidth = Math.min(series.lineWidth, Math.max(2, Math.round(3 * scale)))
}

function panelDesignWidth(kind: ScreenPanel['kind']) {
  if (kind === 'feature') return 710
  if (kind === 'card') return 275
  if (kind === 'matrix') return 600
  return 440
}

// The middle illustration needs room for three metric columns. Keep the
// adjacent reading lanes balanced when their planned widths differ slightly.
function panelWeights(row: ScreenPanel[], available?: number, allowArtwork = false) {
  if (available && row.length === 3 && row.every(p => p.kind === 'plot')) {
    // With three neighbouring charts preserve the wider lead, but keep
    // enough horizontal room for the other two axes and percentage labels.
    const ratio = Math.min(1.8, Math.max(1.1, available / 390 - 2))
    const largest = Math.max(...row.map(p => p.weight))
    return row.map(p => Math.max(p.weight, largest / ratio))
  }

  if (
    row.length === 3 &&
    row[1].kind === 'feature' &&
    Math.abs(row[0].weight - row[2].weight) <= 1
  ) {
    const side = Math.min(row[0].weight, row[2].weight)
    // At a small resolution, reserve room for both category axes before
    // assigning the rest to a purely decorative centre illustration.
    const compact =
      allowArtwork &&
      available &&
      row[1].artTitle &&
      !row[1].values.length &&
      row[0].plot &&
      row[2].plot
    const maxRatio = compact ? Math.min(2, Math.max(1.1, available / 296 - 2)) : 2
    return [side, Math.min(maxRatio * side, Math.max(side * 1.6, row[1].weight)), side]
  }
  // Constrain extreme model ratios so that a side panel remains useful.
  const units = row.map(p => p.weight)
  const max = Math.max(...units)
  return units.map(unit => Math.max(unit, max / (row.length === 2 ? 2.5 : 1.8)))
}

// An isolated short list can use the full width in one line. Keep the
// original binding, heading and reading order, including after export.
function summaryBand(row: ScreenPanel[]) {
  return (
    row.length === 1 &&
    row[0].kind === 'ledger' &&
    row[0].values.length > 0 &&
    row[0].values.length <= 3
  )
}

function bandHeight(row: ScreenPanel[]) {
  if (row[0].kind === 'card') return 0.56
  return row.some(p => p.kind === 'mix' || p.kind === 'feature' || p.kind === 'ledger') ? 1.52 : 1
}

// Rows describe the reading order, not fixed positions. Keep the validated plan
// unchanged (including row / column addresses used by the data reviewer).
function displayRows(report: ScreenReport, illustrated: boolean) {
  const rows = report.rows
    .map(row =>
      row
        .filter(panel => !panel.artTitle || illustrated)
        .map((panel): ScreenPanel => {
          // The lead layout reserves the lower part of its frame for artwork.
          // If drawing failed, retain the live metrics and use the full frame.
          if (illustrated || panel.kind !== 'feature' || !panel.values.length) return panel
          const simple =
            panel.values.length <= 3 &&
            panel.values.every(v => v.detail == null && v.change == null)
          return { ...panel, kind: simple ? 'ledger' : 'matrix' }
        })
    )
    .filter(row => row.length)
  // A lone trailing topic can share the preceding band without removing a panel.
  if (
    rows.length === 4 &&
    rows[2].length + rows[3].length <= 3 &&
    [...rows[2], ...rows[3]].every(panel => panel.kind !== 'card')
  ) {
    rows[2].push(...rows.pop()!)
  }
  for (const [i, row] of rows.entries()) {
    const feature = row.findIndex(panel => panel.artTitle)
    if (feature < 0) continue
    const art = row[feature]
    const next = rows[i + 1]
    if (!next || next.length < 3 || next.some(panel => panel.kind === 'card')) continue
    // The illustration occupies the lower part of its frame. A neighbouring
    // metric list can occupy the top, freeing a side lane for a taller list.
    const adjacent = [feature + 1, feature - 1].find(
      j => row[j]?.kind === 'ledger' && row[j].values.length <= 6
    )
    const incoming = next.findIndex(panel => panel.kind === 'ledger')
    if (adjacent == null || incoming < 0) continue
    row[feature] = { ...row[adjacent], kind: 'feature', weight: art.weight, artTitle: art.artTitle }
    row[adjacent] = { ...next.splice(incoming, 1)[0], weight: row[adjacent].weight }
  }
  return rows
}

// Separating a chart and a card of different heights can leave one KPI
// stranded in a full-width strip. Reunite comparable, unpinned cards only
// if they fit at their design width. Keep the report's binding keys intact.
function joinIsolatedCard(rows: ScreenPanel[][], plan: AuthoringPlan, capacity: number) {
  if (rows.length < 3 || plan.charts.some(c => c.slot)) return
  const cards = rows[0]
  if (cards.length >= Math.min(capacity, 6) || !cards.every(p => p.kind === 'card')) return
  const other = rows.slice(1).filter(row => row.some(p => p.kind === 'card'))
  if (other.length !== 1 || other[0].length !== 1) return
  const extra = other[0][0]
  const metrics = [...cards, extra]
  if (!metrics.every(p => p.weight === extra.weight && p.values.length === 1)) return
  const bound = metrics.map(p => plan.charts.find(c => c.key === p.key))
  if (!bound.every(c => c && c.datasetId === bound[0]?.datasetId)) return
  cards.push(extra)
  rows.splice(rows.indexOf(other[0]), 1)
}

// An isolated scalar next to an illustration can consume an entire reading
// lane. Join the KPI band if the same native field, title and period can be
// shown there. Never move a multi-value topic, a pinned plot or a reference.
function groupSingleMetric(rows: ScreenPanel[][], plan: AuthoringPlan) {
  if (rows.length !== 3) return
  const [cards, middle, plots] = rows
  if (
    cards.length < 2 ||
    cards.length >= 6 ||
    !cards.every(p => p.kind === 'card' && p.weight === cards[0].weight) ||
    middle.length !== 2 ||
    !middle.some(p => p.kind === 'feature' && p.artTitle && !p.values.length) ||
    (plots.length !== 1 && plots.length !== 2) ||
    !plots.every(p => p.kind === 'plot')
  )
    return
  const index = middle.findIndex(p => p.kind === 'ledger' && p.values.length === 1)
  if (index < 0) return
  const panel = middle[index]
  const value = panel.values[0]
  const chart = plan.charts.find(c => c.key === panel.key)
  if (
    chart?.type !== 'brief' ||
    chart.dimensions.length ||
    chart.metrics.length !== 1 ||
    (value.label && value.label !== chart.title) ||
    (panel.note &&
      !chart.filters?.some(f => f.latestCompleteYear?.length || f.operator === 'latest'))
  )
    return
  cards.push({ ...panel, kind: 'card', weight: cards[0].weight })
  middle.splice(index, 1)
}

// A ring is bounded by its diameter. If it occupies an entire band by
// itself, give that width to a neighbouring time series and display the
// ring next to the illustration. Only the display copy is rearranged.
function shareRingBand(rows: ScreenPanel[][], plan: AuthoringPlan) {
  const types = new Map(plan.charts.map(c => [c.key, c.type]))
  for (const [index, row] of rows.entries()) {
    if (row.length !== 1 || row[0].kind !== 'plot' || types.get(row[0].key) !== 'pie') continue
    for (const pair of [rows[index - 1], rows[index + 1]]) {
      if (pair?.length !== 2 || !pair.some(p => p.kind === 'feature')) continue
      const axis = pair.findIndex(
        p => p.kind === 'plot' && (types.get(p.key) === 'line' || types.get(p.key) === 'dual')
      )
      if (axis < 0) continue
      const plot = pair[axis]
      pair[axis] = { ...row[0], weight: 5 }
      pair[1 - axis] = { ...pair[1 - axis], weight: 7 }
      row[0] = plot
      return
    }
  }
}

// Only rebalance adjacent free-flow bands. An isolated illustration at either
// edge should not compress three native charts into a single narrow row.
function shareFeatureBand(rows: ScreenPanel[][]) {
  const index = rows.findIndex(
    row => row.length === 1 && row[0].kind === 'feature' && row[0].values.length <= 3
  )
  if (index < 0) return
  // Fold an unbound decorative band into a short, neighbouring metric
  // group. Both plots keep their relative order and every field remains
  // bound to its original rich text component.
  const art = rows[index][0]
  const next = rows[index + 1]
  if (rows.length >= 3 && art.artTitle && !art.values.length && next?.length === 3) {
    const plots = next.filter(p => p.kind === 'plot')
    const group = next.find(
      p =>
        (p.kind === 'matrix' || p.kind === 'ledger') &&
        !p.plot &&
        p.values.length > 0 &&
        p.values.length <= 3 &&
        p.values.every(v => v.change == null && v.detail == null)
    )
    if (plots.length === 2 && group) {
      rows.splice(index, 2, [
        { ...plots[0], weight: 5 },
        { ...group, kind: 'feature', artTitle: art.artTitle, weight: 8 },
        { ...plots[1], weight: 5 }
      ])
      return
    }
  }
  // With only two plots and an unbound landscape illustration, keep
  // the native reading order and share a band with the adjacent plot.
  if (rows.length === 2 && art.artTitle && !art.values.length) {
    const plots = rows[1 - index]
    if (plots.length === 2 && plots.every(p => p.kind === 'plot')) {
      const panels = index === 0 ? [art, plots.shift()!] : [plots.pop()!, art]
      rows[index] = panels.map(panel => ({ ...panel, weight: 6 }))
      return index
    }
  }
  // After the KPI strip, a single plot and an illustration each need
  // height more than a full screen of width. Keep their reading order.
  if (
    rows.length === 3 &&
    index !== 0 &&
    rows[0].every(panel => panel.kind === 'card') &&
    rows[3 - index].length === 1 &&
    rows[3 - index][0].kind === 'plot'
  ) {
    const pair = [...rows[1], ...rows[2]].map(panel => ({
      ...panel,
      weight: panel.kind === 'feature' ? 11 : 10
    }))
    rows.splice(1, 2, pair)
    return
  }
  // A 1+2+1 arrangement without a KPI strip can use two equal-width
  // lanes too. Keep the original order of the three native plots.
  if (rows.length === 3 && (index === 0 || index === 2)) {
    const plots = rows.filter((_, i) => i !== index).flat()
    if (plots.length === 3 && plots.every(panel => panel.kind === 'plot')) {
      const panels = index === 0 ? [art, ...plots] : [...plots, art]
      const balanced = panels.map((panel, i) => ({
        ...panel,
        weight: (i % 2 === 0) === (index === 0) ? 5 : 6
      }))
      rows.splice(0, 3, balanced.slice(0, 2), balanced.slice(2))
      return
    }
  }
  const neighbour = [index - 1, index + 1].find(
    i => rows[i]?.length === 3 && rows[i].every(panel => panel.kind === 'plot')
  )
  if (neighbour == null) return
  const plots = rows[neighbour]
  const pairedArt = { ...art, weight: 5 }
  const preceding = neighbour < index
  const plot = { ...(preceding ? plots.pop()! : plots.shift()!), weight: 6 }
  rows[index] = preceding ? [plot, pairedArt] : [pairedArt, plot]
}

// A decorative scene uses a wide landscape image. Give it one column and
// stack two small comparisons alongside, even if the model listed art last.
// Work on display rows only. The data-review addresses remain unchanged.
function stackBesideArtwork(rows: ScreenPanel[][]) {
  if (rows.length !== 3 || !rows[0].every(p => p.kind === 'card')) return false
  const panels = [...rows[1], ...rows[2]]
  if (panels.length !== 3) return false
  const art = panels.find(p => p.kind === 'feature' && p.artTitle && !p.values.length)
  if (!art) return false
  const side = panels.filter(p => p !== art)
  const shortLists = side.every(
    p =>
      (p.kind === 'matrix' || p.kind === 'ledger') &&
      p.values.length > 0 &&
      p.values.length <= 2 &&
      p.values.every(v => v.detail == null && v.change == null)
  )
  if (!shortLists && !side.every(p => p.kind === 'plot')) return false
  rows[1] = [art]
  rows[2] = shortLists ? side.map(p => ({ ...p, kind: 'ledger' })) : side
  return true
}

// A shared snapshot caption belongs in the masthead only if all the
// actual bindings have the same source, date rule and other conditions.
function sameSnapshot(plan: AuthoringPlan, report: ScreenReport) {
  if (plan.queries.length || report.source || report.period || plan.name.length > 28) return false
  const first = plan.charts[0]
  const cards = report.rows.flat().filter(p => p.kind === 'card')
  return (
    cards.length >= 3 &&
    first?.filters?.some(f => f.operator === 'latest') &&
    plan.charts.every(c => c.datasetId === first.datasetId && isEqual(c.filters, first.filters))
  )
}

// A report is compiled into ordinary native components once, before the isolated
// preview. Nothing in this function needs a measured browser or current editor state.
export function composeScreenReport(
  plan: AuthoringPlan,
  report: ScreenReport,
  page: Page,
  id: (key: string) => string,
  dark: boolean,
  layout?: ReferenceLayout,
  reference?: PageReference
) {
  const { canvasStyleData: canvas, componentData, canvasViewInfo: views, componentIds: ids } = page
  const { width, height } = canvas
  const scale = Math.min(width / 1920, height / 1080)
  const px = (n: number) => Math.round(n * scale)
  const positions = new Map(
    layout?.positions?.map(({ key, left, top, width, height }) => [
      key,
      { left, top, width, height }
    ])
  )
  const useReference = positions.size > 0 && report.rows.flat().every(p => positions.has(p.key))
  const palette = reference?.design.features.includes('colors') ? reference.paint?.page : undefined
  const tones = reference ? undefined : reportPalette(plan.design, dark)
  const ink = {
    scale,
    dark,
    tones,
    sharedSnapshot: !reference && sameSnapshot(plan, report),
    unitHints: reportUnitHints(plan.charts),
    accent: palette?.light ?? plan.design?.accent ?? tones?.metric
  }
  const gap = px(14),
    left = px(34),
    widthInside = width - left * 2
  const byId = new Map(componentData.map(c => [c.id, c]))
  const layers: Item[] = []
  const paint = (c: Item, box: Rect) => {
    Object.assign(c.style, box)
    layers.push(c)
  }
  const base = (key: string, title: string, kind: 'UserView' | 'Picture' = 'UserView') => {
    const c = findNewComponentFromList(kind, kind === 'UserView' ? 'rich-text' : 'Picture', {
      value: canvas.dashboard.themeColor
    })
    Object.assign(c, { id: id(key), name: title, label: title, state: 'ready' })
    if (kind === 'UserView') {
      const view = cloneDeep(createUserView(c))
      adaptTitleFontFamily(canvas.fontFamily, view)
      view.title = title
      views[c.id] = view
    }
    clearPanel(c, views[c.id])
    return c
  }
  Object.assign(canvas, {
    backgroundColor: tones?.page ?? (dark ? '#030a15' : '#edf4fa'),
    backgroundImageEnable: false
  })
  const header = base(pageHeaderKey, plan.name)
  const mast = positions.get(pageHeaderKey) ?? {
    left,
    top: px(22),
    width: widthInside,
    height: px(77)
  }
  const sign = layout?.parts.get(pageHeaderKey)?.part.artwork
  if (useReference && sign && reference?.design.features.includes('art'))
    Object.assign(header.commonBackground, materialBackground(sign))
  const centered = useReference && layout?.parts.get(pageHeaderKey)?.part.appearance.center === true
  header.propValue.textValue = reportMasthead(plan.name, report, {
    ...ink,
    centered,
    scale: centered
      ? Math.min(
          scale,
          mast.height / 61,
          (mast.width * 0.66) / (Math.max(8, Array.from(plan.name).length + 3) * 36)
        )
      : Math.min(scale, mast.height / 77)
  })
  paint(header, mast)
  let y = px(110)
  if (plan.queries.length) {
    const q = byId.get(ids.__query_container)!
    // The report scales in canvas units. Native form fields and actions
    // keep their CSS size, including a double-width date range. Measure
    // the entire control group before deciding if it fits the masthead.
    const widths = controlWidths(page, q.id, q.propValue)
    const space = screenQuerySpace(widthInside, widths, 0, 0)
    const width = Math.max(px(660), space.queryWidth)
    const h = Math.max(px(64), space.queryMinHeight - 24)
    if (!useReference && (h < 64 || space.queryMinHeight > 72)) {
      q.commonBackground.innerPadding = { mode: 'per_edge', top: 3, bottom: 3, left: 12, right: 12 }
    }
    const titleRoom = px(140 + Math.max(plan.name.length * 36, (report.kicker?.length || 0) * 10))
    const position = positions.get('__query_container')
    if (useReference && position) paint(q, position)
    else if (
      plan.queries.length === 1 &&
      !report.period &&
      !report.source &&
      widthInside - width - gap >= titleRoom
    ) {
      header.style.width = widthInside - width - gap
      const top = Math.max(0, mast.top + Math.round((mast.height - h) / 2))
      y = Math.max(y, top + h + gap)
      paint(q, {
        left: left + widthInside - width,
        top,
        width,
        height: h
      })
    } else {
      paint(q, { left, top: y, width: widthInside, height: h })
      y += h + gap
    }
  }
  const bottom = height - px(report.source ? 46 : 30)
  // A report can carry a verified source caption outside the reference.
  // Reserve a real band for it without stretching the native graphs.
  const rows = useReference ? report.rows : displayRows(report, Boolean(plan.design.asset))
  if (!reference && !positions.size) {
    const cardWidth = Math.max(200, px(panelDesignWidth('card')))
    joinIsolatedCard(rows, plan, Math.floor((widthInside + gap) / (cardWidth + gap)))
  }
  const flexible = !reference && !positions.size && !plan.charts.some(c => c.slot)
  const autoIllustration = flexible && !!plan.design.asset
  let pairedArtBand: number | undefined
  if (autoIllustration && widthInside >= 900) {
    if (bottom - y >= px(790)) groupSingleMetric(rows, plan)
    pairedArtBand = shareFeatureBand(rows)
    shareRingBand(rows, plan)
  }
  // On a smaller canvas two simple charts can still share a column
  // with a decorative image. Lists and metric groups need the wider lane.
  const roomForArt =
    widthInside >= 1024 ||
    (widthInside >= 900 &&
      rows.length === 3 &&
      rows
        .slice(1)
        .flat()
        .every(
          panel => panel.kind === 'plot' || (panel.kind === 'feature' && !panel.values.length)
        ))
  const besideArt =
    autoIllustration && roomForArt && bottom - y >= px(790) && stackBesideArtwork(rows)
  const summaries = rows.map(row => rows.length >= 3 && widthInside >= 1024 && summaryBand(row))
  const bands = rows.map((row, index) => {
    if (summaries[index]) return 0.4
    // A half-width image needs less vertical room than a full hero.
    if (index === pairedArtBand) return 1.2
    // Keep native ranking labels legible in four-band reports.
    if (rows.length > 3 && row.some(panel => panel.kind === 'plot'))
      return Math.max(1.2, bandHeight(row))
    return bandHeight(row)
  })
  if (
    rows.length === 2 &&
    rows[0].every(panel => panel.kind === 'card') &&
    rows[1].some(panel => panel.kind === 'plot')
  ) {
    bands[0] = bands[1] * 0.32
  }
  // Reserve the frame plus room for ten native ranking labels or a
  // plot with axes and a legend. Proportional shrinking can hide the last
  // category or flatten a trend. Never exceed the middle band's height.
  if (
    autoIllustration &&
    !besideArt &&
    rows.length === 3 &&
    rows[0].every(p => p.kind === 'card') &&
    rows[1].some(p => p.kind === 'feature') &&
    rows[2].some(
      p =>
        p.plot &&
        ['bar-horizontal', 'bar', 'line', 'area', 'chart-mix-group'].includes(
          views[ids[p.plot]]?.type
        )
    )
  ) {
    const available = bottom - y - 2 * gap
    const minimum = 10 * 15 + 14 + px(61)
    const weight = ((bands[0] + bands[1]) * minimum) / Math.max(1, available - minimum)
    bands[2] = Math.max(bands[2], Math.min(bands[1], weight))
  }
  // A standalone illustration flanked by empty space should not squeeze
  // the charts into a shallow footer. Stack the final two plots beside it
  // when both remain readable. Honor explicit reference geometry.
  const standaloneArt =
    autoIllustration &&
    roomForArt &&
    rows.length === 3 &&
    rows[0].every(p => p.kind === 'card') &&
    rows[1].length === 1 &&
    rows[1][0].kind === 'feature'
  const sideCards =
    standaloneArt &&
    !!rows[1][0].artTitle &&
    rows[2].length >= 2 &&
    rows[2].length <= 4 &&
    rows[2].every(p => p.kind === 'card')
  const sidePlots =
    standaloneArt &&
    rows[1][0].values.length <= 3 &&
    bottom - y >= px(790) &&
    rows[2].length === 2 &&
    rows[2].every(p => p.kind === 'plot')
  const sideLists = besideArt && !sidePlots
  const sideStack = sideCards || sidePlots || sideLists
  const sideWidth = Math.round((widthInside - gap) * (sidePlots ? 0.42 : sideLists ? 0.36 : 0.29))
  if (sideStack) {
    bands[2] = 0
    if (besideArt) bands[0] = Math.min(bands[0], bands[1] * 0.25)
  }
  let remaining = bands.reduce((a, b) => a + b, 0)
  rows.forEach((row, rowIndex) => {
    const h =
      sideStack && rowIndex > 0
        ? bottom - y
        : Math.round(
            ((bottom - y - gap * (rows.length - rowIndex - 1)) * bands[rowIndex]) / remaining
          )
    const weights = panelWeights(
      row,
      flexible ? widthInside - 2 * gap : undefined,
      autoIllustration
    )
    let total = weights.reduce((a, b) => a + b, 0)
    let x = left
    row.forEach((panel, col) => {
      const allocated = Math.round(
        ((width - left - x - gap * (row.length - col - 1)) * weights[col]) / total
      )
      const target = useReference ? positions.get(panel.key) : undefined
      const box = target ?? { left: x, top: y, width: allocated, height: h }
      if (sideStack && rowIndex === 1) box.width -= sideWidth + gap
      if (sideStack && rowIndex === 2) {
        const pitch = (h + gap) / row.length
        box.left = left + widthInside - sideWidth
        box.top = y + Math.round(pitch * col)
        box.width = sideWidth
        box.height = y + Math.round(pitch * (col + 1)) - box.top - gap
      }
      const w = box.width
      const span = box.height
      const artOnly = panel.kind === 'feature' && !panel.values.length
      const chart = artOnly ? base(panel.key, panel.artTitle!) : byId.get(ids[panel.key])!
      const focal =
        !!target &&
        layout?.parts.get(panel.key)?.box.type === 'primary' &&
        layout?.sections?.some(section => !!section.group.frame.focalY) &&
        !!reference?.design.features.includes('art')
      // Sparse, tall panels share a row with a full-height illustration.
      // Give their numbers more prominence without enlarging long lists or
      // changing a reference layout, an explicit summary or a dense matrix.
      const spacious =
        !reference &&
        !target &&
        !summaries[rowIndex] &&
        w >= 320 * scale &&
        ((panel.kind === 'ledger' &&
          panel.values.length <= 3 &&
          panel.values.every(v => v.detail == null && v.change == null) &&
          span >= scale * (80 + panel.values.length * 135)) ||
          (panel.kind === 'matrix' &&
            panel.values.length === 3 &&
            w < 600 * scale &&
            span >= 400 * scale))
      const panelInk = {
        spacious,
        focal,
        ...ink,
        width: w,
        summary: target ? summaryBand([panel]) && w > span * 3 : summaries[rowIndex],
        scale: Math.min(scale, w / panelDesignWidth(panel.kind), span / (bands[rowIndex] * 265))
      }
      if (spacious) {
        panelInk.scale = Math.min(scale * 1.14, w / 416, span / (panel.values.length * 115 + 80))
      } else if (panel.kind === 'card' && row.length <= 4) {
        panelInk.scale = Math.max(panelInk.scale, Math.min(scale * 1.35, w / 355, span / 169))
      } else if (panel.kind === 'feature' && panel.values.length <= 3) {
        const minWidth = Math.max(620, panel.values.length * 270)
        panelInk.scale = Math.max(panelInk.scale, Math.min(scale * 1.3, w / minWidth, span / 410))
      }
      const parent = panel.kind === 'plot' ? base(panelAddress(panel), chart.name) : chart
      const view = views[parent.id]
      clearPanel(parent, view)
      parent.propValue.textValue = reportPanel(
        panel,
        chart.name,
        view,
        panelInk,
        sideCards && rowIndex === 2 ? rows[0].length + col : col
      )
      paint(parent, box)
      const n = (v: number) => Math.round(v * panelInk.scale)
      if (panel.kind === 'feature' && plan.design.asset) {
        const picture = base(reportPictureKey, panel.artTitle || chart.name, 'Picture')
        picture.propValue.url = plan.design.asset.reference
        if (!reference && !useReference) picture.style.adaptation = 'equiratio'
        // A second line of labels plus a supplemental metric row must
        // clear the illustration, including when a CJK caption wraps.
        const info = panel.values.length > 3 ? 170 : 132
        const space = artOnly ? n(55) : Math.max(n(info), Math.round(span * 0.32))
        paint(picture, {
          left: box.left + n(16),
          top: box.top + space,
          width: w - n(32),
          height: span - space - n(13)
        })
      }
      if (panel.plot) {
        const graph = byId.get(ids[panel.plot])!
        const native = views[graph.id]
        clearPanel(graph, native)
        const ring = panel.kind === 'mix'
        stylePlot(native, panelInk, panel)
        if (flexible && !plan.fontSize) fitCompactPlot(native, scale)
        if (palette?.graph.length && native.customAttr.basicStyle && !panel.linkedLegend) {
          const colors = native.customAttr.basicStyle.colors || []
          native.customAttr.basicStyle.colors = [...new Set([...palette.graph, ...colors])]
        }
        if (
          useReference &&
          !ring &&
          native.type.startsWith('pie') &&
          reference?.design.features.includes('charts')
        ) {
          // A standalone inset has no authored centre. In a narrow
          // screenshot slot the default sum would be clipped by the ring.
          const center = native.customAttr.centerContent
          if (center?.contentType === 'sum' && w < 540) center.show = false
          fitReferenceRing(native, w - n(36), span - n(61))
        }
        if (ring) {
          // Match the title, padding and extra rows in the rich text panel (14px base).
          const reserved =
            (panel.values.length > 3 ? 71 : 0) +
            (panel.values.length > 5 ? 78 : 0) +
            (hasMiniDetails(panel.values) ? 22 : 0)
          paint(graph, {
            left: box.left + n(4),
            top: box.top + n(52),
            width: Math.round((w - n(40)) * 0.44) + n(32),
            height: span - n(66 + reserved)
          })
        } else
          paint(graph, {
            left: box.left + n(18),
            top: box.top + n(48),
            width: w - n(36),
            height: span - n(61)
          })
      }
      x += allocated + gap
      total -= weights[col]
    })
    if (!sideStack || rowIndex !== 1) y += h + gap
    remaining -= bands[rowIndex]
  })
  if (report.source) {
    const foot = base('__report_source', report.source)
    foot.propValue.textValue = reportMasthead(plan.name, report, ink, true)
    paint(foot, { left, top: bottom + px(6), width: widthInside, height: px(31) })
  }
  return { ...page, componentData: layers }
}
