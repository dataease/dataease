import request from '@/config/axios'

export type MetadataAiKind = 'RELATION' | 'SEMANTIC'

export interface MetadataAiTask {
  id: string
  status: 'QUEUED' | 'RUNNING' | 'SUCCESS' | 'PARTIAL' | 'FAILED' | 'CANCELLED'
  written: number
  skipped: number
  stackTrace?: string | null
  errorCode?: string | null
  errorMessage?: string | null
  failed: number
}

const path = (id: string, kind: MetadataAiKind) => `/datasource/metadata/${id}/ai/${kind}`

export const getMetadataAiTask = (id: string, kind: MetadataAiKind, taskId?: string) =>
  request.post<Promise<{ data: MetadataAiTask | null }>>({
    url: `${path(id, kind)}/status`,
    data: { taskId }
  })

export const submitMetadataAiTask = (id: string, kind: MetadataAiKind, tables: string[]) =>
  request.post<Promise<{ data: MetadataAiTask }>>({ url: path(id, kind), data: tables })
