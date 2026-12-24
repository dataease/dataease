<script setup lang="ts">
import { provideQueryScope, useLatestQuery } from '@/hooks/web/useQueryScope'
const refreshQuery = useLatestQuery('canvas-refresh')
import { registerCanvasRuntime } from '@/hooks/web/useChartRuntimeCache'
import { isChartRefreshPreview, useChartRefreshTimer } from '@/hooks/web/useChartRefreshTimer'
import { getCanvasStyle, getShapeItemStyle } from '@/utils/style'
import ComponentWrapper from './ComponentWrapper.vue'
import { changeStyleWithScale } from '@/utils/translate'
import {
  computed,
  nextTick,
  ref,
  toRefs,
  watch,
  onBeforeUnmount,
  onMounted,
  reactive,
  defineAsyncComponent
} from 'vue'
import { changeRefComponentsSizeWithScalePoint } from '@/utils/changeComponentsSizeWithScale'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { storeToRefs } from 'pinia'
import elementResizeDetectorMaker from 'element-resize-detector'
import UserViewEnlarge from '@/components/visualization/UserViewEnlarge.vue'
import CanvasOptBar from '@/components/visualization/CanvasOptBar.vue'
import { isDashboard, isMainCanvas, refreshOtherComponent } from '@/utils/canvasUtils'
import { activeWatermarkCheckUser } from '@/components/watermark/watermark'
import router from '@/router'
import PopArea from '@/custom-component/pop-area/Component.vue'
import CanvasFilterBtn from '@/custom-component/canvas-filter-btn/Component.vue'
import { useEmitt } from '@/hooks/web/useEmitt'
import DatasetParamsComponent from '@/components/visualization/DatasetParamsComponent.vue'
import DeFullscreen from '@/components/visualization/common/DeFullscreen.vue'
import EmptyBackground from '../../empty-background/src/EmptyBackground.vue'
import LinkOptBar from '@/components/data-visualization/canvas/LinkOptBar.vue'
import { isDesktop } from '@/utils/ModelUtil'
import { isMobile } from '@/utils/utils'
import { useI18n } from '@/hooks/web/useI18n'
import { useAppStoreWithOut } from '@/store/modules/app'
const OpenHandler = defineAsyncComponent(
  () => import('@/views/component/embedded-iframe/OpenHandler.vue')
)
const dvMainStore = dvMainStoreWithOut()
const appStore = useAppStoreWithOut()
const { pcMatrixCount, curComponent, mobileInPc, canvasState, inMobile } = storeToRefs(dvMainStore)
const openHandler = ref(null)
const customDatasetParamsRef = ref(null)
const emits = defineEmits(['onResetLayout'])
const fullScreeRef = ref(null)
const isOverSize = ref(false)
const isDesktopFlag = isDesktop()
const { t } = useI18n()
const props = defineProps({
  canvasStyleData: {
    type: Object,
    required: true
  },
  componentData: {
    type: Object,
    required: true
  },
  canvasViewInfo: {
    type: Object,
    required: true
  },
  dvInfo: {
    type: Object,
    required: true
  },
  canvasId: {
    type: String,
    required: false,
    default: 'canvas-main'
  },
  showPosition: {
    required: false,
    type: String,
    default: 'preview'
  },
  previewActive: {
    type: Boolean,
    default: true
  },
  downloadStatus: {
    type: Boolean,
    default: false
  },
  userId: {
    type: String,
    require: false
  },
  outerScale: {
    type: Number,
    required: false,
    default: 1
  },
  outerSearchCount: {
    type: Number,
    required: false,
    default: 0
  },
  isSelector: {
    type: Boolean,
    default: false
  },
  // 显示悬浮按钮
  showPopBar: {
    type: Boolean,
    default: false
  },
  // 字体
  fontFamily: {
    type: String,
    required: false,
    default: 'inherit'
  },
  // 联动按钮位置
  showLinkageButton: {
    type: Boolean,
    default: true
  }
})

