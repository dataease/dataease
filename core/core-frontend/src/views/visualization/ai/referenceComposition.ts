import type {
  AuthoringChart,
  AuthoringPlan,
  ReferenceBox,
  RegionAnchor,
  ReferenceSection
} from '@/api/visualization/authoringTypes'
import type {
  useVisualizationConversation,
  VisualizationContext
} from '@/views/common/ai-visualization/useVisualizationConversation'
import { planTemplate } from './templateBinding'
import { referenceContent } from './referenceContent'
import { orbitBoxes, raisedBoxes } from './referenceScaffold'
import { advance, type AuthoringProgress } from './authoringProgress'
import { distribute, inner, type BlueprintGroup } from './referenceBlueprint'
import { roleOf, type Zone } from './referenceZones'
import { paintOrnaments, paintPart, referencePaint } from './referencePaint'
import type { PageReference } from './referenceSelection'
import type { BoundZone } from './referenceGrid'

const card = (chart: AuthoringChart) => chart.type === 'indicator'

export async function prepareSections(
  ref: PageReference,
  ctx: VisualizationContext,
  plan: AuthoringPlan,
  conversation: ReturnType<typeof useVisualizationConversation>,
  progress: AuthoringProgress,
  signal: AbortSignal,
  authorInput: string,
  catalog?: import('@/api/visualization/authoringTypes').AuthoringDataset[]
) {
  if (ref.native) {
    advance(progress, 'organizeReference')
    return planTemplate(ref.native, ctx, plan, conversation, signal, authorInput, catalog)
  }
  plan = referenceContent(plan)
  ref.paint = referencePaint(ref)
  const groups = ref.blueprint?.groups
  if (!ref.design.features.includes('layout')) return
  const artwork = (sizes?: number[]) =>
    paintOrnaments(ref, ctx, signal, sizes).catch(() => {
      if (!signal.aborted) progress.referenceArtUnavailable = true
    })
  if (!groups) {
    await artwork()
    signal.throwIfAborted()
    return
  }
  const charts = plan.charts
  ref.sections = undefined
  ref.requestedPlacement = false
  advance(progress, 'organizeReference')
  const initial = allocate(charts, groups)
  const makeArt = artwork(initial?.map(row => row.length))
  const captioned = groups.some(g => !g.frame.plain)
  if (initial && (captioned || authorInput?.trim()) && groups.length >= 2 && charts.length <= 40) {
    // Plan the number of real data components before asking for topic
    // coherence. This works with a short dataset as well as a wide one.
    const numbers = (row: AuthoringChart[]) => row.map(c => charts.indexOf(c) + 1)
    const titles = charts.map((c, i) =>
      [
        i + 1,
        roleOf(c, plan.design?.marks[c.key]),
        c.title,
        c.metrics
          .map(m => m.unit)
          .filter(Boolean)
          .join('·')
      ]
        .join(' ')
        .trim()
        .slice(0, 160)
    )
    const location = (i: number) => {
      const { x, y, w, h } = groups[i].frame
      const cx = x + w / 2
      const cy = y + h / 2
      const column = w > 740 ? '通栏' : cx < 340 ? '左' : cx > 660 ? '右' : '中'
      const band = h > 690 ? '整列' : cy < 410 ? '上' : cy > 590 ? '下' : '部'
      return ' ' + column + band + ' @' + [x, y, w, h].join(',')
    }
    const describe = (i: number) => {
      const group = groups[i]
      const capacity = initial[i]
      const types = capacity.map(c => roleOf(c, plan.design?.marks[c.key])).join(',')
      const lead = group.primary ? ' primary #' + numbers(capacity)[0] : ''
      return (
        i +
        1 +
        location(i) +
        ' [' +
        capacity.length +
        ']' +
        lead +
        ' ' +
        types +
        ' #' +
        numbers(capacity).join(',')
      ).slice(0, 232)
    }
    const guide = async (
      purpose: 'locate' | 'sections' | 'captions',
      regions: string[],
      directory = titles
    ) => {
      signal.throwIfAborted()
      const reply = await conversation
        .generate(
          {
            action: 'guide',
            purpose,
            components: [],
            datasetIds: [],
            creative: { grouping: { regions, charts: directory } },
            canvasType: ctx.canvasType,
            resourceId: ctx.resourceId,
            draftRevision: ctx.draftRevision
          },
          authorInput?.trim() || plan.name
        )
        .catch(() => undefined)
      if (!reply) return
      void conversation.release(reply.proof.sessionId)
      signal.throwIfAborted()
      return reply.plan.guidance
    }
    const request = async (regions: string[]) => {
      const result = (await guide('sections', regions))?.sections
      const all = result?.flatMap(s => s.charts) || []
      if (
        result?.length === groups.length &&
        all.length === charts.length &&
        new Set(all).size === charts.length &&
        all.every(n => Number.isInteger(n) && charts[n - 1])
      )
        return result
    }
    // First resolve only the author's explicit positions, without tentative
    // chart numbers that could bias the answer. Plain rails have no headings
    // but still participate. Captioning cannot later move a requested chart.
    const locations = groups.map(
      (group, i) => i + 1 + location(i) + (group.primary ? ' primary' : '')
    )
    const hints = authorInput?.trim() ? (await guide('locate', locations))?.anchors : undefined
    const placed = placeRequested(initial, charts, groups, hints, authorInput)
    let candidate: ReferenceSection[] | undefined
    ref.requestedPlacement = placed !== initial
    let desired = placed
    if (captioned && placed === initial) {
      candidate = await request(groups.map((_, i) => describe(i)))
      const shuffled = candidate?.map(s => s.charts.map(n => charts[n - 1]))
      const roles = (row: AuthoringChart[]) =>
        row
          .map(c => roleOf(c, plan.design?.marks[c.key]))
          .sort()
          .join(',')
      desired =
        shuffled &&
        shuffled.every(
          (row, i) =>
            roles(row) === roles(initial[i]) && (!groups[i].primary || row[0] === initial[i][0])
        )
          ? shuffled
          : allocate(charts, groups, candidate) ?? initial
    }
    const matches = (title: ReferenceSection | undefined, row: AuthoringChart[]) =>
      !!title &&
      title.charts.length === row.length &&
      numbers(row).every(n => title.charts.includes(n))
    // Only name the final groups. The naming pass sees the actual members
    // together, with no editable assignments and no provisional aliases.
    let captions: string[] | undefined
    if (captioned) {
      const members = desired.flatMap((row, i) =>
        row.map(c =>
          [
            i + 1,
            roleOf(c, plan.design?.marks[c.key]),
            c.title,
            ...c.metrics.map(m => m.unit).filter(Boolean)
          ]
            .join(' ')
            .slice(0, 160)
        )
      )
      captions = (await guide('captions', locations, members))?.captions
    }
    ref.sections = desired.map((row, i) => ({
      charts: numbers(row),
      title: captions?.[i] || (captioned && matches(candidate?.[i], row) ? candidate![i].title : '')
    }))
  }
  await makeArt
  signal.throwIfAborted()
}

