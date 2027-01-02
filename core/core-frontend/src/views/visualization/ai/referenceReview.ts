import type { AuthoringRenderBox } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { PageReview } from './renderReviewRequest'
import type { DesignRejection } from './visualDesign'
import { alignment } from './referenceAlignment'
import { screenBounds, groupContainer, resizeBox } from './referenceGroups'
import type { PageReference } from './referenceSelection'
import { mixColor } from '@/utils/color'
import { colorHex } from './referenceImage'
import { colorContrast } from './renderContrast'
import { area, intersection, type Bounds } from './referenceZones'

type Item = NativeCanvasSnapshot['componentData'][number]

// Changing the ground of an indicator can strand its separate field
// label on a former background. Check the actual opaque native fill after
// each draft, including the name, suffix and value. Images and transparent
// overlays have to be measured on the rendered preview instead.
export function protectReferenceReading(page: NativeCanvasSnapshot, reference?: PageReference) {
  if (!reference?.placed) return
  const { features } = reference.design
  for (const c of page.componentData) {
    if (!reference.placed.has(c.id)) continue
    const view = page.canvasViewInfo?.[c.id]
    // The ring and the hole both use the plot radius as their base. An
    // outer-radius edit for label clearance must not erase the whole band.
    // Preserve the outer bounds and any space reserved for centre content.
    if (view?.type === 'pie-donut' && features.includes('charts')) {
      const { basicStyle, centerContent } = view.customAttr ?? {}
      if (basicStyle?.radius && basicStyle.innerRadius && !centerContent?.show) {
        const limit = Math.floor(basicStyle.radius * 0.75)
        if (limit > 0 && basicStyle.innerRadius > limit) basicStyle.innerRadius = limit
      }
      continue
    }
    if (!features.includes('colors')) continue
    const bg = c.commonBackground
    if (view?.type !== 'indicator' || !bg?.backgroundColorSelect || bg.backgroundImageEnable)
      continue
    const fill = bg.backgroundColor
    const black = colorContrast('#000000', fill)
    const white = colorContrast('#ffffff', fill)
    if (black == null || white == null) continue
    const fallback = black > white ? '#000000' : '#ffffff'
    const readable = (value: string, threshold: number) => {
      if (!value || (colorContrast(value, fill) ?? threshold) >= threshold) return value
      // Two readings from the same strip can fall on opposite sides of
      // the threshold after sampling. Keep their hue when it is legible.
      const hex = colorHex(value)
      if (hex) {
        for (const amount of [93, 84, 72, 55]) {
          const shade = mixColor(hex, fallback, amount)
          if ((colorContrast(shade, fill) ?? 0) >= threshold) return shade
        }
      }
      const options = [reference.paint?.page.ink, reference.paint?.page.light, fallback]
      return options.find(ink => ink && (colorContrast(ink, fill) || 0) >= threshold) || fallback
    }
    const name = view.customAttr?.indicatorName
    const title = view.customStyle?.text
    const value = view.customAttr?.indicator
    if (name?.show && name.color) name.color = readable(name.color, 4.5)
    if (title?.show && title.color) title.color = readable(title.color, 4.5)
    if (value?.color) value.color = readable(value.color, value.fontSize >= 24 ? 3 : 4.5)
    if (value?.suffixColor)
      value.suffixColor = readable(value.suffixColor, value.suffixFontSize >= 24 ? 3 : 4.5)
  }
}

// A sampled masthead and coloured KPI tiles are landmarks. Do not flatten
// them into neutral panels during automatic review. Normal editing and
// reference modes without colour matching are unaffected.
export function referenceFill(reference: PageReference | undefined, c: Item, chartType?: string) {
  const box = reference?.placed?.get(c.id)
  if (!box || !reference?.design?.features.includes('colors')) return
  const bg = c.commonBackground
  if (!bg?.backgroundColorSelect || bg.backgroundImageEnable) return
  const hex = colorHex(bg.backgroundColor)
  if (!hex) return
  if (box.role === 'header' && colorHex(reference.paint?.header?.fill) === hex) return hex
  if (chartType !== 'indicator') return
  const rgb = [1, 3, 5].map(i => parseInt(hex.slice(i, i + 2), 16))
  if (Math.max(...rgb) - Math.min(...rgb) >= 60) return hex
}

const distance = (a: Bounds, b: Bounds) => {
  const overlap = intersection(a, b)
  return 1 - overlap / Math.max(1, area(a) + area(b) - overlap)
}

