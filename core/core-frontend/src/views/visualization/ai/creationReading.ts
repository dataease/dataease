import { cloneDeep, isEqual, pick } from 'lodash-es'
import { rememberVerifiedGrid } from '@/utils/dashboardGridPosition'
import { syncShapeItemStyle } from '@/utils/style'
import { validDashboardGrid } from './dashboardGridValidation'
import { fitStackedRanking } from './dashboardReadingLayout'
import { fitCategoryNames } from '@/views/chart/components/js/panel/common/categoryFit'
import {
  fitScreenPieWidth,
  fitScreenRows,
  validComposition,
  type ReviewGrid
} from './renderComposition'
import type { ChartQueryResult } from '@/api/chart'
import { authoringAxisNames, type AuthoringRenderBox } from '@/api/visualization/authoringTypes'
import { valueFormatter } from '@/views/chart/components/js/formatter'
import { colorContrast } from './renderContrast'
import type { NativeCanvasSnapshot } from './nativeCanvas'

// The inspector can change bindings before it records an undo entry. Compare
// the query, not the cached rows, positioning or renderer-generated formatters.
function analysisBinding(view?: ChartObj) {
  if (!view?.tableId) return
  return {
    ...pick(view, ['tableId', 'aggregate', 'resultMode', 'resultCount', 'customFilter']),
    parameters: view.calParams?.length ? view.calParams : null,
    drill: view.drillFilters?.length ? view.drillFilters : null,
    axes: authoringAxisNames.map(axis =>
      (view[axis] ?? []).map(field =>
        pick(field, [
          'id',
          'summary',
          'dateStyle',
          'datePattern',
          'filter',
          'compareCalc',
          'sort',
          'customSort'
        ])
      )
    )
  }
}

export function sameAnalysisBindings(
  ids: string[],
  saved: NativeCanvasSnapshot['canvasViewInfo'],
  current: NativeCanvasSnapshot['canvasViewInfo']
) {
  return ids.every(id => isEqual(analysisBinding(saved[id]), analysisBinding(current[id])))
}

export interface ChartReading {
  templateWidths?: string[]
  id: string
  oneRow?: boolean
  measuresAsRows?: boolean
  palette?: number[]
  label?: 'extrema' | 'light' | 'dark' | 'rank' | 'percentages'
  compactValues?: boolean
  trendPeaks?: boolean
  categoryLimit?: number
  categories?: { limit?: number; font?: number; rotate: number; minHeight?: number }
  hideCenterTotal?: boolean
  completeRankValues?: boolean
  rankCount?: number
  compactRank?: boolean
  tightRank?: boolean
  table?: {
    row: number
    header: number
    font: number
    compact?: boolean
    extend?: boolean
    referenceOnly?: boolean
  }
}

interface Point {
  category?: unknown
  field?: unknown
  value?: unknown
}

// The renderer and the repair pass must read the same category series.
// Combination charts store the shared X axis on the first left series.
export function categoryPoints(view?: ChartObj, result?: ChartQueryResult): Point[] | undefined {
  const data = result?.data
  if (view?.type === 'chart-mix-group') return data?.left?.data?.[0]?.data
  const rows: Point[] | undefined = data?.data
  // Mirror the native bar renderer's ignoreData policy. A null row has
  // no tick. A zero is still a measured value and needs a tick and label.
  if (
    (view?.type === 'bar-horizontal' || view?.type === 'bar') &&
    view.senior?.functionCfg?.emptyDataStrategy === 'ignoreData' &&
    Array.isArray(rows)
  )
    return rows.filter(row => row?.value !== null)
  return rows
}

function estimatedEm(text: string) {
  return [...text].reduce((size, ch) => size + (/^[0-9.,-]$/.test(ch) ? 0.6 : 1), 0)
}

// The native renderer clips the sum and its unit to the chord below the
// title. Only suppress optional auto-generated totals that cannot fit.
function clippedTotal(view: ChartObj, points: Point[], box: AuthoringRenderBox) {
  const { centerContent: center, basicStyle } = view.customAttr
  const format = view.yAxis[0].formatterCfg
  if (
    view.type !== 'pie-donut' ||
    !center?.show ||
    center.contentType !== 'sum' ||
    center.formatterMode !== 'quota' ||
    !format
  )
    return false
  const diameter =
    (Math.min(box.metrics.plotWidth || 0, box.metrics.plotHeight || 0) * basicStyle.innerRadius) /
    100
  const total = points.reduce((sum, p) => sum + Number(p.value), 0)
  if (!(diameter > 0) || !Number.isFinite(total)) return false
  const value = String(valueFormatter(total, cloneDeep(format)))
  const font = center.contentStyle.fontSize
  const title = center.title ? center.titleStyle.fontSize : 0
  return Math.hypot(estimatedEm(value) * font + 8, (font + title) * 1.2 + 4) > diameter
}

// The native axis shortens by UTF-16 length. Never split a surrogate
// pair or give two categories the same abbreviated name.
function distinctPrefixes(labels: string[], limit: number) {
  return (
    labels.every(x => x.length <= limit || ![...x].some(c => c.length > 1)) &&
    new Set(labels.map(x => x.slice(0, limit))).size === labels.length
  )
}

// A panoramic design turns on native value labels. The number of points
// (and their formatted width) only becomes known after querying the preview.
// Leave sparse series and explicit full-display requests alone.
function measuredLabels(
  view: ChartObj,
  points: Point[],
  box: AuthoringRenderBox,
  hint: ChartReading,
  screen = false
) {
  if (view.xAxisExt?.length || view.extStack?.length) return
  const width = box.metrics.plotWidth || 0
  const { label } = view.customAttr
  if (view.type === 'line' && points.length > 8 && label?.show && !label.fullDisplay) {
    const series = label.seriesLabelFormatter?.find(item => item.id === view.yAxis[0].id)
    if (!series?.show || !series.formatterCfg || series.showExtremum || !width) return
    const values = points.map(point => point?.value).filter(n => n != null)
    if (
      values.length <= 8 ||
      !values.every((n): n is number => typeof n === 'number' && Number.isFinite(n))
    )
      return
    // Do not format or spread the full history of a high-frequency signal.
    // Once even a one-character tag per point will not fit, only the
    // widths of the two possible extremum tags matter.
    const max = values.reduce((a, b) => Math.max(a, b))
    const min = values.reduce((a, b) => Math.min(a, b))
    const font = series.fontSize || label.fontSize || 12
    const dense = values.length * font > width
    const em = (dense ? [min, max] : values).map(n =>
      estimatedEm(String(valueFormatter(n, series.formatterCfg)))
    )
    if (
      dense ||
      box.metrics.labelCollisions ||
      em.reduce((total, size) => total + size + 1, 0) * font > width
    ) {
      // The native extremum mark annotates all tied positions. Avoid
      // replacing a dense run of repeated values with the same run of tags.
      const peaks = values.reduce((count, n) => (n === max || n === min ? count + 1 : count), 0)
      hint.trendPeaks = peaks === 2 && (Math.max(...em) + 2) * font * 2 < width
    }
  }
  if (view.type === 'bar-horizontal' && view.xAxis[0].deType === 0) {
    const tick = view.customStyle?.yAxis?.axisLabel
    if (!tick?.show || !tick.lengthLimit || tick.rotate || !width) return
    const names = points.map(point => point.field)
    if (!names.every((name): name is string => typeof name === 'string' && name.length <= 32))
      return
    const longest = Math.max(...names.map(name => name.length))
    // A truncated label can extend across its bar. Prefer the full name if
    // there is room. Otherwise try a short, unique prefix and remeasure.
    const font = tick.fontSize || 12
    if (
      box.metrics.rankSkipped &&
      longest > tick.lengthLimit &&
      longest * font <= box.width * 0.32 &&
      width - (longest - tick.lengthLimit) * font >= 180
    ) {
      hint.categoryLimit = longest
      return
    }
    if (box.metrics.rankSkipped || box.metrics.rankUnscaled || (screen && compactRanking(box))) {
      const limit = 6
      if (limit < tick.lengthLimit && limit < longest && distinctPrefixes(names, limit))
        hint.categoryLimit = limit
      return
    }
    if (width < 220) return
    const extra = (longest - tick.lengthLimit) * (tick.fontSize || 12)
    if (extra > 0 && extra < width * 0.25) hint.categoryLimit = longest
  }
}

// At this size the automatic numeric axis often shows only the origin.
// Try exact values on the bars and keep the change only after remeasurement.
function compactRanking(box: AuthoringRenderBox) {
  return (
    box.width < 260 &&
    box.height <= 210 &&
    !box.metrics.visibleLabels &&
    !!box.metrics.plotWidth &&
    box.metrics.plotWidth < 160
  )
}

function valueLabelSize(width: number, height: number, count: number) {
  if (width < 300 || count >= 9) return 10
  return width >= 360 && height >= 265 ? 14 : 11
}

