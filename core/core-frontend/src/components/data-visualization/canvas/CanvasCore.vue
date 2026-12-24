<script setup lang="ts">
import { hasExactGrid, type GridRect } from '@/utils/dashboardGridPosition'
import { provideQueryScope, useLatestQuery } from '@/hooks/web/useQueryScope'

provideQueryScope(true)
const refreshQuery = useLatestQuery('canvas-refresh')
import { isChartRefreshPreview, useChartRefreshTimer } from '@/hooks/web/useChartRefreshTimer'
import { useEmitt } from '@/hooks/web/useEmitt'
import {
  getStyle,
  getComponentRotatedStyle,
  getShapeItemStyle,
  getCanvasStyle,
  syncShapeItemStyle
} from '@/utils/style'
import $ from 'jquery'
import { _$ } from '@/utils/utils'
import Area from './Area.vue'
import eventBus from '@/utils/eventBus'
import type { Handler } from 'mitt'
import { changeStyleWithScale } from '@/utils/translate'
import {
  ref,
  onMounted,
  computed,
  toRefs,
  nextTick,
  onBeforeUnmount,
  watch,
  defineAsyncComponent
} from 'vue'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { composeStoreWithOut } from '@/store/modules/data-visualization/compose'
import { contextmenuStoreWithOut } from '@/store/modules/data-visualization/contextmenu'
import { storeToRefs } from 'pinia'
import findComponent from '@/utils/components'
import { findIndex, forEach, get, isEmpty, sortBy, values } from 'lodash-es'
import {
  canvasSave,
  componentPreSort,
  findDragComponent,
  findNewComponent,
  getTabMobileMinSize,
  getTransformParams,
  isDashboard,
  isGroupOrTabCanvas,
  isMainCanvas,
  isSameCanvas,
  isTabCanvas,
  refreshOtherComponent
} from '@/utils/canvasUtils'
import { guid } from '@/views/visualized/data/dataset/form/util'
import { snapshotStoreWithOut } from '@/store/modules/data-visualization/snapshot'
import { flushCanvasDraft, hasPendingCanvasDraft } from '@/utils/canvasDraftCache'
import { adaptCurThemeCommonStyle } from '@/utils/canvasStyle'
import { activeWatermarkCheckUser } from '@/components/watermark/watermark'

const snapshotStore = snapshotStoreWithOut()
const dvMainStore = dvMainStoreWithOut()
const composeStore = composeStoreWithOut()
const contextmenuStore = contextmenuStoreWithOut()

const {
  curComponent,
  dvInfo,
  editMode,
  tabMoveOutComponentId,
  canvasState,
  mainScrollTop,
  mobileInPc
} = storeToRefs(dvMainStore)
const { editorMap, areaData, isCtrlOrCmdDown } = storeToRefs(composeStore)
const emits = defineEmits(['scrollCanvasAdjust'])
const props = defineProps({
  themes: {
    type: String,
    default: 'dark'
  },
  isEdit: {
    type: Boolean,
    default: true
  },
  canvasStyleData: {
    type: Object,
    required: true
  },
  componentData: {
    type: Array,
    required: true
  },
  popComponentData: {
    type: Array,
    required: false,
    default: () => []
  },
  canvasViewInfo: {
    type: Object,
    required: true
  },
  canvasId: {
    type: String,
    default: 'canvas-main'
  },
  dvModel: {
    type: String,
    default: 'dv'
  },
  baseWidth: {
    required: false,
    type: Number,
    default: 100
  },
  baseHeight: {
    required: false,
    type: Number,
    default: 50
  },
  baseMarginLeft: {
    required: false,
    type: Number,
    default: 20
  },
  baseMarginTop: {
    required: false,
    type: Number,
    default: 20
  },
  draggable: {
    required: false,
    default: true,
    type: Boolean
  },
  dragStart: {
    required: false,
    type: Function,
    default() {
      return {}
    }
  },
  dragging: {
    required: false,
    type: Function,
    default() {
      return {}
    }
  },
  dragEnd: {
    required: false,
    type: Function,
    default() {
      return {}
    }
  },
  resizable: {
    required: false,
    type: Boolean,
    default: true
  },
  resizeStart: {
    required: false,
    type: Function,
    default() {
      return {}
    }
  },
  resizing: {
    required: false,
    type: Function,
    default() {
      return {}
    }
  },
  resizeEnd: {
    required: false,
    type: Function,
    default() {
      return {}
    }
  },
  scale: {
    type: Number,
    required: false,
    default: 1
  },
  canvasActive: {
    type: Boolean,
    required: false,
    default: true
  },
  fontFamily: {
    type: String,
    required: false,
    default: 'inherit'
  }
})
const Shape = defineAsyncComponent(() => import('./Shape.vue'))
const DragInfo = defineAsyncComponent(
  () => import('@/components/visualization/common/DragInfo.vue')
)
const CanvasOptBar = defineAsyncComponent(
  () => import('@/components/visualization/CanvasOptBar.vue')
)
const PopArea = defineAsyncComponent(() => import('@/custom-component/pop-area/Component.vue'))
const DeGrid = defineAsyncComponent(() => import('@/components/data-visualization/DeGrid.vue'))
const DeGridScreen = defineAsyncComponent(
  () => import('@/components/data-visualization/DeGridScreen.vue')
)
const DragShadow = defineAsyncComponent(
  () => import('@/components/data-visualization/canvas/DragShadow.vue')
)
const GroupAreaShadow = defineAsyncComponent(
  () => import('@/custom-component/group-area/ComponentShadow.vue')
)
const PointShadow = defineAsyncComponent(
  () => import('@/components/data-visualization/canvas/PointShadow.vue')
)
const ContextMenu = defineAsyncComponent(() => import('./ContextMenu.vue'))
const MarkLine = defineAsyncComponent(() => import('./MarkLine.vue'))
const LinkJumpSet = defineAsyncComponent(() => import('@/components/visualization/LinkJumpSet.vue'))
const LinkageSet = defineAsyncComponent(() => import('@/components/visualization/LinkageSet.vue'))
const DatasetParamsComponent = defineAsyncComponent(
  () => import('@/custom-component/group-area/ComponentShadow.vue')
)

const {
  baseWidth,
  baseHeight,
  baseMarginLeft,
  baseMarginTop,
  draggable,
  dragStart,
  dragging,
  dragEnd,
  resizable,
  resizeStart,
  resizing,
  resizeEnd,
  isEdit,
  canvasId,
  canvasStyleData,
  componentData,
  canvasViewInfo,
  themes
} = toRefs(props)

// 通过既有 searchCount 通知图表、组合及 Tab 内组件刷新，不直接修改图表数据
const previewSearchCount = ref(0)
/**
 * 仪表板编辑页的全屏预览复用 CanvasCore，需在此补齐全局频率刷新入口
 * 仅仪表板预览模式且开启全局刷新时启动，普通编辑及大屏底层编辑画布不启动
 * 公共 hook 负责频率变更时重建计时器，以及退出预览和卸载时清理
 */
useChartRefreshTimer(
  () => ({
    enabled:
      isChartRefreshPreview('canvas', editMode.value, dvInfo.value.type) &&
      !!canvasStyleData.value.refreshViewEnable,
    interval: canvasStyleData.value.refreshTime > 0 ? canvasStyleData.value.refreshTime : 5,
    unit: canvasStyleData.value.refreshTime > 0 ? canvasStyleData.value.refreshUnit : 'minute'
  }),
  () => {
    previewSearchCount.value++
    // 非图表组件的刷新通知只由主画布发送，避免组合或 Tab 子画布重复通知
    if (isMainCanvas(canvasId.value)) {
      refreshOtherComponent(dvInfo.value.id, dvInfo.value.type, {
        queryRequest: refreshQuery.start()
      })
    }
  }
)

