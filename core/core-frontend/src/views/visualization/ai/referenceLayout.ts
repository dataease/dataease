import type {
  AuthoringCanvasType,
  AuthoringChart,
  AuthoringPlan,
  PageMark,
  ReferenceBox,
  ReferencePart
} from '@/api/visualization/authoringTypes'
import { pageHeaderKey, queryFieldWidth, type Position } from './creationGeometry'
import type { PageReference } from './referenceSelection'
import { querySize, referenceGrid, type BoundZone, type ReferenceGrid } from './referenceGrid'
import {
  area,
  bottom,
  centerX,
  contentZones,
  envelope,
  intersection,
  metricSlots,
  pairZones,
  right,
  roleOf,
  titleUnits,
  type Bounds,
  type Zone
} from './referenceZones'

import { projectionError } from './referenceAlignment'
import { reserveBands } from './referenceBands'
import { referenceContent } from './referenceContent'
import { bindSections, type BoundSection } from './referenceComposition'

export interface ReferenceLayout {
  sections?: BoundSection[]
  parts: Map<string, Zone>
  marks: Map<string, PageMark>
  positions?: Position[]
  art: ReferencePart[]
  primary?: ReferencePart
}

export function screenRect(box: Bounds, width: number, height: number) {
  const left = Math.round((box.x * width) / 1000)
  const top = Math.round((box.y * height) / 1000)
  return {
    left,
    top,
    width: Math.round((right(box) * width) / 1000) - left,
    height: Math.round((bottom(box) * height) / 1000) - top
  }
}

function styleFor(chart: AuthoringChart, zones: Zone[], mark?: PageMark) {
  const role = roleOf(chart, mark)
  return (
    zones.find(z => z.box.role === role) ||
    zones.find(z => (z.box.role === 'metric') === (role === 'metric')) ||
    zones[0]
  )
}

function splitZone(
  items: BoundZone[],
  chart: AuthoringChart,
  plotWidth: number,
  plotHeight: number
) {
  const extent = (metric: boolean, across: boolean) =>
    metric ? (across ? 95 : 78) : across ? plotWidth : plotHeight

  // Prefer splitting an existing KPI array. Never shrink a graph into a badge.
  const small = chart.type === 'indicator'
  const choices = items
    .flatMap((item, i) => {
      if (item.box.type === 'primary') return []
      const a = item.chart.type === 'indicator'
      const b = item.box
      const choices = []
      const match = small === a ? 2 : 1
      if (b.w >= extent(a, true) + extent(small, true) && b.h >= extent(small, false))
        choices.push({ index: i, across: true, score: match * b.w * 1.75 })
      if (b.h >= extent(a, false) + extent(small, false) && b.w >= extent(small, true))
        choices.push({ index: i, across: false, score: match * b.h })
      return choices
    })
    .sort((a, b) => b.score - a.score)
  const target = choices[0]
  if (!target) return false
  const item = items[target.index]
  const b = item.box
  const card = item.chart.type === 'indicator'
  const ratio = small === card ? 0.5 : small ? 0.65 : 0.35
  const cut = (length: number) =>
    Math.max(
      extent(card, target.across),
      Math.min(length - extent(small, target.across), Math.round(length * ratio))
    )
  const first = { ...b }
  const second = { ...b, role: roleOf(chart) }
  if (target.across) {
    first.w = cut(b.w)
    second.x += first.w
    second.w -= first.w
  } else {
    first.h = cut(b.h)
    second.y += first.h
    second.h -= first.h
  }
  // Both newly allocated plots need their own title strip. A full-width strip
  // over two independent charts would obscure the second plot's title.
  const ribbon = item.strip
  const strip = (box: Bounds) =>
    ribbon && {
      ...ribbon,
      box: {
        ...ribbon.box,
        x: box.x,
        y: box.y,
        w: box.w,
        h: Math.min(ribbon.box.h, Math.round(box.h * 0.24))
      }
    }
  if (ribbon) item.strip = strip(first)
  item.box = first
  items.push({
    chart,
    box: second,
    strip: strip(second),
    part: item.cards?.[1] || item.part,
    frame: item.frame,
    surface: item.surface,
    caption: item.caption
  })
  return true
}

