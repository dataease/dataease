import type { ReferenceBox } from '@/api/visualization/authoringTypes'
import type { Blueprint, BlueprintGroup, RegionFrame } from './referenceBlueprint'
import { railFeatures } from './referenceContours'
import { distribute, inner } from './referenceBlueprint'
import { bottom, centerX, centerY, right, type Bounds } from './referenceZones'

// Detect a floating focal point between two luminous platforms. Screenshots
// frequently split this single composition into two unrelated illustrations.
// Measure the silhouette independently of the model, so a failed crop or
// missing visual response cannot turn it into a generic banner.
function illumination(picture: HTMLCanvasElement) {
  if (picture.width < 360 || picture.width / picture.height < 1.32) return
  const reduced = document.createElement('canvas')
  const w = (reduced.width = 120)
  const h = (reduced.height = 100)
  const ctx = reduced.getContext('2d')
  if (!ctx) return
  ctx.imageSmoothingQuality = 'high'
  ctx.drawImage(picture, 0, 0, w, h)
  const { data } = ctx.getImageData(0, 0, w, h)
  const pixels = new Uint8Array(w * h)
  for (let i = 0; i < pixels.length; i++) {
    const k = i * 4
    pixels[i] = ((data[k] * 2 + data[k + 1] * 5 + data[k + 2] * 3) * data[k + 3]) / 2550
  }
  const base = pixels.slice().sort()[pixels.length / 2]
  if (base > 102) return
  const mean = (y: number, x: number, n: number) => {
    let v = 0
    for (let i = x; i < x + n; i++) v += pixels[y * w + i]
    return v / n
  }
  const peaks = Array.from({ length: h }, (_, y) => {
    const core = mean(y, 55, 10)
    const a = mean(y, 47, 8),
      b = mean(y, 65, 8)
    const outer = (mean(y, 35, 8) + mean(y, 77, 8)) / 2
    const spread = Math.min(a, b)
    return {
      y,
      core,
      spread,
      outer,
      score: spread + core / 2 - outer * 0.7 - Math.abs(a - b) * 0.5
    }
  })
  const best = (a: number, b: number) => peaks.slice(a, b).sort((l, r) => r.score - l.score)[0]
  const lower = best(39, 79)
  const upper = best(9, lower.y - 22)
  if (
    lower.core < base + 72 ||
    lower.spread < base + 43 ||
    upper.core < base + 42 ||
    upper.spread < base + 23
  )
    return
  const between = peaks.slice(upper.y + 6, lower.y - 4)
  const hub = between.filter(
    v => v.core > base + 33 && v.core > v.spread + 26 && v.core > v.outer + 32
  )
  if (hub.length < Math.max(7, between.length * 0.28)) return
  // A full-width histogram or a large heatmap can have the same two
  // horizontal peaks. Require quiet flanks and actual side content.
  const activity = (x: number) =>
    peaks.slice(10, 93).reduce((s, r) => s + Math.max(0, mean(r.y, x - 2, 4) - base), 0)
  const gutter = (a: number, b: number) => {
    const points = Array.from({ length: b - a + 1 }, (_, i) => i + a)
    const at = points.sort((u, v) => activity(u) - activity(v))[0]
    return Math.round((at * 1000) / w)
  }
  const left = gutter(27, 38),
    end = gutter(82, 93)
  if (Math.abs(left + end - 1000) > 65) return
  for (const start of [3, 96]) {
    const rows = peaks.filter(r => r.y >= 10 && r.y < 92 && mean(r.y, start, 21) > base + 7)
    if (rows.length < 16) return
  }
  const floor = peaks
    .slice(lower.y + 5, lower.y + 18)
    .find(r => r.spread < base + 17 && r.core < base + 40)
  const split = Math.min(860, Math.max(lower.y + 9, (floor?.y ?? lower.y + 12) + 2) * 10)
  const top = Math.max(48, Math.min(100, (upper.y - 4) * 10))
  return {
    left,
    end,
    top,
    split,
    hubY: hub[Math.floor(hub.length / 2)].y * 10,
    hot: (x: number, y: number) => mean(y, x, 1) > base + 52
  }
}

