import request from '@/config/axios'
import { uuid } from 'vue-uuid'
import { isRequestError } from '@/config/axios/error'
import { useI18n } from '@/hooks/web/useI18n'
import { admissionReasonKey, rejectedAdmission } from '@/api/aiService'
import type { AiAnswerMetering } from '@/api/aiConversation'
import type {
  AuthoringAction,
  ArtPreference,
  CreativeContext,
  Ornament,
  ArtRegion,
  Illustration,
  AuthoringCheckFinding,
  AuthoringCheckLayout,
  AuthoringRoute,
  AuthoringRouteContext,
  AuthoringCanvasType,
  AuthoringDataset,
  AuthoringFilterField,
  AuthoringDimension,
  AuthoringMetric,
  AuthoringFilterCondition,
  AuthoringPlan,
  AuthoringProof,
  DashboardGrid,
  NativeEditContext,
  NativeInsertionEntry,
  NativeSourceAxisField,
  NativeContextRead
} from '@/api/visualization/authoringTypes'

export interface VisualizationScope {
  action: AuthoringAction | 'route' | 'arrange' | 'illustrate' | 'guide'
  canvasType: AuthoringCanvasType
  resourceId: string
}

export interface VisualizationDialogueTurn {
  illustrationChoice?: number
  illustrationBackdrop?: boolean
  proof: AuthoringProof
  state: 'pending' | 'applied' | 'previous'
  targetIds?: string[]
  currentSnapshot?: boolean
}

export interface VisualizationOpen {
  creative?: CreativeContext
  illustration?: {
    regenerate: boolean
    placement?: Illustration['placement']
    preference?: ArtPreference
    referenceColors?: string[]
    canvasColors?: string[]
    region?: ArtRegion
    scene?: string
  }
  creationFrame?: { widthPx: number; heightPx: number; gridColumns?: number }
  checkLayout?: AuthoringCheckLayout
  checkFindings?: AuthoringCheckFinding[]
  routeContext?: AuthoringRouteContext
  route?: AuthoringRoute
  action: AuthoringAction | 'route' | 'arrange' | 'illustrate' | 'guide'
  canvasType: AuthoringCanvasType
  purpose?: string
  datasetIds?: string[]
  targetId?: string
  draftRevision?: string
  layout?: string
  presetOnly?: boolean
  theme?: string
  dashboardGrid?: DashboardGrid
  addableComponents?: NativeInsertionEntry[]
  nativeEdit?: NativeEditContext
  nativeReads?: NativeContextRead[]
  dialogue?: VisualizationDialogueTurn[]
  chartChoice?: {
    proof: AuthoringProof
    datasetId: string
    type: string
    dimensions: AuthoringDimension[]
    metrics: AuthoringMetric[]
  }
  filterChoice?: {
    proof: AuthoringProof
    fields: AuthoringFilterField[]
    componentId?: string
    conditions?: AuthoringFilterCondition[]
  }
  components?: {
    id: string
    title?: string
    type?: string
    datasetId?: string
    locked?: boolean
    fieldIds?: string[]
    queryFields?: AuthoringFilterField[]
    axes?: Record<string, NativeSourceAxisField[]>
    hasFixedFilters?: boolean
    titleEditable?: boolean
    filterTarget?: boolean
    deletable?: boolean
    removalIds?: string[]
    top?: number
    fontSize?: number
  }[]
  plan?: AuthoringPlan
}

export type DatasetEntry = Pick<AuthoringDataset, 'id' | 'name'>
interface DatasetPage {
  items: DatasetEntry[]
  nextAfterId?: string | null
}

export async function getVisualizationDirectory(
  context: VisualizationScope,
  afterId: string
): Promise<DatasetPage> {
  const { action, canvasType, resourceId } = context
  const response = await request.get({
    url: '/ai/conversations/visualization-directory',
    params: { action, canvasType, resourceId, afterId },
    handleErrorLocally: true
  })
  return response.data
}

export async function getVisualizationFields(
  context: VisualizationScope,
  ids: Iterable<string>
): Promise<AuthoringDataset[]> {
  const { action, canvasType, resourceId } = context
  const requested = [...new Set(ids)]
  const datasets: AuthoringDataset[] = []
  // Keep the original per-request field budget, including for very large drafts.
  for (let start = 0; start < requested.length; start += 32) {
    const datasetIds = requested.slice(start, start + 32)
    const response = await request.post({
      url: '/ai/conversations/visualization-dataset-fields',
      data: { action, canvasType, resourceId, datasetIds },
      handleErrorLocally: true
    })
    datasets.push(...response.data)
  }
  return datasets
}

export async function getAuthoringTemplate(
  target: Pick<VisualizationScope, 'canvasType' | 'resourceId'>,
  template: { id: string; source: 'market' | 'manage' },
  signal: AbortSignal
): Promise<import('./visualization/authoringTypes').AuthoringTemplate> {
  const { canvasType, resourceId } = target
  const { id, source } = template
  const response = await request.post({
    url: '/ai/conversations/visualization-template',
    data: { canvasType, resourceId, source, id },
    signal,
    handleErrorLocally: true
  })
  return response.data
}

export async function getTemplatePreview(
  target: Pick<VisualizationScope, 'canvasType' | 'resourceId'>,
  id: string,
  signal: AbortSignal
): Promise<string> {
  const { canvasType, resourceId } = target
  const response = await request.post({
    url: '/ai/conversations/visualization-reference',
    data: { canvasType, resourceId, source: 'market', id },
    signal,
    handleErrorLocally: true
  })
  return response.data.preview
}

