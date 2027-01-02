<script setup lang="ts">
import { stripDesignPaint } from './visualDesignFields'
import { computed, nextTick, onBeforeUnmount, onErrorCaptured, onMounted, provide, ref } from 'vue'
import { CanceledError } from 'axios'
import { getData, type ChartQueryResult } from '@/api/chart'
import type { QueryRequest } from '@/config/axios/queryScope'
import type { Chart as G2Chart } from '@antv/g2'
import { categoryPoints, chartReadings } from './creationReading'
import { readingWidths } from './templateAppearance'
import { measurePreview } from './measurePreview'
import { chartDataLoaderKey, chartRenderedKey } from '@/hooks/web/useChartDataLoader'
import { provideQueryScope } from '@/hooks/web/useQueryScope'
import { registerMaterialPreviews } from '@/utils/resourceImages'
import { cloneDeep, isEqual } from 'lodash-es'
import { getCanvasStyle, getShapeItemStyle } from '@/utils/style'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import ComponentWrapper from '@/components/data-visualization/canvas/ComponentWrapper.vue'
import { waitForResourceImages } from '@/utils/resourceImageCache'
import { canvasItems, dashboardLayerItems, isAuthoringDataChart } from './nativeCanvas'
import {
  previewData,
  previewFailed,
  previewProgress,
  previewReady,
  previewRendered,
  previewThumbnail,
  type NativePreviewScene
} from './nativePreviewScene'

// This iframe mounts wrappers without CanvasCore. Share the native per-canvas
// query queue so a new page does not open one independent lane per chart.
provideQueryScope()
const store = dvMainStoreWithOut()
const scene = ref<NativePreviewScene>()
const chartRevision = ref(0)
const renderer = ref<HTMLElement>()
let requestId: number | undefined
let measuredId: number | undefined
let firstRender: MessagePort | undefined
let renderFailed = false
let wrappersReady = false
const awaitingData = new Set<string>()
const plots = new WeakMap<Element, G2Chart>()
provide(chartRenderedKey, (element, chart) => {
  if (scene.value?.reviewKey == null) return
  const wrapper = element.closest('[data-component-id]')
  if (wrapper) plots.set(wrapper, chart)
})

// The recheck reads exactly the original rows. Only fields written by the visual
// repair actions may differ. A new turn, different filters or changed binding requery.
const samples = new Map<string, { binding: object; result: ChartQueryResult }>()
// A cold dataset can require several connections to read field metadata. Let its
// first chart finish before the others join the native queue. Share no result rows.
const firstReads = new Map<string, Promise<boolean>>()
async function loadPageChart(view: ChartObj, request: QueryRequest) {
  const dataset = String(view.tableId)
  const first = firstReads.get(dataset)
  if (first) {
    if (!(await first) || renderFailed || !request.isCurrent()) {
      request.finish()
      throw new CanceledError('Obsolete page preview')
    }
    return getData(view, request)
  }
  const read = getData(view, request)
  firstReads.set(
    dataset,
    read.then(
      result => !result?.code,
      () => false
    )
  )
  return read
}

function bindingOf(view: ChartObj) {
  const binding = cloneDeep(view)
  const { customStyle: style, customAttr: attr } = binding
  stripDesignPaint(binding)
  const ext = style?.yAxisExt?.axisLabel
  if (ext) {
    delete ext.fontSize
    delete ext.rotate
  }
  if (attr?.label) {
    // Reading adjustments only change the native paint. Filters, axes, sorts and data identity stay in the key.
    if (view.type === 'line' || view.type === 'bar-group') {
      delete attr.label.show
      delete attr.label.position
      delete attr.label.labelFormatter
      delete attr.label.seriesLabelFormatter
    }
    if (view.type === 'pie' || view.type === 'pie-donut') delete attr.label.fullDisplay
  }
  return binding
}
let rendering: MutationObserver | undefined

function stopObserving() {
  rendering?.disconnect()
  rendering = undefined
}