// Relative position and table shape are independent. In particular a rail
// that held a donut in the reference is still a valid destination for a
// requested table. Exchange whole verified charts, keeping every region
// populated and protecting the focal metric and all other quoted targets.
function placeRequested(
  rows: AuthoringChart[][],
  charts: AuthoringChart[],
  groups: BlueprintGroup[],
  hints: RegionAnchor[] | undefined,
  input: string
) {
  const requests = new Map<AuthoringChart, number>()
  for (const { chart, region, quote } of hints ?? []) {
    const item = charts[chart - 1]
    if (!item || !groups[region - 1] || !quote.trim() || !input?.includes(quote)) continue
    const prior = requests.get(item)
    requests.set(item, prior == null || prior === region - 1 ? region - 1 : -1)
  }
  if (!requests.size) return rows
  const output = rows.map(row => [...row])
  for (const [chart, to] of requests) {
    const from = output.findIndex(row => row.includes(chart))
    if (to < 0 || from < 0 || from === to) continue
    const index = output[from].indexOf(chart)
    const lead = groups[from].primary && index === 0
    if (lead || ((groups[to].primary || groups[to].frame.radial) && !card(chart))) continue
    const peers = output[to].filter((other, i) => {
      if ((groups[to].primary && !i) || requests.get(other) === to) return false
      return card(other) || (!groups[from].primary && !groups[from].frame.radial)
    })
    const fit = (c: AuthoringChart) => {
      if (requests.get(c) === from) return 5
      if (roleOf(c) === roleOf(chart)) return 4
      if (card(c) === card(chart)) return 3
      // Preserve the last analysis chart on a long rail.
      if (
        !card(chart) &&
        output[from].filter(x => !card(x)).length === 1 &&
        groups[from].frame.h >= 555
      )
        return 0
      return 1
    }
    const peer = peers.sort((a, b) => fit(b) - fit(a))[0]
    if (!peer || !fit(peer)) continue
    output[to][output[to].indexOf(peer)] = chart
    output[from][index] = peer
  }
  for (const [i, group] of groups.entries()) {
    if (
      !group.frame.plain ||
      !group.rows.flat().some(b => b.role === 'map' || b.role === 'feature')
    )
      continue
    const row = output[i]
    const focus = row.findIndex(c => !card(c) && requests.get(c) === i)
    if (focus > 0) row.unshift(...row.splice(focus, 1))
  }
  return output
}

