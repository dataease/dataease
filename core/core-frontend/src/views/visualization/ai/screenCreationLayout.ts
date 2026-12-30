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

// Circular plots only use the short edge of their drawing area. On a wide
// screen, share a neighbouring comparison before stretching one pie across a row.
// The caller already excluded fixed rows, queries, tables and indicator bands.
function shareRoundPlots(rows: Tile[][]) {
  const next = rows.map(row => [...row])
  let changed = false
  for (const [index, row] of next.entries()) {
    if (row.length !== 1 || row[0].type !== 'pie' || row[0].anchor || row[0].focus) continue
    const above = next[index - 1]
    const below = next[index + 1]
    const movable = (peer?: Tile[]) =>
      peer && peer.length >= 3 && !peer.some(t => t.anchor === 'center')
    const preceding = above?.at(-1)
    const following = below?.[0]
    if (movable(above) && preceding && !preceding.anchor && !preceding.focus) {
      row.unshift(preceding)
      above.pop()
    } else if (movable(below) && following && !following.anchor && !following.focus) {
      row.push(following)
      below.shift()
    } else continue
    changed = true
  }
  return changed ? next : undefined
}

// A panoramic illustration reserves a quiet left side. Only the chosen native
// KPI can occupy that space. All other cards and charts stay in disjoint rows.
function panoramaLayout(bands: CreationBands, width: number, height: number) {
  if (
    !bands.panorama ||
    bands.floating.size ||
    width < 960 ||
    width / height < 1.35 ||
    width / height > 2.25
  )
    return
  // Keep a filter in its own native full-width row. A filter between
  // analysis charts or within a pinned group needs the regular layout.
  const queryIndex = bands.rows.findIndex(row => row[0].type === 'query')
  const query = bands.rows[queryIndex]?.[0]
  const content = bands.rows.filter(row => row[0].type !== 'query')
  const free = content.flat()
  const beforeQuery = query ? content.slice(0, queryIndex).flat() : []
  const trailingQuery = !!query && queryIndex === content.length
  if (!trailingQuery && beforeQuery.some(tile => tile.type !== 'indicator')) return
  const indicators = free.filter(tile => tile.type === 'indicator')
  const hero =
    indicators.find(tile => tile.key === bands.hero) ??
    indicators.find(tile => tile.focus) ??
    indicators[0]
  const support = indicators.filter(tile => tile !== hero)
  const analysis = free.filter(tile => tile.type !== 'indicator')
  if (!hero || !analysis.length || analysis.length > 6 || support.length > 6) return
  const queryAfterCards = beforeQuery.length === indicators.length
  if (
    beforeQuery.length &&
    !trailingQuery &&
    !queryAfterCards &&
    (beforeQuery.length !== 1 || beforeQuery[0] !== hero)
  )
    return

  const scale = Math.min(width / 1920, height / 1080)
  const px = (n: number, floor = 1) => Math.max(floor, Math.round(n * scale))
  const gap = px(20, 10)
  const margin = px(54, 18)
  const inner = width - margin * 2
  const capacity = Math.min(3, Math.floor((inner + gap) / (px(420, 288) + gap)))
  if (!capacity || support.length * (px(260, 166) + gap) > inner + gap) return
  const rows = balancedRows(analysis, capacity)
  // The design specialist can explicitly group a leading KPI and its peers
  // into one summary zone. Never promote an arbitrary member of a pinned row.
  const summary =
    (bands.hero === hero.key || hero.focus) && content[0].length === indicators.length
      ? [[hero, ...support]]
      : [[hero], ...(support.length ? [support] : [])]
  const arranged = [...summary, ...rows]
  if (
    content.some(
      (row, i) =>
        row.some(tile => tile.fixedRow) &&
        (row.length !== arranged[i]?.length ||
          row.some((tile, j) => tile.key !== arranged[i][j].key))
    )
  )
    return
  // Keep the authored row intact. Resolve column anchors *inside*
  // that row, preserving the order of all unconstrained neighbours.
  for (const row of rows) {
    const pinned = new Map<number, Tile>()
    const last = row.length - 1
    const anchorIndex = { left: 0, center: last / 2, right: last }
    for (const tile of row) {
      if (!tile.anchor) continue
      const index = anchorIndex[tile.anchor]
      if (!Number.isInteger(index) || pinned.has(index)) return
      pinned.set(index, tile)
    }
    const movable = row.filter(tile => !tile.anchor)
    for (let i = 0; i < row.length; i++) row[i] = pinned.get(i) ?? movable.shift()!
  }
  const stripe = support.length ? px(148, 100) : 0
  const queryHeight = query ? queryBand(inner, bands.queryWidths, false).height : 0
  if (query && !queryHeight) return
  const reserved = (stripe ? stripe + gap : 0) + (queryHeight ? queryHeight + gap : 0)
  const lower = height - px(36, 14) - reserved - gap * rows.length
  const available = lower - rows.length * px(296, 194)
  const band = Math.min(
    available,
    Math.round(width / 4),
    Math.round(height * (queryHeight ? 0.38 : 0.46))
  )
  if (band < Math.max(px(304, 196), width / 5.7)) return
  // One companion metric does not justify a full-width stripe. Stack it
  // with the main figure in the clear part of the illustration. A constrained
  // row, intervening filter or compact header keeps the original placement.
  const pair =
    support.length === 1 &&
    band >= 300 &&
    !support[0].anchor &&
    !support[0].fixedRow &&
    !hero.fixedRow &&
    (!query || trailingQuery || queryAfterCards)
  const heroHeight = Math.round(band * (pair ? 0.38 : 0.52))
  const result: Position[] = [
    { key: pageHeaderKey, left: 0, top: 0, width, height: band },
    {
      key: hero.key,
      left: margin,
      top: Math.round(band * (pair ? 0.22 : 0.3)),
      width: Math.round(width * 0.32),
      height: heroHeight,
      hero: true
    }
  ]
  let top = band + gap
  const placeQuery = () => {
    if (!query) return
    result.push({ key: query.key, left: margin, top, width: inner, height: queryHeight })
    top += queryHeight + gap
  }
  if (!trailingQuery && !queryAfterCards) placeQuery()
  if (pair) {
    result.push({
      key: support[0].key,
      left: margin,
      top: Math.round(band * 0.64),
      width: Math.round(width * 0.32),
      height: Math.round(band * 0.29),
      hero: true
    })
  } else if (stripe) {
    const w = Math.floor((inner - gap * (support.length - 1)) / support.length)
    support.forEach((tile, i) =>
      result.push({
        key: tile.key,
        left:
          margin +
          (support.length === 1 ? 0 : Math.round((i * (inner - w)) / (support.length - 1))),
        top,
        width: w,
        height: stripe
      })
    )
    top += stripe + gap
  }
  if (queryAfterCards) placeQuery()
  const heights = distribute(
    lower - band + (pair ? stripe + gap : 0),
    rows.map(() => px(296, 194)),
    rows.map(() => 1)
  )
  if (!heights) return
  for (const [i, row] of rows.entries()) {
    const ratios = row.map(tile => {
      if (tile.type === 'pie') return 0.96
      if (tile.type === 'table' || tile.type === 'detail') return 1.3
      return tile.focus || tile.type === 'line' ? 1.22 : 1
    })
    const widths = distribute(
      inner - gap * (row.length - 1),
      row.map(() => px(420, 288)),
      ratios
    )
    if (!widths) return
    let left = margin
    for (const [j, tile] of row.entries()) {
      result.push({ key: tile.key, left, top, width: widths[j], height: heights[i] })
      left += widths[j] + gap
    }
    top += heights[i] + gap
  }
  if (trailingQuery) placeQuery()
  return result
}