const mainCanvasFlag = isMainCanvas(canvasId.value)
const editorX = ref(0)
const editorY = ref(0)
const start = ref({
  // 选中区域的起点
  x: 0,
  y: 0
})
const width = ref(0)
const height = ref(0)
const isShowArea = ref(false)
const svgFilterAttrs = [
  'width',
  'height',
  'top',
  'left',
  'rotate',
  'backgroundColor',
  'borderWidth',
  'borderStyle',
  'borderColor'
]
const commonFilterAttrs = ['width', 'height', 'top', 'left', 'rotate']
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
const userViewEnlargeRef = ref(null)
const userViewEnlargeRefShow = ref(false)
const linkJumpRefShow = ref(false)
const linkageRefShow = ref(false)
const customDatasetParamsRefShow = ref(false)
const customDatasetParamsRef = ref(null)
const linkJumpRef = ref(null)
const linkageRef = ref(null)
const mainDomId = ref('editor-' + canvasId.value)

watch(
  () => dvInfo.value,
  () => {
    initWatermark()
  },
  { deep: true }
)

watch(
  [() => componentData.value.length, () => canvasStyleData.value],
  () => {
    nextTick(() => {
      initWatermark()
    })
  },
  { deep: true }
)

watch(
  () => areaData.value.components.length,
  (val, oldVal) => {
    groupAreaClickChange()
  }
)

const watermarkUpdate = () => {
  setTimeout(() => {
    initWatermark()
  })
}

const initWatermark = (waterDomId = 'editor-canvas-main') => {
  try {
    if (
      dvInfo.value.watermarkInfo &&
      dvInfo.value.watermarkInfo.settingContent &&
      isMainCanvas(canvasId.value)
    ) {
      activeWatermarkCheckUser(waterDomId, canvasId.value, curScale.value)
    }
  } catch (e) {
    console.warn('Watermarks are not supported!')
  }
}

const matrixStyle = computed(() => {
  return {
    width: baseWidth.value,
    height: baseHeight.value
  }
})

const dragInfoShow = computed(() => {
  return (
    dvInfo.value.type === 'dashboard' &&
    componentData.value.length === 0 &&
    canvasId.value === 'canvas-main'
  )
})

const curComponentId = computed(() => {
  return curComponent.value?.id || ''
})

const { emitter } = useEmitt()

// 移动 Tab 沿用预览的 1:1 内容比例，拖拽坐标仍由 getTransformParams 计算
const mobileTabEdit = computed(
  () => dashboardActive.value && mobileInPc.value && isTabCanvas(canvasId.value)
)

const curScale = computed(() => {
  // Shape 的背景边距、圆角也使用原尺寸，避免与组件内容的比例不一致
  if (mobileTabEdit.value) return 1
  if (dashboardActive.value) {
    return (canvasStyleData.value.scale * 1.2) / 100
  } else {
    return canvasStyleData.value.scale / 100
  }
})

const curBaseScale = computed(() => {
  // 图表字号、名称间距等继续按配置显示，不继承 PC 编辑缩放
  if (mobileTabEdit.value) return 1
  if (dashboardActive.value) {
    return (dvMainStore.canvasStyleData.scale * 1.2) / 100
  } else {
    return dvMainStore.canvasStyleData.scale / 100
  }
})

const pointShadowShow = computed(() => {
  return (
    canvasId.value === 'canvas-main' &&
    curComponent.value &&
    curComponent.value.canvasId !== 'canvas-main' &&
    tabMoveOutComponentId.value
  )
})

const curGap = computed(() => {
  return dashboardActive.value && canvasStyleData.value?.dashboard?.gap === 'yes'
    ? canvasStyleData.value?.dashboard?.gapSize
    : 0
})

const baseCellInfo = computed(() => {
  return {
    baseWidth: baseWidth.value,
    baseHeight: dashboardScaleWithWidth.value ? baseWidth.value * 1.6 : baseHeight.value,
    curGap: curGap.value
  }
})

const dashboardActive = computed(() => {
  return dvInfo.value.type === 'dashboard'
})

const groupCanvasActive = computed(() => {
  return isGroupOrTabCanvas(canvasId.value)
})

// 融合矩阵设计
const renderOk = ref(false)
const moveAnimate = ref(false)
const cellWidth = ref(0)
const cellHeight = ref(0)
const maxCell = ref(0)
const infoBox = ref(null)
const container = ref(null)
const positionBox = ref([])
const coordinates = ref([]) //坐标点集合

let lastTask = undefined
let isOverlay = false //是否正在交换位置
let moveTime = 100 //移动动画时间

const itemMaxY = ref(0)
let itemMaxX = 0
let snapshotTimer = ref(null)

// 根据需要需要扩充外部scroll区域也可以进行组合的功能 此方法变更为外部组件调用
const handleMouseDown = e => {
  const transformParams = getTransformParams()
  // 仪表板和预览状态不显示菜单和组创建
  if (dashboardActive.value || editMode.value === 'preview') {
    return
  }
  // 右键返回
  if (e.buttons === 2) {
    return
  }
  hideArea()
  const rectInfo = editorMap.value[canvasId.value].getBoundingClientRect()
  editorX.value = rectInfo.x
  editorY.value = rectInfo.y

  const startX = e.clientX
  const startY = e.clientY
  start.value.x = (startX - editorX.value) * transformParams.tOffsetSpeed
  start.value.y = (startY - editorY.value) * transformParams.tOffsetSpeed
  // 展示选中区域
  isShowArea.value = true

  const move = moveEvent => {
    width.value = Math.abs((moveEvent.clientX - startX) * transformParams.tOffsetSpeed)
    height.value = Math.abs((moveEvent.clientY - startY) * transformParams.tOffsetSpeed)
    if (moveEvent.clientX < startX) {
      start.value.x = (moveEvent.clientX - editorX.value) * transformParams.tOffsetSpeed
    }

    if (moveEvent.clientY < startY) {
      start.value.y = (moveEvent.clientY - editorY.value) * transformParams.tOffsetSpeed
    }
  }

  const up = e => {
    document.removeEventListener('mousemove', move)
    document.removeEventListener('mouseup', up)

    if (e.clientX == startX && e.clientY == startY) {
      hideArea()
      return
    }

    createGroup()
  }

  document.addEventListener('mousemove', move)
  document.addEventListener('mouseup', up)
}

const hideArea = () => {
  isShowArea.value = false
  width.value = 0
  height.value = 0
  composeStore.setAreaData({
    style: {
      left: 0,
      top: 0,
      width: 0,
      height: 0
    },
    components: []
  })
}