export interface BoundSection {
  group: BlueprintGroup
  title: string
  items: BoundZone[]
}

function focalPlot(group: BlueprintGroup) {
  const frame = group.frame
  const focalPanel = frame.w >= 320 && frame.h >= 400 && frame.x < 460 && frame.x + frame.w > 540
  if (!frame.plain && !focalPanel) return false
  return group.rows
    .flat()
    .some(
      b =>
        b.role === 'map' ||
        b.role === 'feature' ||
        (focalPanel && frame.stepped && b.role === 'plot')
    )
}

// A slot expresses a visual role, never a field binding. The assignment is
// a permutation of the verified charts. It cannot change filters or aggregations.
function allocate(charts: AuthoringChart[], groups: BlueprintGroup[], hints?: ReferenceSection[]) {
  const slots = groups.map(g => g.rows.flat())
  const lists: AuthoringChart[][] = groups.map(() => [])
  const available = new Set(charts)
  const place = (item: AuthoringChart, index: number) => {
    lists[index].push(item)
    available.delete(item)
  }
  const hinted = (chart: AuthoringChart, i: number) =>
    hints?.[i].charts.includes(charts.indexOf(chart) + 1)
  // Do not let an optional reading order eject the main observation. A
  // missing breakdown is filled by other, independently verified readings.
  for (const [i, g] of groups.entries()) {
    if (!g.primary) continue
    const metrics = [...available].filter(card)
    const lead = metrics.find(c => c.slot?.focus) ?? metrics[0]
    if (!lead) return
    place(lead, i)
    const reserve = groups.filter((b, k) => !b.primary || (k > i && b.primary)).length
    const n = Math.min(slots[i].length - 1, available.size - reserve)
    const peers = metrics
      .filter(c => c !== lead)
      .sort((a, b) => Number(hinted(b, i) ?? false) - Number(hinted(a, i) ?? false))
    for (const item of peers.slice(0, Math.max(0, n))) place(item, i)
  }
  const regular = groups.flatMap((g, i) => (g.primary ? [] : [i]))
  // Preserve a continuous table above / below a divided area. A new
  // internal column cannot cut through it, even when grouping is retried.
  const spans = new Set(
    regular.filter(
      i => groups[i].frame.w >= 800 && slots[i].length === 1 && slots[i][0].role === 'table'
    )
  )
  for (const i of spans) {
    const detail =
      [...available].find(c => roleOf(c) === 'table') ?? [...available].find(c => !card(c))
    if (detail && available.size >= regular.length) place(detail, i)
  }
  // A short, wide lower panel has a more specific purpose than the long
  // mixed rails. Reserve its matching content before the general balancing.
  if (groups.some(g => g.frame.focalY)) {
    for (const i of regular) {
      if (slots[i].length !== 1 || groups[i].frame.w < 320) continue
      const role = slots[i][0].role
      const exact = [...available].find(c => !card(c) && roleOf(c) === role)
      const extra =
        [...available].filter(card).length -
        regular.reduce((n, j) => n + slots[j].filter(b => b.role === 'metric').length, 0)
      const substitute = extra > 0 ? [...available].find(card) : undefined
      const c = exact ?? substitute
      if (c && available.size >= regular.length) place(c, i)
    }
  }
  // A large geographic/subject panel still needs the strongest available
  // analysis when the fields cannot provide locations. Prefer a complete
  // comparison to an unrelated locator or a fabricated geographic code.
  const central = regular
    .filter(i => focalPlot(groups[i]))
    .sort((i, j) => groups[j].frame.w - groups[i].frame.w)[0]
  if (central != null && available.size >= regular.length) {
    const priority = (c: AuthoringChart) => {
      const role = roleOf(c)
      const substitution =
        role === 'feature'
          ? 12
          : role === 'rank' || role === 'plot'
          ? 8
          : role === 'trend'
          ? 5
          : role === 'share'
          ? 4
          : 0
      return substitution + (c.slot?.focus ? 2 : 0)
    }
    const focus = [...available].filter(c => !card(c)).sort((a, b) => priority(b) - priority(a))[0]
    if (focus) place(focus, central)
    // The intact colour band often sits between two full-height rails.
    // Keep it intact while reserving a real observation for every other group.
    const reserve = regular.filter(i => i !== central).length
    const capacity = slots[central].filter(b => b.role === 'metric').length
    const remainingCards = [...available].filter(card)
    const cardRails = regular.filter(
      i => i !== central && groups[i].frame.h >= 460 && slots[i].some(b => b.role === 'metric')
    )
    const sideCards = Math.min(
      cardRails.length,
      Math.max(0, remainingCards.length - Math.min(2, capacity))
    )
    const peers = remainingCards.slice(
      0,
      Math.max(0, Math.min(available.size - reserve, capacity, remainingCards.length - sideCards))
    )
    for (const c of peers) place(c, central)
    // A wide native detail on a narrow rail shows very few of its
    // columns. Share the long central analysis with it when there is
    // sufficient vertical room for both, keeping the rail readings.
    const center = groups[central].frame
    const table = [...available].find(
      c => roleOf(c) === 'table' && c.dimensions.length + c.metrics.length >= 6
    )
    if (
      table &&
      center.w > 405 &&
      center.h >= 710 &&
      available.size > reserve &&
      !regular.some(i => i !== central && slots[i].some(b => b.role === 'table'))
    )
      place(table, central)
    const trailing = slots[central].filter(
      b => b.role !== 'metric' && b.role !== 'map' && b.role !== 'feature'
    )
    // Preserve the chart below a map. Do not stretch an unrelated two-bar
    // comparison through the bottom row when an actual trend is available.
    const railReserve = regular
      .filter(i => i !== central)
      .reduce(
        (n, i) =>
          n +
          Math.min(
            groups[i].frame.h >= 600 ? 2 : 1,
            slots[i].filter(slot => slot.role !== 'metric').length
          ),
        0
      )
    for (const slot of trailing) {
      if (available.size <= reserve || [...available].filter(c => !card(c)).length <= railReserve)
        break
      const peer = [...available].find(c => roleOf(c) === slot.role)
      if (peer) place(peer, central)
    }
  }
  // Give most weight to scarce plots on tall rails. A single number never
  // competes with a table or a breakdown chart for the whole column.
  const weight = (c: AuthoringChart) => (card(c) ? 1 : 3.2)
  const cost = (i: number) => lists[i].reduce((s, c) => s + weight(c), 0)
  const capacity = (i: number) =>
    Math.max(
      1,
      slots[i].reduce((s, b) => s + (b.role === 'metric' ? 1 : 3.2), 0)
    )
  const matching = (c: AuthoringChart, i: number) => {
    const targetRole = (v: AuthoringChart) =>
      v.type === 'bar' && v.metrics.length === 1 && slots[i].some(b => b.role === 'rank')
        ? 'rank'
        : roleOf(v)
    const role = targetRole(c)
    const comparison = c.type === 'bar' && role === 'rank'
    const room =
      slots[i].filter(b => b.role === role).length -
      lists[i].filter(b => targetRole(b) === role).length
    const tall = groups[i].frame.h > groups[i].frame.w * 2
    const needsPlot = lists[i].every(card) && slots[i].some(b => b.role !== 'metric')
    const free = lists[i].length < slots[i].length
    return (
      (room > 0 ? (card(c) ? 5 : 15) : comparison ? 12 : 0) +
      (hinted(c, i) ? (card(c) ? 10 : 5) : 0) +
      (free ? 2 : 0) +
      (!card(c) && needsPlot ? (tall ? 11 : 5) : 0) +
      (lists[i].length === 0 ? 1 : 0) -
      (6 * (cost(i) + weight(c) / 2)) / capacity(i)
    )
  }
  // Place a table with a single possible home before a generic bar that
  // would otherwise take its space. Preserve author order on equal matches.
  const specificity = (item: AuthoringChart) => {
    const role = roleOf(item)
    const n = regular
      .flatMap(i => slots[i])
      .filter(b => b.role === role || (item.type === 'bar' && b.role === 'rank')).length
    return n ? 1 / n : 0
  }
  const order = [...available].sort(
    (a, b) => weight(b) - weight(a) || specificity(b) - specificity(a)
  )
  for (const c of order) {
    const empty = regular.filter(i => !lists[i].length)
    const free = regular.filter(
      i =>
        !(
          (spans.has(i) ||
            central === i ||
            (groups.some(g => g.frame.focalY) && groups[i].frame.w > 320)) &&
          lists[i].length >= slots[i].length
        )
    )
    // When a map has been replaced, matching by type alone may consume
    // every comparison on one side. Give each tall chart area a real plot
    // before assigning the last few plots to already occupied areas.
    const pool = available.size <= empty.length ? empty : free.length ? free : [...regular]
    const missing = pool.filter(
      i =>
        groups[i].frame.h >= 460 &&
        (card(c)
          ? slots[i].some(b => b.role === 'metric') && !lists[i].some(card)
          : slots[i].some(b => b.role !== 'metric') && lists[i].every(card))
    )
    const left = [...available].filter(item => card(item) === card(c)).length
    // A single short table cannot fill the full height of a column.
    // When plots are scarce, prefer two readings on each long rail to
    // a third chart below a centre already containing a visual and cards.
    const underserved =
      !card(c) && central != null
        ? pool.filter(
            i =>
              i !== central &&
              groups[i].frame.h >= 600 &&
              lists[i].filter(v => !card(v)).length <
                Math.min(2, slots[i].filter(s => s.role !== 'metric').length)
          )
        : []
    const destinations =
      missing.length && left <= missing.length
        ? missing
        : underserved.length && left <= 2 * underserved.length
        ? underserved
        : pool
    const best = destinations.sort((a, b) => matching(c, b) - matching(c, a))[0]
    if (best === undefined) return
    place(c, best)
  }
  if (lists.some(list => !list.length)) return
  shareReadings(groups, lists)
  // A column of small badges can have many more detected slots than
  // its counterpart. Balanced loading matters when real plots, not
  // badges, take those slots. Keep each scarce role on its original rail.
  const rails = regular.filter(i => {
    const f = groups[i].frame
    return i !== central && f.h >= 555 && f.h >= f.w * 1.75
  })
  if (rails.length === 2) {
    const width = (i: number) => groups[i].frame.w
    const height = (i: number) => groups[i].frame.h
    const [dense, open] = [...rails].sort((i, j) => cost(j) / height(j) - cost(i) / height(i))
    const ratio = (a: number, b: number) => Math.min(a, b) / Math.max(a, b)
    if (ratio(width(dense), width(open)) >= 0.7 && ratio(height(dense), height(open)) >= 0.82) {
      const imbalance = (move: number) =>
        Math.abs((cost(dense) - move) / height(dense) - (cost(open) + move) / height(open))
      while (
        cost(dense) / height(dense) > (1.48 * cost(open)) / height(open) &&
        lists[dense].length > 1
      ) {
        const candidates = lists[dense].filter(c => {
          if (c.slot?.fixedRow || c.slot?.focus || imbalance(weight(c)) >= imbalance(0) * 0.88)
            return false
          const role = roleOf(c)
          const repeated = lists[dense].filter(v => roleOf(v) === role).length > 1
          return (
            repeated ||
            slots[open].some(b => b.role === role) ||
            !slots[dense].some(b => b.role === role)
          )
        })
        const best = candidates.sort(
          (a, b) =>
            imbalance(weight(a)) - imbalance(weight(b)) || matching(b, open) - matching(a, open)
        )[0]
        if (!best) break
        lists[dense].splice(lists[dense].indexOf(best), 1)
        lists[open].push(best)
      }
    }
  }
  // A lone grouped summary standing in for several stacked views can
  // be mostly blank even when its panel extends to the bottom. Retain
  // the summary at the foot and reuse spare readings from the main row.
  if (central != null && groups[central].frame.plain) {
    const row = lists[central]
    for (const i of rails) {
      const column = lists[i]
      if (
        column.length !== 1 ||
        column[0].type !== 'table' ||
        !groups[i].frame.plain ||
        groups[i].rows.length < 2 ||
        !groups[i].rows.at(-1)?.every(b => b.role === 'table')
      )
        continue
      const spare = row.filter(
        c => card(c) && !c.slot?.focus && !c.slot?.anchor && !c.slot?.fixedRow && !c.slot?.overlay
      )
      const count = Math.min(
        2,
        groups[i].rows.length - 1,
        row.filter(card).length - 2,
        spare.length
      )
      if (count <= 0) continue
      for (const metric of spare.slice(-count)) {
        row.splice(row.indexOf(metric), 1)
        column.push(metric)
      }
    }
  }
  return lists
}

