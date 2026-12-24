import type {
  AuthoringCanvasType,
  AuthoringCheckFinding,
  AuthoringLayoutCandidate,
  AuthoringLayoutRect,
  AuthoringLayoutSuggestion
} from '@/api/visualization/authoringTypes'
import { inspectionWrites, type PeerDifference } from './inspectionPeers'
import { isEqual } from 'lodash-es'
import { useI18n } from '@/hooks/web/useI18n'

export type Issue = {
  kind: AuthoringCheckFinding['kind']
  reason: AuthoringCheckFinding['reason'] | 'modelLayout'
  id?: string
  title?: string
  size?: number
  colors?: string[]
  suggestedTitle?: string
  suggestedColors?: string[]
  suggestedPalette?: { scheme: string; colors: string[] }
  fix?: 'font' | 'yuan' | 'peer' | 'layout' | 'title' | 'palette'
  layout?: {
    candidate: AuthoringLayoutCandidate
    before: AuthoringLayoutRect[]
    suggestion?: AuthoringLayoutSuggestion
    rightGap?: { id: string; startRow: number; endRow: number; columns: number }
    grid: boolean
  }
  peer?: PeerDifference
  fieldIds?: string[]
  datasetId?: string
  canvasId?: string
  canvasType?: AuthoringCanvasType
  layerNames?: string[]
  locked?: boolean
}
export function inspectionKey(issue: Issue) {
  if (issue.layout) return issue.reason + '-' + issue.layout.candidate.id
  const peer = issue.peer
  return (
    issue.reason +
    '-' +
    issue.id +
    (peer ? '-' + peer.property : '') +
    (peer?.comparisonOnly ? '-' + peer.referenceIds.join(',') : '')
  )
}

export function layoutDifferenceRows(issue: Issue, titles: Record<string, string>) {
  if (!issue.layout) return []
  const { before, candidate, grid } = issue.layout
  const { t } = useI18n('ai_authoring')
  const format = (r: AuthoringLayoutRect) =>
    t(grid ? 'review.layout_grid_rect' : 'review.layout_pixel_rect', {
      x: Number((r.x + (grid ? 1 : 0)).toFixed(2)),
      y: Number((r.y + (grid ? 1 : 0)).toFixed(2)),
      w: Number(r.w.toFixed(2)),
      h: Number(r.h.toFixed(2))
    })
  return candidate.placements.map((r, i) => ({
    label: titles[r.id],
    before: format(before[i]),
    after: format(r)
  }))
}

/** Different safe placements may be alternatives for the same layer. */
export function alternativeLayouts(first: Issue, second: Issue) {
  if (!first.layout || !second.layout || first.canvasId !== second.canvasId) return false
  const a = first.layout.candidate
  const b = second.layout.candidate
  if (a.id === b.id) return false
  return (
    a.placements.some(
      p =>
        b.references.includes(p.id) ||
        b.placements.some(
          q =>
            p.id === q.id ||
            (Math.min(p.x + p.w, q.x + q.w) - Math.max(p.x, q.x) > 0.00001 &&
              Math.min(p.y + p.h, q.y + q.h) - Math.max(p.y, q.y) > 0.00001)
        )
    ) || b.placements.some(q => a.references.includes(q.id))
  )
}

export function alternativeInspectionFixes(first: Issue, second: Issue) {
  if (alternativeLayouts(first, second)) return true
  const layout = first.layout || second.layout
  const alignment = first.layout ? second : first
  if (layout && alignment.peer?.position) {
    const targets = layout.candidate.placements.map(p => p.id)
    return (
      targets.includes(alignment.id) ||
      layout.candidate.references.includes(alignment.id) ||
      alignment.peer.referenceIds.some(id => targets.includes(id))
    )
  }
  const a = first.peer
  const b = second.peer
  if (a?.style && b?.style && a.scope === b.scope && first.id === second.id) {
    return inspectionWrites(a).some(left =>
      inspectionWrites(b).some(
        right => isEqual(left.path, right.path) && !isEqual(left.value, right.value)
      )
    )
  }
  const palette = (issue: Issue) => issue.peer?.property === 'view.customAttr.basicStyle.colors'
  return (
    (first.fix === 'palette' &&
      palette(second) &&
      (first.id === second.id || second.peer.referenceIds.includes(first.id))) ||
    (second.fix === 'palette' &&
      palette(first) &&
      (second.id === first.id || first.peer.referenceIds.includes(second.id)))
  )
}
