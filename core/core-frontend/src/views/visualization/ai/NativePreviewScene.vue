<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onErrorCaptured, onMounted, provide, ref } from 'vue'
import { getData } from '@/api/chart'
import { chartDataLoaderKey } from '@/hooks/web/useChartDataLoader'
import { registerMaterialPreviews } from '@/utils/resourceImages'
import { cloneDeep, isEqual } from 'lodash-es'
import { getCanvasStyle, getShapeItemStyle } from '@/utils/style'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import ComponentWrapper from '@/components/data-visualization/canvas/ComponentWrapper.vue'
import { canvasItems, dashboardLayerItems } from './nativeCanvas'
import {
  previewData,
  previewFailed,
  previewProgress,
  previewReady,
  previewRendered,
  type NativePreviewScene
} from './nativePreviewScene'

const store = dvMainStoreWithOut()
const scene = ref<NativePreviewScene>()
const chartRevision = ref(0)
const renderer = ref<HTMLElement>()
let requestId: number | undefined
let firstRender: MessagePort | undefined
let renderFailed = false
let wrappersReady = false
const awaitingData = new Set<string>()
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
    if (root.querySelector('.canvas-content.error-info')) return notifyFailure()
    if (root.querySelector('.report-load:not(.report-load-finish)')) {
      if (!rendering) {
        rendering = new MutationObserver(notifyReady)
        rendering.observe(root, { subtree: true, attributes: true, attributeFilter: ['class'] })
      }
      return
    }
  }
  stopObserving()
  wrappersReady = false
  window.parent.postMessage({ type: previewRendered, requestId }, location.origin)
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
  const input = filters
    ? { ...view, chartExtRequest: { ...view.chartExtRequest, ...filters } }
    : view
  const load = getData(input, request)
  const requested = requestId
  if (requested === undefined) return load
  return load.then(
    result => {
      // Native charts also surface backend failures as resolved nonzero result codes.
      if (requested === requestId && (!request || request.isCurrent())) {
        if (result?.code && result.code !== 0) notifyFailure()
        else if (awaitingData.delete(String(view.id))) {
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
async function receive(event: MessageEvent) {
  if (
    window.parent === window ||
    event.origin !== location.origin ||
    event.source !== window.parent ||
    event.data?.type !== previewData
  )
    return
  const requested: number | undefined = event.data.requestId
  stopObserving()
  requestId = requested
  renderFailed = false
  wrappersReady = false
  awaitingData.clear()
  firstRender?.close()
  firstRender = event.ports[0]
  const next: NativePreviewScene = event.data.scene
  if (!next?.canvas || !Array.isArray(next.canvas.componentData)) {
    if (requested !== undefined) notifyFailure()
    return
  }
  try {
    // New whole pages need a successful native query for each bound chart. The
    // query bar itself is a control and has no chart query of its own.
    if (next.waitForChartData) {
      for (const item of next.canvas.componentData) {
        if (item.component === 'UserView' && !Object.hasOwn(next.cachedData ?? {}, item.id))
          awaitingData.add(String(item.id))
      }
    }
    loadScene(next)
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
}

.ai-native-renderer > .wrapper-outer {
  position: absolute;
}
</style>
