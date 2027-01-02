import type { ReferenceBox } from '@/api/visualization/authoringTypes'
import type { Bounds } from './referenceZones'

type Stroke = Pick<Bounds, 'x' | 'w' | 'y'>

const endX = (s: Stroke) => s.x + s.w

// Some dark screens have no vertical seams. Their headings have a bright
// upper stroke and a lower shoulder starting where the first stroke ends.
// Require repetition both down each rail and across the page. An axis,
// table grid, single banner or bright line cannot establish a panel.
export function repeatedHeadings(gray: Uint8Array, w: number, h: number): ReferenceBox[] {
  if (w < 360 || h < 220) return []
  const lines: Stroke[] = []
  for (let y = Math.ceil(h * 0.055); y < h * 0.91; y++) {
    let start = -1,
      end = 0,
      count = 0
    for (let x = 0; x < w; x++) {
      const k = y * w + x
      if (gray[k] - gray[k - 2 * w] > 26) {
        if (start < 0) start = x
        end = x + 1
        count++
      }
      if (start < 0 || (x - end < w * 0.003 && x < w - 1)) continue
      const length = end - start
      if (length > w * 0.071 && length < w * 0.38 && count > length * 0.81)
        lines.push({ x: start, w: length, y })
      start = -1
      count = 0
    }
  }
  // Reject dense ruled surfaces before trying to pair candidate strokes.
  if (lines.length > Math.min(h, 640)) return []
  const caps: Stroke[] = []
  for (const a of lines) {
    if (caps.some(b => Math.abs(a.x - b.x) < w * 0.012 && a.y - b.y < h * 0.08)) continue
    const b = lines.find(
      s =>
        s.y - a.y >= h * 0.014 &&
        s.y - a.y <= h * 0.063 &&
        Math.abs(s.x - endX(a)) < w * 0.024 &&
        endX(s) - a.x > w * 0.183
    )
    if (b) caps.push({ ...a, w: endX(b) - a.x })
  }
  const close = (a: Stroke, b: Stroke) => Math.abs(a.y - b.y) < h * 0.018
  const left = caps.filter(
    a => a.x < w * 0.09 && caps.some(b => b.x > w * 0.57 && endX(b) > w * 0.91 && close(a, b))
  )
  if (left.length < 2 || left[0].y > h * 0.2 || left.at(-1)!.y < h * 0.56) return []
  const last = left.at(-1)!
  const rightSide = left.map(
    a => caps.find(b => b.x > w * 0.57 && endX(b) > w * 0.91 && close(a, b))!
  )
  for (const chain of [left, rightSide]) {
    if (
      chain.some(
        (r, i) =>
          Math.abs(r.x - chain[0].x) > w * 0.015 ||
          Math.abs(r.w - chain[0].w) > w * 0.03 ||
          (i && r.y - chain[i - 1].y < h * 0.15)
      )
    )
      return []
  }
  const mid = left.filter(a =>
    lines.some(
      r =>
        close(r, a) &&
        r.x >= endX(left[0]) &&
        r.x < endX(left[0]) + w * 0.06 &&
        r.w >= left[0].w * 0.41
    )
  )
  if (
    !mid.length ||
    !close(left[0], mid[0]) ||
    !close(last, mid.at(-1)!) ||
    left.length * 2 + mid.length > 8
  )
    return []
  const norm = (n: number) => Math.round(n * 1000)
  const x = norm(left[0].x / w)
  const end = norm(endX(left[0]) / w)
  const side = norm(rightSide[0].x / w)
  if (side - end < 305) return []
  const pitch = (last.y - left[0].y) / (left.length - 1)
  const base = norm(Math.min(0.992, (last.y + pitch) / h))
  if (pitch < h * 0.16 || base - norm(last.y / h) < 120) return []
  const cells = (series: Stroke[], x: number, edge: number) => {
    const starts = series.map(b => norm(b.y / h))
    return starts.map((y, i) => ({
      role: 'feature' as const,
      type: 'section',
      x,
      y,
      w: edge - x,
      h: (starts[i + 1] ?? base) - y - 10,
      measured: true,
      stepped: true
    }))
  }
  return [
    ...cells(left, x, end),
    ...cells(mid, end + 10, side - 10),
    ...cells(rightSide, side, norm(endX(rightSide[0]) / w))
  ]
}
