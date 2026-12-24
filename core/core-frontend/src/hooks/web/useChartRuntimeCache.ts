import {
  inject,
  onBeforeUnmount,
  provide,
  ref,
  shallowReactive,
  watch,
  type InjectionKey
} from 'vue'
import type { SpreadSheet } from '@antv/s2'
import type { JumpQuerySelections } from '@/hooks/web/useFilter'
import { cloneDeep } from 'lodash-es'

export interface CanvasIdentity {
  id: string
  type: string
  name?: string
}
const canvasContextKey: InjectionKey<() => CanvasRuntime> = Symbol('canvas-runtime-context')
const previewVisibilityKey: InjectionKey<() => boolean> = Symbol('preview-visibility')

export interface ChartRuntimeSnapshot {
  canvasInfo?: CanvasIdentity
  view?: Chart
  data?: Partial<Chart['data']>
  request?: Chart['chartExtRequest']
  instance?: SpreadSheet
}
export interface ChartRuntimeCache extends ChartRuntimeSnapshot {
  id: string
  jumpSelections?: JumpQuerySelections
  originData?: Partial<Chart['data']>
  pureData?: Partial<Chart['data']>
  pageInfo?: { currentPage: number; pageSize: number; total?: number }
  reading?: {
    viewId: string
    title: string
    chartExtRequest: Chart['chartExtRequest']
    version: number
  }
  beginReading: () => void
  finishReading: (view: Chart) => void
  readonly readingVisible: boolean
  readonly legacy: boolean
  readonly publishToStore: boolean
  setDetails: (response: Partial<Chart>) => void
  snapshot: () => ChartRuntimeSnapshot | undefined
}
const key: InjectionKey<ChartRuntimeCache | undefined> = Symbol('chart-runtime')
const runtimes = new Map<string, ChartRuntimeCache>()
let sequence = 0
const readingRevision = ref(0)
const readableTypes = new Set([
  'bar',
  'bar-group',
  'bar-horizontal',
  'line',
  'pie',
  'indicator',
  'table-normal',
  'chart-mix-group',
  'chart-mix-dual-line'
])

export const useChartRuntimeCache = () => inject(key, undefined)

/** A nested preview creates its own runtime even when it renders the same view ID. */
export const isolateChartRuntime = () => provide(key, undefined)

export const provideChartRuntimeCache = (
  getView: () => Chart | undefined,
  getPosition: () => string,
  getCanvasInfo?: () => CanvasIdentity
) => {
  const canvasContext = inject(canvasContextKey, undefined)
  const previewVisible = inject(previewVisibilityKey, undefined)
  const parent = useChartRuntimeCache()
  if (parent && getView()?.id && parent.view?.id === getView()?.id) return parent
  const cache: ChartRuntimeCache = shallowReactive<ChartRuntimeCache>({
    id: `chart-runtime-${++sequence}`,
    get canvasInfo() {
      return getCanvasInfo?.() || canvasContext?.().dvInfo
    },
    get view() {
      return getView()
    },
    get readingVisible() {
      return previewVisible?.() ?? true
    },
    get legacy() {
      const view = getView()
      return !!(view?.isPlugin || (typeof view?.plugin === 'object' && view.plugin?.isPlugin))
    },
    get publishToStore() {
      return ['canvas', 'canvasDataV', 'edit'].includes(getPosition())
    },
    request: getView()?.chartExtRequest,
    beginReading() {
      if (cache.reading) {
        cache.reading = undefined
        readingRevision.value++
      }
    },
    finishReading(view) {
      if (
        getPosition() !== 'preview' ||
        !cache.canvasInfo?.id ||
        cache.legacy ||
        !readableTypes.has(view.type) ||
        view.calParams?.length ||
        !view.yAxis?.length
      )
        return
      const request = view.chartExtRequest || {}
      cache.reading = {
        viewId: String(view.id),
        title: view.title || view.name,
        chartExtRequest: cloneDeep(request),
        version: ++readingRevision.value
      }
    },
    setDetails(response) {
      cache.data = response.data
      // 保留本实例的数据集参数，预览不能写入另一个画布的图表配置。
      const view = cache.view
      if (view && response.calParams) {
        const values = new Map((view.calParams || []).map(param => [param.id, param.value]))
        view.calParams = response.calParams.map(param => ({
          ...param,
          value: values.has(param.id) ? values.get(param.id) : param.value
        }))
      }
    },
    snapshot: (): ChartRuntimeSnapshot | undefined =>
      cache.legacy
        ? undefined
        : {
            canvasInfo: cloneDeep(cache.canvasInfo),
            view: cloneDeep(cache.view),
            data: cloneDeep(cache.data),
            request: cloneDeep(cache.request),
            instance: cache.instance
          }
  })
  runtimes.set(cache.id, cache)
  provide(key, cache)
  const reset = () => {
    cache.beginReading()
    cache.data = undefined
    cache.originData = undefined
    cache.pureData = undefined
    cache.request = getView()?.chartExtRequest
    cache.jumpSelections = undefined
    cache.instance = undefined
    cache.pageInfo = undefined
  }
  watch(() => getView()?.id, reset, { flush: 'sync' })
  onBeforeUnmount(() => {
    runtimes.delete(cache.id)
    reset()
  })
  return cache
}