// Consider replacing the value axis with per-bar values only when the
// full measured series fits. readableAfter checks the actual number of labels.
function fitsShortRanking(
  view: ChartObj,
  points: Point[],
  box: AuthoringRenderBox,
  hint: ChartReading
) {
  const metric = view.yAxis[0]
  // A category-sorted comparison can also lose labels on a short screen.
  // Keep the input order and the original marks. Only a real ranking can
  // use a descending series as its scale.
  const ranked = metric.sort === 'desc' && (view.xAxis[0].sort ?? 'none') === 'none'
  if (
    (!box.metrics.rankSkipped && !box.metrics.rankUnscaled && !compactRanking(box)) ||
    points.length > 10 ||
    (box.height > 320 && !box.metrics.rankUnscaled) ||
    (!ranked && !box.metrics.rankSkipped) ||
    !metric.formatterCfg ||
    view.customAttr.label?.position !== 'right'
  )
    return false
  // When the category caption can be shortened, try using the reclaimed
  // width. The rendered labels are checked again before the repair is kept.
  const tick = view.customStyle?.yAxis?.axisLabel
  const limit = hint.categoryLimit ?? tick?.lengthLimit
  const plot = box.metrics.plotWidth ?? 0
  const usable =
    limit && (box.width < 300 || (box.metrics.rankUnscaled && hint.categoryLimit))
      ? Math.max(plot, box.width - limit * (tick?.fontSize || 11) - 32)
      : plot
  const size = valueLabelSize(box.width, box.height, points.length)
  return points.every(({ value }, i) => {
    if (
      typeof value !== 'number' ||
      !Number.isFinite(value) ||
      value < 0 ||
      (ranked && (i === 0 ? value === 0 : value > Number(points[i - 1].value)))
    )
      return false
    const text = String(valueFormatter(value, metric.formatterCfg))
    return usable >= (size <= 10 ? 36 : 46) + estimatedEm(text) * size
  })
}

function labelStyle(
  view: ChartObj,
  points: Point[],
  box: AuthoringRenderBox,
  members: number,
  screen: boolean
): Pick<ChartReading, 'label' | 'compactValues' | 'compactRank'> | undefined {
  const { label, basicStyle } = view.customAttr
  const metric = view.yAxis[0]
  const ranking = view.type === 'bar-horizontal'
  // A long, truncated category can flag rankSkipped even on a very
  // tall plot. Only a genuinely shallow plot needs compact labels.
  const shortRank =
    screen && ranking && box.height <= 210 && box.metrics.rankSkipped && points.length <= 6
  if (
    !label ||
    label.show ||
    label.seriesLabelFormatter?.length ||
    (!ranking && view.xAxis[0].deType !== 1) ||
    !metric?.formatterCfg ||
    points.length < 2 ||
    points.length > (ranking ? 16 : 8) ||
    (!ranking && (basicStyle.gradient || basicStyle.alpha !== 100)) ||
    (box.metrics.plotHeight || 0) < (shortRank ? 72 : 110)
  )
    return
  const values = points.map(p => p.value)
  if (!values.every((n): n is number => typeof n === 'number' && Number.isFinite(n))) return
  const width = box.metrics.plotWidth || 0
  const font = box.metrics.labelPx || label.fontSize || 12
  const format = metric.formatterCfg
  // Native auto keeps future fractional values. Avoid losing precision by rounding to whole units.
  const compactValues =
    (view.type === 'bar-group' || ranking) &&
    format.type === 'value' &&
    format.unit === 1 &&
    (format.sourceUnit ?? 1) === 1 &&
    values.every(Number.isSafeInteger)
  const longest = Math.max(
    ...values.map(n => {
      const text = String(
        valueFormatter(n, { ...format, type: compactValues ? 'auto' : format.type })
      )
      return estimatedEm(text)
    })
  )
  // Expose exact values next to the native bars when there is room.
  // The measured result must also pass the same clipping and collision checks.
  if (ranking) {
    // A short plot can trade its numeric axis for a value on every bar.
    // Keep the original scale, decimal places and suffix on the label.
    if (
      shortRank &&
      label.position === 'right' &&
      Math.min(...values) >= 0 &&
      values.every(
        n => width >= 46 + estimatedEm(String(valueFormatter(n, format))) * Math.min(12, font)
      )
    )
      return { compactRank: true }
    // A compact comparison with a handful of categories can leave a
    // third of its plot for numeric labels. Measure the formatted text,
    // including the unit, and recheck actual collisions after rendering.
    const minWidth =
      values.length <= (values.includes(0) ? 6 : 5)
        ? Math.max(240, (longest + 1) * font * 3)
        : Math.max(300, (longest + 2) * font * 4)
    if (
      !view.xAxisExt?.length &&
      // Ascending rankings can legitimately return only zeroes. Retain
      // a measured zero beside each category even when no bar has length.
      (metric.sort === 'desc' ||
        metric.sort === 'asc' ||
        (metric.sort === 'none' && values.length <= 6)) &&
      label.position === 'right' &&
      Math.min(...values) >= 0 &&
      width >= minWidth &&
      box.metrics.plotHeight >= (font + 8) * points.length
    )
      return { label: 'rank', compactValues }
    return
  }
  if (
    view.type === 'line' &&
    !view.xAxisExt?.length &&
    values.length === 2 &&
    values[0] !== values[1] &&
    width > Math.max(240, (longest + 2) * font * 2)
  )
    return { label: 'extrema' }
  if (
    view.type !== 'bar-group' ||
    !members ||
    Math.min(...values) <= 0 ||
    (Math.min(...values) / Math.max(...values)) * box.metrics.plotHeight < font * 2.5
  )
    return
  const columns = new Set(points.map(p => p.field)).size * members
  // Group padding and rounded bar ends leave less than half the category slot for ink.
  if ((width * 0.44) / columns < font * (longest + 0.9)) return
  const colors = basicStyle.colors.slice(0, members)
  // A group has a single native ink setting. Skip labels if no ink works on every fill.
  const contrast = (ink: string) => Math.min(...colors.map(fill => colorContrast(ink, fill) || 0))
  const dark = contrast('#071324')
  const light = contrast('#FFFFFF')
  if (Math.max(dark, light) >= 3) return { label: dark > light ? 'dark' : 'light', compactValues }
}

const flatTable = (view?: ChartObj) => view?.type === 'table-info' || view?.type === 'table-normal'

// A short native table may occupy one side of a large screen. Fit
// the observed rows to that space without changing pagination, fields or
// precision. Keep the ordinary scroll behaviour for partial and crowded pages.
function shortTable(
  view: ChartObj,
  sample: ChartQueryResult | undefined,
  box: AuthoringRenderBox,
  screen: boolean,
  besidePie: boolean
) {
  const { basicStyle, tableCell, tableHeader } = view.customAttr ?? {}
  const rows = sample?.data?.tableRow
  const fields = [...(view.xAxis ?? []), ...(view.yAxis ?? [])]
  const columns = fields.length
  if (
    !Array.isArray(rows) ||
    rows.length < (screen ? 1 : 2) ||
    rows.length > 16 ||
    !columns ||
    columns > 12 ||
    !tableCell ||
    !tableHeader ||
    basicStyle?.tableColumnMode !== 'adapt' ||
    basicStyle.showSummary ||
    view.xAxisExt?.length ||
    view.yAxisExt?.length ||
    tableHeader.showIndex ||
    tableHeader.headerGroupConfig?.columns?.length ||
    rows.length >= basicStyle.tablePageSize ||
    Number(sample?.totalItems) > rows.length ||
    tableCell.tableItemHeight !== 36 ||
    tableHeader.tableTitleHeight !== 36 ||
    tableCell.tableItemAlign === 'custom' ||
    tableHeader.tableHeaderAlign === 'custom' ||
    box.metrics.clipped ||
    box.metrics.titleOverflow ||
    box.metrics.empty
  )
    return
  // Account for the title, native table footer and editor-to-full-screen
  // scaling. Only compact a complete page if every row fits at a readable
  // height. Preserve the original column alignment and font in this case.
  const base = Math.max(tableCell.tableItemFontSize, tableHeader.tableTitleFontSize)
  const inner = box.height - (box.metrics.titlePx ?? 0)
  const lines = rows.length + 1
  const minimum = Math.max(24, base + 10)
  const preferred = Math.floor((inner - (screen ? 72 : 90)) / lines)
  // Allow a short table just below its minimum to borrow a grid row.
  // The editor must still reserve the footer at smaller viewer sizes.
  const extend = !screen && preferred < minimum && inner >= minimum * lines + 68
  const fit = extend ? minimum : preferred
  // Compact rows do not change the native column widths. Four full-width
  // glyphs plus cell padding is enough for compact labels on a narrow panel.
  const minColumnWidth = base * 4 + 24
  if (fit < 36 && fit >= minimum && box.width >= columns * minColumnWidth) {
    return { row: fit, header: fit, font: base, compact: true, ...(extend && { extend }) }
  }
  // A complete compact summary can use spare vertical space without changing
  // native fonts or alignment. Reserve the same footer as when shrinking rows.
  if (
    !screen &&
    fit >= 42 &&
    rows.length <= 6 &&
    columns <= 4 &&
    (besidePie || (fit >= 54 && box.width >= columns * minColumnWidth))
  ) {
    // A table inside a tall dashboard column cannot shrink its grid row
    // without moving neighbouring groups. Distribute the complete result
    // inside the existing bounds instead. Reserve the native pagination.
    const row = Math.min(96, fit)
    return { row, header: Math.min(row, 64), font: base, compact: true }
  }
  // A wide detail band can now span the full dashboard, with several
  // smaller panels below. Fit its complete native result without changing
  // the reference boundaries, alignment, paging or column definitions.
  if (
    !screen &&
    columns > 4 &&
    box.width >= Math.max(780, columns * minColumnWidth) &&
    fit >= 42 &&
    Number(sample?.totalItems) === rows.length
  ) {
    const row = Math.min(60, fit)
    return { row, header: Math.min(row, 48), font: base, compact: true, referenceOnly: true }
  }
  if (!screen || columns > 5) return
  const available = inner - 56
  const header = Math.min(76, Math.floor(available / (rows.length + 1)))
  const row = Math.min(
    rows.length === 1 ? 128 : 180,
    Math.floor((available - header) / rows.length)
  )
  if (row < Math.max(24, base + 10) || row === tableCell.tableItemHeight) return
  // Bound text size using local display lengths. Only geometry leaves the iframe.
  let length = 8
  for (const field of fields) {
    length = Math.max(length, field.name?.length ?? 0)
    for (const record of rows)
      length = Math.max(length, String(record?.[field.dataeaseName] ?? '').length)
  }
  const safe = Math.floor((box.width / columns - 52) / (length + 2))
  const font = Math.max(base, Math.min(24, Math.floor(row * 0.41), safe))
  return { row, header, font }
}