const {
  canvasStyleData,
  componentData,
  dvInfo,
  canvasId,
  canvasViewInfo,
  showPosition,
  previewActive,
  downloadStatus,
  outerScale,
  outerSearchCount,
  showPopBar,
  fontFamily
} = toRefs(props)
provideQueryScope(!isMainCanvas(canvasId.value))
const domId = 'preview-' + canvasId.value
const scaleWidthPoint = ref(100)
const scaleHeightPoint = ref(100)
const scaleMin = ref(100)
const previewCanvas = ref(null)
const previewCanvasInner = ref(null)
const cellWidth = ref(10)
const cellHeight = ref(10)
const canvasRuntimeId = registerCanvasRuntime(
  () => ({
    componentData: props.componentData,
    canvasStyleData: props.canvasStyleData,
    canvasViewInfo: props.canvasViewInfo as Record<string, Chart>,
    dvInfo: props.dvInfo as { id: string; type: string }
  }),
  !isMainCanvas(canvasId.value),
  () => previewActive.value
)
const userViewEnlargeRef = ref(null)
const searchCount = ref(0)
const renderReady = ref(false)
let resizeDetector: ReturnType<typeof elementResizeDetectorMaker> | null = null
let resizeDetectorTarget: HTMLElement | null = null
const dashboardActive = computed(() => {
  return dvInfo.value.type === 'dashboard'
})
const state = reactive({
  initState: true,
  scrollMain: 0
})

const curSearchCount = computed(() => {
  return outerSearchCount.value + searchCount.value
})
// 大屏是否保持宽高比例 非全屏 full 都需要保持宽高比例
const dataVKeepRadio = computed(() => {
  return canvasStyleData.value?.screenAdaptor !== 'full'
})

// 仪表板是否跟随宽度缩放 非全屏 full 都需要保持宽高比例
const dashboardScaleWithWidth = computed(() => {
  return isDashboard() && canvasStyleData.value?.dashboardAdaptor === 'withWidth'
})
const isReport = computed(() => {
  return !!router.currentRoute.value.query?.report
})

const popComponentData = computed(() =>
  componentData.value.filter(
    ele =>
      ele.category &&
      ele.category === 'hidden' &&
      (!ele?.dashboardHidden || (ele?.dashboardHidden && isMobile()))
  )
)

const baseComponentData = computed(() =>
  componentData.value.filter(
    ele =>
      ele?.category !== 'hidden' &&
      ele.component !== 'GroupArea' &&
      (!ele?.dashboardHidden || (ele?.dashboardHidden && isMobile())) &&
      ele.isShow
  )
)

const dataVTransformFlag = computed(() => {
  return (
    dvInfo.value.type === 'dataV' &&
    ['keep', 'widthFirst', 'heightFirst'].includes(canvasStyleData.value?.screenAdaptor)
  )
})

const canvasStyleInner = computed(() => {
  if (dataVTransformFlag.value) {
    const curScale = scaleMin.value / 100
    return {
      position: 'absolute',
      height: 100 / curScale + '%!important',
      width: 100 / curScale + '%!important',
      left: 50 * (1 - 1 / curScale) + '%', // 放大余量 除以 2
      top: 50 * (1 - 1 / curScale) + '%', // 放大余量 除以 2
      transform: 'scale(' + curScale + ') translateZ(0)'
    }
  } else {
    return { height: '100%' }
  }
})
const canvasStyle = computed(() => {
  let style = {}
  if (isMainCanvas(canvasId.value) && !isDashboard()) {
    style['overflowY'] = 'hidden !important'
  }
  if (canvasStyleData.value && canvasStyleData.value.width && isMainCanvas(canvasId.value)) {
    style = getCanvasStyle(canvasStyleData.value)
    if (canvasStyleData.value?.screenAdaptor === 'keep') {
      style['height'] = canvasStyleData.value?.height + 'px'
      style['width'] = canvasStyleData.value?.width + 'px'
      style['margin'] = 'auto'
    } else if (canvasStyleData.value?.screenAdaptor === 'keepProportion') {
      style['aspect-ratio'] = canvasStyleData.value?.width / canvasStyleData.value?.height
      style['height'] = canvasStyleData.value?.height + 'px'
      style['width'] = canvasStyleData.value?.width + 'px'
      style['margin'] = 'auto'
    } else {
      style['height'] = dashboardActive.value
        ? downloadStatus.value
          ? getDownloadStatusMainHeightV3()
          : '100%'
        : !canvasStyleData.value?.screenAdaptor ||
          canvasStyleData.value?.screenAdaptor === 'widthFirst'
        ? changeStyleWithScale(canvasStyleData.value?.height, scaleMin.value) + 'px'
        : '100%'
      style['width'] =
        !dashboardActive.value && canvasStyleData.value?.screenAdaptor === 'heightFirst'
          ? changeStyleWithScale(canvasStyleData.value?.width, scaleHeightPoint.value) + 'px'
          : '100%'
    }
  }
  return style
})