// If a comparison row has no matching series in the selected datasets,
// avoid filling its entire width with a single unrelated number. Keep the
// main observations and any explicitly positioned charts in the dense strip.
function shareReadings(groups: BlueprintGroup[], lists: AuthoringChart[][]) {
  const strips = groups.flatMap((g, i) =>
    g.frame.tiled &&
    g.rows.length === 1 &&
    g.rows[0].every(b => b.role === 'metric') &&
    lists[i].every(card)
      ? [lists[i]]
      : []
  )
  if (!strips.length) return
  for (const [i, g] of groups.entries()) {
    const row = lists[i]
    const { w, h, tiled } = g.frame
    if (
      !tiled ||
      g.primary ||
      g.rows.length !== 1 ||
      g.rows[0].some(b => b.role === 'metric') ||
      !row.every(card) ||
      h < 155 ||
      w < h * 2 ||
      w < 515
    )
      continue
    const size = Math.min(5, Math.round(w / h))
    while (row.length < size) {
      const donor = strips
        .filter(b => b.length > Math.max(3, row.length + 1))
        .sort((a, b) => b.length - a.length)[0]
      if (!donor) break
      const pinned = donor.at(-1)?.slot
      if (pinned?.focus || pinned?.anchor || pinned?.fixedRow || pinned?.overlay) break
      row.unshift(donor.pop()!)
    }
  }
}

