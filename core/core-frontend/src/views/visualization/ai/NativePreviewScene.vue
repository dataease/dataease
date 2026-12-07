<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, provide, ref } from 'vue'
import { getData } from '@/api/chart'
import { chartDataLoaderKey } from '@/hooks/web/useChartDataLoader'
import { registerMaterialPreviews } from '@/utils/resourceImages'
import { cloneDeep } from 'lodash-es'
import { getCanvasStyle, getShapeItemStyle } from '@/utils/style'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import ComponentWrapper from '@/components/data-visualization/canvas/ComponentWrapper.vue'
import { canvasItems, dashboardLayerItems } from './nativeCanvas'
import { previewData, previewReady, type NativePreviewScene } from './nativePreviewScene'

const store = dvMainStoreWithOut()
const scene = ref<NativePreviewScene>()
// Match the visible, filtered results for unchanged views. New/changed data bindings use native queries.
provide(chartDataLoaderKey, (view, request) => {
  const cache = scene.value?.cachedData
  if (cache && Object.hasOwn(cache, view.id))
    return Promise.resolve({
      ...view,
      data: cloneDeep(cache[view.id]),
      drillFilters: view.drillFilters || []
    })
  return getData(view, request)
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
function receive(event: MessageEvent) {
  if (
    window.parent === window ||
    event.origin !== location.origin ||
    event.source !== window.parent ||
    event.data?.type !== previewData
  )
    return
  const next: NativePreviewScene = event.data.scene
  if (!next?.canvas || !Array.isArray(next.canvas.componentData)) return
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
  scene.value = next
}
onMounted(() => {
  if (window.parent === window) return
  window.addEventListener('message', receive)
  window.parent.postMessage({ type: previewReady }, location.origin)
})
onBeforeUnmount(() => window.removeEventListener('message', receive))
</script>

<template>
  <div
    v-if="scene"
    class="ai-native-renderer"
    inert
    :style="getCanvasStyle(store.canvasStyleData, scene.canvasId)"
  >
    <ComponentWrapper
      v-for="(item, index) in items"
      :key="item.id"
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