// A divider follows the right edge. An icon keeps its size and is centred
// vertically. Whole-section artwork remains fixed in design coordinates.
function attached(kind: 'badge' | 'rule', source: Bounds, next: Bounds, item: Bounds): Bounds {
  return {
    ...item,
    x: item.x + next.x - source.x,
    y: item.y + next.y - source.y + (kind === 'badge' ? Math.round((next.h - source.h) / 2) : 0),
    w: item.w + (kind === 'rule' ? next.w - source.w : 0)
  }
}

export function followReference(
  reference: PageReference | undefined,
  before: NativeCanvasSnapshot,
  after: NativeCanvasSnapshot
) {
  const changed = new Set<string>()
  if (!reference?.ornaments?.size) return changed
  const prior = new Map(before.componentData.map(c => [c.id, c]))
  const current = new Map(after.componentData.map(c => [c.id, c]))
  for (const [id, { owner, kind }] of reference.ornaments) {
    const original = prior.get(owner),
      next = current.get(owner),
      decoration = current.get(id)
    if (!original || !next || !decoration) continue
    const { x, y, w } = attached(
      kind,
      screenBounds(original),
      screenBounds(next),
      screenBounds(decoration)
    )
    Object.assign(decoration.style, { left: x, top: y, width: w })
    changed.add(id)
  }
  return changed
}

// The compiler already adapted missing fields, inserted filters and changed
// resolution. Compare with those legal positions, never with example data or
// with the editor's current zoom. Check that the corresponding view actually
// rendered before treating a structural comparison as evidence.
export function checkReference<T extends NativeCanvasSnapshot>(task: PageReview<T>) {
  const targets = task.reference?.placed
  if (!targets?.size) return
  const samples = new Map(task.boxes.map(b => [b.id, b]))
  const anchors = new Map<string, Bounds>()
  for (const id of targets.keys()) {
    const b = samples.get(id)
    if (!b || !b.width || !b.height) return
    anchors.set(id, { x: b.x, y: b.y, w: b.width, h: b.height })
  }
  const underlays = task.base.componentData.filter(c => task.reference?.underlays?.has(c.id))
  const fills = new Map<string, string>()
  for (const c of task.base.componentData) {
    const fill = referenceFill(task.reference, c, task.base.canvasViewInfo?.[c.id]?.type)
    if (fill) fills.set(c.id, fill)
  }
  const reference = task.reference
  const baseline = reference && alignment(reference, task.base, task.grid)
  task.progress.checkedGeometry = true
  return (
    page: NativeCanvasSnapshot,
    measured: AuthoringRenderBox[],
    improves: boolean
  ): DesignRejection | undefined => {
    const current = new Map(page.componentData.map(c => [c.id, c]))
    const next = new Map(measured.map(b => [b.id, b]))
    // Contain / cover can move the visible frame while its outer rectangle
    // stays unchanged. These pictures were sized for specific reference slots.
    for (const layer of underlays) {
      const style = current.get(layer.id)?.style
      const link = task.reference?.ornaments?.get(layer.id)
      const source = link && targets.get(link.owner)
      const owner = link && current.get(link.owner)
      const root = task.reference?.assemblies?.has(layer.id)
      const assembly = Array.from(task.reference?.assemblies ?? []).find(([, members]) =>
        members.includes(layer.id)
      )
      const parent = assembly && current.get(assembly[0])
      const frame = parent && task.reference?.frames?.get(parent.id)
      const expected =
        frame && parent
          ? resizeBox(screenBounds(layer), frame, screenBounds(parent))
          : link && source && owner
          ? attached(link.kind, source, screenBounds(owner), screenBounds(layer))
          : screenBounds(layer)
      if (
        !style ||
        style.adaptation !== layer.style.adaptation ||
        expected.w < 1 ||
        distance(expected, { x: style.left, y: style.top, w: style.width, h: style.height }) >
          (root ? 0.32 : 0.04)
      )
        return { feedback: 'layout', affected: [link?.owner || layer.id] }
    }
    for (const [id, fill] of fills) {
      const item = current.get(id)
      if (item && referenceFill(task.reference, item, page.canvasViewInfo?.[id]?.type) !== fill)
        return { feedback: 'color', affected: [id] }
    }
    // A sequence of individually plausible edits can collectively undo
    // the chosen layout. Compare every candidate to the same original.
    if (reference && baseline) {
      const nextLayout = alignment(reference, page, task.grid)
      if (!nextLayout) return { feedback: 'unmeasured' }
      if (
        nextLayout.peak > baseline.peak + (improves ? 32 : 18) ||
        nextLayout.mean > baseline.mean + (improves ? 20 : 10) ||
        nextLayout.affected.some(id => !baseline.affected.includes(id))
      )
        return {
          feedback: 'layout',
          affected: nextLayout.affected.length ? nextLayout.affected : undefined
        }
    }
    const affected: string[] = []
    let total = 0
    for (const [id, box] of targets) {
      const component = current.get(id)
      const b = next.get(id)
      if (!component || !b || !b.width || !b.height)
        return { feedback: 'unmeasured', affected: [id] }
      const style = component.style
      const bounds = task.grid
        ? { x: component.x - 1, y: component.y - 1, w: component.sizeX, h: component.sizeY }
        : { x: style.left, y: style.top, w: style.width, h: style.height }
      const parent = task.reference && groupContainer(task.reference, id, current)
      if (parent && intersection(bounds, parent) < area(bounds) * 0.995)
        return { feedback: 'layout', affected: [id] }
      const drift = Math.max(
        distance(box, bounds),
        distance(anchors.get(id)!, { x: b.x, y: b.y, w: b.width, h: b.height })
      )
      // Inside a measured container redistribution is allowed. The dominant
      // reading must retain its prominence even when the font is repaired.
      const limit =
        box.type === 'primary' ? 0.26 : parent ? (improves ? 0.72 : 0.56) : improves ? 0.5 : 0.27
      total += parent ? drift * 0.55 : drift
      if (task.reference?.anchoredTitles?.has(id) ? drift > 0.035 : drift > limit) affected.push(id)
    }
    // An accessibility repair can move more than a cosmetic adjustment.
    // A rejected trial is restored by the ordinary visual design loop.
    if (affected.length || total / targets.size > (improves ? 0.21 : 0.13))
      return { feedback: 'layout', affected: affected.length ? affected : undefined }
  }
}

