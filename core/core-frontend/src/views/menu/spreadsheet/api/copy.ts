import type { UniverInstance } from '../utils/univerConfig'
import { copyChartField, deleteChartField } from '@/api/chart'
import request from '@/config/axios'
import { guid } from '@/views/visualized/data/dataset/form/util'
import type { SpreadsheetEditor, SpreadsheetVO } from './index'

export interface SpreadsheetCopyDraft {
  sourceId: string
  draftId: string
}

const copyUrl = ({ sourceId, draftId }: SpreadsheetCopyDraft) =>
  `/spreadsheet/copy/${sourceId}/${draftId}`

export const prepareCopy = async (sourceId: string): Promise<SpreadsheetVO> => {
  if (!/^\d+$/.test(sourceId)) throw new Error('Invalid spreadsheet source ID')
  const res = await request.post({ url: `/spreadsheet/copy/${sourceId}` })
  return res.data
}

export const saveCopy = async (
  draft: SpreadsheetCopyDraft,
  data: SpreadsheetEditor
): Promise<SpreadsheetVO> => {
  const res = await request.post({ url: `${copyUrl(draft)}/save`, data })
  return res.data
}

// 同一页面可同时有预览和编辑实例，按实际工作簿绑定临时字段的归属。
const drafts = new WeakMap<object, SpreadsheetCopyDraft>()

export const bindCopyDraft = (api?: UniverInstance['univerApi'], draft?: SpreadsheetCopyDraft) => {
  const workbook = api?.getActiveWorkbook()?.getWorkbook()
  if (!workbook) return
  if (draft) drafts.set(workbook, draft)
  else drafts.delete(workbook)
}

export const copySpreadsheetField = async (
  api: UniverInstance['univerApi'],
  fieldId: string | number,
  ownerId?: string
): Promise<string> => {
  const workbook = api.getActiveWorkbook()?.getWorkbook()
  if (!workbook) throw new Error('Missing active workbook')
  const draft = drafts.get(workbook)
  if (draft) {
    const res = await request.post({ url: `${copyUrl(draft)}/fields/${ownerId || '0'}/${fieldId}` })
    return String(res.data)
  }
  const owner = ownerId || guid()
  await copyChartField(fieldId, owner)
  return owner
}

export const deleteSpreadsheetField = async (
  api: UniverInstance['univerApi'],
  fieldId: string | number
) => {
  const workbook = api.getActiveWorkbook()?.getWorkbook()
  if (!workbook) throw new Error('Missing active workbook')
  const draft = drafts.get(workbook)
  if (draft) {
    await request.post({ url: `${copyUrl(draft)}/fields/${fieldId}/delete` })
    return
  }
  await deleteChartField(fieldId)
}