interface SectionCell {
  box: ReferenceBox
  chart: AuthoringChart
}

// A pie and a number often share a panel in the source. Their rendered
// minimum widths differ. Separate them vertically only when the sum cannot
// fit, otherwise take the missing pixels from the wider neighbour.
function fitRows(rows: SectionCell[][], span: number, width: number, height: number) {
  const least = (c: SectionCell) => Math.ceil((card(c.chart) ? 98000 : 179000) / width)
  const floor = (row: SectionCell[]) => (row.every(s => card(s.chart)) ? 46 : 111)
  const initial = rows.reduce((sum, row) => sum + floor(row), 0)
  const gap =
    initial + rows.length * 5 > height ||
    rows.some(row => row.reduce((n, c) => n + least(c) + 7, -7) > span)
      ? 3
      : 7
  const adjusted: SectionCell[][] = []
  for (const row of rows) {
    let available = span
    let line: SectionCell[] = []
    for (const cell of row) {
      const w = least(cell)
      if (line.length && available < w) {
        adjusted.push(line)
        line = []
        available = span
      }
      line.push(cell)
      available -= w + gap
    }
    if (line.length) adjusted.push(line)
  }
  // A short screen with controls may not fit every row. Join only
  // neighbours that fit side by side, leaving the hero value intact.
  let needed = adjusted.reduce((sum, row) => sum + floor(row), 0)
  const size = (row: SectionCell[]) => row.reduce((n, c) => n + least(c) + gap, -gap)
  for (let i = adjusted.length - 1; i > 0 && needed + adjusted.length * 5 > height; i--) {
    const a = adjusted[i - 1],
      b = adjusted[i]
    if ([...a, ...b].some(item => item.box.type === 'primary') || size(a) + gap + size(b) > span)
      continue
    needed -= Math.min(floor(a), floor(b))
    a.push(...b)
    adjusted.splice(i, 1)
  }
  return { rows: adjusted, least, gap }
}

