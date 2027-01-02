import type { DesignProfile, ReferenceBox, ReferenceRole } from '@/api/visualization/authoringTypes'
import { area, bottom, centerX, centerY, intersection, right, type Bounds } from './referenceZones'

export type Motif = 'filigree' | 'circuit' | 'soft' | 'minimal'
export interface RegionFrame extends Bounds {
  motif?: Motif
  primary?: Bounds
  peers?: number
  measured?: boolean
  stepped?: boolean
  plotSide?: 'left' | 'right'
  plain?: boolean
  radial?: boolean
  raised?: boolean
  focalY?: number
  tiled?: boolean
}

export interface BlueprintGroup {
  frame: RegionFrame
  rows: ReferenceBox[][]
  observed?: ReferenceBox[][]
  primary: boolean
}
export interface Blueprint {
  header?: ReferenceBox
  query?: ReferenceBox
  groups: BlueprintGroup[]
  motif: Motif
  // Reference positions are immutable. Review never replaces them with proposal coordinates.
  targets: ReferenceBox[]
}

const panels = ['section', 'filigree', 'circuit', 'soft']
const isFrame = (b: ReferenceBox) => b.role === 'feature' && panels.includes(b.type || '')
const range = (n: number) => Array.from({ length: n }, (_, i) => i)

function runs(values: number[], accepted: (v: number) => boolean, gap: number) {
  const result: number[][] = []
  values.forEach((value, index) => {
    if (!accepted(value)) return
    const prev = result.at(-1)
    if (prev && index - prev[prev.length - 1] <= gap) prev.push(index)
    else result.push([index])
  })
  return result
}

// Detect strokes which persist along a large part of the canvas. A single line
// at an axis or between two table rows is not evidence for a separate panel.
function edges(
  data: Uint8Array,
  w: number,
  h: number,
  alongY: boolean,
  start: number,
  end: number
) {
  const length = alongY ? h : w
  const step = alongY ? w : 1
  const coverage = range(length).map(i => {
    if (i < 2 || i >= length - 2) return 0
    let n = 0
    for (let j = start; j < end; j++) {
      const k = alongY ? i * w + j : j * w + i
      const brightness = data[k]
      if (
        Math.max(
          Math.abs(data[k - step * 2] - brightness),
          Math.abs(data[k + step * 2] - brightness)
        ) > 28
      )
        n++
    }
    return n / (end - start)
  })
  return runs(coverage, v => v >= (alongY ? 0.83 : 0.55), 4).map(g => {
    const best = g.reduce((a, b) => (coverage[a] >= coverage[b] ? a : b))
    return { at: Math.round((best * 1000) / length), strength: coverage[best] }
  })
}

export function structuralFrames(image: ImageData): RegionFrame[] {
  const { width, height, data } = image
  if (width < 240 || height < 150) return []
  const gray = new Uint8Array(width * height)
  for (let i = 0; i < gray.length; i++) {
    gray[i] = Math.round(0.28 * data[4 * i] + 0.58 * data[4 * i + 1] + 0.14 * data[4 * i + 2])
  }
  const sides = edges(gray, width, height, false, 0, height)
  const columns: Bounds[] = []
  for (let i = 1; i < sides.length; i++) {
    const x = sides[i - 1].at,
      w = sides[i].at - x
    if (w < 130 || w > 740) continue
    columns.push({ x, w, y: 0, h: 1000 })
  }
  if (columns.length < 2 || columns.reduce((n, b) => n + b.w, 0) < 760) return []
  const frames: RegionFrame[] = []
  for (const column of columns) {
    const start = Math.round((width * (column.x + 6)) / 1000)
    const end = Math.round((width * (right(column) - 6)) / 1000)
    const strokes = edges(gray, width, height, true, start, end)
    const foot = strokes.filter(e => e.at > 840).at(-1)
    const head = strokes
      .filter(e => e.at >= 34 && e.at <= 205)
      .sort((a, b) => b.strength - a.strength || a.at - b.at)[0]
    if (!foot || !head) return []
    const strong = strokes.filter(
      e => e.at >= head.at + 210 && e.at <= foot.at - 200 && e.strength > 0.95
    )
    let top = head.at
    for (const edge of [...strong, foot]) {
      if (edge.at - top < 180) continue
      const frame: RegionFrame = {
        x: column.x,
        y: top,
        w: column.w,
        h: edge.at - top,
        measured: true
      }
      frames.push(frame)
      top = edge.at
    }
  }
  return frames.length > 8 ? [] : frames
}

