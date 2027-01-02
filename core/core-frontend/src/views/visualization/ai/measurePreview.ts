import type { DisplayObject } from '@antv/g'
import type { Chart as G2Chart } from '@antv/g2'
import type { AuthoringRenderBox } from '@/api/visualization/authoringTypes'
import { measuredContrast } from './renderContrast'
import type { NativePreviewScene } from './nativePreviewScene'
import { measureReading } from './reportMeasurements'
import { measureAesthetics } from './renderAesthetics'

type Metrics = AuthoringRenderBox['metrics']
type Bounds = { left: number; top: number; right: number; bottom: number }

type Point = [number, number]
type TextBounds = Bounds & { corners?: Point[] }

// A sloping date can share the bottom-left corner's bounding box with
// the first numeric tick without touching it. Test the actual rectangles
// along their edge normals, only for pairs that overlap on both axes.
function separated(a: TextBounds, b: TextBounds) {
  if (!a.corners && !b.corners) return false
  const corners = (r: TextBounds): Point[] =>
    r.corners ?? [
      [r.left, r.top],
      [r.right, r.top],
      [r.right, r.bottom],
      [r.left, r.bottom]
    ]
  const one = corners(a)
  const two = corners(b)
  for (const { corners: rotated } of [a, b]) {
    if (!rotated) continue
    for (let i = 0; i < 2; i++) {
      const x = rotated[i][1] - rotated[i + 1][1]
      const y = rotated[i + 1][0] - rotated[i][0]
      const length = Math.hypot(x, y)
      if (!length) continue
      const project = ([u, v]: Point) => (u * x + v * y) / length
      const p = one.map(project)
      const q = two.map(project)
      if (Math.min(Math.max(...p), Math.max(...q)) - Math.max(Math.min(...p), Math.min(...q)) <= 1)
        return true
    }
  }
  return false
}

function collisions(boxes: TextBounds[]) {
  let count = 0
  for (const [index, a] of boxes.entries()) {
    for (let j = 0; j < index; j++) {
      const b = boxes[j]
      if (
        Math.min(a.right, b.right) - Math.max(a.left, b.left) > 1 &&
        Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top) > 1 &&
        !separated(a, b)
      )
        count++
    }
  }
  return count
}

// Compare the native marker disk to the nearest visible axis label. Measuring
// only tick-vs-tick collisions misses a marker sitting on the lowest date.
// Exclude line leading so a padded text box is not counted as visible ink.
function pointOverlap(mark: Bounds, ticks: Bounds[]) {
  const x = (mark.left + mark.right) / 2
  const y = (mark.top + mark.bottom) / 2
  const radius = Math.min(mark.right - x, mark.bottom - y)
  let overlap = 0
  for (const t of ticks) {
    const dx = Math.max(0, t.left - x, x - t.right)
    const dy = Math.max(0, t.top - y, y - t.bottom)
    overlap = Math.max(overlap, radius - Math.hypot(dx, dy))
  }
  return Math.round(overlap)
}

