import request from '@/config/axios'
import { errorBody, isRequestError } from '@/config/axios/error'
import { rejectedAdmission } from './aiService'

export type MetadataAiKind = 'RELATION' | 'SEMANTIC'

export interface MetadataAiResult {
  kind: MetadataAiKind
  written: number
  completed: number
  partial: number
  skipped: number
  changed: number
  failed: number
  unprocessed: string[]
  unprocessedCount?: number
  details: {
    index?: number
    table?: string
    relatedTable?: string
    field?: string
    reason: string
  }[]
}

export interface MetadataAiTask {
  metadata?: MetadataAiResult | null
  id: string
  status: 'QUEUED' | 'RUNNING' | 'SUCCESS' | 'PARTIAL' | 'FAILED' | 'CANCELLED'
  written: number
  skipped: number
  owned: boolean
  diagnosticId?: string | null
  refreshAt?: number | null
  errorCode?: string | null
  errorMessage?: string | null
  failed: number
}

const path = (id: string, kind: MetadataAiKind) => `/datasource/metadata/${id}/ai/${kind}`

export const getMetadataAiTask = (id: string, kind: MetadataAiKind, taskId?: string) =>
  request.post<Promise<{ data: MetadataAiTask | null }>>({
    url: `${path(id, kind)}/status`,
    data: taskId ? { taskId } : { includeLatest: true },
    handleErrorLocally: true
  })

export const metadataReadInterrupted = (error: unknown) => {
  if (!isRequestError(error) || rejectedAdmission(error)) return false
  const status = error.response?.status
  // Older servers reject full queues before admission without issuing a receipt.
  if (status === 409) {
    const key = errorBody(error.response?.data).messageKey
    if (key === 'i18n_ai_task_queue_full' || key === 'i18n_ai_task_user_queue_full') return false
  }
  return !status || [408, 409, 429].includes(status) || status >= 500
}

// Only the first POST can start work. Lookup must keep the exact ordered selection,
// even when a status request overtakes the original submission.
export async function submitMetadataAiTask(
  id: string,
  kind: MetadataAiKind,
  tables: string[],
  submissionKey: string,
  current: () => boolean,
  checking: () => void
) {
  const url = path(id, kind)
  const submission = { submissionKey, tables: [...tables] }
  try {
    const { data } = await request.post<Promise<{ data: MetadataAiTask }>>({
      url,
      params: { submissionKey },
      data: submission.tables,
      handleErrorLocally: true
    })
    if (data) return data
  } catch (error) {
    if (!metadataReadInterrupted(error)) throw error
  }
  if (!current()) return
  checking()
  while (current()) {
    try {
      const { data } = await request.post<Promise<{ data: MetadataAiTask | null }>>({
        url: `${url}/status`,
        data: submission,
        handleErrorLocally: true
      })
      if (data) {
        // An older server ignoring submissionKey may answer with shared occupancy.
        if (!data.owned) throw new Error('unconfirmed')
        return data
      }
    } catch (error) {
      if (!metadataReadInterrupted(error)) throw error
    }
    await new Promise(resolve => window.setTimeout(resolve, 1800))
  }
}