// One or more repeating clusters above a chart rail. Detect groups of
// separate bright islands, preserving space for the captions beneath them.
function clusters(frame: Bounds, hot: (x: number, y: number) => boolean) {
  const pulses: number[][] = []
  for (let x = Math.round(frame.x * 0.12) + 1; x < right(frame) * 0.12 - 1; x++) {
    let hits = 0
    for (let y = 10; y < 35; y++) if (hot(x, y)) hits++
    if (hits < 5) continue
    const last = pulses.at(-1)
    if (last && x - last.at(-1)! === 1) last.push(x)
    else pulses.push([x])
  }
  return pulses.filter(p => p.length >= 2 && p.length <= 9).length
}

function rail(
  frame: RegionFrame,
  items: ReferenceBox[],
  islands: number,
  details: ReturnType<ReturnType<typeof railFeatures>['side']>,
  footer: boolean
): BlueprintGroup {
  const parts = items.filter(
    b =>
      centerX(b) >= frame.x &&
      centerX(b) <= right(frame) &&
      centerY(b) > frame.y &&
      b.role !== 'header' &&
      b.role !== 'query'
  )
  // A chart read from the overview and its crop is one view. Reserve the
  // repeated rows and the baselines of a measured table before accepting
  // extra candidates. A large panel around the ring is not a second pie.
  const measured = [details.donut, details.rank].filter((n): n is number => n != null)
  const bands = details.rows.length >= 2 && measured.length > 0
  const plots = parts
    .filter(b => b.role !== 'metric' && b.h >= 105 && b.w > frame.w * 0.47 && centerY(b) >= 315)
    .filter(b => {
      const middle = centerY(b)
      if (footer && middle >= 665) return false
      if (bands && middle < Math.min(...measured)) return false
      return measured.every(y => Math.abs(middle - y) > 139)
    })
    .sort((a, b) => a.y - b.y)
    .slice(0, 3)
  if (details.donut)
    plots.push({ ...frame, y: details.donut - 124, h: 248, role: 'share', type: 'pie-donut' })
  if (details.rank)
    plots.push({ ...frame, y: details.rank - 124, h: 248, role: 'rank', type: 'bar-horizontal' })
  if (footer) plots.push({ ...frame, role: 'table', type: 'grid', y: 675, h: 260 })
  plots.sort((a, b) => a.y - b.y)
  const cards = parts.filter(b => b.role === 'metric' && centerY(b) < (plots[0]?.y ?? 395))
  const rows: ReferenceBox[][] = []
  const ringCount = details.badges >= 3 && details.badges <= 6 ? details.badges : 0
  if (ringCount) {
    const n = Math.ceil(ringCount / 2)
    for (const count of [n, ringCount - n]) {
      rows.push(
        Array.from({ length: count }, () => ({
          ...frame,
          w: Math.floor(frame.w / count),
          h: 128,
          role: 'metric' as const,
          type: 'medallion'
        }))
      )
    }
  } else if (
    bands ||
    (details.rows.length && details.rows.reduce((a, b) => a + b, 0) >= cards.length)
  ) {
    for (const count of details.rows.slice(0, 2))
      rows.push(
        Array.from({ length: count }, () => ({
          ...frame,
          w: Math.floor(frame.w / count),
          h: 120,
          role: 'metric' as const,
          type: 'stat'
        }))
      )
  } else if (cards.length) {
    // The overview may mark each local maximum as a 'primary' reading.
    // A measured stage has one focal point. Side values remain independent.
    for (const item of cards.sort((a, b) => a.y - b.y || a.x - b.x)) {
      const b = item.type === 'primary' ? { ...item, type: 'stat' } : item
      const last = rows.at(-1)
      if (last && Math.abs(last[0].y - b.y) < 38 && last.length < 3) last.push(b)
      else rows.push([b])
    }
  } else if (islands >= 2)
    rows.push(
      Array.from({ length: islands }, () => ({
        ...frame,
        w: Math.floor(frame.w / islands),
        h: 148,
        role: 'metric' as const,
        type: 'stat'
      }))
    )
  for (const b of plots) {
    if (rows.some(r => r.some(k => k.role !== 'metric' && Math.abs(centerY(b) - centerY(k)) < 92)))
      continue
    rows.push([
      {
        ...b,
        role: b.role === 'feature' ? 'plot' : b.role,
        type: b.role === 'feature' || b.type === 'primary' ? undefined : b.type
      }
    ])
  }
  if (plots.length === 1 && bottom(plots[0]) < 740) rows.push([{ ...frame, role: 'plot', h: 220 }])
  if (!plots.length) {
    const count = rows.length ? 2 : 3
    for (let i = 0; i < count; i++) rows.push([{ ...frame, h: 260, role: 'plot' }])
  }
  return { frame, primary: false, rows: distribute(inner(frame, false), rows, 8) }
}

