import {
  analysisBands,
  balancedRows,
  dashboardQueryLines,
  distribute,
  metrics,
  queryHeight,
  table,
  type CreationBands,
  type Position,
  type Tile
} from './creationGeometry'

const trend = (tile: Tile) => tile.type === 'line' || tile.type === 'dual'

// Use the actual editor viewport. A wide display can compare more than two short
// charts, while a narrow one can scroll rather than sacrificing readable plots.
function analysisRows(group: Tile[][], width: number) {
  const items = group.flat()
  const capacity = Math.max(1, Math.min(4, Math.floor(width / 320)))
  const primary = items.find(tile => tile.focus) ?? items.find(trend)
  if (
    primary &&
    items.length >= 3 &&
    (trend(primary) || items.length > capacity) &&
    (items.length <= capacity + 1 || items.length % capacity === 1)
  ) {
    const rest = items.filter(item => item !== primary)
    const rows = balancedRows(rest, capacity)
    // Preserve an explicitly sequenced focal row at the end of an analysis group.
    return group.at(-1)?.length === 1 && group.at(-1)?.[0] === primary
      ? [...rows, [primary]]
      : [[primary], ...rows]
  }
  if (items.length === 3 && capacity === 2) {
    const lead = primary ?? items[0]
    return [[lead], items.filter(item => item !== lead)]
  }
  return balancedRows(items, capacity)
}

function prepareRows(rows: Tile[][], columns: number, columnWidth: number) {
  const width = columns * columnWidth
  const min = (tile: Tile) =>
    Math.min(columns, Math.ceil((tile.type === 'indicator' ? 168 : 260) / columnWidth))
  const sections = analysisBands(rows, group => analysisRows(group, width))
  const fit: Tile[][] = []
  for (const row of sections) {
    if (row.some(tile => tile.fixedRow || tile.type === 'query')) {
      fit.push(row)
      continue
    }
    if (metrics(row)) {
      fit.push(...balancedRows(row, Math.max(1, Math.floor(columns / min(row[0])))))
      continue
    }
    let part: Tile[] = []
    let used = 0
    for (const tile of row) {
      if (part.length && (table(tile) || used + min(tile) > columns)) {
        fit.push(part)
        part = []
        used = 0
      }
      if (table(tile)) fit.push([tile])
      else {
        part.push(tile)
        used += min(tile)
      }
    }
    if (part.length) fit.push(part)
  }
  return fit
}

export function dashboardCreationLayout(
  bands: CreationBands,
  columns: number,
  cell: { width: number; height: number }
) {
  if (![cell.width, cell.height].every(n => Number.isFinite(n) && n > 0) || bands.floating.size)
    return
  const width = columns * cell.width
  const rows = prepareRows(bands.rows, columns, cell.width)
  const unit = (pixels: number) => Math.max(1, Math.ceil(pixels / cell.height))
  const blocks = rows.map(row => {
    const controls = row[0].type === 'query'
    const cards = metrics(row)
    const detail = row.some(table)
    const focus = row.some(tile => tile.focus || trend(tile)) && row.length === 1
    const contentHeight = cards ? 96 : detail ? 248 : 224
    const minHeight = controls ? queryHeight(width, bands.queries, true) : contentHeight
    const weight = controls || cards ? 0 : focus ? 1.14 : 1
    const peers = cards || row.every(item => item.type === row[0].type && !item.focus)
    const minWidths = row.map(tile =>
      Math.min(columns, Math.ceil((tile.type === 'indicator' ? 168 : 260) / cell.width))
    )
    const weights = row.map(tile => (peers ? 1 : tile.weight))
    const widths = distribute(columns, minWidths, weights)
    // Keep enough of the grid for a full-width viewer, even when the editor
    // is very tall. Controls and KPI text zoom independently of the grid.
    const rowsAt72 = controls ? 1 + 2 * dashboardQueryLines(bands.queries) : cards ? 4 : 0
    const min = Math.max(unit(minHeight), Math.ceil((columns * rowsAt72) / 72))
    return { row, min, weight, widths }
  })
  const minimum = blocks.reduce((sum, block) => sum + block.min, 0)
  const heights = distribute(
    Math.max(minimum, Math.floor(columns / 2)),
    blocks.map(block => block.min),
    blocks.map(block => block.weight)
  )
  if (!heights) return
  const positions: Position[] = []
  let y = 1
  for (const [index, { row, widths }] of blocks.entries()) {
    if (!widths) return
    let x = 1
    const sizeY = heights[index]
    for (const [i, tile] of row.entries()) {
      const sizeX = widths[i]
      positions.push({
        key: tile.key,
        x,
        y,
        sizeX,
        sizeY,
        left: (x - 1) * cell.width,
        top: (y - 1) * cell.height,
        width: sizeX * cell.width,
        height: sizeY * cell.height
      })
      x += sizeX
    }
    y += sizeY
  }
  return positions
}
