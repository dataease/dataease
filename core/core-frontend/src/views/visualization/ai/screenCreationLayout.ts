import {
  analysis,
  balancedRows,
  queryBand,
  distribute,
  metrics,
  pageHeaderKey,
  type CreationBands,
  type Position,
  type Tile
} from './creationGeometry'

// A zone uses the whole safe width. A column can hold a stack of supporting
// charts. Its neighbour can span the entire stack without becoming an overlay.
interface Zone {
  columns: Tile[][]
  widths: number[]
  minHeight: number
  weight: number
}

function focalGroup(items: Tile[]) {
  const primary =
    items.find(tile => tile.focus) ?? items.find(tile => ['line', 'dual'].includes(tile.type))
  if (
    !primary ||
    items.length < 2 ||
    items.length > 7 ||
    items.filter(tile => tile.focus).length > 1
  )
    return
  return { primary, others: items.filter(tile => tile !== primary) }
}

function focalColumns(primary: Tile, others: Tile[]) {
  const anchor = primary.anchor ?? (others.length >= 4 ? 'center' : 'left')
  if (anchor === 'center' && others.length >= 2) {
    const split = Math.ceil(others.length / 2)
    return {
      columns: [others.slice(0, split), [primary], others.slice(split)],
      weights: [1, 2.15, 1]
    }
  }
  const emphasis = others.length === 1 ? 1.6 : 2
  return anchor === 'right'
    ? { columns: [others, [primary]], weights: [1, emphasis] }
    : { columns: [[primary], others], weights: [emphasis, 1] }
}

export function screenCreationLayout(bands: CreationBands, width: number, height: number) {
  const scale = Math.min(2, width / 1920, height / 1080)
  const px = (design: number, min: number) => Math.max(min, Math.round(design * scale))
  const gap = px(16, 8)
  const margin = px(24, 12)
  const inner = width - 2 * margin
  const query = queryBand(inner, bands.queryWidths, false)
  const usable = height - 2 * margin
  const chartMin = height <= 640 && width <= 840 ? 220 : 260
  const minWidth = (tile: Tile) => (tile.type === 'indicator' ? px(240, 168) : px(400, chartMin))
  const minHeight = (tile: Tile) => {
    if (tile.type === 'query') return query.height
    if (tile.type === 'indicator') return px(128, 96)
    const chart = px(260, 180)
    return bands.floating.has(tile.key) ? Math.max(360, chart + 100) : chart
  }
  function zone(columns: Tile[][], weights: number[], weight: number): Zone | undefined {
    const minimums = columns.map(column => Math.max(...column.map(minWidth)))
    const widths = distribute(inner - gap * (columns.length - 1), minimums, weights)
    if (!widths) return
    const min = Math.max(
      ...columns.map(column =>
        column.reduce((sum, tile) => sum + minHeight(tile), gap * (column.length - 1))
      )
    )
    return { columns, widths, minHeight: min, weight }
  }
  const onlyCards = bands.rows.every(row => metrics(row) || row[0].type === 'query')
  function regular(row: Tile[]) {
    const cards = metrics(row)
    const fixed = row[0].type === 'query' || (cards && !onlyCards)
    const compare = bands.composition === 'compare' && analysis(row)
    return zone(
      row.map(tile => [tile]),
      row.map(tile => (cards || compare ? 1 : tile.weight)),
      fixed ? 0 : !compare && row.some(tile => tile.focus) ? 1.4 : 1
    )
  }

  // For each free band try a focal group, then the designer's original rows,
  // then balanced rows. Reserve the minimum cost of all other bands first.
  const groups: { choices: Zone[][]; minimum: number }[] = []
  const cost = (zones: Zone[]) => zones.reduce((sum, z) => sum + z.minHeight + gap, 0)
  for (let i = 0; i < bands.rows.length; ) {
    const start = i++
    const flexible = analysis(bands.rows[start])
    if (flexible) while (i < bands.rows.length && analysis(bands.rows[i])) i++
    const original = bands.rows.slice(start, i)
    const items = original.flat()
    const choices: Zone[][] = []
    const offer = (candidate: (Zone | undefined)[]) => {
      if (candidate.every((block): block is Zone => !!block)) choices.push(candidate)
    }
    const capacity = Math.max(1, Math.floor((inner + gap) / (minWidth(items[0]) + gap)))
    if (flexible && bands.composition === 'compare') {
      offer(balancedRows(items, capacity).map(regular))
    } else if (flexible) {
      const focal = focalGroup(items)
      if (focal && height >= width) {
        offer([
          zone([[focal.primary]], [1], 1.6),
          ...balancedRows(focal.others, Math.min(2, capacity)).map(regular)
        ])
      } else if (focal) {
        const { columns, weights } = focalColumns(focal.primary, focal.others)
        offer([zone(columns, weights, 1.6)])
      }
    }
    offer(original.map(regular))
    if (flexible || (metrics(items) && !items.some(tile => tile.fixedRow)))
      offer(balancedRows(items, capacity).map(regular))
    if (!choices.length) return
    groups.push({ choices, minimum: Math.min(...choices.map(cost)) })
  }
  let free = usable + gap - groups.reduce((sum, group) => sum + group.minimum, 0)
  if (free < 0) return
  const zones: Zone[] = []
  for (const { choices, minimum } of groups) {
    const chosen = choices.find(candidate => cost(candidate) <= minimum + free)!
    free -= cost(chosen) - minimum
    zones.push(...chosen)
  }
  // Reserve space only after every data column has a usable minimum. Compress
  // the illustration first and drop it entirely on crowded fixed resolutions.
  const available = Math.min(free - gap, px(158, 76))
  const header = bands.header && available >= px(70, 48) ? available : 0
  const heights = distribute(
    usable - gap * (zones.length - 1) - (header ? header + gap : 0),
    zones.map(z => z.minHeight),
    zones.map(z => z.weight)
  )
  if (!heights) return
  const positions: Position[] = []
  let top = margin
  if (header) {
    positions.push({ key: pageHeaderKey, left: margin, top, width: inner, height: header })
    top += header + gap
  }
  for (const [i, { columns, widths }] of zones.entries()) {
    const equal = columns.length > 1 && Math.max(...widths) - Math.min(...widths) <= 1
    const common = Math.min(...widths)
    let left = margin
    for (const [j, column] of columns.entries()) {
      // Equal cards have exactly equal pixel widths. Carry odd remaining pixels in the gaps.
      if (equal) left = margin + Math.round(((inner - common) * j) / (columns.length - 1))
      const segments = distribute(
        heights[i] - gap * (column.length - 1),
        column.map(minHeight),
        column.map(() => 1)
      )
      if (!segments) return
      let y = top
      for (const [index, tile] of column.entries()) {
        positions.push({
          key: tile.key,
          left,
          top: y,
          width: equal ? common : widths[j],
          height: segments[index]
        })
        y += segments[index] + gap
      }
      left += widths[j] + gap
    }
    top += heights[i] + gap
  }

  // Only a verified host/card pair may share pixels. Append the card last to
  // keep native paint order, and reserve this edge in the host's inner padding.
  for (const [host, { key, corner }] of bands.floating) {
    const base = positions.find(position => position.key === host)
    if (!base) return
    const cardWidth = Math.max(240, Math.min(380, Math.round(base.width * 0.25)))
    if (cardWidth + 24 > base.width || base.height < 360) return
    positions.push({
      key,
      width: cardWidth,
      height: 88,
      left: base.left + (corner.endsWith('Right') ? base.width - cardWidth - 12 : 12),
      top: base.top + (corner.startsWith('bottom') ? base.height - 94 : 6)
    })
  }
  return positions
}