// Compare coarse blocks rather than individual glyphs or data marks. The
// review transport already contains an RGB565 rendering. Never persist it
// in page data, undo history or an application receipt.
function sampleBlocks(width: number, height: number, read: (x: number, y: number) => number) {
  const colors: number[] = []
  const columns = 20,
    rows = 12
  for (let j = 0; j < rows; j++)
    for (let i = 0; i < columns; i++) {
      let red = 0,
        green = 0,
        blue = 0
      for (let dy = 0; dy < 6; dy++)
        for (let dx = 0; dx < 6; dx++) {
          const v = read(
            Math.floor((width * (i + (dx + 0.5) / 6)) / columns),
            Math.floor((height * (j + (dy + 0.5) / 6)) / rows)
          )
          red += (v >> 11) * 8
          green += ((v >> 5) & 63) * 4
          blue += (v & 31) * 8
        }
      colors.push(red / 36, green / 36, blue / 36)
    }
  return colors
}

export function referenceColorCheck(reference?: PageReference) {
  const picture = reference?.picture
  if (
    !picture ||
    !reference.design.features.includes('colors') ||
    reference.design.mode !== 'layout'
  )
    return
  const reduced = document.createElement('canvas')
  reduced.width = 120
  reduced.height = 72
  const ctx = reduced.getContext('2d')
  if (!ctx) return
  ctx.drawImage(picture, 0, 0, reduced.width, reduced.height)
  const bytes = ctx.getImageData(0, 0, reduced.width, reduced.height).data
  const original = sampleBlocks(reduced.width, reduced.height, (x, y) => {
    const n = (y * reduced.width + x) * 4
    return ((bytes[n] & 248) << 8) | ((bytes[n + 1] & 252) << 3) | (bytes[n + 2] >> 3)
  })
  const frames = new WeakMap<object, number>()
  return (image: import('@/api/aiVisualization').ReviewPixels) => {
    const cached = frames.get(image)
    if (cached != null) return cached
    const data = atob(image.pixels)
    if (data.length !== image.width * image.height * 2) return
    const measured = sampleBlocks(image.width, image.height, (x, y) => {
      const n = (y * image.width + x) * 2
      return (data.charCodeAt(n) << 8) | data.charCodeAt(n + 1)
    })
    const difference =
      original.reduce((n, v, i) => n + Math.abs(v - measured[i]), 0) / original.length
    frames.set(image, difference)
    return difference
  }
}
