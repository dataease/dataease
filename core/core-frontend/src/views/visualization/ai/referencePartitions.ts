import type { ReferenceBox } from '@/api/visualization/authoringTypes'
import { readingBands, projectRegions } from './referenceBlueprint'
import { area, bottom, centerY, intersection, right as edgeX, type Bounds } from './referenceZones'

// A few isolated numbers or a single dark plot are not a page layout. In
// particular the connected components of a translucent panel can be its
// unoccupied corners. Reject these fragments before they become fixed slots.
export function sparseRegions(boxes: ReferenceBox[]) {
  const content = boxes.filter(b => b.role !== 'header' && b.role !== 'query')
  return !content.length || content.reduce((s, b) => s + area(b), 0) < 435000
}

// A narrow patch of unused paper directly adjoining a much wider plot is
// often just its margin. Prefer continuous gutters over that fragment.
export function fragmentedSurface(panels: ReferenceBox[]) {
  return panels.some(
    p =>
      p.role === 'plot' &&
      p.w < 145 &&
      p.h > 160 &&
      panels.some(
        q =>
          q.w > 470 &&
          q.y <= p.y &&
          bottom(p) <= bottom(q) + 6 &&
          // Surface detection can cross a quiet margin before the plot is clipped.
          Math.min(Math.abs(edgeX(q) - p.x), Math.abs(edgeX(p) - q.x)) < Math.max(18, p.w / 2)
      )
  )
}

interface Edge {
  at: number
  strength: number
}

// A quiet gap between two gradients is a much stronger signal than a row
// of tick labels or bars. Look for continuous changes on both light and
// dark designs, including boundaries with a tiny difference in luminance.
function cuts(image: ImageData, across: boolean, start: number, end: number) {
  const { width, height, data } = image
  const span = across ? width : height
  const size = across ? height : width
  const step = across ? 4 : width * 4
  const from = Math.round((size * start) / 1000)
  const to = Math.round((size * end) / 1000)
  const edges: Edge[] = []
  for (let i = 1; i < span - 1; i++) {
    let changes = 0
    let strong = 0
    for (let j = from; j < to; j++) {
      const k = (across ? j * width + i : i * width + j) * 4
      if (data[k + 3] < 148) continue
      const delta = Math.max(
        Math.abs(data[k - step] - data[k + step]),
        Math.abs(data[k - step + 1] - data[k + step + 1]),
        Math.abs(data[k - step + 2] - data[k + step + 2])
      )
      if (delta > 5) changes++
      if (delta > 32) strong++
    }
    const strength = (changes - strong * 0.55) / (to - from)
    if (strength > 0.25) edges.push({ at: Math.round((i * 1000) / span), strength })
  }
  const peaks: Edge[] = []
  for (const edge of edges.sort((a, b) => b.strength - a.strength)) {
    if (!peaks.some(p => Math.abs(p.at - edge.at) < 22)) peaks.push(edge)
  }
  return peaks
}

export interface Partitions {
  sides: Bounds[]
  regions: ReferenceBox[]
  suspended?: ReferenceBox[][]
}

// Transparent cards can be connected to the paper even though the gutters
// run through both rails. A triangle of circles is meaningful only when it
// fits between those rails and above a shared, independently measured cut.
function suspendedPanels(
  pixels: ImageData,
  sides: Bounds[],
  dividers: Edge[],
  circles: ReferenceBox[]
) {
  if (circles.length !== 3) return
  const [left, right] = sides
  if (circles.some(c => c.x < edgeX(left) - 7 || edgeX(c) > right.x + 7 || c.y < left.y - 7)) return
  const ends = Math.max(...circles.map(bottom))
  const cutsBySide = sides.map(b =>
    cuts(pixels, false, b.x + 8, edgeX(b) - 8).filter(e => e.strength > 0.65)
  )
  const base = dividers.find(
    e =>
      e.at > ends + 100 &&
      e.at < 852 &&
      e.strength > 0.35 &&
      cutsBySide.every(line => line.some(v => Math.abs(v.at - e.at) < 26))
  )
  if (!base) return
  const rails = sides.map((side, i) => {
    const borders = [side.y]
    // The leading and trailing edge of a gutter can be detected separately.
    for (const edge of cutsBySide[i].sort((a, b) => a.at - b.at)) {
      if (edge.at - borders[borders.length - 1] < 140 || base.at - edge.at < 132) continue
      borders.push(edge.at)
    }
    borders.push(base.at, bottom(side))
    return borders.slice(1).map(
      (end, index): ReferenceBox => ({
        ...side,
        role: 'plot',
        y: borders[index] + 4,
        h: end - borders[index] - 8
      })
    )
  })
  return { split: base.at, rails }
}

