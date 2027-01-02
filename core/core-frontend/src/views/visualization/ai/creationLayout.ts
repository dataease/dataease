import type { AuthoringCanvasType, AuthoringPlan } from '@/api/visualization/authoringTypes'
import { queryFieldWidth, type CreationBands, type Tile } from './creationGeometry'
import { dashboardCreationLayout } from './dashboardCreationLayout'
import { screenCreationLayout } from './screenCreationLayout'

// Coordinates are resolved once in native units. Preview and submission use the same positions.
export function creationLayout(
  plan: AuthoringPlan,
  target: AuthoringCanvasType,
  width: number,
  height: number,
  columns: number,
  cell?: { width: number; height: number },
  allowCompact = true
) {
  const grid = target === 'dashboard'
  if (!Number.isFinite(width) || !Number.isFinite(height) || width <= 0 || height <= 0) return
  if (grid && (!Number.isInteger(columns) || columns <= 0)) return
  const rows = new Map<number, Tile[]>()
  const floating = new Map<string, { key: string; corner: string }>()
  const queryRow = plan.queries.find(query => query.row != null)?.row ?? 0
  if (plan.queries.some(q => q.row != null && q.row !== queryRow)) return
  if (plan.queries.length)
    rows.set(queryRow, [{ key: '__query_container', type: 'query', weight: 1 }])
  const designed = plan.charts.some(chart => chart.slot)
  let fallbackRow = 0
  let previousGroup = ''
  let inRow = 0
  for (const chart of plan.charts) {
    let slot = chart.slot
    if (!designed) {
      // Older page plans specify a layout and chart order without per-chart slots.
      const group =
        chart.type === 'indicator'
          ? 'metrics'
          : plan.layout === 'trend' && chart.type === 'line'
          ? 'trend'
          : 'analysis'
      const capacity = group === 'metrics' ? 4 : group === 'trend' ? 1 : grid ? 2 : 3
      if (group !== previousGroup || inRow >= capacity) {
        fallbackRow++
        inRow = 0
        previousGroup = group
      }
      inRow++
      slot = { row: fallbackRow, weight: 1 }
    }
    if (
      !slot ||
      !Number.isInteger(slot.row) ||
      slot.row < 1 ||
      (plan.queries.length > 0 && slot.row === queryRow) ||
      !Number.isInteger(slot.weight) ||
      slot.weight < 1 ||
      slot.weight > 12 ||
      slot.row > 64 ||
      (slot.anchor &&
        ((grid && slot.anchor === 'center') ||
          chart.type === 'indicator' ||
          !slot.focus ||
          !['left', 'center', 'right'].includes(slot.anchor)))
    )
      return
    if (slot.overlay) {
      const { host, corner } = slot.overlay
      const parent = plan.charts.find(c => c.key === host)
      if (
        grid ||
        chart.type !== 'indicator' ||
        parent?.slot?.row !== slot.row ||
        parent.type === 'indicator' ||
        parent.slot.overlay ||
        floating.has(host) ||
        !['topLeft', 'topRight', 'bottomLeft', 'bottomRight'].includes(corner)
      )
        return
      floating.set(host, { key: chart.key, corner })
      continue
    }
    const tiles = rows.get(slot.row) || []
    tiles.push({
      key: chart.key,
      type: chart.type,
      limit: chart.limit,
      tableColumns:
        chart.type === 'table' || chart.type === 'detail'
          ? (chart.dimensions?.length ?? 0) + (chart.metrics?.length ?? 0)
          : undefined,
      weight: slot.weight,
      focus: slot.focus,
      anchor: slot.anchor,
      fixedRow: slot.fixedRow
    })
    rows.set(slot.row, tiles)
  }
  const design = plan.design?.version === 1 ? plan.design : undefined
  const bands: CreationBands = {
    header: !!design && design.pattern !== 'plain',
    panorama: design?.effects?.block === 'panorama' && !!design.asset && design.pattern !== 'plain',
    hero: plan.charts.find(c => c.type === 'indicator' && design?.marks?.[c.key] === 'hero')?.key,
    composition: design?.composition,
    rows: [...rows.entries()].sort(([a], [b]) => a - b).map(([, tiles]) => tiles),
    queryWidths: plan.queries.map(q => queryFieldWidth(q.title, q.control === 'date-range')),
    floating
  }
  if (!bands.rows.length) return
  if (grid)
    return dashboardCreationLayout(
      bands,
      columns,
      cell ?? { width: width / columns, height: height / (columns / 2) }
    )
  const canTighten = allowCompact && !plan.fontSize
  const regular = screenCreationLayout(bands, Math.floor(width), Math.floor(height), canTighten)
  if (regular || !canTighten || !plan.queries.length) return regular
  // A pair of date ranges can leave an entire third row for the buttons.
  // Keep two native input widths per range and let the renderer use exactly
  // the dimensions used for the final fit.
  for (const queryInput of [164, 156]) {
    const queryWidths = plan.queries.map(q =>
      queryFieldWidth(q.title, q.control === 'date-range', queryInput)
    )
    const result = screenCreationLayout(
      { ...bands, queryWidths },
      Math.floor(width),
      Math.floor(height),
      canTighten
    )
    if (result) return result.map(p => (p.key === '__query_container' ? { ...p, queryInput } : p))
  }
}
