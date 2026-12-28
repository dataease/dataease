<script setup lang="ts">
import type {
  AuthoringCanvasType,
  AuthoringRenderBox,
  DashboardGrid
} from '@/api/visualization/authoringTypes'
import { computed, onMounted, ref } from 'vue'
import { getShapeItemStyle } from '@/utils/style'
import { useI18n } from '@/hooks/web/useI18n'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { ChartReading } from './creationReading'
import type { CapturePreview } from './nativePreviewScene'
import AssistantMark from '@/assets/svg/icon_ai_filled.svg'
import AiNativeInsertionPreview from './AiNativeInsertionPreview.vue'

const props = defineProps<{
  canvasType: AuthoringCanvasType
  centerScreen?: boolean
  reviewKey?: number
  canvas?: NativeCanvasSnapshot
  grid?: DashboardGrid
  cell?: { width: number; height: number }
}>()
const emit = defineEmits<{
  progress: [canvas: NativeCanvasSnapshot, remaining: number]
  rendered: [
    canvas: NativeCanvasSnapshot,
    boxes?: AuthoringRenderBox[],
    capture?: CapturePreview,
    readings?: ChartReading[]
  ]
  failed: [canvas: NativeCanvasSnapshot]
}>()
const { t } = useI18n('ai_authoring')

const screen = computed(() => props.canvasType === 'dataV')
const loading = computed(() => t(screen.value ? 'chat.generatingScreen' : 'chat.generating'))
const stage = ref<HTMLElement>()
const centerOffset = ref(0)
onMounted(() => {
  // A new screen will be centered in the visible viewport. An existing screen
  // keeps its scroll position, so use the editor's current center in that case.
  const host = stage.value?.parentElement
  if (!screen.value || !host) return
  const target = host
    .querySelector(props.centerScreen ? ':scope > .content' : ':scope > .content .editor-main')
    ?.getBoundingClientRect()
  if (!target) return
  const bounds = host.getBoundingClientRect()
  centerOffset.value = target.top + target.height / 2 - (bounds.top + bounds.height / 2)
})
const stageStyle = computed(() => {
  const style = props.canvas?.canvasStyleData
  if (!screen.value || !style) return
  const space = Math.max(0, ((stage.value?.clientHeight ?? 0) - style.height * style.tScale) / 2)
  return {
    width: style.width * style.tScale + 'px',
    top: Math.abs(centerOffset.value) < space ? centerOffset.value + 'px' : undefined
  }
})

// Match the isolated renderer: dashboard grid cells or screen design pixels.
const tiles = computed(() => {
  const { canvas, cell } = props
  if (!canvas || (!screen.value && !cell)) return []
  const dashboard = canvas.canvasStyleData.dashboard
  return canvas.componentData.map(item => ({
    id: item.id,
    title: canvas.canvasViewInfo[item.id]?.title || item.name,
    style: getShapeItemStyle(item, {
      dvModel: props.canvasType,
      showPosition: screen.value ? 'canvasDataV' : 'canvas',
      cellWidth: cell?.width ?? 0,
      cellHeight: cell?.height ?? 0,
      curGap: !screen.value && dashboard?.gap === 'yes' ? dashboard.gapSize : 0
    })
  }))
})
</script>

<template>
  <div
    ref="stage"
    class="page-generation"
    :class="{ screen }"
    :aria-label="loading"
    aria-busy="true"
  >
    <AiNativeInsertionPreview
      v-if="canvas && (screen || (grid && cell))"
      :style="stageStyle"
      class="page-stage"
      full-page
      require-rendered
      wait-for-chart-data
      first-render
      :review-key="reviewKey"
      :canvas="canvas"
      :canvas-type="canvasType"
      canvas-id="canvas-main"
      :grid="grid"
      :cell="cell"
      @progress="(page, count) => emit('progress', page, count)"
      @rendered="
        (page, boxes, capture, readings) => emit('rendered', page, boxes, capture, readings)
      "
      @failed="page => emit('failed', page)"
    >
      <template #loading="{ scale }">
        <div class="tile-layer" :style="{ transform: 'scale(' + scale + ')' }" aria-hidden="true">
          <div v-for="tile in tiles" :key="tile.id" class="tile" :style="tile.style">
            <div class="tile-content">
              <span>{{ tile.title }}</span>
              <div class="skeleton"></div>
            </div>
          </div>
        </div>
      </template>
    </AiNativeInsertionPreview>
    <div v-else class="building" role="status">
      <AssistantMark aria-hidden="true" />
      <span>{{ loading }}</span>
    </div>
  </div>
</template>

<style scoped lang="less">
.page-generation {
  position: absolute;
  z-index: 10;
  inset: 0;
  background: #f5f6f7;
  overflow: hidden;

  &.screen {
    display: flex;
    align-items: center;
    justify-content: center;
    background: #333;
    --stage-muted: #a6a6a6;
    --stage-card: #1f1f1f;
    --stage-title: #ebebeb;
    --skeleton-base: #282828;
    --skeleton-light: #383838;
  }
}

.building {
  position: absolute;
  inset: 0 0 12%;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  gap: 12px;
  color: var(--stage-muted, #646a73);
  font-size: 14px;
  line-height: 22px;

  svg {
    width: 48px;
    height: 48px;
    animation: breathe 1.6s ease-in-out infinite;
  }
}

.page-generation .page-stage {
  max-width: 100%;
  max-height: 100%;
  scrollbar-gutter: auto;
  border: none;
  border-radius: 0;
}

.tile-layer {
  position: absolute;
  inset: 0;
  transform-origin: top left;
}

.tile {
  position: absolute;
  box-sizing: border-box;
}

.tile-content {
  box-sizing: border-box;
  height: 100%;
  background: var(--stage-card, white);
  border-radius: 12px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 16px;
  overflow: hidden;

  span {
    flex: none;
    color: var(--stage-title, #1f2329);
    font-weight: 500;
    font-size: 16px;
    line-height: 24px;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
}

.skeleton {
  flex: 1;
  border-radius: 6px;
  background: linear-gradient(
    100deg,
    var(--skeleton-base, #eeeff0) 25%,
    var(--skeleton-light, #f6f7f8) 45%,
    var(--skeleton-base, #eeeff0) 65%
  );
  background-size: 220% 100%;
  animation: loading 1.8s ease-in-out infinite;
}

@keyframes loading {
  from {
    background-position: 100% 0;
  }
  to {
    background-position: -100% 0;
  }
}

@keyframes breathe {
  0%,
  100% {
    opacity: 0.66;
    transform: scale(0.94);
  }
  50% {
    opacity: 1;
    transform: scale(1);
  }
}

@media (prefers-reduced-motion: reduce) {
  .skeleton,
  .building svg {
    animation: none;
  }
}
</style>
