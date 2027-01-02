import type { Ornament, ReferenceBox, ReferencePart } from '@/api/visualization/authoringTypes'
import { mixColor } from '@/utils/color'
import { renderOrnaments } from '@/api/aiVisualization'
import {
  editorSessionFailure,
  temporaryReadConflict,
  uncertainResponse
} from '@/api/aiConversationDelivery'
import { waitForRecovery } from '@/views/common/ai-visualization/visualizationRecovery'
import type { VisualizationContext } from '@/views/common/ai-visualization/useVisualizationConversation'
import { areaFill, colorHex, lightness } from './referenceImage'
import { colorContrast } from './renderContrast'
import type { PageReference } from './referenceSelection'
import { area, centerX, centerY, intersection, type Bounds } from './referenceZones'

interface Paint {
  fill: string
  ink: string
  light: string
  accent: string
  graph: string[]
  tableBand?: string
}
interface OrnamentSet {
  paper?: string
  mast?: string
  ribbon?: string
  medallion?: string
  badge?: string
  ratio?: string
  stack?: string
  volume?: string
  rule?: string
  card?: string
  readout?: string
  sections: string[]
  protected?: string[]
}
export interface ReferencePaint {
  page: Paint
  header?: Paint
  panels: Paint[]
  layers: OrnamentSet
}
const rgb = (c: string) => [1, 3, 5].map(i => parseInt(c.slice(i, i + 2), 16))
const vivid = (c: string) => Math.max(...rgb(c)) - Math.min(...rgb(c)) >= 46
function distinct(palette: string[], target: string) {
  const [r, g, b] = rgb(target)
  return palette.every(c => {
    const [x, y, z] = rgb(c)
    return Math.hypot(x - r, y - g, z - b) > 55
  })
}

// Separate lettering and trim from the most frequent surface colour. Median
// and palette quantization alone both lose thin pale rules on saturated panels.
function accents(picture: HTMLCanvasElement, b: Bounds, fill: string) {
  const canvas = document.createElement('canvas')
  const w = (canvas.width = Math.min(420, Math.round((picture.width * b.w) / 1000)))
  const h = (canvas.height = Math.min(300, Math.round((picture.height * b.h) / 1000)))
  if (!w || !h) return []
  const ctx = canvas.getContext('2d')!
  ctx.imageSmoothingEnabled = false
  ctx.drawImage(
    picture,
    (b.x * picture.width) / 1000,
    (b.y * picture.height) / 1000,
    (b.w * picture.width) / 1000,
    (b.h * picture.height) / 1000,
    0,
    0,
    w,
    h
  )
  const pixels = ctx.getImageData(0, 0, w, h).data
  const buckets = new Map<number, number[]>()
  const lum = lightness(fill)
  for (let i = 0; i < pixels.length; i += 4) {
    const r = pixels[i],
      g = pixels[i + 1],
      blue = pixels[i + 2]
    if (pixels[i + 3] < 180 || Math.abs(0.21 * r + 0.72 * g + 0.07 * blue - lum) < 52) continue
    const key = (r >> 5) * 64 + (g >> 5) * 8 + (blue >> 5)
    const entry = buckets.get(key) ?? [0, 0, 0, 0]
    entry[0] += r
    entry[1] += g
    entry[2] += blue
    entry[3]++
    buckets.set(key, entry)
  }
  const palette: string[] = []
  for (const values of [...buckets.values()].sort((a, c) => c[3] - a[3])) {
    if (values[3] < Math.max(3, w * h * 0.00036)) break
    const color =
      '#' +
      values
        .slice(0, 3)
        .map(v =>
          Math.round(v / values[3])
            .toString(16)
            .padStart(2, '0')
        )
        .join('')
    if (distinct(palette, color)) palette.push(color)
    if (palette.length === 14) break
  }
  return palette
}

