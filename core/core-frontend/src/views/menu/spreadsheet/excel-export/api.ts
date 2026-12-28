import request from '@/config/axios'
import type { SpreadsheetExportFilters } from './types'

export type ExportSource = 'edit' | 'preview'

export interface SpreadsheetExportRequest {
  source: ExportSource
  sheetData: string
  sheetIds: string[]
  fileName: string
  keepFormat: boolean
  conditions: SpreadsheetExportFilters
  locale?: string
  timeZone?: string
}

// 预览提交时只发版本标识。编辑器、旧版预览和渲染端仍使用包含原文的请求。
type PreviewExportRequest = Omit<SpreadsheetExportRequest, 'source' | 'sheetData'> & {
  source: 'preview'
  publishedVersion: string
}

export const hasSpreadsheetExportPermission = async (id: string | number, signal: AbortSignal) => {
  const res = await request.get({ url: `/spreadsheet/exportPermission/${id}`, signal })
  return res?.data === true
}

export const submitSpreadsheetExport = async (
  id: string | number,
  data: SpreadsheetExportRequest | PreviewExportRequest
): Promise<string> => {
  const res = await request.post({ url: `/spreadsheet/export/${id}`, data })
  return res.data
}