// Compare only fully observed categorical series within the same dataset and dimension.
// Member names and measured numbers stay in this frame, never in the page or review request.
// A wide, single-group summary can leave a tall side panel virtually empty.
// Keep the grouping and every aggregate. A native pivot can show their names
// and values vertically without replacing the table with static text.
function narrowSummary(view: ChartObj, box: AuthoringRenderBox) {
  const { basicStyle, tableCell, tableHeader } = view.customAttr ?? {}
  if (view.type !== 'table-normal' || view.xAxis?.length !== 1 || !(view.yAxis?.length >= 4))
    return false
  const columnWidth = [...view.xAxis, ...view.yAxis].reduce((width, field) => {
    const label = String(field.chartShowName || field.name || '')
    const units = Array.from(label).reduce((n, ch) => n + (ch.charCodeAt(0) < 128 ? 0.65 : 1), 0)
    return width + Math.max(96, Math.min(235, units * (tableHeader?.tableTitleFontSize || 12) + 24))
  }, 16)
  return (
    (view.resultMode !== 'custom' || view.resultCount > 1) &&
    basicStyle?.tableColumnMode === 'adapt' &&
    tableHeader &&
    !tableHeader.showIndex &&
    tableHeader.tableHeaderAlign !== 'custom' &&
    tableCell &&
    tableCell.tableItemAlign !== 'custom' &&
    box.width >= 330 &&
    box.width < columnWidth &&
    box.height - (box.metrics.titlePx ?? 0) >= 185 &&
    !box.metrics.empty
  )
}

// A short category series should have a name below each bar. Use native
// truncation (full value retained on hover) only for distinguishable
// prefixes. Never shorten the source data, field binding or tooltip.
function fitCategories(
  view: ChartObj,
  points: Point[] | undefined,
  box: AuthoringRenderBox,
  screen: boolean
): ChartReading['categories'] {
  const tick = view?.customStyle?.xAxis?.axisLabel
  const width = box.metrics.plotWidth || 0
  const height = box.metrics.plotHeight || 0
  if (!box.metrics.missingCategories || !tick?.show || !width || !height) return
  const mixedGrid = !screen && view.type === 'chart-mix-group'
  const direction = Number(tick.rotate) > 0 ? 1 : -1
  if (!Array.isArray(points) || !['bar', 'bar-group', 'chart-mix-group'].includes(view.type)) return
  const names = points.map(p => p?.field)
  if (
    !names.every((name): name is string => typeof name === 'string' && !!name && name.length <= 128)
  )
    return
  const labels = [...new Set(names)]
  if (labels.length < 2 || labels.length > 10) return
  const space = width / labels.length
  const base = tick.fontSize || 12
  // At small screen sizes native auto-hide can discard every second
  // category even after rotation, clipping one more label at the bottom.
  // Prefer two distinct glyphs with a level baseline if space allows.
  if (
    screen &&
    view.type !== 'chart-mix-group' &&
    base < 12 &&
    labels.some(label => label.length > 2) &&
    space >= 3 * base + 6 &&
    space < 5 * base &&
    distinctPrefixes(labels, 2)
  )
    return { limit: 2, font: base, rotate: 0 }
  if (screen && view.type === 'chart-mix-group' && height >= 76) {
    // A short report panel cannot afford the height of long rotated
    // captions. Use the same distinguishable names as the renderer.
    const font = Math.min(base, Math.max(12, Math.floor((space - 10) / 5)))
    const limit = Math.min(12, Math.floor((space - 10) / font) - 1)
    if (fitCategoryNames(labels, limit)) return { font, limit, rotate: 0 }
  }
  if (height < 115 && !mixedGrid) return
  if (view.type === 'chart-mix-group') {
    // For short labels try
    // horizontal ticks first, reserving the gap between adjacent values.
    const longest = Math.max(...labels.map(estimatedEm))
    const font = Math.min(base, Math.max(12, Math.floor((space - 10) / longest)))
    if (mixedGrid && longest * font + 8 > space && longest <= 24) {
      // On a dashboard prefer complete combination chart labels. Fit
      // their horizontal projection and reserve the extra height in the same
      // trial so the longer caption cannot collapse the plot above it.
      const radians = Math.acos(Math.max(0, (space - font - 10) / (longest * font)))
      const angle = Math.min(65, Math.max(30, Math.ceil((radians * 180) / Math.PI)))
      const projection = (size: number, degrees: number) => {
        const a = (Math.abs(degrees) * Math.PI) / 180
        return size * (longest * Math.sin(a) + Math.cos(a))
      }
      const inset = Math.max(0, box.height - height - projection(base, Number(tick.rotate) || 0))
      const minHeight = Math.ceil(inset + projection(font, angle) + 132)
      return { font, rotate: direction * angle, minHeight }
    }
    const rotate = space >= longest * font + 8 ? 0 : height >= 185 ? direction * 55 : tick.rotate
    return { font, rotate }
  }
  // A design pass may have rotated already abbreviated names far enough
  // to clip the last glyph. Restore short names when each bar has room.
  const length = Math.max(...labels.map(x => x.length))
  if (
    length >= 3 &&
    length <= 12 &&
    Number(tick.rotate) &&
    tick.lengthLimit &&
    tick.lengthLimit < length
  ) {
    const full = Math.min(base, Math.floor((space - 10) / Math.max(...labels.map(estimatedEm))))
    if (full >= 12) return { limit: length, rotate: 0, font: full }
  }
  const font = Math.min(base, Math.max(12, Math.floor((space - 6) / 5.6)))
  const budget = Math.max(3, Math.min(12, Math.floor((space - 6) / font - 1.4)))
  const longest = Math.max(...labels.map(x => x.length))
  // The dashboard can scale labels up independently of the configured
  // font. If the renderer already hid ticks at this exact limit, leave
  // room for the ellipsis rather than testing an identical chart again.
  const current = tick.lengthLimit || longest
  const retry = !screen && !tick.rotate && current < longest && current > 3 && base === font
  const limit = Math.min(budget, tick.rotate ? longest : current - (retry ? 1 : 0), longest)
  if (limit < longest && distinctPrefixes(labels, limit)) {
    // The native label includes a trailing ellipsis. On a narrow plot
    // allow room for it even after the category text has been shortened.
    const rotate = space < (limit + 1) * font + 6 ? direction * 55 : 0
    return { limit, font, rotate }
  }
  if (height >= 145 && Math.abs(Number(tick.rotate) || 0) < 45)
    return { rotate: direction * 45, font }
}

