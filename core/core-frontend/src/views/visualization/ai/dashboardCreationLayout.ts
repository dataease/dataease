import {
  analysis,
  analysisBands,
  balancedRows,
  distribute,
  metrics,
  pageHeaderKey,
  queryBand,
  table,
  tableBandHeight,
  type CreationBands,
  type Position,
  type Tile
} from './creationGeometry'

const trend = (tile: Tile) => tile.type === 'line' || tile.type === 'dual'

// Use the actual editor viewport. A wide display can compare more than two short
// charts, while a narrow one can scroll rather than sacrificing readable plots.
function analysisRows(group: Tile[][], width: number, composition?: CreationBands['composition']) {
  const items = group.flat()
  // Dual axes need room for units on both sides. Keep paired comparisons
  // together and use a separate row for the overall trend.
  const dual = items.filter(tile => tile.type === 'dual')
  // Monthly ticks and outside percentages are measured again after opening
  // the dashboard. Don't compress four such charts into 1/4-width lanes.
  const needsRoom = items.some(tile => trend(tile) || tile.type === 'pie')
  const across = dual.length ? 2 : needsRoom ? 3 : 4
  const capacity = Math.max(1, Math.min(across, Math.floor(width / (dual.length ? 475 : 320))))
  if (dual.length === 2 && items.length === 3 && capacity === 2) {
    const rest = items.filter(tile => tile.type !== 'dual')
    return items[0] === rest[0] ? [rest, dual] : [dual, rest]
  }
  // Keep two deliberate pairs together. Flattening them into one strip
  // can turn the ring and secondary charts into tall, narrow slivers.
  if (items.length === 4 && capacity >= 2) {
    if (group.length === 2 && group.every(row => row.length === 2)) return group
    if (group.length === 1 || dual.length) return balancedRows(items, 2)
  }
  if (items.length === 5 && capacity === 3 && needsRoom) {
    if (group.length === 2 && group.every(row => row.length <= capacity)) return group
    if (trend(items[0]) || items[0].focus) return [items.slice(0, 2), items.slice(2)]
  }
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

// A table can share its row with another table or a plot when both fit.
// Reserve plot labels on both sides and real space for each native column.
function pairedSpan(tile: Tile, columnWidth: number) {
  const pixels = table(tile) ? Math.max(360, (tile.tableColumns || 0) * 116 + 28) : 420
  return Math.ceil(pixels / columnWidth)
}

function fitsTablePair(row: Tile[], columns: number, columnWidth: number) {
  return (
    row.length === 2 &&
    row.some(table) &&
    row.every(tile =>
      table(tile) ? !!tile.tableColumns : tile.type !== 'indicator' && tile.type !== 'query'
    ) &&
    pairedSpan(row[0], columnWidth) + pairedSpan(row[1], columnWidth) <= columns
  )
}

function prepareRows(
  bands: CreationBands,
  columns: number,
  columnWidth: number,
  shareBand: boolean
) {
  const width = columns * columnWidth
  const min = (tile: Tile) =>
    Math.min(columns, Math.ceil((tile.type === 'indicator' ? 168 : 260) / columnWidth))
  // Only explicitly anchored bands use two side-by-side columns. Preserve their
  // boundaries during automatic wrapping. Narrow grids can still stack vertically.
  const groups: Tile[][] = []
  // A promoted KPI sits beside the picture. Rebalance the remaining cards as
  // one strip, including automatic wraps from older plans. Honour pinned rows.
  const first = bands.rows[0]
  const movable = (row: Tile[]) => metrics(row) && !row.some(tile => tile.fixedRow || tile.anchor)
  let offset = 0
  if (bands.panorama && width >= 850 && first && movable(first)) {
    const lead = first.find(tile => tile.key === bands.hero) ?? first.find(tile => tile.focus)
    if (lead) {
      const cards: Tile[] = []
      while (offset < bands.rows.length && movable(bands.rows[offset])) {
        cards.push(...bands.rows[offset++])
      }
      if (cards.length >= 4)
        groups.push(
          [lead],
          cards.filter(tile => tile !== lead)
        )
      else offset = 0
    }
  }
  for (const row of bands.rows.slice(offset)) {
    const anchored = row.filter(tile => tile.anchor)
    if (!anchored.length) groups.push(row)
    else {
      if (anchored.length !== 1 || row.length < 2 || !analysis(row)) return
      if (2 * Math.ceil(260 / columnWidth) > columns)
        groups.push(...row.map(tile => [{ ...tile, anchor: undefined, fixedRow: true }]))
      else groups.push(row.map(tile => ({ ...tile, fixedRow: true })))
    }
  }
  const sections = analysisBands(groups, group => {
    // A panorama or detail table already occupies a full band. On a wide grid
    // share the remaining height so the ring has room for its labels and legend.
    const plots = group.flat()
    if (
      plots.length === 3 &&
      width >= 1020 &&
      (bands.panorama || (shareBand && plots.some(tile => tile.type === 'pie')))
    )
      return [plots]
    return analysisRows(group, width, bands.composition)
  })
  const fit: Tile[][] = []
  const cardsOnly = sections.every(row => metrics(row) || row[0]?.type === 'query')
  for (const row of sections) {
    if (row.some(tile => tile.fixedRow || tile.type === 'query')) {
      fit.push(row)
      continue
    }
    if (metrics(row)) {
      const capacity = Math.max(1, Math.floor(columns / min(row[0])))
      // A single-record overview has no plots to take the rest of the
      // viewport. Use comparable KPI bands without inventing a breakdown.
      const count = cardsOnly && row.length > 3 ? Math.min(3, capacity) : capacity
      fit.push(...balancedRows(row, count))
      continue
    }
    if (fitsTablePair(row, columns, columnWidth)) {
      fit.push(row)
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
  // A model can place a small summary table between two plots. The
  // wrapping pass above separates it first. Rejoin adjacent auto bands
  // when the table and the plot both have enough space for their labels.
  const compact: Tile[][] = []
  for (const row of fit) {
    const prior = compact.at(-1)
    if (prior?.length === 1 && row.length === 1) {
      const pair = [prior[0], row[0]]
      if (
        pair.every(tile => !tile.fixedRow && !tile.anchor) &&
        fitsTablePair(pair, columns, columnWidth)
      ) {
        compact[compact.length - 1] = pair
        continue
      }
    }
    compact.push(row)
  }
  return compact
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
  const pageHeight = Math.floor(columns / 2) * cell.height
  const shareBand = width >= pageHeight && bands.rows.some(row => row.some(table))
  const rows = prepareRows(bands, columns, cell.width, shareBand)
  if (!rows) return
  const query = queryBand(width, bands.queryWidths, true)
  const unit = (pixels: number) => Math.max(1, Math.ceil(pixels / cell.height))
  // A solitary focal number and a wide header can share a grid band.
  // The dashboard never overlays a UserView on the illustration.
  const lead = rows[0]?.[0]
  const alongside =
    bands.panorama &&
    width >= 850 &&
    rows.length > 1 &&
    rows[0]?.length === 1 &&
    lead?.type === 'indicator' &&
    (lead.focus || lead.key === bands.hero)
  const body = alongside ? rows.slice(1) : rows
  // A detail table still needs room for headers and rows. Count it when
  // capping a split banner, even though it cannot join a comparison band.
  const multipleBands = body.filter(row => !metrics(row) && row[0].type !== 'query').length > 1
  const metricBands = body.filter(metrics).length
  const overview = metricBands >= 2 && body.every(row => metrics(row) || row[0].type === 'query')
  const blocks = body.map(row => {
    const controls = row[0].type === 'query'
    const cards = metrics(row)
    const detail = row.some(table)
    const focus = row.some(tile => tile.focus || trend(tile)) && row.length === 1
    const pairedTable =
      row.length === 2 && !row.some(tile => tile.fixedRow) ? row.find(table) : undefined
    const tableHeight = tableBandHeight(columns, cell.height)
    const contentHeight = cards ? (bands.panorama ? 112 : 96) : detail ? tableHeight : 224
    const minHeight = controls ? query.height : contentHeight
    const stacks = gridColumns(row)
    const depth = Math.max(...stacks.map(stack => stack.length))
    // A ring's diameter and a ranking's category count are both limited by
    // row height. Give mixed bands more of the available grid on short screens.
    const pairedRing = row.length === 2 && analysis(row) && row.some(tile => tile.type === 'pie')
    // A compact table beside its summary needs less height than a separate
    // ranking. Give the latter room for all category ticks at smaller widths.
    const summaryWidth =
      pairedTable && row.some(tile => tile.type === 'pie')
        ? Math.min(Math.ceil(columns * 0.44), columns - pairedSpan(pairedTable, cell.width))
        : 0
    const chartWeight = pairedRing ? 1.25 : summaryWidth ? 0.76 : depth
    const weight = controls ? 0 : cards ? (overview ? 1 : 0) : focus ? 1.14 : chartWeight
    const peers = cards || row.every(item => item.type === row[0].type && !item.focus)
    // Match CreationLayoutAgent. Automatic bands still wrap to keep 168 px per card.
    const cardMin = cards && row.length <= 4 && row.some(tile => tile.fixedRow) ? 112 : 168
    // A ring with outside labels needs space on *both* sides. Reserve at
    // least 30% for each chart when three plots share a band with a ring,
    // including after the editor panel closes and native fonts scale up.
    const threeAcross =
      stacks.length === 3 &&
      analysis(row) &&
      (bands.panorama || row.some(tile => tile.type === 'pie'))
    const singleRing = threeAcross && row.filter(tile => tile.type === 'pie').length === 1
    const minWidths = stacks.map(([first]) =>
      Math.max(
        threeAcross ? Math.floor(columns * 0.3) : 0,
        (pairedRing || singleRing) && first.type === 'pie' ? Math.ceil(columns * 0.36) : 0,
        // Weights from previously separate rows aren't comparable. Keep a
        // recast trend wide enough for the date axis even beside a large pie.
        pairedRing && trend(first) ? Math.ceil(columns * 0.55) : 0,
        first.type === 'pie' ? summaryWidth : 0,
        pairedTable ? pairedSpan(first, cell.width) : 0,
        Math.min(columns, Math.ceil((first.type === 'indicator' ? cardMin : 260) / cell.width))
      )
    )
    const compare = bands.composition === 'compare' && !row.some(tile => tile.fixedRow)
    const weights = stacks.map(stack =>
      peers || compare ? 1 : Math.max(...stack.map(tile => tile.weight))
    )
    const widths = distribute(columns, minWidths, weights)
    // Keep enough of the grid for a full-width viewer, even when the editor
    // is very tall. Controls and KPI text zoom independently of the grid.
    // A single automatic KPI strip needs space for its caption and the
    // unit line even when the created page opens on a shorter display.
    const cardRows = metricBands === 1 && !row.some(tile => tile.fixedRow) ? 5 : 4
    const rowsAt72 = controls ? 1 + 2 * query.lines : cards ? cardRows : 0
    const min = depth * Math.max(unit(minHeight), Math.ceil((columns * rowsAt72) / 72))
    return { stacks, min, weight, widths }
  })
  const minimum = blocks.reduce((sum, block) => sum + block.min, 0)
  const slim = Math.max(Math.ceil(columns / 18), unit(66))
  // A wide illustration has a bounded height, leaving room for native charts.
  let header = bands.header ? slim : 0
  if (bands.header && bands.panorama) {
    // The banner shares its row with a hero KPI only in the split case.
    // An illustration alone should not occupy a third of the first viewport.
    const span = alongside ? columns / (multipleBands ? 10 : 6) : columns / 11
    header = Math.max(slim, Math.min(Math.round(span), unit(alongside ? 288 : 168)))
  }
  const heights = distribute(
    Math.max(
      minimum,
      Math.min(Math.floor(columns / 2) - header, overview ? metricBands * unit(320) : Infinity)
    ),
    blocks.map(block => block.min),
    blocks.map(block => block.weight)
  )
  if (!heights) return
  const positions: Position[] = []
  if (header) {
    const edge = alongside ? Math.round(columns * 0.69) : columns
    positions.push({
      key: pageHeaderKey,
      x: 1,
      y: 1,
      sizeX: edge,
      sizeY: header,
      left: 0,
      top: 0,
      width: edge * cell.width,
      height: header * cell.height
    })
    if (alongside) {
      positions.push({
        key: lead.key,
        x: edge + 1,
        y: 1,
        sizeX: columns - edge,
        sizeY: header,
        left: edge * cell.width,
        top: 0,
        width: (columns - edge) * cell.width,
        height: header * cell.height
      })
    }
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
