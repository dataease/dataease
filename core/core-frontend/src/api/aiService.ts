import request from '@/config/axios'
import { isRequestError } from '@/config/axios/error'

// Only the admission receipt can attest that the original request was refused.
// A transport request ID, even alongside legacy response headers, is not audit evidence.
export function rejectedAdmission(error: unknown) {
  if (!isRequestError(error)) return
  const body = error.response?.data
  if (
    !body ||
    typeof body !== 'object' ||
    !('messageKey' in body) ||
    typeof body.messageKey !== 'string' ||
    !body.messageKey.startsWith('i18n_ai_') ||
    !('data' in body)
  )
    return
  const data = body.data
  if (!data || typeof data !== 'object' || !('admission' in data) || data.admission !== 'REJECTED')
    return
  const id = 'diagnosticId' in data ? data.diagnosticId : undefined
  return { diagnosticId: typeof id === 'string' && /^[0-9a-f]{32}$/.test(id) ? id : undefined }
}

export interface AiTaskScheduling {
  maxRunning: number
  maxQueued: number
  maxQueuedPerUser: number
  maxWaitSeconds: number
}
export interface AiRecoverySettings {
  stepRetries: number
  attemptRetries: number
  initialDelayMillis: number
}
export interface AiRetentionSettings {
  auditDays: number
  deliveryDays: number
}
export interface AiCallLimits {
  retention: AiRetentionSettings
  taskScheduling: AiTaskScheduling
  recovery: AiRecoverySettings
  modelIdleTimeoutSeconds: number
  interactiveTimeoutSeconds: number
  backgroundTimeoutSeconds: number
  interactiveMaxRunning: number
  interactiveMaxWaitSeconds: number
  maxModelRequests: number
  maxInputChars: number
  maxOutputTokens: number
  maxInputCharsText: string
  maxOutputTokensText: string
}
export interface AiReviewSettings {
  allowReviewImages?: boolean
  allowOriginalReviewImages?: boolean
}
export interface AiSettings extends AiCallLimits, AiReviewSettings {
  defaults: AiCallLimits
  enabled: boolean
  defaultModelId: string | null
  allowSamples: boolean
  allowOnlineMaterials?: boolean
  revision: number
  rowVersion: number
  persistedRevision: number
  appliedRevision: number
  runtimeState: string
  organizationPolicyAvailable: boolean
}
export interface AiModel {
  id: string
  name: string
  provider: string
  baseUrl: string
  modelIdentifier: string
  keyConfigured: boolean
  enabled: boolean
  validated: boolean
  configRevision: number
  rowVersion: number
  processingLocation: string
  processingNote: string | null
  outputTokenParameter: 'MAX_TOKENS' | 'MAX_COMPLETION_TOKENS'
  lastTestStatus: string
  lastTestTime: number | null
  lastTestErrorCode: string | null
  organizationReferences: number
  historicalOrganizationReferences: number
  organizationNames: string[]
  systemDefault: boolean
}
export interface AiCandidate {
  id: string
  expectedVersion?: number
  expectedConfigRevision?: number
  draftHandle?: string
  name: string
  provider: string
  baseUrl: string
  apiKey: string
  modelIdentifier: string
  processingLocation: string
  processingNote: string
  testProof?: string
}
export interface AiOrg extends AiReviewSettings {
  id: string
  name: string
  parentName: string
  mode: 'INHERIT' | 'SPECIFIED' | 'DISABLED'
  modelId: string | null
  rowVersion: number | null
  effectiveModel: string | null
  unavailableReason: string | null
}
export interface AiImpact {
  token: string
  systemDefault: boolean
  organizationCount: number
  organizations: string[]
}
const data = <T>(promise: Promise<{ data: T }>) => promise.then(result => result.data)
export const getAiSettings = () => data<AiSettings>(request.get({ url: '/ai/settings' }))
export const saveAiSettings = (value: AiSettings, impactToken?: string, limits?: AiCallLimits) =>
  data<AiSettings>(
    request.post({
      url: '/ai/settings',
      // Older servers require the original full payload for adjacent settings.
      data: {
        ...(value.defaults ? limits : value),
        enabled: value.enabled,
        defaultModelId: value.defaultModelId,
        allowSamples: value.allowSamples,
        allowReviewImages: value.allowReviewImages,
        allowOriginalReviewImages: value.allowOriginalReviewImages,
        allowOnlineMaterials: value.allowOnlineMaterials,
        expectedVersion: value.rowVersion,
        impactToken
      }
    })
  )
export const getAiModels = (search = '', page = 1, size = 10) =>
  data<{ items: AiModel[]; total: number }>(
    request.get({ url: '/ai/models', params: { search, page, size } })
  )
export const getAiModel = (id: string) => data<AiModel>(request.get({ url: `/ai/models/${id}` }))
export const isAiDraftExpired = (error: unknown) =>
  (error as { messageKey?: string } | null)?.messageKey === 'i18n_ai_draft_expired'
export const createAiDraft = () =>
  data<{ id: string; draftHandle: string }>(request.post({ url: '/ai/models/drafts' }))
// Leave time to receive the server's result after its fixed 60-second probe deadline.
const probeTimeout = 90_000
export const discoverAiModels = (candidate: AiCandidate, signal: AbortSignal) =>
  data<string[]>(
    request.post({
      url: '/ai/models/discover',
      data: candidate,
      timeout: probeTimeout,
      signal,
      handleErrorLocally: candidate.draftHandle ? isAiDraftExpired : undefined
    })
  )
export const testAiCandidate = (candidate: AiCandidate, signal: AbortSignal) =>
  data<{ basic: boolean; structured: boolean; errorCode: string | null; testProof: string | null }>(
    request.post({
      url: '/ai/models/test',
      data: candidate,
      timeout: probeTimeout,
      signal,
      handleErrorLocally: candidate.draftHandle ? isAiDraftExpired : undefined
    })
  )
