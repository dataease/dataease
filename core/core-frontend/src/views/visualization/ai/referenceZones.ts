import type {
  AuthoringChart,
  PageMark,
  ReferenceBox,
  ReferencePart,
  ReferenceRole
} from '@/api/visualization/authoringTypes'

export type Bounds = Pick<ReferenceBox, 'x' | 'y' | 'w' | 'h'>
export interface Zone {
  box: ReferenceBox
  part: ReferencePart
  strip?: ReferencePart
  frame?: ReferencePart
  frameTop?: number
  badgeWidth?: number
  surface?: ReferencePart
  caption?: ReferencePart
  cards?: ReferencePart[]
  groupCard?: boolean
  titledByRibbon?: boolean
}

// The native chart appends the resolved year to a rolling-period title.
// Reserve it without baking one particular year into the saved display name.
export function titleUnits(chart: AuthoringChart) {
  const year = chart.filters?.some(f => f.latestCompleteYear?.length)
  return Array.from(chart.title || '').reduce(
    (total, unit) => total + (unit.charCodeAt(0) < 128 ? 0.68 : 1),
    year ? 3.75 : 0
  )
}

export const area = (b: Bounds) => b.w * b.h
export const centerX = (b: Bounds) => b.x + b.w / 2
export const centerY = (b: Bounds) => b.y + b.h / 2
export const right = (b: Bounds) => b.x + b.w
export const bottom = (b: Bounds) => b.y + b.h
export const intersection = (a: Bounds, b: Bounds) =>
  Math.max(0, Math.min(right(a), right(b)) - Math.max(a.x, b.x)) *
  Math.max(0, Math.min(bottom(a), bottom(b)) - Math.max(a.y, b.y))

export function envelope(items: Bounds[]): Bounds {
  const x = Math.min(...items.map(b => b.x))
  const y = Math.min(...items.map(b => b.y))
  return { x, y, w: Math.max(...items.map(right)) - x, h: Math.max(...items.map(bottom)) - y }
}

export function roleOf(chart: AuthoringChart, mark?: PageMark): ReferenceRole {
  switch (chart.type) {
    case 'indicator':
      return 'metric'
    case 'brief':
      return 'feature'
    case 'detail':
    case 'table':
      return 'table'
    case 'pie':
      return 'share'
    case 'dual':
    case 'line':
      return 'trend'
    default:
      return mark === 'horizontal' || chart.metrics[0]?.sort ? 'rank' : 'plot'
  }
}

function zone(part: ReferencePart, box: Bounds, role: ReferenceRole): Zone {
  return { part, box: { ...part.box, ...box, role } }
}

function nativePart(p: ReferencePart, screen: boolean) {
  const b = p.box
  if (['label', 'header', 'picture', 'query'].includes(b.role)) return false
  return b.role === 'metric' ? b.w >= 60 && b.h >= 48 : b.w >= 90 && b.h >= (screen ? 100 : 45)
}