export function chartReadings(
  views: NativeCanvasSnapshot['canvasViewInfo'],
  samples: ReadonlyMap<string, { result: ChartQueryResult }>,
  boxes: AuthoringRenderBox[],
  screen = false
) {
  const references = new Map<string, string[]>()
  const output: ChartReading[] = []
  const ordered = [...boxes].sort(
    (a, b) => Number(views[b.id]?.type === 'bar-group') - Number(views[a.id]?.type === 'bar-group')
  )
  for (const box of ordered) {
    const { id } = box
    const view = views[id]
    if (flatTable(view)) {
      const result = samples.get(id)?.result
      const besidePie =
        !screen &&
        boxes.some(
          other =>
            other.y === box.y &&
            other.height === box.height &&
            ['pie', 'pie-donut'].includes(views[other.id]?.type)
        )
      const table = shortTable(view, result, box, screen, besidePie)
      const single =
        result?.data?.tableRow?.length === 1 &&
        !(Number(result.totalItems) > 1) &&
        !view.customAttr?.basicStyle?.showSummary &&
        !view.customAttr?.tableHeader?.headerGroupConfig?.columns?.length &&
        !view.xAxisExt?.length &&
        !view.yAxisExt?.length &&
        view.customAttr?.basicStyle?.tablePageSize > 1
      const measuresAsRows = single && narrowSummary(view, box)
      const oneRow = !screen && single && !table
      if (measuresAsRows || oneRow || table) output.push({ id, measuresAsRows, oneRow, table })
      continue
    }
    const points = categoryPoints(view, samples.get(id)?.result)
    const categories = fitCategories(view, points, box, screen)
    if (view?.type === 'bar' || view?.type === 'chart-mix-group') {
      if (categories) output.push({ id, categories })
      continue
    }
    const style = view?.customAttr?.basicStyle
    // Label density depends on the real axis, not on the palette or
    // whether the series has threshold/point colours.
    let rankCount: number | undefined
    if (
      view?.type === 'bar-horizontal' &&
      view.xAxis?.length === 1 &&
      view.yAxis?.length === 1 &&
      view.xAxis[0]?.deType === 0 &&
      view.yAxis[0]?.sort &&
      view.customStyle?.yAxis?.show &&
      view.customStyle.yAxis.axisLabel?.show &&
      !view.xAxisExt?.length &&
      !view.extStack?.length &&
      !style?.calcTopN &&
      Array.isArray(points) &&
      points.length >= 2 &&
      points.length <= 12 &&
      points.every(p => p?.value != null && typeof p.field === 'string' && p.field) &&
      new Set(points.map(p => p.field)).size === points.length
    )
      rankCount = points.length
    if (
      !view ||
      !['line', 'bar-group', 'bar-horizontal', 'pie', 'pie-donut'].includes(view.type) ||
      !view.tableId ||
      view.xAxis?.length !== 1 ||
      view.yAxis?.length !== 1 ||
      view.yAxisExt?.length ||
      !view.xAxis[0] ||
      !view.yAxis[0] ||
      !Array.isArray(style?.colors) ||
      !style.colors.length ||
      style.seriesColor?.length ||
      view.senior?.threshold?.enable ||
      !Array.isArray(points) ||
      points.length < 2 ||
      points.length > 128 ||
      points.some(p => p?.value == null)
    ) {
      if (rankCount) output.push({ id, rankCount })
      // Palette matching is deliberately bounded to small, complete
      // categories. A dense line still needs a readability check.
      if (
        view?.type === 'line' &&
        view.tableId &&
        view.xAxis?.length === 1 &&
        view.yAxis?.length === 1 &&
        !view.yAxisExt?.length &&
        view.yAxis[0] &&
        Array.isArray(points) &&
        points.length > 8
      ) {
        const trend: ChartReading = { id }
        try {
          measuredLabels(view, points, box, trend)
          if (trend.trendPeaks !== undefined) output.push(trend)
        } catch {
          // Preserve a custom formatter that cannot be sampled.
        }
      }
      continue
    }
    const pie = view.type === 'pie' || view.type === 'pie-donut'
    const group = pie ? view.xAxis[0] : view.xAxisExt?.[0]
    const hint: ChartReading = { id, categories, rankCount }
    let members = 0
    if (group?.id && group.deType === 0) {
      const names = points.map(p => (pie ? p.field : p.category))
      if (!names.every((n): n is string => typeof n === 'string' && !!n && n.length <= 100))
        continue
      const labels = [...new Set(names)]
      members = labels.length
      if (members > style.colors.length || (pie && members !== points.length)) continue
      const key = JSON.stringify([view.tableId, group.id, style.colors.slice(0, members)])
      const reference = references.get(key)
      if (!reference) references.set(key, labels)
      else {
        const order = labels.map(name => reference.indexOf(name))
        if (order.every(i => i >= 0) && order.some((n, i) => n !== i)) hint.palette = order
      }
    }
    // The native spider layout can hide a thin slice near the seam. Only
    // try outside labels for a short, fully measured positive series. Recheck
    // actual bounds and collisions before accepting the candidate.
    if (
      pie &&
      members === points.length &&
      members <= 4 &&
      box.metrics.visibleLabels === members - 1 &&
      !box.metrics.labelCollisions &&
      (box.metrics.plotWidth ?? 0) >= 300 &&
      (box.metrics.plotHeight ?? 0) >= 180 &&
      points.every(point => Number(point.value) > 0) &&
      outerPercentages(view) &&
      !view.customAttr.label.fullDisplay
    )
      hint.label = 'percentages'
    try {
      if (!pie) {
        measuredLabels(view, points, box, hint, screen)
        if (screen && rankCount && fitsShortRanking(view, points, box, hint)) hint.tightRank = true
        Object.assign(hint, labelStyle(view, points, box, members, screen))
      } else if (clippedTotal(view, points, box)) hint.hideCenterTotal = true
    } catch {
      // A custom native formatter can reject an unsupported sample. Keep the original labels.
    }
    if (
      box.metrics.rankSkipped &&
      view.type === 'bar-horizontal' &&
      box.metrics.visibleLabels === points.length &&
      !box.metrics.brokenLabels &&
      !box.metrics.labelCollisions
    )
      hint.completeRankValues = true
    if (
      hint.palette ||
      hint.label ||
      hint.hideCenterTotal ||
      hint.completeRankValues ||
      hint.rankCount ||
      hint.trendPeaks !== undefined ||
      hint.categoryLimit ||
      hint.categories
    )
      output.push(hint)
  }
  return output
}

function outerPercentages(view: ChartObj) {
  const label = view.customAttr?.label
  return (
    ['pie', 'pie-donut'].includes(view.type) &&
    label?.show &&
    label.position === 'outer' &&
    label.showProportion &&
    !label.showDimension &&
    !label.showQuota
  )
}

// A wrapped percentage is a single number. Reserve horizontal space for
// its full text and the leader. Re-measure before retaining a smaller ring.
export function fitOuterPercentages(
  view: ChartObj,
  metrics: AuthoringRenderBox['metrics'],
  allowFontFit = false
) {
  const { basicStyle, label } = view.customAttr ?? {}
  const { plotWidth, plotHeight, visibleLabels, brokenLabels, labelCollisions } = metrics
  if (!outerPercentages(view) || !brokenLabels || !visibleLabels || labelCollisions !== 0)
    return false
  label.fullDisplay = true
  if (!basicStyle?.radius || !plotWidth || !plotHeight || visibleLabels > 6) return true
  const size = metrics.labelPx || label.fontSize || 12
  const diameter = Math.min(plotWidth, plotHeight)
  // A tall or nearly square donut leaves less horizontal label space. In particular
  // the left-hand leader can force the % sign onto a second line. Keep
  // the requested precision and reserve room on both sides of the ring.
  const narrow =
    plotWidth < plotHeight * 1.2 && plotWidth < 28 * size && !view.customAttr.centerContent?.show
  // The renderer adds its leader *and* a connector gap to the text
  // width. Account for native label scaling when reopening a dashboard.
  const inset = Math.ceil(size * 5) + 26
  // The measured label can be smaller than its configured font on a
  // scaled canvas. Write the native size and check the scaled result again.
  if (narrow && allowFontFit && label.fontSize > 12)
    label.fontSize = Math.min(label.fontSize, Math.max(12, Math.floor(plotWidth / 26)))
  const available = Math.floor(((plotWidth - 2 * inset) * 100) / diameter)
  // A narrow grid can still wrap just the '%' at half diameter.
  // Keep the inner/outer ratio and accept the trial only after rendering.
  // A very small native canvas may have under 55px left for the
  // leader, the decimal places and the '%' sign. Keep the precision.
  const floor = narrow && allowFontFit ? (plotWidth < 260 ? 40 : 48) : 50
  const radius = Math.max(floor, plotWidth <= diameter * 1.06 ? Math.min(54, available) : available)
  if (radius < basicStyle.radius) {
    if (view.type === 'pie-donut' && basicStyle.innerRadius > 0)
      basicStyle.innerRadius = Math.round((basicStyle.innerRadius * radius) / basicStyle.radius)
    basicStyle.radius = radius
  }
  return true
}

// On a short, wide plot an outside percentage can use the lateral space.
// Keep a ring at least one label high without enlarging a crowded pie.
export function donutFloor(metrics: AuthoringRenderBox['metrics']) {
  const { plotWidth, plotHeight, visibleLabels, labelCollisions, brokenLabels } = metrics
  const size = metrics.labelPx || 12
  if (
    !plotHeight ||
    !plotWidth ||
    plotHeight > 15 * size ||
    plotWidth < plotHeight + 2 * (4 * size + 20) ||
    !visibleLabels ||
    visibleLabels > 6 ||
    labelCollisions ||
    brokenLabels
  )
    return
  return { radius: 92, thickness: Math.min(36, Math.max(24, Math.ceil((200 * size) / plotHeight))) }
}

function fitWideDonut(view: ChartObj, metrics: AuthoringRenderBox['metrics']) {
  const { basicStyle, label, centerContent } = view.customAttr ?? {}
  if (
    view.type !== 'pie-donut' ||
    !basicStyle?.radius ||
    !basicStyle.innerRadius ||
    !label?.show ||
    label.position !== 'outer' ||
    !label.showProportion ||
    label.showDimension ||
    label.showQuota
  )
    return false
  const minimum = donutFloor(metrics)
  if (!minimum) return false
  const outer = Math.max(minimum.radius, basicStyle.radius)
  const inner = centerContent?.show
    ? basicStyle.innerRadius
    : Math.min(basicStyle.innerRadius, outer - minimum.thickness)
  if (outer === basicStyle.radius && inner === basicStyle.innerRadius) return false
  basicStyle.radius = outer
  basicStyle.innerRadius = inner
  return true
}