// Align a short group of KPIs with the available decorative plinths, including
// their own images. Moving the number alone would detach it from the plinth.
function centerCards(zones: Zone[], bound: BoundZone[]) {
  const badges = zones.filter(z => z.box.role === 'metric' && !z.strip && !z.frame)
  for (const start of badges) {
    const row = badges.filter(z => Math.abs(start.box.y - z.box.y) < 9)
    if (start !== row[0] || row.length < 3) continue
    const box = envelope(row.map(r => r.box))
    if (Math.abs(centerX(box) - 500) > 38) continue
    const cards = bound.filter(p => row.some(s => s.box === p.box))
    if (
      !cards.length ||
      cards.length === row.length ||
      cards.some(p => p.chart.type !== 'indicator')
    )
      continue
    row.sort((a, b) => a.box.x - b.box.x)
    cards
      .sort((a, b) => a.box.x - b.box.x)
      .forEach((c, i) => {
        const at =
          cards.length === 1 ? (row.length - 1) / 2 : (i * (row.length - 1)) / (cards.length - 1)
        Object.assign(c, row[Math.round(at)])
      })
  }
}

// If matching has concentrated all graphs in one column, move a compatible
// one into a vacant frame of the same kind on the opposite side.
function balancePanels(zones: Zone[], panels: BoundZone[]) {
  for (const side of [-1, 1]) {
    const onSide = (z: Zone) => side * (centerX(z.box) - 500) > 200
    const plots = panels.filter(p => p.chart.type !== 'indicator')
    if (plots.some(onSide) || plots.filter(p => Math.abs(centerX(p.box) - 500) > 200).length < 2)
      continue
    for (const p of plots) {
      if (Math.abs(centerX(p.box) - 500) < 200) continue
      const target = zones.find(
        z =>
          z.frame &&
          onSide(z) &&
          z.box.w >= 185 &&
          z.box.role === p.box.role &&
          !panels.some(other => other.frame === z.frame)
      )
      if (!target) continue
      Object.assign(p, target, { surface: target.surface })
      break
    }
  }
}

// Several templates give one panel two independently captioned subplots.
// When one is unused, extend its sibling inside the aligned side column
// and move the active caption with it. Respect all other occupied bounds.
function fillSectionGaps(zones: Zone[], bound: BoundZone[], header?: ReferencePart) {
  // When a replacement for a map has no populated badges above it, use the
  // free band as part of the new plot. Never cover an occupied heading or card.
  for (const main of bound.filter(z => z.box.role === 'map')) {
    const b = main.box
    const clear = zones.filter(
      z =>
        z.box.role === 'metric' &&
        !z.strip &&
        centerX(z.box) >= b.x &&
        centerX(z.box) <= right(b) &&
        Math.abs(bottom(z.box) - b.y) <= 26
    )
    if (clear.length < 2) continue
    const y = Math.min(...clear.map(z => z.box.y))
    const taller = { ...b, y, h: bottom(b) - y }
    if (header && intersection(taller, header.box)) continue
    if (!bound.some(p => p !== main && intersection(taller, p.box))) main.box = taller
  }
  const occupied = bound.filter(z => z.strip)
  if (!occupied.length) return
  const gaps = zones.filter(z => z.strip && !occupied.some(item => item.strip === z.strip))
  for (const gap of gaps) {
    const b = gap.box
    const options = occupied.flatMap(item => {
      const a = item.box
      if (Math.abs(a.x - b.x) > 18 || Math.abs(right(a) - right(b)) > 32) return []
      const distance = Math.min(Math.abs(bottom(a) - b.y), Math.abs(bottom(b) - a.y))
      if (distance > 42) return []
      const box = envelope([a, b])
      const card = item.chart.type === 'indicator'
      if (box.h > (card ? 545 : 710) || bound.some(p => p !== item && intersection(box, p.box)))
        return []
      return [{ item, box, distance: distance + (card ? 42 : 0) }]
    })
    const fit = options.sort((a, b) => a.distance - b.distance)[0]
    if (!fit) continue
    const { item, box } = fit
    item.box = { ...item.box, ...box }
    const strip = item.strip!
    item.strip = { ...strip, box: { ...strip.box, y: box.y } }
  }
}