export function screenCreationLayout(bands: CreationBands, width: number, height: number) {
  const panorama = panoramaLayout(bands, width, height)
  if (panorama) return panorama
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
    if (flexible && width > height && !bands.floating.size) {
      const paired = shareRoundPlots(original)
      if (paired) offer(paired.map(regular))
    }
    offer(original.map(regular))
    if (flexible || (metrics(items) && !items.some(tile => tile.fixedRow)))
      offer(balancedRows(items, capacity).map(regular))
    if (!choices.length) return
    groups.push({ choices, minimum: Math.min(...choices.map(cost)) })
  }
  let free = usable + gap - groups.reduce((sum, group) => sum + group.minimum, 0)
  if (free < 0) return
  // A taller focal stack can first become feasible on a larger canvas.
  // Keep room for the title whenever a valid arrangement can also fit it.
  const titleCost = gap + px(70, 48)
  const reserved = bands.header && free >= titleCost ? titleCost : 0
  const zones: Zone[] = []
  for (const { choices, minimum } of groups) {
    const chosen = choices.find(candidate => cost(candidate) <= minimum + free - reserved)!
    free -= cost(chosen) - minimum
    zones.push(...chosen)
  }
  // Reserve space only after every data column has a usable minimum. Compress
  // the illustration first and drop it entirely on crowded fixed resolutions.
  const available = Math.min(free - gap, px(bands.panorama ? 245 : 158, 76))
  const header = reserved ? available : 0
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
