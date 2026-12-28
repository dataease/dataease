import {
  analysis,
  analysisBands,
  balancedRows,
  distribute,
  metrics,
  pageHeaderKey,
  queryBand,
  table,
  type CreationBands,
  type Position,
  type Tile
} from './creationGeometry'

const trend = (tile: Tile) => tile.type === 'line' || tile.type === 'dual'

// Use the actual editor viewport. A wide display can compare more than two short
// charts, while a narrow one can scroll rather than sacrificing readable plots.
function analysisRows(group: Tile[][], width: number, composition?: CreationBands['composition']) {
  const items = group.flat()
  const capacity = Math.max(1, Math.min(4, Math.floor(width / 320)))
  if (composition === 'compare') return balancedRows(items, capacity)
  const primary = items.find(tile => tile.focus) ?? items.find(trend)
  if (
    primary &&
    items.length >= 3 &&
    (composition === 'feature' || trend(primary) || items.length > capacity) &&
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

function prepareRows(bands: CreationBands, columns: number, columnWidth: number) {
  const width = columns * columnWidth
  const min = (tile: Tile) =>
    Math.min(columns, Math.ceil((tile.type === 'indicator' ? 168 : 260) / columnWidth))
  // Only explicitly anchored bands use two side-by-side columns. Preserve their
  // boundaries during automatic wrapping. Narrow grids can still stack vertically.
  const groups: Tile[][] = []
  for (const row of bands.rows) {
    const anchored = row.filter(tile => tile.anchor)
    if (!anchored.length) groups.push(row)
    else {
      if (anchored.length !== 1 || row.length < 2 || !analysis(row)) return
      if (2 * Math.ceil(260 / columnWidth) > columns)
        groups.push(...row.map(tile => [{ ...tile, anchor: undefined, fixedRow: true }]))
      else groups.push(row.map(tile => ({ ...tile, fixedRow: true })))
    }
  }
  const sections = analysisBands(groups, group => analysisRows(group, width, bands.composition))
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

function gridColumns(row: Tile[]) {
  const primary = row.find(tile => tile.anchor)
  if (!primary) return row.map(tile => [tile])
  const peers = row.filter(tile => tile !== primary)
  return primary.anchor === 'left' ? [[primary], peers] : [peers, [primary]]
}

export function dashboardCreationLayout(
  bands: CreationBands,
  columns: number,
  cell: { width: number; height: number }
) {
  if (![cell.width, cell.height].every(n => Number.isFinite(n) && n > 0) || bands.floating.size)
    return
  const width = columns * cell.width
  const rows = prepareRows(bands, columns, cell.width)
  if (!rows) return
  const query = queryBand(width, bands.queryWidths, true)
  const unit = (pixels: number) => Math.max(1, Math.ceil(pixels / cell.height))
  const blocks = rows.map(row => {
    const controls = row[0].type === 'query'
    const cards = metrics(row)
    const detail = row.some(table)
    const focus = row.some(tile => tile.focus || trend(tile)) && row.length === 1
    const contentHeight = cards ? 96 : detail ? 248 : 224
    const minHeight = controls ? query.height : contentHeight
    const stacks = gridColumns(row)
    const depth = Math.max(...stacks.map(stack => stack.length))
    const weight = controls || cards ? 0 : focus ? 1.14 : depth
    const peers = cards || row.every(item => item.type === row[0].type && !item.focus)
    // Match CreationLayoutAgent. Automatic bands still wrap to keep 168 px per card.
    const cardMin = cards && row.length <= 3 && row.some(tile => tile.fixedRow) ? 112 : 168
    const minWidths = stacks.map(([first]) =>
      Math.min(columns, Math.ceil((first.type === 'indicator' ? cardMin : 260) / cell.width))
    )
    const compare = bands.composition === 'compare' && !row.some(tile => tile.fixedRow)
    const weights = stacks.map(stack =>
      peers || compare ? 1 : Math.max(...stack.map(tile => tile.weight))
    )
    const widths = distribute(columns, minWidths, weights)
    // Keep enough of the grid for a full-width viewer, even when the editor
    // is very tall. Controls and KPI text zoom independently of the grid.
    const rowsAt72 = controls ? 1 + 2 * query.lines : cards ? 4 : 0
    const min = depth * Math.max(unit(minHeight), Math.ceil((columns * rowsAt72) / 72))
    return { stacks, min, weight, widths }
  })
  const minimum = blocks.reduce((sum, block) => sum + block.min, 0)
  const header = bands.header ? Math.max(Math.ceil(columns / 18), unit(66)) : 0
  const heights = distribute(
    Math.max(minimum, Math.floor(columns / 2) - header),
    blocks.map(block => block.min),
    blocks.map(block => block.weight)
  )
  if (!heights) return
  const positions: Position[] = []
  if (header) {
    positions.push({
      key: pageHeaderKey,
      x: 1,
      y: 1,
      sizeX: columns,
      sizeY: header,
      left: 0,
      top: 0,
      width,
      height: header * cell.height
    })
  }
  let y = 1 + header
  for (const [index, { stacks, widths }] of blocks.entries()) {
    if (!widths) return
    let x = 1
    const height = heights[index]
    for (const [i, stack] of stacks.entries()) {
      const sizeX = widths[i]
      for (const [j, tile] of stack.entries()) {
        // Compute common edges in whole grid units, including odd-height bands.
        const offset = Math.floor((j * height) / stack.length)
        const sizeY = Math.floor(((j + 1) * height) / stack.length) - offset
        positions.push({
          key: tile.key,
          x,
          y: y + offset,
          sizeX,
          sizeY,
          left: (x - 1) * cell.width,
          top: (y + offset - 1) * cell.height,
          width: sizeX * cell.width,
          height: sizeY * cell.height
        })
      }
      x += sizeX
    }
    y += height
  }
  return positions
}