function notifyReady() {
  if (requestId === undefined || !wrappersReady || renderFailed || awaitingData.size) return
  const root = renderer.value
  if (scene.value?.waitForChartData && root) {
    // A successful HTTP response precedes the native chart's render callback. Observe the
    // same completion marker used for reports, including charts with an empty result.
    // An intentionally unbound native position displays ChartEmptyInfo.
    // It cannot mask a failure of another chart with an actual query.
    const pendingTemplateSlot = (el: Element) => {
      if (!scene.value?.nativeTemplate) return false
      const views = scene.value.canvas.canvasViewInfo
      const rootId = el.closest('[data-component-id]')?.getAttribute('data-component-id')
      // GroupPreview nests wrappers below the outer preview wrapper.
      const childId = el.closest('[id^="component"]')?.id.slice('component'.length)
      const view = views[childId] || views[rootId]
      return (
        !!view &&
        !view.tableId &&
        !view.xAxis?.length &&
        !view.yAxis?.length &&
        view.type !== 'rich-text'
      )
    }
    const pending = (selector: string) =>
      Array.from(root.querySelectorAll(selector)).some(el => !pendingTemplateSlot(el))
    if (pending('.canvas-content.error-info')) return notifyFailure()
    if (pending('.report-load:not(.report-load-finish)')) {
      if (!rendering) {
        rendering = new MutationObserver(notifyReady)
        rendering.observe(root, { subtree: true, attributes: true, attributeFilter: ['class'] })
      }
      return
    }
  }
  stopObserving()
  wrappersReady = false
  const requested = requestId
  if (root && scene.value?.reviewKey != null) {
    const rowCount = (id: string) => {
      const view = scene.value?.canvas.canvasViewInfo[id]
      const points = categoryPoints(view, samples.get(id)?.result)
      if (!Array.isArray(points)) return
      if (scene.value?.nativeTemplate)
        return view?.type === 'bar-horizontal' ? points.length : undefined
      if (
        !view ||
        !['bar', 'bar-group', 'chart-mix-group', 'bar-horizontal'].includes(view.type) ||
        (view.type === 'bar-horizontal' && (view.xAxis?.[0]?.deType !== 0 || points.length > 12)) ||
        points.length > 128
      )
        return
      const names = points.map(point => point?.field)
      if (names.every(name => typeof name === 'string' && name.length > 0))
        return new Set(names).size
    }
    void measurePreview(root, plots, scene.value.canvas, rowCount)
      .catch(() => [])
      .then(boxes => {
        if (requestId !== requested || renderFailed || !root.isConnected) return
        for (const box of boxes) {
          // Native S2 tables populate tableRow even when the plot series is empty.
          const result = samples.get(box.id)?.result
          const view = scene.value?.canvas.canvasViewInfo[box.id]
          const type = view?.type
          const rows =
            type?.startsWith('table-') || type === 'rich-text'
              ? result?.data?.tableRow
              : type === 'bar' || type === 'bar-horizontal'
              ? categoryPoints(view, result)
              : result?.data?.data
          if (Array.isArray(rows) && !rows.length) box.metrics.empty = 1
        }
        if (boxes.length === root.children.length && boxes.length) measuredId = requestId
        const readings =
          scene.value && boxes.length
            ? chartReadings(
                scene.value.canvas.canvasViewInfo,
                samples,
                boxes,
                scene.value.type === 'dataV'
              )
            : undefined
        if (scene.value?.nativeTemplate && readings) {
          for (const [id, sample] of samples) {
            const view = scene.value.canvas.canvasViewInfo[id]
            const row = sample.result.data?.tableRow?.[0]
            if (view?.type === 'rich-text' && row)
              readings.push({ id, templateWidths: readingWidths(view, row) })
          }
        }
        window.parent.postMessage(
          { type: previewRendered, requestId, boxes, readings },
          location.origin
        )
      })
  } else window.parent.postMessage({ type: previewRendered, requestId }, location.origin)
}

