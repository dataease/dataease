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
  // A full-height comparison is already larger than each adjacent plot.
  // Keep enough horizontal space for dates and a possible second axis.
  const trendBeside =
    others.length > 1 &&
    !['dual', 'line'].includes(primary.type) &&
    others.some(tile => ['dual', 'line'].includes(tile.type))
  const anchor = primary.anchor ?? (others.length >= 4 ? 'center' : 'left')
  if (anchor === 'center' && others.length >= 2) {
    const split = Math.ceil(others.length / 2)
    return {
      columns: [others.slice(0, split), [primary], others.slice(split)],
      weights: [1, trendBeside ? 1.5 : 2.15, 1]
    }
  }
  const emphasis = trendBeside ? 1.12 : others.length === 1 && anchor !== 'center' ? 1.6 : 2
  return anchor === 'right'
    ? { columns: [others, [primary]], weights: [1, emphasis] }
    : { columns: [[primary], others], weights: [emphasis, 1] }
}

function centerPairWeights(row: Tile[]) {
  if (row.length === 2 && row.some(t => t.anchor === 'center'))
    return row.map(tile => (tile.anchor === 'center' ? 2 : 1))
}

// In both regular and panoramic layouts, honour column anchors within the
// row and preserve the order of neighbours. Never mutate the original bands.
function alignAnchors(row: Tile[]) {
  if (!row.some(tile => tile.anchor)) return row
  const pinned = new Map<number, Tile>()
  const last = row.length - 1
  // A two-column centre request uses a wider share, keeping its row order.
  const anchorIndex = { left: 0, center: last >= 3 ? Math.floor(last / 2) : last / 2, right: last }
  for (const tile of row) {
    if (!tile.anchor) continue
    const index = anchorIndex[tile.anchor]
    if (!Number.isInteger(index) || pinned.has(index)) return
    pinned.set(index, tile)
  }
  const movable = row.filter(tile => !tile.anchor)
  return row.map((_, i) => pinned.get(i) ?? movable.shift()!)
}

// If repeated comparison rows are followed by a standalone plot,
// span that plot alongside the rows without splitting any of the pairs.
function comparisonColumns(rows: Tile[][]) {
  const last = rows.at(-1)
  if (rows.length < 3 || last?.length !== 1 || last[0].anchor || last[0].focus) return
  const grid = rows.slice(0, -1)
  if (grid[0].length < 2 || grid.some(row => row.length !== grid[0].length)) return
  const edge = grid[0].find(t => t.anchor)?.anchor
  if (edge === 'center') return
  const aligned: Tile[][] = []
  for (const row of grid) {
    if (row.some(tile => tile.anchor && tile.anchor !== edge)) return
    const ordered = alignAnchors(row)
    if (!ordered) return
    aligned.push(ordered)
  }
  const columns = grid[0].map((_, i) => aligned.map(row => row[i]))
  return edge === 'right' ? [last, ...columns] : [...columns, last]
}

// Prefer two wide plots per row over four narrow lanes for time series.
// A single edge anchor can keep its requested side in the same row.
// Leave centre anchors and multiple placement constraints to the original layout.
function pairedAnalysis(items: Tile[], capacity: number) {
  if (
    capacity < 2 ||
    items.length !== 4 ||
    items.some(tile => tile.anchor === 'center') ||
    items.filter(tile => tile.anchor).length > 1 ||
    !items.some(tile => ['line', 'dual', 'bar'].includes(tile.type))
  )
    return
  return balancedRows(items, 2)
}