function fill(
  group: BlueprintGroup,
  charts: AuthoringChart[],
  plan: AuthoringPlan,
  room?: number,
  width?: number
) {
  const pool = new Set(charts)
  const output: SectionCell[][] = []
  const first = group.primary ? charts[0] : undefined
  const gridCards =
    (!group.frame.tiled || group.rows.every(row => row.every(b => b.role !== 'metric'))) &&
    !first &&
    charts.every(card) &&
    !group.rows.flat().some(b => b.type === 'medallion' || b.type === 'stat')
  if (group.frame.focalY && charts.length === 1 && first && card(first))
    return [{ chart: first, box: { ...group.rows[0][0] } }]
  if (first && !card(first)) return
  if (group.frame.radial && charts.every(card)) {
    const arrange = group.frame.raised ? raisedBoxes : orbitBoxes
    const orbit = arrange(group.frame, group.rows.flat().slice(0, charts.length))
    if (orbit.length !== charts.length) return
    return charts.map((chart, i) => ({ chart, box: orbit[i] }))
  }
  const role = (c: AuthoringChart) => roleOf(c, plan.design?.marks[c.key])
  const emphasis = focalPlot(group)
    ? charts.find(c => !card(c) && role(c) !== 'table') ?? charts.find(c => !card(c))
    : undefined
  const side = group.frame.plotSide
  if (width && room && emphasis && side && !first && role(emphasis) !== 'table') {
    const peers = charts.filter(card)
    const rect = inner(group.frame, false)
    const span = Math.round(rect.w * 0.38)
    const step = Math.floor(rect.h / Math.max(1, peers.length))
    const lead = group.rows.flat().find(b => b.role === 'map' || b.role === 'feature')
    if (
      lead &&
      peers.length > 0 &&
      peers.length + 1 === charts.length &&
      span * width >= 216000 &&
      (rect.w - span - 9) * width >= 328000 &&
      (step - 7) * room >= 89000
    ) {
      const edge = rect.x + rect.w
      return [
        {
          chart: emphasis,
          box: {
            ...lead,
            ...rect,
            x: side === 'left' ? rect.x : rect.x + span + 9,
            w: rect.w - span - 9
          }
        },
        ...peers.map((chart, i) => ({
          chart,
          box: {
            role: 'metric' as const,
            type: 'indicator',
            x: side === 'left' ? edge - span : rect.x,
            y: rect.y + step * i,
            w: span,
            h: i === peers.length - 1 ? rect.h - i * step : step - 7
          }
        }))
      ]
    }
  }
  // Match the strongest roles first. A missing source role in a tiled
  // row may still be occupied by a different native view. Retain that
  // measured slot rather than sending the remaining plot to a new row.
  const chosen = new Map<ReferenceBox, AuthoringChart>()
  const template = gridCards ? [] : group.rows
  for (const row of template) {
    for (const box of row) {
      const chart =
        first && box.type === 'primary'
          ? first
          : emphasis && (box.role === 'map' || box.role === 'feature')
          ? emphasis
          : [...pool].find(c => c !== emphasis && role(c) === box.role) ??
            (box.role === 'rank'
              ? [...pool].find(c => c !== emphasis && c.type === 'bar' && c.metrics.length === 1)
              : undefined)
      if (chart && pool.delete(chart)) chosen.set(box, chart)
    }
  }
  for (const row of template) {
    const items: SectionCell[] = []
    for (const box of row) {
      const chart = chosen.get(box) ?? (group.frame.tiled ? [...pool][0] : undefined)
      if (!chart) continue
      pool.delete(chart)
      const substitute = !chosen.has(box)
      const single =
        row.length > 1 && box.type === 'medallion' && row.filter(b => chosen.has(b)).length === 1
      const slot = substitute
        ? { ...box, role: role(chart), type: undefined }
        : single
        ? { ...box, type: 'indicator' }
        : box
      items.push({ chart, box: slot })
    }
    if (items.length) output.push(items)
  }
  // Co-locate extra readings and replace unsupported views locally. Never
  // shrink a single remaining analysis chart to a one-value badge.
  const spare = [...pool].filter(card)
  const widthLimit = Math.max(1, Math.floor(group.frame.w / 90))
  const columns = Math.max(
    1,
    Math.min(
      widthLimit,
      Math.round(Math.sqrt((spare.length * group.frame.w * 1.6) / group.frame.h))
    )
  )
  const rowCount = Math.ceil(spare.length / columns)
  for (let index = 0; index < rowCount; index++) {
    const cards = spare.splice(0, Math.ceil(spare.length / (rowCount - index))).map(chart => ({
      chart,
      box: { ...group.frame, role: 'metric' as const, type: 'indicator' }
    }))
    output.push(cards)
  }
  const plots = [...pool].filter(c => !card(c))
  const across = group.frame.w >= 350 ? 2 : 1
  while (plots.length)
    output.push(
      plots
        .splice(0, across)
        .map(chart => ({ chart, box: { x: 0, y: 0, w: 100, h: 150, role: role(chart) } }))
    )
  if (
    !group.primary &&
    !group.frame.plain &&
    output.length === 2 &&
    output[0].length >= 4 &&
    output[0].every(item => card(item.chart)) &&
    output[1].length === 1 &&
    ['table', 'detail'].includes(output[1][0].chart.type) &&
    group.frame.h > 375
  ) {
    const half = output[0].splice(Math.ceil(output[0].length / 2))
    output.splice(1, 0, half)
  }
  // When a reference rail ends with a table, a replacement chart for
  // a missing trend or map still belongs above that table.
  const last = group.rows.at(-1)
  if (last?.length && last.every(b => b.role === 'table') && !group.primary) {
    const table = (row: SectionCell[]) => Number(row.every(cell => role(cell.chart) === 'table'))
    output.sort((a, b) => table(a) - table(b))
  }
  const region = inner(group.frame, group.primary)
  if (group.frame.plain && !first && !emphasis && group.frame.w > 305) {
    // The strongest view owns the central panel when a map cannot use
    // the user's data. Other readings stay at its edges.
    output.sort((a, b) => Number(a.some(v => !card(v.chart))) - Number(b.some(v => !card(v.chart))))
  }
  const fit = width && room ? fitRows(output, region.w, width, (region.h * room) / 1000) : undefined
  const gap = fit?.gap ?? 7
  const lines = fit?.rows ?? output
  const boxes = distribute(
    region,
    lines.map(row => row.map(s => s.box)),
    gap,
    room && room > 0
      ? lines.map(row => Math.ceil((row.every(s => card(s.chart)) ? 46000 : 111000) / room))
      : undefined
  )
  return lines.flatMap((row, y) => {
    const slots = boxes[y]
    if (fit && row.length > 1) {
      let remaining = region.w - gap * (row.length - 1)
      let reserved = row.reduce((sum, cell) => sum + fit.least(cell), 0)
      let start = region.x
      for (const [x, slot] of slots.entries()) {
        const min = fit.least(row[x])
        reserved -= min
        slot.x = start
        slot.w =
          x === slots.length - 1 ? remaining : Math.max(min, Math.min(slot.w, remaining - reserved))
        remaining -= slot.w
        start += slot.w + gap
      }
    }
    return row.map(({ chart }, x) => ({ chart, box: slots[x] }))
  })
}

