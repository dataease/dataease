import type { ReferenceBox } from '@/api/visualization/authoringTypes'
import {
  distribute,
  inner,
  peerCount,
  type Blueprint,
  type BlueprintGroup
} from './referenceBlueprint'
import { railFeatures } from './referenceContours'
import { bottom, type Bounds } from './referenceZones'

// A measured border may be the only result for a crop. Extract independent
// spatial evidence within it; never invent a label, data binding or value.
export function recoverPanels(picture: HTMLCanvasElement, blueprint: Blueprint) {
  const frames = blueprint.groups.filter(g => !g.primary && g.frame.measured && !g.frame.plain)
  if (frames.length < 2 || !frames.some(unresolved)) return
  const scan = railFeatures(picture)
  const recovered = new Map<BlueprintGroup, ReferenceBox[][]>()
  for (const group of frames.filter(unresolved)) {
    const f = group.frame,
      rows: ReferenceBox[][] = []
    const cards = (count: number) =>
      rows.push(
        Array.from({ length: count }, () => ({
          ...f,
          w: Math.floor(f.w / count),
          role: 'metric',
          type: 'indicator'
        }))
      )
    const tail = (b: Bounds) =>
      scan.detail(
        { ...b, y: bottom(b) - Math.min(b.h * 0.54, 240), h: Math.min(b.h * 0.53, 220) },
        5
      )
    if (f.w <= 340 && f.h >= 555 && f.y < 230) {
      const { donut, rank } = scan.side(f)
      const plots: ReferenceBox[] = []
      if (donut) plots.push({ ...f, y: donut - 100, h: 200, role: 'share', type: 'pie-donut' })
      if (rank) plots.push({ ...f, y: rank - 100, h: 200, role: 'rank', type: 'bar-horizontal' })
      if (!plots.length) continue
      plots.sort((a, b) => a.y - b.y)
      for (const n of scan.readings(f, plots[0].y)) cards(n)
      for (const b of plots) rows.push([b])
      const last = bottom(plots.at(-1)!)
      const detail = tail(f)
      const space = bottom(f) - last
      if (space > (detail ? 470 : 255)) rows.push([{ ...f, role: 'plot', h: 180 }])
      if (detail && space > 148)
        rows.push([{ ...f, h: Math.min(345, space * 0.73), role: 'table', type: 'grid' }])
    } else if (f.w > 360 && f.h >= 350) {
      const head = { ...f, h: Math.min(255, Math.round(f.h * 0.5)) }
      const count = peerCount(picture, head, { ...head, h: 57 })
      if (!count || count < 2 || f.w / count < 75) continue
      const left = { ...f, w: Math.floor(f.w / 2) }
      const right = { ...left, x: f.x + left.w }
      const a = tail(left),
        b = tail(right)
      if (a === b) continue
      cards(count)
      rows.push(
        [left, right].map((box, i) =>
          (i ? b : a) ? { ...box, type: 'grid', role: 'table' } : { ...box, role: 'plot' }
        )
      )
    }
    if (rows.length > 1) recovered.set(group, distribute(inner(f, false), rows, 6))
  }
  const targets = blueprint.groups.flatMap(g => (recovered.get(g) ?? g.rows).flat())
  if (!recovered.size || targets.length > 38 || targets.some(b => b.w < 40 || b.h < 30)) return
  for (const [group, rows] of recovered) group.rows = rows
  blueprint.targets = targets
  if (blueprint.motif === 'soft' && frames.filter(g => scan.caps(g.frame)).length >= 2)
    blueprint.motif = 'filigree'
}

function unresolved(g: BlueprintGroup) {
  const lone = g.rows[0]?.[0]
  return g.rows.length === 1 && g.rows[0].length === 1 && lone?.role === 'plot' && !lone.type
}