// A short table and the complete chart band above it can share their
// available rows. Keep order, total height and grid edges unchanged.
function fitTableBand(page: NativeCanvasSnapshot, id: string, grid: ReviewGrid, extend = false) {
  const items = page.componentData
  const table = items.find(c => c.id === id)
  if (
    !table ||
    table.sizeX !== grid.columns ||
    table.isLock ||
    table.freeze ||
    !validDashboardGrid(items, grid.columns)
  )
    return false
  // Use spare page title space before reducing the diameter of a neighbouring
  // ring. Only move entire, unlocked rows between the two full-width bands.
  const heading = items.find(c => c.y === 1 && c.innerType === 'DePageHeader')
  if (
    extend &&
    heading?.sizeX === grid.columns &&
    !heading.propValue?.caption &&
    (heading.sizeY - 1) * grid.cell.height >= 66 &&
    heading.sizeY - 1 >= Math.ceil(grid.columns / 24)
  ) {
    const moving = items.filter(c => c.y <= table.y)
    if (moving.every(c => !c.isLock && !c.freeze)) {
      heading.sizeY--
      table.sizeY++
      for (const c of moving) {
        if (c !== heading) c.y--
        syncShapeItemStyle(c, grid.cell.width, grid.cell.height)
      }
      rememberVerifiedGrid(page.canvasStyleData, 'canvas-main', items)
      return true
    }
  }
  // A KPI or query band between the plots and the table can move intact.
  // Stop at partial, locked or staggered bands to preserve the native grid.
  const above = (y: number) => {
    const row = items.filter(c => c.y + c.sizeY === y)
    return row.reduce((sum, c) => sum + c.sizeX, 0) === grid.columns &&
      row.every(c => c.y === row[0].y && !c.isLock && !c.freeze)
      ? row
      : []
  }
  const between: typeof items = []
  let other = above(table.y)
  while (
    !extend &&
    other.length &&
    other.every(
      c =>
        c.innerType === 'VQuery' ||
        (c.component === 'UserView' && page.canvasViewInfo[c.id]?.type === 'indicator')
    )
  ) {
    between.push(...other)
    other = above(other[0].y)
  }
  if (
    !other.length ||
    !other.every(
      c =>
        c.component === 'UserView' &&
        [
          'bar-horizontal',
          'pie',
          'pie-donut',
          'line',
          'bar',
          'chart-mix-group',
          'bar-group'
        ].includes(page.canvasViewInfo[c.id]?.type)
    )
  )
    return false
  const rows = extend
    ? table.sizeY + 1
    : Math.max(Math.ceil(160 / grid.cell.height), Math.ceil(grid.columns / 12))
  const extra = table.sizeY - rows
  if (!Number.isSafeInteger(extra) || (!extend && extra < 1)) return false
  if (extend && other.some(c => (c.sizeY - 1) * grid.cell.height < 190)) return false
  table.y += extra
  table.sizeY = rows
  for (const chart of other) chart.sizeY += extra
  for (const item of between) item.y += extra
  for (const item of [...other, ...between, table])
    syncShapeItemStyle(item, grid.cell.width, grid.cell.height)
  rememberVerifiedGrid(page.canvasStyleData, 'canvas-main', items)
  return true
}

// G2 can skip both category and value labels on a short horizontal axis.
// Use the distinct rows actually returned by the query. A dashboard may be
// opened at a smaller size than the authoring preview. Reserve enough cells
// there too, without changing fixed layouts or moving part of a row.
// A wide comparison followed by a crowded strip can share its existing
// height. Only shorten its ticks when another plot on the same dimension
// has already found an unambiguous short label. Verify both bands again.
function pairWithPreviousPlot(
  page: NativeCanvasSnapshot,
  grid: ReviewGrid,
  row: NativeCanvasSnapshot['componentData']
) {
  const count = row.length - 1
  if (count < 2 || count > 3 || grid.columns % count) return false
  const previous = page.componentData.find(
    c => c.y + c.sizeY === row[0].y && c.sizeX === grid.columns
  )
  if (!previous || previous.isLock || previous.freeze || previous.dashboardHidden) return false
  const chart = page.canvasViewInfo[previous.id]
  const axis = chart?.customStyle?.xAxis?.axisLabel
  if (chart?.type !== 'bar' || !axis?.show || !chart.xAxis?.[0]?.id || chart.xAxis[0].deType !== 0)
    return false
  const peer = row
    .map(c => page.canvasViewInfo[c.id])
    .find(
      v =>
        v.type === 'bar' &&
        v.tableId === chart.tableId &&
        v.xAxis?.[0]?.id === chart.xAxis[0].id &&
        v.customStyle?.xAxis?.axisLabel?.lengthLimit > 0 &&
        v.customStyle.xAxis.axisLabel.lengthLimit <= 5
    )
  if (!peer) return false
  const top = [previous, row[0]]
  const height = Math.ceil((previous.sizeY + row[0].sizeY) / 2)
  const bottom = previous.sizeY + row[0].sizeY - height
  const start = previous.y
  for (const [i, c] of [...top, ...row.slice(1)].entries()) {
    c.x = 1 + (i < 2 ? (i * grid.columns) / 2 : ((i - 2) * grid.columns) / count)
    c.sizeX = grid.columns / (i < 2 ? 2 : count)
    c.y = i < 2 ? start : start + height
    c.sizeY = i < 2 ? height : bottom
    if (i < 2) {
      const view = page.canvasViewInfo[c.id]
      const tick = view.customStyle?.xAxis?.axisLabel
      if (view.type === 'bar' && view.xAxis?.[0]?.deType === 0 && tick?.show) {
        tick.rotate = 0
        if (i === 0) {
          tick.lengthLimit = Math.min(5, tick.lengthLimit || 5)
          tick.fontSize = Math.min(
            tick.fontSize || 12,
            peer.customStyle.xAxis.axisLabel.fontSize || 12
          )
        }
      }
    }
    syncShapeItemStyle(c, grid.cell.width, grid.cell.height)
  }
  rememberVerifiedGrid(page.canvasStyleData, 'canvas-main', page.componentData)
  return true
}

// A taller pie has a larger radius. Keep its outer labels intact when
// adding space for a neighbouring ranking. Use only width available above
// each chart's minimum, preserving the supplied order and total row width.
function reserveOuterLabels(
  page: NativeCanvasSnapshot,
  row: NativeCanvasSnapshot['componentData'],
  columns: number
) {
  if (row.length < 2 || row.length > 3) return
  const views = row.map(c => page.canvasViewInfo[c.id])
  const pie = views.findIndex(
    v => v && ['pie', 'pie-donut'].includes(v.type) && v.customAttr?.label?.show
  )
  if (
    pie < 0 ||
    views.some(
      (v, i) =>
        i !== pie &&
        !['bar-horizontal', 'bar', 'bar-group', 'line', 'chart-mix-group'].includes(v?.type)
    )
  )
    return
  const minimum = Math.ceil(columns * (row.length === 2 ? 4 / 9 : 13 / 36))
  const needed = minimum - row[pie].sizeX
  if (needed <= 0) return
  const other = row.filter((_, i) => i !== pie)
  let remaining = columns - minimum
  const widths = other
    .sort((a, b) => a.sizeX - b.sizeX)
    .map((c, i) => {
      const width = Math.min(c.sizeX, Math.floor(remaining / (other.length - i)))
      remaining -= width
      return width
    })
  if (remaining || widths.some(width => width < columns * 0.28)) return
  row[pie].sizeX = minimum
  other.forEach((c, i) => (c.sizeX = widths[i]))
  let left = 1
  for (const c of row) {
    c.x = left
    left += c.sizeX
  }
}

// Only reflow an intact row in a newly composed dashboard. Move later
// rows as a unit. Partial, staggered or pinned layouts must stay put.
function reflowBand(
  page: NativeCanvasSnapshot,
  grid: ReviewGrid,
  id: string,
  growth: number | 'pairs'
) {
  const items = page.componentData
  const anchor = items.find(c => c.id === id)
  if (!anchor || page.templateAssets || !validDashboardGrid(items, grid.columns)) return false
  const { y, sizeY } = anchor
  const row = items.filter(c => c.y === y).sort((a, b) => a.x - b.x)
  const moved = items.filter(c => c.y >= y)
  const split = growth === 'pairs'
  if (
    split &&
    (row.length < 3 ||
      grid.columns % 2 ||
      !row.every(c =>
        ['bar', 'bar-group', 'line', 'chart-mix-group'].includes(page.canvasViewInfo[c.id]?.type)
      ))
  )
    return false
  const extra = growth === 'pairs' ? (Math.ceil(row.length / 2) - 1) * sizeY : growth
  if (
    !Number.isSafeInteger(extra) ||
    extra <= 0 ||
    row.some(c => c.sizeY !== sizeY) ||
    row.reduce((sum, c) => sum + c.sizeX, 0) !== grid.columns ||
    moved.some(c => c.isLock || c.freeze || c.dashboardHidden || c.y + c.sizeY + extra > 2 ** 31)
  )
    return false
  if (split && pairWithPreviousPlot(page, grid, row)) return true
  for (const c of moved) if (c.y > y) c.y += extra
  if (split) {
    // The native categorical axis has already skipped labels at the
    // shortest readable length. Widen plots before shrinking any text.
    row.forEach((c, index) => {
      c.y += Math.floor(index / 2) * sizeY
      c.sizeX = index % 2 === 0 && index === row.length - 1 ? grid.columns : grid.columns / 2
      c.x = 1 + (index % 2) * c.sizeX
      const view = page.canvasViewInfo[c.id]
      const tick = view.customStyle?.xAxis?.axisLabel
      if (
        view.type === 'bar' &&
        view.xAxis?.[0]?.deType === 0 &&
        tick?.show &&
        tick.lengthLimit > 0 &&
        tick.lengthLimit <= 3
      )
        tick.rotate = 0
    })
  } else {
    for (const c of row) c.sizeY += extra
    if (page.canvasViewInfo[id]?.type === 'bar-horizontal') {
      reserveOuterLabels(page, row, grid.columns)
    }
  }
  for (const c of moved) syncShapeItemStyle(c, grid.cell.width, grid.cell.height)
  rememberVerifiedGrid(page.canvasStyleData, 'canvas-main', items)
  return true
}

