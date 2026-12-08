<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useElementSize } from '@vueuse/core'
import { useI18n } from '@/hooks/web/useI18n'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { useFilter } from '@/hooks/web/useFilter'
import { DynamicTimeError } from '@/custom-component/v-query/dynamic-default-time'
import { FixedTimeError } from '@/custom-component/v-query/fixed-time-value'
import { pick } from 'lodash-es'
import {
  canvasDesignBounds,
  canvasItems,
  dashboardLayerItems,
  type NativeCanvasSnapshot
} from './nativeCanvas'
import type { AuthoringCanvasType, DashboardGrid } from '@/api/visualization/authoringTypes'
import {
  previewData,
  previewFailed,
  previewReady,
  type NativePreviewScene
} from './nativePreviewScene'
import router from '@/router'

const props = defineProps<{
  canvas: NativeCanvasSnapshot
  canvasId: string
  canvasType: AuthoringCanvasType
  grid?: DashboardGrid
  cell?: { width: number; height: number }
  liveIds?: string[]
  existingViewId?: string
  focusId?: string
  fullPage?: boolean
}>()
const store = dvMainStoreWithOut()
const { t } = useI18n('ai_authoring')
const { t: translate } = useI18n()
const filterError = ref('')
const frame = ref<HTMLIFrameElement>()
const container = ref<HTMLElement>()
const { width } = useElementSize(container)
const ready = ref(false)
const failed = ref(false)
const attempt = ref(0)
let readyTimeout: ReturnType<typeof setTimeout>
const src = router.resolve({ name: 'ai-authoring-preview' }).href
const viewportHeight = ref(0)
watch(
  [() => props.fullPage && !!props.grid && !!props.cell, () => props.canvasId],
  ([enabled], _, onCleanup) => {
    const viewport = enabled ? document.getElementById('edit-' + props.canvasId) : null
    viewportHeight.value = viewport?.clientHeight || 0
    if (!viewport) return
    const observer = new ResizeObserver(() => {
      viewportHeight.value = viewport.clientHeight
    })
    observer.observe(viewport)
    onCleanup(() => observer.disconnect())
  },
  { immediate: true, flush: 'post' }
)
const sceneSize = computed(() => {
  if (!props.grid || !props.cell) return canvasDesignBounds(props.canvas, props.canvasId)
  const items = dashboardLayerItems(
    canvasItems(props.canvas.componentData, props.canvasId) || [],
    props.canvasId
  )
  return {
    width: props.cell.width * props.grid.columns,
    height: Math.max(
      props.cell.height * Math.max(1, ...items.map(c => c.y + c.sizeY - 1)),
      props.fullPage
        ? viewportHeight.value || canvasDesignBounds(props.canvas, props.canvasId).height
        : 0
    )
  }
})
const scale = computed(() => width.value / Math.max(1, sceneSize.value.width))
function send() {
  if (!ready.value || !frame.value?.contentWindow) return
  const { componentData, canvasViewInfo, canvasStyleData } = props.canvas
  const chartFilters: NativePreviewScene['chartFilters'] = {}
  const cachedData: NativePreviewScene['cachedData'] = {}
  filterError.value = ''
  for (const [id, view] of Object.entries(canvasViewInfo)) {
    // A previous query belongs to a specific existing view and dataset. Newly bound views use their own request.
    const source = store.canvasViewInfo[id]
    if (!source?.tableId || String(source.tableId) !== String(view.tableId)) continue
    const cached = store.canvasViewDataInfo[id]
    if (cached != null && !props.liveIds?.includes(id)) {
      cachedData[id] = cached
      continue
    }
    const active = store.getLastViewRequestInfo(id)
    try {
      const request = pick(active || {}, [
        'filter',
        'linkageFilters',
        'outerParamsFilters',
        'webParamsFilters',
        'drill'
      ])
      request.filter ??= useFilter(
        id,
        false,
        props.canvasType === 'dataV' ? 'canvasDataV' : 'canvas'
      ).filter
      chartFilters[id] = request
    } catch (error) {
      if (!(error instanceof FixedTimeError || error instanceof DynamicTimeError)) throw error
      filterError.value = translate(error.key)
      return
    }
  }
  const scene: NativePreviewScene = {
    canvas: { componentData, canvasViewInfo, canvasStyleData },
    canvasId: props.canvasId,
    chartFilters,
    type: props.canvasType,
    resourceId: store.dvInfo.id ? String(store.dvInfo.id) : undefined,
    name: props.canvas.resource?.name ?? store.dvInfo.name,
    parentId: store.dvInfo.pid ? String(store.dvInfo.pid) : undefined,
    sourceTemplateId: store.dvInfo.materialSourceTemplateId,
    materialBundle: store.dvInfo.materialBundle,
    cachedData,
    cell: props.cell,
    columns: props.grid?.columns,
    rows: store.pcMatrixCount.y
  }
  // The same persisted native data used by Apply crosses into a separate renderer and Pinia store.
  frame.value.contentWindow.postMessage(
    { type: previewData, scene: JSON.parse(JSON.stringify(scene)) },
    location.origin
  )
}
function receive(event: MessageEvent) {
  if (event.origin !== location.origin || event.source !== frame.value?.contentWindow) return
  if (event.data?.type === previewFailed) {
    fail()
  } else if (event.data?.type === previewReady) {
    clearTimeout(readyTimeout)
    failed.value = false
    ready.value = true
    send()
  }
}
function fail() {
  clearTimeout(readyTimeout)
  failed.value = true
  ready.value = false
}
function waitForFrame() {
  clearTimeout(readyTimeout)
  readyTimeout = setTimeout(fail, 30000)
}
function retry() {
  failed.value = false
  ready.value = false
  attempt.value++
  waitForFrame()
}
onMounted(() => {
  window.addEventListener('message', receive)
  waitForFrame()
})
onBeforeUnmount(() => {
  clearTimeout(readyTimeout)
  window.removeEventListener('message', receive)
})
watch(
  [
    () => props.canvas,
    () => props.canvasId,
    () => props.canvasType,
    () => props.grid,
    () => props.cell,
    () => props.existingViewId,
    () => props.liveIds?.join(',')
  ],
  send,
  { flush: 'post' }
)
watch(
  [ready, scale, () => props.focusId],
  () => {
    const element = container.value
    if (!ready.value || !element || !props.focusId || !scale.value) return
    const item = canvasItems(props.canvas.componentData, props.canvasId)?.find(
      c => String(c.id) === props.focusId
    )
    if (!item) return
    const y = props.cell && props.grid ? (item.y - 1) * props.cell.height : item.style.top
    const top = y * scale.value
    if (top >= element.scrollTop + element.clientHeight || top < element.scrollTop)
      element.scrollTop = top
  },
  { flush: 'post' }
)
</script>

