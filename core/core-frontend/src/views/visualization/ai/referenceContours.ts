import { right, type Bounds } from './referenceZones'

interface Ring {
  x: number
  y: number
  radius: number
  score: number
}

// A complete annulus has radial contrast on both sides of the curve.
// Logos, a partial arc and the corners of a tile are weaker observations.
function rings(gray: Uint8Array, w: number, h: number, frame: Bounds) {
  const rays = Array.from({ length: 32 }, (_, i) => [
    Math.cos((i * Math.PI) / 16),
    Math.sin((i * Math.PI) / 16)
  ])
  const found: Ring[] = []
  const from = Math.round((frame.x * w) / 1000),
    end = Math.round((right(frame) * w) / 1000)
  for (let radius = 8; radius <= Math.min(h * 0.11, (end - from) * 0.26); radius++) {
    const steps = [-4, -2, 0, 2, 4].map(d =>
      rays.map(([a, b]) => Math.round(a * (radius + d)) + w * Math.round(b * (radius + d)))
    )
    for (let y = Math.max(radius + 4, Math.round((h * frame.y) / 1000)); y < h * 0.7; y++) {
      for (let x = Math.max(from + 4, radius + 4); x < Math.min(end - 4, w - radius - 4); x++) {
        const center = y * w + x
        let hits = 0,
          total = 0
        for (let j = 0; j < rays.length; j++) {
          const high = Math.max(
            gray[center + steps[1][j]],
            gray[center + steps[2][j]],
            gray[center + steps[3][j]]
          )
          const low = Math.min(gray[center + steps[0][j]], gray[center + steps[4][j]])
          if (high - low > 23) hits++
          total += Math.min(92, high - low)
          if (j === 12 && hits < 9) break
        }
        if (hits >= 26 && total > 1216)
          found.push({ x, y, radius, score: hits * 2 + total / rays.length })
        if (found.length > 3600) return []
      }
    }
  }
  const selected: Ring[] = []
  for (const c of found.sort((a, b) => b.score - a.score || b.radius - a.radius)) {
    if (!selected.some(k => Math.hypot(k.x - c.x, k.y - c.y) < (k.radius + c.radius) * 0.87))
      selected.push(c)
    if (selected.length >= 20) break
  }
  return selected
}

// Look for multiple thin strokes with a shared left boundary, varying
// lengths and regular gaps. A highlighted table header is only one stroke.
function bars(gray: Uint8Array, w: number, h: number, frame: Bounds) {
  const left = Math.ceil((frame.x * w) / 1000),
    end = Math.floor((right(frame) * w) / 1000)
  const lines = new Map<number, { y: number; span: number }[]>()
  for (let y = Math.floor(h * 0.31); y < h * 0.82; y++) {
    for (let x = left + 3; x < end - 6; x++) {
      const k = y * w + x
      if (gray[k] - gray[k - 2] < 28 || gray[k] < 72) continue
      let span = 0
      while (x + span < end && gray[k + span] > gray[k - 2] + 23) span++
      if (span < 5) continue
      const group = lines.get(x - 1) ?? lines.get(x) ?? lines.get(x + 1) ?? []
      if (!group.length || y - group.at(-1)!.y >= 5) group.push({ y, span })
      lines.set(x, group)
      x += span
    }
  }
  // Decorative rules and captions can cross the same baseline as a
  // histogram. Find the longest periodic run within the observations.
  let best: { y: number; strength: number } | undefined
  for (const samples of new Set(lines.values())) {
    for (let from = 0; from <= samples.length - 4; from++) {
      const step = samples[from + 1].y - samples[from].y
      if (step > h * 0.085) continue
      const group = samples.slice(from, from + 2)
      for (const next of samples.slice(from + 2)) {
        if (Math.abs(next.y - group.at(-1)!.y - step) > 2) break
        group.push(next)
      }
      if (group.length < 4) continue
      const spans = group.map(b => b.span)
      const high = Math.max(...spans)
      const spread = high - Math.min(...spans)
      if (high < (end - left) * 0.21 || spread < 8) continue
      const strength = group.length + spread / (end - left)
      if (!best || best.strength < strength)
        best = { strength, y: Math.round(((group[0].y + group.at(-1)!.y) * 500) / h) }
    }
  }
  return best?.y
}