// Keep a shared frame grid balanced even when the data cannot fill every
// position. Only absorb a neighbour across a full aligned edge. Never extend
// into central artwork or change the geometry of a separate KPI or filter.
function fillFrameGaps(zones: Zone[], bound: BoundZone[]) {
  const panels = bound.filter(b => b.frame)
  if (!panels.length) return
  balancePanels(zones, panels)
  const empty = zones.filter(z => z.frame && !panels.some(p => p.frame === z.frame)).map(z => z.box)
  const along = (a: Bounds, b: Bounds) => {
    const gap = Math.min(Math.abs(right(a) - b.x), Math.abs(right(b) - a.x))
    return gap <= 22 && Math.abs(a.y - b.y) < 10 && Math.abs(bottom(a) - bottom(b)) < 10
  }
  const above = (a: Bounds, b: Bounds) => {
    const gap = Math.min(Math.abs(bottom(a) - b.y), Math.abs(bottom(b) - a.y))
    return gap <= 26 && Math.abs(a.x - b.x) < 10 && Math.abs(right(a) - right(b)) < 10
  }
  for (let i = 0; i < empty.length; i++) {
    const a = empty[i]
    const sibling = empty.findIndex((b, j) => j > i && along(a, b) && a.w + b.w < 380)
    if (sibling >= 0) empty[i] = { ...a, ...envelope([a, empty.splice(sibling, 1)[0]]) }
  }
  let previous = Infinity
  while (empty.length && empty.length < previous) {
    previous = empty.length
    for (let i = empty.length - 1; i >= 0; i--) {
      const b = empty[i]
      const options = panels.flatMap(p => {
        if (!along(p.box, b) && !above(p.box, b)) return []
        const merged = envelope([p.box, b])
        const wide = ['detail', 'table', 'line', 'dual'].includes(p.chart.type) && along(p.box, b)
        if (
          merged.w > (wide ? 740 : 470) ||
          bound.some(other => other !== p && intersection(merged, other.box))
        )
          return []
        const cost =
          Math.abs((merged.w * 1.75) / merged.h - 1.55) + (p.chart.type === 'indicator' ? 1 : 0)
        return [{ p, merged, cost }]
      })
      const fit = options.sort((a, b) => a.cost - b.cost)[0]
      if (fit) {
        fit.p.box = { ...fit.p.box, ...fit.merged }
        empty.splice(i, 1)
      }
    }
  }
}

// When the lower middle panel has no data, keep the illustration and
// the live values on its badges together in the free central column.
function balanceIllustration(parts: ReferencePart[], center: ReferencePart, bound: BoundZone[]) {
  const b = center.box
  const lane = bound.filter(z => z.box.x < right(b) && b.x < right(z.box))
  if (!lane.length || lane.some(z => !z.part.inset || z.chart.type !== 'indicator')) return parts
  const sides = bound.filter(z => z.frame)
  if (!sides.length) return parts
  const { y, h } = envelope(sides.map(z => z.box))
  const shift = Math.round(y + (h - b.h) / 2 - b.y)
  if (shift <= b.h * 0.08 || b.y + shift < y || bottom(b) + shift > y + h) return parts
  const lower = Math.max(...lane.map(z => bottom(z.box))) + shift
  if (lower > y + h) return parts
  for (const z of lane) z.box = { ...z.box, y: z.box.y + shift }
  return parts.map(p => (p === center ? { ...p, box: { ...b, y: b.y + shift } } : p))
}

// A merged frame stretches its caption band and separator, while the native
// title row and plot gutters remain in pixels. Keep the artwork full-height.
// Move only the chart if the required padding exceeds the editor's 100 px.
function fitFrameTitle(zone: Zone, item: { top: number; height: number }, chart: AuthoringChart) {
  const band = item.height * 0.18
  const table = chart.type === 'detail' || chart.type === 'table'
  const title = 22
  const gutter = table ? 12 : Math.max(40, item.height * 0.05)
  const padding = Math.round(Math.max(5, (band - title) / 2, band - title - gutter))
  zone.frameTop = Math.min(100, padding)
  const inset = padding - zone.frameTop
  item.top += inset
  item.height -= inset
}

// A floating badge anchors the number, not the width of a new caption.
// If the original disc is too narrow, use free space above its centre.
// Keep the new native rectangle away from other titles, charts and filters.
function fitBadgeTitles(
  positions: Position[],
  slots: Map<string, Zone>,
  plan: AuthoringPlan,
  width: number
) {
  const captions = positions.flatMap(p => {
    const zone = slots.get(p.key)
    if (!zone?.part.inset) return []
    const chart = plan.charts.find(c => c.key === p.key)
    if (chart?.type !== 'indicator') return []
    return [{ p, zone, caption: Math.ceil(12 * titleUnits(chart)) + 14 }]
  })
  // Prefer a consistent caption position across the whole illustration.
  if (captions.every(({ p, caption }) => caption <= p.width * 0.9)) return
  for (const { p, zone, caption } of captions) {
    const lift = Math.ceil(p.height * 0.2) + 20
    const extra = Math.max(0, Math.ceil((caption - p.width) / 2))
    const left = p.left - extra
    const top = p.top - lift
    const end = p.left + p.width + extra
    if (top < 0 || left < 0 || end > width) continue
    if (
      positions.some(
        other =>
          other !== p &&
          left < other.left + other.width &&
          other.left < end &&
          top < other.top + other.height &&
          other.top < p.top + p.height
      )
    )
      continue
    zone.badgeWidth = p.width
    Object.assign(p, { top, left, width: end - left, height: p.height + lift })
  }
}