function notifyFailure() {
  if (renderFailed) return
  stopObserving()
  renderFailed = true
  if (window.parent !== window)
    window.parent.postMessage({ type: previewFailed, requestId }, location.origin)
}
// Match the visible, filtered results for unchanged views. New/changed data bindings use native queries.
provide(chartDataLoaderKey, (view, request) => {
  const cache = scene.value?.cachedData
  if (cache && Object.hasOwn(cache, view.id))
    return Promise.resolve({
      ...view,
      data: cloneDeep(cache[view.id]),
      drillFilters: view.drillFilters || []
    })
  const filters = scene.value?.chartFilters?.[String(view.id)]
  const measure = scene.value?.reviewKey != null && awaitingData.has(String(view.id))
  const input = filters || measure ? { ...view } : view
  if (filters) input.chartExtRequest = { ...view.chartExtRequest, ...filters }
  if (measure) delete input.data
  const binding = measure ? bindingOf(input) : undefined
  const sample = binding && samples.get(String(view.id))
  const reuse = sample && isEqual(sample.binding, binding)
  let load: Promise<ChartQueryResult>
  if (reuse) {
    request?.finish()
    // Native G2 renderers draw the response object. Reattach this snapshot's style,
    // otherwise the cached response would quietly paint the original font sizes.
    load = Promise.resolve({
      ...cloneDeep(sample.result),
      customStyle: cloneDeep(input.customStyle),
      customAttr: cloneDeep(input.customAttr)
    })
  } else if (measure && request && input.tableId) {
    load = loadPageChart(input, request)
  } else {
    load = getData(input, request)
  }
  const requested = requestId
  if (requested === undefined) return load
  return load.then(
    result => {
      // Native charts also surface backend failures as resolved nonzero result codes.
      if (requested === requestId && (!request || request.isCurrent())) {
        if (result?.code && result.code !== 0) notifyFailure()
        else if (awaitingData.delete(String(view.id))) {
          if (binding && !reuse)
            samples.set(String(view.id), { binding, result: cloneDeep(result) })
          // Only the initiating editor receives data. Other previews report a count only.
          if (firstRender) {
            try {
              firstRender.postMessage({ view: input, result })
            } catch {
              // Uncloneable plugin results are queried normally on mount.
              firstRender.close()
              firstRender = undefined
            }
          }
          window.parent.postMessage(
            { type: previewProgress, requestId, remaining: awaitingData.size },
            location.origin
          )
          // Let the consumer process its result and Vue patch any local error state first.
          if (!awaitingData.size) {
            window.setTimeout(() => {
              if (requestId === requested) notifyReady()
            }, 0)
          }
        }
      }
      return result
    },
    error => {
      if (requested === requestId && (!request || request.isCurrent())) notifyFailure()
      throw error
    }
  )
})
const items = computed(() => {
  const value = scene.value
  if (!value) return []
  const layer = canvasItems(value.canvas.componentData, value.canvasId) || []
  return (value.type === 'dashboard' ? dashboardLayerItems(layer, value.canvasId) : layer).filter(
    c => c.isShow !== false && c.category !== 'hidden'
  )
})
const position = computed(() => (scene.value?.type === 'dashboard' ? 'canvas' : 'canvasDataV'))
const chartScale = computed(() =>
  scene.value?.type === 'dashboard' ? (store.canvasStyleData.scale || 100) * 1.2 : 100
)
function frame(item: (typeof items.value)[number]) {
  const { cell, type, canvas } = scene.value!
  const dashboard = canvas.canvasStyleData.dashboard
  return {
    ...getShapeItemStyle(item, {
      dvModel: type,
      cellWidth: cell?.width || 0,
      cellHeight: cell?.height || 0,
      curGap: type === 'dashboard' && dashboard?.gap === 'yes' ? dashboard.gapSize : 0,
      showPosition: position.value
    }),
    transform: item.style.rotate ? 'rotate(' + item.style.rotate + 'deg)' : undefined,
    opacity: item.style.opacity
  }
}
async function respondWithThumbnail(
  requested: number,
  original: boolean,
  port?: MessagePort,
  detailId?: string
) {
  if (!port) return
  const root = renderer.value
  const snapshot = scene.value
  const current = () =>
    !renderFailed && root?.isConnected && requested === requestId && snapshot === scene.value
  try {
    if (
      requested == null ||
      measuredId !== requested ||
      snapshot?.reviewKey == null ||
      !root ||
      !current()
    )
      return port.postMessage(undefined)
    measuredId = undefined
    const capture = original
      ? (await import('./originalReviewPreview')).originalReviewPreview
      : (await import('./maskedReviewPreview')).maskedReviewPreview
    if (!current()) return port.postMessage(undefined)
    const pixels = await capture(root, snapshot, plots, original ? detailId : undefined)
    port.postMessage(current() ? pixels : undefined)
  } catch {
    // Unsupported renderer, blocked raster or an obsolete request. Keep the measured text review.
    port.postMessage(undefined)
  } finally {
    port.close()
  }
}