// A number has a band of high-contrast strokes, separated by gaps. This is
// supplementary evidence only. Solid fills, rules and table headers do not count.
function dominantText(picture: HTMLCanvasElement, b: Bounds) {
  const tile = cropRegion(picture, b)
  const { width: w, height: h } = tile
  const data = tile.getContext('2d')!.getImageData(0, 0, w, h).data
  const meters = range(h).map(y => {
    let transitions = 0,
      ink = 0,
      on = false
    for (let x = Math.round(w * 0.12); x < w * 0.88; x++) {
      const i = (y * w + x) * 4
      const high =
        data[i + 1] > 193 && data[i + 2] > 135 && data[i] + data[i + 1] + data[i + 2] > 571
      if (high !== on) transitions++
      if (high) ink++
      on = high
    }
    return transitions >= 7 && ink < w * 0.53 ? ink / w : 0
  })
  const bands = runs(meters, v => v > 0.092, 3).filter(
    g => g.length >= 0.035 * picture.height && g.length >= 0.11 * h
  )
  const widest = bands.sort((a, c) => c.length - a.length)[0]
  if (!widest) return
  const y = Math.round(b.y + (b.h * widest[0]) / h)
  const bandHeight = Math.round((b.h * (widest.at(-1)! - widest[0] + 1)) / h)
  return { x: b.x, y, w: b.w, h: bandHeight }
}

export function cropRegion(picture: HTMLCanvasElement, b: Bounds) {
  const tile = document.createElement('canvas')
  const sx = picture.width / 1000,
    sy = picture.height / 1000
  tile.width = Math.max(1, Math.round(b.w * sx))
  tile.height = Math.max(1, Math.round(b.h * sy))
  tile
    .getContext('2d')!
    .drawImage(picture, b.x * sx, b.y * sy, b.w * sx, b.h * sy, 0, 0, tile.width, tile.height)
  return tile
}

// Missing edge columns are expensive to fix after the data has been
// selected. Re-read only a wide unclaimed strip with repeated visible
// marks, never a solid margin, large header, or blank letterbox.
export function missedEdges(picture: HTMLCanvasElement, known: ReferenceBox[]) {
  const contents = leafRegions(known).filter(
    b => !['header', 'query', 'picture', 'label'].includes(b.role) && b.h >= 40
  )
  if (contents.length < 3) return []
  // A full-width KPI strip can hide a missing side column beneath it.
  const first = Math.min(...contents.map(b => b.y))
  const cards = contents.filter(b => b.role === 'metric' && Math.abs(b.y - first) <= 22)
  const strip =
    cards.length >= 3 &&
    Math.max(...cards.map(right)) - Math.min(...cards.map(b => b.x)) > 720 &&
    Math.max(...cards.map(bottom)) < 390
  const body = strip ? contents.filter(b => !cards.includes(b)) : contents
  if (body.length < 3) return []
  const x = Math.min(...body.map(b => b.x))
  const end = Math.max(...body.map(right))
  const y = Math.max(
    strip ? Math.max(...cards.map(bottom)) : 0,
    ...known.filter(b => b.role === 'header' && bottom(b) < 210).map(bottom)
  )
  const blanks = [
    { x: 0, w: x, y, h: 1000 - y },
    { x: end, w: 1000 - end, y, h: 1000 - y }
  ]
  return blanks.filter(box => {
    if (box.w < 152 || box.w > 452) return false
    const tile = cropRegion(picture, box)
    const { width, height } = tile
    const { data } = tile.getContext('2d')!.getImageData(0, 0, width, height)
    const counts = Array<number>(8).fill(0)
    for (let j = 0; j < height; j += 2) {
      let changes = 0
      for (let i = Math.floor(width * 0.07); i < width * 0.93; i += 2) {
        const k = 4 * (j * width + i)
        const delta = Math.max(
          Math.abs(data[k] - data[k + 8]),
          Math.abs(data[k + 1] - data[k + 9]),
          Math.abs(data[k + 2] - data[k + 10])
        )
        if (delta > 44 && data[k + 3] > 140) changes++
      }
      if (changes >= 6) counts[Math.floor((8 * j) / height)]++
    }
    return counts.filter(n => n >= 2).length >= 3
  })
}

