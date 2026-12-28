<script setup lang="ts">
import { type CanvasIdentity, provideChartRuntimeCache } from '@/hooks/web/useChartRuntimeCache'
import { getStyle } from '@/utils/style'
import eventBus from '@/utils/eventBus'
import {
  ref,
  onMounted,
  toRefs,
  getCurrentInstance,
  computed,
  nextTick,
  onBeforeUnmount,
  defineAsyncComponent
} from 'vue'
import findComponent from '@/utils/components'
import { downloadCanvas2 } from '@/utils/imgUtils'
import ComponentEditBar from '@/components/visualization/ComponentEditBar.vue'
import ComponentSelector from '@/components/visualization/ComponentSelector.vue'
import { useEmitt } from '@/hooks/web/useEmitt'
import { useCache } from '@/hooks/web/useCache'
import Board from '@/components/de-board/Board.vue'
import LegacyCardPicture from '@/components/material/LegacyCardPicture.vue'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { activeWatermarkCheckUser, removeActiveWatermark } from '@/components/watermark/watermark'
import { isMobile } from '@/utils/utils'
import { parseHttpUrl } from '@/utils/httpUrl'
import { isDashboard, isMainCanvas } from '@/utils/canvasUtils'
import {
  isBlurBgEnabled,
  getBlurBgStyle,
  imageBackground,
  imageBackgroundClass
} from '@/utils/backgroundStyleUtils'
import { useAppStoreWithOut } from '@/store/modules/app'
import DePreviewPopDialog from '@/components/visualization/DePreviewPopDialog.vue'
import Icon from '../../icon-custom/src/Icon.vue'
const appStore = useAppStoreWithOut()
import replaceOutlined from '@/assets/svg/icon_replace_outlined.svg'
import { CommonBackground } from '@/components/visualization/component-background/Types'
import { ShorthandMode } from '@/Types'
import { useI18n } from '@/hooks/web/useI18n'
const OpenHandler = defineAsyncComponent(
  () => import('@/views/component/embedded-iframe/OpenHandler.vue')
)
const { t } = useI18n()

const componentWrapperInnerRef = ref(null)
const componentEditBarRef = ref(null)
const dvMainStore = dvMainStoreWithOut()
const downLoading = ref(false)
const { wsCache } = useCache('localStorage')
const commonFilterAttrs = ['width', 'height', 'top', 'left', 'rotate']
const dePreviewPopDialogRef = ref(null)
const commonFilterAttrsFilterBorder = [
  'width',
  'height',
  'top',
  'left',
  'rotate',
  'borderActive',
  'borderWidth',
  'borderRadius',
  'borderStyle',
  'borderColor'
]

