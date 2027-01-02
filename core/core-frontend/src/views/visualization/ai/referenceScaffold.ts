import type { DesignProfile, ReferenceBox, TemplateScene } from '@/api/visualization/authoringTypes'
import { bottom, centerX, centerY, envelope, right, type Bounds } from './referenceZones'
import {
  distribute,
  inner,
  type Blueprint,
  type BlueprintGroup,
  type RegionFrame
} from './referenceBlueprint'

const metric = (b: ReferenceBox) => b.role === 'metric'
const median = (values: number[]) => values.sort((a, b) => a - b)[Math.floor(values.length / 2)]

// Symmetric satellite readings, and a central one between them. A planar
// row of KPIs with a single large font is not a radial display.
function orbit(cards: ReferenceBox[]) {
  if (cards.length < 5) return
  const all = envelope(cards)
  const hub = cards.find(
    c =>
      Math.abs(centerX(c) - centerX(all)) < all.w * 0.12 &&
      Math.abs(centerY(c) - centerY(all)) < all.h * 0.28
  )
  if (!hub) return
  const left = cards.filter(c => centerX(c) < centerX(hub) - all.w * 0.18)
  const rightSide = cards.filter(c => centerX(c) > centerX(hub) + all.w * 0.18)
  if (left.length < 2 || rightSide.length < 2) return
  const extremes = (values: ReferenceBox[]) => {
    const sorted = [...values].sort((a, b) => centerY(a) - centerY(b))
    return [sorted[0], sorted.at(-1)!]
  }
  const [nw, sw] = extremes(left)
  const [ne, se] = extremes(rightSide)
  const between = (a: ReferenceBox, b: ReferenceBox) =>
    centerY(b) - centerY(a) > all.h * 0.25 && Math.abs(centerX(a) - centerX(b)) < all.w * 0.18
  if (!between(nw, sw) || !between(ne, se)) return
  // A panoramic read can displace a small satellite vertically. Require
  // paired flanks and a genuine break in both rows, not an exact pixel match.
  if (
    (centerY(nw) + centerY(ne)) / 2 >= centerY(hub) ||
    (centerY(sw) + centerY(se)) / 2 <= centerY(hub)
  )
    return
  return [hub, nw, ne, sw, se]
}

// Some readings describe only the digits, others include the backdrop.
// Reconstruct a candidate from adjacent edges before inspecting its pixels.
// The candidate on its own cannot create additional metric slots.
export function centerCandidate(items: ReferenceBox[]) {
  const merged = items.find(b => metric(b) && b.w >= 280 && b.h >= 305)
  if (merged) return merged
  const plots = items.filter(b => !['header', 'query'].includes(b.role))
  if (plots.length < 5) return
  const span = envelope(plots)
  if (span.w < 650) return
  const mid = centerX(span)
  const core = plots.filter(b => metric(b) && Math.abs(centerX(b) - mid) < span.w * 0.08)
  if (core.length !== 1 || orbit(plots.filter(metric))) return
  const lead = core[0]
  const left = plots.filter(b => right(b) < mid - span.w * 0.14 && b.w > span.w * 0.14)
  const rhs = plots.filter(b => b.x > mid + span.w * 0.14 && b.w > span.w * 0.14)
  if (left.length < 2 || rhs.length < 2) return
  const x = median(left.map(right)),
    w = median(rhs.map(b => b.x)) - x
  if (w < span.w * 0.29 || w > span.w * 0.66 || Math.abs(x + w / 2 - centerX(lead)) > w * 0.16)
    return
  const vertical = items.filter(b => b !== lead && b.x < mid && right(b) > mid)
  const y = Math.max(span.y, ...vertical.filter(b => bottom(b) <= lead.y).map(bottom))
  const h = Math.min(bottom(span), ...vertical.filter(b => b.y >= bottom(lead)).map(b => b.y)) - y
  if (h < 310 || centerY(lead) < y + h * 0.25 || centerY(lead) > y + h * 0.75) return
  if (
    plots.some(
      b =>
        !metric(b) && centerX(b) > x && centerX(b) < x + w && centerY(b) > y && centerY(b) < y + h
    )
  )
    return
  return { ...lead, x, y, w, h }
}

export function recoverCenter(whole: ReferenceBox[], parent: ReferenceBox, detail: ReferenceBox[]) {
  const values = detail.filter(metric)
  const center = orbit(values)
  if (!center) return whole
  const keep = whole.filter(
    b =>
      b !== parent &&
      !(
        metric(b) &&
        centerX(b) >= parent.x &&
        centerX(b) <= right(parent) &&
        centerY(b) >= parent.y &&
        centerY(b) <= bottom(parent)
      )
  )
  return keep.length + center.length <= 40 ? [...keep, ...center] : whole
}