export async function renderOrnaments(
  target: Pick<VisualizationScope, 'canvasType' | 'resourceId'>,
  ornaments: Ornament[],
  signal: AbortSignal
): Promise<string[]> {
  const { canvasType, resourceId } = target
  const response = await request.post({
    url: '/ai/conversations/visualization-ornaments',
    data: { canvasType, resourceId, ornaments },
    signal,
    handleErrorLocally: true
  })
  return response.data
}

export interface ReviewPixels {
  width: number
  height: number
  pixels: string
  detail?: { width: number; height: number; pixels: string }
}

export interface ReviewAccess {
  // Only an explicit grant from the effective organization allows visible canvas data.
  original?: boolean
  status: 'DISABLED' | 'UNCONFIRMED' | 'PROBING' | 'VERIFIED' | 'READY'
  ticket?: string
  previewId?: string
  executionId?: string
  metering?: AiAnswerMetering
}

export async function requestVisualizationReview(
  proof: AuthoringProof,
  signal: AbortSignal,
  thumbnail?: ReviewPixels & { ticket: string; original?: boolean; reference?: boolean }
): Promise<ReviewAccess> {
  const { sessionId, executionId, contextVersion, draftVersion } = proof
  const response = await request.post({
    url: `/ai/conversations/${sessionId}/executions/${executionId}/visualization-review`,
    data: { contextVersion, draftVersion, thumbnail },
    // Allow the server to finish the probe and deliver the result. Older
    // servers without execution timing use the regular request timeout.
    timeout: !thumbnail && proof.reviewTimeoutMs ? proof.reviewTimeoutMs + 2000 : undefined,
    signal,
    handleErrorLocally: true
  })
  return response.data
}

export async function checkVisualizationApplication(
  proof: AuthoringProof,
  scope: VisualizationScope,
  plan: AuthoringPlan,
  signal?: AbortSignal
): Promise<AuthoringPlan> {
  const { sessionId, executionId, contextVersion, draftVersion } = proof
  const { action, canvasType, resourceId } = scope
  const response = await request.post({
    url: `/ai/conversations/${sessionId}/executions/${executionId}/visualization-application`,
    data: { contextVersion, draftVersion, action, canvasType, resourceId, plan },
    signal,
    handleErrorLocally: true
  })
  return response.data
}

export interface VisualizationRead {
  canvasType: AuthoringCanvasType
  resourceId: string
  charts: { viewId: string; chartExtRequest?: Chart['chartExtRequest'] }[]
}

export function visualizationExecutionError(
  reason: string,
  executionId: string,
  failureCode?: string
): Error {
  const { t } = useI18n('ai_conversation')
  return Object.assign(new Error(`${reason}\n${t('diagnostic_execution', { id: executionId })}`), {
    failureCode
  })
}

// Refused submissions have a diagnostic receipt but no execution to look up.
export function visualizationAdmissionError(error: unknown) {
  const receipt = rejectedAdmission(error)
  if (!receipt || !isRequestError(error)) return error
  const { t } = useI18n('ai_conversation')
  const key = 'messageKey' in error ? error.messageKey : undefined
  const label = admissionReasonKey(key?.replace(/^i18n_ai_/, ''))
  const reason = label ? t(label) : error.message
  return new Error(
    receipt.diagnosticId
      ? `${reason}\n${t('diagnostic_request', { id: receipt.diagnosticId })}`
      : reason
  )
}

export async function interpretVisualization(
  input: VisualizationRead,
  text: string,
  signal: AbortSignal
): Promise<string> {
  const {
    openConversation,
    closeConversation,
    startConversationExecution,
    stopConversationExecution
  } = await import('@/api/aiConversation')
  const { followConversation, temporaryReadConflict } = await import('@/api/aiConversationDelivery')
  const { t } = useI18n('ai_authoring')
  const { resourceId, ...interpretation } = input
  signal.throwIfAborted()
  const session = await openConversation({
    scene: 'visualization-read',
    resourceId,
    editorId: uuid.v4(),
    sql: '',
    interpretation
  }).catch(error => {
    throw visualizationAdmissionError(error)
  })
  let executionId: string | undefined
  try {
    signal.throwIfAborted()
    const run = await startConversationExecution(
      session.sessionId,
      session.contextVersion,
      text,
      uuid.v4()
    )
    executionId = run.executionId
    signal.throwIfAborted()
    let cursor = 0
    let answer: string | undefined
    const ended = await followConversation({
      session,
      executionId,
      signal,
      canSubscribe: () => !signal.aborted,
      cursor: () => cursor,
      readFirst: true,
      phaseDeadline: run.deadline,
      recovering: () => undefined,
      terminalReadError: e =>
        isRequestError(e) &&
        !temporaryReadConflict(e) &&
        [401, 403, 404, 409, 410].includes(e.response?.status ?? 0),
      update: page => {
        if (
          page.sessionId !== session.sessionId ||
          page.executionId !== executionId ||
          page.contextVersion !== session.contextVersion
        )
          return
        cursor = page.cursor
        if (page.status === 'COMPLETED' && page.result?.type === 'EXPLANATION')
          answer = page.result.text
      }
    })
    signal.throwIfAborted()
    if (!ended || !answer) throw visualizationExecutionError(t('failed'), run.executionId)
    return answer
  } catch (error) {
    throw visualizationAdmissionError(error)
  } finally {
    if (executionId && signal.aborted)
      await stopConversationExecution(session.sessionId, executionId).catch(() => undefined)
    await closeConversation(session.sessionId).catch(() => undefined)
  }
}
