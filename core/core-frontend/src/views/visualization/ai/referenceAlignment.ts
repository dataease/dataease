import type { ReferenceBox } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { PageReference } from './referenceSelection'
import type { ReferenceLayout } from './referenceLayout'
import { screenBounds } from './referenceGroups'
import { assignment, bottom, centerX, centerY, right, type Bounds } from './referenceZones'
import { type ReviewGrid } from './renderComposition'

type Item = NativeCanvasSnapshot['componentData'][number]
export const geometry = (c: Item, grid?: ReviewGrid): Bounds =>
  grid ? { x: c.x - 1, y: c.y - 1, w: c.sizeX, h: c.sizeY } : screenBounds(c)

// Compare centres AND edges. An enlarged card in the correct column must
// not compensate for a misplaced focal point. Units are page thousandths.
export function difference(one: Bounds, other: Bounds) {
  const center = Math.hypot(centerX(one) - centerX(other), centerY(one) - centerY(other))
  const edge =
    (Math.abs(one.x - other.x) +
      Math.abs(right(one) - right(other)) +
      Math.abs(one.y - other.y) +
      Math.abs(bottom(one) - bottom(other))) /
    4
  return (center + edge) / 2
}

// A greedy match can give the only exact source slot to an unrelated plot
// and subsequently score the intended owner against the wrong column.
// Match the whole page first, then let surplus items share their nearest slot.
function locate(regions: ReferenceBox[], layout: ReferenceLayout) {
  const entries = Array.from(layout.parts)
  const cost = entries.map(([, z]) =>
    regions.map(r => {
      const b = z.box
      if (
        (r.role === 'header') !== (b.role === 'header') ||
        (r.role === 'query') !== (b.role === 'query') ||
        (r.type === 'primary') !== (b.type === 'primary')
      )
        return 1000
      const delta = difference(b, r)
      return delta > 320 ? 1000 : delta + (r.role === b.role ? 0 : 134)
    })
  )
  const choices = assignment(cost)
  return entries.map(([key, zone], i) => {
    const row = cost[i]
    const nearest = Math.min(...row)
    const index = (row[choices[i]] ?? 500) <= nearest + 98 ? choices[i] : row.indexOf(nearest)
    const source = nearest < 500 ? regions[index] : undefined
    return { key, box: zone.box, source }
  })
}

// Compare alternative section plans before rendering. A legal scene with
// fewer charts can still be a close adaptation; measure actual positions
// instead of penalising the author for having a different number of fields.
export function projectionError(regions: ReferenceBox[], layout: ReferenceLayout) {
  const pairs = locate(regions, layout)
  let total = 0,
    weight = 0,
    peak = 0
  for (const { box, source } of pairs) {
    const lead = box.type === 'primary'
    const factor = lead ? 4 : box.role === 'header' ? 1 : 2
    const delta = source ? difference(box, source) : 325
    total += factor * delta
    weight += factor
    if (lead) peak = Math.max(peak, delta)
  }
  return weight ? total / weight + peak * 0.25 : Infinity
}

export function recordSource(
  ref: PageReference,
  layout: ReferenceLayout,
  owner: (key: string) => string
) {
  ref.sourceRegions = new Map()
  for (const { key, source } of locate(ref.design.regions ?? [], layout)) {
    const id = owner(key)
    if (source && ref.placed?.has(id)) ref.sourceRegions.set(id, { ...source })
  }
}

export function alignment(ref: PageReference, page: NativeCanvasSnapshot, grid?: ReviewGrid) {
  if (!ref.sourceRegions?.size) return
  const actual = new Map(page.componentData.map(c => [c.id, geometry(c, grid)]))
  const width = grid?.columns ?? page.canvasStyleData.width
  const height = grid
    ? Math.max(...Array.from(actual.values(), bottom))
    : page.canvasStyleData.height
  if (!width || !height) return
  let weight = 0,
    total = 0,
    peak = 0
  const affected: string[] = []
  for (const [id, source] of ref.sourceRegions) {
    const item = actual.get(id)
    if (!item) return
    const box = {
      x: (item.x * 1000) / width,
      y: (item.y * 1000) / height,
      w: (item.w * 1000) / width,
      h: (item.h * 1000) / height
    }
    const error = difference(source, box)
    const lead = source.type === 'primary'
    const factor = lead ? 4 : source.role === 'header' ? 1 : 2
    total += error * factor
    weight += factor
    if (lead || source.role === 'header') peak = Math.max(peak, error)
    if (error > (lead ? 132 : 204)) affected.push(id)
  }
  return { mean: total / weight, peak, affected }
}