const queryInset = (queryHeight: number) => (queryHeight ? queryHeight + 7 : 0)

// Estimate the height left to rescale content with the same query band
// and masthead as screenPlacement. A flat percentage can needlessly reject
// a dense column even when all of its native charts fit at full height.
function screenRoom(plan: AuthoringPlan, width: number, height: number, header?: Bounds) {
  const query = querySize(plan, width, false)
  if (!query) return height
  const span = Math.max(1, 1000 - (header ? bottom(header) : 0))
  const inset = queryInset(Math.ceil((query * 1000) / height))
  return Math.max(1, Math.floor((height * (span - inset)) / span))
}

function screenPlacement(
  plan: AuthoringPlan,
  width: number,
  height: number,
  slots: Map<string, Zone>,
  art: boolean,
  query?: ReferencePart
) {
  const boxes = new Map<string, ReferenceBox>()
  const header = slots.get(pageHeaderKey)?.box
  const qh = querySize(plan, width, false)
  const minQueryWidth = plan.queries.reduce(
    (sum, q) => sum + queryFieldWidth(q.title, q.control === 'date-range'),
    232
  )
  const queryWidth = Math.min(970, Math.ceil((minQueryWidth * 1000) / width))
  const queryHeight = Math.ceil((qh * 1000) / height)
  let filter: ReferenceBox | undefined
  if (qh) {
    const variants: Bounds[] = []
    if (query) {
      const w = Math.max(query.box.w, queryWidth)
      variants.push({
        x: Math.max(0, Math.min(1000 - w, centerX(query.box) - w / 2)),
        y: query.box.y,
        w,
        h: Math.max(query.box.h, queryHeight)
      })
    }
    if (header && right(header) + queryWidth < 993 && header.h >= queryHeight - 10)
      variants.push({ x: 993 - queryWidth, y: header.y, w: queryWidth, h: queryHeight })
    const fit = variants.find(
      b => bottom(b) <= 1000 && [...slots.values()].every(s => !intersection(s.box, b))
    )
    if (fit) filter = { ...fit, role: 'query' }
  }
  // Only introduce a new band when the query cannot occupy the supplied region.
  const top = header ? bottom(header) : 0
  const inset = filter ? 0 : queryInset(queryHeight)
  if (inset) filter = { role: 'query', x: 12, y: top + 3, w: 976, h: queryHeight }
  const start = Math.min(
    top,
    ...[...slots.values()].filter(z => z.box.role !== 'header').map(z => z.box.y)
  )
  const offset = (v: number) =>
    Math.round(top + inset + ((v - start) * (1000 - inset - top)) / Math.max(1, 1000 - start))
  const move = (b: Bounds): Bounds =>
    inset && b.y >= start - 4 && (b.y >= top - 4 || b.w < 780)
      ? { x: b.x, w: b.w, y: offset(b.y), h: offset(bottom(b)) - offset(b.y) }
      : b
  for (const [key, z] of slots) {
    const b = key === pageHeaderKey ? z.box : { ...z.box, ...move(z.box) }
    boxes.set(key, b)
    if (z.strip) z.strip = { ...z.strip, box: { ...z.strip.box, ...move(z.strip.box) } }
  }
  if (filter) boxes.set('__query_container', filter)
  const positions: Position[] = []
  for (const [key, box] of boxes) {
    const item = {
      key,
      ...screenRect(box, width, height),
      ...(box.type === 'primary' ? { hero: true } : {})
    }
    const chart = plan.charts.find(c => c.key === key)
    const zone = slots.get(key)
    if (art && zone?.frame && chart && chart.type !== 'brief') fitFrameTitle(zone, item, chart)
    // On a smaller canvas a fractional banner can round below a single
    // line. Borrow the missing pixels from its margin, subject to the same
    // collision and canvas checks as every other native component.
    if (key === pageHeaderKey && item.height < 36) {
      item.top = Math.max(0, item.top + item.height - 36)
      item.height = 36
    }
    // Keep the circle round on a narrow rail or an orphaned last card.
    // Dashboard cards continue to fill whole native grid cells.
    if (
      box.type === 'medallion' &&
      chart?.type === 'indicator' &&
      art &&
      Math.min(item.width, item.height) >= 98
    ) {
      const side = Math.min(item.width, item.height)
      item.left += Math.round((item.width - side) / 2)
      item.top += Math.round((item.height - side) / 2)
      item.width = item.height = side
    }
    const small = chart?.type === 'indicator' || box.role === 'header' || box.role === 'query'
    if (
      item.width < (small ? 98 : 179) ||
      // The title is one line of native rich text. In a short top band
      // reserve room for its actual text without applying a card's floor.
      item.height < (box.role === 'header' ? 36 : small ? 45 : 110) ||
      item.left < 0 ||
      item.top < 0 ||
      item.left + item.width > width ||
      item.top + item.height > height
    )
      return
    for (const p of positions) {
      if (
        item.left < p.left + p.width &&
        p.left < item.left + item.width &&
        item.top < p.top + p.height &&
        p.top < item.top + item.height
      )
        return
    }
    positions.push(item)
  }
  if (art) fitBadgeTitles(positions, slots, plan, width)
  return { positions, move }
}

