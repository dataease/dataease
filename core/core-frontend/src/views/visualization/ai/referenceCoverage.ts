import type { ReferenceBox, ReferencePart } from '@/api/visualization/authoringTypes'
import { bottom, envelope, intersection, right, type Bounds } from './referenceZones'

// Both axes use page thousandths, independently of the bitmap's aspect ratio.
// Count corners of strokes, not foreground colour. Solid panel fills, bare
// frames, gradient backgrounds and long grid lines carry almost no weight.
interface Mark {
  x: number
  y: number
}

const marks = new WeakMap<HTMLCanvasElement, Mark[]>()
const columns = 48
const rows = 36

function detail(picture: HTMLCanvasElement) {
  const prior = marks.get(picture)
  if (prior) return prior
  const result: Mark[] = []
  const { width, height } = picture
  if (width < 192 || height < 108) return result
  const rgba = picture.getContext('2d')?.getImageData(0, 0, width, height).data
  if (!rgba) return result
  const gray = new Uint8Array(width * height)
  for (let i = 0; i < gray.length; i++) {
    const j = 4 * i
    if (rgba[j + 3] >= 128) gray[i] = (2 * rgba[j] + 5 * rgba[j + 1] + 3 * rgba[j + 2]) / 10
  }
  const cells = new Uint32Array(columns * rows)
  for (let y = 1; y < height - 1; y++) {
    const row = Math.floor((y * rows) / height) * columns
    for (let x = 1; x < width - 1; x++) {
      const i = y * width + x
      if (
        Math.abs(gray[i - 1] - gray[i + 1]) >= 28 &&
        Math.abs(gray[i - width] - gray[i + width]) >= 28
      )
        cells[row + Math.floor((x * columns) / width)]++
    }
  }
  const cellArea = (width * height) / cells.length
  for (const [i, count] of cells.entries()) {
    if (count < Math.max(4, cellArea * 0.018) || count > cellArea * 0.42) continue
    result.push({
      x: (((i % columns) + 0.5) * 1000) / columns,
      y: ((Math.floor(i / columns) + 0.5) * 1000) / rows
    })
  }
  // A continuous texture is poor evidence of a reading area.
  if (result.length > cells.length * 0.68) result.length = 0
  marks.set(picture, result)
  return result
}

type Axis = 'x' | 'y'
export type EmptySide = 'left' | 'right' | 'top' | 'bottom' | 'inside'
export interface OpenSpace {
  side: EmptySide
  axis: Axis
  start: number
  end: number
  // Bounds of the strip containing the gap, not just the gap itself.
  strip: Bounds
  local: boolean
}

const endOf = (axis: Axis) => (axis === 'x' ? right : bottom)
const other = (axis: Axis) => (axis === 'x' ? 'y' : 'x')

// Merge intersecting intervals first. A region spanning multiple rows must
// not be mistaken for the space between two charts in another column.
function runs(boxes: Bounds[], axis: Axis) {
  const bands: { start: number; end: number }[] = []
  const end = endOf(axis)
  for (const box of [...boxes].sort((a, b) => a[axis] - b[axis])) {
    const prev = bands.at(-1)
    if (prev && box[axis] <= prev.end + 3) prev.end = Math.max(prev.end, end(box))
    else bands.push({ start: box[axis], end: end(box) })
  }
  return bands
}