// Equal counts can put two left (or two right) anchors on the same row.
// Join intact neighbours first when their combined row can honour both.
// Keep the ordinary split as a last resort for a very small canvas.
function mergeAnchoredRows(rows: Tile[][], capacity: number) {
  const joined: Tile[][] = []
  for (const row of rows) {
    const last = joined.at(-1)
    if (last && last.length + row.length <= capacity && alignAnchors([...last, ...row])) {
      last.push(...row)
    } else joined.push([...row])
  }
  return joined.length < rows.length ? joined : undefined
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
  for (const [i, items] of rows.entries()) {
    const row = alignAnchors(items)
    if (!row) return
    const ratios =
      centerPairWeights(row) ??
      row.map(tile => {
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

export function screenCreationLayout(
  bands: CreationBands,
  width: number,
  height: number,
  allowCompact = true
) {
  const regular =
    panoramaLayout(bands, width, height) ?? fitScreenBands(bands, width, height, 'regular')
  if (
    !allowCompact ||
    regular ||
    width < 768 ||
    height < 540 ||
    (width >= 1200 && height >= 675 && !bands.rows.some(row => row.some(c => c.fixedRow)))
  )
    return regular
  // Only try tighter gaps after exhausting the standard sizes. Never hide
  // a filter, restructure pinned bands, or relax a floating card's inset.
  const compact =
    fitScreenBands(bands, width, height, 'compact') ??
    fitScreenBands(bands, width, height, 'dense') ??
    fitScreenBands(bands, width, height, 'dense', 4)
  return compact?.map(p => ({ ...p, compact: true }))
}

function fitScreenBands(
  bands: CreationBands,
  width: number,
  height: number,
  mode: 'regular' | 'compact' | 'dense',
  compactGap = 6
) {
  const compact = mode !== 'regular'
  const dense = mode === 'dense'
  const scale = Math.min(2, width / 1920, height / 1080)
  const px = (design: number, min: number) => Math.max(min, Math.round(design * scale))
  const gap = compact ? compactGap : px(16, 8)
  const margin = dense ? 5 : compact ? 8 : px(24, 12)
  const inner = width - 2 * margin
  const query = queryBand(inner, bands.queryWidths, false)
  const usable = height - 2 * margin
  const minWidth = (tile: Tile) => {
    if (tile.type === 'indicator') return px(240, compact ? 148 : 168)
    // In the last fit keep lateral space for outside percentages and
    // currency labels, using the smallest width for the other plots.
    if (dense) return px(400, tile.type === 'pie' ? 248 : tile.type === 'bar' ? 232 : 220)
    return px(400, compact ? 236 : height <= 640 && width <= 840 ? 220 : 260)
  }
  const minHeight = (tile: Tile) => {
    // Preserve all native 32px controls and the entire wrapped row pitch.
    if (tile.type === 'query')
      return compact ? query.height - (query.lines > 1 ? 22 : 12) : query.height
    if (tile.type === 'indicator') return compact ? px(110, 80) : px(128, 96)
    const chart = compact ? px(225, 146) : px(260, 180)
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
    // A ranked list needs one line per name. A trend can thin its date ticks.
    if (compact) {
      const tiles = columns.flat()
      // With only two short rows, doubling the height of the all-bar
      // row can starve the rankings next to a trend in the other row.
      if (height <= 560 && tiles.some(t => t.type === 'bar')) weight = 1
      else if (
        tiles.every(t => t.type === 'bar') ||
        tiles.some(t => t.type === 'bar' && (t.limit ?? 0) > 6)
      )
        weight *= 2
    }
    return { columns, widths, minHeight: min, weight }
  }
  const onlyCards = bands.rows.every(row => metrics(row) || row[0].type === 'query')
  function regular(row: Tile[]) {
    const cards = metrics(row)
    const fixed = row[0].type === 'query' || (cards && !onlyCards)
    const compare = bands.composition === 'compare' && analysis(row)
    const ordered = alignAnchors(row) ?? row
    return zone(
      ordered.map(tile => [tile]),
      centerPairWeights(ordered) ?? ordered.map(tile => (cards || compare ? 1 : tile.weight)),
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
    const pairs = flexible && !bands.floating.size ? pairedAnalysis(items, capacity) : undefined
    const pairedFirst =
      bands.composition === 'compare' ||
      (bands.composition === 'balanced' &&
        items.filter(item => ['line', 'dual'].includes(item.type)).length >= 2)
    const pairZones = pairs?.map(row => {
      const band = regular(row)
      if (band && bands.composition === 'balanced') band.weight = 1
      return band
    })
    if (pairZones && pairedFirst) offer(pairZones)
    if (
      flexible &&
      !bands.floating.size &&
      width > height &&
      (bands.composition === 'compare' ||
        (bands.composition === 'balanced' && items.every(tile => tile.type === 'bar')))
    ) {
      const columns = comparisonColumns(original)
      if (columns)
        offer([
          zone(
            columns,
            columns.map(() => 1),
            1
          )
        ])
    }
    const balanced = balancedRows(items, capacity)
    if (flexible && balanced.some(row => !alignAnchors(row)) && original.every(alignAnchors)) {
      offer(original.map(regular))
      const merged = mergeAnchoredRows(original, capacity)
      if (merged) offer(merged.map(regular))
    }
    if (flexible && bands.composition === 'compare') {
      offer(balanced.map(regular))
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
    if (pairZones && !pairedFirst) offer(pairZones)
    if (flexible && width > height && !bands.floating.size) {
      const paired = shareRoundPlots(original)
      if (paired) offer(paired.map(regular))
    }
    offer(original.map(regular))
    // If the original rows are too tall for the canvas, keep wide
    // time-series charts together. A count-only split can squeeze a
    // multi-series line into the last narrow column of a comparison row.
    if (
      flexible &&
      width > height &&
      !bands.floating.size &&
      original.length >= 3 &&
      items.length > capacity &&
      items.length <= capacity * 2 &&
      !items.some(t => t.anchor)
    ) {
      const trends = items.filter(t => t.type === 'line' || t.type === 'dual')
      const others = items.filter(t => !trends.includes(t))
      if (
        trends.length >= 2 &&
        trends.length <= capacity &&
        trends.some(t => t.weight > 1) &&
        others.length >= 2 &&
        others.length <= capacity &&
        !others.some(t => t.focus)
      ) {
        offer([regular(trends), regular(others)])
      }
    }
    if (flexible || (metrics(items) && !items.some(tile => tile.fixedRow)))
      offer(balanced.map(regular))
    if (!choices.length) return
    groups.push({ choices, minimum: Math.min(...choices.map(cost)) })
  }
  let free = usable + gap - groups.reduce((sum, group) => sum + group.minimum, 0)
  if (free < 0) return
  // A taller focal stack can first become feasible on a larger canvas.
  // Keep room for the title whenever a valid arrangement can also fit it.
  const titleCost = gap + px(70, compact ? 76 : 48)
  const reserved = bands.header && free >= titleCost ? titleCost : 0
  const zones: Zone[] = []
  for (const { choices, minimum } of groups) {
    const chosen = choices.find(candidate => cost(candidate) <= minimum + free - reserved)!
    free -= cost(chosen) - minimum
    zones.push(...chosen)
  }
  // Reserve space only after every data column has a usable minimum. Compress
  // the illustration first and drop it entirely on crowded fixed resolutions.
  const stacked =
    zones.filter(z => z.columns.some(analysis)).length > 1 ||
    zones.some(z => z.columns.some(column => column.length > 1 && analysis(column)))
  const available = Math.min(free - gap, px(bands.panorama && !stacked ? 245 : 158, 76))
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
