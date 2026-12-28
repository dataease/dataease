<script setup lang="ts">
import { computed, ref, type CSSProperties } from 'vue'
import { useElementSize } from '@vueuse/core'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { useI18n } from '@/hooks/web/useI18n'
import { getCanvasStyle, getStyle } from '@/utils/style'
import {
  getComponentBackgroundStyle,
  isBlurBgEnabled,
  getBlurBgStyle
} from '@/utils/backgroundStyleUtils'
import {
  hasChartPreview,
  nativePreviewComponents,
  type GridPreviewContent
} from './dashboardPreviewContents'
import type { DashboardGrid } from '@/api/visualization/authoringTypes'
import {
  canvasItems,
  canvasDesignBounds,
  dashboardLayerItems,
  type NativeCanvasSnapshot
} from './nativeCanvas'
import Board from '@/components/de-board/Board.vue'
import LegacyCardPicture from '@/components/material/LegacyCardPicture.vue'
import DeCustomTab from '@/custom-component/de-tabs/DeCustomTab.vue'
import AiChartPreview from './AiChartPreview.vue'
import AiQueryPreview from './AiQueryPreview.vue'
import { get } from 'lodash-es'

const props = defineProps<{
  contents: Record<string, GridPreviewContent>
  canvas: NativeCanvasSnapshot
  canvasId: string
  liveChartIds?: string[]
  grid?: DashboardGrid
  cell?: { width: number; height: number }
}>()
const store = dvMainStoreWithOut()
const { t } = useI18n('ai_authoring')
const viewport = ref<HTMLElement>()
const { width } = useElementSize(viewport)
const items = computed(() => {
  const layer = canvasItems(props.canvas.componentData, props.canvasId) || []
  return (props.grid ? dashboardLayerItems(layer, props.canvasId) : layer).filter(
    c => c.isShow !== false
  )
})
const bounds = computed(() => canvasDesignBounds(props.canvas, props.canvasId))
const sceneWidth = computed(() =>
  props.grid && props.cell ? props.grid.columns * props.cell.width : bounds.value.width
)
const sceneHeight = computed(() =>
  props.grid && props.cell
    ? Math.max(1, ...items.value.map(c => c.y + c.sizeY - 1)) * props.cell.height
    : bounds.value.height
)
const scale = computed(() => width.value / sceneWidth.value)
const gap = computed(() =>
  props.canvas.canvasStyleData.dashboard.gap === 'yes'
    ? props.canvas.canvasStyleData.dashboard.gapSize
    : 0
)
const sceneStyle = computed(() => ({
  ...getCanvasStyle(props.canvas.canvasStyleData, props.canvasId),
  width: sceneWidth.value + 'px',
  height: sceneHeight.value + 'px',
  transform: 'scale(' + scale.value + ')'
}))
const chartScale = computed(() =>
  props.grid ? ((props.canvas.canvasStyleData.scale || 100) * 1.2) / 100 : 1
)
type Item = NativeCanvasSnapshot['componentData'][number]
const isTab = (item: Item) => ['DeTabs', 'DeScreen'].includes(item.component)
const tabs = (item: Item) => item.propValue?.filter?.(tab => !tab.hidden) || []
function contentStyle(item: Item) {
  const skip = ['width', 'height', 'top', 'left', 'rotate', 'opacity']
  if (!item.style.borderActive)
    skip.push('borderWidth', 'borderRadius', 'borderStyle', 'borderColor')
  return getStyle(item.style, skip)
}
function frame(item: Item) {
  if (!props.grid || !props.cell)
    return {
      left: item.style.left + 'px',
      top: item.style.top + 'px',
      width: item.style.width + 'px',
      height: item.style.height + 'px',
      transform: item.style.rotate ? 'rotate(' + item.style.rotate + 'deg)' : undefined,
      opacity: item.style.opacity
    }
  return {
    left: (item.x - 1) * props.cell.width + 'px',
    top: (item.y - 1) * props.cell.height + 'px',
    width: item.sizeX * props.cell.width + 'px',
    height: item.sizeY * props.cell.height + 'px',
    padding: gap.value + 'px'
  }
}
function cardStyle(item: Item) {
  return item.commonBackground
    ? getComponentBackgroundStyle(item.commonBackground, {
        scale: chartScale.value,
        isUserView: ['DeTabs', 'UserView'].includes(item.component)
      })
    : {}
}
function innerBoard(item: Item) {
  const bg = item.commonBackground
  return bg?.backgroundImageEnable &&
    bg.backgroundType === 'innerImage' &&
    typeof bg.innerImage === 'string'
    ? bg.innerImage.replace('board/', '').replace('.svg', '')
    : ''
}
function titleStyle(view: ChartObj): CSSProperties {
  const text = view.customStyle?.text
  return {
    color: text?.color,
    fontSize: (text?.fontSize || 16) * chartScale.value + 'px',
    fontWeight: text?.isBolder ? 'bold' : undefined,
    fontStyle: text?.isItalic ? 'italic' : undefined,
    fontFamily: text?.fontFamily,
    textShadow: text?.fontShadow ? '2px 2px 4px' : undefined,
    letterSpacing: text?.letterSpace ? text.letterSpace + 'px' : undefined,
    textAlign: text?.hPosition as CSSProperties['textAlign']
  }
}
function fixedLabel(c: Item) {
  if (c.component === 'VQuery' && Array.isArray(c.propValue))
    return (
      c.propValue
        .map(condition => condition.name)
        .filter(Boolean)
        .join(' · ') || c.name
    )
  return c.name
}
</script>

