import request from '@/config/axios'
import { queryVisualizationJumpInfo } from '@/api/visualization/linkJump'
import type { VisualizationScope } from '@/api/aiVisualization'
import type { AuthoringPlan, AuthoringProof } from '@/api/visualization/authoringTypes'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { useAppStoreWithOut } from '@/store/modules/app'
import chartViewManager from '@/views/chart/components/js/panel'
import { cloneDeep, isEqual } from 'lodash-es'
import { useEmitt } from '@/hooks/web/useEmitt'
import { hasNativeLinkages, installNativeLinkages, type NativeTrackInfo } from './nativeLinkages'

export interface JumpPreview {
  contentId: string | null
  digest: string
  linkages?: { contentId: string; trackInfo: NativeTrackInfo }
  before: Record<string, string[]>
  after: Record<string, string[]>
  switches: Record<string, boolean>
  jumpInfo?: { baseJumpInfoMap: NativeJumpState }
}

interface StoredRule {
  sourceFieldId?: string
  sourceFieldName?: string
  checked?: boolean
  linkType?: string
  jumpType?: string
  windowSize?: string
}
export type NativeJumpState = Record<string, StoredRule>

export function chartSupportsJumps(chart: ChartObj) {
  return (
    !useAppStoreWithOut().getIsDataEaseBi &&
    chartViewManager.getChartView(chart.render, chart.type)?.properties.includes('jump-set')
  )
}

export function projectNativeJumps(chart: string, current: NativeJumpState = {}) {
  // Never project stored URLs, parameter values or public share identifiers to the model.
  return Object.entries(current)
    .filter(([key, rule]) => key.startsWith(chart + '#') && rule.sourceFieldName)
    .map(([, rule]) => ({
      source: rule.sourceFieldName,
      enabled: !!rule.checked,
      type: rule.linkType,
      open: rule.jumpType,
      size: rule.windowSize
    }))
}

export const hasNativeJumps = (plan?: AuthoringPlan) =>
  !!plan?.changes?.some(
    c =>
      c.op === 'set' &&
      c.scope === 'canvasViewInfo' &&
      ('/jumps' in c.values || '/jumpActive' in c.values)
  )

export const requiresInteractionPreview = (plan: AuthoringPlan, specialist?: string) =>
  hasNativeJumps(plan) ||
  (hasNativeLinkages(plan) &&
    (specialist === 'interactions' ||
      plan.changes?.some(change => change.op === 'set' && '/drillFields' in change.values)))

export async function nativeJumps(
  proof: AuthoringProof,
  scope: VisualizationScope,
  plan: AuthoringPlan,
  expectedContentId: string | null | undefined,
  preview?: JumpPreview
): Promise<JumpPreview> {
  const { resourceId, action, canvasType } = scope
  const data = {
    application: {
      contextVersion: proof.contextVersion,
      draftVersion: proof.draftVersion,
      action,
      canvasType,
      resourceId,
      plan
    },
    expectedContentId: expectedContentId ?? null,
    commit: !!preview,
    previewDigest: preview?.digest
  }
  const { data: result } = await request.post({
    url:
      '/ai/conversations/' +
      proof.sessionId +
      '/executions/' +
      proof.executionId +
      '/visualization-jumps',
    data,
    handleErrorLocally: true
  })
  return result
}

export async function applyJumpPreview(
  proof: AuthoringProof,
  scope: VisualizationScope,
  plan: AuthoringPlan,
  expected: string | null | undefined,
  preview: JumpPreview,
  views: Record<string, ChartObj>
) {
  const store = dvMainStoreWithOut()
  const canvas = store.dvInfo
  const current = () => store.dvInfo === canvas && String(canvas.id) === scope.resourceId
  const result = await nativeJumps(proof, scope, plan, expected, preview)
  if (!current() || (canvas.contentId ?? null) !== (expected ?? null)) return false
  canvas.contentId = result.contentId
  for (const [id, active] of Object.entries(result.switches)) {
    if (store.canvasViewInfo[id]) store.canvasViewInfo[id].jumpActive = active
  }
  if (result.linkages) installNativeLinkages(plan, result.linkages.trackInfo)
  if (hasNativeJumps(plan)) {
    const data = result.jumpInfo ?? (await queryVisualizationJumpInfo(canvas.id)).data
    if (!current() || canvas.contentId !== result.contentId) return false
    store.setNowPanelJumpInfo(data)
  }
  for (const change of plan.changes || []) {
    if (!change.id || change.op !== 'set' || !('/drillFields' in change.values)) continue
    const chart = store.canvasViewInfo[change.id]
    if (!chart || !views[change.id]) continue
    chart.drillFields = cloneDeep(views[change.id].drillFields)
    useEmitt().emitter.emit('calcData-' + change.id, chart)
  }
  return true
}

export function jumpDifferences(preview: JumpPreview, charts: Record<string, ChartObj>) {
  const result: { id: string; path: string; from: unknown; to: unknown }[] = []
  for (const [id, to] of Object.entries(preview.after)) {
    const from = preview.before[id]
    if (!isEqual(from, to)) result.push({ id, path: '/jumps', from, to })
  }
  for (const [id, to] of Object.entries(preview.switches)) {
    const from = charts[id]?.jumpActive === true
    if (from !== to) result.push({ id, path: '/jumpActive', from, to })
  }
  return result
}