// Give the focal number its own surface, with a clear corridor on each
// side. All five values remain separate native views with disjoint bounds.
export function orbitBoxes(frame: RegionFrame, items: ReferenceBox[]) {
  const { x, y, w, h } = frame
  const side = Math.floor(w * 0.28)
  const core = Math.floor(w * 0.36)
  return items.map((b, i) => {
    if (!i)
      return {
        ...b,
        type: 'primary',
        x: x + Math.round((w - core) / 2),
        w: core,
        y: y + Math.round(h * 0.33),
        h: Math.round(h * 0.34)
      }
    const columns = items.length > 2 ? 2 : 1
    const count = Math.ceil((items.length - 1) / columns)
    const slot = Math.min(0.27, 0.76 / count)
    const offset = count === 1 ? 0.5 : 0.26 + (Math.floor((i - 1) / columns) * 0.48) / (count - 1)
    return {
      ...b,
      type: 'indicator',
      w: side,
      h: Math.round(h * slot),
      x: x + (i % 2 ? 0 : w - side),
      y: y + Math.round(h * (offset - slot / 2))
    }
  })
}

// Three or more metrics can be suspended above an illustration. An inferred
// circle alone is not enough to remap a chart. Confirm the subject area too.
function elevated(items: ReferenceBox[], circles: ReferenceBox[]) {
  const subject = items.find(
    b => b.role === 'feature' && b.w >= 252 && b.h >= 135 && Math.abs(centerX(b) - 500) < 130
  )
  if (!subject) {
    // A low-contrast illustration is sometimes absent from the reading.
    // Recover it only when 3 measured rings coincide with actual badges
    // and no plot, table or map competes for the same space. Both rails
    // are still independently required by columnBlueprint.
    if (circles.length !== 3) return
    const group = envelope(circles)
    const cards = items.filter(
      b =>
        metric(b) &&
        circles.some(
          c =>
            Math.abs(centerX(c) - centerX(b)) <= c.w * 0.65 &&
            Math.abs(centerY(c) - centerY(b)) <= c.h * 0.65
        )
    )
    if (
      cards.length < 2 ||
      cards.length > 3 ||
      items.some(
        b =>
          !cards.includes(b) &&
          centerX(b) > group.x &&
          centerX(b) < right(group) &&
          centerY(b) > group.y &&
          centerY(b) < bottom(group)
      )
    )
      return
    const inset = Math.round(group.w * 0.045)
    const feature = { ...group, x: group.x - inset, w: group.w + inset * 2 }
    return { feature, subject, cards, marks: circles }
  }
  // A model may report only the exposed bottom of the artwork. Use the
  // actual perimeter of the badges above it to recover the whole group.
  const preceding = items.filter(
    b =>
      metric(b) &&
      centerY(b) < bottom(subject) &&
      centerY(b) < subject.y + subject.h * 0.67 &&
      Math.abs(centerX(b) - centerX(subject)) < subject.w * 0.6
  )
  const feature =
    subject.h < 310 && preceding.length >= 2
      ? { ...subject, ...envelope([subject, ...preceding]) }
      : subject
  const inside = (b: Bounds) =>
    centerX(b) > feature.x - 10 &&
    centerX(b) < right(feature) + 10 &&
    centerY(b) > feature.y - 10 &&
    centerY(b) < bottom(feature)
  const cards = items.filter(b => metric(b) && inside(b))
  const outlines = circles.filter(inside)
  const marks = outlines.length === 3 ? outlines : cards
  if (marks.length !== 3 || cards.length > 3) return
  const [left, top, rightmost] = [...marks].sort((a, b) => centerX(a) - centerX(b))
  if (
    Math.abs(centerX(top) - centerX(feature)) > feature.w * 0.16 ||
    centerX(top) - centerX(left) < feature.w * 0.2 ||
    centerX(rightmost) - centerX(top) < feature.w * 0.2 ||
    Math.min(centerY(left), centerY(rightmost)) - centerY(top) < feature.h * 0.07 ||
    Math.max(centerY(left), centerY(rightmost)) > feature.y + feature.h * 0.78
  )
    return
  return { feature, subject, cards, marks: [top, left, rightmost] }
}

export function raisedBoxes(frame: RegionFrame, items: ReferenceBox[]) {
  const gap = Math.max(5, Math.round(frame.w * 0.022))
  const columns = items.length
  const span = Math.floor((frame.w - (columns + 1) * gap) / columns)
  const h = Math.min(Math.round(frame.h * 0.43), Math.round(span * 1.85))
  const order = columns === 3 ? [1, 0, 2] : [...items.keys()]
  return items.map((box, i) => ({
    ...box,
    type: i ? 'indicator' : 'primary',
    x: frame.x + gap + order[i] * (span + gap),
    w: span,
    y:
      frame.y +
      Math.round(frame.h * (columns === 3 ? (i === 0 ? 0.02 : i === 1 ? 0.22 : 0.14) : 0.06)),
    h
  }))
}

