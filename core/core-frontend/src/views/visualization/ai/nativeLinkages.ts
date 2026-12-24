import request from '@/config/axios'
import type { VisualizationScope } from '@/api/aiVisualization'
import type { AuthoringPlan, AuthoringProof } from '@/api/visualization/authoringTypes'
import { useEmitt } from '@/hooks/web/useEmitt'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { useI18n } from '@/hooks/web/useI18n'

export type NativeTrackInfo = Record<string, string[]>
interface LinkageTarget {
  targetId: string
  active: boolean
  fields: { sourceField: string; targetField: string }[]
}
export const hasNativeLinkages = (plan?: AuthoringPlan) =>
  !!plan?.changes?.some(
    c =>
      c.scope === 'canvasViewInfo' &&
      c.op === 'set' &&
      ('/linkages' in c.values || '/linkageActive' in c.values)
  )

export function projectNativeLinkages(trackInfo: NativeTrackInfo, source: string) {
  const grouped = new Map<string, LinkageTarget>()
  for (const [key, targets] of Object.entries(trackInfo)) {
    const [chart, sourceField] = key.split('#')
    if (chart !== source) continue
    for (const binding of targets) {
      const [targetId, targetField] = binding.split('#')
      const target = grouped.get(targetId) || { targetId, active: true, fields: [] }
      target.fields.push({ sourceField, targetField })
      grouped.set(targetId, target)
    }
  }
  return [...grouped.values()]
}

export function applyNativeLinkagePreview(
  trackInfo: NativeTrackInfo,
  source: string,
  edits: unknown,
  invalid: () => never
) {
  if (!Array.isArray(edits)) return invalid()
  for (const row of edits) {
    if (
      !row ||
      typeof row.targetId !== 'string' ||
      row.targetId === source ||
      typeof row.active !== 'boolean' ||
      !Array.isArray(row.fields)
    )
      return invalid()
    for (const [key, targets] of Object.entries(trackInfo))
      if (key.split('#')[0] === source) {
        const keep = targets.filter(t => t.split('#')[0] !== row.targetId)
        if (keep.length) trackInfo[key] = keep
        else delete trackInfo[key]
      }
    if (!row.active) continue
    for (const field of row.fields) {
      if (typeof field?.sourceField !== 'string' || typeof field?.targetField !== 'string')
        return invalid()
      const key = source + '#' + field.sourceField
      const target = row.targetId + '#' + field.targetField
      const targets = trackInfo[key] || (trackInfo[key] = [])
      if (!targets.includes(target)) targets.push(target)
    }
  }
}

// Confirmation is the native draft-write boundary. A preview or ordinary canvas undo never writes
// the relationship table. Update this editor instance only after the server commits the new revision.
export async function saveNativeLinkages(
  proof: AuthoringProof,
  scope: VisualizationScope,
  plan: AuthoringPlan,
  expectedContentId?: string | null
) {
  const store = dvMainStoreWithOut()
  const canvas = store.dvInfo
  const { resourceId, action, canvasType } = scope
  const current = () =>
    store.dvInfo === canvas &&
    String(canvas.id) === resourceId &&
    (canvas.contentId ?? null) === (expectedContentId ?? null)
  if (!current()) throw Error(useI18n('ai_authoring').t('outdated'))
  const response = await request.post({
    url:
      '/ai/conversations/' +
      proof.sessionId +
      '/executions/' +
      proof.executionId +
      '/visualization-linkage-application',
    data: {
      application: {
        contextVersion: proof.contextVersion,
        draftVersion: proof.draftVersion,
        action,
        canvasType,
        resourceId,
        plan
      },
      expectedContentId: expectedContentId ?? null
    },
    handleErrorLocally: true
  })
  if (!current()) return false
  canvas.contentId = response.data.contentId
  installNativeLinkages(plan, response.data.trackInfo)
  return true
}

export function installNativeLinkages(plan: AuthoringPlan, trackInfo: NativeTrackInfo) {
  const store = dvMainStoreWithOut()
  const emitter = useEmitt().emitter
  const explicitSwitches = new Map<string, boolean>()
  for (const change of plan.changes || []) {
    if (
      !change.id ||
      change.op !== 'set' ||
      !('/linkageActive' in change.values || '/linkages' in change.values)
    )
      continue
    store.clearViewLinkage(change.id)
    emitter.emit('clearPanelLinkage', { viewId: change.id })
    const view = store.canvasViewInfo[change.id]
    const targets = change.values['/linkages']
    if (view && '/linkageActive' in change.values)
      explicitSwitches.set(change.id, change.values['/linkageActive'] === true)
    else if (view && Array.isArray(targets) && targets.some(target => target.active))
      view.linkageActive = true
  }
  explicitSwitches.forEach((active, id) => {
    store.canvasViewInfo[id].linkageActive = active
  })
  store.setNowPanelTrackInfo(trackInfo)
}
