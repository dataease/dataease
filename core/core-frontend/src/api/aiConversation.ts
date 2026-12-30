import { original, renewed, snapshot } from '@/config/axios/session'
import { settleFailure } from '@/config/axios/refreshCoordinator'
import { isRequestError } from '@/config/axios/error'
import request from '@/config/axios'
import type { VisualizationOpen, VisualizationRead } from '@/api/aiVisualization'
import type { AuthoringAnalysis, AuthoringPlan } from '@/api/visualization/authoringTypes'
import type { SqlOutputEvidence } from '@/api/dataset'

export interface AiSqlPreview {
  resourceId: string
  isCross: boolean
  outcome: 'SUCCESS' | 'FAILED'
  revision: number
  runId: string
  evidence?: string
}
export interface AiCalcFieldDraft {
  currentExpression?: string
  preserveType?: boolean
  fieldId: string
  sqlOutputEvidence?: Record<string, SqlOutputEvidence>
  dataset: {
    id: string | null
    pid: string
    isCross: boolean
    allFields: { id?: string; params?: unknown; deType?: number }[]
    union: unknown[]
  }
}
export interface AiCalcFieldSuggestion {
  boundExpression?: string | null
  expression: string
  name: string
  groupType: 'd' | 'q'
  deType: number
  validation:
    | 'DETAIL_PASS'
    | 'NO_PREVIEW_ROWS'
    | 'AGGREGATE_PLACEHOLDER'
    | 'INVALID'
    | 'PREVIEW_FAILED'
  function?: string | null
  reason?:
    | 'unsupported_formula_function'
    | 'invalid_formula'
    | 'formula_execution_failed'
    | 'dataset_preview_failed'
    | 'preview_authentication_failed'
    | 'preview_permission_denied'
    | 'preview_connection_failed'
    | 'preview_timeout'
    | 'preview_unavailable'
    | 'no_preview_rows'
    | ''
}
export interface AiConversationSession {
  sessionId: string
  contextVersion: string
  scene: string
  resourceId: string
  resourceName: string
  editorId: string
  expiresAt: number // 0 for editor sessions retained by a WebSocket binding.
  resourceVersion: string
  draftVersion: string
  isCross?: boolean
}
export interface AiSuggestionReference {
  sessionId: string
  executionId: string
  candidateId?: string
}
const data = <T>(promise: Promise<{ data: T }>) => promise.then(result => result.data)
export type AiAvailabilityReason = 'disabled' | 'organization_disabled'
export const getAiAvailability = (signal?: AbortSignal) =>
  data<{ available: boolean; revision?: string | null; reason?: AiAvailabilityReason | null }>(
    request.get({ url: '/ai/availability', signal, handleErrorLocally: true })
  )
export const openConversation = (
  value: {
    scene: 'dataset-sql' | 'dataset-calc-field' | 'visualization-design' | 'visualization-read'
    interpretation?: Omit<VisualizationRead, 'resourceId'>
    visualization?: VisualizationOpen
    datasetId?: string
    datasetDraftId?: string
    calcField?: AiCalcFieldDraft
    resourceId: string
    editorId: string
    sql: string
    isCross?: boolean
    sqlVariableDetails?: string
    systemVariableNames?: string[]
    systemVariableIds?: Record<string, string>
    preview?: AiSqlPreview & {
      currentRevision: number
      currentResourceId?: string
      currentIsCross?: boolean
    }
    openKey?: string
    lookupOnly?: boolean
    previousSessionId?: string
    previousExecutionId?: string
    suggestionReference?: AiSuggestionReference
  },
  signal?: AbortSignal
) =>
  data<AiConversationSession>(
    request.post({
      url: '/ai/conversations',
      data: value,
      signal,
      handleErrorLocally: true
    })
  )
export const cancelConversationOpening = (openKey: string) =>
  request.delete({
    url: `/ai/conversations/openings/${encodeURIComponent(openKey)}`,
    handleErrorLocally: true
  })
export const closeConversation = (id: string, userInitiated = false, keepalive = false) =>
  request.delete({
    url: `/ai/conversations/${id}`,
    params: userInitiated ? { userInitiated } : undefined,
    keepalive,
    handleErrorLocally: true
  })