// Use the crop for roles and vertical order. Each row needs an independent
// reading. Repeated number labels inside one row do not each create panels.
export function restoreEdge(known: ReferenceBox[], box: Bounds, detail: ReferenceBox[]) {
  const rows = makeRows(leafRegions(detail).filter(b => b.h >= 44 && b.w >= 160))
  if (rows.length < 2 || rows.length > 8 || known.length + rows.length > 40) return known
  const parts = rows.map(row => {
    const largest = [...row].sort((a, b) => area(b) - area(a))[0]
    const y = Math.min(...row.map(b => b.y))
    return { ...largest, x: 26, w: 948, y, h: Math.max(...row.map(bottom)) - y }
  })
  const found = projectRegions(parts, box)
  if (
    found.some(b =>
      known.some(
        other =>
          !['header', 'query', 'picture', 'label'].includes(other.role) &&
          intersection(b, other) > area(b) * 0.15
      )
    )
  )
    return known
  return [...known, ...found]
}

// A dominant rectangle can include smaller readings. Look for rows of
// high-contrast strokes, separated from continuous edges and colour fields.
// The two sides must form corresponding pairs and surround a central band.
export function readingBands(picture: HTMLCanvasElement, parent: ReferenceBox): ReferenceBox[] {
  const tile = cropRegion(picture, parent)
  const { width, height } = tile
  if (width < 200 || height < 130) return []
  const values = tile.getContext('2d')!.getImageData(0, 0, width, height).data
  const lum = (i: number) =>
    Math.round(values[i * 4] * 0.28 + values[i * 4 + 1] * 0.58 + values[i * 4 + 2] * 0.14)
  const median = range(111)
    .map(i => lum(Math.floor((width * height * i) / 111)))
    .sort((a, b) => a - b)[55]
  const bands = (l: number, r: number) => {
    const start = Math.floor(l * width),
      end = Math.floor(r * width)
    const ink = range(height).map(y => {
      let transitions = 0,
        active = 0,
        current = false
      for (let x = start; x < end; x++) {
        const value = lum(y * width + x)
        const visible = median >= 128 ? value < median - 80 : value > median + 80
        if (visible !== current) transitions++
        if (visible) active++
        current = visible
      }
      return transitions >= 5 && active < (end - start) * 0.62 ? active / (end - start) : 0
    })
    return runs(ink, n => n > 0.045, 4)
      .filter(g => g.length >= height * 0.014 && g.length < height * 0.16)
      .map(g => (g[0] + g.at(-1)!) / (2 * height))
  }
  const left = bands(0.02, 0.31),
    rightHand = bands(0.69, 0.98),
    middle = bands(0.34, 0.66)
  const pairs = left.filter(y => rightHand.some(t => Math.abs(t - y) < 0.04))
  if (pairs.length < 2 || pairs.length > 7) return []
  const top = pairs[0],
    below = pairs.at(-1)!
  const focus = middle.find(y => y > top + 0.135 && y < below - 0.135)
  if (!focus || below - top < 0.32 || middle.length > 4) return []
  const box = (x: number, y: number): ReferenceBox => ({
    role: 'metric',
    type: 'indicator',
    x: Math.round(parent.x + x * parent.w),
    y: Math.round(parent.y + Math.max(0, Math.min(0.83, y - 0.085)) * parent.h),
    w: Math.floor(parent.w * 0.265),
    h: Math.floor(parent.h * 0.165)
  })
  return [box(0.365, focus), box(0.015, top), box(0.72, top), box(0.015, below), box(0.72, below)]
}