export function measurePaint(picture: HTMLCanvasElement, b: Bounds, base?: Paint): Paint {
  const fill = areaFill(picture, b) || base?.fill || '#ffffff'
  const dark = lightness(fill) < 140
  const palette = accents(picture, b, fill)
  const contrast = (color: string) => colorContrast(color, fill) || 0
  const ink =
    palette.filter(c => contrast(c) > 4.4).sort((a, c) => contrast(c) - contrast(a))[0] ||
    (dark ? '#fffaf3' : '#182540')
  const light =
    palette.find(c => vivid(c) && contrast(c) > 3.3) ||
    (base && contrast(base.light) > 3 ? base.light : ink)
  const accent =
    palette.find(c => vivid(c) && contrast(c) > 1.65 && contrast(c) < 4.4) ??
    mixColor(light, fill, 38)
  const graph = [light]
  for (const color of [...palette, ...(base?.graph || [])])
    if (vivid(color) && contrast(color) > 1.9 && distinct(graph, color)) graph.push(color)
  return { ink, fill, light, accent, graph }
}

// A table may reverse its header against a pale report. Only sample
// a broad, uninterrupted colour band. Ignore lettering, gridlines and
// narrow bars. Keep the colour alone, never the rendered source cells.
function tableBand(picture: HTMLCanvasElement, box: Bounds, background: string) {
  const c = document.createElement('canvas')
  const w = (c.width = 72)
  const h = (c.height = Math.min(80, Math.round((picture.height * box.h) / 2000)))
  if (h < 10) return
  const ctx = c.getContext('2d')!
  ctx.imageSmoothingEnabled = false
  ctx.drawImage(
    picture,
    (picture.width * box.x) / 1000,
    (picture.height * box.y) / 1000,
    (picture.width * box.w) / 1000,
    (picture.height * box.h) / 2000,
    0,
    0,
    w,
    h
  )
  const data = ctx.getImageData(0, 0, w, h).data
  let previous: string | undefined
  let thickness = 0
  for (let row = 0; row < h; row++) {
    let candidate: string | undefined
    const samples = new Map<number, number>()
    for (let i = row * w * 4; i < (row + 1) * w * 4; i += 4) {
      if (data[i + 3] < 180) continue
      const bucket = (data[i] >> 5) * 64 + (data[i + 1] >> 5) * 8 + (data[i + 2] >> 5)
      const hits = (samples.get(bucket) ?? 0) + 1
      samples.set(bucket, hits)
      if (hits <= w * 0.62) continue
      const color = '#' + [0, 1, 2].map(k => data[i + k].toString(16).padStart(2, '0')).join('')
      if ((colorContrast(color, background) ?? 0) >= 2.8) candidate = color
      break
    }
    thickness = candidate && previous && !distinct([previous], candidate) ? thickness + 1 : 1
    if (thickness >= 3) return candidate
    previous = candidate
  }
}

export function referencePaint(ref: PageReference): ReferencePaint | undefined {
  if (!ref.picture || ref.design.mode === 'palette') return
  if (!ref.design.features.includes('colors')) {
    if (!ref.design.features.includes('art')) return
    // Shape transfer also works when the author leaves colour transfer off.
    const page: Paint = {
      fill: '#142d4b',
      accent: '#245281',
      light: '#64bafa',
      ink: '#eef5ff',
      graph: []
    }
    return {
      page,
      panels: (ref.blueprint?.groups || []).map(() => ({ ...page })),
      layers: { sections: [] }
    }
  }
  const page = measurePaint(ref.picture, { x: 0, y: 0, w: 1000, h: 1000 })
  const picture = ref.picture
  const panels = (ref.blueprint?.groups || []).map(g => {
    const panel = measurePaint(picture, g.frame, page)
    const table = g.rows.flat().find(b => b.role === 'table')
    if (table) panel.tableBand = tableBand(picture, table, panel.fill)
    return panel
  })
  const band = ref.blueprint?.header ?? ref.scene.parts.find(p => p.box.role === 'header')?.box
  const header = band ? measurePaint(ref.picture, band, page) : undefined
  return { page, header, panels, layers: { sections: [] } }
}