export const testSavedAiModel = (id: string) =>
  data<{ basic: boolean; structured: boolean; errorCode: string | null }>(
    request.post({ url: `/ai/models/${id}/test`, timeout: probeTimeout })
  )
export const saveAiModel = (candidate: AiCandidate, editing: boolean) =>
  data<AiModel>(
    editing
      ? request.post({ url: `/ai/models/${candidate.id}`, data: candidate })
      : request.post({ url: '/ai/models', data: candidate, handleErrorLocally: isAiDraftExpired })
  )
export const getAiImpact = (id: string, action: 'DISABLE' | 'DELETE') =>
  data<AiImpact>(request.get({ url: `/ai/models/${id}/impact`, params: { action } }))
export const getAiSettingsImpact = (value: AiSettings) =>
  data<AiImpact>(
    request.get({
      url: '/ai/settings/impact',
      params: { defaultModelId: value.defaultModelId, enabled: value.enabled }
    })
  )
export const setAiModelEnabled = (model: AiModel, enabled: boolean, impactToken?: string) =>
  request.post({
    url: `/ai/models/${model.id}/enabled`,
    data: { expectedVersion: model.rowVersion, enabled, impactToken }
  })
export const deleteAiModel = (model: AiModel) =>
  request.delete({ url: `/ai/models/${model.id}`, data: { expectedVersion: model.rowVersion } })
export const getAiOrgs = (search = '') =>
  data<{ items: AiOrg[]; total: number; available: boolean }>(
    request.get({ url: '/ai/org-policies', params: { search } })
  )
export const saveAiOrgPolicies = (
  organizations: AiOrg[],
  mode: string,
  modelId: string | null,
  allowReviewImages?: boolean,
  allowOriginalReviewImages?: boolean
) =>
  request.post({
    url: '/ai/org-policies/batch',
    data: {
      organizations: organizations.map(org => ({ id: org.id, expectedVersion: org.rowVersion })),
      allowReviewImages,
      allowOriginalReviewImages,
      mode,
      modelId: mode === 'SPECIFIED' ? modelId : null
    }
  })

export const admissionReasonKey = (code?: string | null) => {
  if (code === 'forbidden') return 'operation_forbidden'
  if (code === 'session_capacity' || code === 'input_limit') return code
}

const safeFailureCodes = new Set([
  'max_tokens_unsupported',
  'provider_authentication',
  'provider_balance',
  'provider_rate_limit',
  'provider_request_timeout',
  'provider_gateway_timeout',
  'provider_unavailable',
  'outcome_unknown',
  'provider_rejected',
  'forbidden',
  'session_invalidated',
  'conflict',
  'invalid',
  'calc_sql_manual',
  'calc_dialect_manual',
  'calc_canvas_manual',
  'cross_unsupported',
  'calc_parameter_conflict',
  'calc_parameter_duplicate',
  'calc_parameter_invalid',
  'sql_preview_invalid',
  'physical_fields_incomplete',
  'permission_unconfirmed',
  'calc_field_selection_mismatch',
  'calc_field_type_mismatch',
  'calc_table_invalid',
  'calc_fields_invalid',
  'calc_field_limit',
  'calc_join_invalid',
  'calc_date_format_invalid',
  'table_outside_task',
  'sql_validation_failed',
  'sql_read_query_required',
  'sql_references_unverified',
  'sql_unsupported_shape',
  'key_unavailable',
  'proof_invalid',
  'configuration_unavailable',
  'model_unavailable',
  'address_invalid',
  'dns_failed',
  'connection_failed',
  'tls_failed',
  'policy_blocked',
  'concurrency',
  'metadata_invalid',
  'metadata_parse_failed',
  'metadata_unavailable',
  'metadata_read_failed',
  'metadata_write_failed',
  'metadata_selection_invalid',
  'task_resource_busy',
  'task_queue_full',
  'task_user_queue_full',
  'queue_timeout',
  'interactive_queue_full',
  'interactive_queue_timeout',
  'execution_timeout',
  'model_idle_timeout',
  'timeout',
  'cancelled',
  'response_not_stream',
  'model_not_configured',
  'model_disabled',
  'model_unverified',
  'response_empty',
  'response_content_invalid',
  'response_incomplete',
  'response_finish_invalid',
  'response_limit',
  'response_service_error',
  'provider_unsupported',
  'provider_failed',
  'message_unavailable',
  'options_unavailable',
  'operation_unavailable',
  'conversation_unavailable',
  'retry_unavailable',
  'scope_mismatch',
  'organization_configuration_unavailable',
  'response_invalid',
  'response_truncated',
  'model_refusal',
  'content_filter',
  'legacy_function_call',
  'mixed_tool_protocols',
  'output_limit',
  'step_limit',
  'tool_call_invalid',
  'tool_order_invalid',
  'tool_arguments_incomplete',
  'tool_unavailable',
  'tool_combination_invalid',
  'tool_arguments_invalid',
  'tool_execution_failed',
  'tool_result_invalid',
  'tool_configuration_invalid',
  'tool_datasource_required',
  'tool_batch_limit',
  'duplicate_tool_call',
  'tool_result_limit',
  'conversation_turn_limit',
  'request_input_limit',
  'input_limit',
  'needs_test',
  'referenced',
  'historical_referenced',
  'disabled',
  'organization_disabled',
  'samples_denied',
  'scope_changed',
  'transaction_active'
])
export const aiFailureKey = (code: string | null, context?: 'modelTest') => {
  if (context === 'modelTest' && code === 'unsupported') return 'failure_unsupported'
  return code && safeFailureCodes.has(code) ? `failure_${code}` : 'test_failed'
}