const createGroup = () => {
  // 获取选中区域的组件数据
  const areaDataLocal = getSelectArea()
  if (areaDataLocal.length <= 1) {
    hideArea()
    return
  }

  // 根据选中区域和区域中每个组件的位移信息来创建 Group 组件
  // 要遍历选择区域的每个组件，获取它们的 left top right bottom 信息来进行比较
  let top = Infinity,
    left = Infinity
  let right = -Infinity,
    bottom = -Infinity
  areaDataLocal.forEach(component => {
    let style = { left: 0, top: 0, right: 0, bottom: 0 }
    if (component.component == 'Group') {
      component.propValue?.forEach(item => {
        const rectInfo = _$(`#shape-id-${item.id}`).getBoundingClientRect()
        style.left = rectInfo.left - editorX.value
        style.top = rectInfo.top - editorY.value
        style.right = rectInfo.right - editorX.value
        style.bottom = rectInfo.bottom - editorY.value

        if (style.left < left) left = style.left
        if (style.top < top) top = style.top
        if (style.right > right) right = style.right
        if (style.bottom > bottom) bottom = style.bottom
      })
    } else {
      style = getComponentRotatedStyle(component.style)
    }

    if (style.left < left) left = style.left
    if (style.top < top) top = style.top
    if (style.right > right) right = style.right
    if (style.bottom > bottom) bottom = style.bottom
  })

  start.value.x = left
  start.value.y = top
  width.value = right - left
  height.value = bottom - top

  const areaDataStyle = {
    left,
    top,
    width: width.value,
    height: height.value
  }

  // 设置选中区域位移大小信息和区域内的组件数据
  composeStore.setAreaData({
    style: areaDataStyle,
    components: areaDataLocal
  })
  // 如果有组件被group选中 取消当前画布选中的组件
  if (areaDataLocal.length > 0) {
    dvMainStore.setCurComponent({ component: null, index: null })
    isShowArea.value = false
  }
}

const getSelectArea = () => {
  const result = []
  // 区域起点坐标
  const { x, y } = start.value
  // 计算所有的组件数据，判断是否在选中区域内
  componentData.value.forEach(component => {
    if (component.isLock || !component.isShow) return

    const styleInfo = getComponentRotatedStyle(component.style)
    if (
      x <= styleInfo.left &&
      y <= styleInfo.top &&
      styleInfo.left + styleInfo.width <= x + width.value &&
      styleInfo.top + styleInfo.height <= y + height.value
    ) {
      result.push(component)
    }
  })

  // 返回在选中区域内的所有组件
  return result
}

const handleContextMenu = event => {
  // 仪表板和预览状态不显示菜单和组创建
  if (dashboardActive.value || editMode.value === 'preview') {
    return
  }
  event.stopPropagation()
  event.preventDefault()
  // 获取鼠标的全局坐标
  const mouseX = event.clientX
  const mouseY = event.clientY

  // 右键菜单始终渲染在主画布的 editor 容器内(position:absolute)
  // 因此坐标需要相对于主画布 editor 计算。主画布右键时该容器即当前容器,
  // tab 内部画布右键时当前容器是 tab 的 editor,需改用主画布 editor 作为原点
  const mainEditor = editorMap.value['canvas-main'] || container.value
  const rect = mainEditor.getBoundingClientRect()
  const offsetX = rect.left
  const offsetY = rect.top

  // 计算鼠标相对于主画布 editor 的坐标
  let left = (mouseX - offsetX) / canvasStyleData.value.tScale
  let top = (mouseY - offsetY) / canvasStyleData.value.tScale
  // 组件处于编辑状态的时候 如富文本 不弹出右键菜单
  if (!curComponent.value || (curComponent.value && !curComponent.value.editing)) {
    if (
      curComponent.value &&
      ['VQuery'].includes(curComponent.value.component) &&
      curComponent?.value['category'] === 'base'
    ) {
      top = top * curBaseScale.value + curComponent.value.style.top * (1 - curBaseScale.value)
    }
    contextmenuStore.showContextMenu({ top, left, position: 'canvasCore' })
    const iconDom = document.getElementById('close-button')
    if (iconDom) {
      iconDom.click()
    }
  }
}

const getComponentStyle = style => {
  return getStyle(style, style.borderActive ? commonFilterAttrs : commonFilterAttrsFilterBorder)
}

const getSvgComponentStyle = style => {
  return getStyle(style, svgFilterAttrs)
}

const getShapeItemShowStyle = item => {
  return getShapeItemStyle(item, {
    dvModel: dvInfo.value.type,
    cellWidth: cellWidth.value,
    cellHeight: cellHeight.value,
    curGap: curGap.value,
    showPosition: 'edit'
  })
}

const handleInput = (element, value) => {
  if (element.component !== 'VText') {
    return
  }
  // 根据文本组件高度调整 shape 高度
  dvMainStore.setShapeStyle({
    top: null,
    left: null,
    width: null,
    height: getTextareaHeight(element, value),
    rotate: null
  })
}

const getTextareaHeight = (element, text) => {
  let { lineHeight, fontSize, height } = element.style
  if (lineHeight === '') {
    lineHeight = 1.5
  }

  const newHeight =
    (text.split('<br>').length - 1) * lineHeight * (fontSize || canvasStyleData.value.fontSize)
  return height > newHeight ? height : newHeight
}

const editStyle = computed(() => {
  if (isGroupOrTabCanvas(canvasId.value)) {
    return {
      width: '100%',
      height: '100%'
    }
  } else if (dashboardActive.value) {
    return {
      width: '100%',
      height: itemMaxY.value * cellHeight.value + 'px'
    }
  } else {
    const result = {
      ...getCanvasStyle(canvasStyleData.value, canvasId.value),
      width: changeStyleWithScale(canvasStyleData.value.width) + 'px',
      height: changeStyleWithScale(canvasStyleData.value.height) + 'px'
    }
    return result
  }
})

//融合矩阵设计
function debounce(func, time) {
  if (!isOverlay) {
    ;(function (t) {
      isOverlay = true
      setTimeout(function () {
        t()
        setTimeout(function () {
          isOverlay = false
          if (lastTask != undefined) {
            debounce(lastTask, time)
          }
        }, moveTime)
      }, time)
    })(func)
    lastTask = undefined
  } else {
    lastTask = func
  }
}

function scrollScreen(e) {
  if (e.clientY + 50 >= window.innerHeight) {
    let body = $(document.body)
    body.scrollTop(body.scrollTop() + 20)
  } else if (e.clientY <= 150) {
    let body = $(document.body)
    body.scrollTop(body.scrollTop() - 20)
  }
}

/**
 * 重置位置盒子
 *
 */
function resetPositionBox() {
  //根据当前容器的宽度来决定多少列
  itemMaxX = maxCell.value
  let rows = 36 //初始36行，后面根据需求会自动增加
  for (let i = 0; i < rows; i++) {
    let row = []

    for (let j = 0; j < maxCell.value; j++) {
      row.push({
        el: false
      })
    }
    positionBox.value.push(row)
  }
}

/**
 * 查找位置盒子
 */
function findPositionX(item) {
  const width = item.sizeX
  let resultX = 1
  let checkPointYIndex = -1 // -1 没有占用任何Y方向画布
  // 组件宽度
  let pb = positionBox.value
  if (width <= 0) return
  // 查找组件最高位置索引 component 规则 y最新为1
  componentData.value.forEach(component => {
    const componentYIndex = component.y + component.sizeY - 2
    if (checkPointYIndex < componentYIndex) {
      checkPointYIndex = componentYIndex
    }
  })

  if (checkPointYIndex < 0) {
    return 1
  } else {
    // 获取最后一列X方向数组
    const pbX = pb[checkPointYIndex]
    // 从X i位置索引开始检查 ；
    // 检查宽度为组件宽度width 检查索引终点为checkEndIndex = i + width - 1 ；
    // 退出检查条件为索引终点checkEndIndex 越界 pbX终点索引；
    for (let i = 0, checkEndIndex = width - 1; checkEndIndex < pbX.length; i++, checkEndIndex++) {
      let adaptorCount = 0
      // 定位最后一列占位位置
      for (let k = 0; k < width; k++) {
        // pbX[i + k].el === false 表示当前矩阵点位未被占用，当连续未被占用的矩阵点位宽度为width时 表示改起始点位i可用
        if (!pbX[i + k].el) {
          adaptorCount++
        }
      }
      if (adaptorCount === width) {
        resultX = i + 1
        break
      }
    }
    return resultX
  }
}

