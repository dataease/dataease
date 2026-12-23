import request from '@/config/axios'
import type { MetadataAiResult } from './datasourceMetadataAi'

export interface AiAuditFilterValues {
  actorName?: string
  actorAccount?: string
  resourceName?: string
  resourceId?: string
  organizationId?: string
  feature?: string
  modelId?: string
  modelIdentifier?: string
  status?: string
}

export interface AiAuditFilterOptions {
  organizations: Array<{ id: string; label: string | null }>
  features: string[]
  models: Array<{
    id: string
    label: string | null
    modelIdentifier?: string | null
    deleted?: boolean
    deletedAt?: number | null
  }>
  modelIdentifiers?: string[]
  statuses: string[]
}

export interface AiAuditSearch extends AiAuditFilterValues {
  page: number
  pageSize: number
  startedFrom?: number
  startedBefore?: number
  sortBy?: 'time' | 'duration'
  sortDirection?: 'asc' | 'desc'
  keyword?: string
}

export interface AiAuditFailureDetails {
  stage?: string | null
  httpStatus?: number | null
  providerCode?: string | null
  responseType?: string | null
  fieldPath?: string | null
  expectedType?: string | null
  actualType?: string | null
  reason?: string | null
}

export interface AiAuditResource {
  id: string | null
  path: string | null
  status: 'AVAILABLE' | 'UNSAVED' | 'DELETED' | 'FORBIDDEN'
}

export interface AiAuditSummary {
  executionId: string
  taskId: string | null
  attemptId: string | null
  sourceAttemptId: string | null
  attemptNumber: number | null
  actorId: string | null
  organizationId: string | null
  proxyOrganizationId: string | null
  feature: string | null
  resourceReference: string | null
  deploymentMode: string | null
  modelId: string | null
  modelName?: string | null
  modelCount: number
  modelRevision: number | null
  credentialRevision: number | null
  settingRevision: number | null
  modelIdentifier: string | null
  startedAt: number | null
  runStartedAt?: number | null
  finishedAt: number | null
  retentionExpiresAt: number | null
  status: string | null
  cancellationReason?: 'USER_CANCELLED' | 'SESSION_INVALIDATED' | null
  failureCode?: string | null
  taskDiagnostics?:
    | (AiAuditFailureDetails & {
        metadata?: MetadataAiResult | null
        failedItems?: (AiAuditFailureDetails & { item: string; errorCode: string })[] | null
      })
    | null
  incomplete: boolean | null
  gapCount: number | null
  lastSequence: number | null
  actorName: string | null
  actorAccount: string | null
  organizationName: string | null
  resourceId: string | null
  resourceName: string | null
  dataset?: AiAuditResource | null
  datasource?: AiAuditResource | null
  durationMillis: number | null
  tokenUsage: AiAuditTokenUsage
}

export interface AiAuditTokenUsage {
  coverage: 'COMPLETE' | 'PARTIAL' | 'UNKNOWN'
  totalTokens: string | null
  modelRequests: number
  reportedRequests: number
}

export interface AiAuditEntry {
  id: string
  sequence: number
  stepId: string | null
  previousEntryId: string | null
  previousSequence: number | null
  kind: 'MODEL' | 'TOOL'
  toolName: string | null
  technicalRetries: number | null
  corrections: number | null
  recoveryReason: string | null
  startedAt: number | null
  finishedAt: number | null
  durationMillis: number | null
  status: string | null
  errorCode: string | null
  incomplete: boolean | null
  captureTruncated: boolean | null
  validationFailed: boolean | null
  modelId: string | null
  modelName?: string | null
  modelRevision: number | null
  credentialRevision: number | null
  settingRevision: number | null
  modelIdentifier: string | null
  tokenUsage: AiAuditTokenUsage | null
}

export interface AiAuditEntryPage {
  items: AiAuditEntry[]
  total: number
  page: number
  pageSize: number
  missingEntries: number
}

export interface AiAuditEntryEvidence {
  requestBody: string | null
  responseBody: string | null
  usageJson: string | null
}

export interface AiAuditPage {
  items: AiAuditSummary[]
  total: number
  page: number
  pageSize: number
  options: AiAuditFilterOptions
}

export const listAiAudit = async (params: AiAuditSearch, signal?: AbortSignal) => {
  const { data } = await request.get<Promise<{ data: AiAuditPage }>>({
    url: '/ai/audit',
    params,
    signal,
    handleErrorLocally: true
  })
  return data
}

export const getAiAuditSummary = async (executionId: string, signal?: AbortSignal) => {
  const { data } = await request.get<Promise<{ data: AiAuditSummary }>>({
    url: `/ai/audit/${encodeURIComponent(executionId)}/summary`,
    signal,
    handleErrorLocally: true
  })
  return data
}

export const listAiAuditEntries = async (
  executionId: string,
  params: { page: number; pageSize: number },
  signal?: AbortSignal
) => {
  const { data } = await request.get<Promise<{ data: AiAuditEntryPage }>>({
    url: `/ai/audit/${encodeURIComponent(executionId)}/entries`,
    params,
    signal,
    handleErrorLocally: true
  })
  return data
}

export const getAiAuditEntryEvidence = async (
  executionId: string,
  entryId: string,
  signal?: AbortSignal
) => {
  const { data } = await request.get<Promise<{ data: AiAuditEntryEvidence }>>({
    url: `/ai/audit/${encodeURIComponent(executionId)}/entries/${encodeURIComponent(entryId)}`,
    signal,
    handleErrorLocally: true
  })
  return data
}

export const lookupAiAudit = async (number: string, signal?: AbortSignal) => {
  const { data } = await request.get<Promise<{ data: AiAuditSummary[] }>>({
    url: '/ai/audit/lookup',
    params: { number },
    signal,
    handleErrorLocally: true
  })
  return data
}