const getDownloadStatusMainHeightV3 = () => {
  if (!previewCanvasInner.value?.childNodes) {
    nextTick(() => {
      canvasStyle.value.height = getDownloadStatusMainHeightV3()
    })
    return '100%'
  }
  const children = previewCanvasInner.value.childNodes
  let maxHeight = 0

  children.forEach(child => {
    const height = (child.offsetHeight || 0) + (child.offsetTop || 0)
    if (height > maxHeight) {
      maxHeight = height
    }
  })
  return `${maxHeight}px!important`
}

const getDownloadStatusMainHeight = () => {
  if (!previewCanvas.value?.childNodes) {
    nextTick(() => {
      canvasStyle.value.height = getDownloadStatusMainHeight()
    })
    return '100%'
  }
  const children = previewCanvas.value.childNodes
  let maxHeight = 0

  children.forEach(child => {
    const height = (child.offsetHeight || 0) + (child.offsetTop || 0)
    if (height > maxHeight) {
      maxHeight = height
    }
  })
  return `${maxHeight}px!important`
}

watch(
  () => previewActive.value,
  () => {
    if (previewActive.value) {
      restore()
    }
  }
)

useEmitt({
  name: 'tabCanvasChange-' + canvasId.value,
  callback: function () {
    restore()
  }
})

useEmitt({
  name: 'componentRefresh',
  callback: function () {
    if (isMainCanvas(canvasId.value)) {
      refreshDataV()
    }
  }
})

useEmitt({
  name: 'canvasFullscreen',
  callback: function () {
    if (isMainCanvas(canvasId.value)) {
      fullScreeRef.value.toggleFullscreen()
    }
  }
})

