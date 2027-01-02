import { repeatedHeadings } from './referenceHeadings'
import { projectedCells } from './referenceGutters'
import { framedCells } from './referenceFrames'
import { medallions } from './referenceMedallions'
import { structuralFrames } from './referenceBlueprint'
import type { ReferenceBox } from '@/api/visualization/authoringTypes'

// Work on a reduced raster. Both the worker and the smaller local fallback
// return only normalized regions. Pixels never enter dialogue history.
function panels({ width, height, data }: ImageData, distance: number, mode?: 'cards' | 'islands') {
  const cards = mode === 'cards'
  const islands = mode === 'islands'
  const alpha = islands ? 12 : 148
  const occupied = new Uint8Array(width * height)
  const queue = new Int32Array(occupied.length)
  const areas: ReferenceBox[] = []
  // The same gradient can span many shades. A row of equally tall coloured
  // cards on light paper is easier to locate by chroma than by exact RGB.
  if (islands || cards) {
    for (let i = 0; i < occupied.length; i++) {
      const j = i * 4
      const r = data[j],
        g = data[j + 1],
        b = data[j + 2]
      if (data[j + 3] < alpha || (cards && Math.max(r, g, b) - Math.min(r, g, b) < 48))
        occupied[i] = 1
    }
  }
  function close(a: number, b: number) {
    if (mode) return true
    return (
      Math.abs(data[4 * a] - data[4 * b]) +
        Math.abs(data[4 * a + 1] - data[4 * b + 1]) +
        Math.abs(data[4 * a + 2] - data[4 * b + 2]) <
      distance
    )
  }
  for (let start = 0; start < occupied.length; start++) {
    if (occupied[start] || data[start * 4 + 3] < alpha) continue
    let left = width,
      top = height,
      right = 0,
      bottom = 0
    let count = 1
    queue[0] = start
    occupied[start] = 1
    for (let n = 0; n < count; n++) {
      const at = queue[n]
      const x = at % width
      const y = Math.floor(at / width)
      left = Math.min(left, x)
      top = Math.min(top, y)
      right = Math.max(right, x + 1)
      bottom = Math.max(bottom, y + 1)
      for (const other of [x ? at - 1 : -1, x + 1 < width ? at + 1 : -1, at - width, at + width]) {
        if (
          other < 0 ||
          other >= occupied.length ||
          occupied[other] ||
          !close(other, at) ||
          !close(other, start)
        )
          continue
        occupied[other] = 1
        queue[count++] = other
      }
    }
    const w = right - left,
      h = bottom - top
    if (
      w < width * 0.095 ||
      h < height * 0.062 ||
      w * h > width * height * 0.76 ||
      count < w * h * 0.48
    )
      continue
    if (islands && (w > width * 0.46 || h > height * 0.46 || Math.min(w, h) / Math.max(w, h) < 0.7))
      continue
    const header = top < height * 0.055 && w > width * 0.54 && h < height * 0.2
    areas.push({
      role: header ? 'header' : h < height * 0.193 && w < width * 0.37 ? 'metric' : 'plot',
      x: Math.round((left * 1000) / width),
      y: Math.round((top * 1000) / height),
      w: Math.floor((w * 1000) / width),
      h: Math.floor((h * 1000) / height)
    })
  }
  if (islands) return areas.slice(0, 24)
  const bySize = areas.sort((a, b) => b.w * b.h - a.w * a.h)
  const independent = bySize.filter(
    (p, index) =>
      !bySize
        .slice(0, index)
        .some(
          b =>
            Math.max(0, Math.min(p.x + p.w, b.x + b.w) - Math.max(p.x, b.x)) *
              Math.max(0, Math.min(p.y + p.h, b.y + b.h) - Math.max(p.y, b.y)) >
            p.w * p.h * 0.42
        )
  )
  const coverage = independent.reduce((sum, box) => sum + box.w * box.h, 0)
  if (cards) {
    const metrics = independent.filter(
      b => b.role === 'metric' && b.y >= 32 && b.y < 390 && b.w >= 106
    )
    const aligned = metrics
      .map(b => metrics.filter(m => Math.abs(m.y - b.y) < 14 && Math.abs(m.h - b.h) < 16))
      .sort((a, b) => b.length - a.length)[0]
    return aligned?.length >= 3 ? aligned.sort((a, b) => a.x - b.x) : []
  }
  if (coverage < 220000 || independent.length < 3) return []
  return independent.slice(0, 32).sort((a, b) => (Math.abs(a.y - b.y) > 10 ? a.y - b.y : a.x - b.x))
}