function fitRankBand(
  page: NativeCanvasSnapshot,
  grid: ReviewGrid,
  hint: ChartReading,
  box: AuthoringRenderBox,
  allowFontFit: boolean
) {
  const count = hint.rankCount
  const items = page.componentData
  const panel = items.find(c => c.id === hint.id)
  const view = page.canvasViewInfo[hint.id]
  const tick = view?.customStyle?.yAxis?.axisLabel
  if (
    !panel ||
    panel.isLock ||
    panel.freeze ||
    !tick ||
    view.type !== 'bar-horizontal' ||
    !count ||
    !Number.isInteger(count) ||
    count < 2 ||
    count > 12 ||
    !box.metrics.plotHeight ||
    !validDashboardGrid(items, grid.columns)
  )
    return false
  const cell = Math.min(grid.cell.height, 1366 / grid.columns)
  if (!(cell > 0)) return false
  const inset = Math.max(0, box.height - box.metrics.plotHeight)
  const font = tick.fontSize || 12
  // Leave the native renderer enough room for the tick gap and the
  // scaled authoring canvas, which can be shorter than the preview frame.
  const space = (size: number) => inset + count * (size + 11) + 10
  if (!box.metrics.rankSkipped && panel.sizeY * cell >= space(font)) return false
  const fit = allowFontFit ? Math.min(12, font) : font
  const extra = Math.ceil(space(fit) / cell) - panel.sizeY
  if (
    extra > 0 &&
    !reflowBand(page, grid, panel.id, extra) &&
    !fitStackedRanking(page, grid, panel, extra)
  )
    return false
  if (fit !== font) tick.fontSize = fit
  return extra > 0 || fit !== font
}

// A positive angle in the native bottom time axis projects the
// first (often widest) date into the zero tick on the left. Rotate into
// the plot, then let the native render decide whether both axes still fit.
export function timeTickAngle(view?: ChartObj, plotHeight?: number): number | undefined {
  const tick = view?.customStyle?.xAxis?.axisLabel
  if (
    !tick?.show ||
    view?.xAxis?.[0]?.deType !== 1 ||
    !['line', 'chart-mix-group', 'bar', 'bar-group'].includes(view.type)
  )
    return
  const angle = Number(tick.rotate) || 0
  if (view.type === 'chart-mix-group' && angle > -55) return -55
  // A shallow turn separates the first date and the lowest Y tick
  // without taking most of the height from a short trend plot.
  if (angle === 0 && view.type === 'line' && plotHeight && plotHeight < 160) return -16
  if (angle >= 0) return -35
  if (angle > -50) return -50
}

function applyCategoryLabels(
  view: ChartObj,
  hint: ChartReading['categories'],
  allowFontFit: boolean
) {
  if (
    !hint ||
    !['bar', 'bar-group', 'chart-mix-group'].includes(view?.type) ||
    !view.customStyle?.xAxis?.axisLabel
  )
    return false
  const label = view.customStyle.xAxis.axisLabel
  const { limit, rotate, font } = hint
  if (limit && Number.isInteger(limit) && limit >= 2 && limit <= 12) {
    label.lengthLimit = limit
    if (view.type === 'chart-mix-group') label.fitCategories = true
  }
  if (
    allowFontFit &&
    font &&
    Number.isInteger(font) &&
    font >= 12 &&
    (font < label.fontSize || (font === label.fontSize && view.type === 'chart-mix-group'))
  ) {
    label.fontSize = font
    // An oversized numeric axis can use more than a third of a narrow
    // panel. Reclaim that space without changing units or precision.
    if (view.type === 'chart-mix-group') {
      // Both value axes consume horizontal space on a combination chart.
      // Preserve their scale and formatting, and never enlarge a smaller font.
      for (const axis of [view.customStyle.yAxis, view.customStyle.yAxisExt]) {
        const numeric = axis?.axisLabel
        if (axis?.show && numeric?.show && numeric.fontSize > font + 2) numeric.fontSize = font + 2
      }
    } else {
      const numeric = view.customStyle?.yAxis?.axisLabel
      if (numeric?.show && limit && numeric.fontSize > font + 3) numeric.fontSize = font + 3
    }
  }
  if (Number.isInteger(rotate) && Math.abs(rotate) <= 65) label.rotate = rotate
  return true
}

function enableSeriesLabel(view: ChartObj, line: boolean, compactValues = false) {
  const style = view.customAttr.label
  const axis = view.yAxis[0]
  // Native line and horizontal bar renderers read the field's series
  // formatter. labelFormatter alone would print unscaled source values.
  style.show = true
  if (!line) style.outsideGap = 8
  const formatterCfg = cloneDeep(axis.formatterCfg)
  if (!line && compactValues && formatterCfg?.type === 'value' && formatterCfg.unit === 1)
    formatterCfg.type = 'auto'
  style.seriesLabelFormatter = [
    {
      ...cloneDeep(axis),
      formatterCfg,
      seriesId: axis.id,
      axisType: 'yAxis',
      show: true,
      color: style.color,
      fontSize: style.fontSize,
      position: line ? 'top' : 'right',
      showExtremum: line
    }
  ]
}