const resetLayout = () => {
  if (downloadStatus.value) {
    return
  }
  nextTick(() => {
    if (previewCanvas.value) {
      //div容器获取tableBox.value.clientWidth
      let canvasWidth = previewCanvas.value.clientWidth
      let canvasHeight = previewCanvas.value.clientHeight
      scaleWidthPoint.value = (canvasWidth * 100) / canvasStyleData.value?.width
      if (dashboardScaleWithWidth.value) {
        scaleHeightPoint.value = scaleWidthPoint.value * 0.7
      } else {
        scaleHeightPoint.value = (canvasHeight * 100) / canvasStyleData.value?.height
      }
      scaleMin.value =
        isDashboard() && !dashboardScaleWithWidth.value
          ? Math.floor(Math.min(scaleWidthPoint.value, scaleHeightPoint.value))
          : scaleWidthPoint.value
      if (dashboardActive.value) {
        cellWidth.value = canvasWidth / pcMatrixCount.value.x
        // 如果是保持比例 则宽高相同
        if (dashboardScaleWithWidth.value) {
          cellHeight.value = cellWidth.value * 1.6
        } else {
          cellHeight.value = canvasHeight / pcMatrixCount.value.y
        }
        scaleMin.value = isMainCanvas(canvasId.value)
          ? scaleMin.value * 1.2
          : outerScale.value * 100
      } else {
        // 需要保持宽高比例时 高度伸缩和宽度伸缩保持一致 否则 高度伸缩单独计算
        // tip 当当前画布是tab时 使用的事 outerScale.value 因为 canvasStyleData.value为 {} 此处取数逻辑需进一步优化
        const scaleMinHeight = dataVKeepRadio.value ? scaleMin.value : scaleHeightPoint.value
        if (
          dvInfo.value.type === 'dataV' &&
          ['keep', 'widthFirst', 'heightFirst'].includes(canvasStyleData.value?.screenAdaptor)
        ) {
          changeRefComponentsSizeWithScalePoint(
            baseComponentData.value,
            canvasStyleData.value,
            100,
            100,
            100
          )
        } else {
          changeRefComponentsSizeWithScalePoint(
            baseComponentData.value,
            canvasStyleData.value,
            scaleMin.value || outerScale.value * 100,
            scaleMinHeight || outerScale.value * 100,
            outerScale.value * 100
          )
        }
        scaleMin.value = isMainCanvas(canvasId.value) ? scaleMin.value : outerScale.value * 100
      }
      renderReady.value = true
      emits('onResetLayout')
      isOverSize.value = false
      if (previewCanvas.value?.clientHeight - previewCanvas.value?.parentNode?.clientHeight > 0) {
        isOverSize.value = true
      }
    }
  })
}
const restore = () => {
  if (isReport.value) {
    return
  }
  resetLayout()
}

const getShapeItemShowStyle = item => {
  return getShapeItemStyle(item, {
    dvModel: dvInfo.value.type,
    cellWidth: cellWidth.value,
    cellHeight: cellHeight.value,
    curGap: curGap.value
  })
}

const curGap = computed(() => {
  return dashboardActive.value && dvMainStore.canvasStyleData.dashboard?.gap === 'yes'
    ? dvMainStore.canvasStyleData?.dashboard?.gapSize
    : 0
})

/**
 * 将原 initRefreshTimer 的启动、单位换算和卸载清理交给公共 hook，避免维护两套计时器
 * 保留原刷新回调及无有效频率时默认 5 分钟的行为，并补齐 edit-preview 入口
 * 频率或预览状态改变时同步启停；searchCount 沿用初始值 0，重建计时器时不回退计数
 */
useChartRefreshTimer(
  () => {
    const refreshTime = canvasStyleData.value?.refreshTime
    return {
      enabled:
        !!canvasStyleData.value?.refreshViewEnable && isChartRefreshPreview(showPosition.value),
      interval: refreshTime && refreshTime > 0 ? refreshTime : 5,
      unit:
        refreshTime && refreshTime > 0 ? canvasStyleData.value?.refreshUnit || 'minute' : 'minute'
    }
  },
  () => refreshDataV()
)

/**
 * 沿用原刷新分发方式，以计数变化通知图表，仅主画布通知其他组件
 * 此处不决定图表完整绘制还是局部更新，由图表渲染层按支持能力处理
 */
const refreshDataV = () => {
  searchCount.value++
  if (isMainCanvas(canvasId.value)) {
    refreshOtherComponent(dvInfo.value.id, dvInfo.value.type, {
      componentData: componentData.value,
      queryRequest: refreshQuery.start()
    })
  }
}

const initWatermark = (waterDomId = 'preview-canvas-main') => {
  if (dvInfo.value.watermarkInfo && isMainCanvas(canvasId.value) && !downloadStatus.value) {
    activeWatermarkCheckUser(waterDomId, canvasId.value, scaleMin.value / 100)
  }
}

// 目标校验： 需要校验targetSourceId 是否是当前可视化资源ID
const winMsgHandle = event => {
  const msgInfo = event.data
  console.info('Received Message: ' + JSON.stringify(msgInfo))
  if (msgInfo?.targetSourceId === dvInfo.value.id + '' && isMainCanvas(canvasId.value))
    if (msgInfo.type === 'attachParams') {
      winMsgOuterParamsHandle(msgInfo)
    } else if (msgInfo.type === 'webParams') {
      // 网络消息处理
      winMsgWebParamsHandle(msgInfo)
    }
}

