import type { ReferenceBox } from '@/api/visualization/authoringTypes'

type Cut = { at: number; score: number; strength: number }

// Look for aligned empty lanes between groups of marks or long consistent
// transitions between surfaces. Individual bars and labels are poor dividers.
function cuts(
  gray: Uint8Array,
  w: number,
  h: number,
  columns: boolean,
  start: number,
  end: number
) {
  const across = columns ? 1 : w,
    along = columns ? w : 1,
    n = columns ? w : h
  const lines = Array.from({ length: n }, () => ({ ink: 0, edge: 0 }))
  for (let i = 2; i < n - 2; i++) {
    let ink = 0,
      up = 0,
      down = 0
    for (let j = start; j < end; j++) {
      const k = i * across + j * along
      const delta = gray[k - across] - gray[k + across]
      const lateral = gray[k - along] - gray[k + along]
      if (Math.max(Math.abs(delta), Math.abs(lateral)) >= 23) ink++
      if (Math.abs(lateral) > 9) continue
      if (delta >= 6) up++
      if (delta <= -6) down++
    }
    lines[i] = { ink: ink / (end - start), edge: Math.max(up, down) / (end - start) }
  }
  const sum = [0]
  for (const t of lines) sum.push(sum[sum.length - 1] + t.ink)
  const mean = (a: number, b: number) => (sum[b] - sum[a]) / (b - a)
  const radius = Math.max(2, Math.round(n * 0.004)),
    reach = Math.round(n * 0.065)
  const candidates: Cut[] = []
  for (let i = reach; i < n - reach; i++) {
    const before = mean(i - reach, i - radius)
    const after = mean(i + radius, i + reach)
    const surround = Math.min(before, after)
    const local = mean(i - radius, i + radius + 1)
    const lane = mean(i - 2 * radius, i + 2 * radius + 1)
    const quiet = Math.max(0, (surround - 0.7 * local - 0.3 * lane) / Math.max(0.044, surround))
    const strength = lines[i].edge
    const score = Math.max(
      quiet * (0.65 + Math.min(0.55, surround * 4)),
      (strength - local * 0.35) * 2.2
    )
    if (score > 0.56) candidates.push({ at: i / n, score, strength })
  }
  const peaks: Cut[] = []
  for (const cut of candidates.sort((a, b) => b.score - a.score)) {
    if (!peaks.some(p => Math.abs(p.at - cut.at) < 0.058)) peaks.push(cut)
  }
  return peaks
}
// A smooth image, a single outline or a ruled background can contain
// excellent seams without any independent headings or readings.
function hasDetail(gray: Uint8Array, w: number, h: number) {
  const tones = new Uint32Array(32)
  let strokes = 0
  for (let y = 2; y < h - 2; y++)
    for (let x = 2; x < w - 2; x++) {
      const k = y * w + x
      tones[gray[k] >> 3]++
      if (Math.abs(gray[k - 1] - gray[k + 1]) > 24 && Math.abs(gray[k - w] - gray[k + w]) > 24)
        strokes++
    }
  const total = w * h
  return (
    strokes > total * 0.006 &&
    strokes < total * 0.21 &&
    tones.filter(t => t > total * 0.0003).length >= 9
  )
}