// A repeated title graphic, a graph and a group of numbers often describe the
// same panel. Treat the panel as one region before assigning any user data.
function sections(parts: ReferencePart[], data: ReferencePart[]) {
  const graphics = parts.filter(p => p.artwork && ['picture', 'label'].includes(p.box.role))
  const rows = graphics.filter(
    ({ box: b }) => b.w >= 135 && b.w <= 580 && b.y >= 32 && b.h >= 14 && b.h <= 95
  )
  const strips = rows.filter(p => {
    const matches = rows.filter(s => s.artwork === p.artwork)
    return (
      matches.length >= 3 &&
      matches.some(s =>
        matches.some(
          other => Math.abs(other.box.x - s.box.x) < 24 && Math.abs(other.box.y - s.box.y) > 144
        )
      ) &&
      !matches.some(
        s => s !== p && Math.abs(p.box.x - s.box.x) < 24 && Math.abs(s.box.y - p.box.y) < 115
      )
    )
  })
  const zones: Zone[] = []
  for (const strip of strips) {
    const { x, y, w, h } = strip.box
    const panel = graphics
      .filter(
        ({ box: b }) =>
          b.w >= w - 5 &&
          b.h > 165 &&
          b.w < 610 &&
          Math.abs(x - b.x) <= 22 &&
          y + 18 >= b.y &&
          bottom(b) > y + 128
      )
      .sort((a, b) => area(b.box) - area(a.box))[0]?.box
    const below = strips.filter(({ box: b }) => b.y > y + 90 && Math.abs(x - b.x) < 28)
    const end = Math.min(981, ...below.map(p => p.box.y - 9), panel ? bottom(panel) - 4 : 1000)
    if (end < y + h + 106) continue
    const left = panel ? panel.x + 4 : x
    const span =
      Math.min(
        1000,
        ...strips
          .filter(s => s.box.x > left + 110 && s.box.y < end - 20 && bottom(s.box) > y - 32)
          .map(s => s.box.x)
      ) -
      left -
      8
    const width = panel
      ? panel.w - 8
      : Math.min(
          span,
          Math.max(
            w,
            w + 18,
            ...data
              .filter(({ box: b }) => Math.abs(b.x - x) < 34 && b.y < y + h + 50 && b.y >= y - 32)
              .map(p => Math.min(w * 2.8, p.box.w))
          )
        )
    const box = { x: left, y, w: width, h: end - y }
    const members = data.filter(p => intersection(box, p.box) > area(p.box) * 0.47)
    const plot = members
      .filter(p => p.box.role !== 'metric')
      .sort((a, b) => area(b.box) - area(a.box))[0]
    const cards = members.filter(p => p.box.role === 'metric')
    const section = zone(
      plot || cards[0] || strip,
      box,
      plot ? (plot.box.role as ReferenceRole) : 'metric'
    )
    if (!plot && cards.length) section.cards = cards
    section.strip = strip
    zones.push(section)
  }
  // A panel can have both a category ribbon and a chart title. They refer
  // to the same native plot. Never allocate the occupied rectangle twice.
  const unique: Zone[] = []
  for (const section of zones.sort((a, b) => area(b.box) - area(a.box))) {
    if (unique.some(z => z.part === section.part)) continue
    let box: Bounds = section.box
    for (const z of unique) box = removeOverlap(box, z.box)
    if (box.h < 106 || box.w < 110 || area(box) < area(section.box) * 0.6) continue
    unique.push({ ...section, box: { ...section.box, ...box } })
  }
  return unique
}

// Some screens use a separate background image per panel. Discover its
// content using centre containment, including nested captions and badges.
// Only promote a family of disjoint frames, never a large central illustration.
function framedSections(parts: ReferencePart[], data: ReferencePart[]) {
  const pictures = parts.filter(
    p =>
      p.artwork &&
      p.box.role === 'picture' &&
      p.box.y > 42 &&
      p.box.w >= 126 &&
      p.box.h >= 155 &&
      p.box.h < 470 &&
      p.box.w <= 488
  )
  const zones: Zone[] = []
  for (const frame of pictures) {
    const b = frame.box
    if (pictures.some(p => p !== frame && intersection(b, p.box) > area(b) * 0.1)) continue
    const members = data.filter(p => intersection(b, p.box) > area(p.box) * 0.56)
    if (!members.length) continue
    const plots = members.filter(p => p.box.role !== 'metric')
    if (plots.length > 1) continue
    const part = plots[0] || members[0]
    const caption = parts.find(
      p =>
        ['label', 'metric'].includes(p.box.role) &&
        Math.abs(p.box.y - b.y) < 20 &&
        p.box.x >= b.x - 4 &&
        p.box.x < b.x + 40
    )
    zones.push({
      ...zone(part, { x: b.x, y: b.y, w: b.w, h: b.h }, part.box.role as ReferenceRole),
      frame,
      caption
    })
  }
  if (zones.length < 4 || zones.filter(z => z.caption).length < 2) return []
  // Some frames also depict domain-specific icons behind a grid of numbers.
  // For a new graph use the plain matching panel from the same template.
  const simple = zones.filter(
    z =>
      z.part.box.role !== 'metric' &&
      z.part.box.h >= z.box.h * 0.6 &&
      !data.some(
        p =>
          p !== z.caption &&
          p.box.role === 'metric' &&
          intersection(z.box, p.box) > area(p.box) * 0.55
      )
  )
  for (const z of zones) {
    if (simple.includes(z)) continue
    z.surface = simple
      .filter(p => Math.abs(p.box.w - z.box.w) < 14)
      .sort((a, b) => Math.abs(a.box.h - z.box.h) - Math.abs(b.box.h - z.box.h))[0]?.frame
  }
  return zones
}