export function recoverOutline(
  picture: HTMLCanvasElement,
  circles: ReferenceBox[] = []
): Partitions | undefined {
  if (picture.width < 480 || picture.height < 240) return
  const canvas = document.createElement('canvas')
  canvas.width = 480
  canvas.height = Math.round((480 * picture.height) / picture.width)
  const ctx = canvas.getContext('2d')
  if (!ctx) return
  ctx.drawImage(picture, 0, 0, canvas.width, canvas.height)
  const pixels = ctx.getImageData(0, 0, canvas.width, canvas.height)
  const edges = cuts(pixels, true, 95, 972)
  // Derive both column boundaries independently. Symmetry breaks ties,
  // but neither a mirrored edge nor a missing number can be invented.
  const pairs = edges
    .filter(e => e.at > 155 && e.at < 355)
    .flatMap(l =>
      edges
        .filter(r => r.at > 645 && r.at < 845 && Math.abs(r.at + l.at - 1000) < 95)
        .map(r => ({
          left: l.at,
          right: r.at,
          score: l.strength + r.strength - Math.abs(l.at + r.at - 1000) / 160
        }))
    )
  for (const { left, right } of pairs.sort((a, b) => b.score - a.score).slice(0, 3)) {
    const dividers = cuts(pixels, false, left + 5, right - 5)
    const head = dividers.find(e => e.at >= 38 && e.at <= 153 && e.strength > 0.56)
    if (!head) continue
    const top = head.at + 8
    const sides = [
      { x: 8, w: left - 13 },
      { x: right + 5, w: 987 - right }
    ].map(b => ({ ...b, y: top, h: 990 - top }))
    const raised = suspendedPanels(pixels, sides, dividers, circles)
    const split =
      raised?.split ?? dividers.find(e => e.at > top + 330 && e.at < 836 && e.strength > 0.64)?.at
    const center = { x: left + 5, y: top, w: right - left - 10, h: (split ?? 990) - top - 6 }
    const rings = raised ? circles : readingBands(picture, { ...center, role: 'feature' })
    if (!rings.length) continue
    const regions: ReferenceBox[] = [{ role: 'header', x: 8, y: 0, w: 984, h: head.at }, ...rings]
    if (split)
      regions.push({ role: 'plot', x: center.x, w: center.w, y: split + 5, h: 985 - split })
    return { regions, sides, suspended: raised?.rails }
  }
}

// A crop's heading is not a new page title. Map the reading back once,
// retaining independent views only. If the crop is unreadable, retain the
// rail as a resizable region and let the native planner split its contents.
export function fillRail(frame: Bounds, readings: ReferenceBox[]): ReferenceBox[] {
  const views = projectRegions(readings, frame).filter(
    b => b.role !== 'header' && b.role !== 'query' && b.w >= 45 && b.h >= 23
  )
  if (views.length >= 2 && views.length <= 16) return views
  const h = Math.floor((frame.h - 8) / 2)
  return [
    { ...frame, h, role: 'plot' },
    { ...frame, h, y: frame.y + h + 8, role: 'plot' }
  ]
}

// Prefer measured geometry when the full-image response merged the hub
// into a background illustration or resolved only one of the two rails.
// The diagram does not supply a metric, title, year or field binding.
export function completeOutline(outline: Partitions | undefined, boxes: ReferenceBox[]) {
  if (!outline || boxes.some(b => b.role === 'map')) return boxes
  const header = boxes.find(b => b.role === 'header') ?? outline.regions[0]
  const values = boxes.filter(
    b => b.role !== 'query' && b.role !== 'header' && b.y + b.h / 2 > header.y + header.h
  )
  const rails = outline.sides.map(parent =>
    values.filter(b => intersection(parent, b) > 0.62 * area(b))
  )
  const middle = values.filter(b => !rails.some(rail => rail.includes(b)))
  const cards = middle.filter(b => b.role === 'metric')
  if (!outline.suspended && !sparseRegions(boxes) && cards.length < 3) return boxes
  const views = middle.filter(b => b.role !== 'metric' && b.role !== 'feature')
  if (outline.suspended) {
    // Preserve any competing native plot in the middle of the image.
    const floor = outline.regions.at(-1)!
    if (views.some(b => centerY(b) < floor.y && b.w < 660)) return boxes
  }
  const core = outline.regions.slice(1).map(b => {
    if (b.role === 'metric') return b
    const match = views.find(v => intersection(v, b) > area(b) * 0.28)
    return match ? { ...match, x: b.x, y: b.y, w: b.w, h: b.h } : b
  })
  const parts = rails.flatMap((rail, i) =>
    rail.length >= 2 ? rail : outline.suspended?.[i] ?? fillRail(outline.sides[i], [])
  )
  const regions = [header, ...boxes.filter(b => b.role === 'query'), ...core, ...parts]
  return regions.length <= 40 ? regions : boxes
}
