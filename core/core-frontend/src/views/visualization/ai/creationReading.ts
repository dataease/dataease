import { cloneDeep, isEqual, pick } from 'lodash-es'
import { rememberVerifiedGrid } from '@/utils/dashboardGridPosition'
import { syncShapeItemStyle } from '@/utils/style'
import { validDashboardGrid } from './dashboardGridValidation'
import type { ReviewGrid } from './renderComposition'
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
  id: string
  oneRow?: boolean
  palette?: number[]
  label?: 'extrema' | 'light' | 'dark' | 'rank' | 'percentages'
  compactValues?: boolean
  table?: { row: number; header: number; font: number; compact?: boolean; extend?: boolean }
}

interface Point {
  category?: unknown
  field?: unknown
  value?: unknown
}

function labelStyle(
  view: ChartObj,
  points: Point[],
  box: AuthoringRenderBox,
  members: number
): Pick<ChartReading, 'label' | 'compactValues'> | undefined {
  const { label, basicStyle } = view.customAttr
  const metric = view.yAxis[0]
  const ranking = view.type === 'bar-horizontal'
  if (
    !label ||
    label.show ||
    label.seriesLabelFormatter?.length ||
    (!ranking && view.xAxis[0].deType !== 1) ||
    !metric?.formatterCfg ||
    points.length < 2 ||
    points.length > (ranking ? 16 : 8) ||
    (!ranking && (basicStyle.gradient || basicStyle.alpha !== 100)) ||
    (box.metrics.plotHeight || 0) < 110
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
      return [...text].reduce((size, ch) => size + (/^[0-9.,-]$/.test(ch) ? 0.6 : 1), 0)
    })
  )
  // Expose exact values next to the native bars when there is room.
  // The measured result must also pass the same clipping and collision checks.
  if (ranking) {
    // A compact comparison with a handful of categories can leave a
    // third of its plot for numeric labels. Measure the formatted text,
    // including the unit, and recheck actual collisions after rendering.
    const minWidth =
      values.length <= 5
        ? Math.max(240, (longest + 1) * font * 3)
        : Math.max(300, (longest + 2) * font * 4)
    if (
      !view.xAxisExt?.length &&
      metric.sort === 'desc' &&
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
    rows.length < 2 ||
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
  if (besidePie && fit >= 42 && rows.length <= 4 && columns <= 4) {
    const row = Math.min(56, fit)
    return { row, header: row, font: base, compact: true }
  }
  if (!screen || columns > 5) return
  const available = inner - 56
  const header = Math.min(76, Math.floor(available / (rows.length + 1)))
  const row = Math.min(180, Math.floor((available - header) / rows.length))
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
      if (table) output.push({ id, table })
      else if (
        !screen &&
        result?.data?.tableRow?.length === 1 &&
        !(Number(result.totalItems) > 1) &&
        !view.customAttr?.basicStyle?.showSummary &&
        !view.customAttr?.tableHeader?.headerGroupConfig?.columns?.length &&
        !view.xAxisExt?.length &&
        !view.yAxisExt?.length &&
        view.customAttr?.basicStyle?.tablePageSize > 1
      )
        output.push({ id, oneRow: true })
      continue
    }
    const points: Point[] = samples.get(id)?.result.data?.data
    const style = view?.customAttr?.basicStyle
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
    )
      continue
    const pie = view.type === 'pie' || view.type === 'pie-donut'
    const group = pie ? view.xAxis[0] : view.xAxisExt?.[0]
    const hint: ChartReading = { id }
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
    if (!pie) {
      try {
        Object.assign(hint, labelStyle(view, points, box, members))
      } catch {
        // A custom native formatter can reject an unsupported sample. Keep the original labels.
      }
    }
    if (hint.palette || hint.label) output.push(hint)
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
export function fitOuterPercentages(view: ChartObj, metrics: AuthoringRenderBox['metrics']) {
  const { basicStyle, label } = view.customAttr ?? {}
  const { plotWidth, plotHeight, visibleLabels, brokenLabels, labelCollisions } = metrics
  if (!outerPercentages(view) || !brokenLabels || !visibleLabels || labelCollisions !== 0)
    return false
  label.fullDisplay = true
  if (!basicStyle?.radius || !plotWidth || !plotHeight || visibleLabels > 6) return true
  const size = metrics.labelPx || label.fontSize || 12
  const inset = Math.ceil(size * 3.75) + 20
  const diameter = Math.min(plotWidth, plotHeight)
  const radius = Math.max(52, Math.floor(((plotWidth - 2 * inset) * 100) / diameter))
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

export function applyChartReadings<T extends NativeCanvasSnapshot>(
  page: T,
  hints: ChartReading[] = [],
  boxes: AuthoringRenderBox[] = [],
  grid?: ReviewGrid
) {
  if (!Array.isArray(hints) || hints.length > page.componentData.length) return
  const candidates = boxes.filter(
    ({ id, metrics }) =>
      metrics.brokenLabels || (page.canvasViewInfo[id]?.type === 'pie-donut' && donutFloor(metrics))
  )
  if (!hints.length && !candidates.length) return
  const next = cloneDeep(page)
  let changed = false
  for (const { id, metrics } of candidates) {
    const view = Object.hasOwn(next.canvasViewInfo, id) && next.canvasViewInfo[id]
    if (view && (fitOuterPercentages(view, metrics) || fitWideDonut(view, metrics))) changed = true
  }
  if (!changed && !hints.length) return
  for (const hint of hints) {
    if (!hint || typeof hint.id !== 'string') return
    const { id, palette, label, compactValues } = hint
    if (!Object.hasOwn(next.canvasViewInfo, id)) return
    const view = next.canvasViewInfo[id]
    if (hint.oneRow && flatTable(view)) {
      if (grid && fitTableBand(next, id, grid)) changed = true
      continue
    }
    if (hint.table && flatTable(view)) {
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
    if (!view?.customAttr || view.yAxis?.length !== 1) return
    const { basicStyle: basic, label: style } = view.customAttr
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
    if (!label || !style || style.show) continue
    const axis = view.yAxis[0]
    const line = label === 'extrema' && view.type === 'line'
    const horizontal =
      label === 'rank' && view.type === 'bar-horizontal' && style.position === 'right'
    if (line || horizontal) {
      // Native line and horizontal bar renderers read the field's series
      // formatter. labelFormatter alone would print unscaled source values.
      style.show = true
      if (horizontal) style.outsideGap = 8
      const formatterCfg = cloneDeep(axis.formatterCfg)
      if (horizontal && compactValues && formatterCfg?.type === 'value' && formatterCfg.unit === 1)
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
  return changed || hints.some(hint => !hint.oneRow && !hint.table) ? next : undefined
}

export function readableAfter(
  before: AuthoringRenderBox[],
  after: AuthoringRenderBox[],
  views: NativeCanvasSnapshot['canvasViewInfo']
) {
  if (before.length !== after.length) return false
  const check = new Map(after.map(box => [box.id, box.metrics]))
  const defects = [
    'empty',
    'clipped',
    'titleOverflow',
    'brokenLabels',
    'rankSkipped',
    'labelCollisions',
    'tickCollisions'
  ] as const
  return before.every(({ id, metrics }) => {
    const next = check.get(id)
    if (!next || !defects.every(key => (next[key] ?? 0) <= (metrics[key] ?? 0))) return false
    // Other charts can intentionally have multi-line labels. This stricter
    // condition applies only to the percentage labels targeted above.
    const view = views[id]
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