/**
 * 填充位置盒子
 */
function addItemToPositionBox(item) {
  let pb = positionBox.value
  if (item.x <= 0 || item.y <= 0) return
  for (let i = item.x - 1; i < item.x - 1 + item.sizeX; i++) {
    for (let j = item.y - 1; j < item.y - 1 + item.sizeY; j++) {
      try {
        if (pb[j][i]) {
          pb[j][i].el = item
        }
      } catch (e) {
        console.warn('addItemToPositionBox-warn:', e)
      }
    }
  }
}

function fillPositionBox(maxY) {
  let pb = positionBox.value
  maxY += 2
  for (let j = 0; j < maxY; j++) {
    if (pb[j] == undefined) {
      let row = []
      for (let i = 0; i < itemMaxX; i++) {
        row.push({
          el: false
        })
      }
      pb.push(row)
    }
  }

  itemMaxY.value = maxY
  //problem
  $(container.value).css('height', (itemMaxY.value + 2) * cellHeight.value + 'px')
}

function removeItemFromPositionBox(item) {
  let pb = positionBox.value
  if (item.x <= 0 || item.y <= 0) return
  for (let i = item.x - 1; i < item.x - 1 + item.sizeX; i++) {
    for (let j = item.y - 1; j < item.y - 1 + item.sizeY; j++) {
      try {
        if (pb[j][i]) {
          pb[j][i].el = false
        }
      } catch (e) {
        console.warn(e)
      }
    }
  }
}

/**
 * 重新计算宽度，使最小单元格能占满整个容器
 *
 */
function reCalcCellWidth() {
  //problem
  let containerWidth = container.value.offsetWidth
  let cells = Math.round(containerWidth / cellWidth.value)
  maxCell.value = cells
  itemMaxX = maxCell.value
}
function resizePlayer(item, newSize, newX = item.x) {
  removeItemFromPositionBox(item)
  let belowItems = findBelowItems(item)
  forEach(belowItems, function (upItem) {
    let canGoUpRows = canItemGoUp(upItem)

    if (canGoUpRows > 0) {
      moveItemUp(upItem, canGoUpRows)
    }
  })

  // 先清除旧位置的占位，再应用移动 Tab 校正后的位置，避免右边界裁掉最小宽度
  item.x = newX
  item.sizeX = newSize.sizeX
  item.sizeY = newSize.sizeY

  if (item.sizeX + item.x - 1 > itemMaxX) {
    item.sizeX = itemMaxX - item.x + 1
  }

  if (item.sizeY + item.y > itemMaxY.value) {
    fillPositionBox(item.y + item.sizeY)
  }
  emptyTargetCell(item)
  addItemToPositionBox(item)
  changeItemCoordinate(item)
  let canGoUpRows = canItemGoUp(item)
  if (canGoUpRows > 0) {
    moveItemUp(item, canGoUpRows)
  }
}

/**
 * 检查移动的位置，如果不合法，会自动修改
 */
function checkItemPosition(item, position) {
  position = position || {}
  position.x = position.x || item.x
  position.y = position.y || item.y

  // 检查位置
  if (item.x < 1) {
    item.x = 1
  }

  // 检查大小
  if (item.sizeX > itemMaxX) {
    item.sizeX = itemMaxX
  }

  if (item.sizeX < 1) {
    item.sizeX = 1
  }

  if (item.x + item.sizeX - 1 > itemMaxX) {
    item.x = itemMaxX - item.sizeX + 1
    if (item.x < 1) {
      item.x = 1
    }
  }

  if (item.y < 1) {
    item.y = 1
  }

  if (item.sizeY < 1) {
    item.sizeY = 1
  }

  if (item.y + item.sizeY > itemMaxY.value - 1) {
    fillPositionBox(item.y + item.sizeY - 1)
  }
}

/**
 * 移动正在拖动的元素
 */
function movePlayer(item, position) {
  removeItemFromPositionBox(item)
  let belowItems = findBelowItems(item)
  forEach(belowItems, function (upItem) {
    let canGoUpRows = canItemGoUp(upItem)
    if (canGoUpRows > 0) {
      moveItemUp(upItem, canGoUpRows)
    }
  })
  item.x = position.x
  item.y = position.y
  checkItemPosition(item, position)
  emptyTargetCell(item)
  addItemToPositionBox(item)
  changeItemCoordinate(item)
  let canGoUpRows = canItemGoUp(item)
  if (canGoUpRows > 0) {
    moveItemUp(item, canGoUpRows)
  }
}

function removeItemById(componentId, preserveLinkage = false) {
  if (componentId) {
    componentData.value.forEach((component, index) => {
      if (componentId === component['id']) {
        removeItem(index, preserveLinkage)
      }
    })
    if (!isMainCanvas(canvasId.value)) {
      nextTick(() => {
        canvasInit()
      })
    }
  }
}

function removeItemComponent(item) {
  if (item && isSameCanvas(item, canvasId.value)) {
    if (isDashboard()) {
      removeItemFromPositionBox(item)
      let belowItems = findBelowItems(item)
      forEach(belowItems, function (upItem) {
        let canGoUpRows = canItemGoUp(upItem)
        if (canGoUpRows > 0) {
          moveItemUp(upItem, canGoUpRows)
        }
      })
    }
    let checkedFields = []
    if (item.innerType === 'VQuery') {
      ;(item.propValue || []).forEach(ele => {
        checkedFields = [...ele.checkedFields, ...checkedFields]
      })
    }
    if (!!checkedFields.length) {
      setTimeout(() => {
        Array.from(new Set(checkedFields)).forEach(ele => {
          emitter.emit(`query-data-${ele}`)
        })
      }, 300)
    }
    snapshotStore.recordSnapshotCache('removeItem')
  }
}

function removeItem(index, preserveLinkage = false) {
  let item = componentData.value[index]
  if (item && isSameCanvas(item, canvasId.value)) {
    removeItemComponent(item)
    if (isMainCanvas(canvasId.value)) {
      // 主画布中存在隐藏组件 直接从原始componentData中进行删除
      dvMainStore.deleteComponentById(item.id, undefined, false, preserveLinkage)
    } else {
      componentData.value.splice(index, 1)
      if (!preserveLinkage) dvMainStore.removeCanvasComponentLinkage(item)
    }
  }
}

function addItem(item, index, preservePosition = false) {
  if (index < 0) {
    index = componentData.value.length
  }
  item._dragId = index
  checkItemPosition(item, {
    x: item.x,
    y: item.y
  })
  emptyTargetCell(item)
  addItemToPositionBox(item)
  // 移动 Tab 重建占位时保留空行；普通添加、拖拽仍执行原来的向上补位
  if (!preservePosition) {
    let canGoUpRows = canItemGoUp(item)
    if (canGoUpRows > 0) {
      moveItemUp(item, canGoUpRows)
    }
  }
}

