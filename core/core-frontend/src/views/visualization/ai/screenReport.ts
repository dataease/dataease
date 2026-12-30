import { cloneDeep } from 'lodash-es'
import { findNewComponentFromList } from '@/custom-component/component-list'
import type { AuthoringPlan, ScreenPanel, ScreenReport } from '@/api/visualization/authoringTypes'
import { createUserView } from '@/views/chart/components/editor/util/newChartView'
import { pageHeaderKey, reportPictureKey } from './creationGeometry'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { hasMiniDetails, reportMasthead, reportPanel } from './screenRichText'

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

function stylePlot(view: ChartObj, ink: { dark: boolean; scale: number }, panel: ScreenPanel) {
  const ring = panel.kind === 'mix'
  const { customAttr: attr, customStyle: style } = view
  if (ring) {
    const colors = ['#31dcf9', '#2b77dd', '#ffbd58']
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
        color: ink.dark ? '#c8ddf7' : '#183c60',
        fontSize: Math.max(11, Math.round(12 * ink.scale))
      })
  }
  if (view.type !== 'bar-horizontal' || view.yAxis.length !== 1 || view.xAxisExt?.length) return
  const label = ink.dark ? '#d0e6f8' : '#193e62'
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
    colors: ['#2bd7f9'],
    gradient: true,
    rankBands: {
      top: panel.rank?.top ?? 2,
      accent: panel.rank?.accent ?? (ink.dark ? '#ffc154' : '#bd6505'),
      track: ink.dark ? '#142a42' : '#d6e8f7'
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

function panelDesignWidth(kind: ScreenPanel['kind']) {
  if (kind === 'feature') return 710
  if (kind === 'card') return 275
  if (kind === 'matrix') return 600
  return 440
}

// The middle illustration needs room for three metric columns. Keep the
// adjacent reading lanes balanced when their planned widths differ slightly.
function panelWeights(row: ScreenPanel[]) {
  if (
    row.length === 3 &&
    row[1].kind === 'feature' &&
    Math.abs(row[0].weight - row[2].weight) <= 1
  ) {
    const side = Math.min(row[0].weight, row[2].weight)
    return [side, Math.min(2 * side, Math.max(side * 1.6, row[1].weight)), side]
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
    .map(row => row.filter(panel => !panel.artTitle || illustrated))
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

// A report is compiled into ordinary native components once, before the isolated
// preview. Nothing in this function needs a measured browser or current editor state.
export function composeScreenReport(
  plan: AuthoringPlan,
  report: ScreenReport,
  page: Page,
  id: (key: string) => string,
  dark: boolean
) {
  const { canvasStyleData: canvas, componentData, canvasViewInfo: views, componentIds: ids } = page
  const { width, height } = canvas
  const scale = Math.min(width / 1920, height / 1080)
  const px = (n: number) => Math.round(n * scale)
  const ink = { scale, dark, accent: plan.design?.accent }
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
      view.title = title
      views[c.id] = view
    }
    clearPanel(c, views[c.id])
    return c
  }
  Object.assign(canvas, {
    backgroundColor: dark ? '#030a15' : '#edf4fa',
    backgroundImageEnable: false
  })
  const header = base(pageHeaderKey, plan.name)
  header.propValue.textValue = reportMasthead(plan.name, report, ink)
  const mast = { left, top: px(22), width: widthInside, height: px(77) }
  paint(header, mast)
  let y = px(110)
  if (plan.queries.length) {
    const q = byId.get(ids.__query_container)!
    const h = px(64)
    const width = px(660)
    const titleRoom = px(140 + Math.max(plan.name.length * 36, (report.kicker?.length || 0) * 10))
    if (
      plan.queries.length === 1 &&
      !report.period &&
      !report.source &&
      widthInside - width - gap >= titleRoom
    ) {
      header.style.width = widthInside - width - gap
      paint(q, {
        left: left + widthInside - width,
        top: mast.top + Math.round((mast.height - h) / 2),
        width,
        height: h
      })
    } else {
      paint(q, { left, top: y, width: widthInside, height: h })
      y += h + gap
    }
  }
  const bottom = height - px(report.source ? 46 : 30)
  const rows = displayRows(report, Boolean(plan.design.asset))
  const summaries = rows.map(row => rows.length >= 3 && widthInside >= 1024 && summaryBand(row))
  const bands = rows.map((row, index) => {
    if (summaries[index]) return 0.4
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
  let remaining = bands.reduce((a, b) => a + b, 0)
  rows.forEach((row, rowIndex) => {
    const h = Math.round(
      ((bottom - y - gap * (rows.length - rowIndex - 1)) * bands[rowIndex]) / remaining
    )
    const weights = panelWeights(row)
    let total = weights.reduce((a, b) => a + b, 0)
    let x = left
    row.forEach((panel, col) => {
      const w = Math.round(
        ((width - left - x - gap * (row.length - col - 1)) * weights[col]) / total
      )
      const box = { left: x, top: y, width: w, height: h }
      const artOnly = panel.kind === 'feature' && !panel.values.length
      const chart = artOnly ? base(panel.key, panel.artTitle!) : byId.get(ids[panel.key])!
      const panelInk = {
        ...ink,
        width: w,
        summary: summaries[rowIndex],
        scale: Math.min(scale, w / panelDesignWidth(panel.kind), h / (bands[rowIndex] * 265))
      }
      if (panel.kind === 'card' && row.length <= 4) {
        panelInk.scale = Math.max(panelInk.scale, Math.min(scale * 1.35, w / 355, h / 169))
      } else if (panel.kind === 'feature' && panel.values.length <= 2) {
        panelInk.scale = Math.max(panelInk.scale, Math.min(scale * 1.3, w / 620, h / 410))
      }
      const parent = panel.kind === 'plot' ? base('__report_frame_' + panel.key, chart.name) : chart
      const view = views[parent.id]
      clearPanel(parent, view)
      parent.propValue.textValue = reportPanel(panel, chart.name, view, panelInk, col)
      paint(parent, box)
      const n = (v: number) => Math.round(v * panelInk.scale)
      if (panel.kind === 'feature' && plan.design.asset) {
        const picture = base(reportPictureKey, panel.artTitle || chart.name, 'Picture')
        picture.propValue.url = plan.design.asset.reference
        // A second line of labels plus a supplemental metric row must
        // clear the illustration, including when a CJK caption wraps.
        const info = panel.values.length > 3 ? 170 : 132
        const space = artOnly ? n(55) : Math.max(n(info), Math.round(h * 0.32))
        paint(picture, {
          left: x + n(16),
          top: y + space,
          width: w - n(32),
          height: h - space - n(13)
        })
      }
      if (panel.plot) {
        const graph = byId.get(ids[panel.plot])!
        const native = views[graph.id]
        clearPanel(graph, native)
        const ring = panel.kind === 'mix'
        stylePlot(native, panelInk, panel)
        if (ring) {
          // Match the title, padding and extra rows in the rich text panel (14px base).
          const reserved =
            (panel.values.length > 3 ? 71 : 0) +
            (panel.values.length > 5 ? 78 : 0) +
            (hasMiniDetails(panel.values) ? 22 : 0)
          paint(graph, {
            left: x + n(4),
            top: y + n(52),
            width: Math.round((w - n(40)) * 0.44) + n(32),
            height: h - n(66 + reserved)
          })
        } else
          paint(graph, { left: x + n(18), top: y + n(48), width: w - n(36), height: h - n(61) })
      }
      x += w + gap
      total -= weights[col]
    })
    y += h + gap
    remaining -= bands[rowIndex]
  })
  if (report.source) {
    const foot = base('__report_source', report.source)
    foot.propValue.textValue = reportMasthead(plan.name, report, ink, true)
    paint(foot, { left, top: bottom + px(6), width: widthInside, height: px(31) })
  }
  return { ...page, componentData: layers }
}
