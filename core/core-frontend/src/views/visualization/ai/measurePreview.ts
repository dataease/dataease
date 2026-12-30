import type { Chart as G2Chart } from '@antv/g2'
import type { AuthoringRenderBox } from '@/api/visualization/authoringTypes'
import { measuredContrast } from './renderContrast'
import type { NativePreviewScene } from './nativePreviewScene'
import { measureReading } from './reportMeasurements'
import { measureAesthetics } from './renderAesthetics'

type Metrics = AuthoringRenderBox['metrics']
type Bounds = { left: number; top: number; right: number; bottom: number }

function collisions(boxes: Bounds[]) {
  let count = 0
  for (const [index, a] of boxes.entries()) {
    for (let j = 0; j < index; j++) {
      const b = boxes[j]
      if (
        Math.min(a.right, b.right) - Math.max(a.left, b.left) > 1 &&
        Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top) > 1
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
function plotMeasurements(chart: G2Chart, ranking: boolean): Metrics {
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
  function measure(group: string) {
    const bounds: Bounds[] = []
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
      bounds.push({ left: min[0], top: min[1], right: max[0], bottom: max[1] })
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
  // A horizontal ranking with a hidden numeric axis has one category for
  // every visible value. Missing alternating ticks are not a collision.
  if (ranking && metrics.visibleLabels && ticks.length < metrics.visibleLabels)
    metrics.rankSkipped = 1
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

function measureContents(el: HTMLElement, chart?: G2Chart, ranking = false) {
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
    metrics.numberWidth = Math.round(rect.width)
    metrics.numberHeight = Math.round(rect.height)
    metrics.numberOverflow = Math.max(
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
      Object.assign(metrics, plotMeasurements(chart, ranking))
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
  canvas?: NativePreviewScene['canvas']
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
    const ranking =
      view?.type === 'bar-horizontal' &&
      !view.customStyle?.xAxis?.show &&
      !!view.customStyle?.yAxis?.axisLabel?.show &&
      !!view.customAttr?.basicStyle?.rankBands
    return {
      id,
      x: Math.round(rect.left - origin.left),
      y: Math.round(rect.top - origin.top),
      width: Math.round(rect.width),
      height: Math.round(rect.height),
      metrics: measureContents(item as HTMLElement, charts.get(item), ranking)
    }
  })
  measureReading(root, boxes, canvas)
  if (canvas) await measureAesthetics(root, canvas, boxes)
  return boxes
}