// Canvas text has no DOM nodes. Read G2's final display list, without serializing any
// label, category, query result or screenshot. Unsupported renderers leave metrics absent.
function plotMeasurements(chart: G2Chart, ranking: boolean | number, columns?: number): Metrics {
  const doc = chart.getContext().canvas?.document
  if (!doc) return {}
  const metrics: Metrics = {}
  const plot = doc.getElementsByClassName('plot')[0]?.getBounds()
  if (plot) {
    metrics.plotWidth = Math.round(plot.max[0] - plot.min[0])
    metrics.plotHeight = Math.round(plot.max[1] - plot.min[1])
  }
  const legend = doc.getElementsByClassName('legend-category')[0]?.getBounds()
  if (legend) {
    metrics.legendWidth = Math.round(legend.max[0] - legend.min[0])
    metrics.legendHeight = Math.round(legend.max[1] - legend.min[1])
  }
  const sizes: number[] = []
  const ticks: Bounds[] = []
  const columnLabels: Bounds[] = []
  function measure(group: string) {
    const bounds: TextBounds[] = []
    let broken = 0
    const nodes = doc!.getElementsByClassName(group)
    // Never treat a partial sample of a dense graph as evidence that the labels fit.
    if (nodes.length > 256) return
    for (const node of nodes) {
      const text = node.nodeName === 'text' ? node : node.querySelector('text')
      if (
        !text ||
        text.style.visibility === 'hidden' ||
        node.style.visibility === 'hidden' ||
        Number(node.style.opacity) === 0 ||
        Number(text.style.opacity) === 0
      )
        continue
      const { min, max } = text.getBounds()
      if (!(max[0] > min[0] && max[1] > min[1])) continue
      const size = Math.round(Number(text.style.fontSize))
      if (size > 0) sizes.push(size)
      if (group === 'axis-label-item' && size > 0) {
        const leading = Math.max(0, Math.min(size / 4, (max[1] - min[1] - size) / 2))
        ticks.push({ left: min[0], top: min[1] + leading, right: max[0], bottom: max[1] - leading })
      }
      if (group === 'label') {
        const displayed = String(text.style.text ?? '')
        if (displayed.includes('\n') || displayed.endsWith('...') || displayed.endsWith('…'))
          broken++
      }
      const box: TextBounds = { left: min[0], top: min[1], right: max[0], bottom: max[1] }
      if (group === 'axis-label-item') {
        if (columns) columnLabels.push(box)
        const m = (text as DisplayObject).getWorldTransform?.()
        if (m && (Math.abs(m[1]) > 0.001 || Math.abs(m[4]) > 0.001)) {
          const local = text.getGeometryBounds()
          const point = (x: number, y: number): Point => [
            x * m[0] + y * m[4] + m[12],
            x * m[1] + y * m[5] + m[13]
          ]
          box.corners = [
            point(local.min[0], local.min[1]),
            point(local.min[0], local.max[1]),
            point(local.max[0], local.max[1]),
            point(local.max[0], local.min[1])
          ]
        }
      }
      bounds.push(box)
    }
    if (group === 'label' && bounds.length) {
      // Count only. A wrapped number can be unreadable even without a collision.
      metrics.visibleLabels = bounds.length
      metrics.brokenLabels = broken
    }
    if (bounds.length) return collisions(bounds)
  }
  metrics.tickCollisions = measure('axis-label-item')
  if (ticks.length) {
    const marks = doc.getElementsByClassName('element')
    if (marks.length <= 256) {
      for (const mark of marks) {
        if (
          mark.nodeName !== 'circle' ||
          mark.style.visibility === 'hidden' ||
          Number(mark.style.opacity) === 0
        )
          continue
        const { min, max } = mark.getBounds()
        if (!(max[0] > min[0] && max[1] > min[1])) continue
        const disk = { left: min[0], top: min[1], right: max[0], bottom: max[1] }
        metrics.pointOverlap = Math.max(metrics.pointOverlap ?? 0, pointOverlap(disk, ticks))
      }
    }
  }
  metrics.labelCollisions = measure('label')
  // A native ranking may have both axes. Count category ticks only.
  // The value ticks below the plot can otherwise mask missing categories.
  if (typeof ranking === 'number' && ranking > 0 && ranking <= 128 && plot && ticks.length) {
    let scaleTicks = 0
    const visible = ticks.filter(t => {
      const y = (t.top + t.bottom) / 2
      // G2 can leave the text in its display list after the first letters
      // have been cropped, or let an ellipsis extend over the bars.
      if (y < plot.min[1] || y > plot.max[1]) {
        scaleTicks++
        return false
      }
      return t.left >= -2 && (t.right <= plot.min[0] + 2 || t.left >= plot.max[0] - 2)
    })
    if (visible.length < ranking) metrics.rankSkipped = 1
    // A single tick, usually the origin, does not provide a scale for the bars.
    // An intentionally hidden axis has no ticks and is left alone.
    if (ranking > 1 && ranking <= 10 && scaleTicks === 1 && !metrics.visibleLabels)
      metrics.rankUnscaled = 1
  } else if (ranking === true && metrics.visibleLabels && ticks.length < metrics.visibleLabels)
    metrics.rankSkipped = 1
  // G2 may hide some horizontal labels without reporting a collision.
  // Count the ticks across the plot only, never the numeric Y axis.
  if (columns && plot && ticks.length) {
    // Rotated ticks can be present in the display list but extend outside
    // the native chart. Count the visible ink in the chart's own CSS pixels.
    const bounds = chart.getContext().canvas?.getConfig?.()
    const width = Number(bounds?.width)
    const height = Number(bounds?.height)
    const visible = columnLabels.filter(t => {
      if (
        (width > 0 && (t.left < -3 || t.right > width + 3)) ||
        (height > 0 && (t.top < -3 || t.bottom > height + 3))
      )
        return false
      const x = (t.left + t.right) / 2
      return (
        x >= plot.min[0] &&
        x <= plot.max[0] &&
        (t.bottom <= plot.min[1] + 1 || t.top >= plot.max[1] - 1)
      )
    }).length
    if (visible < columns) metrics.missingCategories = columns - visible
  }
  measure('legend-category-item-label')
  if (sizes.length) metrics.labelPx = Math.min(...sizes)
  return metrics
}