// Count separated islands of bright type in a band. A rectangular KPI
// need not have a ring. Require independent marks on several scan lines
// in each column so that a banner or a single bright stroke is not a row.
function typeColumns(
  gray: Uint8Array,
  w: number,
  h: number,
  frame: Bounds,
  top: number,
  bottom: number,
  contrast: number
) {
  const start = Math.ceil((frame.x * w) / 1000) + 3
  const span = Math.floor((frame.w * w) / 1000) - 6
  const signals = Array<number>(span).fill(0)
  for (let y = Math.round(top * h); y < Math.round(bottom * h); y++) {
    const line = gray.subarray(y * w + start, y * w + start + span)
    const median = line.slice().sort()[Math.floor(span / 2)]
    for (let i = 0; i < span; i++) if (line[i] > median + contrast) signals[i]++
  }
  const groups: number[][] = []
  for (let x = 0; x < span; x++) {
    if (signals[x] < 2) continue
    const group = groups.at(-1)
    if (!group || x - group.at(-1)! > span * 0.067) groups.push([x])
    else group.push(x)
  }
  const columns = groups.filter(g => g.length >= span * 0.105)
  const widths = columns.map(c => c.at(-1)! - c[0] + 1)
  if (columns.length < 2 || columns.length > 4 || Math.max(...widths) > Math.min(...widths) * 2.6)
    return
  const centers = columns.map(c => (c[0] + c.at(-1)!) / 2)
  if (centers.some((v, i) => Math.abs((v / span) * columns.length - i - 0.5) > 0.31)) return
  return columns.length
}

// Repeated rows with marks in at least three independent columns supply
// evidence for a detail panel even without a reading model. A single title,
// a vertical bar plot or a continuous gradient does not supply that evidence.
function tableMarks(gray: Uint8Array, w: number, h: number, frame: Bounds, count = 3) {
  const start = Math.max(0, Math.round((w * frame.x) / 1000))
  const end = Math.min(w, Math.round((w * right(frame)) / 1000))
  const from = Math.max(0, Math.floor((h * frame.y) / 1000)),
    last = Math.min(h, Math.round((h * (frame.y + frame.h)) / 1000))
  const maxima: number[] = []
  for (let y = from; y < last; y++) {
    const line = gray.subarray(y * w + start, y * w + end)
    const mid = line.slice().sort()[Math.floor(line.length / 2)]
    let gaps = 0,
      prev = -100,
      occupied = 0,
      first = -1
    for (let x = 0; x < line.length; x++) {
      if (Math.abs(line[x] - mid) < 26) continue
      if (first < 0) first = x
      if (x - prev > Math.max(4, line.length / 20)) gaps++
      prev = x
      occupied++
    }
    if (
      gaps >= 3 &&
      prev - first >= line.length * 0.51 &&
      occupied < line.length * 0.43 &&
      (!maxima.length || y - maxima.at(-1)! > 4)
    )
      maxima.push(y)
  }
  // Noise and a word cloud produce irregular text baselines.
  for (let i = count - 1; i < maxima.length; i++) {
    const strip = maxima.slice(i - count + 1, i + 1)
    const step = (strip.at(-1)! - strip[0]) / (count - 1)
    if (step >= 6 && strip.every((v, j) => Math.abs(v - strip[0] - j * step) <= 1.7)) return true
  }
  return false
}

// A dark mast may have no enclosing box. Look for several bright lines on
// both flanks interrupted by the title. Exclude continuous panel borders.
function pairedRules(gray: Uint8Array, w: number, h: number, band: Bounds) {
  const top = Math.max(1, Math.round(((band.y + 8) * h) / 1000))
  const bottom = Math.min(h - 1, Math.ceil(((band.y + band.h) * h) / 1000))
  let count = 0,
    first = -1,
    dark = 0
  for (let y = top; y < bottom; y++) {
    let pairs = 0,
      middle = 0
    const bright = (i: number) => gray[i] >= 54 && Math.abs(gray[i] - gray[i - w]) >= 10
    for (let x = Math.floor(w * 0.055); x < w * 0.48; x++) {
      const i = y * w + x
      if (x > w * 0.35) {
        if (bright(i)) middle++
      } else {
        if (gray[i] < 64) dark++
        if (bright(i) && bright((y + 1) * w - 1 - x)) pairs++
      }
    }
    if (pairs > w * 0.068 && middle < w * 0.065) {
      if (first < 0) first = y
      if (y - first >= 2) count++
    }
  }
  return count >= 1 && dark > w * (bottom - top) * 0.16
}