const props = defineProps({
  curStyle: {
    type: Object
  },
  active: {
    type: Boolean,
    default: false
  },
  popActive: {
    type: Boolean,
    default: false
  },
  canvasStyleData: {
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
  config: {
    type: Object,
    required: true,
    default() {
      return {
        component: null,
        propValue: null,
        request: null,
        linkage: null,
        type: null,
        events: null,
        style: null,
        id: null,
        animations: null
      }
    }
  },
  viewInfo: {
    type: Object,
    required: false
  },
  index: {
    required: true,
    type: [Number, String],
    default: 0
  },
  showPosition: {
    required: false,
    type: String,
    default: 'preview'
  },
  canvasId: {
    type: String,
    default: 'canvas-main'
  },
  // 仪表板刷新计时器
  searchCount: {
    type: Number,
    required: false,
    default: 0
  },
  scale: {
    type: Number,
    required: false,
    default: 100
  },
  isSelector: {
    type: Boolean,
    default: false
  },
  //图表渲染id后缀
  suffixId: {
    type: String,
    required: false,
    default: 'common'
  },
  // 字体
  fontFamily: {
    type: String,
    required: false,
    default: 'inherit'
  },
  optType: {
    type: String,
    required: false
  },
  // 画布滚动距离
  scrollMain: {
    type: Number,
    default: 0
  }
})
const {
  config,
  showPosition,
  index,
  canvasStyleData,
  canvasViewInfo,
  dvInfo,
  searchCount,
  scale,
  suffixId,
  scrollMain
} = toRefs(props)
let currentInstance
const component = ref(null)
const emits = defineEmits(['userViewEnlargeOpen', 'datasetParamsInit', 'onPointClick'])
const wrapperId = 'wrapper-outer-id-' + config.value.id

const suspensionViewButtonAvailable = computed(
  () =>
    dvMainStore.canvasStyleData.suspensionViewButtonAvailable === undefined ||
    dvMainStore.canvasStyleData.suspensionViewButtonAvailable
)
const chartRuntime = provideChartRuntimeCache(
  () => props.viewInfo as Chart,
  () => props.showPosition,
  () => props.dvInfo as CanvasIdentity
)
const viewDemoInnerId = computed(
  () => 'enlarge-inner-content-' + config.value.id + '-' + chartRuntime.id
)
const htmlToImage = () => {
  downLoading.value = true
  setTimeout(() => {
    const vueDom = componentWrapperInnerRef.value
    activeWatermarkCheckUser(viewDemoInnerId.value, 'canvas-main', scale.value / 100)
    downloadCanvas2('img', vueDom, t('chart.chart'), () => {
      // do callback
      removeActiveWatermark(viewDemoInnerId.value)
      downLoading.value = false
    })
  }, 1000)
}

const handleInnerMouseDown = e => {
  // do setCurComponent
  if (showPositionActive.value.includes('multiplexing')) {
    componentEditBarRef.value.multiplexingCheckOut()
    e?.stopPropagation()
    e?.preventDefault()
  }
  if (
    (!['rich-text'].includes(config.value.innerType) &&
      ['popEdit', 'preview'].includes(showPositionActive.value)) ||
    dvMainStore.mobileInPc
  ) {
    const target = e.target as Element | null
    onClick(target)
    if (target?.classList.contains('ed-input__inner')) return
    e?.stopPropagation()
    // 下拉框的搜索输入依赖 mousedown 的默认行为获取焦点。
    if (target?.classList.contains('ed-select__input')) return
    e?.preventDefault()
  }
}

onMounted(() => {
  currentInstance = getCurrentInstance()
})

const onClick = (target: Element | null) => {
  // 将当前点击组件的事件传播出去
  eventBus.emit('componentClick', target)
  dvMainStore.setInEditorStatus(true)
  dvMainStore.setClickComponentStatus(true)
  dvMainStore.setCurComponent({ component: config.value, index: index.value })
}

const getComponentStyleDefault = style => {
  if (config.value.component.includes('Svg')) {
    return getStyle(style, [
      'top',
      'left',
      'width',
      'height',
      'rotate',
      'backgroundColor',
      'borderWidth',
      'borderStyle',
      'borderColor'
    ])
  } else {
    return getStyle(style, style.borderActive ? commonFilterAttrs : commonFilterAttrsFilterBorder)
  }
}

const onMouseEnter = () => {
  eventBus.emit('v-hover', config.value.id)
}

const blurBgEnable = computed(() => {
  return isBlurBgEnabled(config.value.commonBackground)
})

const blurBgStyle = computed(() => {
  return getBlurBgStyle(config.value.commonBackground, deepScale.value)
})

const componentBackgroundStyle = computed(() => {
  if (config.value.commonBackground) {
    const {
      backdropFilterEnable,
      backdropFilter,
      backgroundColorSelect,
      backgroundColor,
      backgroundImageEnable,
      backgroundType,
      outerImage,
      innerPadding,
      borderRadius
    } = config.value.commonBackground
    const commonBackground = config.value.commonBackground as CommonBackground
    const innerPaddingTarget = ['Group'].includes(config.value.component) ? 0 : innerPadding
    let innerPaddingStyle = innerPaddingTarget * deepScale.value + 'px'
    const paddingMode = commonBackground.innerPadding?.mode
    if (paddingMode === ShorthandMode.Uniform) {
      innerPaddingStyle = `${commonBackground.innerPadding?.top * deepScale.value}px`
    } else if (paddingMode === ShorthandMode.Axis) {
      innerPaddingStyle = `${commonBackground.innerPadding?.top * deepScale.value}px ${
        commonBackground.innerPadding?.left * deepScale.value
      }px`
    } else if (paddingMode === ShorthandMode.PerEdge) {
      innerPaddingStyle = `${commonBackground.innerPadding?.top * deepScale.value}px ${
        commonBackground.innerPadding?.right * deepScale.value
      }px ${commonBackground.innerPadding?.bottom * deepScale.value}px ${
        commonBackground.innerPadding?.left * deepScale.value
      }px`
    }

    let borderRadiusStyle = borderRadius + 'px'
    const borderRadiusMode = commonBackground.borderRadius?.mode
    if (borderRadiusMode === ShorthandMode.Uniform) {
      borderRadiusStyle = `${commonBackground.borderRadius?.topLeft * deepScale.value}px`
    } else if (borderRadiusMode === ShorthandMode.Axis) {
      borderRadiusStyle = `${commonBackground.borderRadius?.topLeft * deepScale.value}px ${
        commonBackground.borderRadius?.bottomLeft * deepScale.value
      }px`
    } else if (borderRadiusMode === ShorthandMode.PerEdge) {
      borderRadiusStyle = `${commonBackground.borderRadius?.topLeft * deepScale.value}px ${
        commonBackground.borderRadius?.topRight * deepScale.value
      }px ${commonBackground.borderRadius?.bottomRight * deepScale.value}px ${
        commonBackground.borderRadius?.bottomLeft * deepScale.value
      }px`
    }

    let style = {
      padding: innerPaddingStyle,
      borderRadius: borderRadiusStyle
    }
    let colorRGBA = ''
    if (backgroundColorSelect && backgroundColor) {
      colorRGBA = backgroundColor
    }
    if (backgroundImageEnable) {
      if (backgroundType === 'outerImage' && typeof outerImage === 'string') {
        style['background'] = imageBackground(commonBackground, colorRGBA)
      } else {
        style['background-color'] = colorRGBA
      }
    } else {
      style['background-color'] = colorRGBA
    }
    if (!['DeTabs', 'UserView'].includes(config.value.component)) {
      style['overflow'] = 'hidden'
    }
    if (backdropFilterEnable) {
      style['backdrop-filter'] = 'blur(' + backdropFilter + 'px)'
    }
    return style
  }
  return {}
})

const svgInnerEnable = computed(() => {
  const { backgroundImageEnable, backgroundType, innerImage } = config.value.commonBackground
  return backgroundImageEnable && backgroundType === 'innerImage' && typeof innerImage === 'string'
})

const commonBackgroundSvgInner = computed(() => {
  if (svgInnerEnable.value) {
    return config.value.commonBackground.innerImage.replace('board/', '').replace('.svg', '')
  } else {
    return null
  }
})

const slotStyle = computed(() => {
  // 3d效果支持
  if (config.value['multiDimensional'] && config.value['multiDimensional']?.enable) {
    const width = config.value.style.width // 原始元素宽度
    const height = config.value.style.height // 原始元素高度
    const rotateX = config.value['multiDimensional'].x // 旋转X角度
    const rotateY = config.value['multiDimensional'].y // 旋转Y角度

    // 将角度转换为弧度
    const radX = (rotateX * Math.PI) / 180
    const radY = (rotateY * Math.PI) / 180

    // 计算旋转后新宽度和高度
    const newWidth = Math.abs(width * Math.cos(radY)) + Math.abs(height * Math.sin(radX))
    const newHeight = Math.abs(height * Math.cos(radX)) + Math.abs(width * Math.sin(radY))

    // 计算需要的 padding
    const paddingX = (newWidth - width) / 2
    const paddingY = (newHeight - height) / 2

    // 日期时间组件不需要 padding
    const isDateTimeComponent =
      config.value.component === 'DeTimeClock' || config.value.innerType === 'DeTimeClock'

    return {
      padding: isDateTimeComponent ? '0' : `${paddingY}px ${paddingX}px`,
      transform: `rotateX(${config.value['multiDimensional'].x}deg) rotateY(${config.value['multiDimensional'].y}deg) rotateZ(${config.value['multiDimensional'].z}deg)`
    }
  } else {
    return {}
  }
})

const onPointClick = param => {
  emits('onPointClick', param)
}

const eventEnable = computed(
  () =>
    showPositionActive.value.includes('preview') &&
    (['Picture', 'CanvasIcon', 'CircleShape', 'SvgTriangle', 'RectShape', 'ScrollText'].includes(
      config.value.component
    ) ||
      ['indicator', 'rich-text'].includes(config.value.innerType) ||
      config.value.materialPicture) &&
    config.value.events &&
    config.value.events.checked &&
    showPositionActive.value !== 'canvas-multiplexing'
)

const onWrapperClickCur = e => {
  // 指标卡为内部触发
  if (['indicator'].includes(config.value.innerType)) {
    e.preventDefault()
    e.stopPropagation()
    return
  }
  onWrapperClick(e)
}

const onWrapperClick = e => {
  if (eventEnable.value && !['edit-preview'].includes(showPositionActive.value)) {
    if (config.value.events.type === 'showHidden') {
      // 打开弹框区域
      nextTick(() => {
        dvMainStore.popAreaActiveSwitch()
      })
    } else if (config.value.events.type === 'jump') {
      const jump = config.value.events.jump
      const target = parseHttpUrl(jump?.value)
      if (!target) {
        e?.preventDefault()
        e?.stopPropagation()
        return
      }
      const url = target.href
      const jumpType = jump.type
      try {
        if ('newPop' === jumpType) {
          // 保留弹窗对站内哈希路由的独立加载逻辑，避免多层预览白屏。
          const popupUrl = jump.value.trim().startsWith('#') && target.hash ? target.hash : url
          dePreviewPopDialogRef.value.previewInit({ url: popupUrl, size: 'middle' })
        } else if ('_blank' === jumpType) {
          if (window['originOpen']) {
            window['originOpen'](url, '_blank')
          } else {
            window.open(url, '_blank')
          }
        } else {
          initOpenHandler(window.open(url, jumpType))
        }
      } catch (e) {
        console.warn('url 格式错误:' + url)
      }
    } else if (config.value.events.type === 'refreshDataV') {
      useEmitt().emitter.emit('componentRefresh')
    } else if (config.value.events.type === 'fullScreen') {
      useEmitt().emitter.emit('canvasFullscreen')
    } else if (config.value.events.type === 'download') {
      useEmitt().emitter.emit('canvasDownload')
    }
    e?.preventDefault()
    e?.stopPropagation()
  }
}

const openHandler = ref(null)
const initOpenHandler = newWindow => {
  if (openHandler?.value) {
    openHandler.value.initOpenHandler(newWindow)
  }
}
const deepScale = computed(() => scale.value / 100)
const showActive = false

const freezeFlag = computed(() => {
  return (
    isMainCanvas(props.canvasId) &&
    config.value.freeze &&
    !isMobile() &&
    scrollMain.value - config.value.style?.top > 0
  )
})

const commonParams = computed(() => {
  return {
    eventEnable: eventEnable.value,
    eventType: config.value.events.type
  }
})

const showCheck = computed(() => {
  return dvMainStore.mobileInPc && showPositionActive.value === 'edit'
})

const updateFromMobile = (e, type) => {
  if (type === 'syncPcDesign') {
    e.preventDefault()
    e.stopPropagation()
  }
  useEmitt().emitter.emit('onMobileStatusChange', {
    type: type,
    value: config.value.id
  })
}

const showPositionActive = computed(() =>
  showPosition.value === 'edit-preview' ? 'preview' : showPosition.value
)
const isIntersecting = ref(false)
const observer = ref<IntersectionObserver | null>(null)
// 移动端懒加载开关
const isMobileLazyLoadEnabled = computed(() => {
  return isMobile() || dvMainStore.inMobile || dvMainStore.mobileInPc
})
// 初始化IntersectionObserver
onMounted(() => {
  if (isMobileLazyLoadEnabled.value) {
    const wrapperInner = componentWrapperInnerRef.value
    if (wrapperInner) {
      observer.value = new IntersectionObserver(
        entries => {
          entries.forEach(entry => {
            if (entry.isIntersecting) {
              isIntersecting.value = true
              // 一旦加载完成，不再监听
              if (observer.value) {
                observer.value.unobserve(entry.target)
              }
            }
          })
        },
        {
          rootMargin: '200px 0px', // 提前200px开始加载
          threshold: 0.1
        }
      )
      observer.value.observe(wrapperInner)
    }
  }
})

// 清理Observer
onBeforeUnmount(() => {
  if (observer.value) {
    observer.value.disconnect()
  }
})
</script>

<template>
  <div
    class="wrapper-outer"
    :class="[
      showPositionActive + '-' + config.component,
      {
        'freeze-component': freezeFlag
      }
    ]"
    :id="wrapperId"
    :data-chart-runtime="chartRuntime.id"
    @mousedown="handleInnerMouseDown"
    @mouseenter="onMouseEnter"
    v-loading="downLoading"
    :element-loading-text="$t('visualization.export_loading')"
    element-loading-background="rgba(255, 255, 255, 1)"
  >
    <div
      :title="$t('visualization.sync_pc_design')"
      v-if="showCheck"
      class="refresh-from-pc"
      @click="updateFromMobile($event, 'syncPcDesign')"
    >
      <el-icon>
        <Icon name="icon_replace_outlined"><replaceOutlined class="svg-icon" /></Icon>
      </el-icon>
    </div>
    <component-edit-bar
      v-if="
        !showPositionActive.includes('canvas') && !props.isSelector && suspensionViewButtonAvailable
      "
      class="wrapper-edit-bar"
      ref="componentEditBarRef"
      :canvas-id="canvasId"
      :index="index"
      :element="config"
      :show-position="showPositionActive"
      :class="{ 'wrapper-edit-bar-active': active }"
      @componentImageDownload="htmlToImage"
      @userViewEnlargeOpen="opt => emits('userViewEnlargeOpen', opt, chartRuntime)"
      @datasetParamsInit="() => emits('datasetParamsInit')"
    ></component-edit-bar>
    <component-selector
      v-if="
        props.isSelector &&
        config.component === 'UserView' &&
        config.propValue?.innerType !== 'rich-text'
      "
      :resource-id="config.id"
    />
    <div
      class="wrapper-inner"
      :class="imageBackgroundClass(config.commonBackground, config.innerType)"
      ref="componentWrapperInnerRef"
      :id="viewDemoInnerId"
      :style="componentBackgroundStyle"
    >
      <div v-if="blurBgEnable" class="blur-bg" :style="blurBgStyle"></div>
      <div
        class="wrapper-inner-adaptor"
        :style="slotStyle"
        :class="{ 'pop-wrapper-inner': showActive, 'event-active': eventEnable }"
        @mousedown="onWrapperClickCur"
      >
        <component
          v-if="isIntersecting || !isMobileLazyLoadEnabled"
          :is="findComponent(config['component'])"
          :view="viewInfo"
          ref="component"
          class="component"
          :canvas-style-data="canvasStyleData"
          :curStyle="curStyle"
          :opt-type="optType"
          :dv-info="dvInfo"
          :dv-type="dvInfo.type"
          :canvas-view-info="canvasViewInfo"
          :style="getComponentStyleDefault(config?.style)"
          :prop-value="config?.propValue"
          :element="config"
          :request="config?.request"
          :linkage="config?.linkage"
          :show-position="showPositionActive"
          :search-count="searchCount"
          :scale="deepScale"
          :disabled="true"
          :is-edit="false"
          :suffix-id="suffixId"
          :font-family="fontFamily"
          :active="active"
          :common-params="commonParams"
          @onPointClick="onPointClick"
          @onComponentEvent="onWrapperClick"
        />
      </div>
      <!--边框背景-->
      <component
        v-if="svgInnerEnable"
        :is="commonBackgroundSvgInner?.startsWith('page_') ? LegacyCardPicture : Board"
        :style="{ color: config.commonBackground.innerImageColor, pointerEvents: 'none' }"
        :name="commonBackgroundSvgInner"
      />
    </div>
    <OpenHandler v-if="appStore.getXpackValid" ref="openHandler"></OpenHandler>
    <DePreviewPopDialog ref="dePreviewPopDialogRef"></DePreviewPopDialog>
  </div>
