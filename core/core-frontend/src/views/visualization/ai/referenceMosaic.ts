import type { ReferenceBox } from '@/api/visualization/authoringTypes'
import { type Blueprint, type BlueprintGroup, makeRows } from './referenceBlueprint'
import { area, bottom, envelope, intersection, right, type Bounds } from './referenceZones'
import { areaFill, lightness } from './referenceImage'
import { railFeatures } from './referenceContours'
import { sparseRegions } from './referencePartitions'

// Column edges below a wide table sometimes project all the way through
// its body in a global edge histogram. A continuous surface with repeated
// baselines across that cut is stronger evidence for one spanning table.
export function mosaicBlueprint(
  picture: HTMLCanvasElement,
  local: ReferenceBox[],
  observed: ReferenceBox[]
): Blueprint | undefined {
  const full = local.find(b => b.role === 'plot' && b.w >= 815 && b.h >= 151 && b.y < 365)
  if (!full || !railFeatures(picture).detail(full)) return
  const rest = local.filter(b => b.y >= bottom(full) - 4 && b.w >= 107 && b.h >= 67)
  if (rest.length < 3 || rest.length > 26 || rest.reduce((s, b) => s + area(b), 0) < 145000) return
  const top = observed.find(b => b.role === 'header') ?? local.find(b => b.role === 'header')
  const query = observed.find(b => b.role === 'query' && b.y < full.y)
  const headHeight = top?.h ?? Math.min(78, Math.floor(full.y * 0.45))
  const header =
    full.y > 53
      ? {
          role: 'header' as const,
          type: top?.type ?? 'mast',
          x: full.x,
          w: full.w,
          y: 0,
          h: Math.min(headHeight, full.y - 6)
        }
      : undefined
  const role = (panel: ReferenceBox) => {
    const hits = observed.filter(
      b =>
        b.role !== 'header' &&
        b.role !== 'query' &&
        intersection(panel, b) > 0.36 * Math.max(area(panel), area(b))
    )
    const hit = hits.sort((a, b) => intersection(panel, b) - intersection(panel, a))[0]
    return hit
      ? { ...panel, type: hit.type === 'primary' ? undefined : hit.type, role: hit.role }
      : panel
  }
  const detail: ReferenceBox = { ...full, role: 'table', type: 'grid' }
  const groups: BlueprintGroup[] = []
  const add = (b: Bounds, rows: ReferenceBox[][]) => {
    groups.push({
      frame: { x: b.x, y: b.y, w: b.w, h: b.h, plain: true, measured: true, tiled: true },
      primary: false,
      rows
    })
  }
  add(full, [[detail]])
  // Find cuts within each band. A spanning lower panel joins the
  // subcolumns above it without disturbing the neighbouring tall chart.
  const high = Math.max(...rest.map(bottom))
  const bands = split(rest, true)
  for (const [i, band] of bands.entries()) {
    const y = Math.min(...band.map(b => b.y))
    const end = i + 1 === bands.length ? high : Math.min(...bands[i + 1].map(b => b.y)) - 6
    const columns = split(band, false)
    const slices = band.length === columns.length ? [band] : columns
    for (const [j, slice] of slices.entries()) {
      const x = j === 0 ? full.x : Math.min(...slice.map(b => b.x))
      const edge =
        j + 1 === slices.length ? right(full) : Math.min(...slices[j + 1].map(b => b.x)) - 6
      const frame = { x, y, w: edge - x, h: end - y }
      const rows = makeRows(slice.map(role))
      if (!rows.length || frame.w < 115 || frame.h < 72) return
      add(frame, rows)
    }
  }
  if (groups.length > 8 || groups.length < 2) return
  return { header, query, groups, motif: 'minimal', targets: groups.flatMap(g => g.rows.flat()) }
}

// Classify only well supported details when the primary picture reading
// failed. Generic plot slots can still take any verified native chart.
export function partitionBlueprint(
  picture: HTMLCanvasElement,
  traces: ReferenceBox[],
  known: ReferenceBox[]
) {
  const cells = traces.filter(b => b.type === 'partition')
  if (!cells.length) return
  const evidence = railFeatures(picture)
  const boxes = cells.map(b =>
    b.role === 'plot' && b.y > 400 && bottom(b) > 910 && b.h > 195 && evidence.detail(b, 5)
      ? { ...b, role: 'table' as const }
      : b
  )
  const layout = outlinedBlueprint(boxes, known)
  if (layout?.header && layout.header.type === 'mast' && evidence.paired(layout.header))
    layout.motif = 'circuit'
  return layout
}

