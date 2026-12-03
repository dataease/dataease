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

export const hasSpreadsheetExportPermission = async (id: string | number, signal: AbortSignal) => {
  const res = await request.get({ url: `/spreadsheet/exportPermission/${id}`, signal })
  return res?.data === true
}

export const submitSpreadsheetExport = async (
  id: string | number,
  data: SpreadsheetExportRequest
): Promise<string> => {
  const res = await request.post({ url: `/spreadsheet/export/${id}`, data })
  return res.data
}