// Glass panels on a continuous background have almost no fill boundary.
// Accept repeated rails only with matching edges on BOTH sides of the page.
function rails({ width, height, data }: ImageData): ReferenceBox[] {
  const lines: Bounds[] = []
  for (let y = Math.round(height * 0.065); y < height * 0.85; y++) {
    let start = -1,
      end = 0,
      count = 0
    for (let x = 0; x < width; x++) {
      const a = (y * width + x - width) * 4
      let gradient = 0
      for (let i = a; i < a + 3; i++) gradient += Math.abs(data[i] - data[i + width * 8])
      if (gradient > 54 && data[a + 3] >= 148) {
        if (start === -1) start = x
        end = x + 1
        count++
      }
      if (start === -1 || (x - end < width * 0.017 && x !== width - 1)) continue
      const length = end - start
      if (length > width * 0.15 && length < width * 0.36 && count / length > 0.64) {
        lines.push({ x: start, y, w: length })
      }
      start = -1
      count = 0
    }
  }
  const pairs = lines
    .filter(l => l.x < width * 0.095)
    .flatMap(l => {
      const other = lines.find(
        r =>
          r.x + r.w > width * 0.9 &&
          Math.abs(l.y - r.y) < height * 0.012 &&
          Math.abs(l.w - r.w) < width * 0.055
      )
      return other ? [{ l, r: other }] : []
    })
  const rows: typeof pairs = []
  for (const pair of pairs) {
    if (
      !rows.length ||
      (pair.l.y - rows[rows.length - 1].l.y > height * 0.165 &&
        Math.abs(pair.l.x - rows[0].l.x) < width * 0.033 &&
        Math.abs(pair.r.x - rows[0].r.x) < width * 0.033)
    )
      rows.push(pair)
  }
  if (rows.length < 3 || rows[0].l.y > height * 0.23 || rows[rows.length - 1].l.y < height * 0.58)
    return []
  const first = rows[0]
  const scale = (v: number) => Math.round((v * 1000) / width)
  const left = Math.max(4, scale(first.l.x))
  const right = scale(first.r.x)
  const span = Math.min(scale(first.l.w), scale(first.r.w), 1000 - right)
  const tops = rows.map(({ l }) => Math.round((l.y * 1000) / height) - 29)
  const y = tops[0]
  if (right - left - span < 255 || span < 150) return []
  const regions: ReferenceBox[] = [
    { role: 'feature', x: left + span + 12, y, w: right - left - span - 24, h: 982 - y }
  ]
  for (const [i, top] of tops.entries()) {
    for (const x of [left, right])
      regions.push({ role: 'plot', x, y: top, w: span, h: (tops[i + 1] ?? 992) - top - 10 })
  }
  return regions
}
type Bounds = Pick<ReferenceBox, 'x' | 'y' | 'w'>

function measure(image: ImageData) {
  if (Math.min(image.width, image.height) < 64) return []
  const fill = panels(image, 26)
  const area = (boxes: ReferenceBox[]) => boxes.reduce((sum, b) => sum + b.w * b.h, 0)
  const cards = panels(image, 0, 'cards')
  if (area(fill) > 625000 && !cards.length) return fill
  if (!fill.length && !cards.length) {
    const columns = rails(image)
    if (columns.length) return columns
  }
  // A light surface with a thin gutter needs a smaller colour distance.
  const options = [fill, panels(image, 14), panels(image, 9)]
  const best = options.sort((a, b) => area(b) - area(a))[0]
  if (!cards.length) return best
  const row = cards[0]
  const below = best.filter(
    b =>
      b.role === 'header' ||
      ((b.role !== 'metric' || b.y >= row.y + row.h - 10) &&
        !cards.some(
          c =>
            Math.min(b.x + b.w, c.x + c.w) - Math.max(b.x, c.x) > 24 &&
            Math.min(b.y + b.h, c.y + c.h) - Math.max(b.y, c.y) > 15
        ))
  )
  return [...cards, ...below].slice(0, 32)
}

export function measurePixels(image: ImageData, structural: boolean): ReferenceBox[] {
  if (!structural) return measure(image)
  const frames = structuralFrames(image).map(frame => ({
    ...frame,
    role: 'feature' as const,
    type: 'section'
  }))
  if (frames.length) return frames
  const { width, height, data } = image
  const gray = new Uint8Array(width * height)
  for (let i = 0; i < gray.length; i++)
    gray[i] = Math.round(data[4 * i] * 0.28 + data[4 * i + 1] * 0.58 + data[4 * i + 2] * 0.14)
  const headings = repeatedHeadings(gray, width, height)
  if (headings.length) return headings
  const rings = medallions(gray, width, height)
  if (rings.length >= 3) return rings
  const cells = framedCells(gray, width, height)
  return [...rings, ...(cells.length ? cells : projectedCells(gray, width, height))]
}