function artwork(
  parts: ReferencePart[],
  slots: Map<string, Zone>,
  move: (b: Bounds) => Bounds,
  plan: AuthoringPlan,
  frames: ReferencePart[]
) {
  const charts = [...slots.values()].filter(s => s.box.role !== 'header')
  const cards = plan.charts.flatMap(c => {
    const zone = slots.get(c.key)
    return c.type === 'indicator' && zone && !zone.strip ? [zone.box] : []
  })
  const images = parts.filter(p => p.artwork && p.box.role === 'picture')
  const maps = parts.filter(p => p.box.role === 'map')
  const strips = charts.flatMap(z => (z.strip ? [z.strip] : []))
  const selected = images
    .filter(image => !frames.includes(image))
    .filter(({ box: b, artwork }) => {
      if (strips.some(s => s.artwork === artwork)) return false
      // A geographic silhouette directly behind a data map is meaningful
      // content. Keep the larger framing panel, never the sample geography.
      if (maps.some(({ box }) => intersection(b, box) > Math.max(area(box) * 0.72, area(b) * 0.55)))
        return false
      if (b.w >= 600 || b.h > 650) return true
      // Suppress badges for absent KPIs and dial inserts for replaced plots.
      if (b.w < 145 || b.h <= 100) {
        return (
          b.w > 40 &&
          b.h > 22 &&
          cards.some(box => intersection(move(b), move(box)) > area(b) * 0.42)
        )
      }
      return !charts.some(
        z =>
          intersection(b, z.box) > area(b) * 0.74 && area(b) < area(z.box) * (z.strip ? 0.88 : 0.63)
      )
    })
    .map(image => ({ ...image, box: { ...image.box, ...move(image.box) } }))
  const panels = charts.flatMap(z =>
    z.frame ? [{ ...(z.surface || z.frame), box: { ...z.frame.box, ...move(z.box) } }] : []
  )
  return [...selected, ...panels, ...strips].slice(0, Math.max(0, 62 - slots.size))
}

// An illustration is an independent picture, never a rasterized data chart.
// Use the existing page artwork and its replacement workflow. A declined or
// unavailable drawing leaves the ordinary chart placement entirely intact.
function pictureRegion(reference: PageReference, plan: AuthoringPlan, zones: Zone[]) {
  const asset = plan.design?.asset
  const { features } = reference.design
  if (!asset || !features.includes('art')) return
  const focus = zones.find(
    ({ box }) =>
      box.role === 'feature' && box.type === 'illustration' && box.w >= 250 && box.h >= 240
  )
  if (!focus || zones.length < 3) return
  const others = zones.filter(z => z !== focus)
  const b = focus.box
  const metrics = plan.charts.filter(c => c.type === 'indicator')
  const count = Math.min(
    3,
    Math.floor(b.w / 116),
    metrics.length,
    Math.max(0, plan.charts.length - others.length)
  )
  const h = count ? Math.min(165, Math.round(b.h * 0.23)) : 0
  const gap = 9
  const start = count ? h + gap : 0
  const width = Math.floor((b.w + gap) / Math.max(1, count)) - gap
  for (let i = 0; i < count; i++) {
    const box: ReferenceBox = { x: b.x + i * (width + gap), y: b.y, w: width, h, role: 'metric' }
    const part = {
      box,
      appearance: {
        ...focus.part.appearance,
        center: true,
        panel: { ...focus.part.appearance.panel, backgroundColor: reference.scene.canvas.fill }
      }
    }
    others.push({ part, box })
  }
  const primary: ReferencePart = {
    ...focus.part,
    artwork: asset.reference,
    box: { ...b, role: 'picture', y: b.y + start, h: b.h - start }
  }
  return { primary, zones: others }
}