// Detect a textured title band from both flanks. Keep the centre free for
// the author's own heading. A flat mast or an isolated logo is insufficient.
function texturedHeader(picture: HTMLCanvasElement, box: Bounds) {
  const sample = document.createElement('canvas')
  const w = (sample.width = 104),
    h = (sample.height = 16)
  const context = sample.getContext('2d')
  if (!context) return false
  context.drawImage(
    picture,
    (picture.width * box.x) / 1000,
    (picture.height * box.y) / 1000,
    (picture.width * box.w) / 1000,
    (picture.height * box.h) / 1000,
    0,
    0,
    w,
    h
  )
  const pixels = context.getImageData(0, 0, w, h).data
  const variation = (left: number) => {
    let rich = 0
    for (let x = left; x < left + 29; x++) {
      const values: number[] = []
      for (let y = 1; y < h - 1; y++) {
        const i = (w * y + x) * 4
        values.push((pixels[i] * 2 + pixels[i + 1] * 5 + pixels[i + 2] * 3) / 10)
      }
      values.sort((a, b) => a - b)
      if (values[11] - values[2] > 35) rich++
    }
    return rich >= 10
  }
  return variation(3) && variation(w - 32)
}

export async function paintOrnaments(
  ref: PageReference,
  ctx: VisualizationContext,
  signal: AbortSignal,
  sizes?: number[]
) {
  const paint = ref.paint
  if (!paint || !ref.design.features.includes('art')) return
  const { page, layers, panels } = paint
  const blueprint = ref.blueprint
  const screen = ctx.canvasType === 'dataV'
  const motif = blueprint?.motif ?? (ref.profile.surface === 'outlined' ? 'circuit' : 'soft')
  const requests: Ornament[] = []
  const bind: ((url: string) => void)[] = []
  function add(layer: Ornament['layer'], aspect: number, p: Paint, receive: (url: string) => void) {
    // A pale panel can have dark text and luminous trim. Keep its ink for
    // the numbers and recover the actual saturated accent for vector lines.
    const trim =
      lightness(p.fill) > 155 && p.light === p.ink
        ? [...p.graph, ...page.graph].find(
            c =>
              Math.max(...rgb(c)) - Math.min(...rgb(c)) > 96 &&
              (colorContrast(c, p.fill) || 0) >= 1.75
          )
        : undefined
    requests.push({
      layer,
      aspect: Math.round(Math.min(4000, Math.max(20, aspect * 100))),
      motif,
      colors: [p.fill, trim ?? p.light, p.accent]
    })
    bind.push(receive)
  }
  // A contrasting top band over plain panels belongs to the heading alone.
  // Do not propagate the mast's ornament to unrelated tables and KPIs.
  const standaloneHeader =
    paint.header &&
    (colorContrast(paint.header.fill, page.fill) ?? 0) >= 4.5 &&
    !blueprint?.groups.some(g => g.frame.motif) &&
    panels.filter(p => (colorContrast(p.fill, page.fill) ?? 0) < 1.5).length > panels.length / 2
  const stage = blueprint?.groups.some(g => g.frame.focalY)
  const decorative = !standaloneHeader && (motif === 'filigree' || motif === 'circuit')
  if (
    standaloneHeader &&
    paint.header &&
    blueprint?.header &&
    ref.picture &&
    texturedHeader(ref.picture, blueprint.header)
  ) {
    const band = blueprint.header
    const accent = paint.page.graph.find(c => (colorContrast(c, paint.header!.fill) ?? 0) > 1.4)
    add(
      'waves',
      (band.w * ref.picture.width) / (band.h * ref.picture.height),
      { ...paint.header, accent: accent || paint.header.accent },
      url => (layers.mast = url)
    )
  }
  if (!blueprint && paint.header && decorative) {
    const heading = ref.scene.parts.find(p => p.box.role === 'header')?.box
    if (heading?.type === 'mast-circuit' || heading?.type === 'mast-filigree')
      add(
        heading.type === 'mast-circuit' ? 'console' : 'mast',
        18,
        page,
        url => (layers.mast = url)
      )
  }
  const gentle = {
    ...page,
    fill: decorative
      ? mixColor(page.fill, lightness(page.fill) > 150 ? '#ffffff' : '#000000', 84)
      : page.fill,
    accent: mixColor(page.fill, page.accent, 90)
  }
  if (
    blueprint?.groups.some(g => g.frame.raised || g.rows.flat().some(b => b.type === 'medallion'))
  )
    add(
      'medallion',
      1,
      {
        ...page,
        light: stage
          ? page.graph.find(c => vivid(c) && (colorContrast(c, page.fill) ?? 0) >= 6) ?? page.light
          : page.light,
        accent: mixColor(page.fill, lightness(page.fill) > 150 ? page.accent : page.light, 68)
      },
      url => (layers.medallion = url)
    )
  if (blueprint && decorative) {
    add('paper', 16 / 9, gentle, url => (layers.paper = url))
    if (blueprint.header)
      add(motif === 'circuit' ? 'console' : 'mast', 18, page, url => (layers.mast = url))
    add(
      'card',
      2.4,
      { ...page, accent: mixColor(page.fill, page.light, 87) },
      url => (layers.card = url)
    )
    if (screen) {
      if (stage) add('readout', 1.76, gentle, url => (layers.readout = url))
      const stepped = blueprint.groups.every(g => g.frame.stepped)
      add(stepped ? 'tab' : 'ribbon', stepped ? 12 : 9, page, url => (layers.ribbon = url))
      if (blueprint.groups.some(g => !g.primary && !g.frame.plain && g.frame.w < 340)) {
        for (const icon of ['badge', 'ratio', 'stack', 'volume'] as const)
          add(icon, 1, page, url => (layers[icon] = url))
      }
      add('rule', 12, page, url => (layers.rule = url))
    }
  }
  if (blueprint)
    blueprint.groups.forEach((group, i) => {
      // The dashboard can draw a feature inside its own native chart.
      // Never add a floating component across adjacent grid cells.
      if (!screen && !(decorative && group.primary && (!group.frame.plain || group.frame.focalY)))
        return
      const p = panels[i],
        f = group.frame
      const primary = group.primary
      const light = primary
        ? page.light
        : lightness(p.light) - lightness(p.fill) > 44
        ? p.light
        : page.light
      const accent = primary ? mixColor(p.fill, light, 76) : mixColor(p.fill, p.accent, 88)
      const aspect = screen ? (f.w * 16) / (f.h * 9) : (f.w * 24) / (f.h * 9)
      const orbit =
        (['orbit-0', 'orbit-1', 'orbit-2', 'orbit-3'] as const)[(sizes?.[i] ?? 5) - 1] ?? 'orbit'
      const kind = f.focalY
        ? 'stage'
        : stage && f.plain && f.w < 335
        ? f.x > 500
          ? 'wing-right'
          : 'wing'
        : f.raised
        ? 'sphere'
        : f.radial
        ? orbit
        : primary
        ? 'feature'
        : 'frame'
      add(kind, aspect, { ...p, light, accent }, url => (layers.sections[i] = url))
      // A dashboard paints this sign inside a native indicator. Offer a
      // lower-glare version of the same design for text protection. Only
      // a measured, successful contrast repair gets to use this alternative.
      if (!screen && kind === 'feature') {
        const fill = mixColor(p.fill, lightness(p.ink) > 140 ? '#000000' : '#ffffff', 68)
        add(
          kind,
          aspect,
          { ...p, fill, light: mixColor(fill, light, 62), accent: mixColor(fill, p.fill, 78) },
          url => {
            const alternatives = (layers.protected ??= [])
            alternatives[i] = url
          }
        )
      }
    })
  if (!requests.length) return
  // Rendering the same shapes always returns the same content-addressed
  // files. Retry just that operation on a transient transport failure.
  signal.throwIfAborted()
  const urls = await renderOrnaments(ctx, requests, signal).catch(async error => {
    if (
      signal.aborted ||
      editorSessionFailure(error) ||
      !(uncertainResponse(error) || temporaryReadConflict(error))
    )
      throw error
    await waitForRecovery(400, signal)
    return renderOrnaments(ctx, requests, signal)
  })
  signal.throwIfAborted()
  if (
    !Array.isArray(urls) ||
    urls.length !== requests.length ||
    !urls.every(url => /^\/static-resource\/ai-art-picture-[a-f0-9]{32}\.svg$/.test(url))
  )
    throw Error('Incomplete reference artwork')
  urls.forEach((url, i) => bind[i](url))
}

