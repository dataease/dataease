import { onScopeDispose, provide, watch, type InjectionKey, type Ref } from 'vue'
import { isEqual } from 'lodash-es'
import { getData, type ChartQueryResult } from '@/api/chart'
import { chartDataLoaderKey } from '@/hooks/web/useChartDataLoader'
import type { NativeCanvasSnapshot } from './nativeCanvas'

interface InitialQuery {
  view: { id: string; tableId: string }
  result: ChartQueryResult
}

interface Handoff {
  connect: (canvas: NativeCanvasSnapshot) => MessagePort | undefined
  commit: (canvas: NativeCanvasSnapshot) => void
  clear: () => void
  discard: (canvas: NativeCanvasSnapshot) => void
}

export const initialPageQueries: InjectionKey<Handoff> = Symbol('authoring-first-render')

/**
 * A private port belongs to one isolated page preview. Its results cannot be read by
 * charts until the page has passed server verification. A different request (including
 * filters, drill state and parameters) always goes through the native query service.
 */
export function provideInitialPageQueries(editorKey: Readonly<Ref<string>>) {
  let port: MessagePort | undefined
  let candidate: NativeCanvasSnapshot | undefined
  const initial = new Map<string, InitialQuery>()
  let committed = false
  let expiration: number | undefined

  function clear() {
    port?.close()
    port = undefined
    candidate = undefined
    initial.clear()
    committed = false
    window.clearTimeout(expiration)
  }

  function connect(canvas: NativeCanvasSnapshot) {
    clear()
    if (typeof MessageChannel === 'undefined') return
    const channel = new MessageChannel()
    candidate = canvas
    port = channel.port1
    port.onmessage = ({ data }: MessageEvent<InitialQuery>) => {
      if (port !== channel.port1 || candidate !== canvas || committed) return
      const view = data?.view
      if (!view?.id || !view.tableId || !data.result || data.result.code) return
      if (
        !Object.hasOwn(canvas.canvasViewInfo, view.id) ||
        String(canvas.canvasViewInfo[view.id].tableId) !== String(view.tableId)
      )
        return
      initial.set(String(view.id), data)
    }
    return channel.port2
  }

  function commit(canvas: NativeCanvasSnapshot) {
    if (!port || candidate !== canvas) return clear()
    port.close()
    port = undefined
    candidate = undefined
    committed = true
    // Unmounted or lazy components must not reuse old data on a later page visit.
    expiration = window.setTimeout(clear, 3000)
  }

  // A dismissed dialog must release only its own pending result. An unmount
  // after commit must not clear the matching editor's one-shot handoff.
  function discard(canvas: NativeCanvasSnapshot) {
    if (candidate === canvas) clear()
  }
  provide(initialPageQueries, { connect, commit, clear, discard })
  provide(chartDataLoaderKey, (view, request) => {
    const id = String(view.id)
    const query = committed && initial.get(id)
    if (query) {
      initial.delete(id)
      if (!initial.size) clear()
      // getData drops the previous result before sending the native view.
      delete view.data
      if ((!request || request.isCurrent()) && isEqual(view, query.view)) {
        request?.finish()
        return Promise.resolve(query.result)
      }
    }
    return getData(view, request)
  })
  watch(editorKey, clear, { flush: 'sync' })
  onScopeDispose(clear)
}