function overflow(box: Bounds, frame: Bounds) {
  return Math.max(
    0,
    Math.round(
      Math.max(
        frame.left - box.left,
        box.right - frame.right,
        frame.top - box.top,
        box.bottom - frame.bottom
      )
    )
  )
}

function measureContents(
  el: HTMLElement,
  chart?: G2Chart,
  ranking: boolean | number = false,
  columns?: number
) {
  const metrics: Metrics = {}
  const frame = el.getBoundingClientRect()
  const title = el.querySelector<HTMLElement>('.title-content p.ellipsis')
  if (title?.clientWidth) {
    metrics.titleContrast = measuredContrast(title, el)
    metrics.titlePx = Math.round(parseFloat(getComputedStyle(title).fontSize))
    metrics.titleOverflow = Math.max(
      0,
      title.scrollWidth - title.clientWidth,
      overflow(title.getBoundingClientRect(), frame)
    )
  }
  const value = el.querySelector<HTMLElement>('.indicator-value')
  const line = value?.closest<HTMLElement>('.indicator-value-line')
  if (value && line?.offsetWidth) {
    metrics.numberContrast = measuredContrast(value, el)
    const range = document.createRange()
    range.selectNodeContents(line)
    const rect = range.getBoundingClientRect()
    const available =
      line.closest('.canvas-content,.canvas-area,.chart-area')?.getBoundingClientRect() || frame
    metrics.numberPx = Math.round(parseFloat(getComputedStyle(value).fontSize))
    // A CJK suffix can wrap inside a single span. The range then fits the
    // card even though the last character is on the next line. Count only
    // text fragments, not the enclosing span boxes also returned for a line.
    const fragments = Array.from(line.children).flatMap(span => {
      range.selectNodeContents(span)
      return Array.from(range.getClientRects()).filter(r => r.width && r.height)
    })
    const wrapped = fragments.some((r, i) =>
      fragments
        .slice(0, i)
        .some(
          other =>
            Math.min(r.bottom, other.bottom) - Math.max(r.top, other.top) <
            Math.min(r.height, other.height) * 0.32
        )
    )
    const required = wrapped ? fragments.reduce((sum, r) => sum + r.width, 0) : rect.width
    metrics.numberWidth = Math.round(required)
    metrics.numberHeight = Math.round(rect.height)
    metrics.numberOverflow = Math.max(
      wrapped
        ? Math.max(
            1,
            Math.ceil(required - Math.min(available.width, line.getBoundingClientRect().width))
          )
        : 0,
      overflow(rect, available),
      overflow(rect, frame),
      line.scrollWidth - line.clientWidth
    )
  }
  const query = el.querySelector('.v-query-container')
  if (query) {
    const controls = Array.from(query.querySelectorAll('.query-field,.query-button button'), c =>
      c.getBoundingClientRect()
    ).filter(b => b.height)
    // Align buttons only on a single native row. A wrapped group deliberately
    // positions the submit action after the final field.
    const fields = query.querySelectorAll('.horizontal .query-field')
    const first = fields[0]?.getBoundingClientRect()
    const button = query.querySelector('.query-button button')?.getBoundingClientRect()
    if (
      first?.height &&
      button?.height &&
      Array.from(fields).every(
        field =>
          Math.abs(field.getBoundingClientRect().top - first.top) < 2 &&
          field.getBoundingClientRect().right < button.left
      )
    ) {
      metrics.controlOffset = Math.round(Math.abs(button.top - first.top))
    }
    if (controls.length) {
      metrics.controlHeight = Math.round(Math.min(...controls.map(b => b.height)))
      metrics.controlOverflow = Math.max(
        ...controls.map(b => overflow(b, query.getBoundingClientRect()))
      )
    }
  }
  const area = el.querySelector<HTMLElement>('.chart-area')
  if (area)
    metrics.clipped = Math.max(
      0,
      area.scrollWidth - area.clientWidth,
      area.scrollHeight - area.clientHeight
    )
  if (chart) {
    try {
      Object.assign(metrics, plotMeasurements(chart, ranking, columns))
    } catch {
      // Nonstandard plugins and unmounted plots may not expose a display list.
    }
  }
  for (const [key, value] of Object.entries(metrics)) {
    if (!Number.isSafeInteger(value) || value < 0 || value > 1_000_000)
      delete metrics[key as keyof Metrics]
  }
  return metrics
}