// Give the planner the individual positions in a grouped KPI panel. When
// fewer metrics are verified, reflow just that group and retain its footprint.
export function metricSlots(zones: Zone[], surplus = Infinity): Zone[] {
  if (surplus <= 0) return zones
  const slots = zones.flatMap(z => {
    const cards = z.cards
    if (!cards || cards.length < 2 || surplus < 1) return [z]
    const b = z.box
    const n = Math.min(cards.length, surplus + 1)
    const original = cards.filter(c => Math.abs(c.box.y - cards[0].box.y) <= 22).length
    const cols = Math.min(
      original,
      Math.floor(b.w / 74),
      n === 3 && b.h >= 200 ? 2 : Math.ceil(n / Math.ceil(n / original))
    )
    if (!cols) return [z]
    const rows = Math.ceil(n / cols)
    if (b.h / rows < 80) return [z]
    surplus -= n - 1
    return cards.slice(0, n).map((part, i) => {
      const row = Math.floor(i / cols)
      const across = Math.min(cols, n - row * cols)
      const col = i % cols
      const x = Math.round((b.w * col) / across)
      const y = Math.round((b.h * row) / rows)
      const card = zone(
        part,
        {
          x: b.x + x,
          y: b.y + y,
          w: Math.round((b.w * (col + 1)) / across) - x,
          h: Math.round((b.h * (row + 1)) / rows) - y
        },
        'metric'
      )
      return { ...card, groupCard: true }
    })
  })
  return slots.length > 40 ? zones : slots
}

function readingOrder(a: Zone, b: Zone) {
  return Math.abs(a.box.y - b.box.y) < 16 ? a.box.x - b.box.x : a.box.y - b.box.y
}

function removeOverlap(b: Bounds, other: Bounds) {
  if (intersection(b, other) === 0) return b
  // Only content competes for space. Backgrounds retain the entire original frame.
  const remaining = [
    { ...b, w: other.x - b.x - 2 },
    { ...b, x: right(other) + 2, w: right(b) - right(other) - 2 },
    { ...b, h: other.y - b.y - 2 },
    { ...b, y: bottom(other) + 2, h: bottom(b) - bottom(other) - 2 }
  ]
    .filter(r => r.w > 0 && r.h > 0)
    .sort((a, b) => area(b) - area(a))
  return remaining[0] || { ...b, w: 0, h: 0 }
}

// Some screens place the business title in a separate image on a wide
// top band. Keep the band and write a new editable heading over it.
function bannerTitle(parts: ReferencePart[], data: ReferencePart[]): ReferencePart | undefined {
  const band = parts.find(
    ({ artwork, box: b }) =>
      artwork && b.role === 'picture' && b.w >= 720 && b.y <= 24 && b.h >= 48 && bottom(b) <= 145
  )
  if (!band || data.some(p => p.box.y < bottom(band.box) - 3)) return
  const caption = parts.find(
    ({ artwork, box: b }) =>
      artwork &&
      b.role === 'picture' &&
      b.w > 100 &&
      b.w < 455 &&
      b.h >= 18 &&
      b.h < band.box.h &&
      Math.abs(centerX(b) - 500) < 100 &&
      intersection(b, band.box) >= area(b) * 0.9
  )
  if (!caption) return
  const w = Math.min(508, Math.max(302, caption.box.w + 38))
  return {
    box: {
      role: 'header',
      type: 'rich-text',
      size: 36,
      x: Math.round(centerX(caption.box) - w / 2),
      y: band.box.y,
      w,
      h: band.box.h
    },
    appearance: { center: true, panel: { backgroundColorSelect: false } }
  }
}