export function peerCount(picture: HTMLCanvasElement, frame: Bounds, main: Bounds) {
  const tile = cropRegion(picture, frame)
  const { width: w, height: h } = tile
  const data = tile.getContext('2d')!.getImageData(0, 0, w, h).data
  const band = Math.max(6, Math.round(h * 0.058))
  const votes = new Map<number, number>()
  const start = Math.round(((bottom(main) - frame.y) * h) / frame.h)
  for (let y = start; y < h * 0.78 - band; y += Math.max(2, Math.floor(band / 4))) {
    const columns = range(w).map(x => {
      let n = 0
      for (let k = 0; k < band; k++) {
        const i = ((y + k) * w + x) * 4
        if (data[i] + data[i + 1] + data[i + 2] > 552) n++
      }
      return n
    })
    const blocks = runs(columns, n => n >= band * 0.24, Math.max(4, w * 0.034)).filter(
      g => g[0] > w * 0.042 && g.at(-1)! < w * 0.959 && g.length > w * 0.016
    )
    if (blocks.length < 2 || blocks.length > 7) continue
    const centers = blocks.map(g => (g[0] + g.at(-1)!) / 2)
    const gap = (centers.at(-1)! - centers[0]) / (centers.length - 1)
    if (
      Math.abs(centers[0] + centers.at(-1)! - w) > w * 0.14 ||
      gap * blocks.length < w * 0.63 ||
      gap * blocks.length > w * 1.24 ||
      centers.some((c, i) => Math.abs(c - centers[0] - i * gap) > gap * 0.25)
    )
      continue
    votes.set(blocks.length, (votes.get(blocks.length) || 0) + 1)
  }
  const top = [...votes].sort((a, b) => b[1] - a[1])[0]
  return top && top[1] >= 2 ? top[0] : undefined
}

export function frameCandidates(
  picture: HTMLCanvasElement,
  measured: RegionFrame[],
  regions: ReferenceBox[]
) {
  const known = regions.filter(isFrame).filter(b => b.w >= 120 && b.h >= 185)
  const semantic: RegionFrame[] = []
  for (const box of known.sort((a, b) => area(b) - area(a))) {
    if (semantic.some(row => intersection(row, box) > 0)) continue
    semantic.push({ x: box.x, y: box.y, w: box.w, h: box.h })
  }
  // Reject a set of partial containers that would erase a free-standing row of charts.
  const enough =
    semantic.length >= 2 &&
    semantic.length <= 8 &&
    semantic.reduce((s, b) => s + area(b), 0) > 586000 &&
    regions
      .filter(b => !isFrame(b) && b.role !== 'header' && b.role !== 'query')
      .every(b => semantic.some(g => intersection(b, g) >= area(b) * 0.62))
  const boxes = measured.length ? measured : enough ? semantic : []
  return boxes.map(frame => {
    const nearest = known.find(b => intersection(b, frame) > 0.66 * area(frame))
    const motif = nearest?.type && nearest.type !== 'section' ? (nearest.type as Motif) : undefined
    // Repeated chart headings can have the same high contrast as the
    // digits of a hero KPI. A small peer panel must keep its chart role.
    const primary =
      frame.w > 236 && !(frame.stepped && frame.h < 400) ? dominantText(picture, frame) : undefined
    return {
      ...frame,
      motif,
      primary,
      peers: primary ? peerCount(picture, frame, primary) : undefined
    }
  })
}

export function belongs(box: Bounds, parent: Bounds) {
  return (
    centerX(box) >= parent.x &&
    centerX(box) <= right(parent) &&
    centerY(box) >= parent.y &&
    centerY(box) <= bottom(parent)
  )
}

export function leafRegions(regions: ReferenceBox[]) {
  return regions
    .filter(b => !isFrame(b))
    .map(b => {
      if (b.role === 'rank' && b.type?.startsWith('table')) return { ...b, role: 'table' as const }
      return b
    })
}

