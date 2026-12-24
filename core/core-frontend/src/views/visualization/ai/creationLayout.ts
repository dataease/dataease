import type { AuthoringCanvasType, AuthoringPlan } from '@/api/visualization/authoringTypes'

interface Tile {
  key: string
  type: string
  weight: number
  focus?: boolean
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
  const floating = new Map<string, { key: string; corner: string }>()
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
    tiles.push({ key: chart.key, type: chart.type, weight: slot.weight, focus: slot.focus })
    rows.set(slot.row, tiles)
  }
  const sections = [...rows.entries()]
    .sort(([a], [b]) => a - b)
    .map(([, tiles]) => {
      const query = tiles[0].type === 'query'
      const indicators = tiles.every(tile => tile.type === 'indicator')
      const minHeight = query
        ? 100 * Math.ceil(plan.queries.length / 4)
        : indicators
        ? 145
        : tiles.some(t => floating.has(t.key))
        ? 360
        : 260
      const widths = rowWidths(
        Math.floor(width / unitX) - gap * (tiles.length + 1),
        tiles.map(tile => Math.ceil((tile.type === 'indicator' ? 240 : 400) / unitX)),
        tiles.map(tile => tile.weight)
      )
      const stretch =
        query || indicators
          ? 0
          : tiles.some(tile => tile.focus)
          ? 2
          : tiles.length === 1 && ['line', 'table', 'detail', 'dual'].includes(tiles[0].type)
          ? 1.25
          : 1
      return { tiles, min: Math.ceil(minHeight / unitY), widths, stretch }
    })
  const required = sections.reduce((sum, row) => sum + row.min, gap * (sections.length + 1))
  const available = Math.floor(height / unitY)
  if (!grid && required > available) return
  // A metrics-only page still needs a readable composition instead of leaving most of a screen blank.
  const metricsOnly = !sections.some(row => row.stretch)
  if (metricsOnly) {
    for (const row of sections) {
      if (row.tiles[0].type !== 'query') row.stretch = 1
    }
  }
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
    const rowHeight =
      grid && metricsOnly
        ? Math.min(min + edge - extraUsed, Math.max(min, 8))
        : min + edge - extraUsed
    extraUsed = edge
    // Pixel-sized equal peers use identical widths. Distribute integer remainders between them.
    const equal =
      !grid &&
      tiles.length > 1 &&
      tiles.every(tile => tile.weight === tiles[0].weight) &&
      Math.max(...widths) - Math.min(...widths) <= 1
    const common = Math.min(...widths)
    let left = gap
    tiles.forEach((tile, i) => {
      if (equal) left = gap + Math.round(((width - 2 * gap - common) * i) / (tiles.length - 1))
      positions.push({
        key: tile.key,
        left: left * unitX,
        top: top * unitY,
        width: (equal ? common : widths[i]) * unitX,
        height: rowHeight * unitY,
        ...(grid && { x: left + 1, y: top + 1, sizeX: widths[i], sizeY: rowHeight })
      })
      left += widths[i] + gap
    })
    top += rowHeight + gap
  }
  // Native painting follows array order. A foreground card must come after its approved host.
  for (const [host, { key, corner }] of floating) {
    const base = positions.find(position => position.key === host)
    if (!base) return
    const width = Math.max(240, Math.min(380, Math.round(base.width * 0.25)))
    const height = 88
    if (width + 24 > base.width || base.height < 360) return
    positions.push({
      key,
      width,
      height,
      left: base.left + (corner.endsWith('Right') ? base.width - width - 12 : 12),
      top: base.top + (corner.startsWith('bottom') ? base.height - height - 6 : 6)
    })
  }
  return positions
}