export async function measurePreview(
  root: HTMLElement,
  charts: WeakMap<Element, G2Chart>,
  canvas?: NativePreviewScene['canvas'],
  rowCount?: (id: string) => number | undefined
) {
  // Wait for the native layout and webfonts, but don't block creation in a background tab.
  await Promise.race([
    document.fonts.ready.then(
      () =>
        new Promise<void>(resolve =>
          requestAnimationFrame(() => requestAnimationFrame(() => resolve()))
        )
    ),
    new Promise<void>(resolve => window.setTimeout(resolve, 350))
  ])
  if (!root.isConnected) return []
  const origin = root.getBoundingClientRect()
  const boxes = Array.from(root.children, (item): AuthoringRenderBox => {
    const rect = item.getBoundingClientRect()
    const id = item.getAttribute('data-component-id') || ''
    const view = canvas?.canvasViewInfo[id]
    const categories = view?.type === 'bar-horizontal' && !!view.customStyle?.yAxis?.axisLabel?.show
    const bands =
      categories && !view.customStyle?.xAxis?.show && !!view.customAttr?.basicStyle?.rankBands
    const ranking =
      categories &&
      view.customStyle?.yAxis?.show &&
      view.xAxis?.length === 1 &&
      view.yAxis?.length === 1 &&
      !view.xAxisExt?.length &&
      !view.extStack?.length &&
      !view.customAttr?.basicStyle?.calcTopN &&
      !!view.yAxis[0]?.sort
    const expectedRows = ranking && rowCount?.(id)
    // Continuous dates, a configured top-N, and long category series
    // deliberately thin their ticks. Treat only short discrete axes as lists.
    const columns =
      view &&
      ['bar', 'bar-group', 'chart-mix-group'].includes(view.type) &&
      view.xAxis?.length === 1 &&
      view.xAxis[0]?.deType === 0 &&
      !view.customAttr?.basicStyle?.calcTopN &&
      view.customStyle?.xAxis?.show &&
      view.customStyle.xAxis.axisLabel?.show
        ? rowCount?.(id)
        : undefined
    return {
      id,
      x: Math.round(rect.left - origin.left),
      y: Math.round(rect.top - origin.top),
      width: Math.round(rect.width),
      height: Math.round(rect.height),
      metrics: measureContents(
        item as HTMLElement,
        charts.get(item),
        expectedRows || bands,
        columns && columns >= 2 && columns <= 10 ? columns : undefined
      )
    }
  })
  measureReading(root, boxes, canvas)
  if (canvas) await measureAesthetics(root, canvas, boxes)
  return boxes
}