// A footer, timestamp or a single glowing separator must not authorize
// stretching. Require marks on several scan lines across the empty band.
function occupied(points: Mark[], axis: Axis, strip: Bounds, start: number, end: number) {
  const cross = other(axis)
  const extent = endOf(cross)(strip) - strip[cross]
  const counts = new Map<number, number[]>()
  for (const p of points) {
    if (
      p[axis] <= start + 10 ||
      p[axis] >= end - 10 ||
      p[cross] < strip[cross] ||
      p[cross] > endOf(cross)(strip)
    )
      continue
    const row = counts.get(p[axis]) ?? []
    row.push(p[cross])
    counts.set(p[axis], row)
  }
  const hits = [...counts].filter(
    ([, line]) =>
      line.length >= Math.max(2, extent * 0.003) &&
      Math.max(...line) - Math.min(...line) >= extent * 0.16
  )
  if (
    hits.length < 3 ||
    hits.reduce((n, [, line]) => n + line.length, 0) < Math.max(10, extent * 0.016)
  )
    return
  const offsets = hits.map(([at]) => at)
  const low = Math.min(...offsets),
    high = Math.max(...offsets)
  if (high - low < 48) return
  return { low, high }
}

// Gap detection is independent of the model's regions. It can be run on
// both the proposed structure and the actual native page after rendering.
export function uncovered(
  picture: HTMLCanvasElement,
  boxes: Bounds[],
  top: number,
  partial = false
): OpenSpace[] {
  if (boxes.length < 2 || top > 450) return []
  const points = detail(picture)
  if (!points.length) return []
  const page = { x: 0, y: top, w: 1000, h: 1000 - top }
  const issues: OpenSpace[] = []
  const scan = (axis: Axis, strip: Bounds, items: Bounds[], local: boolean) => {
    const cross = other(axis)
    const extent = endOf(cross)(strip) - strip[cross]
    const bands = runs(items, axis)
    if (!bands.length) return
    const low = strip[axis],
      high = endOf(axis)(strip)
    for (let i = 0; i <= bands.length; i++) {
      const first = i === 0,
        last = i === bands.length
      let start = first ? low : bands[i - 1].end
      let end = last ? high : bands[i].start
      if (end - start < (local ? 175 : 130) || (end - start) * extent < (local ? 69000 : 90000))
        continue
      // The reference title can be wider than all charts. Exclude it from
      // lateral evidence, and keep the operating area's outer margins.
      const span = occupied(points, axis, strip, start, end)
      if (!span) continue
      if (first) start = Math.max(low, Math.round(span.low - 35), axis === 'x' ? 12 : top + 6)
      if (last) end = Math.min(high - 12, Math.round(span.high + 35))
      if (end - start < (local ? 150 : 108)) continue
      const side = first
        ? axis === 'x'
          ? 'left'
          : 'top'
        : last
        ? axis === 'x'
          ? 'right'
          : 'bottom'
        : 'inside'
      issues.push({ axis, start, end, strip, side, local })
    }
  }
  for (const axis of ['y', 'x'] as const) {
    scan(axis, page, boxes, false)
    if (!partial || issues.some(g => g.axis === axis)) continue
    const cross = other(axis)
    const bands = runs(boxes, cross)
    if (bands.length < 2) continue
    for (const { start, end } of bands) {
      if (end - start < 205) continue
      const members = boxes.filter(b => b[cross] >= start && endOf(cross)(b) <= end)
      const region = { ...page, [cross]: start, [cross === 'x' ? 'w' : 'h']: end - start }
      scan(axis, region, members, true)
    }
  }
  return issues
}

export function inStrip(b: Bounds, gap: OpenSpace) {
  // For a page-wide gap the top inset only excludes the masthead from
  // pixel evidence. A side column may legitimately extend into that inset.
  if (!gap.local) return true
  const cross = other(gap.axis)
  return b[cross] >= gap.strip[cross] - 1 && endOf(cross)(b) <= endOf(cross)(gap.strip) + 1
}