export function referenceLayout(
  reference: PageReference,
  plan: AuthoringPlan,
  target: AuthoringCanvasType,
  width: number,
  height: number,
  grid: ReferenceGrid
): ReferenceLayout {
  const report = plan.design?.report
  const source = report?.source ? Math.round(46 * Math.min(width / 1920, height / 1080)) : 0
  const room = height - source
  const result = compileLayout(reference, plan, target, width, room, grid)
  if (!report || !result.positions) return result
  // Even a reference without a title must retain the report heading. Fit all
  // occupied boxes and artwork to the same area between heading and source.
  const head = result.positions.find(p => p.key === pageHeaderKey)
  const inset = head ? 0 : Math.round(110 * Math.min(width / 1920, height / 1080))
  const shift = (v: number) => Math.round(inset + (v * (room - inset)) / room)
  if (inset)
    for (const p of result.positions) {
      const top = shift(p.top)
      p.height = shift(p.top + p.height) - top
      p.top = top
    }
  if (inset || source)
    for (const layer of result.art) {
      const b = layer.box
      const y = Math.round((1000 * shift((b.y * room) / 1000)) / height)
      layer.box = { ...b, y, h: Math.round((1000 * shift((bottom(b) * room) / 1000)) / height) - y }
    }
  return result
}

function compileLayout(
  reference: PageReference,
  plan: AuthoringPlan,
  target: AuthoringCanvasType,
  width: number,
  height: number,
  grid: ReferenceGrid
): ReferenceLayout {
  reference.assemblies = undefined
  reference.frames = undefined
  if (plan.design?.report && reference.design.features.includes('layout'))
    plan = referenceContent(plan)
  reference.placed = undefined
  reference.sourceRegions = undefined
  reference.underlays = undefined
  reference.ornaments = undefined
  reference.limits = undefined
  reference.anchoredTitles = undefined
  reference.focalImage = undefined
  const screen = target === 'dataV'
  const parts = reference.scene.parts
  const nested = placedSections(reference, plan, screen, width, height, grid)
  // Topic coherence is an optional hint. If its assignment loses the
  // source structure, retry with geometric roles and the same charts.
  // Explicit placements and named rows always win.
  if (
    reference.sections &&
    !reference.requestedPlacement &&
    !plan.charts.some(c => c.slot?.fixedRow || c.slot?.overlay || c.slot?.anchor)
  ) {
    const regions = reference.design.regions ?? []
    const cost = nested?.positions ? projectionError(regions, nested) : Infinity
    if (cost > 72) {
      const independent = { ...reference, sections: undefined }
      const candidate = placedSections(independent, plan, screen, width, height, grid)
      if (candidate?.positions && projectionError(regions, candidate) + 12 < cost) {
        reference.adapted = true
        return candidate
      }
    }
  }
  if (nested?.positions) return nested
  const first = place(reference, plan, screen, width, height, grid, parts)
  // Extra panels inferred from visual traces are optional. A narrow screen
  // may need the original measured panels to fit every native chart.
  if (!first.positions && reference.supplemental) {
    const measured = parts.slice(0, -reference.supplemental)
    const fallback = place(reference, plan, screen, width, height, grid, measured)
    if (fallback.positions) return fallback
  }
  if (
    first.positions ||
    !screen ||
    !reference.design.features.includes('layout') ||
    plan.design?.report ||
    plan.charts.some(c => c.slot?.fixedRow || c.slot?.overlay)
  )
    return first
  // A side column can be a few pixels short of fitting two real plots.
  // Share a little space from the middle and retry with all guardrails intact.
  const twoPlots = Math.ceil(360000 / width)
  const sides = parts
    .map(p => p.box)
    .filter(
      b =>
        b.w >= 188 && b.w < twoPlots && b.w <= 310 && b.h >= 150 && Math.abs(centerX(b) - 500) > 180
    )
  if (!sides.length) return first
  for (const growth of [0.06, 0.14]) {
    const expanded = parts.map(part => ({
      ...part,
      box: widenSide(part.box, growth),
      inset: part.inset && widenSide(part.inset, growth)
    }))
    const next = place(reference, plan, screen, width, height, grid, expanded)
    if (next.positions) {
      reference.adapted = true
      return next
    }
  }
  return first
}

