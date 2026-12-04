import request from '@/config/axios'

export interface AiAuditSearch {
  page: number
  pageSize: number
  startedFrom?: number
  startedBefore?: number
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
  modelRevision: number | null
  credentialRevision: number | null
  settingRevision: number | null
  modelIdentifier: string | null
  startedAt: number | null
  finishedAt: number | null
  retentionExpiresAt: number | null
  status: string | null
  incomplete: boolean | null
  gapCount: number | null
  lastSequence: number | null
}

export interface AiAuditPage {
  items: AiAuditSummary[]
  total: number
  page: number
  pageSize: number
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