// Map shared edges through the same monotone function. Independent rounding
// of sizes introduces one-pixel overlaps and breaks dashboard grid seams.
export function stretch(space: OpenSpace, boxes: Bounds[], gutter: number) {
  const { axis, start, end, side } = space
  const group = envelope(boxes)
  const low = group[axis],
    high = endOf(axis)(group)
  const leading = side === 'left' || side === 'top'
  const inside = side === 'inside'
  const extra = end - start - (inside ? gutter : 0)
  const size = high - low - (inside ? end - start : 0)
  if (size <= 0 || extra <= 0 || extra > size * 1.4) return
  const edge = (v: number) => {
    if (inside && v > start && v < end)
      return v + extra * ((start - low) / size - (v - start) / (end - start))
    const t = v - low - (inside && v >= end ? end - start : 0)
    return v + extra * (t / size - (leading || (inside && v >= end) ? 1 : 0))
  }
  return (b: Bounds) => {
    const a = edge(b[axis])
    return { ...b, [axis]: a, [axis === 'x' ? 'w' : 'h']: edge(endOf(axis)(b)) - a }
  }
}

// A background picture or floating caption can start at the top and
// extend to the foot. Only a real header/filter band reserves that inset.
function contentStart(regions: ReferencePart['box'][]) {
  const header = regions.filter(b => (b.role === 'header' || b.role === 'query') && b.y < 220)
  return Math.max(55, ...header.map(bottom))
}

export function reconcileRegions(picture: HTMLCanvasElement, regions: ReferenceBox[]) {
  const body = (b: ReferenceBox) => !['header', 'query', 'label', 'picture'].includes(b.role)
  const top = contentStart(regions)
  let result = regions
  const adjusted: EmptySide[] = []
  for (let pass = 0; pass < 4; pass++) {
    const items = result.filter(body)
    // A missing middle column is often a separate picture or chart.
    // Do not spread both neighbouring columns over it before identifying it.
    const gap = uncovered(picture, items, top).find(space => space.side !== 'inside')
    if (!gap) break
    const map = stretch(gap, items, 12)
    if (!map) break
    const next = result.map(b => {
      if (!body(b)) return b
      const v = map(b)
      const x = Math.round(v.x),
        y = Math.round(v.y)
      return { ...b, x, y, w: Math.round(right(v)) - x, h: Math.round(bottom(v)) - y }
    })
    if (
      next.some(
        b => b.w <= 0 || b.h <= 0 || b.x < 0 || b.y < 0 || right(b) > 1000 || bottom(b) > 1000
      )
    )
      break
    result = next
    adjusted.push(gap.side)
  }
  return { regions: result, adjusted }
}

// Before assigning charts, look for missed panels in an otherwise coherent
// grid. Reclaim the slot, not the reference's text, values or chart bindings.
// Unlike a scale error, a missing panel has occupied neighbours along its
// edge, and no usable native surface in the detected region.
export function missedPanels(picture: HTMLCanvasElement, regions: ReferencePart['box'][]) {
  const boxes = regions.filter(
    b =>
      !['header', 'query', 'label'].includes(b.role) &&
      (b.role !== 'picture' || (b.w * b.h < 600000 && b.h >= 160 && b.w >= 130))
  )
  const top = contentStart(regions)
  const gaps = uncovered(picture, boxes, top, true)
  const added: ReferenceBox[] = []
  for (const gap of gaps) {
    if (added.length >= 3 || added.length + regions.length >= 40) break
    const { strip, axis, start, end, side } = gap
    const inner = side === 'inside'
    const vertical = axis === 'y'
    // Modest margin errors are better resolved by the post-render pass.
    if (!gap.local && !inner && end - start < 420) continue
    const x = Math.round(vertical ? strip.x : start + 7)
    const y = Math.round(vertical ? start + 7 : strip.y + 6)
    const w = Math.round((vertical ? right(strip) : end - 7) - x)
    const h = Math.round((vertical ? end - 7 : bottom(strip) - 9) - y)
    if (x < 0 || y < 0 || w < 145 || h < 145 || x + w > 1000 || y + h > 1000 || w * h < 62000)
      continue
    const mid = x < 445 && x + w > 555 && w > 235 && h > 320
    const slot: ReferenceBox = { x, y, w, h, role: mid ? 'feature' : 'plot' }
    if ([...boxes, ...added].some(b => intersection(b, slot) > 0)) continue
    added.push(slot)
  }
  return added
}
