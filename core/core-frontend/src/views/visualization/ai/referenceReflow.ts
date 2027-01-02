import type {
  AuthoringRenderBox,
  AuthoringRenderOption,
  DesignDecision,
  DesignReview
} from '@/api/visualization/authoringTypes'
import type { PageReference } from './referenceSelection'
import type { Bounds } from './referenceZones'

type Metrics = AuthoringRenderBox['metrics']
type Tile = DesignReview['items'][number]

const overflow = (m: Metrics) =>
  Math.max(
    m.titleOverflow ?? 0,
    m.numberOverflow ?? 0,
    m.headingOverflow ?? 0,
    m.controlOverflow ?? 0
  )
const broken = (m: Metrics) =>
  !!(m.brokenLabels || m.labelCollisions || m.tickCollisions || m.rankSkipped || m.rankUnscaled)

export const readingIssue = (m: Metrics) => broken(m) || overflow(m) > 1 || (m.clipped ?? 0) > 1

function sameParent(a?: Bounds, b?: Bounds) {
  return a && b ? (['x', 'y', 'w', 'h'] as const).every(k => Math.abs(a[k] - b[k]) <= 1) : a === b
}

// Work in the same units as the native editor. Only the common edge of two
// neighbours can move. Keep the outer box, separation and row alignment.
// A candidate still needs an actual render, regression checks and a verdict.
function exchange(item: Tile, box: AuthoringRenderBox, donor: Tile, maxGap: number) {
  const [x, y, w, h] = item.rect
  const [l, t, u, v] = donor.rect
  if (y !== t || h !== v) return
  const left = l < x
  const gap = left ? x - l - u : l - x - w
  if (gap < 0 || gap > maxGap) return
  const needed = Math.ceil((w * (overflow(box.metrics) + 6)) / Math.max(1, box.width))
  const spare = Math.min(Math.floor(u * 0.15), Math.ceil(w * 0.2))
  const step = Math.min(spare, Math.max(needed, broken(box.metrics) ? Math.ceil(w * 0.12) : 1))
  if (step < 1 || u <= step) return
  const edits: DesignDecision['edits'] = [
    { id: item.id, rect: [left ? x - step : x, y, w + step, h], style: {} },
    { id: donor.id, rect: [left ? l : l + step, t, u - step, v], style: {} }
  ]
  return edits
}

// A reduced screenshot can miss the last character of an axis or a wrapped
// number. Offer targeted fixes on the measured winner, never on a stale trial.
export function referenceRepairs(
  ref: PageReference,
  boxes: AuthoringRenderBox[],
  request: DesignReview,
  options: AuthoringRenderOption[],
  dashboard: boolean
) {
  const affected = boxes.filter(b => ref.placed?.has(b.id) && readingIssue(b.metrics))
  if (!affected.length) return []
  const changes: { repairs: string[]; edits: DesignDecision['edits'] }[] = []
  const candidates = new Set([
    'fitTitle',
    'fitNumber',
    'fitControls',
    'fitPieLabels',
    'rotateTicks'
  ])
  const repairs = options.flatMap((o, i) =>
    candidates.has(o.action) && o.targets.some(id => affected.some(b => b.id === id))
      ? ['v' + (i + 1)]
      : []
  )
  if (repairs.length) changes.push({ repairs, edits: [] })
  const movable = request.items.filter(item => {
    const target = ref.placed?.get(item.id)
    return (
      target &&
      !item.fixed &&
      !item.anchor &&
      !ref.anchoredTitles?.has(item.id) &&
      target.type !== 'primary' &&
      !['header', 'query', 'feature', 'map'].includes(target.role)
    )
  })
  for (const box of affected) {
    const item = movable.find(i => i.id === box.id)
    if (!item || !box.width) continue
    const donors = movable
      .filter(
        d =>
          d !== item &&
          !affected.some(a => a.id === d.id) &&
          sameParent(ref.limits?.get(d.id), ref.limits?.get(item.id))
      )
      .sort((a, b) => b.rect[2] - a.rect[2])
    for (const donor of donors) {
      const edits = exchange(item, box, donor, dashboard ? 0 : request.width * 0.025)
      if (edits) changes.push({ repairs: [], edits })
    }
  }
  return changes
}