interface AiConversationTiming {
  acceptedAt?: number | null
  queueDeadline?: number | null
  startedAt?: number | null
  deadline?: number | null
  question?: string | null
}
export interface AiConversationExecution extends AiConversationTiming {
  sessionId: string
  executionId: string
  contextVersion: string
  status: 'QUEUED' | 'RUNNING' | 'COMPLETED' | 'CANCELLED' | 'FAILED'
  deadline: number
  taskId?: string
  attemptId?: string
  attemptNumber?: number
  sourceAttemptId?: string
  retryEligible?: boolean
  recovery?: AiRecoveryProgress
}
export interface AiRecoveryProgress {
  stepId: string | null
  stepKind: string | null
  technicalRetries: number
  corrections: number
  reason: string | null
}
export interface AiConversationTool {
  stepNumber?: number
  fieldCount?: number
  callId: string
  name: string
  status: 'STARTED' | 'RUNNING' | 'SUCCEEDED' | 'FAILED' | 'CANCELLED'
  parameters: Record<string, string>
  result?: string
  resultSequence?: number
  outcome?: string
}
export interface AiSqlTableEvidence {
  table: string
  relations?: {
    name: string
    leftTable: string
    rightTable: string
    cardinality: string
    joinType: string
    actual?: { leftTable: string; joinType: string; rightTable: string }
    conditions: { leftField: string; rightField: string }[]
  }[]
  inspected: boolean
  description?: string | null
  grain?: string | null
  fields: {
    name: string
    type: string
    comment?: string | null
    businessName?: string | null
    description?: string | null
    values: { value: string; meaning: string }[]
  }[]
}
export interface AiAssistanceResult {
  candidateId?: string
  evidence?: AiSqlTableEvidence[] | null
  sqlValidation?: 'PREVIEW_PASS' | 'NO_PREVIEW_ROWS' | null
  sqlValidationReason?: 'parameters_skipped' | null
  calcField?: AiCalcFieldSuggestion
  visualization?: AuthoringPlan
  analysis?: AuthoringAnalysis
  type: 'EXPLANATION' | 'SQL_SUGGESTION' | 'CALC_FIELD_SUGGESTION' | 'VISUALIZATION_PLAN'
  text: string
  sql: string | null
  resourceId: string
  resourceName: string
  resourceVersion: string
  editorId: string
  draftVersion: string
}
export interface AiAnswerMetering {
  elapsedMillis: number
  inputTokens: number | null
  outputTokens: number | null
  usageStatus: 'COMPLETE' | 'PARTIAL' | 'MISSING'
  exchanges?: {
    stage: string
    elapsedMillis: number
    firstResponseMillis: number | null
    firstContentMillis: number | null
    inputTokens: number | null
    outputTokens: number | null
    reasoningTokens: number | null
  }[]
}
export interface AiConversationEvents extends AiConversationTiming {
  diagnosticId?: string
  metering?: AiAnswerMetering | null
  sessionId: string
  executionId: string
  contextVersion: string
  status: AiConversationExecution['status']
  cursor: number
  result?: AiAssistanceResult
  suggestions?: AiAssistanceResult[]
  taskId?: string
  attemptId?: string
  attemptNumber?: number
  sourceAttemptId?: string
  retryEligible?: boolean
  recovery?: AiRecoveryProgress
  events: {
    sequence: number
    type: string
    text?: string
    error?: string
    modelRequests?: number
    maxModelRequests?: number
    tool?: AiConversationTool
  }[]
}
export interface AiGenerationBasis {
  kind: 'DRAFT' | 'SUGGESTION' | 'MANUAL_PREVIEW' | 'NONE'
  number?: number
  candidateNumber?: number
  matchesDraft: boolean
}
export const startConversationExecution = (
  id: string,
  contextVersion: string,
  text: string,
  submissionKey?: string,
  generationBasis?: AiGenerationBasis,
  subscription?: string,
  signal?: AbortSignal,
  choice?: { answerNumber: number; optionNumber: number; text: string }
) =>
  data<AiConversationExecution>(
    request.post({
      url: `/ai/conversations/${id}/executions`,
      data: { contextVersion, text, submissionKey, generationBasis, subscription, choice },
      signal,
      handleErrorLocally: true
    })
  )

