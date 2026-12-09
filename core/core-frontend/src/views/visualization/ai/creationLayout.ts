import type { AuthoringCanvasType, AuthoringPlan } from '@/api/visualization/authoringTypes'

interface Tile {
  key: string
  type: string
  weight: number
}

interface Position {
  key: string
  left: number
  top: number
  width: number
  height: number
  x?: number
  y?: number
  sizeX?: number
  sizeY?: number
}

// Keep each chart readable and allocate the remaining space in the model's width proportions.
function rowWidths(total: number, minimums: number[], weights: number[]) {
  if (minimums.reduce((sum, n) => sum + n, 0) > total) return
  let free = total
  let weight = weights.reduce((sum, n) => sum + n, 0)
  const widths = new Array<number>(weights.length).fill(0)
  for (const i of weights
    .map((_, i) => i)
    .sort((a, b) => minimums[b] / weights[b] - minimums[a] / weights[a])) {
    if (minimums[i] * weight <= free * weights[i]) break
    widths[i] = minimums[i]
    free -= widths[i]
    weight -= weights[i]
  }
  let usedWeight = 0
  let usedWidth = 0
  return widths.map((fixed, i) => {
    if (fixed) return fixed
    usedWeight += weights[i]
    const edge = Math.round((free * usedWeight) / weight)
    const width = edge - usedWidth
    usedWidth = edge
    return width
  })
}

// Coordinates are resolved once in native units. Preview and submission use the same positions.
export function creationLayout(
  plan: AuthoringPlan,
  target: AuthoringCanvasType,
  width: number,
  height: number,
  columns: number
) {
  const grid = target === 'dashboard'
  const unitX = grid ? width / columns : 1
  const unitY = grid ? height / (columns / 2) : 1
  const gap = grid ? 0 : 16
  const rows = new Map<number, Tile[]>()
  const queryRow = plan.queries.find(query => query.row != null)?.row ?? 0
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
      slot.weight < 1
    )
      return
    const tiles = rows.get(slot.row) || []
    tiles.push({ key: chart.key, type: chart.type, weight: slot.weight })
    rows.set(slot.row, tiles)
  }
  const sections = [...rows.entries()]
    .sort(([a], [b]) => a - b)
    .map(([, tiles]) => {
      const query = tiles[0].type === 'query'
      const indicators = tiles.every(tile => tile.type === 'indicator')
      const minHeight = query ? 100 * Math.ceil(plan.queries.length / 4) : indicators ? 145 : 260
      const widths = rowWidths(
        Math.floor(width / unitX) - gap * (tiles.length + 1),
        tiles.map(tile => Math.ceil((tile.type === 'indicator' ? 240 : 400) / unitX)),
        tiles.map(tile => tile.weight)
      )
      const stretch =
        query || indicators
          ? 0
          : tiles.length === 1 && ['line', 'table', 'dual'].includes(tiles[0].type)
          ? 1.25
          : 1
      return { tiles, min: Math.ceil(minHeight / unitY), widths, stretch }
    })
  const required = sections.reduce((sum, row) => sum + row.min, gap * (sections.length + 1))
  const available = Math.floor(height / unitY)
  if (!grid && required > available) return
  const extra = Math.max(0, available - required)
  const stretchTotal = sections.reduce((sum, row) => sum + row.stretch, 0)
  let stretchUsed = 0
  let extraUsed = 0
  let top = gap
  const positions: Position[] = []
  for (const { tiles, min, widths, stretch } of sections) {
    if (!widths) return
    stretchUsed += stretch
    const edge = stretchTotal ? Math.round((extra * stretchUsed) / stretchTotal) : 0
    const rowHeight = min + edge - extraUsed
    extraUsed = edge
    let left = gap
    tiles.forEach((tile, i) => {
      positions.push({
        key: tile.key,
        left: left * unitX,
        top: top * unitY,
        width: widths[i] * unitX,
        height: rowHeight * unitY,
        ...(grid && { x: left + 1, y: top + 1, sizeX: widths[i], sizeY: rowHeight })
      })
      left += widths[i] + gap
    })
    top += rowHeight + gap
  }
  return positions
}
