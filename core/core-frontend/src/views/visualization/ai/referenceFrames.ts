import type { ReferenceBox } from '@/api/visualization/authoringTypes'
import { area, bottom, envelope, intersection, right, type Bounds } from './referenceZones'

type Rule = { x: number; end: number; y: number }

// Glass panels may have no continuous fill. Look for the same fine stroke on
// four sides, even if a decoration or small caption interrupts it briefly.
function rules(gray: Uint8Array, w: number, h: number, sign: number) {
  const result: Rule[] = []
  for (let y = 2; y < h - 2; y++) {
    let x = -1,
      end = 0,
      n = 0
    for (let j = 0; j < w; j++) {
      const i = y * w + j
      if (sign * (gray[i] - gray[i - 2 * w]) >= 8 && sign * (gray[i] - gray[i + 2 * w]) >= 8) {
        if (x < 0) x = j
        end = j + 1
        n++
      }
      if (x < 0 || (j - end < 3 && j < w - 1)) continue
      if (end - x >= w * 0.05 && n >= (end - x) * 0.72) result.push({ x, end, y })
      x = -1
      n = 0
    }
    if (result.length > 256) return []
  }
  return result
}

function measuredPanels(lines: Rule[], gray: Uint8Array, w: number, h: number, sign: number) {
  const side = (edge: number, top: number, end: number) => {
    for (let x = Math.max(2, edge - 3); x <= Math.min(w - 3, edge + 3); x++) {
      let n = 0
      const span = end - top
      for (let y = top; y < end; y++) {
        const i = y * w + x
        if (sign * (gray[i] - gray[i - 2]) >= 8 && sign * (gray[i] - gray[i + 2]) >= 8) n++
        if (y === top + Math.floor(span * 0.15) && n < span * 0.06) break
      }
      if (n >= span * 0.68) return true
    }
    return false
  }
  const boxes: Bounds[] = []
  for (const a of lines) {
    const b = lines.find(
      b =>
        b.y - a.y > h * 0.04 &&
        Math.abs(a.x - b.x) < w * 0.007 &&
        Math.abs(a.end - b.end) < w * 0.007 &&
        side(a.x, a.y, b.y) &&
        side(a.end - 1, a.y, b.y)
    )
    if (!b) continue
    const box = { x: a.x, y: a.y, w: a.end - a.x, h: b.y - a.y }
    if (!boxes.some(v => intersection(v, box) > area(box) * 0.1)) boxes.push(box)
  }
  const panels = boxes.filter(b => b.w > w * 0.12 && b.h > h * 0.12)
  if (
    panels.length < 3 ||
    panels.length > 24 ||
    panels.reduce((s, b) => s + area(b), 0) < w * h * 0.37
  )
    return
  // A table grid shares lines. Require separate aligned panels in two directions.
  if (
    !panels.some(a => panels.some(b => Math.abs(a.y - b.y) < 5 && b.x - right(a) >= 3)) ||
    !panels.some(a => panels.some(b => Math.abs(a.x - b.x) < 5 && b.y - bottom(a) >= 3))
  )
    return
  // A section title sometimes obscures just the upper edge. Its parallel
  // peer supplies the height only if the other three edges also agree.
  for (const edge of lines) {
    const peer = panels.find(
      b => Math.abs(bottom(b) - edge.y) < 3 && Math.abs(b.w - (edge.end - edge.x)) < 4
    )
    if (!peer || edge.end - edge.x < w * 0.12) continue
    const box = { ...peer, x: edge.x, w: edge.end - edge.x }
    if (
      !panels.some(b => intersection(b, box)) &&
      side(box.x, box.y, edge.y) &&
      side(edge.end - 1, box.y, edge.y)
    )
      panels.push(box)
  }
  return { panels, boxes }
}