const winMsgWebParamsHandle = msgInfo => {
  const params = msgInfo.params
  dvMainStore.addWebParamsFilter(params, baseComponentData.value)
}

const winMsgOuterParamsHandle = msgInfo => {
  const attachParams = msgInfo.params
  state.initState = false
  dvMainStore.addOuterParamsFilter(attachParams, baseComponentData.value, 'outer')
  state.initState = true
}

onMounted(() => {
  resetLayout()
  window.addEventListener('resize', restore)
  resizeDetectorTarget = document.getElementById(domId)
  if (resizeDetectorTarget) {
    resizeDetector = elementResizeDetectorMaker()
    resizeDetector.listenTo(resizeDetectorTarget, () => {
      restore()
      initWatermark()
    })
  }
  window.addEventListener('message', winMsgHandle)
})

onBeforeUnmount(() => {
  //初始化隐藏弹框区
  dvMainStore.canvasStateChange({ key: 'curPointArea', value: 'base' })
  window.removeEventListener('resize', restore)
  window.removeEventListener('message', winMsgHandle)
  // 全屏预览副本卸载时同步移除探测节点和监听，避免反复进入全屏后累积
  if (resizeDetector && resizeDetectorTarget) {
    resizeDetector.uninstall(resizeDetectorTarget)
  }
})

const userViewEnlargeOpen = (opt, item, runtime?) => {
  userViewEnlargeRef.value?.dialogInit(
    canvasStyleData.value,
    canvasViewInfo.value[item.id],
    item,
    opt,
    { scale: scaleMin.value / 100, runtime }
  )
}
const handleMouseDown = () => {
  if (showPosition.value !== 'viewDialog') {
    dvMainStore.setCurComponent({ component: null, index: null })
    if (!curComponent.value || (curComponent.value && curComponent.value.category !== 'hidden')) {
      dvMainStore.canvasStateChange({ key: 'curPointArea', value: 'base' })
    }
  }
}

const onPointClick = param => {
  try {
    console.info('de_inner_params send')
    if (window['dataease-embedded-host'] && openHandler?.value) {
      openHandler.value.embeddedInteractive({
        eventName: 'de_inner_params',
        args: param
      })
    } else {
      console.info('de_inner_params send to host')
      const targetPm = {
        type: 'dataease-embedded-interactive',
        eventName: 'de_inner_params',
        args: param
      }
      window.parent.postMessage(targetPm, '*')
    }
  } catch (e) {
    console.warn('de_inner_params send error')
  }
}

// v-if 使用 内容不渲染 默认参数不起用
const popAreaAvailable = computed(
  () => canvasStyleData.value?.popupAvailable && isMainCanvas(canvasId.value)
)

const filterBtnShow = computed(
  () =>
    popAreaAvailable.value &&
    popComponentData.value &&
    popComponentData.value.length > 0 &&
    !inMobile.value &&
    canvasStyleData.value?.popupButtonAvailable
)
const datasetParamsInit = item => {
  customDatasetParamsRef.value?.optInit(item)
}
const dataVPreview = computed(
  () => dvInfo.value.type === 'dataV' && canvasId.value === 'canvas-main'
)

const linkOptBarShow = computed(() => {
  return Boolean(
    canvasStyleData.value?.suspensionButtonAvailable &&
      !inMobile.value &&
      !mobileInPc.value &&
      showPopBar.value &&
      !isDesktopFlag
  )
})

const downloadAsPDF = () => {
  // test
}

const scrollPreview = () => {
  state.scrollMain = previewCanvas.value.scrollTop
}

const showUnpublishFlag = computed(() => dvInfo.value?.status === 0 && isMainCanvas(canvasId.value))

const isFixedFlag = computed(
  () => isOverSize.value && canvasStyleData.value?.screenAdaptor !== 'keep'
)

const componentScale = computed(() => {
  return dataVTransformFlag.value || (mobileInPc.value && isDashboard()) ? 100 : scaleMin.value
})
defineExpose({
  restore
})
</script>

