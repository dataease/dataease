import type {
  AuthoringChart,
  AuthoringPlan,
  ReferenceBox
} from '@/api/visualization/authoringTypes'
import { distribute } from './creationGeometry'
import type { BoundZone } from './referenceGrid'
import { paintPart } from './referencePaint'
import type { PageReference } from './referenceSelection'
import { bottom, roleOf, type Bounds } from './referenceZones'

// Reserve only the explicitly fixed rows. An authored prefix or footer
// must not turn the rest of a full-height composition into generic rows.
// Project both edges of every frame and child through the same transform.
export function reserveBands(ref: PageReference, plan: AuthoringPlan, width: number, room: number) {
  const blueprint = ref.blueprint
  if (!blueprint || room <= 0) return
  const fixed = new Set(plan.charts.flatMap(c => (c.slot?.fixedRow ? [c.slot.row] : [])))
  const body: AuthoringChart[] = []
  const rows = new Map<number, AuthoringChart[]>()
  for (const chart of plan.charts) {
    const slot = chart.slot
    if (!slot || slot.overlay) return
    if (!fixed.has(slot.row)) {
      body.push(chart)
      continue
    }
    const group = rows.get(slot.row) ?? []
    group.push(chart)
    rows.set(slot.row, group)
  }
  if (!rows.size || body.length < blueprint.groups.length) return
  const numbers = body.map(c => c.slot!.row)
  const first = Math.min(...numbers),
    last = Math.max(...numbers)
  if ([...fixed].some(n => first < n && n < last)) return
  // Leave a genuine interleaved filter or a simultaneous column anchor
  // to the native layout solver if it needs a cut through the composition.
  if (plan.queries.some(q => q.row != null && q.row >= Math.min(...fixed, first))) return
  const pinned: BoundZone[] = []
  const gap = 8
  const header = blueprint.header ? bottom(blueprint.header) : 0
  const start = Math.min(...blueprint.groups.map(g => g.frame.y))
  const end = Math.max(...blueprint.groups.map(g => bottom(g.frame)))
  let top = Math.max(start, header + gap),
    foot = end
  const order = [...rows].sort(([a], [b]) => (a > last && b > last ? b - a : a - b))
  for (const [n, charts] of order) {
    if (charts.some(c => c.slot?.anchor)) return
    const metric = charts.every(c => c.type === 'indicator')
    const h = metric
      ? Math.max(98, Math.ceil(82_000 / room))
      : Math.max(195, Math.ceil(158_000 / room))
    const widths = distribute(
      976 - gap * (charts.length - 1),
      charts.map(c => Math.ceil((c.type === 'indicator' ? 105_000 : 190_000) / width)),
      charts.map(c => c.slot!.weight ?? 1)
    )
    if (!widths) return
    const y = n < first ? top : foot - h
    let x = 12
    for (const [index, chart] of charts.entries()) {
      const box: ReferenceBox = {
        x,
        y,
        w: widths[index],
        h,
        role: roleOf(chart, plan.design?.marks[chart.key])
      }
      pinned.push({ chart, box, part: paintPart(ref, box) })
      x += box.w + gap
    }
    if (n < first) top += h + gap
    else foot -= h + gap
  }
  if (foot - top < (end - start) * 0.48 || start >= end) return
  const y = (at: number) => Math.round(top + ((at - start) * (foot - top)) / (end - start))
  const project = <T extends Bounds>(b: T): T => ({ ...b, y: y(b.y), h: y(bottom(b)) - y(b.y) })
  const groups = blueprint.groups.map(g => ({
    ...g,
    frame: project(g.frame),
    rows: g.rows.map(row => row.map(project))
  }))
  const sections = ref.sections?.map(s => {
    const charts = s.charts.map(n => body.indexOf(plan.charts[n - 1]) + 1).filter(n => n > 0)
    return { title: charts.length === s.charts.length ? s.title : '', charts }
  })
  return {
    pinned,
    plan: { ...plan, charts: body },
    ref: { ...ref, sections, blueprint: { ...blueprint, groups } }
  }
}
