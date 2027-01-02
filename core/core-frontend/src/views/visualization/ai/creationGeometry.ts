import type { AuthoringChart, PageDesign } from '@/api/visualization/authoringTypes'

// Chart and filter keys must start with an alphanumeric character.
export const pageHeaderKey = '__page_header'
export const reportPictureKey = '__report_art'

export type Tile = Pick<AuthoringChart, 'key'> &
  Pick<NonNullable<AuthoringChart['slot']>, 'focus' | 'anchor' | 'weight' | 'fixedRow'> & {
    type: AuthoringChart['type'] | 'query'
    tableColumns?: number
    limit?: number
  }

export interface Position {
  queryInput?: number
  compact?: boolean
  hero?: boolean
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
  panorama?: boolean
  hero?: string
  header?: boolean
  composition?: PageDesign['composition']
  rows: Tile[][]
  queryWidths: number[]
  floating: Map<string, { key: string; corner: string }>
}

export const metrics = (row: Tile[]) => row.every(tile => tile.type === 'indicator')
export const table = (tile: Tile) => tile.type === 'table' || tile.type === 'detail'

// Keep the title, column names and several rows readable. A fractional
// cell height should not push a nine-row table past the first viewport.
export function tableBandHeight(columns: number, cellHeight: number) {
  return Math.max(240, Math.min(272, Math.floor(columns / 8) * cellHeight))
}
export const dashboardReading = { titleSize: 14, labelSize: 11 }
export const numberRatio = 0.3

// When the side panel closes, the native dashboard can scale its text up to
// 1.2 times the height ratio of a 1080p design. The row span stays constant.
export function dashboardNumberLimit(sizeY: number, columns: number) {
  const fullHeight = (1080 / 1.2) * (sizeY / (columns / 2))
  return Math.max(16, Math.min(64, Math.round(fullHeight * 0.32)))
}

// Mirror CreationSurface and the generated horizontal query style. A date range
// uses two input widths. Native labels are capped at 200px and have two gaps.
export function queryFieldWidth(title: string, range: boolean, input = 200) {
  return Math.min(200, Array.from(title || '').length * 15) + 8 + 16 + input * (range ? 2 : 1)
}

export function queryBand(width: number, fields: number[], grid: boolean) {
  if (!fields.length) return { lines: 0, height: 0 }
  // Dashboard zoom is 1.2 times the 1920px design ratio. Leave room for the
  // frame and padding, then wrap fields and the native action group in order.
  const available = grid ? 1500 : width - 40
  let wrapped = 1
  let used = 0
  for (const span of [...fields, 192]) {
    if (used && used + span > available) {
      wrapped++
      used = 0
    }
    used += span
  }
  const perLine = grid ? 4 : Math.floor((width - 224) / 308)
  const rows = perLine < 1 ? fields.length + 1 : Math.ceil(fields.length / perLine)
  const lines = Math.max(rows, wrapped)
  const first = grid ? Math.max(56, Math.round((width * 78) / 1920) + 10) : 80
  return { lines, height: first + (lines - 1) * (grid ? 56 : 42) }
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