export function applyChartReadings<T extends NativeCanvasSnapshot>(
  page: T,
  hints: ChartReading[] = [],
  boxes: AuthoringRenderBox[] = [],
  grid?: ReviewGrid,
  referenceCharts = false,
  allowFontFit = false
) {
  if (!Array.isArray(hints) || hints.length > page.componentData.length) return
  const candidates = boxes.filter(
    ({ id, metrics }) =>
      metrics.brokenLabels ||
      (!referenceCharts && metrics.tickCollisions && timeTickAngle(page.canvasViewInfo[id])) ||
      (page.canvasViewInfo[id]?.type === 'pie-donut' && donutFloor(metrics))
  )
  const ranks = page.templateAssets ? boxes.filter(b => b.metrics.rankSkipped) : []
  if (!hints.length && !candidates.length && !ranks.length) return
  const next = cloneDeep(page)
  let changed = false
  for (const { id, metrics } of candidates) {
    const view = Object.hasOwn(next.canvasViewInfo, id) && next.canvasViewInfo[id]
    if (view && !referenceCharts && metrics.tickCollisions) {
      const angle = timeTickAngle(view, metrics.plotHeight)
      if (angle !== undefined) {
        view.customStyle.xAxis.axisLabel.rotate = angle
        changed = true
      }
    }
    if (
      view &&
      (fitOuterPercentages(view, metrics, allowFontFit && !referenceCharts) ||
        fitWideDonut(view, metrics))
    )
      changed = true
  }
  if (!changed && !hints.length && !ranks.length) return
  for (const hint of hints) {
    if (!hint || typeof hint.id !== 'string') return
    const { id, palette, label, compactValues } = hint
    if (!Object.hasOwn(next.canvasViewInfo, id)) return
    const view = next.canvasViewInfo[id]
    if (referenceCharts && hint.measuresAsRows && view.type === 'table-normal') {
      const item = next.componentData.find(c => c.id === id)
      const { tableHeader, tableCell, basicStyle } = view.customAttr ?? {}
      if (item?.innerType !== 'table-normal' || !tableHeader || !tableCell || !basicStyle) continue
      item.innerType = view.type = 'table-pivot'
      basicStyle.quotaPosition = 'row'
      // Pivot defaults include totals. A one-group summary would repeat
      // each value, including percentages that cannot be added together.
      const totals = view.customAttr.tableTotal
      for (const axis of [totals?.row, totals?.col]) {
        if (axis) axis.showGrandTotals = axis.showSubTotals = false
      }
      tableHeader.tableHeaderColBgColor = tableHeader.tableHeaderCornerBgColor =
        tableHeader.tableHeaderBgColor
      tableHeader.tableHeaderColFontColor = tableHeader.tableHeaderCornerFontColor =
        tableHeader.tableHeaderFontColor
      tableHeader.tableTitleCornerFontSize = tableHeader.tableTitleColFontSize =
        tableHeader.tableTitleFontSize
      // A short, complete pivot can use the available height. Keep the
      // native footer and title free, and cap extra spacing on tall rails.
      const box = boxes.find(b => b.id === id)
      const room = box ? box.height - (box.metrics.titlePx ?? 0) - (grid ? 90 : 72) : 0
      const height = Math.max(
        28,
        Math.min(grid ? 60 : 88, Math.floor(room / (view.yAxis.length + 1))),
        tableHeader.tableTitleFontSize + 12,
        tableCell.tableItemFontSize + 12
      )
      tableHeader.tableTitleHeight = tableCell.tableItemHeight = height
      changed = true
      continue
    }
    if (hint.oneRow && flatTable(view)) {
      if (grid && fitTableBand(next, id, grid)) changed = true
      continue
    }
    if (hint.table && flatTable(view)) {
      if (hint.table.referenceOnly && !referenceCharts) continue
      const { row, header, font } = hint.table
      const { tableCell, tableHeader } = view.customAttr ?? {}
      if (
        !tableCell ||
        !tableHeader ||
        ![row, header, font].every(Number.isInteger) ||
        row < 24 ||
        row > 180 ||
        header < 24 ||
        header > 76 ||
        font < 12 ||
        font > 24
      )
        continue
      if (hint.table.extend && (!grid || !fitTableBand(next, id, grid, true))) continue
      changed = true
      tableCell.tableItemHeight = row
      tableHeader.tableTitleHeight = header
      if (hint.table.compact) continue
      tableCell.tableItemFontSize = tableHeader.tableTitleFontSize = font
      tableCell.tableItemAlign = tableHeader.tableHeaderAlign = 'center'
      continue
    }
    if (
      !referenceCharts &&
      !hint.categories?.minHeight &&
      applyCategoryLabels(view, hint.categories, allowFontFit) &&
      view.type !== 'bar-group'
    )
      continue
    if (!view?.customAttr || view.yAxis?.length !== 1) return
    const { basicStyle: basic, label: style, centerContent } = view.customAttr
    if (
      !referenceCharts &&
      hint.hideCenterTotal &&
      view.type === 'pie-donut' &&
      centerContent?.contentType === 'sum'
    )
      centerContent.show = false
    if (palette) {
      const colors = basic?.colors
      if (!Array.isArray(colors) || !['pie', 'pie-donut', 'bar-group', 'line'].includes(view.type))
        return
      if (
        !Array.isArray(palette) ||
        !palette.length ||
        palette.length > colors.length ||
        new Set(palette).size !== palette.length ||
        !palette.every(i => Number.isInteger(i) && i >= 0 && i < palette.length)
      )
        return
      basic.colors = [...palette.map(i => colors[i]), ...colors.slice(palette.length)]
    }
    if (label === 'percentages' && outerPercentages(view)) {
      style.fullDisplay = true
      continue
    }
    if (!referenceCharts && hint.trendPeaks !== undefined && view.type === 'line' && style?.show) {
      const series = style.seriesLabelFormatter?.find(item => item.id === view.yAxis[0].id)
      if (series) {
        series.show = false
        series.showExtremum = hint.trendPeaks
        style.show = hint.trendPeaks
      }
    }
    if (
      !referenceCharts &&
      hint.categoryLimit &&
      view.type === 'bar-horizontal' &&
      view.customStyle?.yAxis?.axisLabel
    )
      view.customStyle.yAxis.axisLabel.lengthLimit = hint.categoryLimit
    if (!label || !style || style.show) continue
    const axis = view.yAxis[0]
    const line = label === 'extrema' && view.type === 'line'
    const horizontal =
      label === 'rank' && view.type === 'bar-horizontal' && style.position === 'right'
    if (line || horizontal) {
      enableSeriesLabel(view, line, compactValues)
    } else if (view.type === 'bar-group' && (label === 'light' || label === 'dark')) {
      style.show = true
      style.position = 'middle'
      style.color = label === 'dark' ? '#071324' : '#FFFFFF'
      style.labelFormatter = cloneDeep(axis.formatterCfg)
      if (
        compactValues &&
        style.labelFormatter?.type === 'value' &&
        style.labelFormatter.unit === 1
      )
        style.labelFormatter.type = 'auto'
    }
  }
  if (grid && !referenceCharts && !page.templateAssets) {
    for (const hint of hints) {
      if (!hint.rankCount) continue
      const box = boxes.find(b => b.id === hint.id)
      if (box && fitRankBand(next, grid, hint, box, allowFontFit)) changed = true
    }
  }
  for (const { id, metrics } of ranks) {
    const view = next.canvasViewInfo[id]
    const tick = view?.customStyle?.yAxis?.axisLabel
    if (view?.type !== 'bar-horizontal' || !tick) continue
    // Fitting the axis labels is local to this panel. Only trade the numeric
    // axis for extra height if native value labels already carry the scale.
    tick.fontSize = Math.min(tick.fontSize || 12, 10)
    const label = view.customAttr.label
    if (
      metrics.plotHeight < 190 &&
      hints.some(hint => hint.id === id && hint.completeRankValues) &&
      label?.show &&
      label.position === 'right' &&
      view.customStyle.xAxis
    )
      view.customStyle.xAxis.show = false
    changed = true
  }
  return changed ||
    hints.some(
      hint =>
        !hint.oneRow &&
        !hint.table &&
        !hint.measuresAsRows &&
        !hint.categories?.minHeight &&
        (!hint.rankCount || hint.label || hint.categoryLimit)
    )
    ? next
    : undefined
}

export function needsPlotHeight(box: AuthoringRenderBox, view?: ChartObj) {
  const plot = box.metrics.plotHeight
  return !!(
    view &&
    ['line', 'bar-group', 'chart-mix-group', 'area'].includes(view.type) &&
    !box.metrics.empty &&
    plot &&
    plot < 112 &&
    plot < box.height * 0.45
  )
}

// The model can change a plot after its first measurement. Only correct
// remaining, measured failures. Never touch data, title content or units.
// Restrict the compact layout to an automatic, short screen panel.
// The final render must prove that every category still has a numeric value.
function compactScreenRank(
  view: ChartObj,
  item: NativeCanvasSnapshot['componentData'][number],
  hint: ChartReading
) {
  const label = view.customAttr?.label
  const axis = view.customStyle?.xAxis
  if (
    !axis?.show ||
    !label ||
    (item.style.height > 210 && !hint.tightRank) ||
    !hint.rankCount ||
    view.yAxis?.length !== 1 ||
    view.xAxisExt?.length ||
    view.extStack?.length
  )
    return false
  if (hint.tightRank && label.position === 'right') {
    const style = view.customAttr.basicStyle
    if (!label.show) enableSeriesLabel(view, false)
    label.fontSize = valueLabelSize(item.style.width, item.style.height, hint.rankCount)
    const tick = view.customStyle.yAxis?.axisLabel
    if (item.style.width < 260 && tick?.fontSize > 10) tick.fontSize = 10
    if (item.style.width < 300 && tick?.lengthLimit > 0 && tick.lengthLimit <= 6)
      tick.fitCategories = true
    label.outsideGap = 6
    for (const row of label.seriesLabelFormatter ?? []) row.fontSize = label.fontSize
    if (view.resultMode === 'custom' && view.resultCount <= 10) label.fullDisplay = true
    const track = item.commonBackground?.backgroundColor
    if (view.yAxis[0].sort === 'desc' && style?.colors?.[0] && track && !style.rankBands)
      style.rankBands = { top: 0, accent: style.colors[0], track }
  } else if (!label.show && hint.compactRank && label.position === 'right') {
    label.fontSize = Math.min(12, label.fontSize || 12)
    enableSeriesLabel(view, false)
    label.outsideGap = 6
  } else if (!label.show || !hint.completeRankValues) return false
  const padding = item.commonBackground?.innerPadding
  if (padding?.mode === 'uniform' && padding.top > 4) {
    item.commonBackground.innerPadding = {
      mode: 'per_edge',
      left: padding.top,
      right: padding.top,
      top: 4,
      bottom: 4
    }
  }
  axis.show = false
  return true
}