export function measureStage(picture: HTMLCanvasElement) {
  const field = illumination(picture)
  if (!field) return
  return (observations: ReferenceBox[]): Blueprint | undefined =>
    stageBlueprint(picture, field, observations)
}
function stageBlueprint(
  picture: HTMLCanvasElement,
  field: NonNullable<ReturnType<typeof illumination>>,
  observations: ReferenceBox[]
): Blueprint | undefined {
  const { top, split, hubY } = field
  const title = observations.find(b => b.role === 'header' && b.y < 95)
  const shelf = observations.find(
    b =>
      b.w > 275 &&
      Math.abs(centerX(b) - 500) < 80 &&
      Math.abs(b.y - split) < 115 &&
      bottom(b) > 795 &&
      !['header', 'metric', 'feature', 'query'].includes(b.role)
  )
  const left = shelf ? Math.round((field.left + shelf.x) / 2) : field.left
  const end = shelf ? Math.round((field.end + right(shelf)) / 2) : field.end
  const foot = shelf ? Math.round((shelf.y + split) / 2) : split
  const headHeight = Math.min(top - 8, Math.max(42, title?.h ?? top - 12))
  const inspect = railFeatures(picture)
  const side = (x: number, w: number) => {
    const frame = { x, y: headHeight + 9, w, h: 953 - headHeight, plain: true, measured: true }
    const detail = inspect.detail({ ...frame, y: 665, h: 280 }, 5)
    return rail(frame, observations, clusters(frame, field.hot), inspect.side(frame), detail)
  }
  const stage: RegionFrame = {
    x: left + 5,
    w: end - left - 10,
    y: top,
    h: foot - top - 9,
    plain: true,
    radial: true,
    measured: true,
    focalY: Math.min(0.59, Math.max(0.4, (hubY - top) / (foot - top)))
  }
  const hub = focusReading(stage)
  const bottomPanel = { x: stage.x + 10, y: foot, w: stage.w - 20, h: 971 - foot, measured: true }
  const detail: ReferenceBox = {
    ...inner(bottomPanel, false),
    role: shelf?.role ?? (inspect.detail(bottomPanel) ? 'table' : 'plot'),
    type: shelf?.type
  }
  const groups: BlueprintGroup[] = [
    side(22, left - 29),
    { frame: stage, primary: true, rows: [[hub]] },
    { frame: bottomPanel, primary: false, rows: [[detail]] },
    side(end + 7, 971 - end)
  ]
  if (groups.some(g => g.frame.w < 156 || g.frame.h < 110) || stage.h < 325) return
  return {
    motif: 'circuit',
    header: {
      role: 'header',
      type: 'mast-circuit',
      x: 9,
      y: 0,
      w: 982,
      h: headHeight,
      size: title?.size ?? 32
    },
    query: observations.find(b => b.role === 'query'),
    groups,
    targets: groups.flatMap(g => g.rows.flat())
  }
}

export function focusReading(frame: RegionFrame): ReferenceBox {
  const h = Math.round(frame.h * 0.26),
    w = Math.round(frame.w * 0.46)
  return {
    x: Math.round(centerX(frame) - w / 2),
    y: Math.round(frame.y + frame.h * (frame.focalY ?? 0.52) - h / 2),
    w,
    h,
    role: 'metric',
    type: 'primary'
  }
}
