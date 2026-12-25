// Native linkages are normally written from their own dialog. A change involving a new
// chart cannot be persisted until the chart exists. Track only the pairs changed in the
// draft; never replace the full linkage table from a client's partial projection.
type TrackInfo = Record<string, string[]>
interface CanvasLinkageEdit {
  sourceId: string
  targetId: string
  active: boolean
  fields: { sourceField: string; targetField: string }[]
}
export type CanvasLinkageBaseline = Record<string, CanvasLinkageEdit>

function grouped(track: TrackInfo): CanvasLinkageBaseline {
  const pairs: CanvasLinkageBaseline = {}
  for (const [from, targets] of Object.entries(track)) {
    const [sourceId, sourceField] = from.split('#')
    for (const to of targets) {
      const [targetId, targetField] = to.split('#')
      const key = sourceId + '#' + targetId
      const pair = (pairs[key] ??= { sourceId, targetId, active: true, fields: [] })
      pair.fields.push({ sourceField, targetField })
    }
  }
  return pairs
}

function same(a: CanvasLinkageEdit, b: CanvasLinkageEdit) {
  return (
    a.fields.length === b.fields.length &&
    a.fields.every(field =>
      b.fields.some(
        next => next.sourceField === field.sourceField && next.targetField === field.targetField
      )
    )
  )
}

function inactive({ sourceId, targetId }: CanvasLinkageEdit): CanvasLinkageEdit {
  return { sourceId, targetId, active: false, fields: [] }
}

export function stageCanvasLinkages(
  baseline: CanvasLinkageBaseline,
  before: TrackInfo,
  after: TrackInfo
) {
  const from = grouped(before)
  const to = grouped(after)
  for (const key of new Set([...Object.keys(from), ...Object.keys(to)])) {
    if (baseline[key] || (from[key] && to[key] && same(from[key], to[key]))) continue
    baseline[key] = from[key] ?? inactive(to[key])
  }
}

export function pendingCanvasLinkages(
  baseline: CanvasLinkageBaseline,
  track: TrackInfo,
  views: Record<string, unknown>,
  invalidated: Record<string, number>
) {
  if (!Object.keys(baseline).length) return []
  const current = grouped(track)
  const edits: CanvasLinkageEdit[] = []
  for (const [key, saved] of Object.entries(baseline)) {
    if (![saved.sourceId, saved.targetId].every(id => views[id] && !invalidated[id])) continue
    const next = current[key] ?? inactive(saved)
    if (!same(saved, next)) edits.push(next)
  }
  return edits
}

// Keep the baseline outside undo history. An undo followed by Save must also restore the
// previous mappings. A draft restored in a new browser session supplies its own baseline.
export function confirmCanvasLinkages(baseline: CanvasLinkageBaseline, saved: CanvasLinkageEdit[]) {
  for (const edit of saved) baseline[edit.sourceId + '#' + edit.targetId] = edit
}