function changeItemCoordinate(item) {
  let width = cellWidth.value * item.sizeX - baseMarginLeft.value
  let height = cellHeight.value * item.sizeY - baseMarginTop.value
  let left = cellWidth.value * (item.x - 1) + baseMarginLeft.value
  let top = cellHeight.value * (item.y - 1) + baseMarginTop.value

  let coordinate = {
    x1: left,
    x2: left + width,
    y1: top,
    y2: top + height,
    c1: left + width / 2,
    c2: top + height / 2,
    el: item
  }
  let index = findIndex(coordinates.value, function (o) {
    return o.el._dragId == item._dragId
  })
  if (index != -1) {
    coordinates.value.splice(index, 1, coordinate)
  }
}

/**
 * 清空目标位置的元素
 *
 */
function emptyTargetCell(item) {
  let belowItems = findBelowItems(item)
  forEach(belowItems, function (downItem) {
    if (downItem['_dragId'] == item['_dragId']) return
    let moveSize = item.y + item.sizeY - downItem['y']
    if (moveSize > 0) {
      moveItemDown(downItem, moveSize)
    }
  })
}

/**
 * 当前位置的item能否上浮
 */
function canItemGoUp(item) {
  let upperRows = 0
  for (let row = item.y - 2; row >= 0; row--) {
    for (let cell = item.x - 1; cell < item.x - 1 + item.sizeX; cell++) {
      if (positionBox.value[row][cell] && positionBox.value[row][cell].el) {
        return upperRows
      }
    }
    upperRows++
  }
  return upperRows
}

/**
 * 在移动之前，找到当前下移的元素的下面的元素（递归）
 */
function moveItemDown(item, size) {
  removeItemFromPositionBox(item)
  let belowItems = findBelowItems(item)
  forEach(belowItems, function (downItem) {
    if (downItem['_dragId'] == item['_dragId']) return
    let moveSize = calcDiff(item, downItem, size)
    if (moveSize > 0) {
      moveItemDown(downItem, moveSize)
    }
  })
  let targetPosition = {
    y: item.y + size
  }
  setPlayerPosition(item, targetPosition)
  checkItemPosition(item, targetPosition)
  addItemToPositionBox(item)
  changeItemCoordinate(item)
}

function setPlayerPosition(item, position) {
  position = position || {}
  let targetX = position.x || item.x
  let targetY = position.y || item.y
  item.x = targetX
  item.y = targetY
  if (item.y + item.sizeY > itemMaxY.value) {
    itemMaxY.value = item.y + item.sizeY
  }
}

/**
 * 寻找子元素到父元素的最大距离
 */
function calcDiff(parent, son, size) {
  let diffs = []
  for (let i = son.x - 1; i < son.x - 1 + son.sizeX; i++) {
    let temp_y = 0
    for (let j = parent.y - 1 + parent.sizeY; j < son.y - 1; j++) {
      if (positionBox.value[j][i] && positionBox.value[j][i].el == false) {
        temp_y++
      }
    }
    diffs.push(temp_y)
  }
  let max_diff = Math.max.apply(Math, diffs)
  size = size - max_diff
  return size > 0 ? size : 0
}

function moveItemUp(item, size) {
  removeItemFromPositionBox(item)
  let belowItems = findBelowItems(item)
  setPlayerPosition(item, {
    y: item.y - size
  })
  addItemToPositionBox(item)
  changeItemCoordinate(item)
  forEach(belowItems, function (upItem) {
    let moveSize = canItemGoUp(upItem)
    if (moveSize > 0) {
      moveItemUp(upItem, moveSize)
    }
  })
}
function findBelowItems(item) {
  let belowItems = {}
  for (let cell = item.x - 1; cell < item.x - 1 + item.sizeX; cell++) {
    for (let row = item.y - 1; row < positionBox.value.length; row++) {
      let target = positionBox.value[row][cell]
      if (target && target.el) {
        belowItems[target.el._dragId] = target.el
        break
      }
    }
  }
  return sortBy(values(belowItems), 'y')
}

const endItemMove = (_, item, index) => {
  dvMainStore.setCurComponent({ component: item, index: index })
  dvMainStore.setClickComponentStatus(true)
  dvMainStore.setInEditorStatus(true)
}

const handleMouseUp = (e, item, index) => {
  endItemMove(e, item, index)
  clearInfoBox(e)
}

const clearInfoBox = e => {
  if (isEmpty(infoBox.value)) return
  if (infoBox.value.cloneItem) {
    infoBox.value.cloneItem.remove()
  }
  if (infoBox.value.resizeItem) {
    delete infoBox.value.resizeItem['isPlayer']
    resizeEnd.value(e, infoBox.value.resizeItem, infoBox.value.resizeItem._dragId)
  }
  if (infoBox.value.moveItem) {
    dragEnd?.value(null, e, infoBox.value.moveItem, infoBox.value.moveItem._dragId)
    //problem
    infoBox.value.moveItem['show'] = true
    delete infoBox.value.moveItem['isPlayer']
  }
  infoBox.value = {}
}

const dashboardScaleWithWidth = computed(() => {
  return isDashboard() && canvasStyleData.value?.dashboardAdaptor === 'withWidth'
})
const cellInit = () => {
  // 此处向下取整 保留1位小数,why: 矩阵模式计算 x,y时 会使用 style.left/cellWidth style.top/cellWidth
  // 当初始状态细微的差距(主要是减少)都会导致 x，y 减少一个矩阵大小造成偏移,
  cellWidth.value = Math.floor((baseWidth.value + baseMarginLeft.value) * 1000) / 1000
  if (dashboardScaleWithWidth.value) {
    cellHeight.value = cellWidth.value * 1.6
  } else {
    cellHeight.value = Math.floor((baseHeight.value + baseMarginTop.value) * 1000) / 1000
  }
}

const canvasSizeInit = () => {
  if (isMainCanvas(canvasId.value)) {
    initWatermark()
  }
  cellInit()
  reCalcCellWidth()
}

const canvasInit = () => {
  cellInit()
  positionBox.value = []
  coordinates.value = [] //坐标点集合
  lastTask = undefined
  isOverlay = false //是否正在交换位置
  moveTime = 200 //移动动画时间
  itemMaxY.value = 0
  itemMaxX = 0

  reCalcCellWidth()
  resetPositionBox()
  const keepPositions =
    isDashboard() &&
    hasExactGrid(
      dvMainStore.canvasStyleData,
      canvasId.value,
      componentData.value as GridRect[],
      snapshotStore.snapshotData[snapshotStore.snapshotIndex]
    )
  // 根据高度排序
  if (isDashboard()) {
    componentPreSort(componentData.value)
  }
  let i = 0
  let timeId = setInterval(function () {
    if (i >= componentData.value.length) {
      clearInterval(timeId)
      nextTick(() => {
        moveAnimate.value = true
      })
    } else {
      let item = componentData.value[i]
      // 移动 Tab 加载/同步只重建占位，不压缩用户布局；拖拽添加仍沿用原逻辑
      addItem(item, i, keepPositions || (mobileInPc.value && isTabCanvas(canvasId.value)))
      i++
    }
  }, 1)
  renderOk.value = true
}

const afterInitOk = func => {
  let timeId = setInterval(() => {
    if (moveAnimate.value) {
      clearInterval(timeId)
      func()
    }
  }, 100)
}

const forceComputed = () => {
  // 这里强制触发复制添加计算，因为位置计算使用的是method 并没有内部样式属性变化
  // 在一些情况下无法触发重新计算导致位置偏移 cellHeight 属性是在监控中的，这里进行强制计算
  cellHeight.value = cellHeight.value + 0.001
  nextTick(function () {
    cellHeight.value = cellHeight.value - 0.001
  })
}