<template>
  <div ref="container" class="dashboard-layout-preview native-insertion-preview">
    <p v-if="failed" role="status">
      {{ translate('ai_service.load_failed') }}
      <button type="button" @click="retry">{{ t('retry') }}</button>
    </p>
    <p v-else-if="!ready" role="status">{{ t('editor.loading') }}</p>
    <p v-if="filterError" role="status">{{ filterError }}</p>
    <div v-show="!filterError && !failed" :style="{ height: sceneSize.height * scale + 'px' }">
      <iframe
        :key="attempt"
        ref="frame"
        :src="src"
        :title="t('editor.change_preview')"
        @error="fail"
        tabindex="-1"
        inert
        sandbox="allow-scripts allow-same-origin"
        :style="{
          width: sceneSize.width + 'px',
          height: sceneSize.height + 'px',
          transform: 'scale(' + scale + ')'
        }"
      />
    </div>
  </div>
</template>

<style scoped>
.native-insertion-preview {
  position: relative;
  max-height: 360px;
  overflow: auto;
  border: 1px solid var(--line);
  border-radius: 4px;
}

.native-insertion-preview > div {
  position: relative;
  overflow: hidden;
}

.native-insertion-preview iframe {
  position: absolute;
  pointer-events: none;
  border: 0;
  inset: 0;
  transform-origin: top left;
}
</style>