async function receive(event: MessageEvent) {
  if (
    window.parent === window ||
    event.origin !== location.origin ||
    event.source !== window.parent
  )
    return
  if (event.data?.type === previewThumbnail)
    return respondWithThumbnail(
      event.data.requestId,
      event.data.original === true,
      event.ports[0],
      event.data.detailId
    )
  if (event.data?.type !== previewData) return
  const requested: number | undefined = event.data.requestId
  stopObserving()
  measuredId = undefined
  requestId = requested
  renderFailed = false
  wrappersReady = false
  awaitingData.clear()
  firstReads.clear()
  firstRender?.close()
  firstRender = event.ports[0]
  const next: NativePreviewScene = event.data.scene
  if (!next?.canvas || !Array.isArray(next.canvas.componentData)) {
    if (requested !== undefined) notifyFailure()
    return
  }
  try {
    if (next.reviewKey == null || next.reviewKey !== scene.value?.reviewKey) samples.clear()
    loadScene(next)
    // Only the visible layer renders. Hidden charts and other tabs never start
    // a query here. Existing charts can also reuse the editor's filtered rows.
    if (next.waitForChartData) {
      const visible = (item: (typeof items.value)[number]) => {
        if (item.isShow === false || item.category === 'hidden') return
        if (next.nativeTemplate && item.component === 'Group') item.propValue.forEach(visible)
        if (next.nativeTemplate && item.component === 'DeTabs') {
          const tab =
            item.propValue.find(t => t.name === item.editableTabsValue) ?? item.propValue[0]
          tab?.componentData.forEach(visible)
        }
        if (
          (!next.nativeTemplate || next.canvas.canvasViewInfo[item.id]?.tableId) &&
          isAuthoringDataChart(item, next.canvas.canvasViewInfo[item.id]) &&
          !Object.hasOwn(next.cachedData ?? {}, item.id)
        )
          awaitingData.add(String(item.id))
      }
      items.value.forEach(visible)
    }
    if (requested === undefined) return
    await nextTick()
    if (requestId !== requested || renderFailed) return
    // Verify the native wrappers for this exact layer were patched before enabling confirmation.
    const root = renderer.value
    if (
      !root?.isConnected ||
      !canvasItems(next.canvas.componentData, next.canvasId) ||
      root.children.length !== items.value.length ||
      !items.value.every(
        (item, i) => root.children[i].getAttribute('data-component-id') === String(item.id)
      )
    ) {
      notifyFailure()
      return
    }
    // The preview has its own authenticated image cache. Loading a material in
    // the parent editor does not mean the preview has finished decoding it.
    if (next.waitForArtwork) {
      await waitForResourceImages(root)
      if (requestId !== requested || renderFailed || !root.isConnected) return
    }
    wrappersReady = true
    notifyReady()
  } catch (error) {
    if (requested === undefined) throw error
    if (requested === requestId) notifyFailure()
  }
}
function loadScene(next: NativePreviewScene) {
  store.updateCurDvInfo({
    ...store.dvInfo,
    type: next.type,
    name: next.name,
    id: next.resourceId,
    pid: next.parentId,
    materialSourceTemplateId: next.sourceTemplateId,
    materialBundle: next.materialBundle
  })
  registerMaterialPreviews(next.materialBundle)
  store.setEditMode('edit')
  if (next.columns && next.rows) store.pcMatrixCount = { x: next.columns, y: next.rows }
  store.setCanvasStyle(next.canvas.canvasStyleData)
  store.setComponentData(next.canvas.componentData)
  store.setCanvasViewInfo(next.canvas.canvasViewInfo)
  store.setDataPrepareState(true)
  // Native charts refresh styles and bindings through editor events. This isolated renderer receives snapshots.
  // Moving rectangles alone keeps mounted charts and their current data.
  const prior = scene.value
  if (
    next.waitForChartData ||
    !prior ||
    prior.canvasId !== next.canvasId ||
    !isEqual(prior.canvas.canvasStyleData, next.canvas.canvasStyleData) ||
    !isEqual(prior.canvas.canvasViewInfo, next.canvas.canvasViewInfo) ||
    !isEqual(prior.chartFilters, next.chartFilters) ||
    !isEqual(prior.cachedData, next.cachedData)
  )
    chartRevision.value++
  scene.value = next
}
onErrorCaptured(notifyFailure)
onMounted(() => {
  if (window.parent === window) return
  window.addEventListener('message', receive)
  window.parent.postMessage({ type: previewReady }, location.origin)
})
onBeforeUnmount(() => {
  stopObserving()
  firstRender?.close()
  window.removeEventListener('message', receive)
  if (requestId !== undefined) notifyFailure()
  requestId = undefined
})
</script>

<template>
  <div
    v-if="scene"
    ref="renderer"
    class="ai-native-renderer"
    inert
    :style="getCanvasStyle(store.canvasStyleData, scene.canvasId)"
  >
    <ComponentWrapper
      v-for="(item, index) in items"
      :key="item.id + '-' + chartRevision"
      :index="index"
      :config="item"
      :data-component-id="item.id"
      :data-x="item.x"
      :data-y="item.y"
      :data-size-x="item.sizeX"
      :data-size-y="item.sizeY"
      :canvas-id="scene.canvasId"
      :dv-info="store.dvInfo"
      :view-info="store.canvasViewInfo[item.id]"
      :canvas-view-info="store.canvasViewInfo"
      :canvas-style-data="store.canvasStyleData"
      :font-family="store.canvasStyleData.fontFamily"
      :scale="chartScale"
      :show-position="position"
      :cur-style="item.style"
      :style="frame(item)"
    />
  </div>
</template>

<style scoped>
.ai-native-renderer {
  position: relative;
  width: 100vw;
  height: 100vh;
  overflow: hidden;
  background-size: 100% 100% !important;
}

.ai-native-renderer > .wrapper-outer {
  position: absolute;
}
</style>
