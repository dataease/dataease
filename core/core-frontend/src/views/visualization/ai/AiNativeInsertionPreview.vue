<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useElementSize } from '@vueuse/core'
import { useI18n } from '@/hooks/web/useI18n'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import {
  canvasDesignBounds,
  canvasItems,
  dashboardLayerItems,
  type NativeCanvasSnapshot
} from './nativeCanvas'
import type { AuthoringCanvasType, DashboardGrid } from '@/api/visualization/authoringTypes'
import { previewData, previewReady, type NativePreviewScene } from './nativePreviewScene'
import router from '@/router'

const props = defineProps<{
  canvas: NativeCanvasSnapshot
  canvasId: string
  canvasType: AuthoringCanvasType
  grid?: DashboardGrid
  cell?: { width: number; height: number }
  liveIds?: string[]
  focusId?: string
}>()
const store = dvMainStoreWithOut()
const { t } = useI18n('ai_authoring')
const frame = ref<HTMLIFrameElement>()
const container = ref<HTMLElement>()
const { width } = useElementSize(container)
const ready = ref(false)
const src = router.resolve({ name: 'ai-authoring-preview' }).href
const sceneSize = computed(() => {
  if (!props.grid || !props.cell) return canvasDesignBounds(props.canvas, props.canvasId)
  const items = dashboardLayerItems(
    canvasItems(props.canvas.componentData, props.canvasId) || [],
    props.canvasId
  )
  return {
    width: props.cell.width * props.grid.columns,
    height: props.cell.height * Math.max(1, ...items.map(c => c.y + c.sizeY - 1))
  }
})
const scale = computed(() => width.value / Math.max(1, sceneSize.value.width))
function send() {
  if (!ready.value || !frame.value?.contentWindow) return
  const { componentData, canvasViewInfo, canvasStyleData } = props.canvas
  const scene: NativePreviewScene = {
    canvas: { componentData, canvasViewInfo, canvasStyleData },
    canvasId: props.canvasId,
    type: props.canvasType,
    resourceId: store.dvInfo.id ? String(store.dvInfo.id) : undefined,
    name: props.canvas.resource?.name ?? store.dvInfo.name,
    parentId: store.dvInfo.pid ? String(store.dvInfo.pid) : undefined,
    sourceTemplateId: store.dvInfo.materialSourceTemplateId,
    materialBundle: store.dvInfo.materialBundle,
    cachedData: Object.fromEntries(
      Object.entries(store.canvasViewDataInfo).filter(
        ([id]) => Object.hasOwn(canvasViewInfo, id) && !props.liveIds?.includes(id)
      )
    ) as Record<string, Chart['data']>,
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
  if (
    event.origin !== location.origin ||
    event.source !== frame.value?.contentWindow ||
    event.data?.type !== previewReady
  )
    return
  ready.value = true
  send()
}
onMounted(() => window.addEventListener('message', receive))
onBeforeUnmount(() => window.removeEventListener('message', receive))
watch(() => props.canvas, send)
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
    <p v-if="!ready" role="status">{{ t('editor.loading') }}</p>
    <div :style="{ height: sceneSize.height * scale + 'px' }">
      <iframe
        ref="frame"
        :src="src"
        :title="t('editor.change_preview')"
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