// Compare hue independently of brightness. Several quantized shades of one
// sector should not crowd the other sampled series out of a small ring.
function differentHue(lead: string, other: string) {
  const channels = (color: string) => {
    const values = rgb(color)
    const low = Math.min(...values)
    return values.map(channel => (channel - low) / Math.max(1, Math.max(...values) - low))
  }
  const a = channels(lead),
    b = channels(other)
  return a.some((channel, i) => Math.abs(channel - b[i]) > 0.37)
}

// A projected cell can move or expand when adjacent views are combined.
// Sample the matching original chart, not the new rectangle (which might
// now contain a heading or the background of a neighbouring panel).
function plotPalette(ref: PageReference, box: ReferenceBox, panel: Paint) {
  const { fill } = panel
  const plots = ['share', 'rank', 'trend', 'plot', 'feature']
  if (!ref.picture || !plots.includes(box.role) || box.type === 'primary') return []
  const distance = ({ box: b }: ReferencePart) =>
    Math.hypot(centerX(b) - centerX(box), centerY(b) - centerY(box))
  // A projected plot can become a ranked bar or a dual-axis view after
  // data binding. Prefer an overlapping, measured plot over panel lettering.
  const nearby = ref.scene.parts
    .filter(part => plots.includes(part.box.role))
    .sort((a, b) => distance(a) - distance(b))
  const match =
    nearby.find(p => p.box.role === box.role) ??
    nearby.find(p => intersection(p.box, box) > Math.max(area(p.box), area(box)) * 0.48)
  if (!match) return []
  const graph: string[] = []
  const colors = [...(match.appearance.colors ?? []), ...accents(ref.picture, match.box, fill)]
  if (box.role === 'share') colors.push(...panel.graph, ...(ref.paint?.page.graph ?? []))
  const contrast = lightness(fill) < 140 ? 2.8 : 1.4
  for (const value of colors) {
    const c = colorHex(value)
    if (c && vivid(c) && (colorContrast(c, fill) ?? 0) > contrast && distinct(graph, c))
      graph.push(c)
  }
  return graph
}