function rowsOf(items: ReferenceBox[]) {
  const rows: ReferenceBox[][] = []
  for (const item of [...items].sort((a, b) => centerY(a) - centerY(b))) {
    const row = rows.find(r =>
      r.every(
        c =>
          Math.abs(centerY(c) - centerY(item)) < Math.max(14, Math.min(item.h, c.h) * 0.55) &&
          (right(c) <= item.x + 7 || right(item) <= c.x + 7)
      )
    )
    const entry = item.type === 'primary' ? { ...item, type: 'indicator' } : item
    if (row) row.push(entry)
    else rows.push([entry])
  }
  return rows.map(row => row.sort((a, b) => a.x - b.x))
}

// A vision reading can merge a row of similar badges into the large chart
// below it. Trust the local fills only when both side columns independently
// delimit the row. A bar stack inside one chart has no such matching panel.
function centerBand(content: ReferenceBox[], measured: ReferenceBox[]): ReferenceBox[] | undefined {
  const cards = measured.filter(b => metric(b) && b.y >= 40 && b.y < 220 && b.w >= 92)
  const peers = cards
    .map(c =>
      cards.filter(
        b => Math.abs(b.y - c.y) < 12 && Math.abs(b.h - c.h) < 16 && Math.abs(b.w - c.w) < 24
      )
    )
    .sort((a, b) => b.length - a.length)[0]
  if (!peers || peers.length < 3) return
  peers.sort((a, b) => a.x - b.x)
  const band = envelope(peers)
  if (
    band.x < 135 ||
    right(band) > 865 ||
    Math.abs(centerX(band) - 500) > 75 ||
    peers.some((c, i) => i && (c.x < right(peers[i - 1]) - 2 || c.x > right(peers[i - 1]) + 25))
  )
    return
  const rails = measured.filter(
    b =>
      b.role === 'plot' &&
      Math.abs(b.y - band.y) < 35 &&
      b.w >= 135 &&
      bottom(b) > bottom(band) + 50
  )
  if (
    !rails.some(b => Math.abs(right(b) - band.x) < 25) ||
    !rails.some(b => Math.abs(b.x - right(band)) < 25)
  )
    return
  const within = (b: Bounds) => centerX(b) > band.x && centerX(b) < right(band)
  const middle = content.filter(within)
  if (middle.some(b => b.type === 'illustration' || b.type === 'primary')) return
  const measuredPlot = measured.find(
    b =>
      b.role === 'plot' &&
      b.h >= 360 &&
      Math.abs(b.x - band.x) < 26 &&
      Math.abs(b.w - band.w) < 36 &&
      Math.abs(b.y - bottom(band)) < 42
  )
  const main = middle.find(
    b =>
      (b.role === 'map' || b.role === 'feature') &&
      Math.abs(centerX(b) - centerX(band)) < 60 &&
      b.w > band.w * 0.52 &&
      b.h >= 300
  )
  const focus = main ?? measuredPlot
  if (!focus || bottom(focus) - bottom(band) < 300) return
  // Preserve additional views that really belong below the focal chart.
  // Ambiguous subdivisions are left with the original reading.
  const extra = middle
    .filter(b => b !== main && centerY(b) > bottom(band))
    .map(b => {
      const aligned = measured.find(
        m =>
          m.role === 'plot' &&
          m.y >= bottom(focus) &&
          Math.abs(m.x - b.x) < 24 &&
          Math.abs(right(m) - right(b)) < 24
      )
      return aligned ? { ...b, y: aligned.y, h: aligned.h } : b
    })
  if (extra.some(b => b.y < bottom(focus) - 42)) return
  const sides = content
    .filter(
      b =>
        !within(b) &&
        !(
          metric(b) &&
          centerY(b) < bottom(band) &&
          rails.some(r => centerX(b) > r.x && centerX(b) < right(r) && centerY(b) >= r.y)
        )
    )
    .map(
      (b): ReferenceBox =>
        b.type === 'illustration' && b.w < 250 ? { ...b, role: 'plot', type: undefined } : b
    )
  const top = Math.max(bottom(band) + 5, focus.y)
  return [
    ...sides,
    ...peers,
    {
      ...focus,
      role: main?.role ?? 'feature',
      x: band.x,
      w: band.w,
      y: top,
      h: bottom(focus) - top
    },
    ...extra
  ]
}