const maxYCount = () => {
  if (componentData.value.length === 0) {
    return 1
  } else {
    return componentData.value
      .filter(item => item.y)
      .map(item => item.y + item.sizeY) // 计算每个元素的 y + sizeY
      .reduce((max, current) => Math.max(max, current), 0)
  }
}
const addItemBox = item => {
  item.y = item.y === undefined ? maxYCount() : item.y
  syncShapeItemStyle(item, baseWidth.value, baseHeight.value)
  forceComputed()
  nextTick(() => {
    addItem(item, componentData.value.length - 1)
  })
}

const onStartResize = (e, item, index) => {
  // 移动时 换算矩阵和悬浮位置大小
  syncShapeItemStyle(item, cellWidth.value, cellHeight.value)
  if (!resizable.value) return
  resizeStart.value(e, item, index)
  if (!infoBox.value) {
    infoBox.value = {}
  }
  infoBox.value.resizeItem = item
  infoBox.value.resizeItemIndex = index

  infoBox.value.moveItem = item
  infoBox.value.moveItemIndex = index

  infoBox.value.originX = 0 // 克隆对象原始X位置
  infoBox.value.originY = 0
  infoBox.value.startX = 0
  infoBox.value.startY = 0

  infoBox.value.oldX = item.x // 实际对象原始X位置
  infoBox.value.oldY = item.y
  infoBox.value.oldSizeX = item.sizex
  infoBox.value.oldSizeY = item.sizey
}

const onStartMove = (e, item, index) => {
  // 移动时 换算矩阵和悬浮位置大小
  syncShapeItemStyle(item, cellWidth.value, cellHeight.value)
  if (!infoBox.value) {
    infoBox.value = {}
  }
  dragStart.value.call(null, e, item, index)
  infoBox.value.moveItem = item
  infoBox.value.moveItemIndex = index

  infoBox.value.originX = 0 // 克隆对象原始X位置
  infoBox.value.originY = 0
  infoBox.value.startX = 0
  infoBox.value.startY = 0

  infoBox.value.oldX = item.x // 实际对象原始X位置
  infoBox.value.oldY = item.y
  infoBox.value.oldSizeX = item.sizex
  infoBox.value.oldSizeY = item.sizey
}

const onDragging = (e, item) => {
  // item 中的 style 为当前实时的位置
  const infoBoxTemp = infoBox.value
  let moveItem = get(infoBoxTemp, 'moveItem')
  scrollScreen(e)
  if (!draggable.value) return
  dragging.value(e, moveItem, moveItem._dragId)
  //problem
  moveItem['isPlayer'] = true
  let oldX = infoBoxTemp.oldX
  let oldY = infoBoxTemp.oldY

  let newX = Math.floor(item.style.left / cellWidth.value + 1)
  let newY = Math.floor(item.style.top / cellHeight.value + 1)
  newX = newX > 0 ? newX : 1
  newY = newY > 0 ? newY : 1

  debounce(
    (function (newX, oldX, newY, oldY) {
      return function () {
        if (newX != oldX || oldY != newY) {
          movePlayer(moveItem, {
            x: newX,
            y: newY
          })

          infoBoxTemp.oldX = newX
          infoBoxTemp.oldY = newY
        }
      }
    })(newX, oldX, newY, oldY),
    10
  )
}

const onResizing = (e, item) => {
  const { width, height } = item.style
  // item 中的 style 为当前实时的位置
  const infoBoxTemp = infoBox.value
  let resizeItem = get(infoBoxTemp, 'resizeItem')
  //调整大小时
  resizing.value(e, resizeItem, resizeItem._dragId)
  resizeItem['isPlayer'] = true
  let nowSizeX =
    width % cellWidth.value > (cellWidth.value / 4) * 3
      ? Math.floor(width / cellWidth.value + 1)
      : Math.floor(width / cellWidth.value)
  let nowSizeY =
    height % cellHeight.value > (cellHeight.value / 4) * 3
      ? Math.floor(height / cellHeight.value + 1)
      : Math.floor(height / cellHeight.value)

  const mobileTab = mobileInPc.value && isTabCanvas(canvasId.value)
  if (mobileTab) {
    // 最小尺寸只约束本次缩放操作，并受当前画布列数限制
    const minSize = getTabMobileMinSize(item)
    nowSizeX = Math.min(Math.max(nowSizeX, minSize.sizeX), itemMaxX)
    nowSizeY = Math.max(nowSizeY, minSize.sizeY)
  }

  // 增加5px偏移量 防止resize时向下取整 组件向右偏移
  let newX = Math.floor((item.style.left + 5) / cellWidth.value + 1)
  let newY = Math.floor((item.style.top + 5) / cellHeight.value + 1)
  newX = newX > 0 ? newX : 1
  newY = newY > 0 ? newY : 1
  if (mobileTab) {
    // 宽度扩到最小值后同步左移，防止靠右组件再次被边界截窄
    newX = Math.min(newX, itemMaxX - nowSizeX + 1)
  }

  // 调整大小
  debounce(
    (function (newX, newY) {
      return function () {
        // 调整大小
        resizePlayer(
          resizeItem,
          { sizeX: nowSizeX, sizeY: nowSizeY },
          mobileTab ? newX : resizeItem.x
        )

        infoBoxTemp.oldSizeX = nowSizeX
        infoBoxTemp.oldSizeY = nowSizeY
        // 调整位置
        movePlayer(resizeItem, {
          x: newX,
          y: newY
        })
        infoBoxTemp.oldX = newX
        infoBoxTemp.oldY = newY
      }
    })(newX, newY),
    10
  )
}

const onMouseUp = e => {
  // startMove 中组织冒泡会导致移动事件无法传播，在这里设置（鼠标抬起）效果一致
  if (isEmpty(infoBox.value)) return
  if (infoBox.value.cloneItem) {
    infoBox.value.cloneItem.remove()
  }
  if (infoBox.value.resizeItem) {
    delete infoBox.value.resizeItem['isPlayer']
    resizeEnd.value(e, infoBox.value.resizeItem, infoBox.value.resizeItem._dragId)
  }
  if (infoBox.value.moveItem) {
    dragEnd?.value(null, e, infoBox.value.moveItem, infoBox.value.moveItem._dragId)
    //problem
    infoBox.value.moveItem['show'] = true
    delete infoBox.value.moveItem['isPlayer']
  }
  infoBox.value = {}
}

const handleDragStartMoveIn = componentInfo => {
  const moveInItemInfo = findDragComponent(componentInfo)
  // 初始的移动组件 距离左侧的位置 300 是DbToolbar 最左侧区域宽度
  moveInItemInfo.x = 300 / cellWidth.value
  // 仪表板初始移动的组件暂时不显示 在松开鼠标时再确实该组件的去留
  moveInItemInfo.isShow = false
  moveInItemInfo.id = guid()
  dvMainStore.addComponent({ component: moveInItemInfo, index: undefined })
  const adapt = dvInfo.value.type === 'dashboard' ? true : false
  if (adapt) {
    adaptCurThemeCommonStyle(moveInItemInfo)
  }
  addItemBox(moveInItemInfo)
  // 直接定位到当前画布位置
  // emits('scrollCanvasAdjust', 1)
  if (!infoBox.value) {
    infoBox.value = {}
  }
  infoBox.value.moveItem = moveInItemInfo
  infoBox.value.moveItemIndex = componentData.value.length - 1
  infoBox.value.oldX = 1 // 实际对象原始X位置
  infoBox.value.oldY = 1
}