// The final chart can be a ring even when the measured slot was a generic
// plot. Keep the original lead and prefer other observed hues before using
// lighter and darker shades of it on a monochrome page.
export function sectorColors(palette: string[], paper: string) {
  if (!palette.length) return []
  const first = palette[0]
  const graph: string[] = []
  for (const color of palette) if (distinct(graph, color)) graph.push(color)
  for (let i = 1; i < Math.min(4, graph.length); i++) {
    const chosen = graph.slice(0, i)
    const next = graph.findIndex(
      (c, index) => index >= i && chosen.every(prev => differentHue(prev, c))
    )
    if (next < 0) break
    if (next > i) graph.splice(i, 0, ...graph.splice(next, 1))
  }
  if (graph.length >= 4) return graph.slice(0, 12)
  const threshold = lightness(paper) < 135 ? 2.8 : 1.4
  const add = (c: string) => {
    if ((colorContrast(c, paper) ?? 0) > threshold && distinct(graph, c)) graph.push(c)
  }
  for (const tint of [54, 18, 78, 36]) {
    for (const end of ['#000000', '#ffffff']) add(mixColor(first, end, tint))
  }
  // Mid-tone backgrounds sometimes leave fewer than three usable shades.
  // Tint a contrasting endpoint along each colour channel, retaining the
  // measured lead. Never reuse an indistinguishable or low-contrast swatch.
  if (graph.length < 3) {
    for (const end of ['#ffffff', '#000000']) {
      const target = mixColor(first, end, 12)
      const channels =
        end === '#ffffff' ? ['#00ffff', '#ffff00', '#ff00ff'] : ['#ff0000', '#0000ff', '#00ff00']
      for (const c of [
        target,
        ...channels.flatMap(t => [mixColor(target, t, 68), mixColor(target, t, 46)])
      ]) {
        if (graph.length >= 3) break
        add(c)
      }
    }
  }
  return graph.slice(0, 12)
}

