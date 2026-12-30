import type { ChartReading } from './creationReading'
import type { AuthoringRenderBox } from '@/api/visualization/authoringTypes'
import { initialPageQueries } from './initialPageQueries'
import { inject, onScopeDispose, shallowRef } from 'vue'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { CapturePreview } from './nativePreviewScene'
import { advance, type AuthoringProgress } from './authoringProgress'

interface MeasuredPage {
  boxes: AuthoringRenderBox[]
  capture?: CapturePreview
  readings?: ChartReading[]
}

interface PendingPage {
  canvas: NativeCanvasSnapshot
  progress: AuthoringProgress
  resolve: (page?: MeasuredPage) => void
}

/**
 * Keep the page isolated until the native renderer has mounted every component and
 * queried every chart. Only the caller may commit, after rechecking the editor revision.
 */
export function usePageGeneration() {
  const initialQueries = inject(initialPageQueries, undefined)
  const pending = shallowRef<PendingPage>()
  let review: AbortController | undefined

  function finish(
    canvas: NativeCanvasSnapshot,
    ready: boolean,
    boxes: AuthoringRenderBox[] = [],
    capture?: CapturePreview,
    readings?: ChartReading[]
  ) {
    const work = pending.value
    if (!work || work.canvas !== canvas) return
    if (!ready) initialQueries?.clear()
    pending.value = undefined
    work.resolve(ready ? { boxes, capture, readings } : undefined)
  }
  function cancel() {
    review?.abort()
    review = undefined
    if (pending.value) finish(pending.value.canvas, false)
    else initialQueries?.clear()
  }
  function progress(canvas: NativeCanvasSnapshot, remaining: number) {
    const work = pending.value
    if (work?.canvas !== canvas || work.progress.steps.at(-1)?.stage !== 'query') return
    const info = work.progress
    info.queried = Math.max(info.queried, info.total - remaining)
    if (remaining === 0) advance(info, 'measure')
  }
  function render(
    canvas: NativeCanvasSnapshot,
    progress: AuthoringProgress,
    stage: 'query' | 'recheck' | 'restore' = 'query'
  ) {
    cancel()
    review = new AbortController()
    advance(progress, stage)
    progress.total = canvas.componentData.filter(item => item.component === 'UserView').length
    if (stage === 'query') progress.queried = 0
    return new Promise<MeasuredPage | undefined>(resolve => {
      pending.value = { canvas, progress, resolve }
    })
  }
  onScopeDispose(cancel)
  return {
    render,
    finish,
    progress,
    cancel,
    signal: () => review?.signal,
    commit: initialQueries?.commit
  }
}
