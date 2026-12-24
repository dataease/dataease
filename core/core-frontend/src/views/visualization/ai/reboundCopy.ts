import { cloneDeep, isEqual } from 'lodash-es'
import { uuid } from 'vue-uuid'
import { copyResource } from '@/api/visualization/dataVisualization'
import {
  authoringAxisNames,
  type AuthoringCanvasType,
  type NativeEditChange
} from '@/api/visualization/authoringTypes'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { snapshotStoreWithOut } from '@/store/modules/data-visualization/snapshot'
import { useI18n } from '@/hooks/web/useI18n'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { applyNativeFields, hydrateNativeEditFields, nativeEditContext } from './nativeEdit'
import { preserveReboundConfiguration } from './nativeRebinding'

function conflict(): never {
  throw Error(useI18n().t('ai_authoring.editor.rebind_conflict'))
}

// Use the editor's temporary copy. Only an explicit confirmation creates one. There is no
// auto-save, and no session tokens, raw results or filter values travel between tabs.
function structure(canvas: NativeCanvasSnapshot) {
  return JSON.parse(
    JSON.stringify(
      canvas.componentData.map(c => {
        const view = canvas.canvasViewInfo[c.id]
        return {
          kind: c.component,
          type: view?.type,
          source: view?.tableId || '',
          axes: authoringAxisNames.map(axis =>
            (view?.[axis] || []).map(f => [String(f.id), f.summary, f.dateStyle])
          ),
          conditions:
            c.component === 'VQuery'
              ? c.propValue.map(row => [row.dataset?.id, row.field?.id])
              : undefined,
          rect: c.x
            ? [c.x, c.y, c.sizeX, c.sizeY]
            : [c.style?.left, c.style?.top, c.style?.width, c.style?.height]
        }
      })
    )
  ) as unknown[]
}

interface CopyRequest {
  original: ReturnType<typeof structure>
  ids: string[]
  changes: NativeEditChange[]
}

export async function createReboundCopy(
  tab: Window,
  type: AuthoringCanvasType,
  before: NativeCanvasSnapshot,
  changes: NativeEditChange[],
  name: string
) {
  const store = dvMainStoreWithOut()
  const pid = String(store.dvInfo.pid || '0')
  const id = String(store.dvInfo.id)
  if (!before.savedResource || !/^\d+$/.test(pid)) return conflict()
  const message: CopyRequest = {
    original: structure(before),
    ids: before.componentData.map(c => String(c.id)),
    changes
  }
  const result = await copyResource({
    nodeType: 'leaf',
    name,
    type,
    id,
    pid,
    resourceTable: 'snapshot'
  })
  const copy = String(result.data)
  if (!/^[1-9]\d*$/.test(copy) || copy === id || tab.closed) return conflict()
  const nonce = uuid.v4()
  const url = new URL(location.href)
  url.hash =
    (type === 'dashboard' ? '/dashboard?resourceId=' : '/dvCanvas?dvId=') +
    copy +
    '&opt=copy&pid=' +
    pid +
    '&aiReuse=' +
    nonce
  return new Promise<void>((resolve, reject) => {
    const timer = window.setTimeout(() => finish(false), 120000)
    function finish(ok: boolean) {
      clearTimeout(timer)
      window.removeEventListener('message', receive)
      if (ok) resolve()
      else reject(new Error(useI18n().t('ai_authoring.editor.rebind_conflict')))
    }
    let sent = false
    function receive(e: MessageEvent) {
      if (
        e.origin !== location.origin ||
        e.source !== tab ||
        e.data?.nonce !== nonce ||
        e.data.copy !== copy
      )
        return
      if (e.data.status === 'ready' && !sent) {
        sent = true
        tab.postMessage({ nonce, copy, payload: JSON.stringify(message) }, location.origin)
      } else if (sent && ['done', 'invalid'].includes(e.data.status))
        finish(e.data.status === 'done')
    }
    window.addEventListener('message', receive)
    tab.location.replace(url.href)
  })
}

export async function receiveReboundCopy(type: AuthoringCanvasType, copy: string, nonce: string) {
  const opener = window.opener
  const store = dvMainStoreWithOut()
  const history = snapshotStoreWithOut()
  const active = () =>
    store.dvInfo?.optType === 'copy' && String(store.dvInfo.id) === copy && store.dataPrepareState
  if (!opener || !active() || !/^[-\da-f]{36}$/i.test(nonce)) return
  const notify = (status: string) => opener.postMessage({ copy, nonce, status }, location.origin)
  const timer = window.setTimeout(() => window.removeEventListener('message', receive), 120000)
  async function receive(e: MessageEvent) {
    if (
      e.origin !== location.origin ||
      e.source !== opener ||
      e.data?.copy !== copy ||
      e.data.nonce !== nonce ||
      typeof e.data.payload !== 'string'
    )
      return
    window.removeEventListener('message', receive)
    clearTimeout(timer)
    try {
      const { original, ids, changes } = JSON.parse(e.data.payload) as CopyRequest
      if (!active() || !Array.isArray(changes) || !changes.length) return conflict()
      const snapshot = (): NativeCanvasSnapshot => ({
        componentData: store.componentData,
        canvasViewInfo: store.canvasViewInfo,
        canvasStyleData: store.canvasStyleData,
        linkage: store.nowPanelTrackInfo
      })
      const opening = structure(snapshot())
      const before = cloneDeep(snapshot())
      if (ids.length !== before.componentData.length || new Set(ids).size !== ids.length)
        return conflict()
      if (!isEqual(structure(before), original)) return conflict()
      const mapping = new Map(ids.map((old, i) => [old, String(before.componentData[i].id)]))
      for (const edit of changes) {
        if (edit.op !== 'set' || !edit.id || !mapping.has(edit.id)) return conflict()
        edit.id = mapping.get(edit.id)!
        for (const [path, value] of Object.entries(edit.values)) {
          if (edit.scope === 'componentData' && /^\/propValue\/\d+\/checkedFieldsMap/.test(path)) {
            edit.values[path] = Object.fromEntries(
              Object.entries(value).map(([id, v]) => [mapping.get(id) ?? id, v])
            )
          } else if (edit.scope === 'componentData') {
            if (
              !/^\/propValue\/\d+\/(dataset\/id|field\/id|treeDatasetId|treeFieldList|sortId|displayId)$/.test(
                path
              )
            )
              return conflict()
          } else if (
            edit.scope !== 'canvasViewInfo' ||
            !(
              path === '/tableId' ||
              path === '/sortPriority' ||
              authoringAxisNames.some(a => '/' + a === path)
            )
          )
            return conflict()
        }
      }
      const fields = await hydrateNativeEditFields(before, changes)
      const context = nativeEditContext(
        before,
        type,
        before.componentData,
        { width: 1, height: 1 },
        true
      )
      const next = cloneDeep(before)
      const edits = applyNativeFields(next, next.componentData, context, changes, conflict, fields)
      preserveReboundConfiguration(before, next, changes)
      if (!active() || !isEqual(structure(snapshot()), opening)) return conflict()
      history.snapshotCatchToStore()
      history.recordSnapshot('before-ai-reuse')
      store.setComponentData(next.componentData)
      store.setCanvasViewInfo(next.canvasViewInfo)
      if (next.linkage) store.setNowPanelTrackInfo(next.linkage)
      for (const id of edits.calc) history.recordSnapshotCache('calcData', id)
      history.recordSnapshot('ai-reuse')
      notify('done')
    } catch {
      notify('invalid')
    }
  }
  window.addEventListener('message', receive)
  notify('ready')
}