export function paintPart(ref: PageReference, box: ReferenceBox, group?: number): ReferencePart {
  const source = ref.scene.parts.find(p => p.box.x === box.x && p.box.y === box.y)
  const paint = ref.paint
  const background = group == null ? paint?.page : paint?.panels[group]
  let p = background
  const section = group == null ? undefined : ref.blueprint?.groups[group]
  if (section?.observed && p && ref.picture && box.role === 'metric') {
    const original = section.rows.flat()
    const index = original.findIndex(
      c =>
        c.role === box.role &&
        Math.abs(c.x - box.x) < 16 &&
        Math.abs(c.w - box.w) < 35 &&
        Math.abs(c.y - box.y) < 45
    )
    const measured = section.observed.flat()[index]
    if (measured) {
      const sample = measurePaint(ref.picture, measured, p)
      if (distinct([p.fill], sample.fill)) p = sample
    }
  }
  const appearance = { ...source?.appearance }
  if (!p) return { box, appearance }
  const axis = {
    axisLabel: { color: p.ink, fontSize: 12 },
    axisLine: { lineStyle: { color: mixColor(p.ink, p.fill, 53) } },
    splitLine: { lineStyle: { color: mixColor(p.ink, p.fill, 19), width: 1 } }
  }
  const grid = mixColor(p.fill, p.ink, 82)
  const dark = lightness(p.fill) < 140
  const tableHead = p.tableBand ?? mixColor(p.fill, dark ? '#000000' : p.light, dark ? 79 : 80)
  const headerInk =
    p.tableBand && (colorContrast(p.light, tableHead) ?? 0) < 4.5
      ? (colorContrast('#ffffff', tableHead) ?? 0) > (colorContrast('#111111', tableHead) ?? 0)
        ? '#ffffff'
        : '#111111'
      : p.light
  const radial = group != null && ref.blueprint?.groups[group]?.frame.radial
  const distinctPanel = p !== background
  const staged = ref.blueprint?.groups.some(g => g.frame.focalY)
  if (staged) {
    const bright = p.graph.filter(c => (colorContrast(c, p.fill) ?? 0) >= 3)
    p = { ...p, graph: [...new Set([...bright, ...p.graph])] }
  }
  const primary = box.type === 'primary'
  // A repeated reading and its heading may be different colours. Sample
  // the value line separately and leave the final contrast check to the view.
  const card =
    section?.frame.tiled && !dark && box.role === 'metric' && !primary && ref.picture
      ? section.rows.flat().find(b => b.role === 'metric' && intersection(b, box) > area(b) * 0.5)
      : undefined
  const paper = p.fill
  const numberColor =
    card && ref.picture
      ? accents(ref.picture, { ...card, y: card.y + card.h * 0.46, h: card.h * 0.54 }, paper).find(
          c => vivid(c) && lightness(c) > 65 && (colorContrast(c, paper) ?? 0) > 2
        )
      : undefined
  const ink =
    numberColor ??
    (primary || distinctPanel
      ? p.ink
      : paint &&
        paint.page.light &&
        p.light === p.ink &&
        (colorContrast(paint.page.light, p.fill) || 0) > 2.5
      ? paint.page.light
      : p.light)
  const style = {
    ...appearance,
    center: true,
    panel: {
      backgroundColor: p.fill,
      backgroundColorSelect: true,
      borderRadius: 0,
      innerPadding: 6
    },
    edge: undefined,
    colors: [
      ...new Set([
        ...plotPalette(ref, box, p),
        ...p.graph,
        ...(source?.appearance.colors || []),
        ...(paint?.page.graph || [])
      ])
    ],
    title: {
      color: p.ink,
      show: box.role !== 'metric' || primary,
      fontSize: box.role === 'metric' ? 15 : 17,
      hPosition: 'left',
      isBolder: true
    },
    indicator: { color: ink },
    indicatorName: {
      show: box.role === 'metric' && !primary,
      namePosition: 'top',
      nameValueSpacing: 8,
      fontSize: 16,
      color: p.ink
    },
    legend: { color: p.ink, fontSize: 12 },
    label: { color: p.ink, fontSize: 12 },
    tableHeader: {
      tableHeaderBgColor: tableHead,
      tableHeaderFontColor: headerInk,
      tableHeaderFontSize: 14,
      tableTitleHeight: 36
    },
    tableCell: {
      tableFontColor: p.ink,
      tableItemBgColor: mixColor(p.fill, p.ink, 95),
      tableItemSubBgColor: mixColor(p.fill, p.ink, 90),
      tableItemFontSize: 13,
      tableItemHeight: 36
    },
    basic: {
      gradient: dark,
      tableBorderColor: grid,
      lineArea: true,
      lineSmooth: true,
      lineAreaGradient: true
    },
    xAxis: axis,
    yAxis: axis,
    yAxisExt: axis
  }
  if (staged && box.type === 'medallion') {
    style.indicator.color = p.ink
    return { box: { ...box, color: p.ink }, appearance: style }
  }
  if (section?.frame.focalY) {
    style.indicator.color = p.ink
    style.title.show = false
    style.indicatorName.show = true
    style.indicatorName.nameValueSpacing = 5
    return { box: { ...box, color: p.ink }, appearance: style }
  }
  if (radial && paint) {
    const foreground =
      paint.page.graph.find(c => rgb(c)[0] > 205 && rgb(c)[1] > 142 && rgb(c)[2] < 150) ||
      paint.page.light
    if (section?.frame.raised) {
      style.title.show = false
      style.indicatorName.show = true
      style.indicatorName.fontSize = 14
      style.indicatorName.nameValueSpacing = 5
      style.indicator.color = p.light
      return { box: { ...box, color: p.light }, appearance: style }
    }
    style.indicator.color = foreground
    if (style.indicatorName) style.indicatorName.color = p.ink
    style.title.color = p.ink
    return { box: { ...box, color: foreground }, appearance: style }
  }
  return { box: { ...box, color: box.role === 'metric' ? ink : p.ink }, appearance: style }
}

// Query controls are native and keep the bindings and button actions made by
// the editor. Only the surrounding tile and the control colours are themed.
export function styleReferenceQuery(paint: ReferencePaint, settings: object, background: object) {
  const { fill, ink, light } = paint.page
  const surface = mixColor(fill, ink, 94)
  const button = (colorContrast(light, surface) || 0) > 3 ? light : ink
  Object.assign(settings, {
    labelColor: ink,
    titleColor: ink,
    color: ink,
    text: ink,
    bgColor: surface,
    btnColor: button,
    labelColorBtn: (colorContrast(fill, button) || 0) > 3 ? fill : surface,
    borderColor: mixColor(ink, fill, 48)
  })
  Object.assign(background, { backgroundColorSelect: true, backgroundColor: surface })
}