export function contentZones(parts: ReferencePart[], screen: boolean) {
  const data = parts.filter(p => nativePart(p, screen))
  const ribbons = screen ? sections(parts, data) : []
  const zones = screen && !ribbons.length ? framedSections(parts, data) : ribbons
  const framed = zones.filter(z => z.frame)
  const center = framed.length
    ? parts.find(
        p =>
          p.artwork &&
          p.box.role === 'picture' &&
          p.box.h >= 470 &&
          p.box.w >= 250 &&
          p.box.w <= 520 &&
          centerX(p.box) > 335 &&
          centerX(p.box) < 665
      )
    : undefined
  const header =
    parts.filter(p => p.box.role === 'header').sort((a, b) => area(b.box) - area(a.box))[0] ??
    (screen ? bannerTitle(parts, data) : undefined)
  const query = parts.find(p => p.box.role === 'query')
  const free = data
    .filter(
      p => !zones.some(s => intersection(s.box, p.box) > area(p.box) * 0.4 || s.caption === p)
    )
    .map(p => {
      const b = p.box
      if (!center || b.role !== 'metric' || intersection(center.box, b) < area(b) * 0.52) return p
      if (p.inset) return { ...p, box: { ...b, ...p.inset } }
      // Keep each short numeric caption over the focal artwork, clear of
      // neighbouring panels. Vertical sizing accounts for the native title.
      const w = Math.min(b.w, 122, Math.floor(center.box.w / 3))
      const h = Math.min(b.h, 114)
      const side = (centerX(b) - centerX(center.box)) / center.box.w
      const anchor =
        Math.abs(side) < 0.2
          ? centerX(center.box)
          : centerX(center.box) + Math.sign(side) * center.box.w * 0.38
      const x = Math.round(Math.max(0, Math.min(1000 - w, anchor - w / 2)))
      const y = Math.round(centerY(b) - h / 2)
      return { ...p, box: { ...b, x, y, w, h } }
    })
  // Static label clusters with a shared decorative ground can carry real KPI
  // values instead of copying the template's navigation, captions or numbers.
  const badges = screen
    ? parts.filter(
        p =>
          p.box.role === 'label' &&
          p.artwork &&
          p.box.w >= 78 &&
          p.box.h >= 42 &&
          ![...zones, ...free].some(z => intersection(p.box, z.box) > 0)
      )
    : []
  for (const part of [
    ...free,
    ...badges.filter(p => badges.filter(s => s.artwork === p.artwork).length >= 3)
  ].sort((a, b) => area(b.box) - area(a.box))) {
    const role = part.box.role === 'label' ? 'metric' : (part.box.role as ReferenceRole)
    let box: Bounds = { ...part.box }
    if (part.box.role === 'label') box.h = Math.min(1000 - box.y, Math.max(76, box.h))
    for (const other of zones) box = removeOverlap(box, other.box)
    if (area(box) < area(part.box) * 0.48 || box.h < (role === 'metric' || !screen ? 45 : 105))
      continue
    zones.push(zone(part, box, role))
  }
  return {
    header,
    query,
    center,
    frames: framed.map(z => z.frame!),
    zones: zones.sort(readingOrder).slice(0, 40)
  }
}

// Find the minimum total cost across all assignments. Matching one item at a
// time can spend the only wide table slot on a slightly better-fitting pie.
// Additional columns are dummy slots for the items which need new space.
export function assignment(cost: number[][]) {
  const rows = cost.length,
    cols = Math.max(rows, cost[0]?.length || 0)
  const u = new Array(rows + 1).fill(0)
  const v = new Array(cols + 1).fill(0)
  const owners: number[] = new Array(cols + 1).fill(0)
  const via = new Array(cols + 1).fill(0)
  for (let i = 1; i <= rows; i++) {
    owners[0] = i
    let from = 0
    const distance = new Array(cols + 1).fill(Infinity)
    const visited = new Set<number>()
    do {
      visited.add(from)
      const row = owners[from]
      let next = 0,
        best = Infinity
      for (let j = 1; j <= cols; j++) {
        if (visited.has(j)) continue
        const delta = (cost[row - 1][j - 1] ?? 500) - u[row] - v[j]
        if (delta < distance[j]) {
          distance[j] = delta
          via[j] = from
        }
        if (distance[j] < best) {
          next = j
          best = distance[j]
        }
      }
      for (let j = 0; j <= cols; j++) {
        if (visited.has(j)) {
          u[owners[j]] += best
          v[j] -= best
        } else distance[j] -= best
      }
      from = next
    } while (owners[from] !== 0)
    do {
      const next = via[from]
      owners[from] = owners[next]
      from = next
    } while (from !== 0)
  }
  const matched: number[] = []
  owners.forEach((row, j) => {
    if (row) matched[row - 1] = j - 1
  })
  return matched
}

