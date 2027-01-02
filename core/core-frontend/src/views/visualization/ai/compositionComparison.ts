import type {
  DesignDecision,
  DesignReview,
  AuthoringRenderBox
} from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { PageReview } from './renderReviewRequest'
import { designSpace } from './visualDesign'

type Item = DesignReview['items'][number]
const plot = /^(?:pie|line|area|bar|chart-mix|table)/

function weight(view: ChartObj) {
  if (view.type.startsWith('pie')) return 0.76
  if (view.type.startsWith('table'))
    return Math.min(1.55, 0.6 + 0.16 * (view.xAxis.length + view.yAxis.length))
  if (view.type.startsWith('chart-mix') || view.xAxisExt?.length || view.yAxis.length > 1)
    return 1.38
  if (view.type === 'bar-horizontal') return 1.13
  return 1
}

// Propose a second reading order by rebalancing a complete horizontal band.
// Pinned rows, query controls, overlays and user-edited pages stay untouched.
// All ratios go through the same geometry validator used for model proposals.
export function alternateComposition<T extends NativeCanvasSnapshot>(task: PageReview<T>) {
  if (
    task.reference ||
    task.context.plan ||
    task.previous?.length ||
    task.context.action !== 'create'
  )
    return
  const { base, grid } = task
  const space = designSpace(
    base,
    task.boxes,
    1,
    grid,
    task.fixedFont,
    task.fixedLayoutIds,
    undefined,
    task.anchors
  )
  const { request } = space
  const rows = new Map<string, Item[]>()
  for (const item of request.items) {
    const isPanel = !!item.style.panelRatio
    if (!isPanel && (item.fixed || !plot.test(base.canvasViewInfo[item.id]?.type || ''))) continue
    const key = [isPanel, item.rect[1], item.rect[3]].join('/')
    const row = rows.get(key) || []
    row.push(item)
    rows.set(key, row)
  }
  const edits: DesignDecision['edits'] = []
  const min = grid
    ? Math.max(6, Math.ceil(228 / grid.cell.width))
    : Math.max(230, request.width * 0.133)
  for (const row of rows.values()) {
    if (row.length < 2 || row.length > 4) continue
    row.sort((a, b) => a.rect[0] - b.rect[0])
    // Never move an unrelated item between two members of the row.
    if (
      row
        .slice(1)
        .some(
          (v, i) =>
            Math.abs(v.rect[0] - row[i].rect[0] - row[i].rect[2]) >
            (grid ? 0 : request.width * 0.024)
        )
    )
      continue
    if (row[0].style.panelRatio) {
      // reportDesign moves each illustration or plot together with its frame.
      const main = row.reduce((a, b) => (a.rect[2] > b.rect[2] ? a : b))
      const large = main.rect[2] / request.width > 0.47
      for (const panel of row)
        edits.push({
          id: panel.id,
          style: { panelRatio: panel === main ? (large ? 88 : 117) : 100 }
        })
      continue
    }
    const widths = row.map(item => item.rect[2])
    const weights = row.map(item => weight(base.canvasViewInfo[item.id]))
    const total = widths.reduce((a, b) => a + b)
    if (total < min * row.length) continue
    const target = weights.map(w => w / weights.reduce((a, b) => a + b))
    if (target.every((s, i) => Math.abs(s - widths[i] / total) < 0.047)) {
      // A balanced row of comparable small multiples needs no alternative.
      if (new Set(weights).size === 1) continue
      const primary = weights.indexOf(Math.max(...weights))
      target.forEach((_, i) => (target[i] += i === primary ? 0.075 : -0.075 / (row.length - 1)))
    }
    let delta = 0
    const proposed: DesignDecision['edits'] = []
    for (const [i, item] of row.entries()) {
      const [x, y, w, h] = item.rect
      const width = i === row.length - 1 ? w - delta : Math.round(total * target[i])
      if (width < min || width < w * 0.68 || width > w * 1.45) break
      proposed.push({ id: item.id, rect: [x + delta, y, width, h], style: {} })
      delta += width - w
    }
    if (proposed.length === row.length && proposed.some((edit, i) => edit.rect[2] !== widths[i]))
      edits.push(...proposed)
  }
  if (!edits.length) return
  const result = space.trial(
    { choice: 'current', satisfied: false, focus: 'layout', canvas: {}, edits },
    []
  )
  if ('feedback' in result || !result.layout) return
  return { trial: result, request, targets: new Set(edits.map(e => e.id)) }
}

// Without image support accept a change only for a measured improvement.
// Width preference alone does not establish that a native chart reads better.
export function improvedReadings(before: AuthoringRenderBox[], after: AuthoringRenderBox[]) {
  const next = new Map(after.map(b => [b.id, b.metrics]))
  return before.some(({ id, metrics: a }) => {
    const b = next.get(id)
    if (!b) return false
    return (
      (b.visibleLabels || 0) > (a.visibleLabels || 0) ||
      (
        [
          'labelCollisions',
          'tickCollisions',
          'brokenLabels',
          'clipped',
          'rankSkipped',
          'rankUnscaled',
          'numberOverflow',
          'titleOverflow',
          'reportOverflow',
          'reportCollisions'
        ] as const
      ).some(key => (a[key] || 0) > (b[key] || 0))
    )
  })
}