// Only recovery reads can be repeated. Subscription challenges belong to one socket.
async function recoveryRead<T>(signal: AbortSignal, read: () => Promise<T>) {
  try {
    return await read()
  } catch (error) {
    if (signal.aborted) throw error
    const retry = await obsoleteAuthentication(error, signal)
    signal.throwIfAborted()
    if (!retry) throw error
    return read()
  }
}
export async function obsoleteAuthentication(error: unknown, signal: AbortSignal) {
  if (!isRequestError(error) || signal.aborted) return false
  const source = original(error.config)
  const reason =
    error.response?.headers?.['x-de-error-reason'] || ('category' in error && error.category)
  const legacy =
    error.response?.status === 200 && 'code' in error && error.code === 80001 && !reason
  if (
    !source?.token ||
    (!legacy &&
      (error.response?.status !== 401 ||
        !(reason === 'UNAUTHENTICATED' || error.response.headers?.['de-gateway-flag'])))
  )
    return false
  if ('messageKey' in error && error.messageKey === 'i18n_ai_scope_changed') return false
  try {
    await settleFailure(source, undefined, signal)
    return !signal.aborted && renewed(source, snapshot())
  } catch {
    // Preserve the original authentication failure when coordination storage is unavailable.
    return false
  }
}
export const getConversationEvents = (
  id: string,
  execution: string,
  after: number,
  signal: AbortSignal
) =>
  recoveryRead(signal, () =>
    data<AiConversationEvents>(
      request.get({
        url: `/ai/conversations/${id}/executions/${execution}/events`,
        params: { after },
        signal,
        handleErrorLocally: true
      })
    )
  )

export const getConversationToolDetail = (
  id: string,
  execution: string,
  sequence: number,
  signal: AbortSignal
) =>
  data<AiConversationTool>(
    request.get({
      url: `/ai/conversations/${id}/executions/${execution}/tools/${sequence}`,
      signal,
      handleErrorLocally: true
    })
  )
export const checkEditorSession = (session: AiConversationSession, signal: AbortSignal) =>
  recoveryRead(signal, () =>
    request.get({
      url: `/ai/conversations/${session.sessionId}/status`,
      params: { editorId: session.editorId },
      signal,
      handleErrorLocally: true
    })
  )

export const bindEditorSubscription = (
  session: AiConversationSession,
  subscription: string,
  signal: AbortSignal
) =>
  request.post({
    url: `/ai/conversations/${session.sessionId}/subscriptions`,
    data: { subscription, editorId: session.editorId },
    signal,
    handleErrorLocally: true
  })

export const bindConversationSubscription = (
  session: AiConversationSession,
  execution: string,
  subscription: string,
  after: number,
  signal: AbortSignal
) =>
  request.post({
    url: `/ai/conversations/${session.sessionId}/executions/${execution}/subscriptions`,
    data: { subscription, editorId: session.editorId, after },
    signal,
    handleErrorLocally: true
  })

export const stopConversationExecution = (id: string, execution: string) =>
  data<AiConversationEvents>(
    request.post({
      url: `/ai/conversations/${id}/executions/${execution}/stop`,
      handleErrorLocally: true
    })
  )
export const checkSqlApplication = (
  id: string,
  execution: string,
  contextVersion: string,
  draftVersion: string,
  targetResourceId?: string,
  candidateId?: string,
  targetIsCross?: boolean
) =>
  data<AiAssistanceResult>(
    request.post({
      url: `/ai/conversations/${id}/executions/${execution}/check-application`,
      data: { contextVersion, draftVersion, targetResourceId, candidateId, targetIsCross },
      handleErrorLocally: true
    })
  )

export const retryConversationExecution = (
  id: string,
  execution: string,
  expectedAttemptId: string,
  retryKey: string,
  subscription?: string,
  signal?: AbortSignal
) =>
  data<AiConversationExecution>(
    request.post({
      url: `/ai/conversations/${id}/executions/${execution}/retry`,
      data: { expectedAttemptId, retryKey, subscription },
      signal,
      handleErrorLocally: true
    })
  )
