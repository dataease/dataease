import { initialDashboardQueries } from './initialDashboardQueries'
import { inject, onScopeDispose, shallowRef } from 'vue'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { advance, type AuthoringProgress } from './authoringProgress'

interface PendingPage {
  canvas: NativeCanvasSnapshot
  progress: AuthoringProgress
  resolve: (ready: boolean) => void
}

/**
 * Keep the page isolated until the native renderer has mounted every component and
 * queried every chart. Only the caller may commit, after rechecking the editor revision.
 */
export function useDashboardGeneration() {
  const initialQueries = inject(initialDashboardQueries, undefined)
  const pending = shallowRef<PendingPage>()

  function finish(canvas: NativeCanvasSnapshot, ready: boolean) {
    const work = pending.value
    if (!work || work.canvas !== canvas) return
    if (!ready) initialQueries?.clear()
    pending.value = undefined
    work.resolve(ready)
  }
  function cancel() {
    if (pending.value) finish(pending.value.canvas, false)
    else initialQueries?.clear()
  }
  function progress(canvas: NativeCanvasSnapshot, remaining: number) {
    const work = pending.value
    if (work?.canvas !== canvas) return
    const info = work.progress
    info.queried = Math.max(info.queried, info.total - remaining)
  }
  function render(canvas: NativeCanvasSnapshot, progress: AuthoringProgress) {
    cancel()
    advance(progress, 'query')
    progress.total = canvas.componentData.filter(item => item.component === 'UserView').length
    progress.queried = 0
    return new Promise<boolean>(resolve => {
      pending.value = { canvas, progress, resolve }
    })
  }
  onScopeDispose(cancel)
  return { render, finish, progress, cancel, commit: initialQueries?.commit }
}