export function makeRows(boxes: ReferenceBox[]) {
  const rows: ReferenceBox[][] = []
  for (const b of boxes
    .filter(b => b.role !== 'header' && b.role !== 'query')
    .sort((a, c) => centerY(a) - centerY(c))) {
    if (
      boxes.some(t => t !== b && intersection(b, t) > area(t) * 0.87 && area(b) > area(t) * 2.5) &&
      b.type !== 'primary'
    )
      continue
    const row = rows.find(group =>
      group.every(
        other =>
          Math.abs(centerY(other) - centerY(b)) <= Math.max(18, Math.min(other.h, b.h) * 0.42)
      )
    )
    if (!row) rows.push([b])
    else if (!row.some(other => intersection(other, b) > 0.42 * Math.min(area(other), area(b))))
      row.push(b)
  }
  return rows.map(row => row.sort((a, b) => a.x - b.x))
}

// Evaluate against observations, not against the snapped layout itself. A
// narrower crop can resolve individual cards which the overview merged, but
// should not swallow the bottom chart or convert a chart title into a whole row.
function rowScore(rows: ReferenceBox[][], frame: Bounds, evidence: ReferenceBox[]) {
  const items = rows.flat()
  if (!items.length || items.length > 28 || items.some(b => b.w <= 0 || b.h <= 0)) return -Infinity
  const reach = (Math.max(...items.map(bottom)) - frame.y) / frame.h
  const covered = items.reduce((s, b) => s + intersection(b, frame), 0) / area(frame)
  let overlap = 0
  for (const [i, b] of items.entries()) {
    for (let j = 0; j < i; j++)
      overlap += intersection(items[j], b) / Math.min(area(items[j]), area(b))
  }
  const fidelity =
    evidence.reduce(
      (score, b) =>
        score +
        Math.max(
          0,
          ...items.map(item => {
            const shared = intersection(item, b)
            return (
              ((item.role === b.role ? 1 : 0.45) * shared) /
              Math.max(1, area(item) + area(b) - shared)
            )
          })
        ),
      0
    ) / Math.max(1, evidence.length)
  const projected = distribute(inner(frame, false), rows, 6).flat()
  const small = projected.filter(
    b => b.w < 48 || b.h < 35 || (b.role !== 'metric' && (b.w < 83 || b.h < 80))
  ).length
  return 2 * fidelity + Math.min(1, reach) + Math.min(1, covered) - overlap - small
}

function verifiedRows(overview: ReferenceBox[][], detail: ReferenceBox[][], frame: Bounds) {
  const global = overview.flat()
  const local = detail.flat()
  const evidence = [...global, ...local]
  const alternatives = [detail, overview]
  if (global.length && local.length) {
    // Recover only isolated omissions. If detectors disagree about a split
    // keep both interpretations as separate candidates.
    const merge = (a: ReferenceBox[], b: ReferenceBox[]) =>
      makeRows([
        ...a,
        ...b.filter(item =>
          a.every(other => intersection(item, other) < 0.15 * Math.min(area(item), area(other)))
        )
      ])
    alternatives.push(merge(local, global), merge(global, local))
  }
  return alternatives
    .map(rows => ({ rows, score: rowScore(rows, frame, evidence) }))
    .sort((a, b) => b.score - a.score)[0].rows
}

export function projectRegions(boxes: ReferenceBox[], frame: Bounds) {
  return leafRegions(boxes).map(b => ({
    ...b,
    x: frame.x + Math.round((b.x * frame.w) / 1000),
    y: frame.y + Math.round((b.y * frame.h) / 1000),
    w: Math.floor((b.w * frame.w) / 1000),
    h: Math.floor((b.h * frame.h) / 1000)
  }))
}

const cell = (role: ReferenceRole, type?: string): ReferenceBox => ({
  x: 0,
  y: 0,
  w: 1,
  h: 1,
  role,
  type
})