</template>

<style lang="less" scoped>
.pop-wrapper-inner {
  overflow: hidden;
  outline: 1px solid var(--ed-color-primary) !important;
}
.wrapper-outer {
  position: absolute;
  .refresh-from-pc {
    position: absolute;
    right: 38px;
    top: 12px;
    z-index: 2;
    font-size: 16px;
    cursor: pointer;
    color: var(--ed-color-primary);
  }
}
.wrapper-inner {
  width: 100%;
  height: 100%;
  position: relative;
  &:not(.illustration-background) {
    background-size: 100% 100% !important;
  }
  &.page-header-background {
    background-size: cover !important;
    background-position: center !important;
  }
  .wrapper-inner-adaptor {
    position: relative;
    transform-style: preserve-3d;
    width: 100%;
    height: 100%;
  }
}

:not(.illustration-background) > .blur-bg {
  width: 100%;
  height: 100%;
  background-size: 100% 100% !important;
}

.wrapper-edit-bar-active {
  display: inherit !important;
}
.preview-UserView {
  .wrapper-edit-bar {
    visibility: hidden;
  }
  &:hover .wrapper-edit-bar {
    visibility: visible;
  }
}

.multiplexing {
  .wrapper-edit-bar {
    display: inherit;
  }
}

.component {
  width: 100% !important;
  height: 100% !important;
  overflow: hidden;
}

.svg-background {
  position: absolute;
  top: 0;
  left: 0;
  z-index: 0;
  width: 100% !important;
  height: 100% !important;
}
.event-active {
  cursor: pointer;
}

.freeze-component {
  position: fixed;
  z-index: 1;
  top: var(--top-show-offset) px !important;
  left: var(--left-show-offset) px !important;
}
</style>