// Transform both ends of every component, decorative layer and anchor with
// the same monotone mapping. Touching edges stay shared, the centre stays put.
function widenSide<T extends Bounds>(box: T, growth: number) {
  const edge = (v: number) =>
    Math.round(v + Math.sign(500 - v) * growth * Math.min(v, 1000 - v, 1.5 * Math.abs(500 - v)))
  const x = edge(box.x)
  return { ...box, x, w: edge(right(box)) - x }
}

function placedSections(
  reference: PageReference,
  plan: AuthoringPlan,
  screen: boolean,
  width: number,
  height: number,
  grid: ReferenceGrid
): ReferenceLayout | undefined {
  if (!reference.blueprint || plan.design?.report || plan.charts.some(c => c.slot?.overlay)) return
  const room = screen ? screenRoom(plan, width, height, reference.blueprint.header) : undefined
  const fixed = screen && plan.charts.some(c => c.slot?.fixedRow)
  const bands = fixed ? reserveBands(reference, plan, width, room!) : undefined
  if (fixed && !bands) return
  const sections = bindSections(
    bands?.ref ?? reference,
    bands?.plan ?? plan,
    room,
    screen ? width : undefined
  )
  if (!sections) return
  const parts = new Map<string, Zone>()
  const marks = new Map<string, PageMark>()
  const bound = [...(bands?.pinned ?? []), ...sections.flatMap(s => s.items)]
  if (
    bound.length !== plan.charts.length ||
    new Set(bound.map(i => i.chart.key)).size !== plan.charts.length
  )
    return
  for (const item of bound) {
    const { chart, box } = item
    parts.set(chart.key, item)
    if (reference.design.features.includes('charts')) {
      if (chart.type === 'pie' && box.role === 'share') marks.set(chart.key, 'donut')
      if (
        chart.type === 'bar' &&
        (box.role === 'rank' || (roleOf(chart) === 'rank' && ['feature', 'map'].includes(box.role)))
      )
        marks.set(chart.key, 'horizontal')
    }
  }
  const { header } = reference.blueprint
  if (header)
    parts.set(pageHeaderKey, {
      box: header,
      part: {
        box: {
          ...header,
          color: reference.paint?.header?.ink || reference.paint?.page.ink || header.color
        },
        appearance: { center: true },
        artwork: reference.paint?.layers.mast
      }
    })
  const result: ReferenceLayout = { parts, marks, art: [], sections }
  reference.adapted =
    !!bands || bound.length !== reference.blueprint.targets.length || !!plan.queries.length
  if (!screen) {
    result.positions = referenceGrid(
      plan,
      grid,
      bound,
      header?.h || 0,
      reference.picture ? reference.picture.width / reference.picture.height : undefined
    )
    return result
  }
  const screenResult = screenPlacement(
    plan,
    width,
    height,
    parts,
    reference.design.features.includes('art'),
    reference.blueprint.query ? { box: reference.blueprint.query, appearance: {} } : undefined
  )
  if (!screenResult) return
  const { positions, move } = screenResult
  result.positions = positions
  result.sections = sections.map(s => ({
    ...s,
    group: { ...s.group, frame: { ...s.group.frame, ...move(s.group.frame) } }
  }))
  if (reference.design.features.includes('art')) {
    for (const [i, s] of result.sections.entries()) {
      const src = reference.paint?.layers.sections[i]
      if (src)
        result.art.push({
          box: { ...s.group.frame, role: 'picture' },
          appearance: {},
          artwork: src
        })
    }
  }
  return result
}

