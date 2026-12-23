import { useCache } from '@/hooks/web/useCache'

const SPREADSHEET_DRAFT_CACHE_PREFIX = 'DE-SPREADSHEET-CATCH-'

export interface SpreadsheetDraftCache {
  sheetId: string
  // 旧缓存仅有客户端 sourceVersion，无法确认它对应哪次服务端保存。
  baseVersion?: number
  name: string
  remark: string
  sheetData: string
  cachedAt: number
}

const { wsCache } = useCache('localStorage')

const getCacheKey = (sheetId: string | number) => `${SPREADSHEET_DRAFT_CACHE_PREFIX}${sheetId}`

export const getSpreadsheetDraftCache = (
  sheetId: string | number
): SpreadsheetDraftCache | undefined => {
  const cache = wsCache.get(getCacheKey(sheetId)) as SpreadsheetDraftCache | undefined
  if (!cache || String(cache.sheetId) !== String(sheetId) || !cache.sheetData) {
    return undefined
  }
  if (!Number.isSafeInteger(cache.baseVersion) || (cache.baseVersion ?? 0) < 1) {
    cache.baseVersion = undefined
  }
  return cache
}

export const setSpreadsheetDraftCache = (cache: SpreadsheetDraftCache): void => {
  wsCache.set(getCacheKey(cache.sheetId), cache)
}

export const deleteSpreadsheetDraftCache = (sheetId?: string | number): void => {
  if (sheetId === undefined || sheetId === null) {
    return
  }
  wsCache.delete(getCacheKey(sheetId))
}