const handleDragEnd = e => {
  // 当isShow 是false时，说明未移入画布 则需要进行清理占位
  if (infoBox.value && infoBox.value.moveItem && !infoBox.value.moveItem.isShow) {
    removeItem(componentData.value.length - 1)
    clearInfoBox(e)
  }
}

const handleDragOver = e => {
  if (!infoBox.value || !infoBox.value.moveItem) {
    return
  }
  infoBox.value.moveItem.style.left = e.pageX
  infoBox.value.moveItem.style.top = e.pageY + mainScrollTop.value
  onDragging(e, infoBox.value.moveItem, 0)
}

const getMoveItem = () => {
  return infoBox.value.moveItem
}
const userViewEnlarge = ref()
const userViewEnlargeOpen = (opt, item, runtime?) => {
  import('@/components/visualization/UserViewEnlarge.vue').then(res => {
    userViewEnlarge.value = res.default
    nextTick(() => {
      userViewEnlargeRef.value.dialogInit(
        canvasStyleData.value,
        canvasViewInfo.value[item.id],
        item,
        opt,
        { scale: curBaseScale.value, runtime }
      )
    })
  })
}

const datasetParamsInit = item => {
  customDatasetParamsRefShow.value = true
  nextTick(() => {
    customDatasetParamsRef.value?.optInit(item)
  })
}

const initSnapshotTimer = () => {
  snapshotTimer.value = setInterval(() => {
    snapshotStore.snapshotCatchToStore()
  }, 1000)
}

const flushEditorDraft = () => {
  snapshotStore.snapshotCatchToStore()
  void flushCanvasDraft()
}

const flushHiddenEditorDraft = () => {
  if (document.visibilityState === 'hidden') flushEditorDraft()
}

const confirmPendingDraft = (event: BeforeUnloadEvent) => {
  flushEditorDraft()
  // 关闭页面不会等待 IndexedDB 完成，未落盘时保留浏览器的离开确认。
  if (
    hasPendingCanvasDraft() ||
    snapshotStore.snapshotCacheTimes > 0 ||
    (!dvInfo.value.id && snapshotStore.styleChangeTimes > 0)
  ) {
    event.preventDefault()
    event.returnValue = ''
  }
}

const linkJumpSetOpen = item => {
  //跳转设置需要先触发保存
  canvasSave(() => {
    linkJumpRefShow.value = true
    nextTick(() => {
      linkJumpRef.value.dialogInit(item)
    })
  })
}
const linkageSetOpen = item => {
  //跳转设置需要先触发保存
  canvasSave(() => {
    linkageRefShow.value = true
    nextTick(() => {
      linkageRef.value.dialogInit(item)
    })
  })
}

const contextMenuShow = computed(() => {
  return isMainCanvas(canvasId.value)
})

const markLineShow = computed(() => isMainCanvas(canvasId.value))

const showGrid = computed(() => {
  return (
    Boolean(canvasStyleData.value.dashboard.showGrid) &&
    isMainCanvas(canvasId.value) &&
    isDashboard()
  )
})

const showGridScreen = computed(() => {
  return (
    Boolean(canvasStyleData.value.dashboard.showGrid) &&
    isMainCanvas(canvasId.value) &&
    !isDashboard()
  )
})

// 批量设置

const dataVBatchOptAdaptor = () => {
  dvMainStore.setBatchOptStatus(true)
  areaData.value.components.forEach(component => {
    dvMainStore.addCurBatchComponent(component)
  })
}

const itemShow = item => {
  return (
    item.isShow &&
    (item.component !== 'GroupArea' || (item.component === 'GroupArea' && !isCtrlOrCmdDown.value))
  )
}

const groupAreaShadowShow = computed(
  () =>
    componentData.value.length > 0 &&
    componentData.value[componentData.value.length - 1].component === 'GroupArea' &&
    isCtrlOrCmdDown.value
)
// 点击事件导致选择区域变更
const groupAreaClickChange = async () => {
  let groupAreaCom
  const groupAreaHis = dvMainStore.componentData.filter(ele => ele.component === 'GroupArea')
  if (groupAreaHis && groupAreaHis.length > 0) {
    groupAreaCom = groupAreaHis[0]
  }
  if (areaData.value.components.length === 0) {
    dvMainStore.setBatchOptStatus(false)
  }
  // 显示Group视括组件
  if (areaData.value.components.length > 1) {
    dataVBatchOptAdaptor()
    // 重新计算边界
    composeStore.calcComposeArea()
    if (groupAreaHis.length === 0) {
      // 如果不存在 新建视括组件
      groupAreaCom = findNewComponent('GroupArea', 'GroupArea')
      dvMainStore.addComponent({ component: groupAreaCom, index: undefined })
    }
    groupAreaCom.style.left = areaData.value.style.left
    groupAreaCom.style.top = areaData.value.style.top
    groupAreaCom.style.width = areaData.value.style.width
    groupAreaCom.style.height = areaData.value.style.height
    dvMainStore.setClickComponentStatus(true)
    dvMainStore.setCurComponent({
      component: groupAreaCom,
      index: dvMainStore.componentData.length - 1
    })
  } else if (groupAreaCom) {
    groupAreaHis.forEach(ele => {
      dvMainStore.deleteComponentById(ele.id)
    })
  }
}

// v-if 使用 内容不渲染 默认参数不起用
const popAreaAvailable = computed(
  () => canvasStyleData.value?.popupAvailable && isMainCanvas(canvasId.value)
)

const canvasEventCleanups: Array<() => void> = []

onMounted(() => {
  if (isMainCanvas(canvasId.value)) {
    initSnapshotTimer()
    document.addEventListener('visibilitychange', flushHiddenEditorDraft)
    window.addEventListener('pagehide', flushEditorDraft)
    window.addEventListener('beforeunload', confirmPendingDraft)
    initWatermark()
    dvMainStore.setEditMode('edit')
  }
  // 获取编辑器元素
  composeStore.getEditor(canvasId.value)
  const subscribe = (name: string, handler: Handler) => {
    const eventName = `${name}-${canvasId.value}`
    eventBus.on(eventName, handler)
    canvasEventCleanups.push(() => eventBus.off(eventName, handler))
  }
  subscribe('handleDragStartMoveIn', handleDragStartMoveIn)
  subscribe('handleDragEnd', handleDragEnd)
  subscribe('hideArea', hideArea)
  subscribe('removeMatrixItem', removeItem)
  subscribe('removeMatrixItemPosition', removeItemComponent)
  subscribe('removeMatrixItemById', removeItemById)
  subscribe('removeMovedMatrixItemById', id => removeItemById(id, true))
  subscribe('addDashboardItem', addItemBox)
  subscribe('snapshotChange', canvasInit)
  subscribe('doCanvasInit', canvasInit)
  subscribe('restoreDashboardGrid', () => {
    // The dashboard assistant already validated these positions. Refresh drag hit testing
    // against the new native objects without invoking the drag-and-drop compaction pass.
    positionBox.value = []
    coordinates.value = []
    resetPositionBox()
    fillPositionBox(maxYCount())
    const items = componentData.value as Array<GridRect & { _dragId?: number }>
    items.forEach((item, index) => {
      item._dragId = index
      addItemToPositionBox(item)
      changeItemCoordinate(item)
    })
  })
})