function place(
  reference: PageReference,
  plan: AuthoringPlan,
  screen: boolean,
  width: number,
  height: number,
  grid: ReferenceGrid,
  sourceParts: ReferencePart[]
): ReferenceLayout {
  const { header, query, zones: regions, frames, center } = contentZones(sourceParts, screen)
  const picture = screen ? pictureRegion(reference, plan, regions) : undefined
  const source = picture?.zones ?? regions
  const available = source.filter(z => z.box.role === 'metric').length
  const surplus = plan.charts.filter(c => c.type === 'indicator').length - available
  const slotsByRole = metricSlots(source, Math.min(plan.charts.length - source.length, surplus))
  const room = screen ? screenRoom(plan, width, height, header?.box) : height
  // A short badge can be too small for a real value on a narrower screen.
  // Reassign that chart before matching, without losing all other positions.
  const zones = screen
    ? slotsByRole.filter(
        ({ box }) => box.role !== 'metric' || (box.w * width >= 98000 && box.h * room >= 45000)
      )
    : slotsByRole
  const { features } = reference.design
  const wanted = features.includes('layout')
  reference.adapted = wanted
  const matches = pairZones(
    plan.charts,
    zones,
    plan.design?.marks,
    screen ? { width, height: room } : undefined
  )
  const parts = new Map<string, Zone>()
  const marks = new Map<string, PageMark>()
  const result: ReferenceLayout = { parts, marks, art: [] }
  for (const { chart, zone } of matches) {
    const view = zone || styleFor(chart, zones, plan.design?.marks[chart.key])
    if (!view) continue
    parts.set(chart.key, view)
    if (!features.includes('charts')) continue
    if (
      chart.type === 'bar' &&
      (view.box.role === 'rank' ||
        (['map', 'feature'].includes(view.box.role) && roleOf(chart) === 'rank'))
    )
      marks.set(chart.key, 'horizontal')
    if (chart.type === 'pie' && view.box.type === 'pie-donut') marks.set(chart.key, 'donut')
  }
  if (
    !wanted ||
    !zones.length ||
    plan.design?.report ||
    plan.charts.some(c => (screen && c.slot?.fixedRow) || c.slot?.overlay)
  )
    return result
  const bound = matches.flatMap(({ chart, zone }) => (zone ? [{ ...zone, chart }] : []))
  if (screen) {
    centerCards(zones, bound)
    fillSectionGaps(zones, bound, header)
    fillFrameGaps(zones, bound)
  }
  const extra = matches
    .filter(m => !m.zone)
    .sort((a, b) => Number(a.chart.type === 'indicator') - Number(b.chart.type === 'indicator'))
  if (extra.length) {
    // A query row compresses the remaining screen. Choose the split in
    // physical pixels first, before cutting through an otherwise valid row.
    const minWidth = screen ? Math.max(110, Math.ceil(180000 / width)) : 135
    const minHeight = screen ? Math.max(117, Math.ceil(112000 / Math.max(1, room))) : 150
    for (const { chart } of extra) {
      if (
        !splitZone(bound, chart, Math.max(166, minWidth), Math.max(170, minHeight)) &&
        !splitZone(bound, chart, minWidth, minHeight) &&
        // A dashboard can expand downwards. Its grid will enforce the
        // actual pixel minimum for every leaf after partitioning.
        (screen || !splitZone(bound, chart, minWidth, 90))
      )
        return result
    }
  }
  const slots = new Map<string, Zone>(bound.map(s => [s.chart.key, s]))
  const head =
    plan.design?.pattern === 'plain' && !header?.box.type?.startsWith('mast-') ? undefined : header
  if (head) {
    const box: ReferenceBox = { ...head.box, role: 'header' }
    for (const z of bound) {
      if (intersection(box, z.box) > 0 && z.box.y > box.y + 44) box.h = z.box.y - box.y
    }
    slots.set(pageHeaderKey, {
      part: reference.paint?.layers.mast ? { ...head, artwork: reference.paint.layers.mast } : head,
      box
    })
  }
  if (!screen) {
    result.positions = referenceGrid(
      plan,
      grid,
      bound,
      head?.box.h ?? 0,
      reference.picture ? reference.picture.width / reference.picture.height : undefined
    )
  } else {
    const art = features.includes('art')
    const layers =
      art && center && bound.length < zones.length
        ? balanceIllustration(sourceParts, center, bound)
        : sourceParts
    const layout = screenPlacement(plan, width, height, slots, art, query)
    if (layout) {
      result.positions = layout.positions
      if (picture) {
        const { primary } = picture
        result.primary = { ...primary, box: { ...primary.box, ...layout.move(primary.box) } }
      }
      if (art) result.art = artwork(layers, slots, layout.move, plan, frames)
    }
  }
  if (result.positions) {
    result.parts = slots
    reference.adapted =
      matches.some(m => !m.zone) ||
      zones.length !== slotsByRole.length ||
      zones.length !== bound.length ||
      Boolean(query) !== Boolean(plan.queries.length) ||
      bound.some(
        z =>
          z.box.role !== roleOf(z.chart, marks.get(z.chart.key) || plan.design?.marks[z.chart.key])
      )
  }
  return result
}