export function fitReadingErrors<T extends NativeCanvasSnapshot>(
  page: T,
  boxes: AuthoringRenderBox[],
  readings: ChartReading[] = [],
  grid?: ReviewGrid,
  fitLayout = false,
  fixed: ReadonlySet<string> = new Set()
) {
  const gridRanks = fitLayout && grid && readings.some(item => item.rankCount)
  const screenRanks = !grid && !page.templateAssets && readings.some(item => item.tightRank)
  if (
    !gridRanks &&
    !screenRanks &&
    !boxes.some(
      b =>
        b.metrics.rankSkipped ||
        b.metrics.rankUnscaled ||
        b.metrics.missingCategories ||
        b.metrics.tickCollisions ||
        b.metrics.numberOverflow ||
        (fitLayout && b.metrics.brokenLabels) ||
        (fitLayout && !grid && needsPlotHeight(b, page.canvasViewInfo[b.id]))
    )
  )
    return
  const next = cloneDeep(page)
  let changed = false
  const space = new Map<string, number>()
  for (const box of boxes) {
    const { id, metrics } = box
    const item = next.componentData.find(c => c.id === id)
    const view = next.canvasViewInfo[id]
    if (!view || !item || item.isLock || item.freeze) continue
    // Check the winning draft even if the last repair only changed the
    // neighbouring plot. Reopening the grid can narrow a previously safe ring.
    if (
      fitLayout &&
      !page.templateAssets &&
      metrics.brokenLabels &&
      fitOuterPercentages(view, metrics, true)
    ) {
      if (
        !grid &&
        metrics.plotWidth &&
        metrics.plotHeight &&
        metrics.plotWidth < metrics.plotHeight &&
        metrics.plotWidth < 28 * (metrics.labelPx || 12) &&
        !view.customAttr.centerContent?.show
      ) {
        const padding = item.commonBackground?.innerPadding
        const legend = view.customStyle?.legend
        // Use spare vertical space for the complete key. Keep the category
        // colours, label precision and ring instead of hiding a thin slice.
        if (legend?.show && legend.orient === 'horizontal') legend.displayMode = 'tile'
        if (padding?.mode === 'uniform' && padding.top > 8) padding.top = 8
        if (fitScreenPieWidth(next, item, fixed)) changed = true
      }
      if (
        !isEqual(view.customAttr, page.canvasViewInfo[id]?.customAttr) ||
        !isEqual(view.customStyle, page.canvasViewInfo[id]?.customStyle) ||
        !isEqual(item.commonBackground, page.componentData.find(c => c.id === id)?.commonBackground)
      )
        changed = true
    }
    if (fitLayout && !grid && metrics.plotHeight && needsPlotHeight(box, view))
      space.set(id, 132 - metrics.plotHeight)
    if (
      metrics.missingCategories &&
      !metrics.tickCollisions &&
      !page.templateAssets &&
      item.sizeX === page.componentData.find(c => c.id === id)?.sizeX
    ) {
      const tick = view.customStyle?.xAxis?.axisLabel
      const hint = readings.find(r => r.id === id)?.categories
      // A local angle change is preferable to an extra dashboard row when
      // every tick already has enough horizontal room. Verify in the same
      // preview before allowing the change onto the canvas.
      const level = hint?.rotate === 0 && tick?.rotate && !hint.minHeight
      if (!level && fitLayout && grid && reflowBand(next, grid, id, 'pairs')) {
        changed = true
      } else if (hint?.minHeight) {
        if (!fitLayout || !grid || view.type !== 'chart-mix-group' || hint.minHeight > 512) continue
        const cell = Math.min(grid.cell.height, 1366 / grid.columns)
        if (!(cell > 0)) continue
        const extra = Math.ceil(hint.minHeight / cell) - item.sizeY
        if (extra > 0 && !reflowBand(next, grid, id, extra)) continue
        applyCategoryLabels(view, hint, true)
        if (extra > 0 || !isEqual(view.customStyle, page.canvasViewInfo[id].customStyle))
          changed = true
      } else if (
        // A design pass can narrow this plot or replace the first axis fit.
        // Use the latest native measurement before shrinking the font alone.
        applyCategoryLabels(view, hint, true) &&
        !isEqual(view.customStyle, page.canvasViewInfo[id].customStyle)
      ) {
        changed = true
      } else if (
        view.type === 'bar' &&
        view.xAxis?.[0]?.deType === 0 &&
        tick?.show &&
        tick.fontSize > 12
      ) {
        tick.fontSize = Math.max(12, tick.fontSize - 2)
        changed = true
      }
    }
    if (metrics.tickCollisions) {
      const angle = timeTickAngle(view, metrics.plotHeight)
      const tick = view.customStyle?.xAxis?.axisLabel
      if (
        angle !== undefined &&
        fitLayout &&
        !grid &&
        !page.templateAssets &&
        metrics.plotHeight &&
        metrics.plotHeight < 130 &&
        !tick?.rotate &&
        tick?.fontSize > 10
      ) {
        // At this height a slanted date can consume half the plot. Try
        // horizontal ticks with a little more space and remeasure first.
        tick.fontSize = Math.min(11, tick.fontSize - 1)
        const padding = item.commonBackground?.innerPadding
        if (padding?.mode === 'uniform' && padding.top > 8) padding.top = 8
        changed = true
      } else if (angle !== undefined) {
        view.customStyle.xAxis.axisLabel.rotate = angle
        // A slanted date consumes vertical space. Reserve it in the
        // row before measuring again so we do not flatten the series.
        if (fitLayout && grid && metrics.plotHeight && metrics.plotHeight < 135) {
          const original = page.componentData.find(c => c.id === id)
          const target =
            (original?.sizeY ?? item.sizeY) +
            Math.ceil((135 - metrics.plotHeight) / grid.cell.height)
          reflowBand(next, grid, id, target - item.sizeY)
        }
        if (fitLayout && !grid && metrics.plotHeight && metrics.plotHeight < 162)
          space.set(id, 162 - metrics.plotHeight)
        changed = true
      }
    }
    // A later layout decision can undo the responsive height fitted before
    // review. Check the final dashboard against a smaller display as well.
    // A fixed row still allows fitting its own labels. Only a flexible
    // layout may transfer height between rows.
    if (
      (metrics.rankSkipped || metrics.rankUnscaled || gridRanks || screenRanks) &&
      view.type === 'bar-horizontal'
    ) {
      const tick = view.customStyle?.yAxis?.axisLabel
      if (!tick?.show) continue
      const hint = readings.find(r => r.id === id)
      if (
        !page.templateAssets &&
        (metrics.rankSkipped || metrics.rankUnscaled || hint?.tightRank) &&
        hint?.categoryLimit &&
        hint.categoryLimit !== tick.lengthLimit
      ) {
        tick.lengthLimit = hint.categoryLimit
        changed = true
        // If the problem is horizontal, preserve the designed font and
        // existing value axis. Do not make a readable chart smaller.
        if (
          !metrics.rankUnscaled &&
          hint.rankCount &&
          (metrics.plotHeight ?? 0) >= hint.rankCount * (tick.fontSize + 10) + 8
        )
          continue
      }
      if (metrics.rankSkipped && tick.fontSize > 12) {
        tick.fontSize = 12
        changed = true
      }
      if ((fitLayout || !grid) && hint?.rankCount) {
        if (grid) {
          if (fitRankBand(next, grid, hint, box, true)) changed = true
        } else if (
          (metrics.rankSkipped || hint.tightRank) &&
          !page.templateAssets &&
          compactScreenRank(view, item, hint)
        ) {
          changed = true
        } else if (fitLayout && metrics.rankSkipped && metrics.plotHeight && hint.rankCount <= 12) {
          space.set(id, hint.rankCount * (tick.fontSize + 11) + 10 - metrics.plotHeight)
        }
      }
    }
    const indicator = view.customAttr?.indicator
    const font = fittedNumberSize(metrics, indicator?.fontSize)
    if (font !== undefined && view.type === 'indicator' && indicator) {
      indicator.fontSize = font
      changed = true
    }
  }
  if (space.size && fitScreenRows(next, page, space)) return next
  // fitScreenRows validates the candidate against its original bounds.
  if (changed && ((grid && !space.size) || validComposition(next, page, grid))) return next
}

export function fittedNumberSize(metrics: AuthoringRenderBox['metrics'], font?: number) {
  const { numberPx, numberWidth, numberOverflow } = metrics
  if (!numberPx || !numberWidth || !numberOverflow || !font || numberPx <= 16) return
  // Wrapped suffixes need a single line of horizontal space. Measuring
  // against the line height used to shrink a long amount to the minimum.
  const ratio = Math.max(16 / numberPx, 1 - (numberOverflow + 8) / numberWidth)
  const size = Math.max(Math.ceil((16 * font) / numberPx), Math.floor(font * ratio))
  if (size < font) return size
}

export function readableAfter(
  before: AuthoringRenderBox[],
  after: AuthoringRenderBox[],
  views: NativeCanvasSnapshot['canvasViewInfo'],
  readings: ChartReading[] = []
) {
  if (before.length !== after.length) return false
  const check = new Map(after.map(box => [box.id, box.metrics]))
  const defects = [
    'empty',
    'clipped',
    'titleOverflow',
    'numberOverflow',
    'pointOverlap',
    'reportCollisions',
    'reportOverflow',
    'brokenLabels',
    'rankSkipped',
    'rankUnscaled',
    'missingCategories',
    'labelCollisions',
    'tickCollisions'
  ] as const
  return before.every(({ id, metrics }) => {
    const next = check.get(id)
    if (!next || !defects.every(key => (next[key] ?? 0) <= (metrics[key] ?? 0))) return false
    // Rotating a long tick must not consume the entire plot.
    if (
      (metrics.missingCategories || metrics.tickCollisions) &&
      metrics.plotHeight &&
      (next.plotHeight || 0) < Math.min(105, metrics.plotHeight)
    )
      return false
    const view = views[id]
    if (
      (metrics.rankSkipped ||
        metrics.rankUnscaled ||
        readings.some(h => h.id === id && h.tightRank)) &&
      view?.type === 'bar-horizontal' &&
      view.customStyle?.xAxis?.show === false
    ) {
      const count = readings.find(r => r.id === id)?.rankCount
      if (count && (next.visibleLabels ?? 0) < count) return false
    }
    // Other charts can intentionally have multi-line labels. This stricter
    // condition applies only to the percentage labels targeted above.
    if (
      (metrics.brokenLabels ||
        view?.customAttr?.label?.fullDisplay ||
        (view?.type === 'pie-donut' && donutFloor(metrics))) &&
      metrics.visibleLabels &&
      view &&
      ['pie', 'pie-donut'].includes(view.type)
    ) {
      const label = view.customAttr?.label
      if (label?.showProportion && !label.showQuota && !label.showDimension)
        return (next.visibleLabels ?? 0) >= metrics.visibleLabels && !next.brokenLabels
    }
    return true
  })
}