// Slicing horizontally first keeps spanning rows above a subject
// and its neighbouring multi-row column, including mirrored arrangements.
export function outlinedBlueprint(
  cells: ReferenceBox[],
  observed: ReferenceBox[]
): Blueprint | undefined {
  if (!cells.length) return
  const groups: BlueprintGroup[] = []
  const body = envelope(cells)
  const mast = observed.find(b => b.role === 'header')
  const query = observed.find(b => b.role === 'query' && bottom(b) <= body.y)
  const available = (query?.y ?? body.y) - 7
  const shared = mast && query && !intersection(mast, query) && bottom(mast) <= body.y
  const header: ReferenceBox | undefined = shared
    ? mast
    : available >= 37
    ? {
        role: 'header',
        type: mast?.type ?? 'mast',
        x: body.x,
        y: 0,
        w: body.w,
        h: Math.min(available, mast?.h ?? 85)
      }
    : undefined
  let agreements = 0
  const targets = cells.map(c => {
    const match = observed
      .filter(
        b =>
          b.role !== 'header' &&
          b.role !== 'query' &&
          intersection(b, c) > Math.max(area(b), area(c)) * 0.45
      )
      .sort((a, b) => intersection(b, c) - intersection(a, c))[0]
    if (match && c.role !== 'metric') agreements++
    return {
      ...c,
      role: c.role === 'metric' ? c.role : match?.role ?? c.role,
      type: match?.type === 'primary' ? undefined : match?.type
    }
  })
  // Vision sometimes reads a whole repeated strip as one primary KPI.
  // Restore its independent cards only if the rest of the layout agrees.
  if (!sparseRegions(observed) && agreements * 2 < cells.filter(c => c.role !== 'metric').length)
    return
  // Cuts made independently on adjoining rails can differ by a few pixels.
  // Keep overlapping slices in one band until their columns are separated.
  for (const band of split(targets, true, 0)) {
    const cols = split(band, false, 0)
    const slices = cols.length === band.length ? [band] : cols
    for (const slice of slices) {
      const frame = { ...envelope(slice), plain: true, measured: true, tiled: true }
      const rows = makeRows(slice)
      if (
        !rows.length ||
        rows.length > 8 ||
        frame.w < 102 ||
        frame.h < 45 ||
        groups.some(g => intersection(g.frame, frame) > 0)
      )
        return
      groups.push({ frame, rows, primary: false })
    }
  }
  if (groups.length < 2 || groups.length > 8) return
  return { header, query, groups, motif: 'minimal', targets: groups.flatMap(g => g.rows.flat()) }
}

// Separators are often a small fraction of the page. The mode of
// several independent narrow gaps is more useful than the modal panel
// colour. Copy only a repeated, low-contrast native gutter, never a chart.
export function pageGutters(picture: HTMLCanvasElement, panels: ReferenceBox[]) {
  if (panels.length < 4) return
  const paper = areaFill(picture)
  if (!paper || lightness(paper) < 184) return
  const samples = new Map<string, number[]>()
  let count = 0
  for (const a of panels) {
    for (const b of panels) {
      const dx = b.x - right(a),
        dy = b.y - bottom(a)
      const x = Math.max(a.x, b.x),
        y = Math.max(a.y, b.y)
      const w = Math.min(right(a), right(b)) - x,
        h = Math.min(bottom(a), bottom(b)) - y
      const band =
        dx >= 3 && dx < 23 && h > 80
          ? { x: right(a) + dx * 0.3, y, w: dx * 0.4, h }
          : dy >= 3 && dy < 32 && w > 120
          ? { x, y: bottom(a) + dy * 0.3, w, h: dy * 0.4 }
          : undefined
      if (!band || count >= 48) continue
      const fill = areaFill(picture, band, paper)
      if (!fill) continue
      count++
      const change = lightness(paper) - lightness(fill)
      if (change < 7 || change > 96) continue
      const gaps = samples.get(fill) ?? []
      gaps.push(dx > 0 ? dx : (dy * picture.height) / picture.width)
      samples.set(fill, gaps)
    }
  }
  const [best] = [...samples].sort((a, b) => b[1].length - a[1].length)
  if (!best || best[1].length < Math.max(3, count * 0.42)) return
  const sorted = best[1].sort((a, b) => a - b)
  return {
    fill: best[0],
    gap: Math.min(12, Math.max(3, Math.round(sorted[Math.floor(sorted.length / 2)])))
  }
}

function split(panels: ReferenceBox[], vertical: boolean, tolerance = 4) {
  const start = (b: Bounds) => (vertical ? b.y : b.x)
  const end = vertical ? bottom : right
  let edge = 0
  const groups: ReferenceBox[][] = []
  for (const b of [...panels].sort((a, b) => start(a) - start(b))) {
    if (!groups.length || start(b) >= edge - tolerance) groups.push([])
    groups.at(-1)!.push(b)
    edge = Math.max(edge, end(b))
  }
  return groups
}