// A light card can blend into its neighbour except for a few pixels
// along their shared border. Require several evenly spaced vertical edges,
// a common footer and two separate lines of text inside the repeated cells.
function readingStrip(
  gray: Uint8Array,
  w: number,
  h: number,
  left: number,
  right: number,
  top: number,
  mark: Cut
) {
  const y = Math.ceil((top + 0.009) * h),
    end = Math.floor((mark.at - 0.009) * h)
  if (end - y < 13 || mark.strength < 0.66) return []
  const cutsX = cuts(gray, w, h, true, y, end).filter(
    c => c.strength > 0.42 && c.at > left + 0.067 && c.at < right - 0.067
  )
  if (cutsX.length < 2 || cutsX.length > 7) return []
  const edges = [left, ...cutsX.map(p => p.at).sort((a, b) => a - b), right]
  const span = (right - left) / (edges.length - 1)
  if (span < 0.09 || span > 0.255) return []
  const result: ReferenceBox[] = []
  let clear = 0
  for (let i = 0; i < edges.length - 1; i++) {
    const start = edges[i],
      size = edges[i + 1] - start
    if (Math.abs(size - span) > span * 0.15) return []
    const a = Math.ceil((start + size * 0.15) * w),
      b = Math.floor((start + size * 0.85) * w)
    let first = -1,
      last = -1,
      lines = 0
    for (let j = y; j < end; j++) {
      let marks = 0
      for (let x = a; x < b; x++)
        if (Math.abs(gray[j * w + x - 1] - gray[j * w + x + 1]) > 23) marks++
      if (marks < (b - a) * 0.035) continue
      if (first < 0) first = j
      if (last < 0 || j - last > Math.max(2, (end - y) * 0.12)) lines++
      last = j
    }
    if (lines === 2 && last - first > (end - y) * 0.42) clear++
    result.push({
      role: 'metric',
      type: 'partition',
      x: Math.round(start * 1000) + 5,
      w: Math.floor(size * 1000) - 10,
      y: Math.round(top * 1000) + 5,
      h: Math.floor((mark.at - top) * 1000) - 10
    })
  }
  return clear >= result.length * 0.75 ? result : []
}

export function projectedCells(gray: Uint8Array, w: number, h: number): ReferenceBox[] {
  if (w < 320 || h < 180 || !hasDetail(gray, w, h)) return []
  const rows = (a: number, b: number) =>
    cuts(gray, w, h, false, Math.max(2, Math.round(a * w)), Math.min(w - 2, Math.round(b * w)))
  const title = rows(0.025, 0.975).find(p => p.at < 0.155)
  const top = title?.at ?? 0.035
  const vertical = cuts(gray, w, h, true, Math.ceil(h * top), Math.floor(h * 0.965))
  const columns = vertical.filter(p => p.at > 0.15 && p.at < 0.85)
  const pairs = columns
    .filter(a => a.at < 0.49)
    .flatMap(a =>
      columns
        .filter(
          b =>
            b.at > 0.54 &&
            b.at - a.at > 0.19 &&
            b.at - a.at < 0.65 &&
            Math.min(a.score, b.score) * 2 > Math.max(a.score, b.score)
        )
        .map(b => ({ a, b, score: a.score + b.score - Math.abs(a.at + b.at - 1) * 1.5 }))
    )
  const twin = pairs.sort((a, b) => b.score - a.score)[0]
  const single = columns.find(p => p.at > 0.255 && p.at < 0.745)
  const split =
    twin && (!single || twin.score > single.score * 1.15)
      ? [twin.a, twin.b]
      : single
      ? [single]
      : []
  if (!split.length) return []
  const boundaries = [0.012, ...split.map(b => b.at), 0.988]
  const cells: ReferenceBox[] = []
  let evidence = 0
  for (let i = 0; i < boundaries.length - 1; i++) {
    const left = boundaries[i],
      right = boundaries[i + 1]
    const broad = right - left > 0.38
    const lines = rows(left + 0.008, right - 0.008)
    const edge =
      broad && lines.find(p => p.at > top + 0.08 && p.at < top + 0.19 && p.strength > 0.66)
    const cards = edge ? readingStrip(gray, w, h, left, right, top, edge) : []
    const begin = cards.length && edge ? edge.at : top
    cells.push(...cards)
    const features = lines.filter(p => p.at > begin + 0.18 && p.at < 0.807)
    const chosen: Cut[] = []
    for (const p of features) {
      if (chosen.some(b => Math.abs(b.at - p.at) < 0.213)) continue
      if (broad && p.at > 0.36 && p.at < 0.55 && p.strength < 0.45) continue
      chosen.push(p)
      if (chosen.length >= (broad ? 1 : 2)) break
    }
    evidence += chosen.length
    const dividers = [begin, ...chosen.map(b => b.at).sort((a, b) => a - b), 0.978]
    for (let j = 0; j < dividers.length - 1; j++) {
      const size = dividers[j + 1] - dividers[j]
      cells.push({
        x: Math.round(left * 1000) + 5,
        w: Math.floor((right - left) * 1000) - 10,
        y: Math.round(dividers[j] * 1000) + 5,
        h: Math.floor(size * 1000) - 10,
        role: broad && size > 0.43 ? 'feature' : 'plot',
        type: 'partition'
      })
    }
  }
  return evidence >= 2 ? cells : []
}
