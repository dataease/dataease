import type {
  DesignProfile,
  ReferenceBox,
  ReferencePart,
  TemplateScene
} from '@/api/visualization/authoringTypes'
import { mixColor } from '@/utils/color'
import { paletteOf } from './artPreference'
import { measurePixels } from './referencePixels'

function channels(value?: string) {
  if (!value) return
  if (/^#[0-9a-f]{3}$/i.test(value))
    return {
      hex:
        '#' +
        value
          .slice(1)
          .split('')
          .map(c => c + c)
          .join(''),
      alpha: 1
    }
  if (/^#[0-9a-f]{6}([0-9a-f]{2})?$/i.test(value))
    return {
      hex: value.slice(0, 7),
      alpha: value.length === 9 ? parseInt(value.slice(7), 16) / 255 : 1
    }
  if (!/^rgba?\(/i.test(value)) return
  const parts = value
    .match(/[\d.]+%?/g)
    ?.map((part, i) =>
      part.endsWith('%') ? (parseFloat(part) / 100) * (i === 3 ? 1 : 255) : Number(part)
    )
  if (!parts || parts.length < 3 || parts.length > 4 || !parts.every(Number.isFinite)) return
  const hex =
    '#' +
    parts
      .slice(0, 3)
      .map(n => Math.min(255, Math.round(n)).toString(16).padStart(2, '0'))
      .join('')
  return { hex, alpha: parts[3] ?? 1 }
}

export function colorHex(value?: string) {
  const rgb = channels(value)
  return rgb?.alpha ? rgb.hex : undefined
}

// A low-opacity tint is a light gutter on white, even when its raw RGB is
// dark. The editor renders the canvas against the theme and panels over it.
export function surfaceColor(value: string | undefined, ground: string) {
  const rgb = channels(value)
  if (!rgb?.alpha) return
  return rgb.alpha >= 1 ? rgb.hex : mixColor(rgb.hex, ground, rgb.alpha * 100)
}

export function lightness(value: string) {
  const hex = colorHex(value) || '#ffffff'
  const rgb = [1, 3, 5].map(start => parseInt(hex.slice(start, start + 2), 16))
  return rgb[0] * 0.2126 + rgb[1] * 0.7152 + rgb[2] * 0.0722
}

// The median is resistant to the text, chart strokes and legends on top of a panel.
export function areaFill(
  picture: HTMLCanvasElement,
  box = { x: 0, y: 0, w: 1000, h: 1000 },
  backdrop?: string
) {
  const sample = document.createElement('canvas')
  sample.width = 21
  sample.height = 15
  const ctx = sample.getContext('2d')
  if (!ctx) return
  const w = picture.width / 1000,
    h = picture.height / 1000
  if (backdrop) {
    ctx.fillStyle = backdrop
    ctx.fillRect(0, 0, sample.width, sample.height)
  }
  ctx.imageSmoothingEnabled = false
  ctx.drawImage(picture, box.x * w, box.y * h, box.w * w, box.h * h, 0, 0, 21, 15)
  const { data } = ctx.getImageData(0, 0, 21, 15)
  const rgb: number[][] = [[], [], []]
  for (let i = 0; i < data.length; i += 4) {
    if (data[i + 3] < 160) continue
    for (let n = 0; n < 3; n++) rgb[n].push(data[i + n])
  }
  if (!rgb[0].length) return
  return (
    '#' +
    rgb
      .map(v =>
        v
          .sort((a, b) => a - b)
          [Math.floor(v.length / 2)].toString(16)
          .padStart(2, '0')
      )
      .join('')
  )
}

export async function measureRegions(
  picture: HTMLCanvasElement | HTMLImageElement,
  signal: AbortSignal,
  structural = false
): Promise<ReferenceBox[]> {
  const reduced = document.createElement('canvas')
  const factor = Math.min(1, (structural ? 960 : 480) / Math.max(picture.width, picture.height))
  reduced.width = Math.max(1, Math.round(picture.width * factor))
  reduced.height = Math.max(1, Math.round(picture.height * factor))
  const ctx = reduced.getContext('2d')
  if (!ctx || signal.aborted) return []
  ctx.drawImage(picture, 0, 0, reduced.width, reduced.height)
  const data = ctx.getImageData(0, 0, reduced.width, reduced.height)
  const result = await new Promise<ReferenceBox[] | undefined>(resolve => {
    const worker = new Worker(new URL('./referenceRegions.worker.ts', import.meta.url), {
      type: 'module'
    })
    const abort = () => finish([])
    const timer = window.setTimeout(() => finish(), 3000)
    function finish(value?: ReferenceBox[]) {
      signal.removeEventListener('abort', abort)
      window.clearTimeout(timer)
      worker.terminate()
      resolve(value)
    }
    signal.addEventListener('abort', abort, { once: true })
    worker.onmessage = (event: MessageEvent<ReferenceBox[]>) => finish(event.data)
    worker.onmessageerror = () => finish()
    worker.onerror = event => {
      event.preventDefault()
      finish()
    }
    try {
      worker.postMessage({ image: data, structural }, [data.data.buffer])
    } catch {
      finish()
    }
  }).catch(() => undefined)
  // Empty observations are a valid answer. On worker failure read the
  // transferred pixels again at the same bounded size. A second reduction
  // can erase fine frame lines that separate the original sections.
  if (result || signal.aborted) return result ?? []
  return measurePixels(ctx.getImageData(0, 0, reduced.width, reduced.height), structural)
}

function fromBands(profile: DesignProfile) {
  const rows = profile.bands || []
  if (!rows.length) return []
  const weights = rows.map((n, i) => (i === 0 && n >= 4 ? 0.45 : 1))
  const unit = (profile.heading === 'minimal' ? 980 : 890) / weights.reduce((a, b) => a + b, 0)
  const main = rows.findIndex((n, i) => n === profile.widths?.length && weights[i] >= 1)
  let y = profile.heading === 'minimal' ? 10 : 100
  const result: ReferenceBox[] = []
  rows.forEach((count, i) => {
    const sizes =
      i === main && profile.widths ? profile.widths : Array.from({ length: count }, () => 1)
    let x = 10
    const span = 980 / sizes.reduce((a, b) => a + b, 0)
    const h = unit * weights[i]
    sizes.forEach(ratio => {
      const w = span * ratio
      result.push({
        role: weights[i] < 1 ? 'metric' : 'plot',
        x: Math.round(x),
        y: Math.round(y),
        w: Math.floor(w),
        h: Math.floor(h)
      })
      x += w
    })
    y += h
  })
  return result
}

// A repeated pair of title bars is stronger evidence for the edges of a
// three-column screen than approximate model coordinates. Keep the inferred
// chart roles in reading order. Do not displace controls or a map.
function sidePanels(known: ReferenceBox[], measured: ReferenceBox[]) {
  const middle = measured.find(b => b.role === 'feature')
  if (!middle || known.some(b => b.role === 'map')) return
  const plots = measured.filter(b => b.role === 'plot')
  if (plots.length < 6 || plots.length + 1 !== measured.length) return
  const feature = known.find(b => b.role === 'feature' && b.w >= 260 && b.h >= 300)
  if (!feature) return

  // The worker saw repeated horizontal edges on both sides. Keep the
  // semantic roles from each side in order. Legends, dates and groups of
  // badges inside a panel do not justify cutting an extra row.
  const center = (b: ReferenceBox) => b.x + b.w / 2
  const inMiddle = (b: ReferenceBox) => center(b) >= middle.x && center(b) <= middle.x + middle.w
  const panels = known.filter(b => b !== feature && b.role !== 'header')
  if (
    panels.some(
      b =>
        b.role === 'query' &&
        !(b.type === 'text' && b.y + b.h <= middle.y && b.w < 250) &&
        // A short navigation strip over the main illustration can extend
        // past its edges. It does not invalidate either measured column.
        !(inMiddle(b) && b.h < middle.h * 0.2 && b.y + b.h <= feature.y + 24) &&
        (b.w > middle.w || (!inMiddle(b) && (b.h < 155 || b.type !== 'text')))
    )
  )
    return
  const align = (left: boolean) => {
    const onSide = (b: ReferenceBox) => center(b) < 500 === left
    const rail = plots.filter(onSide).sort((a, b) => a.y - b.y)
    const ordered: ReferenceBox[] = []
    const candidates = panels
      .filter(b => !inMiddle(b) && onSide(b) && b.h >= 58)
      .sort((a, b) => a.y - b.y)
    for (const b of candidates) {
      const previous = ordered.at(-1)
      const overlap = previous ? Math.min(previous.y + previous.h, b.y + b.h) - b.y : 0
      if (!previous || overlap < Math.min(previous.h, b.h) * 0.56) {
        ordered.push(b)
        continue
      }
      const score = (p: ReferenceBox) =>
        (p.role === 'query' ? 0 : p.role === 'table' ? 1 : 2) * 1000 + p.w
      if (score(b) > score(previous)) ordered[ordered.length - 1] = b
    }
    // Some detections omit a panel completely. In that case use a
    // generic plot for the measured gap and align the remaining roles
    // to their closest free row. Do not stretch an adjacent panel.
    const matched = new Map<number, ReferenceBox>()
    for (const [i, b] of ordered.entries()) {
      const distance = (row: ReferenceBox) => Math.abs(row.y + row.h / 2 - (b.y + b.h / 2))
      const nearest =
        ordered.length === rail.length
          ? i
          : rail
              .map((row, k) => ({ k, delta: distance(row) }))
              .filter(x => !matched.has(x.k))
              .sort((a, b) => a.delta - b.delta)[0]?.k
      if (nearest != null && distance(rail[nearest]) < rail[nearest].h) matched.set(nearest, b)
    }
    return rail.map(({ x, y, w, h }, i) => {
      const b = matched.get(i)
      const box = b && b.role !== 'query' ? b : rail[i]
      return { ...box, x, y, w, h }
    })
  }
  const left = align(true)
  const right = align(false)
  if (!left || !right) return
  const header = known.filter(b => b.role === 'header').sort((a, b) => b.w * b.h - a.w * a.h)[0]
  const title =
    header && middle.y >= 44 ? [{ ...header, y: 4, h: Math.min(94, middle.y - 12) }] : []
  return [...title, ...left, { ...feature, ...middle }, ...right]
}

// The model is good at identifying chart roles but can miss a whole column
// or spread a run of cards over its neighbour. Recover only repeated edges
// measured on the bitmap. Never turn a colour patch into an extra data field.
function combineRegions(known: ReferenceBox[], measured: ReferenceBox[]) {
  if (!known.length || !measured.length) return known.length ? known : measured
  const rails = sidePanels(known, measured)
  if (rails) return rails
  const cards = measured.filter(b => b.role === 'metric').sort((a, b) => a.x - b.x)
  const first = cards[0]
  const row = known.filter(b => b.role === 'metric').sort((a, b) => a.x - b.x)
  if (
    cards.length < 3 ||
    cards.length !== row.length ||
    cards.some(
      (b, i) =>
        Math.abs(b.y - first.y) > 20 ||
        Math.abs(b.h - first.h) > 24 ||
        Math.abs(b.y - row[i].y) > 50 ||
        Math.abs(b.h - row[i].h) > 58
    )
  )
    return known
  const edge = Math.max(...cards.map(b => b.x + b.w))
  const charts = known.filter(b => b.role !== 'metric' && b.role !== 'header')
  const stack = measured
    .filter(b => b.role === 'plot' && b.x >= edge - 4 && b.w >= 152 && b.x + b.w > 920)
    .sort((a, b) => a.y - b.y)
  let body = charts
  if (
    stack.length >= 2 &&
    stack.length + known.length <= 40 &&
    stack[0].y < first.y + first.h &&
    stack.every(
      (b, i) =>
        Math.abs(b.x - stack[0].x) < 15 &&
        Math.abs(b.w - stack[0].w) < 18 &&
        (!i || b.y >= stack[i - 1].y + stack[i - 1].h - 5)
    ) &&
    charts.length &&
    charts.every(b => b.x + b.w / 2 < stack[0].x)
  ) {
    const x = Math.min(...charts.map(b => b.x))
    const ratio = (edge - x) / Math.max(1, Math.max(...charts.map(b => b.x + b.w)) - x)
    if (ratio > 0.65 && ratio < 1.12) {
      body = charts
        .map(b => ({ ...b, x: Math.round(x + (b.x - x) * ratio), w: Math.floor(b.w * ratio) }))
        .concat(stack)
    }
  }
  return [
    ...known.filter(b => b.role === 'header'),
    ...cards.map((b, i) => ({ ...row[i], ...b })),
    ...body
  ]
}

function seriesColors(
  picture: HTMLCanvasElement,
  b: ReferenceBox,
  background: string,
  base: string[]
) {
  const sample = document.createElement('canvas')
  sample.width = 80
  sample.height = 48
  const ctx = sample.getContext('2d')
  if (!ctx) return base
  const x = picture.width / 1000,
    y = picture.height / 1000
  ctx.drawImage(picture, b.x * x, b.y * y, b.w * x, b.h * y, 0, 0, 80, 48)
  const data = ctx.getImageData(0, 0, 80, 48).data
  const bg = [1, 3, 5].map(i => parseInt(background.slice(i, i + 2), 16))
  for (let i = 0; i < data.length; i += 4) {
    const r = data[i],
      g = data[i + 1],
      blue = data[i + 2]
    if (
      Math.max(r, g, blue) - Math.min(r, g, blue) < 48 ||
      Math.hypot(r - bg[0], g - bg[1], blue - bg[2]) < 70
    )
      data[i + 3] = 0
  }
  return [...new Set([...paletteOf(data).slice(0, 4), ...base])]
}

// A prominent number on each card is not a page-level focal point. Resolve
// the hierarchy after combining pixel measurements and model observations. A
// row can span only part of a dashboard, leaving a full-height rail beside it.
function alignPeerCards(boxes: ReferenceBox[], measured: ReferenceBox[]) {
  const cards = boxes.filter(b => b.role === 'metric')
  if (cards.length < 2) return boxes
  const near = (a: ReferenceBox, b: ReferenceBox) =>
    Math.abs(a.y + a.h / 2 - b.y - b.h / 2) < Math.max(a.h, b.h) * 0.65 &&
    Math.min(a.w, b.w) >= Math.max(a.w, b.w) * 0.62 &&
    Math.min(a.h, b.h) >= Math.max(a.h, b.h) * 0.58
  const aligned = new Map<ReferenceBox, ReferenceBox>()
  for (const card of cards) {
    if (aligned.has(card)) continue
    const row = cards.filter(c => !aligned.has(c) && near(c, card)).sort((a, b) => a.x - b.x)
    if (row.length < 2 || row.some((b, i) => i > 0 && b.x + 6 < row[i - 1].x + row[i - 1].w))
      continue
    const matches = measured.filter(b => row.some(c => near(b, c) && Math.abs(b.x - c.x) < 21))
    const median = (numbers: number[]) =>
      numbers.sort((a, b) => a - b)[Math.floor(numbers.length / 2)]
    const refs = matches.length ? matches : row
    const top = median(refs.map(b => b.y))
    const foot = median(refs.map(b => b.y + b.h))
    const conflict = boxes.some(
      b =>
        !row.includes(b) &&
        b.role !== 'header' &&
        row.some(
          c => b.x + 2 < c.x + c.w && c.x + 2 < b.x + b.w && top + 12 < b.y + b.h && b.y + 12 < foot
        )
    )
    for (const c of row)
      aligned.set(c, {
        ...c,
        ...(!conflict && foot > top + 45 ? { y: top, h: foot - top } : {}),
        type: c.type === 'primary' ? 'indicator' : c.type
      })
  }
  const result = boxes.map(c => aligned.get(c) || c)
  const primaries = result
    .filter(b => b.type === 'primary' && b.role === 'metric')
    .sort((a, b) => b.w * b.h - a.w * a.h)
  if (primaries.length <= 1) return result
  const lead =
    primaries[0].w * primaries[0].h > primaries[1].w * primaries[1].h * 1.45
      ? primaries[0]
      : undefined
  return result.map(b => (b !== lead && primaries.includes(b) ? { ...b, type: 'indicator' } : b))
}

export function imageScene(
  picture: HTMLCanvasElement,
  profile: DesignProfile,
  local: ReferenceBox[],
  detected?: ReferenceBox[]
): TemplateScene {
  const surface = areaFill(picture)
  const known = detected?.length && detected.length >= 2 ? detected : []
  const boxes = alignPeerCards(
    known.length || local.length ? combineRegions(known, local) : fromBands(profile),
    local
  )
  // A dark banner over white panels (and vice versa) is a local accent.
  // Use the measured median for unambiguous surfaces. At mid-tones keep
  // the image reader's assessment, which can account for translucent art.
  const brightness = surface ? lightness(surface) : undefined
  const theme =
    brightness != null && brightness >= 220
      ? 'light'
      : brightness != null && brightness <= 55
      ? 'dark'
      : profile.theme ?? (brightness != null && brightness < 135 ? 'dark' : 'light')
  // Paired rails over continuous dark artwork are measured separately from
  // flat card surfaces. Rebuild the accents using editable native borders.
  const framed =
    theme === 'dark' &&
    local.some(b => b.role === 'feature') &&
    local.filter(b => b.role === 'plot').length >= 6 &&
    boxes.some(
      b =>
        b.role === 'feature' && local.some(p => p.role === 'feature' && p.x === b.x && p.w === b.w)
    )
  const parts: ReferencePart[] = boxes.map(region => {
    // Prefer measured edges when both observations describe the same panel.
    const delta = (b: ReferenceBox) =>
      Math.abs(b.x - region.x) +
      Math.abs(b.y - region.y) +
      Math.abs(b.w - region.w) +
      Math.abs(b.h - region.h)
    const measured =
      known.length && region.role !== 'metric'
        ? local.filter(b => delta(b) < 90).sort((a, b) => delta(a) - delta(b))[0]
        : undefined
    const box = measured
      ? {
          ...measured,
          role: region.role,
          type: region.type,
          color: region.color,
          size: region.size
        }
      : { ...region }
    // When vision is unavailable, a dark continuous centre flanked by
    // measured title strips is the artwork slot. Declare it before planning
    // so the drawing and its native picture use the same aspect ratio.
    if (
      box.role === 'feature' &&
      !box.type &&
      (profile.decoration === 'illustration' || (framed && !known.length))
    )
      box.type = 'illustration'
    const fill = areaFill(picture, box) || surface
    const palette = (profile.palette || []).filter(
      color => !fill || Math.abs(lightness(color) - lightness(fill)) > 42
    )
    const graph = !['header', 'metric', 'query', 'table'].includes(box.role)
    const board = framed && box.role !== 'query'
    const accent =
      palette.find(v => lightness(v) > 96 && lightness(v) < 212) ||
      palette[0] ||
      (theme === 'dark' ? '#f7f8fb' : '#202a36')
    if (box.role === 'share' && ['donut', 'ring', 'doughnut'].includes(box.type || ''))
      box.type = 'pie-donut'
    return {
      box,
      trim:
        board && box.role !== 'feature'
          ? box.role === 'header'
            ? 'headline'
            : 'strip'
          : undefined,
      appearance: {
        center:
          profile.heading === 'center' ||
          (box.role === 'header' && box.w <= 700 && Math.abs(box.x + box.w / 2 - 500) < 75),
        edge:
          !board && profile.surface === 'outlined' && box.role !== 'header'
            ? {
                borderActive: true,
                borderWidth: 1,
                borderStyle: 'solid',
                borderColor: mixColor(
                  accent,
                  fill || (theme === 'dark' ? '#09172a' : '#ffffff'),
                  26
                )
              }
            : undefined,
        title: { color: box.color, fontSize: box.size },
        panel: {
          backgroundColor: fill,
          backgroundColorSelect: true,
          borderRadius: board || profile.surface === 'flat' ? 0 : 10,
          ...(board && {
            innerImage:
              box.role === 'header' || box.role === 'feature'
                ? 'board/board_4.svg'
                : 'board/board_1.svg',
            innerImageColor: mixColor(accent, fill || '#061329', box.role === 'header' ? 90 : 62),
            innerPadding: 12
          })
        },
        colors: graph && fill ? seriesColors(picture, box, fill, palette) : palette
      }
    }
  })
  const top = Math.min(...parts.map(p => p.box.y))
  // The model may read the first cards slightly above their visible edge.
  // A measured title is still usable if it fits before the first real row.
  const mast = local.find(b => b.role === 'header' && b.y < 40 && b.w > 530 && b.h >= 34)
  if (!parts.some(p => p.box.role === 'header') && parts.length && top >= (mast ? 47 : 70))
    parts.unshift({
      box: {
        role: 'header',
        x: 10,
        y: 4,
        w: 980,
        h: Math.min(mast?.h ?? 110, top - 6)
      },
      trim: framed ? 'headline' : undefined,
      appearance: { center: !!mast || framed || profile.heading === 'center' }
    })
  return { canvas: { fill: surface, theme, colors: profile.palette }, parts }
}
