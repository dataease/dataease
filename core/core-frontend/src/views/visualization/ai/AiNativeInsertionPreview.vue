<script setup lang="ts">
import type { ChartReading } from './creationReading'
import type { AuthoringRenderBox } from '@/api/visualization/authoringTypes'
import { initialPageQueries } from './initialPageQueries'
import { computed, inject, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useElementSize } from '@vueuse/core'
import { useI18n } from '@/hooks/web/useI18n'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { useFilter } from '@/hooks/web/useFilter'
import { changedQueryFilters } from './authoringQueryEdits'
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
  previewProgress,
  previewReady,
  previewRendered,
  requestThumbnail,
  type CapturePreview,
  type NativePreviewScene
} from './nativePreviewScene'
import router from '@/router'

const props = defineProps<{
  reviewKey?: number
  canvas: NativeCanvasSnapshot
  canvasId: string
  canvasType: AuthoringCanvasType
  grid?: DashboardGrid
  cell?: { width: number; height: number }
  liveIds?: string[]
  existingViewId?: string
  focusId?: string
  fullPage?: boolean
  requireRendered?: boolean
  waitForChartData?: boolean
  waitForArtwork?: boolean
  firstRender?: boolean
}>()
const emit = defineEmits<{
  rendered: [
    canvas: NativeCanvasSnapshot,
    boxes?: AuthoringRenderBox[],
    capture?: CapturePreview,
    readings?: ChartReading[]
  ]
  progress: [canvas: NativeCanvasSnapshot, remaining: number]
  failed: [canvas: NativeCanvasSnapshot]
  unavailable: [canvas: NativeCanvasSnapshot]
}>()
const initialQueries = inject(initialPageQueries, undefined)
const store = dvMainStoreWithOut()
const { t } = useI18n('ai_authoring')
const { t: translate } = useI18n()
const filterError = ref('')
const frame = ref<HTMLIFrameElement>()
const container = ref<HTMLElement>()
const { width } = useElementSize(container)
const ready = ref(false)
const hasRendered = ref(false)
const showScene = computed(() => ready.value && (!props.requireRendered || hasRendered.value))
const failed = ref(false)
const attempt = ref(0)
let sequence = 0
let active: { requestId: number; canvas: NativeCanvasSnapshot } | undefined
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
  if (active && (active.canvas !== props.canvas || !props.requireRendered))
    emit('unavailable', active.canvas)
  active = undefined
  if (props.requireRendered) {
    emit('unavailable', props.canvas)
    if (props.waitForChartData || props.waitForArtwork) hasRendered.value = false
    if (failed.value) {
      retry()
      return
    }
  }
  if (!ready.value || !frame.value?.contentWindow) return
  clearTimeout(readyTimeout)
  const requestId = props.requireRendered ? ++sequence : undefined
  if (requestId !== undefined) active = { requestId, canvas: props.canvas }
  try {
    sendScene(frame.value.contentWindow, requestId)
  } catch (error) {
    if (!props.requireRendered) throw error
    fail()
  }
}
function sendScene(target: Window, requestId?: number) {
  const { componentData, canvasViewInfo, canvasStyleData } = props.canvas
  const chartFilters: NativePreviewScene['chartFilters'] = {}
  const cachedData: NativePreviewScene['cachedData'] = {}
  filterError.value = ''
  try {
    const changedFilters = changedQueryFilters(store, props.canvas, props.canvasType)
    for (const [id, view] of Object.entries(canvasViewInfo)) {
      // A previous query belongs to a specific existing view and dataset. Newly bound views use their own request.
      const source = store.canvasViewInfo[id]
      if (!source?.tableId || String(source.tableId) !== String(view.tableId)) continue
      const cached = store.canvasViewDataInfo[id]
      if (cached != null && !props.liveIds?.includes(id) && !changedFilters.has(id)) {
        cachedData[id] = cached
        continue
      }
      const lastRequest = store.getLastViewRequestInfo(id)
      const request = pick(lastRequest || {}, [
        'filter',
        'linkageFilters',
        'outerParamsFilters',
        'webParamsFilters',
        'drill'
      ])
      // A newly selected or cleared query supersedes only this view's query
      // filter. Keep the editor's linkages, drill and external parameters.
      if (changedFilters.has(id)) request.filter = changedFilters.get(id)
      request.filter ??= useFilter(
        id,
        false,
        props.canvasType === 'dataV' ? 'canvasDataV' : 'canvas'
      ).filter
      chartFilters[id] = request
    }
  } catch (error) {
    if (!(error instanceof FixedTimeError || error instanceof DynamicTimeError)) throw error
    filterError.value = translate(error.key)
    emit('failed', props.canvas)
    active = undefined
    return
  }
  const scene: NativePreviewScene = {
    reviewKey: props.reviewKey,
    waitForChartData: props.waitForChartData || props.waitForArtwork,
    waitForArtwork: props.waitForArtwork,
    nativeTemplate: !!props.canvas.templateAssets,
    canvas: { componentData, canvasViewInfo, canvasStyleData },
    canvasId: props.canvasId,
    chartFilters,
    type: props.canvasType,
    resourceId: store.dvInfo.id ? String(store.dvInfo.id) : undefined,
    name: props.canvas.resource?.name ?? store.dvInfo.name,
    parentId: store.dvInfo.pid ? String(store.dvInfo.pid) : undefined,
    sourceTemplateId: (props.canvas.templateAssets ?? store.dvInfo).materialSourceTemplateId,
    materialBundle: (props.canvas.templateAssets ?? store.dvInfo).materialBundle,
    cachedData,
    cell: props.cell,
    columns: props.grid?.columns,
    rows: store.pcMatrixCount.y
  }
  // The same persisted native data used by Apply crosses into a separate renderer and Pinia store.
  if (requestId !== undefined) waitForFrame()
  const port =
    props.firstRender && props.waitForChartData && requestId !== undefined
      ? initialQueries?.connect(props.canvas)
      : undefined
  target.postMessage(
    { type: previewData, scene: JSON.parse(JSON.stringify(scene)), requestId },
    location.origin,
    port ? [port] : []
  )
}
function receive(event: MessageEvent) {
  if (event.origin !== location.origin || event.source !== frame.value?.contentWindow) return
  const current =
    active && event.data?.requestId === active.requestId && props.canvas === active.canvas
  if (event.data?.type === previewRendered && current && props.requireRendered) {
    clearTimeout(readyTimeout)
    hasRendered.value = true
    const measured = active
    const capture: CapturePreview = async (original, signal, detailId) => {
      const target = frame.value?.contentWindow
      if (!target || active !== measured || props.canvas !== measured.canvas) return
      const image = await requestThumbnail(target, measured.requestId, original, signal, detailId)
      if (active === measured && props.canvas === measured.canvas) return image
    }
    emit(
      'rendered',
      active.canvas,
      event.data.boxes,
      props.reviewKey != null ? capture : undefined,
      props.reviewKey != null ? event.data.readings : undefined
    )
  } else if (event.data?.type === previewProgress && current && props.waitForChartData) {
    const remaining = event.data.remaining
    if (Number.isInteger(remaining) && remaining >= 0) emit('progress', active.canvas, remaining)
  } else if (event.data?.type === previewFailed) {
    if (props.requireRendered ? current : event.data.requestId === undefined) fail()
  } else if (event.data?.type === previewReady) {
    clearTimeout(readyTimeout)
    failed.value = false
    hasRendered.value = false
    ready.value = true
    send()
  }
}
function fail() {
  active = undefined
  if (props.requireRendered) emit('unavailable', props.canvas)
  clearTimeout(readyTimeout)
  failed.value = true
  ready.value = false
  emit('failed', props.canvas)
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
  if (props.firstRender) initialQueries?.discard(props.canvas)
  active = undefined
  if (props.requireRendered) emit('unavailable', props.canvas)
  clearTimeout(readyTimeout)
  window.removeEventListener('message', receive)
})
watch(
  [
    () => props.canvas,
    () => props.canvasId,
    () => props.canvasType,
    () => props.requireRendered,
    () => props.waitForChartData,
    () => props.waitForArtwork,
    () => props.grid?.columns,
    () => props.cell?.width,
    () => props.cell?.height,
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
    <p v-else-if="filterError" role="status">{{ filterError }}</p>
    <div
      v-show="!filterError && !failed"
      class="preview-stage"
      :style="{ aspectRatio: Math.max(1, sceneSize.width) + ' / ' + Math.max(1, sceneSize.height) }"
    >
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
          visibility: showScene ? 'visible' : 'hidden',
          width: sceneSize.width + 'px',
          height: sceneSize.height + 'px',
          transform: 'scale(' + scale + ')'
        }"
      />
      <slot v-if="!showScene" name="loading" :scale="scale">
        <p role="status">{{ t('editor.loading_preview') }}</p>
      </slot>
    </div>
  </div>
</template>

<style scoped>
.native-insertion-preview {
  position: relative;
  max-height: 360px;
  overflow: auto;

  /* Crossing max-height must not change the width used to scale the canvas. */
  scrollbar-gutter: stable;
  border: 1px solid var(--line);
  border-radius: 4px;
}

.preview-stage {
  position: relative;
  overflow: hidden;
}

.preview-stage > p {
  position: absolute;
  inset: 0 0 auto;
}

.native-insertion-preview iframe {
  position: absolute;
  pointer-events: none;
  border: 0;
  inset: 0;
  transform-origin: top left;
}
</style>
