import type { DesignRect } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { PageReference } from './referenceSelection'
import type { ReferenceLayout } from './referenceLayout'
import { area, intersection, type Bounds } from './referenceZones'

type Tile = NativeCanvasSnapshot['componentData'][number]
type Page = NativeCanvasSnapshot & { componentIds: Record<string, string> }

export function screenBounds(c: Tile): Bounds {
  return { x: c.style.left, y: c.style.top, w: c.style.width, h: c.style.height }
}

export function applyScreenBounds(c: Tile, b: Bounds) {
  Object.assign(c.style, { left: b.x, top: b.y, width: b.w, height: b.h })
}

export function resizeBox(child: Bounds, from: Bounds, to: Bounds): Bounds {
  const x = (value: number) => to.x + Math.round(((value - from.x) * to.w) / from.w)
  const y = (value: number) => to.y + Math.round(((value - from.y) * to.h) / from.h)
  const left = x(child.x),
    top = y(child.y)
  return { x: left, y: top, w: x(child.x + child.w) - left, h: y(child.y + child.h) - top }
}

// Link only layers assembled by this generation. Intersection alone cannot
// tell an intentional title, child graph or ornament from another component.
export function registerGroups(page: Page, ref: PageReference, layout: ReferenceLayout) {
  if (!ref.placed?.size || page.canvasStyleData.dvType !== 'dataV') return
  const ids = page.componentIds
  const groups = ref.assemblies ?? new Map<string, string[]>()
  if (!ref.assemblies) {
    for (const [index, section] of (layout.sections ?? []).entries()) {
      const layer = layout.art.findIndex(
        a =>
          a.artwork === ref.paint?.layers.sections[index] &&
          a.box.x === section.group.frame.x &&
          a.box.y === section.group.frame.y
      )
      const key = ids['__reference_art_' + layer]
      if (layer < 0 || !key) continue
      const members = section.items.map(i => ids[i.chart.key])
      const heading = ids['__section_' + index]
      if (heading) members.push(heading)
      if (members.length) groups.set(key, members)
    }
  }
  ref.assemblies = groups
  ref.frames = new Map(page.componentData.map(c => [c.id, screenBounds(c)]))
}

export function movableGroups(
  ref: PageReference | undefined,
  items: Tile[],
  fixed?: ReadonlySet<string>
) {
  const groups = new Map<string, string[]>()
  if (!ref?.assemblies) return groups
  const current = new Map(items.map(t => [t.id, t]))
  for (const [key, members] of ref.assemblies) {
    const linked = [key, ...members]
    if (
      linked.some(id => {
        const c = current.get(id)
        return (
          !c ||
          c.isLock ||
          c.freeze ||
          c.style.rotate ||
          fixed?.has(id) ||
          ref.anchoredTitles?.has(id)
        )
      })
    )
      continue
    groups.set(key, members)
  }
  return groups
}

// The server can only request the parent rectangle. Recompute every member
// from the currently accepted snapshot. Rounding both edges prevents drift.
export function moveGroups(
  ref: PageReference | undefined,
  groups: Map<string, string[]>,
  before: NativeCanvasSnapshot,
  after: NativeCanvasSnapshot,
  requested: Map<string, DesignRect>,
  moved: Set<Tile>
) {
  if (!requested.size) return true
  const current = new Map(after.componentData.map(c => [c.id, c]))
  const old = new Map(before.componentData.map(c => [c.id, c]))
  for (const [key, rect] of requested) {
    const children = groups.get(key),
      parent = current.get(key)
    if (!children || !parent || rect.length !== 4 || !rect.every(Number.isSafeInteger)) return false
    const [x, y, w, h] = rect
    const from = screenBounds(old.get(key)!),
      to = { x, y, w, h }
    const guide = ref?.frames?.get(key)
    if (
      !guide ||
      x < 0 ||
      y < 0 ||
      x + w > after.canvasStyleData.width ||
      y + h > after.canvasStyleData.height ||
      w < guide.w * 0.79 ||
      h < guide.h * 0.79 ||
      w > guide.w * 1.23 ||
      h > guide.h * 1.23 ||
      intersection(to, guide) < area(guide) * 0.69
    )
      return false
    for (const id of children) {
      const item = current.get(id)
      if (!item || moved.has(item)) return false
      const b = screenBounds(old.get(id)!)
      const next = resizeBox(b, from, to)
      if (next.w < Math.min(b.w, 95) || next.h < Math.min(b.h, 43)) return false
      applyScreenBounds(item, next)
      moved.add(item)
    }
    applyScreenBounds(parent, to)
    moved.add(parent)
  }
  return true
}

export function groupContainer(ref: PageReference, id: string, page: Map<string, Tile>) {
  const parent = ref.limits?.get(id)
  if (!parent) return
  for (const [key, members] of ref.assemblies ?? []) {
    if (!members.includes(id)) continue
    const original = ref.frames?.get(key)
    const item = page.get(key)
    if (item && original) return resizeBox(parent, original, screenBounds(item))
  }
  return parent
}