// Full-height columns are also common in frameless designs. Infer boundaries
// from repeated edges and from content on both sides of a central visual.
// Do not stretch a partial-width card row through a chart that spans rows.
export function columnBlueprint(
  scene: TemplateScene,
  profile: DesignProfile,
  circles: ReferenceBox[] = [],
  measured: ReferenceBox[] = []
): Blueprint | undefined {
  const data = scene.parts.map(p => p.box as ReferenceBox)
  const reported = data.filter(b => !['header', 'label', 'picture', 'query'].includes(b.role))
  const content = centerBand(reported, measured) ?? reported
  const raised = elevated(content, circles)
  const items = raised
    ? [...content.filter(b => b !== raised.subject && !raised.cards.includes(b)), ...raised.marks]
    : content
  if (items.length < 5 || items.some(b => b.type === 'illustration')) return
  const query = data
    .filter(b => b.role === 'query' && b.type !== 'text')
    .sort((a, b) => b.w - a.w)[0]
  const all = envelope(items)
  const mid = centerX(all)
  const center = items.find(
    b =>
      // A geographic outline is often reported without the empty space
      // around it. The opposite chart rails still establish the true width.
      b.w > all.w * (b.role === 'map' ? 0.23 : 0.32) &&
      b.h >= all.h * (b.role === 'map' ? 0.32 : 0.45) &&
      Math.abs(centerX(b) - mid) < all.w * 0.1 &&
      ['map', 'feature'].includes(b.role)
  )
  const leftEdge = items.filter(
    b => b.x < all.x + all.w * 0.12 && right(b) < mid - all.w * 0.13 && b.w > all.w * 0.14
  )
  const rightEdge = items.filter(
    b => right(b) > right(all) - all.w * 0.12 && b.x > mid + all.w * 0.13 && b.w > all.w * 0.14
  )
  if (!leftEdge.length || !rightEdge.length) return
  const first = raised?.feature.x ?? median(leftEdge.map(right)) + 10
  const last = raised ? right(raised.feature) : median(rightEdge.map(b => b.x)) - 10
  if (last - first < 270 || first - all.x < 145 || right(all) - last < 145) return
  const middle = items.filter(b => centerX(b) > first && centerX(b) < last)
  const hub = raised?.marks ?? orbit(middle.filter(metric))
  if (!hub && (!center || !middle.includes(center))) return
  if (hub && middle.some(b => !hub.includes(b) && centerY(b) < centerY(hub[0]))) return
  const left = items.filter(b => centerX(b) <= first)
  const rightSide = items.filter(b => centerX(b) >= last)
  if (left.length < 2 || rightSide.length < 2 || !middle.length) return
  const title =
    data.find(b => b.role === 'header') ??
    measured.find(b => b.role === 'header' && b.y < 40 && b.h >= 34 && all.y >= 48)
  const head = title ? Math.min(115, Math.max(46, bottom(title))) : 0
  const top = Math.max(head + 8, Math.min(130, all.y))
  const end = Math.min(990, Math.max(941, bottom(all)))
  const normal = (frame: RegionFrame, content: ReferenceBox[]): BlueprintGroup => {
    const box = { ...frame, plain: true }
    const observed = rowsOf(content)
    const rows = distribute(inner(box, false), observed, 8)
    return { frame: box, primary: false, rows, observed }
  }
  const panel = (x: number, w: number) => ({ x, y: top, w, h: end - top, plain: true })
  const groups = [normal(panel(all.x, first - all.x - 8), left)]
  const focus = panel(first, last - first)
  if (hub) {
    const others = middle.filter(b => !hub.includes(b))
    const next = others.length ? Math.min(...others.map(c => c.y)) : end
    const span = others.length
      ? Math.round(
          focus.h * Math.max(0.4, Math.min(0.71, (next - top) / Math.max(1, bottom(all) - top)))
        )
      : focus.h
    const frame = { ...focus, h: span, radial: true, raised: !!raised }
    groups.push({
      frame,
      primary: true,
      rows: [raised ? raisedBoxes(frame, hub) : orbitBoxes(frame, hub)]
    })
    if (others.length)
      groups.push(normal({ ...focus, y: top + span + 8, h: focus.h - span - 8 }, others))
  } else groups.push(normal(focus, middle))
  groups.push(normal(panel(last + 8, right(all) - last - 8), rightSide))
  const targets = groups.flatMap(g => g.rows.flat())
  if (
    targets.length !== items.length ||
    targets.length > 38 ||
    targets.some(b => b.w < 45 || b.h < 30)
  )
    return
  const header = title ? { ...title, x: 7, y: 0, w: 986, h: head } : undefined
  const motif =
    !!raised ||
    (scene.canvas.theme === 'dark' &&
      (!!hub ||
        profile.decoration === 'lines' ||
        (profile.surface === 'outlined' && profile.decoration === 'illustration')))
      ? 'circuit'
      : 'soft'
  return { header, query, motif, groups, targets }
}