function fit(chart: AuthoringChart, role: ReferenceRole, zone: Zone, screen: boolean) {
  const b = zone.box
  const metric = role === 'metric'
  const card = b.role === 'metric'
  if (b.type === 'primary' && !metric) return 1000
  const compact = b.h < 148 || b.w < 116
  // Vertical space on a scrolling dashboard is allocated later, in native
  // grid rows. A chart in a long report can be a short slice of the image.
  if (!metric && compact && (card || screen)) return 1000
  const importance = Math.min(1, area(b) / 240000)
  const focus = chart.slot?.focus || (chart.slot?.weight ?? 1) > 1
  const exact = role === b.role
  let cost = exact ? 0 : metric !== card ? 52 : 24
  if ((role === 'rank' && b.role === 'plot') || (role === 'plot' && b.role === 'rank')) cost = 5
  if (b.role === 'feature' || b.role === 'map') cost = metric ? 90 : role === 'table' ? 11 : 5
  if (!screen && b.role === 'feature' && b.type === 'illustration' && b.w < 255) {
    // A narrow narrative rail is more useful for a native summary than a wide chart.
    cost = metric ? 0 : 56
  }
  if (!metric) {
    if (b.w < 166 || (screen && b.h < 192)) cost += 46
    if (role === 'table' && b.w < 258) cost += 12
    if (b.role === 'map' || b.role === 'feature')
      cost += role === 'table' ? 18 : role === 'share' ? 0 : -18
    if (screen && role === 'rank' && b.h < 265) cost += 8
    if (role === 'trend' && b.w < 250) cost += 6
    cost -= importance * (focus ? 48 : 22)
  } else {
    if (b.h < 76 || b.w < 85) cost += 9
    if (card && !zone.strip && !zone.frame && !compact) cost -= 12
    if (b.x < 230 || b.x > 695) cost += 2
    if (focus && zone.strip) cost -= 4
  }
  if (zone.strip) cost -= metric && !card && zone.strip.box.w >= zone.box.w * 0.68 ? 58 : 20
  return cost
}

// Some screens have a central gauge surrounded by pairs of smaller readings.
// With fewer measures than plinths, reserve the centre first and activate
// complete pairs. Ordinary rows, side panels and dashboard cards are unaffected.
function radialCards(zones: Zone[], limit: number) {
  const selected = new Set<Zone>()
  if (!limit) return selected
  const cards = zones.filter(
    z => !z.strip && !z.frame && z.box.role === 'metric' && z.box.x >= 240 && right(z.box) <= 760
  )
  for (const hub of cards.filter(z => Math.abs(centerX(z.box) - 500) < 35)) {
    const sides = cards.filter(
      z =>
        z !== hub &&
        Math.abs(centerX(z.box) - 500) > 70 &&
        Math.abs(z.box.w - hub.box.w) < 25 &&
        Math.abs(z.box.h - hub.box.h) < 30
    )
    const pairs = sides.flatMap(left => {
      if (centerX(left.box) >= 500) return []
      const partner = sides.find(
        r =>
          Math.abs(centerX(r.box) + centerX(left.box) - 1000) < 32 &&
          Math.abs(centerY(r.box) - centerY(left.box)) < 20
      )
      return partner ? [[left, partner]] : []
    })
    if (
      !pairs.some(([p]) => centerY(p.box) < hub.box.y) ||
      !pairs.some(([p]) => centerY(p.box) > bottom(hub.box))
    )
      continue
    selected.add(hub)
    for (const pair of pairs) if (selected.size + 2 <= limit) pair.forEach(p => selected.add(p))
    break
  }
  return selected
}

export function pairZones(
  charts: AuthoringChart[],
  zones: Zone[],
  marks?: Record<string, PageMark>,
  screen?: { width: number; height: number }
) {
  const metrics = charts.filter(c => c.type === 'indicator')
  const primary = radialCards(zones, screen ? metrics.length : 0)
  const lead = metrics.find(c => c.slot?.focus) ?? metrics[0]
  const hub = primary.values().next().value
  const costs = charts.map((chart, i) =>
    zones.map((zone, j) => {
      if (
        screen &&
        chart.type !== 'indicator' &&
        (zone.box.w * screen.width < 179000 || zone.box.h * screen.height < 110000)
      )
        return 1000
      if (zone.box.type === 'primary') return chart === lead ? -500 : 1000
      const anchor = chart.type === 'indicator' && primary.has(zone)
      const priority = anchor && zone === hub && chart === lead ? 48 : anchor ? 32 : 0
      return (
        fit(chart, roleOf(chart, marks?.[chart.key]), zone, !!screen) +
        Math.abs(i - j) * 0.1 -
        priority
      )
    })
  )
  const byChart = assignment(costs)
  return charts.map((chart, i) => ({
    chart,
    zone: costs[i][byChart[i]] < 500 ? zones[byChart[i]] : undefined
  }))
}