// Reflow rows independently inside each parent. Use proportional weights, but
// normalize partial detections against the measured boundaries (including the foot).
export function distribute(frame: Bounds, rows: ReferenceBox[][], gap: number, minimum?: number[]) {
  const weights = rows.map(row =>
    Math.max(
      ...row.map(b =>
        b.type === 'primary'
          ? 2.0
          : b.role === 'metric'
          ? 0.82
          : Math.min(3.5, Math.max(1.45, (b.h * 7.2) / frame.h))
      )
    )
  )
  const sum = weights.reduce((a, b) => a + b, 0)
  if (minimum && minimum.length === rows.length && frame.h > 0) {
    // Borrow only the shortfall from rows in this same area. Keep its edges
    // fixed and let the final pixel check reject an impossible allocation.
    const floors = minimum.map((h, i) => ((h + (i === rows.length - 1 ? 0 : gap)) * sum) / frame.h)
    const slack = weights.map((w, i) => Math.max(0, w - floors[i]))
    const free = slack.reduce((s, v) => s + v, 0)
    const need = weights.reduce((s, w, i) => s + Math.max(0, floors[i] - w), 0)
    if (need > 0 && need <= free)
      for (const [i, floor] of floors.entries()) weights[i] = floor + slack[i] * (1 - need / free)
  }
  const boxes: ReferenceBox[][] = []
  let acc = 0
  for (const [index, row] of rows.entries()) {
    const y = frame.y + Math.round((frame.h * acc) / sum)
    acc += weights[index]
    const h =
      frame.y + Math.round((frame.h * acc) / sum) - y - (index === rows.length - 1 ? 0 : gap)
    let x = frame.x
    let total = row.reduce((n, b) => n + b.w, 0)
    const unit =
      row.every(b => b.role === 'metric') || row.some(b => b.w * row.length < total * 0.55)
    boxes.push(
      row.map((b, i) => {
        const w =
          i === row.length - 1
            ? right(frame) - x
            : Math.round((right(frame) - x + gap) * (unit ? 1 / (row.length - i) : b.w / total)) -
              gap
        total -= b.w
        x += w + gap
        return { ...b, x: x - w - gap, y, w, h }
      })
    )
  }
  return boxes
}

export function inner(frame: RegionFrame, primary: boolean) {
  if (frame.plain) {
    const gap = frame.radial ? 0 : Math.min(8, Math.round(frame.h * 0.04))
    return { x: frame.x + gap, y: frame.y + gap, w: frame.w - gap * 2, h: frame.h - gap * 2 }
  }
  const xPad = Math.round(Math.min(14, frame.w * 0.048))
  const top = primary ? Math.round(frame.h * 0.135) : Math.min(61, Math.round(frame.h * 0.14))
  const foot = primary ? Math.round(frame.h * 0.283) : Math.min(18, Math.round(frame.h * 0.035))
  return { x: frame.x + xPad, y: frame.y + top, w: frame.w - xPad * 2, h: frame.h - top - foot }
}

// Independent crops can recover a common border when the whole image
// exceeded the model's output limit. One nested ornament is weak evidence.
function repeatedBorder(crops: ReferenceBox[][]): Motif | undefined {
  const choices: Motif[] = ['filigree', 'circuit', 'soft']
  const votes = crops.flatMap(regions => {
    const frame = regions.find(b => isFrame(b) && b.w >= 750 && b.h >= 750)
    const title = regions.find(b => b.role === 'header' && b.y <= 150)
    const motif =
      choices.find(m => frame?.type === m) ?? choices.find(m => title?.type === 'mast-' + m)
    return motif ? [motif] : []
  })
  return choices.find(m => votes.filter(v => v === m).length > Math.max(1, votes.length / 2))
}