export function bindSections(
  ref: PageReference,
  plan: AuthoringPlan,
  room?: number,
  width?: number
): BoundSection[] | undefined {
  const blueprint = ref.blueprint
  if (!blueprint || plan.charts.length < blueprint.groups.length) return
  const groups = blueprint.groups
  const verified = ref.sections?.flatMap(s => s.charts)
  const lists =
    verified?.length === plan.charts.length &&
    new Set(verified).size === verified.length &&
    verified.every(n => !!plan.charts[n - 1]) &&
    ref.sections?.length === groups.length &&
    ref.sections.every(s => s.charts.length)
      ? ref.sections.map(s => s.charts.map(n => plan.charts[n - 1]))
      : allocate(plan.charts, groups)
  if (!lists) return
  const result: BoundSection[] = []
  for (const [i, group] of groups.entries()) {
    const charts = lists[i]
    const fields = fill(group, charts, plan, room, width)
    if (!fields) return
    const mapped = ref.sections?.[i]
    const exact =
      mapped?.title &&
      mapped.charts.length === charts.length &&
      mapped.charts.every(n => charts.includes(plan.charts[n - 1]))
    const captions = charts.map(c => c.title).filter((s, i, all) => s && all.indexOf(s) === i)
    // A single plot already has a verified title. Reuse it on its ribbon
    // so the chart does not show two near-identical headings.
    const title =
      group.primary || (charts.length === 1 && !card(charts[0]))
        ? charts[0].title
        : exact
        ? mapped!.title
        : captions.slice(0, 2).join(' · ').length <= 17
        ? captions.slice(0, 2).join(' · ')
        : captions[0]
    const items = fields.map(({ chart, box }) => {
      const zone: Zone = { box, part: paintPart(ref, box, i) }
      return { ...zone, chart, sectionBounds: group.frame }
    })
    result.push({ group, title, items })
  }
  return result
}