function readingStrip(lines: Rule[], boxes: Bounds[], top: number, w: number, h: number) {
  const candidates = boxes.filter(b => bottom(b) < top && b.h < h * 0.18)
  const row = candidates
    .map(b =>
      candidates.filter(
        c => Math.abs(c.y - b.y) < 3 && Math.abs(c.h - b.h) < 4 && Math.abs(c.w - b.w) < b.w * 0.2
      )
    )
    .sort((a, b) => b.length - a.length)[0]
  const cards: Bounds[] = []
  if (row?.length >= 3) {
    const a = row[0]
    // A gradient can hide the bottom stroke of some peers. Accept their
    // matching top edges only when at least half the cards have complete frames.
    for (const b of lines) {
      if (Math.abs(b.y - a.y) > 2 || Math.abs(b.end - b.x - a.w) > a.w * 0.2) continue
      const next = { x: b.x, y: a.y, w: b.end - b.x, h: a.h }
      if (!cards.some(c => intersection(c, next))) cards.push(next)
    }
    if (
      !cards.length ||
      cards.length > row.length * 2 ||
      cards.length > 16 ||
      envelope(cards).w < w * 0.58
    )
      cards.length = 0
  }
  return cards
}

function subjectPanel(gray: Uint8Array, w: number, h: number, panels: Bounds[]) {
  const all = envelope(panels)
  // A map or illustration can be borderless. Require measured neighbours
  // on two sides plus visible detail, never fill a blank margin.
  const subject = panels
    .map(b => ({ x: b.x, y: all.y, w: b.w, h: b.y - all.y }))
    .filter(
      b =>
        b.w > w * 0.25 && b.h > h * 0.32 && !panels.some(p => intersection(b, p) > area(b) * 0.015)
    )
    .find(b =>
      panels.some(
        p =>
          Math.abs(p.y - b.y) < 4 &&
          Math.min(Math.abs(right(b) - p.x), Math.abs(right(p) - b.x)) < w * 0.04
      )
    )
  if (subject) {
    let detail = 0
    for (let y = subject.y; y < bottom(subject); y += 2)
      for (let x = subject.x + 2; x < right(subject); x += 2)
        if (Math.abs(gray[y * w + x] - gray[y * w + x - 2]) > 14) detail++
    if (detail > area(subject) * 0.005) {
      const baseline = Math.max(...panels.map(bottom).filter(y => y <= bottom(subject)))
      if (bottom(subject) - baseline < h * 0.085) subject.h = baseline - subject.y
      return subject
    }
  }
}

function rectangles(gray: Uint8Array, w: number, h: number, sign: number) {
  const lines = rules(gray, w, h, sign)
  const measured = measuredPanels(lines, gray, w, h, sign)
  if (!measured) return []
  const { panels, boxes } = measured
  const cards = readingStrip(lines, boxes, Math.min(...panels.map(b => b.y)), w, h)
  const subject = subjectPanel(gray, w, h, panels)
  if (subject) panels.push(subject)
  if (panels.reduce((s, b) => s + area(b), 0) < w * h * 0.54) return []
  const all = [...cards, ...panels]
  if (all.length > 32) return []
  const cells: ReferenceBox[] = []
  for (const box of all) {
    const role = box === subject ? 'feature' : cards.includes(box) ? 'metric' : 'plot'
    // Attach a narrow title strip to its own panel. Do not join larger voids.
    const prev = Math.max(
      0,
      ...all.filter(p => bottom(p) <= box.y && right(p) > box.x && p.x < right(box)).map(bottom)
    )
    const y =
      prev > 0 && box.y - prev < h * 0.085 ? Math.min(box.y, prev + Math.ceil(h * 0.011)) : box.y
    cells.push({
      role,
      type: 'outline',
      x: Math.round((box.x * 1000) / w),
      w: Math.floor((box.w * 1000) / w),
      y: Math.round((y * 1000) / h),
      h: Math.floor(((bottom(box) - y) * 1000) / h)
    })
  }
  return cells
}

export function framedCells(gray: Uint8Array, width: number, height: number) {
  if (width < 320 || height < 180) return []
  const positive = rectangles(gray, width, height, 1)
  return positive.length ? positive : rectangles(gray, width, height, -1)
}
