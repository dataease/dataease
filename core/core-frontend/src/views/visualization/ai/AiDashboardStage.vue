<script setup lang="ts">
import type { AuthoringRenderBox } from '@/api/visualization/authoringTypes'
import { computed } from 'vue'
import { getShapeItemStyle } from '@/utils/style'
import { useI18n } from '@/hooks/web/useI18n'
import type { DashboardGrid } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { CapturePreview } from './nativePreviewScene'
import AssistantMark from '@/assets/svg/icon_ai_filled.svg'
import AiNativeInsertionPreview from './AiNativeInsertionPreview.vue'

const props = defineProps<{
  reviewKey?: number
  canvas?: NativeCanvasSnapshot
  grid?: DashboardGrid
  cell?: { width: number; height: number }
}>()
const emit = defineEmits<{
  progress: [canvas: NativeCanvasSnapshot, remaining: number]
  rendered: [canvas: NativeCanvasSnapshot, boxes?: AuthoringRenderBox[], capture?: CapturePreview]
  failed: [canvas: NativeCanvasSnapshot]
}>()
const { t } = useI18n('ai_authoring')

// Use the same grid, viewport and gaps as the isolated native renderer.
const tiles = computed(() => {
  const { canvas, cell } = props
  if (!canvas || !cell) return []
  const dashboard = canvas.canvasStyleData.dashboard
  return canvas.componentData.map(item => ({
    id: item.id,
    title: canvas.canvasViewInfo[item.id]?.title || item.name,
    style: getShapeItemStyle(item, {
      dvModel: 'dashboard',
      showPosition: 'canvas',
      cellWidth: cell.width,
      cellHeight: cell.height,
      curGap: dashboard?.gap === 'yes' ? dashboard.gapSize : 0
    })
  }))
})
</script>

<template>
  <div class="dashboard-generation" :aria-label="t('chat.generating')" aria-busy="true">
    <AiNativeInsertionPreview
      v-if="canvas && grid && cell"
      class="page-stage"
      full-page
      require-rendered
      wait-for-chart-data
      first-render
      :review-key="reviewKey"
      :canvas="canvas"
      canvas-type="dashboard"
      canvas-id="canvas-main"
      :grid="grid"
      :cell="cell"
      @progress="(page, count) => emit('progress', page, count)"
      @rendered="(page, boxes, capture) => emit('rendered', page, boxes, capture)"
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
      <span>{{ t('chat.generating') }}</span>
    </div>
  </div>
</template>

<style scoped lang="less">
.dashboard-generation {
  position: absolute;
  z-index: 10;
  inset: 0;
  background: #f5f6f7;
  overflow: hidden;
}

.building {
  position: absolute;
  inset: 0 0 12%;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  gap: 12px;
  color: #646a73;
  font-size: 14px;
  line-height: 22px;

  svg {
    width: 48px;
    height: 48px;
    animation: breathe 1.6s ease-in-out infinite;
  }
}

.dashboard-generation .page-stage {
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
  background: white;
  border-radius: 12px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 16px;
  overflow: hidden;

  span {
    flex: none;
    color: #1f2329;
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
  background: linear-gradient(100deg, #eeeff0 25%, #f6f7f8 45%, #eeeff0 65%);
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
