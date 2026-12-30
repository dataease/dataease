import { computed, inject, shallowRef, type InjectionKey, type Ref } from 'vue'
import type { ChartRuntimeCache } from './useChartRuntimeCache'
import { useI18n } from '@/hooks/web/useI18n'
import type { QueryRequest } from '@/config/axios/queryScope'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { getData } from '@/api/chart'
import type { Chart as G2Chart } from '@antv/g2'

/** Scoped to a mounted renderer. Existing charts always use the native chart service. */
export const chartDataLoaderKey: InjectionKey<typeof getData> = Symbol('chart-data-loader')
export const useChartDataLoader = () => inject(chartDataLoaderKey, getData)
export const chartRenderedKey: InjectionKey<(element: HTMLElement, chart: G2Chart) => void> =
  Symbol('chart-rendered')
export const chartQueryRetryKey: InjectionKey<Readonly<Ref<boolean>>> = Symbol('chart-query-retry')

export function useChartQueryFailure(runtime: ChartRuntimeCache, getPosition: () => string) {
  const { t } = useI18n()
  const authoringDraft = inject(chartQueryRetryKey, undefined)
  const canRetry = computed(() => {
    const position = getPosition()
    return (
      position === 'ai-preview' ||
      (!!authoringDraft?.value && ['canvas', 'canvasDataV', 'edit'].includes(position))
    )
  })
  type Rerun = () => Promise<unknown> | void
  const failed = shallowRef<{
    request: QueryRequest
    message: string
    messageKey?: string
    rerun: Rerun
  }>()
  const pendingRetry = shallowRef<Promise<unknown>>()
  const clear = () => {
    failed.value = undefined
    pendingRetry.value = undefined
  }
  function capture(
    request: QueryRequest,
    message: string | undefined,
    rerun: Rerun,
    messageKey?: string
  ) {
    if (!request.isCurrent()) return
    failed.value = { request, message: message || t('chart.chart_error_tips'), messageKey, rerun }
    runtime.beginReading?.()
    runtime.data = undefined
    runtime.originData = undefined
    runtime.pureData = undefined
    if (runtime.publishToStore && runtime.view?.id) {
      const id = runtime.view.id
      const store = dvMainStoreWithOut()
      delete store.canvasViewDataInfo[id]
      delete store.canvasViewOriginDataInfo[id]
      delete store.pureCanvasViewDataInfo[id]
    }
  }
  async function retry() {
    if (!canRetry.value) return
    const last = failed.value
    clear()
    if (!last?.request.isCurrent()) return
    const task = Promise.resolve(last.rerun())
    pendingRetry.value = task
    try {
      await task
    } finally {
      if (pendingRetry.value === task) pendingRetry.value = undefined
    }
  }
  return {
    retrying: computed(() => !!pendingRetry.value),
    isError: computed(() => !!failed.value),
    messageKey: computed(() => failed.value?.messageKey),
    errMsg: computed(() => failed.value?.message || ''),
    clear,
    capture,
    retry: computed(() => (canRetry.value ? retry : undefined))
  }
}