onBeforeUnmount(() => {
  if (snapshotTimer.value) {
    clearInterval(snapshotTimer.value)
    snapshotTimer.value = null
    flushEditorDraft()
    document.removeEventListener('visibilitychange', flushHiddenEditorDraft)
    window.removeEventListener('pagehide', flushEditorDraft)
    window.removeEventListener('beforeunload', confirmPendingDraft)
  }
  canvasEventCleanups.forEach(unsubscribe => unsubscribe())
  canvasEventCleanups.length = 0
})

defineExpose({
  canvasSizeInit,
  canvasInit,
  afterInitOk,
  addItemBox,
  handleDragOver,
  getMoveItem,
  handleMouseUp,
  handleMouseDown,
  findPositionX,
  watermarkUpdate
})
</script>

<template>
  <div
    :id="mainDomId"
    ref="container"
    class="editor"
    :class="{
      edit: isEdit,
      'dashboard-editor': dashboardActive,
      'group-canvas': groupCanvasActive
    }"
    :style="editStyle"
    @contextmenu="handleContextMenu"
  >
    <slot name="canvasDragTips" />
    <drag-info v-if="dragInfoShow"></drag-info>
    <canvas-opt-bar
      v-if="dvInfo.type === 'dataV'"
      :canvas-style-data="canvasStyleData"
      :component-data="componentData"
      :canvas-id="canvasId"
    ></canvas-opt-bar>
    <!-- 弹框区域 -->
    <PopArea
      v-if="popAreaAvailable"
      :dv-info="dvInfo"
      :canvas-id="canvasId"
      :canvas-style-data="canvasStyleData"
      :canvasViewInfo="canvasViewInfo"
      :pop-component-data="popComponentData"
      :scale="curBaseScale"
      :canvas-state="canvasState"
      :show-position="'popEdit'"
    ></PopArea>
    <!-- 网格线 -->
    <de-grid v-if="showGrid" :matrix-style="matrixStyle" :themes="themes"></de-grid>
    <de-grid-screen
      v-if="showGridScreen"
      :matrix-style="matrixStyle"
      :themes="themes"
    ></de-grid-screen>
    <!-- 按下时 moveItem 仅初始化拖动上下文，普通移动待 isPlayer 后显示阴影，缩放保持即时显示，避免图表内部点击闪现占位 -->
    <drag-shadow
      v-if="infoBox && infoBox.moveItem && editMode !== 'preview'"
      :style="{
        visibility: infoBox.resizeItem || infoBox.moveItem.isPlayer ? 'visible' : 'hidden'
      }"
      :base-height="dashboardScaleWithWidth ? baseWidth * 1.6 : baseHeight"
      :base-width="baseWidth"
      :cur-gap="curGap"
      :element="infoBox.moveItem"
    ></drag-shadow>

    <!--切换canvas 拖拽阴影部分-->
    <point-shadow v-if="pointShadowShow" :canvas-id="canvasId" />
    <GroupAreaShadow
      v-if="groupAreaShadowShow"
      :style="getShapeItemShowStyle(componentData[componentData.length - 1])"
    ></GroupAreaShadow>

    <!--页面组件列表展示-->
    <template v-if="componentData.length">
      <Shape
        v-for="(item, index) in componentData"
        v-show="itemShow(item)"
        :canvas-id="canvasId"
        :scale="curScale"
        :key="item.id"
        :default-style="item.style"
        :style="getShapeItemShowStyle(item)"
        :element="item"
        :index="index"
        :class="{ lock: item.isLock && editMode === 'edit' }"
        :base-cell-info="baseCellInfo"
        :canvas-active="canvasActive"
        :is-tab-move-check="mainCanvasFlag"
        @onStartResize="onStartResize($event, item, index)"
        @onStartMove="onStartMove($event, item, index)"
        @onMouseUp="onMouseUp($event)"
        @onDragging="onDragging($event, item)"
        @onResizing="onResizing($event, item)"
        @userViewEnlargeOpen="(opt, runtime) => userViewEnlargeOpen(opt, item, runtime)"
        @datasetParamsInit="datasetParamsInit(item)"
        @linkJumpSetOpen="linkJumpSetOpen(item)"
        @linkageSetOpen="linkageSetOpen(item)"
      >
        <component
          :is="findComponent(item.component)"
          v-if="item.component === 'UserView' || item['isPlugin']"
          class="component"
          :id="'component' + item.id"
          :active="item.id === curComponentId"
          :dv-type="dvInfo.type"
          :scale="curBaseScale"
          :style="getComponentStyle(item.style)"
          :prop-value="item.propValue"
          :is-edit="true"
          :view="canvasViewInfo[item.id]"
          :element="item"
          :request="item.request"
          @input="handleInput"
          :dv-info="dvInfo"
          :canvas-active="canvasActive"
          :show-position="'canvas'"
          :search-count="previewSearchCount"
          :font-family="fontFamily"
        />
        <component
          v-else-if="item.component.includes('Svg')"
          :is="findComponent(item.component)"
          :id="'component' + item.id"
          :scale="curBaseScale"
          class="component"
          :is-edit="true"
          :style="getSvgComponentStyle(item.style)"
          :prop-value="item.propValue"
          :element="item"
          :request="item.request"
          :canvas-style-data="canvasStyleData"
          :canvas-view-info="canvasViewInfo"
          :dv-info="dvInfo"
          :active="item.id === curComponentId"
          :canvas-active="canvasActive"
          :show-position="'edit'"
          :search-count="previewSearchCount"
          :font-family="fontFamily"
        />
        <component
          v-else
          :is="findComponent(item.component)"
          :id="'component' + item.id"
          :scale="curBaseScale"
          class="component"
          :is-edit="true"
          :style="getComponentStyle(item.style)"
          :curStyle="getShapeItemShowStyle(item)"
          :prop-value="item.propValue"
          :element="item"
          :request="item.request"
          :canvas-style-data="canvasStyleData"
          :canvas-view-info="canvasViewInfo"
          :dv-info="dvInfo"
          :active="item.id === curComponentId"
          :canvas-active="canvasActive"
          :show-position="'edit'"
          :search-count="previewSearchCount"
          :font-family="fontFamily"
        />
      </Shape>
    </template>
    <!-- 右击菜单 -->
    <ContextMenu v-if="contextMenuShow" show-position="canvasCore" />
    <!-- 标线 -->
    <MarkLine v-if="markLineShow" />
    <!-- 选中区域 -->
    <Area v-show="isShowArea" :start="start" :width="width" :height="height" />
    <component ref="userViewEnlargeRef" :is="userViewEnlarge"></component>
    <link-jump-set v-if="linkJumpRefShow" ref="linkJumpRef"></link-jump-set>
    <linkage-set v-if="linkageRefShow" ref="linkageRef"></linkage-set>
    <dataset-params-component
      v-if="customDatasetParamsRefShow"
      ref="customDatasetParamsRef"
    ></dataset-params-component>
  </div>
</template>

<style lang="less" scoped>
.dashboard-editor {
  min-height: 100%;
}
.editor {
  position: relative;
  margin: auto;
  background-size: 100% 100% !important;
  .lock {
    opacity: 0.5;
    &:hover {
      cursor: not-allowed;
    }
  }
}

.edit {
  .component {
    outline: none;
    width: 100%;
    height: 100%;
  }
}

.group-canvas {
  width: 100% !important;
  height: 100% !important;
}
</style>