// Preserve a tall main plot with readings beside it. Converting all
// these observations to rows loses which side the figures belong on.
function leadingPlot(frame: RegionFrame, boxes: ReferenceBox[]): RegionFrame['plotSide'] {
  const plot = boxes.find(
    b =>
      (b.role === 'map' || b.role === 'feature') && b.w >= frame.w * 0.32 && b.h >= frame.h * 0.42
  )
  if (!plot) return
  const peers = boxes.filter(
    b =>
      b.role === 'metric' &&
      Math.abs(centerX(plot) - centerX(b)) > frame.w * 0.26 &&
      intersection(plot, b) < area(b) * 0.25
  )
  if (!peers.length) return
  if (peers.every(b => centerX(b) > centerX(plot))) return 'left'
  if (peers.every(b => centerX(b) < centerX(plot))) return 'right'
}

export function assembleBlueprint(
  frames: RegionFrame[],
  global: ReferenceBox[],
  crops: ReferenceBox[][],
  profile: DesignProfile
): Blueprint | undefined {
  if (frames.length < 2 || frames.length > 8) return
  const canvas = { x: 0, y: 0, w: 1000, h: 1000 }
  if (
    frames.some(
      (frame, i) =>
        area(frame) !== intersection(frame, canvas) ||
        frames.slice(0, i).some(other => intersection(frame, other) > 0)
    )
  )
    return
  const source = leafRegions(global)
  const motif =
    frames.find(g => g.motif)?.motif ??
    (source.some(b => b.role !== 'header') ? undefined : repeatedBorder(crops)) ??
    (profile.surface === 'outlined' ? 'circuit' : 'soft')
  const measuredPrimary = frames.some(f => f.primary)
  const groups = frames.map((frame, i) => {
    const overview = makeRows(
      source.filter(b => belongs(b, frame) && intersection(b, frame) > area(b) * 0.58)
    )
    const detail = makeRows(projectRegions(crops[i] || [], frame))
    const side = leadingPlot(frame, detail.flat()) ?? leadingPlot(frame, overview.flat())
    let rows = verifiedRows(overview, detail, frame)
    // A primary label in a small readout is not evidence for replacing
    // the entire region with one number. Keep independently observed plots.
    if (side && !rows.flat().some(b => b.role === 'map' || b.role === 'feature'))
      rows = leadingPlot(frame, detail.flat()) ? detail : overview
    const primary =
      !side &&
      (!!frame.primary ||
        (!measuredPrimary &&
          !frame.stepped &&
          source.some(b => b.type === 'primary' && b.role === 'metric' && belongs(b, frame))))
    if (!primary)
      rows = rows.map(row => row.map(b => (b.type === 'primary' ? { ...b, type: 'indicator' } : b)))
    if (primary) {
      const main = rows.flat().find(b => b.type === 'primary') || cell('metric', 'primary')
      const peers = rows
        .filter(row => row.every(b => b.role === 'metric' && b !== main && b.type !== 'primary'))
        .flat()
      const n = Math.min(Math.floor(frame.w / 72), frame.peers ?? peers.length)
      while (peers.length < n) peers.push(cell('metric', 'indicator'))
      rows = [[{ ...main, role: 'metric', type: 'primary' }]]
      if (n > 0) rows.push(peers.slice(0, n).map(p => ({ ...p, type: 'indicator' })))
    }
    if (!rows.length) rows = [[cell('plot')]]
    return {
      frame: side ? { ...frame, plotSide: side } : frame,
      primary,
      rows: distribute(inner(frame, primary), rows, 6)
    }
  })
  const top = Math.min(...frames.map(b => b.y))
  const heading = source.find(b => b.role === 'header')
  const header: ReferenceBox | undefined =
    top >= 45
      ? {
          role: 'header',
          type: heading?.type,
          x: 8,
          y: 0,
          w: 984,
          h: Math.min(98, top - 3),
          color: heading?.color,
          size: heading?.size
        }
      : undefined
  const targets = groups.flatMap(g => g.rows.flat())
  if (targets.length < 2 || targets.length > 38 || targets.some(b => b.w < 40 || b.h < 30)) return
  if (groups.some(group => group.rows.flat().some(b => intersection(b, group.frame) !== area(b))))
    return
  if (measuredPrimary && !targets.some(b => b.type === 'primary')) return
  const query = source.find(b => b.role === 'query' && b.type !== 'text')
  return { groups, header, query, motif, targets }
}