export function railFeatures(picture: HTMLCanvasElement) {
  const sample = document.createElement('canvas')
  const w = (sample.width = 480),
    h = (sample.height = Math.round((w * picture.height) / picture.width))
  const ctx = sample.getContext('2d')!
  ctx.drawImage(picture, 0, 0, w, h)
  const { data } = ctx.getImageData(0, 0, w, h)
  const gray = new Uint8Array(w * h)
  for (let i = 0; i < gray.length; i++)
    gray[i] = Math.round((2 * data[i * 4] + 5 * data[i * 4 + 1] + 3 * data[i * 4 + 2]) / 10)
  return {
    detail: (frame: Bounds, count = 3) => tableMarks(gray, w, h, frame, count),
    readings: (frame: Bounds, end: number) => readingRows(gray, w, h, frame, end),
    paired: (frame: Bounds) => pairedRules(gray, w, h, frame),
    caps: (frame: Bounds) => titleCaps(gray, w, h, frame),
    side(frame: Bounds) {
      const shapes = rings(gray, w, h, frame)
      const high = shapes.filter(c => c.y < h * 0.36)
      const badges = high.filter(c => c.score >= 133)
      const donut = shapes.find(c => c.score >= 133 && c.y > h * 0.36 && c.radius >= h * 0.043)
      const rows: { x: number; y: number }[][] = []
      for (const c of high.filter(c => c.score >= 108).sort((a, b) => a.y - b.y)) {
        const row = rows.find(r => Math.abs(r[0].y - c.y) < h * 0.052)
        if (!row) rows.push([c])
        else if (row.every(other => Math.abs(other.x - c.x) > ((w * frame.w) / 1000) * 0.17))
          row.push(c)
      }
      const bands = rows.filter(r => r.length >= 2 && r.length <= 4)
      const sizes = bands.map(r => r.length)
      if (badges.length < 2 && bands[0]?.[0].y > h * 0.23) {
        const start = Math.max(frame.y / 1000 + 0.018, 0.091)
        const stop = bands[0][0].y / h - 0.11
        const candidates = [24, 32, 40, 48, 56].map(contrast =>
          typeColumns(gray, w, h, frame, start, stop, contrast)
        )
        const n =
          candidates.find(value => value && candidates.filter(v => v === value).length >= 2) ??
          candidates.find(Boolean)
        if (n) sizes.unshift(n)
      }
      const rank = bars(gray, w, h, frame)
      return {
        badges: badges.length,
        rows: sizes,
        donut: donut && Math.round((donut.y * 1000) / h),
        rank: rank && (!donut || Math.abs(rank - (donut.y * 1000) / h) > 153) ? rank : undefined
      }
    }
  }
}

// Only count substantial value bands above the first measured plot.
// Tick labels and separator strokes are too short to qualify. Require a
// consistent column count at different contrast levels before splitting.
function readingRows(gray: Uint8Array, w: number, h: number, frame: Bounds, end: number) {
  const left = Math.round((w * (frame.x + frame.w * 0.048)) / 1000)
  const last = Math.round((w * (right(frame) - frame.w * 0.048)) / 1000)
  const start = Math.round(((frame.y + Math.min(76, frame.h * 0.16)) * h) / 1000)
  const bands: number[][] = []
  for (let y = start; y < Math.floor((end * h) / 1000); y++) {
    const line = gray.slice(y * w + left, y * w + last)
    const mid = line.slice().sort()[line.length >> 1]
    if (line.filter(l => l > mid + 36).length < line.length * 0.07) continue
    const previous = bands.at(-1)
    if (previous && y - previous.at(-1)! <= 2) previous.push(y)
    else bands.push([y])
  }
  return bands
    .filter(b => b.length >= h * 0.022 && b.length < h * 0.083)
    .slice(0, 3)
    .map(b => {
      const votes = [23, 30, 36, 46, 58].map(c =>
        typeColumns(gray, w, h, frame, b[0] / h, (b.at(-1)! + 1) / h, c)
      )
      return votes.find(v => v && votes.filter(n => n === v).length >= 3) ?? 1
    })
}

// Paired bright ornamental end caps at the same height on *several*
// headings are useful even when no colour or motif was named by a model.
function titleCaps(gray: Uint8Array, w: number, h: number, frame: Bounds) {
  const edge = Math.round((w * frame.x) / 1000)
  const span = Math.floor((w * frame.w) / 1000)
  const first = Math.ceil(((frame.y + 8) * h) / 1000)
  const last = Math.min(h, Math.floor(((frame.y + Math.min(73, frame.h * 0.15)) * h) / 1000))
  let votes = 0
  for (let y = first; y < last; y++) {
    const line = gray.slice(y * w + edge, y * w + edge + span)
    const mid = line.slice().sort()[span >> 1]
    let hits = 0
    for (let x = Math.round(span * 0.04); x < span * 0.21; x++) {
      const mate = span - x - 1
      if (line[x] > mid + 61 && Math.max(line[mate - 1], line[mate], line[mate + 1]) > mid + 61)
        hits++
    }
    if (hits >= Math.max(2, span * 0.019)) votes++
  }
  return votes >= Math.max(3, (last - first) * 0.22)
}