export const collectChartRuntimeCaches = (root: HTMLElement) => {
  const ids = new Set<string>()
  if (root.dataset.chartRuntime) ids.add(root.dataset.chartRuntime)
  root.querySelectorAll<HTMLElement>('[data-chart-runtime]').forEach(element => {
    if (element.dataset.chartRuntime) ids.add(element.dataset.chartRuntime)
  })
  return [...ids].map(id => runtimes.get(id)).filter((cache): cache is ChartRuntimeCache => !!cache)
}

/** Only successful visible chart queries from this mounted instance of the published canvas. */
export function readingCharts(root: HTMLElement | undefined, resourceId: string) {
  void readingRevision.value
  if (!root) return []
  const ids = new Set<string>()
  root.querySelectorAll<HTMLElement>('[data-chart-runtime]').forEach(el => {
    if (el.dataset.chartRuntime && el.getClientRects().length) ids.add(el.dataset.chartRuntime)
  })
  const seen = new Set<string>()
  return [...ids].flatMap(id => {
    const cache = runtimes.get(id)
    if (
      String(cache?.canvasInfo?.id) !== resourceId ||
      !cache?.reading ||
      !cache.readingVisible ||
      seen.has(cache.reading.viewId)
    )
      return []
    seen.add(cache.reading.viewId)
    return [cache.reading]
  })
}

export interface CanvasRuntime {
  componentData: object
  canvasStyleData: { screenAdaptor?: string; popupAvailable?: boolean }
  canvasViewInfo: Record<string, Chart>
  dvInfo: CanvasIdentity
}
export const useCanvasRuntime = () => inject(canvasContextKey, undefined)

const canvases = new Map<string, () => CanvasRuntime>()
export const registerCanvasRuntime = (
  getCanvas: () => CanvasRuntime,
  inheritContext = false,
  visible?: () => boolean
) => {
  const parentVisible = inject(previewVisibilityKey, undefined)
  if (visible) provide(previewVisibilityKey, () => (parentVisible?.() ?? true) && visible())
  const id = `canvas-runtime-${++sequence}`
  canvases.set(id, getCanvas)
  if (!inheritContext || !useCanvasRuntime()) provide(canvasContextKey, getCanvas)
  onBeforeUnmount(() => canvases.delete(id))
  return id
}
export const getCanvasRuntime = (root: HTMLElement) => {
  const id = root.dataset.canvasRuntime
  return id ? canvases.get(id)?.() : undefined
}