<template>
  <div
    :id="domId"
    class="canvas-container"
    :data-canvas-runtime="canvasRuntimeId"
    :style="canvasStyle"
    :class="{
      'de-download-custom': downloadStatus,
      'datav-preview': dataVPreview,
      'datav-preview-unpublish': showUnpublishFlag
    }"
    ref="previewCanvas"
    @mousedown="handleMouseDown"
    @scroll="scrollPreview"
    v-if="state.initState"
  >
    <div ref="previewCanvasInner" :style="canvasStyleInner">
      <!--弹框触发区域-->
      <canvas-filter-btn :is-fixed="isOverSize" v-if="filterBtnShow"></canvas-filter-btn>
      <!-- 弹框区域 -->
      <PopArea
        v-if="popAreaAvailable"
        :dv-info="dvInfo"
        :canvas-id="canvasId"
        :canvas-style-data="canvasStyleData"
        :canvasViewInfo="canvasViewInfo"
        :pop-component-data="popComponentData"
        :scale="componentScale"
        :canvas-state="canvasState"
        :show-position="'preview'"
      ></PopArea>
      <canvas-opt-bar
        v-if="showLinkageButton"
        :canvas-id="canvasId"
        :canvas-style-data="canvasStyleData"
        :component-data="baseComponentData"
        :is-fixed="isFixedFlag"
      ></canvas-opt-bar>
      <template v-if="renderReady && !showUnpublishFlag">
        <component-wrapper
          v-for="(item, index) in baseComponentData"
          :active="item.id === (curComponent || {})['id']"
          :canvas-id="canvasId"
          :canvas-style-data="canvasStyleData"
          :dv-info="dvInfo"
          :canvas-view-info="canvasViewInfo"
          :view-info="canvasViewInfo[item.id]"
          :key="index"
          :config="item"
          :style="getShapeItemShowStyle(item)"
          :cur-style="getShapeItemShowStyle(item)"
          :show-position="showPosition"
          :search-count="curSearchCount"
          :scale="componentScale"
          :is-selector="props.isSelector"
          :font-family="canvasStyleData.fontFamily || fontFamily"
          :scroll-main="state.scrollMain"
          @userViewEnlargeOpen="(opt, runtime) => userViewEnlargeOpen(opt, item, runtime)"
          @datasetParamsInit="datasetParamsInit(item)"
          @onPointClick="onPointClick"
          :index="index"
        />
      </template>
      <empty-background
        v-if="showUnpublishFlag"
        :description="t('visualization.resource_not_published')"
        img-type="none"
      >
      </empty-background>
      <user-view-enlarge ref="userViewEnlargeRef"></user-view-enlarge>
    </div>
    <empty-background v-if="!state.initState" description="参数不能为空" img-type="noneWhite" />
    <de-fullscreen ref="fullScreeRef"></de-fullscreen>
    <dataset-params-component ref="customDatasetParamsRef"></dataset-params-component>
    <OpenHandler v-if="appStore.getXpackValid" ref="openHandler"></OpenHandler>
    <link-opt-bar
      v-if="linkOptBarShow"
      ref="link-opt-bar"
      :terminal="'pc'"
      :canvas-style-data="canvasStyleData"
      @link-export-pdf="downloadAsPDF"
    />
  </div>
</template>

<style lang="less" scoped>
.canvas-container {
  background-size: 100% 100% !important;
  width: 100%;
  height: 100%;
  overflow-x: hidden;
  overflow-y: auto;
  position: relative;
  div::-webkit-scrollbar {
    width: 0px !important;
    height: 0px !important;
  }
  div {
    -ms-overflow-style: none; /* IE and Edge */
    scrollbar-width: none; /* Firefox */
  }
}

.fix-button {
  position: fixed !important;
}

.datav-preview {
  overflow-y: hidden !important;
}

.datav-preview-unpublish {
  background-color: inherit !important;
  background-image: none !important;
}
</style>