<template>
  <div ref="viewport" class="dashboard-layout-preview">
    <div class="scaled-page" :style="{ height: sceneHeight * scale + 'px' }">
      <div v-if="scale > 0" class="page" :style="sceneStyle">
        <div
          v-for="c in items"
          :key="c.id"
          class="item"
          :data-component-id="c.id"
          :data-x="c.x"
          :data-y="c.y"
          :data-size-x="c.sizeX"
          :data-size-y="c.sizeY"
          :style="frame(c)"
        >
          <div class="card" :style="cardStyle(c)">
            <div
              v-if="isBlurBgEnabled(c.commonBackground)"
              class="blur-background"
              :style="getBlurBgStyle(c.commonBackground, chartScale)"
            ></div>
            <component
              v-if="nativePreviewComponents[c.component]"
              :is="nativePreviewComponents[c.component]"
              :element="c"
              :prop-value="c.propValue"
              :cur-style="c.style"
              :scale="chartScale"
              show-position="ai-preview"
              :style="contentStyle(c)"
              class="native-component"
            />
            <div v-else-if="isTab(c)" class="native-component">
              <DeCustomTab
                :model-value="c.editableTabsValue"
                :addable="false"
                :hide-title="c.style.showTabTitle === false"
                :font-color="c.style.headFontColor"
                :active-color="c.style.headFontActiveColor"
                :border-color="c.style.headBorderColor"
                :border-active-color="c.style.headBorderActiveColor"
              >
                <el-tab-pane
                  v-for="tab in tabs(c)"
                  :key="tab.name"
                  :name="tab.name"
                  :label="tab.title"
                >
                  <template #label
                    ><span
                      :style="{
                        fontSize:
                          (tab.name === c.editableTabsValue
                            ? c.style.activeFontSize
                            : c.style.fontSize) + 'px'
                      }"
                      >{{ tab.title }}</span
                    ></template
                  >
                  <img
                    v-if="tab.name === c.editableTabsValue && contents[c.id]?.image"
                    class="native-image"
                    :src="contents[c.id].image"
                    :alt="tab.title"
                  />
                </el-tab-pane>
              </DeCustomTab>
            </div>
            <img
              v-else-if="contents[c.id]?.image"
              class="native-image"
              :src="contents[c.id].image"
              :alt="fixedLabel(c)"
            />
            <AiQueryPreview
              v-else-if="
                c.component === 'VQuery' &&
                get(canvas.canvasViewInfo[c.id], 'customStyle.component')
              "
              :conditions="c.propValue"
              :config="get(canvas.canvasViewInfo[c.id], 'customStyle.component')"
              :scale="chartScale"
            />
            <template v-else-if="hasChartPreview(c, canvas.canvasViewInfo[c.id])">
              <div
                v-if="canvas.canvasViewInfo[c.id].customStyle?.text?.show"
                class="chart-title"
                :style="titleStyle(canvas.canvasViewInfo[c.id])"
              >
                {{ canvas.canvasViewInfo[c.id].title }}
              </div>
              <div class="plot">
                <AiChartPreview
                  :view="canvas.canvasViewInfo[c.id]"
                  :scale="chartScale"
                  :mode="liveChartIds?.includes(String(c.id)) ? 'live' : 'cached'"
                  :cached-data="store.canvasViewDataInfo[c.id]"
                />
              </div>
            </template>
            <span v-else class="fixed-label">{{
              t('editor.position_only', { name: fixedLabel(c) })
            }}</span>
            <component
              v-if="innerBoard(c)"
              :is="innerBoard(c)?.startsWith('page_') ? LegacyCardPicture : Board"
              :name="innerBoard(c)"
              :style="{ color: c.commonBackground.innerImageColor, pointerEvents: 'none' }"
            />
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.dashboard-layout-preview {
  width: 100%;
  max-height: 360px;
  margin-bottom: 12px;
  overflow: auto;
  border: 1px solid var(--line);
  border-radius: 4px;
}

.scaled-page {
  position: relative;
  overflow: hidden;
}

.page {
  position: absolute;
  inset: 0 auto auto 0;
  transform-origin: top left;
  pointer-events: none;
}

.item {
  position: absolute;
  overflow: hidden;
  box-sizing: border-box;
}

.card {
  position: relative;
  isolation: isolate;
  display: flex;
  flex-direction: column;
  height: 100%;
  overflow: hidden;
  background-size: 100% 100% !important;
}

.blur-background {
  z-index: -1;
  background-size: 100% 100% !important;
}

.chart-title,
.fixed-label {
  padding: 4px 8px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.plot {
  flex: 1;
  min-height: 0;
}

.native-image {
  display: block;
  width: 100%;
  height: 100%;
}

.native-component {
  width: 100%;
  height: 100%;
}
</style>
