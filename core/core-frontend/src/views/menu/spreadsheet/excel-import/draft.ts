import { userInfo } from '@/api/user'
import { useCache } from '@/hooks/web/useCache'
import { useUserStoreWithOut } from '@/store/modules/user'
import type { ImportedWorkbook } from './protocol'

export interface ExcelImportDraft extends ImportedWorkbook {
  name: string
}

// 嵌入模式直接切换组件，工作表可以在内存中交接。
let embeddedDraft: ExcelImportDraft | undefined

export function setEmbeddedImportDraft(draft?: ExcelImportDraft) {
  embeddedDraft = draft
}

export function takeEmbeddedImportDraft() {
  const draft = embeddedDraft
  embeddedDraft = undefined
  return draft
}

// 独立编辑器可能在另一标签页打开。只在 URL 中传随机凭据，首次读取后删除工作表数据。
const databaseName = 'dataease-spreadsheet-import'
const storeName = 'imports'
const expiryMs = 10 * 60 * 1000
let cleanupAt = Infinity
let cleanupTimer = 0
let cleanupChannel: BroadcastChannel | undefined
let cleanupStarted = false

interface StoredImportDraft extends ExcelImportDraft {
  createdAt: number
  userId: string
  orgId: string | null
}

const { wsCache } = useCache()

function isImportOrgId(orgId: unknown): orgId is string | null {
  // null 表示已登录但没有当前工作空间，旧稿缺少归属字段时则是 undefined。
  return orgId === null || (typeof orgId === 'string' && orgId.length > 0)
}

function importAuthContext() {
  const proxy = wsCache.get('user.proxyInfo')
  return JSON.stringify([wsCache.get('user.token'), proxy])
}

async function resolveImportOwner() {
  // 旧标签页的用户状态可能尚未更新，以当前凭据查出的身份为准。
  for (let attempt = 0; attempt < 2; attempt++) {
    const authContext = importAuthContext()
    const { data } = await userInfo()
    const isCurrent = () => importAuthContext() === authContext
    // 请求可能刷新凭据，用更新后的上下文再确认一次。
    if (!isCurrent()) continue

    const userId = data?.id
    const proxy = wsCache.get('user.proxyInfo')
    let orgId: unknown = data?.oid
    if (proxy?.proxy && proxy.proxySecret) {
      orgId = proxy.proxyOid ?? undefined
    }
    if (typeof userId === 'string' && userId && isImportOrgId(orgId)) {
      return { userId, orgId, isCurrent }
    }
    return undefined
  }
  return undefined
}

function withStore<T = void>(
  action: (store: IDBObjectStore, setResult: (result: T) => void) => void
): Promise<T | undefined> {
  return new Promise((resolve, reject) => {
    const open = indexedDB.open(databaseName, 1)
    open.onupgradeneeded = () => {
      open.result.createObjectStore(storeName).createIndex('createdAt', 'createdAt')
    }
    open.onerror = () => reject(open.error)
    open.onsuccess = () => {
      const db = open.result
      const transaction = db.transaction(storeName, 'readwrite')
      let result: T | undefined
      transaction.onabort = () => {
        db.close()
        reject(transaction.error || new Error('Spreadsheet import aborted'))
      }
      try {
        transaction.oncomplete = () => {
          db.close()
          resolve(result)
        }
        action(transaction.objectStore(storeName), value => {
          result = value
        })
      } catch (error) {
        transaction.abort()
        reject(error)
      }
    }
  })
}

function scheduleImportDraftCleanup(expiresAt: number) {
  if (expiresAt >= cleanupAt) return

  window.clearTimeout(cleanupTimer)
  cleanupAt = expiresAt
  const delay = Math.min(expiryMs, Math.max(0, expiresAt - Date.now()))
  cleanupTimer = window.setTimeout(cleanExpiredImportDrafts, delay)
}

async function cleanExpiredImportDrafts() {
  cleanupAt = Infinity
  const cutoff = Date.now() - expiryMs
  try {
    const nextExpiry = await withStore<number>((store, setResult) => {
      // 索引按创建时间排序，只扫过期稿和第一份未过期稿，无需加载工作簿。
      const request = store.index('createdAt').openKeyCursor()
      request.onsuccess = () => {
        const cursor = request.result
        if (!cursor || typeof cursor.key !== 'number') return
        if (cursor.key > cutoff) {
          setResult(cursor.key + expiryMs)
          return
        }
        store.delete(cursor.primaryKey)
        cursor.continue()
      }
    })
    if (nextExpiry !== undefined) scheduleImportDraftCleanup(nextExpiry)
  } catch (error) {
    console.warn('Failed to clean expired spreadsheet import drafts', error)
    scheduleImportDraftCleanup(Date.now() + 60_000)
  }
}

export function startImportDraftCleanup() {
  if (cleanupStarted) return
  cleanupStarted = true

  const cleanNow = () => scheduleImportDraftCleanup(Date.now())
  if (typeof BroadcastChannel !== 'undefined') {
    // 暂存页可能先关闭，通知其他标签页接手清理。
    cleanupChannel = new BroadcastChannel(databaseName)
    cleanupChannel.onmessage = cleanNow
  }
  window.addEventListener('pageshow', cleanNow)
  document.addEventListener('visibilitychange', () => {
    if (!document.hidden) cleanNow()
  })
  cleanNow()
}

export async function stageImportDraft(draft: ExcelImportDraft) {
  const user = useUserStoreWithOut()
  const userId = user.getUid
  const proxy = user.getProxyInfo
  const orgId = proxy?.proxy && proxy.proxySecret ? proxy.proxyOid : user.getOid
  const owner = await resolveImportOwner()
  // 防止账号或工作空间已切换时，将旧页面选中的文件交给新身份。
  if (!owner || owner.userId !== userId || owner.orgId !== orgId) return undefined

  const id = Array.from(crypto.getRandomValues(new Uint32Array(4)), n =>
    n.toString(16).padStart(8, '0')
  ).join('')
  const createdAt = Date.now()
  const stagedId = await withStore<string>((store, setResult) => {
    if (!owner.isCurrent()) return

    const record: StoredImportDraft = {
      ...draft,
      createdAt,
      userId: owner.userId,
      orgId: owner.orgId
    }
    store.add(record, id)
    setResult(id)
  })
  if (stagedId) {
    scheduleImportDraftCleanup(Date.now())
    cleanupChannel?.postMessage('staged')
  }
  return stagedId
}

export async function takeImportDraft(id: string): Promise<ExcelImportDraft | undefined> {
  const owner = await resolveImportOwner()
  if (!owner) return undefined

  const draft = await withStore<ExcelImportDraft>((store, setResult) => {
    const request: IDBRequest<StoredImportDraft | undefined> = store.get(id)
    request.onsuccess = () => {
      const record = request.result
      if (!record) return

      if (
        !record.userId ||
        !isImportOrgId(record.orgId) ||
        !Number.isFinite(record.createdAt) ||
        record.createdAt <= Date.now() - expiryMs
      ) {
        store.delete(id)
        return
      }

      // 校验和删除使用同一事务，归属不符时保留给原用户。
      if (!owner.isCurrent() || record.userId !== owner.userId || record.orgId !== owner.orgId) {
        return
      }
      store.delete(id)
      setResult({
        name: record.name,
        sheets: record.sheets,
        definedNames: record.definedNames ?? []
      })
    }
  })
  if (!owner.isCurrent()) return undefined
  return draft
}

export function discardImportDraft(id: string) {
  return withStore(store => store.delete(id))
}
