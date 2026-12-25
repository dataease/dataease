import type { AuthoringChart } from '@/api/visualization/authoringTypes'

export type Tile = Pick<AuthoringChart, 'key'> &
  Pick<NonNullable<AuthoringChart['slot']>, 'focus' | 'anchor' | 'weight' | 'fixedRow'> & {
    type: AuthoringChart['type'] | 'query'
  }

export interface Position {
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

export interface CreationBands {
  rows: Tile[][]
  queries: number
  floating: Map<string, { key: string; corner: string }>
}

export const metrics = (row: Tile[]) => row.every(tile => tile.type === 'indicator')
export const table = (tile: Tile) => tile.type === 'table' || tile.type === 'detail'
export const dashboardReading = { titleSize: 14, labelSize: 11 }
export const numberRatio = 0.3

// When the side panel closes, the native dashboard can scale its text up to
// 1.2 times the height ratio of a 1080p design. The row span stays constant.
export function dashboardNumberLimit(sizeY: number, columns: number) {
  const fullHeight = (1080 / 1.2) * (sizeY / (columns / 2))
  return Math.max(16, Math.min(64, Math.round(fullHeight * 0.32)))
}

// Match CreationSurface. Dashboard fields zoom with the 1920px reference
// canvas. Screens reserve the action buttons and a label beside each input.
export const dashboardQueryLines = (count: number) => Math.ceil(count / 4)
export function queryHeight(width: number, count: number, grid: boolean) {
  if (!count) return 0
  if (grid) {
    const first = Math.max(56, Math.round((width * 78) / 1920) + 10)
    return first + (dashboardQueryLines(count) - 1) * 56
  }
  const perLine = Math.floor((width - 224) / 308)
  const lines = perLine < 1 ? count + 1 : Math.ceil(count / perLine)
  return 80 + (lines - 1) * 42
}
export const analysis = (row: Tile[]) =>
  row.every(
    tile => !tile.fixedRow && tile.type !== 'query' && tile.type !== 'indicator' && !table(tile)
  )

// Partition only consecutive, freely movable analysis rows. An authored row, KPI,
// filter or full-width table forms a boundary, even when two neighbours would fit.
export function analysisBands(rows: Tile[][], arrange: (group: Tile[][]) => Tile[][]) {
  const result: Tile[][] = []
  for (let i = 0; i < rows.length; ) {
    if (!analysis(rows[i])) {
      result.push(rows[i++])
      continue
    }
    const start = i++
    while (i < rows.length && analysis(rows[i])) i++
    result.push(...arrange(rows.slice(start, i)))
  }
  return result
}

export function balancedRows(items: Tile[], capacity: number) {
  const result: Tile[][] = []
  let start = 0
  for (let count = Math.ceil(items.length / capacity); count > 0; count--) {
    const end = start + Math.ceil((items.length - start) / count)
    result.push(items.slice(start, end))
    start = end
  }
  return result
}

// Constrain the largest minimum-to-weight ratios first. Rounding cumulative
// edges leaves neither a hole in the last column nor a fractional grid cell.
export function distribute(total: number, minimums: number[], weights: number[]) {
  if (minimums.reduce((sum, n) => sum + n, 0) > total) return
  let free = total
  let weight = weights.reduce((sum, n) => sum + n, 0)
  const widths = minimums.map((min, i) => {
    if (weights[i]) return 0
    free -= min
    return min
  })
  for (const i of weights
    .map((_, i) => i)
    .filter(i => weights[i] > 0)
    .sort((a, b) => minimums[b] / weights[b] - minimums[a] / weights[a])) {
    if (minimums[i] * weight <= free * weights[i]) break
    widths[i] = minimums[i]
    free -= widths[i]
    weight -= weights[i]
  }
  let usedWeight = 0
  let usedWidth = 0
  return widths.map((fixed, i) => {
    if (fixed || !weights[i]) return fixed
    usedWeight += weights[i]
    const edge = Math.round((free * usedWeight) / weight)
    const width = edge - usedWidth
    usedWidth = edge
    return width
  })
}
