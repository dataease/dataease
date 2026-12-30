import { mobileAttr } from '@/custom-component/metric-board/model'
import { hasErrorContract } from '@/config/axios/error'
import { canvasRestoredChannel, checkCanvasRevision } from '@/api/visualization/canvasRevision'
import { saveWithConflict } from '@/utils/canvasSaveConflict'
import { captureCanvasSave, failCanvasEditSession } from '@/utils/canvasEditSession'
import {
  clearCanvasLinkageFilters,
  clearCanvasViewLinkageFilters,
  forEachCanvasComponent
} from '@/utils/canvasComponentTree'
import { normalizeCanvasWatermark } from '@/utils/canvasWatermark'
import { confirmCanvasLinkages, pendingCanvasLinkages } from '@/utils/canvasLinkageDraft'
import { registerMaterialPreviews, clearMaterialPreviews } from '@/utils/resourceImages'
import { resolvePreviousCardPictures } from '@/components/material/cardPictures'
import { cloneDeep } from 'lodash-es'
import componentList, {
  ACTION_SELECTION,
  BASE_CAROUSEL,
  BASE_EVENTS,
  COMMON_COMPONENT_BACKGROUND_DARK,
  COMMON_COMPONENT_BACKGROUND_LIGHT,
  COMMON_TAB_COMPONENT_BACKGROUND_DARK,
  COMMON_TAB_COMPONENT_BACKGROUND_LIGHT,
  COMMON_TAB_TITLE_BACKGROUND,
  MULTI_DIMENSIONAL
} from '@/custom-component/component-list'
import eventBus from '@/utils/eventBus'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import {
  appCanvasNameCheck,
  checkCanvasChange,
  decompression,
  dvNameCheck,
  findById,
  findCopyResource,
  recoverToPublished,
  saveCanvas,
  updateCanvas,
  updatePublishStatus
} from '@/api/visualization/dataVisualization'
import { storeToRefs } from 'pinia'
import { getPanelAllLinkageInfo } from '@/api/visualization/linkage'
import { queryVisualizationJumpInfo } from '@/api/visualization/linkJump'
import {
  getViewConfig,
  SENIOR_STYLE_SETTING_LIGHT
} from '@/views/chart/components/editor/util/chart'
import { snapshotStoreWithOut } from '@/store/modules/data-visualization/snapshot'
import { deepCopy, nameTrim } from '@/utils/utils'
import { mergeReportFilterWithLive } from '@/utils/CanvasInfoTransUtils'
import { normalizeQueryPropValue } from '@/custom-component/v-query/normalize-query-prop-value'
import { ElMessage, ElMessageBox } from 'element-plus-secondary'
import { guid } from '@/views/visualized/data/dataset/form/util'
import { ShorthandMode } from '@/components/visualization/component-background/Types'
import { formatterItem } from '@/views/chart/components/js/formatter'
import { changeRefComponentsSizeWithScalePointCircle } from '@/utils/changeComponentsSizeWithScale'
const dvMainStore = dvMainStoreWithOut()
const {
  inMobile,
  dvInfo: curDvInfo,
  canvasStyleData,
  componentData,
  canvasViewInfo,
  appData
} = storeToRefs(dvMainStore)
const snapshotStore = snapshotStoreWithOut()
import { useI18n } from '@/hooks/web/useI18n'
import { useAppearanceStoreWithOut } from '@/store/modules/appearance'
import { useCache } from '@/hooks/web/useCache'
import { isDesktop } from '@/utils/ModelUtil'
const { t } = useI18n()
const { wsCache } = useCache()

// 与仪表板 Matrix 的列数一致；下面的高度单位为网格行数，不是像素
const TAB_MOBILE_COLUMNS = 72
const TAB_MOBILE_INDICATOR_HEIGHT = 8
const TAB_MOBILE_CHART_HEIGHT = 14

// 四个字段必须完整且为有限正数，旧数据缺失或无效时才生成初始布局
export const hasMobileGeometry = component =>
  ['mx', 'my', 'mSizeX', 'mSizeY'].every(
    key => Number.isFinite(component?.[key]) && component[key] > 0
  )

// 供移动 Tab 的交互缩放使用，不用这些下限改写已经保存的移动布局
export const getTabMobileMinSize = component => {
  if (component?.innerType === 'indicator') {
    return { sizeX: TAB_MOBILE_COLUMNS / 2, sizeY: TAB_MOBILE_INDICATOR_HEIGHT }
  }
  if (component?.component === 'UserView' || component?.isPlugin) {
    return { sizeX: TAB_MOBILE_COLUMNS / 2, sizeY: TAB_MOBILE_CHART_HEIGHT }
  }
  return { sizeX: 1, sizeY: 1 }
}

/**
 * 在移动端副本上恢复 Tab 子组件布局：已有 m* 优先，缺失部分按 PC 的 y/x 排序
 * 指标默认双列，普通图表通栏；只更新运行时坐标，m* 由移动保存链回写
 */
export const initTabMobileLayout = tabComponent => {
  if (tabComponent?.component !== 'DeTabs') return
  tabComponent.propValue?.forEach(tabItem => {
    const components = tabItem.componentData || []
    const unconfigured = components
      .filter(component => !hasMobileGeometry(component))
      .sort((left, right) => left.y - right.y || left.x - right.x)
    // 新组件排在已保存布局之后，不重新排列用户调整过的组件
    let nextY = components
      .filter(hasMobileGeometry)
      .reduce((maxY, component) => Math.max(maxY, component.my + component.mSizeY), 1)
    let indicatorColumn = 0
    let indicatorRowHeight = 0
    unconfigured.forEach(component => {
      if (component.innerType === 'indicator') {
        const sizeX = TAB_MOBILE_COLUMNS / 2
        component.x = indicatorColumn * sizeX + 1
        component.y = nextY
        component.sizeX = sizeX
        // 保留原设计高度；同排指标按最高卡片换行，避免覆盖下一排
        component.sizeY = Math.max(component.sizeY || 1, TAB_MOBILE_INDICATOR_HEIGHT)
        indicatorRowHeight = Math.max(indicatorRowHeight, component.sizeY)
        indicatorColumn++
        if (indicatorColumn === 2) {
          indicatorColumn = 0
          nextY += indicatorRowHeight
          indicatorRowHeight = 0
        }
        return
      }
      if (indicatorColumn) {
        indicatorColumn = 0
        nextY += indicatorRowHeight
        indicatorRowHeight = 0
      }
      const fullRow = component.component === 'UserView' || component.isPlugin
      component.x = 1
      component.y = nextY
      component.sizeX = fullRow
        ? TAB_MOBILE_COLUMNS
        : Math.min(Math.max(component.sizeX || 1, 1), TAB_MOBILE_COLUMNS)
      component.sizeY = Math.max(component.sizeY || 1, fullRow ? TAB_MOBILE_CHART_HEIGHT : 1)
      nextY += component.sizeY
    })
    // 已配置组件直接恢复自己的移动坐标，不参与上面的默认排版
    components.filter(hasMobileGeometry).forEach(component => {
      component.x = component.mx
      component.y = component.my
      component.sizeX = component.mSizeX
      component.sizeY = component.mSizeY
    })
  })
}

/**
 * v2 将编辑缩放写入组件尺寸，v3 改为实际尺寸配合外层 transform
 * 用于标记已经使用 v3 实际尺寸模型的数据，避免重复恢复组件尺寸
 */
const DATA_V_ACTUAL_SIZE_VERSION = 1

const isValidScale = value => Number.isFinite(Number(value)) && Number(value) > 0

// 已有 tScale 代表用户当前编辑缩放，仅在缺失或非法时从旧 scale 补齐
const getTransformScale = (value, legacyScale) =>
  isValidScale(value) ? Number(value) : Number(legacyScale) / 100

/**
 * TAB 子画布不属于通用尺寸恢复函数的递归范围，只在旧 dataV 适配中单独处理
 * 这样可以覆盖 TAB 和 Group 嵌套场景，同时不改变 v3 正常缩放、预览和全屏链路
 */
const adaptLegacyDataVTabs = (componentDataRef, canvasStyleDataRef, legacyScale) => {
  componentDataRef?.forEach(component => {
    if (component.component === 'Group') {
      adaptLegacyDataVTabs(component.propValue, canvasStyleDataRef, legacyScale)
    } else if (component.component === 'DeTabs') {
      component.propValue?.forEach(tabItem => {
        if (!Array.isArray(tabItem.componentData)) return
        changeRefComponentsSizeWithScalePointCircle(
          tabItem.componentData,
          canvasStyleDataRef,
          100,
          100,
          legacyScale
        )
        adaptLegacyDataVTabs(tabItem.componentData, canvasStyleDataRef, legacyScale)
      })
    }
  })
}

const adaptDataVActualSize = (canvasStyleDataRef, componentDataRef) => {
  // 已适配或新建的 v3 大屏直接跳过，防止同一份内存数据被重复放大
  if (Number(canvasStyleDataRef.dataVActualSizeVersion) >= DATA_V_ACTUAL_SIZE_VERSION) return

  const legacyScale = Number(canvasStyleDataRef.scale)
  // 非法比例无法可靠反推实际尺寸，保留原数据和未适配状态便于后续修复
  if (!isValidScale(legacyScale)) return

  if (legacyScale !== 100) {
    const legacyScaleWidth = isValidScale(canvasStyleDataRef.scaleWidth)
      ? Number(canvasStyleDataRef.scaleWidth)
      : legacyScale
    const legacyScaleHeight = isValidScale(canvasStyleDataRef.scaleHeight)
      ? Number(canvasStyleDataRef.scaleHeight)
      : legacyScale
    const transformScale = getTransformScale(canvasStyleDataRef.tScale, legacyScale)
    const transformScaleWidth = getTransformScale(canvasStyleDataRef.tScaleWidth, legacyScaleWidth)
    const transformScaleHeight = getTransformScale(
      canvasStyleDataRef.tScaleHeight,
      legacyScaleHeight
    )

    // 旧大屏把编辑缩放写入组件尺寸，按需恢复实际尺寸并保留当前 transform 缩放
    changeRefComponentsSizeWithScalePointCircle(
      componentDataRef,
      canvasStyleDataRef,
      100,
      100,
      legacyScale
    )
    adaptLegacyDataVTabs(componentDataRef, canvasStyleDataRef, legacyScale)
    canvasStyleDataRef.scale = 100
    canvasStyleDataRef.scaleWidth = 100
    canvasStyleDataRef.scaleHeight = 100
    canvasStyleDataRef.tScale = transformScale
    canvasStyleDataRef.tScaleWidth = transformScaleWidth
    canvasStyleDataRef.tScaleHeight = transformScaleHeight
  }

  canvasStyleDataRef.dataVActualSizeVersion = DATA_V_ACTUAL_SIZE_VERSION
}

const getNewInnerPadding = (commonGap = 0) => {
  return {
    mode: ShorthandMode.Uniform,
    top: commonGap,
    right: commonGap,
    bottom: commonGap,
    left: commonGap
  }
}

const getNewBorderRadius = (commonGap = 0) => {
  return {
    mode: ShorthandMode.Uniform,
    topLeft: commonGap,
    topRight: commonGap,
    bottomLeft: commonGap,
    bottomRight: commonGap
  }
}

export function chartTransStr2Object(targetIn, copy) {
  const target = copy === 'Y' ? cloneDeep(targetIn) : targetIn
  return target
}

export function chartTransObject2Str(targetIn, copy) {
  const target = copy === 'Y' ? cloneDeep(targetIn) : targetIn
  return target
}

export function findDragComponent(componentInfo) {
  const componentInfoArray = componentInfo.split('&')
  const componentName = componentInfoArray[0]
  const innerType = componentInfoArray[1]
  return findNewComponent(componentName, innerType)
}

export function findNewComponent(componentName, innerType, staticMap?) {
  let newComponent
  componentList.forEach(comp => {
    if (comp.component === componentName || comp.component === innerType) {
      newComponent = cloneDeep(comp)
      if (['DeTabs', 'DeScreen'].includes(newComponent.component)) {
        newComponent.propValue[0].name = guid()
        newComponent['titleBackground'] = deepCopy(COMMON_TAB_TITLE_BACKGROUND)
      }
      newComponent.innerType = innerType
      if (newComponent.innerType === 'richText') {
        newComponent.propValue = {
          textValue: ''
        }
      }
      if (dvMainStore.curOriginThemes === 'light') {
        newComponent['commonBackground'] = cloneDeep(
          newComponent.component === 'DeTabs'
            ? COMMON_TAB_COMPONENT_BACKGROUND_LIGHT
            : COMMON_COMPONENT_BACKGROUND_LIGHT
        )
      } else {
        newComponent['commonBackground'] = cloneDeep(
          newComponent.component === 'DeTabs'
            ? COMMON_TAB_COMPONENT_BACKGROUND_DARK
            : COMMON_COMPONENT_BACKGROUND_DARK
        )
      }
    }
  })
  if (componentName === 'UserView') {
    const viewConfig = getViewConfig(innerType)
    newComponent.name = viewConfig?.title
    newComponent.label = viewConfig?.title
    newComponent.render = viewConfig?.render
    newComponent.isPlugin = !!staticMap
    if (newComponent.isPlugin) {
      newComponent.staticMap = staticMap
    }
  } else if (['DeDecoration', 'DynamicBackground'].includes(componentName)) {
    newComponent.style.borderWidth = 0
    newComponent.style.innerPadding = getNewInnerPadding()
  }
  return newComponent
}

export function commonHandleDragStart(e, dvModel) {
  const componentInfo = e.currentTarget?.dataset?.id || e.target.dataset.id
  if (dvModel === 'dashboard') {
    // 仪表板使用组件消息传输方式
    eventBus.emit('handleDragStartMoveIn-canvas-main', componentInfo)
  } else {
    // 大屏使用组件消息传输方式
    e.dataTransfer.setData('id', componentInfo)
  }
}
export function commonHandleDragEnd(e, dvModel) {
  if (dvModel === 'dashboard') {
    // 仪表板结束消息传输方式(用来清理未移入的组件)
    eventBus.emit('handleDragEnd-canvas-main', e)
  }
}

function isNumber(value) {
  return !isNaN(value) && typeof value === 'number'
}

function matrixAdaptor(componentItem) {
  componentItem.x = 1 + (componentItem.x - 1) * 2
  componentItem.y = 1 + (componentItem.y - 1) * 2
  componentItem.sizeX = componentItem.sizeX * 2
  componentItem.sizeY = componentItem.sizeY * 2
  componentItem['mx'] = 1 + (componentItem.mx - 1) * 2
  componentItem['my'] = 1 + (componentItem.my - 1) * 2
  componentItem['mSizeX'] = componentItem.mSizeX * 2
  componentItem['mSizeY'] = componentItem.mSizeY * 2
  if (componentItem.component === 'Group') {
    componentItem.propValue?.forEach(groupItem => {
      matrixAdaptor(groupItem)
    })
  } else if (componentItem.component === 'DeTabs') {
    componentItem.propValue?.forEach(tabItem => {
      tabItem.componentData?.forEach(tabComponent => {
        matrixAdaptor(tabComponent)
      })
    })
  }
}

export function historyItemAdaptor(
  componentItem,
  reportFilterInfo,
  attachInfo,
  canvasVersion,
  canvasInfo
) {
  componentItem['canvasActive'] = false
  if (componentItem.component === 'VQuery') {
    componentItem['freeze'] = componentItem['freeze'] || false // 冻结字段适配
  }
  // 定时报告沿用任务筛选值，图表/字段关联以当前画布为准。
  if (
    componentItem.component === 'VQuery' &&
    attachInfo?.source === 'report' &&
    !!reportFilterInfo &&
    componentItem.propValue?.forEach
  ) {
    componentItem.propValue?.forEach((filterItem, index) => {
      if (reportFilterInfo[filterItem.id]) {
        componentItem.propValue[index] = mergeReportFilterWithLive(
          filterItem,
          reportFilterInfo[filterItem.id].filterInfo
        )
      }
    })
  }
  // 历史innerPadding 转换
  if (isNumber(componentItem['commonBackground'].innerPadding)) {
    componentItem['commonBackground'].innerPadding = getNewInnerPadding(
      componentItem['commonBackground'].innerPadding
    )
  }

  // 历史borderRadius 转换
  if (isNumber(componentItem['commonBackground'].borderRadius)) {
    componentItem['commonBackground'].borderRadius = getNewBorderRadius(
      componentItem['commonBackground'].borderRadius
    )
  }
  if (componentItem.component === 'DeTabs') {
    componentItem.style['showTabTitle'] =
      componentItem.style['showTabTitle'] === undefined ? true : componentItem.style['showTabTitle']
  }

  componentItem['expand'] = componentItem['expand'] || false
  componentItem['resizeInnerKeep'] = componentItem['resizeInnerKeep'] || false

  if (componentItem.component === 'Picture') {
    componentItem.style['adaptation'] = componentItem.style['adaptation'] || 'adaptation'
  }
  // 样式设置
  componentItem.style['adaptation'] = componentItem.style['adaptation'] || 'adaptation'
  if (componentItem.style['borderActive'] === undefined) {
    componentItem.style['borderActive'] = false
    componentItem.style['borderWidth'] = 1
    componentItem.style['borderRadius'] = 5
    componentItem.style['borderStyle'] = 'solid'
    componentItem.style['borderColor'] = '#cccccc'
  } else {
    componentItem.style['borderWidth'] =
      componentItem.style['borderWidth'] === undefined ? 1 : componentItem.style['borderWidth']
    componentItem.style['borderRadius'] =
      componentItem.style['borderRadius'] === undefined ? 5 : componentItem.style['borderRadius']
    componentItem.style['borderStyle'] =
      componentItem.style['borderStyle'] === undefined
        ? 'solid'
        : componentItem.style['borderStyle']
    componentItem.style['borderColor'] =
      componentItem.style['borderColor'] === undefined
        ? '#cccccc'
        : componentItem.style['borderColor']
  }

  // public
  componentItem['dashboardHidden'] = componentItem['dashboardHidden'] || false
  componentItem['maintainRadio'] = componentItem['maintainRadio'] || false
  componentItem['multiDimensional'] =
    componentItem['multiDimensional'] || deepCopy(MULTI_DIMENSIONAL)
  componentItem['carousel'] = componentItem['carousel'] || deepCopy(BASE_CAROUSEL)
  componentItem['aspectRatio'] = componentItem['aspectRatio'] || 1
  if (componentItem.component === 'UserView') {
    componentItem.actionSelection = componentItem.actionSelection || deepCopy(ACTION_SELECTION)
  }
  // 2 为基础版本 此处需要增加仪表板矩阵密度
  if ((!canvasVersion || canvasVersion === 2) && canvasInfo?.type === 'dashboard') {
    matrixAdaptor(componentItem)
  }
  // 组件事件适配
  componentItem.events =
    componentItem.events &&
    componentItem.events.checked !== undefined &&
    componentItem.events.type !== 'displayChange'
      ? componentItem.events
      : deepCopy(BASE_EVENTS)

  componentItem.events['jump'].type = componentItem.events['jump'].type || '_blank'
  componentItem['category'] = componentItem['category'] || 'base'

  if (componentItem.component === 'DeTabs') {
    componentItem['titleBackground'] =
      componentItem['titleBackground'] || deepCopy(COMMON_TAB_TITLE_BACKGROUND)
    componentItem.style.fontStyle = componentItem.style.fontStyle || 'normal'
    componentItem.style.fontWeight = componentItem.style.fontWeight || 'normal'
    componentItem.style.textDecoration = componentItem.style.textDecoration || 'none'
    componentItem.propValue?.forEach(tabItem => {
      tabItem.componentData?.forEach(tabComponent => {
        historyItemAdaptor(tabComponent, reportFilterInfo, attachInfo, canvasVersion, canvasInfo)
      })
    })
  } else if (componentItem.component === 'Group') {
    componentItem.propValue?.forEach(groupItem => {
      historyItemAdaptor(groupItem, reportFilterInfo, attachInfo, canvasVersion, canvasInfo)
    })
  }
}

export function historyAdaptor(
  canvasStyleResult,
  canvasDataResult,
  canvasInfo,
  attachInfo,
  canvasVersion
) {
  // 旧版画布可能将运行时联动写入组件或图表请求，进入查询前统一清除。
  clearCanvasLinkageFilters(canvasDataResult)
  clearCanvasViewLinkageFilters(canvasInfo?.canvasViewInfo)
  // 防止出现主画布canvasId 不一致情况
  if (attachInfo?.resourceTable === 'snapshot') {
    canvasDataResult.forEach(componentItem => {
      componentItem.canvasId = 'canvas-main'
    })
  }
  canvasStyleResult['dvType'] = attachInfo.dvType
  if (attachInfo.dvType === 'dataV') {
    // 每次只适配当前加载的大屏，不在升级阶段批量遍历数据库
    adaptDataVActualSize(canvasStyleResult, canvasDataResult)
    // 首次赋值
    canvasStyleResult['tScale'] = canvasStyleResult['tScale'] || canvasStyleResult.scale / 100
    canvasStyleResult['tScaleWidth'] =
      canvasStyleResult['tScaleWidth'] || canvasStyleResult.scaleWidth / 100
    canvasStyleResult['tScaleHeight'] =
      canvasStyleResult['tScaleHeight'] || canvasStyleResult.scaleHeight / 100
  } else {
    canvasStyleResult['tScale'] = 1
    canvasStyleResult['tScaleWidth'] = 1
    canvasStyleResult['tScaleHeight'] = 1
  }
  const curVersion = wsCache.get('x-de-execute-version')

  // 含有定时报告过滤项每次都需要匹配
  const reportFilterInfo = canvasInfo?.reportFilterInfo
  if (canvasInfo?.checkVersion === curVersion && !reportFilterInfo) {
    return
  }
  //历史字段适配
  canvasStyleResult.component['seniorStyleSetting'] =
    canvasStyleResult.component['seniorStyleSetting'] || deepCopy(SENIOR_STYLE_SETTING_LIGHT)
  canvasStyleResult.component['seniorStyleSetting']['pagerSize'] =
    canvasStyleResult.component['seniorStyleSetting']['pagerSize'] || 14
  canvasStyleResult['fontFamily'] = canvasStyleResult['fontFamily'] || 'PingFang'
  canvasStyleResult.dashboard['showGrid'] = canvasStyleResult.dashboard['showGrid'] || false
  canvasStyleResult.dashboard['matrixBase'] = canvasStyleResult.dashboard['matrixBase'] || 4
  canvasStyleResult.dashboard['gapMode'] = canvasStyleResult.dashboard['gapMode'] || 'middle'
  canvasStyleResult.component['seniorStyleSetting'] =
    canvasStyleResult.component['seniorStyleSetting'] || deepCopy(SENIOR_STYLE_SETTING_LIGHT)

  canvasStyleResult['suspensionViewButtonAvailable'] =
    canvasStyleResult['suspensionViewButtonAvailable'] === undefined
      ? true
      : canvasStyleResult['suspensionViewButtonAvailable']

  canvasStyleResult['suspensionButtonAvailable'] =
    canvasStyleResult['suspensionButtonAvailable'] === undefined
      ? false
      : canvasStyleResult['suspensionButtonAvailable']
  canvasStyleResult['screenAdaptor'] = canvasStyleResult['screenAdaptor'] || 'widthFirst'
  canvasStyleResult['dashboardAdaptor'] =
    canvasStyleResult['dashboardAdaptor'] || 'keepHeightAndWidth'
  canvasStyleResult['refreshBrowserEnable'] =
    canvasStyleResult['refreshBrowserEnable'] === undefined
      ? false
      : canvasStyleResult['refreshBrowserEnable']
  canvasStyleResult['refreshBrowserUnit'] = canvasStyleResult['refreshBrowserUnit'] || 'minute'
  canvasStyleResult['refreshBrowserTime'] = canvasStyleResult['refreshBrowserTime'] || 5
  // 同步宽高比例(大屏使用)
  canvasStyleResult['scaleWidth'] = canvasStyleResult['scale']
  canvasStyleResult['scaleHeight'] = canvasStyleResult['scale']
  canvasStyleResult['popupAvailable'] =
    canvasStyleResult['popupAvailable'] === undefined ? true : canvasStyleResult['popupAvailable'] //兼容弹框区域开关
  canvasStyleResult['popupButtonAvailable'] =
    canvasStyleResult['popupButtonAvailable'] === undefined
      ? true
      : canvasStyleResult['popupButtonAvailable'] //兼容弹框区域按钮开关
  canvasStyleResult['dialogBackgroundColor'] = canvasStyleResult['dialogBackgroundColor'] || '#fff'
  canvasStyleResult['dialogButton'] = canvasStyleResult['dialogButton'] || '#020408'

  canvasStyleResult['component']['formatterItem'] =
    canvasStyleResult['component']['formatterItem'] || deepCopy(formatterItem)

  canvasStyleResult.component.chartColor = {
    ...canvasStyleResult.component.chartColor,
    label: {
      color: '#000000',
      fontSize: 12,
      ...(canvasStyleResult.component.chartColor?.label || {})
    },
    tooltip: {
      color: '#000000',
      fontSize: 12,
      backgroundColor: '#FFFFFF',
      ...(canvasStyleResult.component.chartColor?.tooltip || {})
    }
  }

  canvasDataResult.forEach(componentItem => {
    historyItemAdaptor(componentItem, reportFilterInfo, attachInfo, canvasVersion, canvasInfo)
  })
}

// 重置仪表板、大屏中的其他组件
export function refreshOtherComponent(dvId, busiFlag, context?) {
  const currentComponents = context?.componentData || componentData.value
  // 富文本 跑马灯组件进行刷新
  const refreshComponentList = currentComponents.filter(
    ele => ['ScrollText'].includes(ele.component) || ele.innerType === 'rich-text'
  )
  if (refreshComponentList && refreshComponentList.length > 0) {
    const refreshIdList = refreshComponentList.map(ele => ele.id)
    return findById(dvId, busiFlag, {}, context?.queryRequest)
      .then(rsp => {
        if (context?.queryRequest && !context.queryRequest.isCurrent()) return
        const canvasInfo = rsp.data
        const canvasDataResult = JSON.parse(canvasInfo.componentData)
        const canvasDataResultMap = canvasDataResult.reduce((acc, comp) => {
          acc[comp.id] = comp
          return acc
        }, {})
        // 遍历数组并替换
        for (let i = 0; i < currentComponents.length; i++) {
          const component = currentComponents[i]
          if (refreshIdList.includes(component.id) && canvasDataResultMap[component.id]) {
            if (inMobile.value) {
              currentComponents[i].propValue = canvasDataResultMap[component.id].propValue
            } else {
              const { top, left, height, width, fontSize } = currentComponents[i].style
              const { linkageFilters, outerParamsFilters, webParamsFilters } = currentComponents[i]
              canvasDataResultMap[component.id].style.top = top
              canvasDataResultMap[component.id].style.left = left
              canvasDataResultMap[component.id].style.height = height
              canvasDataResultMap[component.id].style.width = width
              canvasDataResultMap[component.id]['linkageFilters'] = linkageFilters
              canvasDataResultMap[component.id]['outerParamsFilters'] = outerParamsFilters
              canvasDataResultMap[component.id]['webParamsFilters'] = webParamsFilters
              if (fontSize) {
                canvasDataResultMap[component.id].style.fontSize = fontSize
              }
              currentComponents[i] = canvasDataResultMap[component.id]
            }
          }
        }
      })
      .catch(error => {
        if (!context?.queryRequest || context.queryRequest.isCurrent()) console.error(error)
      })
      .finally(() => context?.queryRequest?.finish())
  }
  context?.queryRequest?.finish()
}

export function initCanvasDataPrepare(dvId, params, callBack) {
  const busiFlag = params.busiFlag
  const copyFlag = busiFlag != null && busiFlag.includes('-copy')
  const busiFlagCustom = copyFlag ? busiFlag.split('-')[0] : busiFlag
  const method = copyFlag ? findCopyResource : findById
  let attachInfo = { source: params.source ? params.source : 'main' }
  if (dvMainStore.canvasAttachInfo && !!dvMainStore.canvasAttachInfo.taskId) {
    attachInfo = { source: 'report', taskId: dvMainStore.canvasAttachInfo.taskId }
    const showWatermarkExist =
      dvMainStore.canvasAttachInfo.hasOwnProperty('showWatermark') &&
      typeof dvMainStore.canvasAttachInfo.showWatermark !== 'undefined' &&
      dvMainStore.canvasAttachInfo.showWatermark !== null
    if (showWatermarkExist) {
      const enable = dvMainStore.canvasAttachInfo.showWatermark === 'true'
      attachInfo['showWatermark'] = enable
    }
  }
  attachInfo['resourceTable'] = params.resourceTable ? params.resourceTable : 'core'
  return method(dvId, busiFlagCustom, attachInfo, params.queryRequest)
    .then(res => {
      if (params.queryRequest && !params.queryRequest.isCurrent()) return
      if (params.isCurrent && !params.isCurrent()) return
      const canvasInfo = res.data
      const watermarkInfo = normalizeCanvasWatermark(canvasInfo.watermarkInfo)

      const dvInfo = {
        id: canvasInfo.id,
        name: canvasInfo.name,
        pid: canvasInfo.pid,
        status: canvasInfo.status,
        selfWatermarkStatus: canvasInfo.selfWatermarkStatus,
        type: canvasInfo.type,
        creatorName: canvasInfo.creatorName,
        updateName: canvasInfo.updateName,
        createTime: canvasInfo.createTime,
        updateTime: canvasInfo.updateTime,
        watermarkInfo: watermarkInfo,
        weight: canvasInfo.weight,
        ext: canvasInfo.ext,
        contentId: canvasInfo.contentId,
        mobileLayout: canvasInfo.mobileLayout || false
      }
      attachInfo['dvType'] = canvasInfo.type
      const canvasVersion = canvasInfo.version

      const canvasDataResult = JSON.parse(canvasInfo.componentData)
      const canvasStyleResult = JSON.parse(canvasInfo.canvasStyleData)
      const canvasViewInfoPreview = canvasInfo.canvasViewInfo
      normalizeQueryPropValue(canvasDataResult)
      historyAdaptor(canvasStyleResult, canvasDataResult, canvasInfo, attachInfo, canvasVersion)
      const curPreviewGap =
        dvInfo.type === 'dashboard' && canvasStyleResult['dashboard'].gap === 'yes'
          ? canvasStyleResult['dashboard'].gapSize
          : 0
      const appearanceStore = useAppearanceStoreWithOut()
      appearanceStore.setCurrentFont(canvasStyleResult.fontFamily)
      document.documentElement.style.setProperty(
        '--de-canvas_custom_font',
        `${canvasStyleResult.fontFamily}`
      )
      return callBack({
        canvasDataResult,
        canvasStyleResult,
        dvInfo,
        canvasViewInfoPreview,
        curPreviewGap
      })
    })
    .finally(() => params.queryRequest?.finish())
}

export async function initCanvasData(dvId, params, callBack) {
  const loading = initCanvasDataPrepare(
    dvId,
    params,
    async function ({ canvasDataResult, canvasStyleResult, dvInfo, canvasViewInfoPreview }) {
      if (!params.onlyPreview) {
        if (params.source === 'main-edit' && params.resourceTable === 'snapshot' && dvId) {
          const updating = resolvePreviousCardPictures(
            canvasDataResult,
            canvasStyleResult.dashboard?.themeColor === 'dark',
            { resourceId: dvId, resourceType: dvInfo.type, resourceTable: 'snapshot' }
          )
          if (updating) {
            await updating
            if (params.queryRequest && !params.queryRequest.isCurrent()) return
            if (params.isCurrent && !params.isCurrent()) return
          }
        }
        dvMainStore.setComponentData(canvasDataResult)
        dvMainStore.setCanvasStyle(canvasStyleResult)
        dvMainStore.updateCurDvInfo(dvInfo)
        dvMainStore.setCanvasViewInfo(canvasViewInfoPreview)
        if (params.awaitRelations) {
          dvMainStore.setNowPanelTrackInfo({})
          dvMainStore.setNowPanelJumpInfoInner({})
        }
        // 刷新联动信息
        const linkage = getPanelAllLinkageInfo(
          dvInfo.id,
          params.resourceTable,
          params.queryRequest?.fork('linkage')
        )
          .then(rsp => {
            if (params.queryRequest && !params.queryRequest.isCurrent()) return
            if (params.isCurrent && !params.isCurrent()) return
            dvMainStore.setNowPanelTrackInfo(rsp.data)
          })
          .catch(() => undefined)
        // 刷新跳转信息
        const jump = queryVisualizationJumpInfo(
          dvInfo.id,
          params.resourceTable,
          params.queryRequest?.fork('jump')
        )
          .then(rsp => {
            if (params.queryRequest && !params.queryRequest.isCurrent()) return
            if (params.isCurrent && !params.isCurrent()) return
            dvMainStore.setNowPanelJumpInfo(rsp.data)
          })
          .catch(() => undefined)
        if (params.awaitRelations) {
          await Promise.all([linkage, jump])
          if (params.queryRequest && !params.queryRequest.isCurrent()) return
        }
      }
      return callBack({ canvasDataResult, canvasStyleResult, dvInfo, canvasViewInfoPreview })
    }
  )
  // Share pages await initialization to render a persistent error; other callers keep their timing.
  if (params.awaitLoad) return loading
  void loading.catch(error => {
    if (!params.queryRequest || params.queryRequest.isCurrent()) console.error(error)
  })
}

export async function backCanvasData(dvId, mobileViewInfo, busiFlag, callBack) {
  initCanvasDataPrepare(
    dvId,
    { busiFlag },
    function ({ canvasDataResult, canvasStyleResult, canvasViewInfoPreview }) {
      const componentDataCopy = canvasDataResult.filter(ele => !!ele.inMobile)
      const componentDataId = componentDataCopy.map(ele => ele.id)
      componentData.value.forEach(ele => {
        ele.inMobile = componentDataId.includes(ele.id)
        if (ele.inMobile) {
          const { mx, my, mSizeX, mSizeY, mEvents, mCommonBackground } = componentDataCopy.find(
            itx => itx.id === ele.id
          )
          ele.mx = mx
          ele.my = my
          ele.mSizeX = mSizeX
          ele.mSizeY = mSizeY
          ele.mEvents = mEvents
          ele.mCommonBackground = mCommonBackground
        }
      })
      Object.keys(canvasViewInfoPreview).forEach(key => {
        if (
          canvasViewInfo.value[key] &&
          canvasViewInfoPreview[key] &&
          !canvasViewInfo.value[key].configError &&
          !canvasViewInfoPreview[key].configError
        ) {
          const { customAttrMobile, customStyleMobile } = canvasViewInfoPreview[key]
          // 此处作为还原移动设计使用
          canvasViewInfo.value[key]['customStyleMobile'] = customStyleMobile
          canvasViewInfo.value[key]['customAttrMobile'] = customAttrMobile
        }
      })
      dvMainStore.setComponentData(componentData.value)
      const canvasStyleDataCopy = cloneDeep(canvasStyleData.value)
      if (!canvasStyleDataCopy.mobileSetting) {
        canvasStyleDataCopy.mobileSetting = {
          backgroundColorSelect: false,
          background: '',
          color: '#ffffff',
          backgroundImageEnable: false,
          customSetting: false
        }
      } else {
        canvasStyleDataCopy.mobileSetting = canvasStyleResult.mobileSetting
      }
      dvMainStore.setCanvasStyle(canvasStyleDataCopy)
      callBack()
    }
  )
}

export function initCanvasDataMobile(dvId, params, callBack) {
  const loading = initCanvasDataPrepare(
    dvId,
    params,
    function ({ canvasDataResult, canvasStyleResult, dvInfo, canvasViewInfoPreview }) {
      const componentData = canvasDataResult.filter(ele => !!ele.inMobile)
      canvasDataResult.forEach(ele => {
        const {
          mx,
          my,
          mSizeX,
          mSizeY,
          mStyle,
          mEvents,
          mCommonBackground,
          style,
          propValue,
          events,
          commonBackground
        } = ele
        ele.x = mx
        ele.y = my
        ele.sizeX = mSizeX
        ele.sizeY = mSizeY
        ele.style = mStyle || style
        ele.events = mEvents || events
        ele.commonBackground = mCommonBackground || commonBackground
        if (ele.component === 'VQuery' && Array.isArray(ele.propValue)) {
          ele.propValue.forEach(queryItem => {
            queryItem.placeholder = queryItem.mPlaceholder || queryItem.placeholder
            queryItem.queryConditionWidth =
              queryItem.mQueryConditionWidth || queryItem.queryConditionWidth
          })
        }
        if (ele.component === 'DeTabs') {
          ele.propValue?.forEach(tabItem => {
            tabItem.componentData?.forEach(tabComponent => {
              tabComponent.style = tabComponent.mStyle || tabComponent.style
              tabComponent.events = tabComponent.mEvents || tabComponent.events
              tabComponent.commonBackground =
                tabComponent.mCommonBackground || tabComponent.commonBackground
            })
          })
          // 实际移动预览与移动设计器共用布局恢复规则
          initTabMobileLayout(ele)
        }
      })
      if (!!canvasViewInfoPreview) {
        Object.keys(canvasViewInfoPreview).forEach(key => {
          const viewInfo = canvasViewInfoPreview[key]
          if (viewInfo.configError) return
          const { customAttrMobile, customStyleMobile } = viewInfo
          viewInfo['customAttr'] =
            viewInfo.type === 'metric-board'
              ? mobileAttr(viewInfo.customAttr, customAttrMobile)
              : customAttrMobile || viewInfo['customAttr']
          viewInfo['customStyle'] = customStyleMobile || viewInfo['customStyle']
        })
      }
      dvMainStore.setComponentData(componentData)
      dvMainStore.setCanvasStyle(canvasStyleResult)
      dvMainStore.updateCurDvInfo(dvInfo)
      dvMainStore.setCanvasViewInfo(canvasViewInfoPreview)
      // 刷新联动信息
      getPanelAllLinkageInfo(dvInfo.id, params.resourceTable, params.queryRequest?.fork('linkage'))
        .then(rsp => {
          if (params.queryRequest && !params.queryRequest.isCurrent()) return
          dvMainStore.setNowPanelTrackInfo(rsp.data)
        })
        .catch(() => undefined)
      // 刷新跳转信息
      queryVisualizationJumpInfo(dvInfo.id, 'snapshot', params.queryRequest?.fork('jump'))
        .then(rsp => {
          if (params.queryRequest && !params.queryRequest.isCurrent()) return
          dvMainStore.setNowPanelJumpInfo(rsp.data)
        })
        .catch(() => undefined)
      return callBack({
        canvasDataResult: componentData,
        canvasStyleResult,
        dvInfo,
        canvasViewInfoPreview
      })
    }
  )
  // Share pages await initialization to render a persistent error; other callers keep their timing.
  if (params.awaitLoad) return loading
  void loading.catch(error => {
    if (!params.queryRequest || params.queryRequest.isCurrent()) console.error(error)
  })
}

export function checkCanvasChangePre(callBack) {
  const save = captureCanvasSave(dvMainStore, () => curDvInfo.value)
  if (!save) return
  const complete = () => {
    if (save.isCurrent()) callBack()
  }
  // do pre
  const isUpdate = curDvInfo.value.id && curDvInfo.value.optType !== 'copy'
  // 桌面版为单人模式不需要检查
  if (isUpdate && !isDesktop()) {
    const params = { ...curDvInfo.value, watermarkInfo: null }
    const tips =
      (curDvInfo.value.type === 'dashboard'
        ? t('work_branch.dashboard')
        : t('work_branch.big_data_screen')) + t('visualization.save_conflict_tips')
    checkCanvasChange(params).then(rsp => {
      if (!save.isCurrent()) return
      if (hasErrorContract(rsp)) {
        // New servers check under a lock at save time. Old servers keep their original precheck.
        complete()
        return
      }
      if (rsp && rsp.data === 'Repeat') {
        ElMessageBox.confirm(tips, {
          confirmButtonType: 'danger',
          type: 'warning',
          autofocus: false,
          showClose: false
        }).then(() => {
          complete()
        })
      } else {
        complete()
      }
    })
  } else {
    complete()
  }
}

interface CanvasRevision {
  id: string | number
  contentId?: string | null
}

interface CanvasPublishTarget extends CanvasRevision {
  name: string
  type: string
  mobileLayout: boolean
  activeViewIds: (string | number)[]
}

const isCurrentCanvasRevision = ({ id, contentId }: CanvasRevision) =>
  String(curDvInfo.value.id) === String(id) &&
  (curDvInfo.value.contentId ?? null) === (contentId ?? null)

const getCanvasPublishTarget = (
  { id, contentId, name, type, mobileLayout }: Omit<CanvasPublishTarget, 'activeViewIds'>,
  components: typeof componentData.value
): CanvasPublishTarget => {
  const activeViewIds: CanvasPublishTarget['activeViewIds'] = []
  findAllViewsId(components, activeViewIds)
  return { id, contentId, name, type, mobileLayout, activeViewIds }
}

export async function changeCanvasPublishStatus(
  status: 0 | 1,
  target = getCanvasPublishTarget(curDvInfo.value, componentData.value)
) {
  const { contentId, ...data } = target
  await updatePublishStatus({ ...data, status, ...checkCanvasRevision(contentId) })
  if (isCurrentCanvasRevision(target)) {
    dvMainStore.updateDvInfoCall(status)
    ElMessage.success(
      t(status ? 'visualization.published_success' : 'visualization.cancel_publish_tips')
    )
  }
}

export async function recoverPublishedCanvas() {
  const { id, type, name, pid, contentId } = curDvInfo.value
  const revision = { id, contentId }
  await recoverToPublished({ id, type, name, ...checkCanvasRevision(contentId) })
  if (typeof BroadcastChannel !== 'undefined') {
    const channel = new BroadcastChannel(canvasRestoredChannel)
    channel.postMessage(String(id))
    channel.close()
  }
  if (!isCurrentCanvasRevision(revision)) return
  await snapshotStore.clearCanvasDraft(id)
  if (isCurrentCanvasRevision(revision)) {
    dvMainStore.restorePanelTrackInfo({})
    return { id, pid }
  }
}

export async function canvasSave(
  callBack: (target: CanvasPublishTarget, isCurrent: () => boolean) => unknown
) {
  return canvasSaveWithParams(null, callBack)
}

export async function canvasSaveWithParams(params, callBack) {
  // 会话快照在保存入口捕获；切走或文档被替换后不再回写当前编辑器。
  const save = captureCanvasSave(dvMainStore, () => curDvInfo.value)
  if (!save) return
  const savingDvInfo = curDvInfo.value
  const sourceResourceId = savingDvInfo.id
  nameTrim(savingDvInfo, t('components.length_1_64_characters'))
  dvMainStore.removeGroupArea()
  const componentDataToSave = cloneDeep(componentData.value)
  const canvasViewInfoToSave = cloneDeep(canvasViewInfo.value)
  const invalidatedLinkageViewIds = { ...dvMainStore.invalidatedLinkageViewIds }
  const canvasLinkages = pendingCanvasLinkages(
    dvMainStore.canvasLinkageBaseline,
    dvMainStore.nowPanelTrackInfo,
    canvasViewInfoToSave,
    invalidatedLinkageViewIds
  )
  clearCanvasLinkageFilters(componentDataToSave)
  clearCanvasViewLinkageFilters(canvasViewInfoToSave)
  const newContentId = guid()
  const canvasInfo = {
    canvasStyleData: JSON.stringify(canvasStyleData.value),
    componentData: JSON.stringify(componentDataToSave),
    canvasViewInfo: canvasViewInfoToSave,
    appData: cloneDeep(appData.value),
    ...cloneDeep(savingDvInfo),
    ...(canvasLinkages.length && { canvasLinkages }),
    checkVersion: wsCache.get('x-de-execute-version'),
    contentId: newContentId,
    ...checkCanvasRevision(savingDvInfo.contentId),
    watermarkInfo: null
  }

  let dsNameCheck = 'success'
  if (canvasInfo.appData) {
    await appCanvasNameCheck({
      datasetFolderPid: canvasInfo.datasetFolderPid,
      datasetFolderName: canvasInfo.datasetFolderName
    }).then(rsp => {
      dsNameCheck = rsp.data
    })
  }
  if (!save.isCurrent()) return
  if (dsNameCheck === 'repeat') {
    ElMessage.error('数据集分组名称已存在')
    return
  }
  const method = sourceResourceId && canvasInfo.optType !== 'copy' ? updateCanvas : saveCanvas
  if (method === updateCanvas) {
    await dvNameCheck({
      opt: 'edit',
      nodeType: 'leaf',
      name: canvasInfo.name,
      type: canvasInfo.type,
      id: sourceResourceId
    })
  }
  if (!save.isCurrent()) return
  return saveWithConflict(canvasInfo, method, () =>
    ElMessageBox.confirm(
      (curDvInfo.value.type === 'dashboard'
        ? t('work_branch.dashboard')
        : t('work_branch.big_data_screen')) + t('visualization.save_conflict_tips'),
      { confirmButtonType: 'danger', type: 'warning', autofocus: false, showClose: false }
    )
  ).then(async res => {
    // 保存成功后先取消旧资源的待写任务，再更新 ID，避免草稿被延迟任务恢复。
    // 新资源还没有 ID 时不能传 undefined，否则会触发清理当前资源的默认参数。
    if (sourceResourceId !== undefined && sourceResourceId !== null && sourceResourceId !== '') {
      await snapshotStore.clearCanvasDraft(sourceResourceId)
    }
    if (
      method === saveCanvas &&
      res.data !== undefined &&
      res.data !== null &&
      res.data !== '' &&
      String(res.data) !== String(sourceResourceId)
    ) {
      await snapshotStore.clearCanvasDraft(res.data)
    }
    // 写请求已发出时允许完成；切换会话后不再更新当前文档或执行页面回调。
    if (!save.isCurrent()) return res
    if (
      curDvInfo.value !== savingDvInfo ||
      String(curDvInfo.value.id) !== String(sourceResourceId)
    ) {
      return res
    }
    if (method === updateCanvas) {
      // saveCanvas 为初次保存 状态为0 updateCanvas为二次保存状态为2 当存在传入状态时，则修改对应的传入状态
      const status = params?.status ? params.status : res.data?.status
      dvMainStore.updateDvInfoCall(status, null, newContentId)
    } else {
      dvMainStore.updateDvInfoCall(0, res.data, newContentId)
    }
    dvMainStore.confirmLinkageChanges(invalidatedLinkageViewIds)
    confirmCanvasLinkages(dvMainStore.canvasLinkageBaseline, canvasLinkages)
    save.saved(curDvInfo.value.id)
    if (canvasInfo.materialBundle) {
      delete curDvInfo.value.materialBundle
      try {
        await initCanvasData(
          curDvInfo.value.id,
          {
            busiFlag: curDvInfo.value.type,
            resourceTable: 'snapshot',
            awaitLoad: true,
            isCurrent: save.isCurrent
          },
          () => undefined
        )
      } catch (error) {
        if (save.isCurrent()) {
          dvMainStore.setAppDataInfo(null)
          dvMainStore.setDataPrepareState(false)
          failCanvasEditSession(dvMainStore)
          ElMessage.error(t('visualization.saved_reload_failed'))
        }
        throw error
      }
      if (!save.isCurrent()) return res
      clearMaterialPreviews()
      snapshotStore.resetSnapshot()
    }
    snapshotStore.resetStyleChangeTimes()
    const savedId = method === updateCanvas ? sourceResourceId : res.data
    return callBack(
      getCanvasPublishTarget({ ...canvasInfo, id: savedId }, componentDataToSave),
      save.isCurrent
    )
  })
}

const httpUrlReg = /^https?:\/\//i
const urlProtocolReg = /^([a-z][a-z0-9+.-]*):/i
// 单标签主机与自定义协议有歧义，带端口时需显式填写 HTTP/HTTPS。
const hostPortWithoutProtocolReg =
  /^(?:localhost\.?|\[[^\]]+\]|[a-z0-9-]+(?:\.[a-z0-9-]+)+\.?):\d+(?:[/?#]|$)/i

export type ExternalLinkUrlStatus = 'valid' | 'empty' | 'unsupportedProtocol' | 'invalid'

export interface ExternalLinkUrlResult {
  valid: boolean
  url: string
  status: ExternalLinkUrlStatus
  protocol?: string
}

const isValidHttpUrl = url => {
  try {
    const parsedUrl = new URL(url)
    return /^https?:$/.test(parsedUrl.protocol) && !!parsedUrl.hostname
  } catch {
    return false
  }
}

const getUrlProtocol = url => {
  if (hostPortWithoutProtocolReg.test(url)) {
    return ''
  }
  return url.match(urlProtocolReg)?.[1]?.toLowerCase() || ''
}

export function normalizeExternalLinkUrl(url): ExternalLinkUrlResult {
  const rawUrl = `${url ?? ''}`.trim()
  if (!rawUrl) {
    return {
      valid: false,
      url: rawUrl,
      status: 'empty'
    }
  }

  if (rawUrl.includes('\t') || rawUrl.includes('\r') || rawUrl.includes('\n')) {
    return {
      valid: false,
      url: rawUrl,
      status: 'invalid'
    }
  }

  if (httpUrlReg.test(rawUrl)) {
    const valid = isValidHttpUrl(rawUrl)
    return {
      valid,
      url: rawUrl,
      status: valid ? 'valid' : 'invalid'
    }
  }

  const protocol = getUrlProtocol(rawUrl)
  if (protocol) {
    return {
      valid: false,
      url: rawUrl,
      status: ['http', 'https'].includes(protocol) ? 'invalid' : 'unsupportedProtocol',
      protocol
    }
  }

  const normalizedUrl = rawUrl.startsWith('//') ? `http:${rawUrl}` : `http://${rawUrl}`
  const valid = isValidHttpUrl(normalizedUrl)
  return {
    valid,
    url: valid ? normalizedUrl : rawUrl,
    status: valid ? 'valid' : 'invalid'
  }
}

export function checkAddHttp(url) {
  const result = normalizeExternalLinkUrl(url)
  return result.valid ? result.url : url
}

export function setIdValueTrans(from, to, content, colList) {
  if (!content) {
    return content
  }
  const nameIdMap = new Map(colList.map(item => [String(item[from]), item[to]]))
  return content.replace(/\[(.+?)\]/g, (token, key) => {
    return nameIdMap.has(key) ? String(nameIdMap.get(key) ?? '') : token
  })
}

export function isMainCanvas(canvasId) {
  return canvasId === 'canvas-main'
}
// 检查是否可以加入到分组
export function checkJoinGroup(item) {
  if (item.component === 'DeTabs') {
    let result = true
    item.propValue?.forEach(tabItem => {
      tabItem.componentData?.forEach(tabComponent => {
        if (tabComponent.component === 'Group') {
          result = false
        }
      })
    })
    return result
  } else {
    return true
  }
}
// 检查是否可以移入tab
export function checkJoinTab(item) {
  if (item.component === 'Group') {
    let result = true
    item.propValue?.forEach(groupItem => {
      if (groupItem.component === 'DeTabs') {
        result = false
      }
    })
    return result
  } else {
    return true
  }
}

// 目前仅允许group中还有一层Tab 或者 Tab中含有一层group
export function itemCanvasPathCheck(item, checkType) {
  if (checkType === 'canvas-main') {
    return isMainCanvas(item.canvasId)
  }
  const pathMap = {}
  componentData.value.forEach(componentItem => {
    canvasIdMapCheck(componentItem, null, pathMap)
  })

  // 父组件是Tab且在group中
  if (checkType === 'pTabGroup') {
    return Boolean(
      pathMap[item.id] &&
        pathMap[item.id].component === 'DeTabs' &&
        pathMap[pathMap[item.id].id] &&
        pathMap[pathMap[item.id].id].component === 'Group'
    )
  }
  // 当前组件是group且在Tab中
  if (checkType === 'groupInTab') {
    return Boolean(
      item.component === 'Group' &&
        pathMap[pathMap[item.id].id] &&
        pathMap[pathMap[item.id].id].component === 'DeTabs'
    )
  }

  // 当前组件是Tab且在Group中
  if (checkType === 'tabInGroup') {
    return Boolean(
      item.component === 'DeTabs' && pathMap[item.id] && pathMap[item.id].component === 'Group'
    )
  }
  return false
}

export function canvasIdMapCheck(item, pItem, pathMap) {
  pathMap[item.id] = pItem
  if (item.component === 'DeTabs') {
    item.propValue?.forEach(tabItem => {
      tabItem.componentData?.forEach(tabComponent => {
        canvasIdMapCheck(tabComponent, item, pathMap)
      })
    })
  } else if (item.component === 'Group') {
    item.propValue?.forEach(groupItem => {
      canvasIdMapCheck(groupItem, item, pathMap)
    })
  }
}

export function isSameCanvas(item, canvasId) {
  return item.canvasId === canvasId
}

export function isGroupOrTabCanvas(canvasId) {
  return isGroupCanvas(canvasId) || isTabCanvas(canvasId)
}

export function isGroupCanvas(canvasId) {
  return canvasId && canvasId.includes('Group')
}

export function isTabCanvas(canvasId) {
  return canvasId && !canvasId.includes('Group') && !isMainCanvas(canvasId)
}

export function findComponentIndexByIdWithFilterHidden(
  componentId,
  componentDataMatch = componentData.value
) {
  let indexResult = -1
  componentDataMatch
    .filter(item => !item.dashboardHidden)
    .forEach((component, index) => {
      if (component.id === componentId) {
        indexResult = index
      }
    })
  return indexResult
}

export function findComponentIndexById(componentId, componentDataMatch = componentData.value) {
  let indexResult = -1
  componentDataMatch.forEach((component, index) => {
    if (component.id === componentId) {
      indexResult = index
    }
  })
  return indexResult
}

export function canvasChangeAdaptor(component, matrixBase, usePointShadow = false) {
  const targetDomComponent = document.querySelector(
    usePointShadow ? '#point-shadow-main' : '#shape-id-' + component.id
  )
  const componentWidth = targetDomComponent['offsetWidth']
  const componentHeight = targetDomComponent['offsetHeight']
  component.sizeX = Math.round(componentWidth / matrixBase.baseWidth)
  component.sizeY = Math.round(componentHeight / matrixBase.baseHeight)
  component.style.width = componentWidth
  component.style.height = componentHeight
  if (usePointShadow) {
    const componentLeft = targetDomComponent['offsetLeft']
    const componentTop = targetDomComponent['offsetTop']
    component.x = Math.round(componentLeft / matrixBase.baseWidth)
    component.y = Math.round(componentTop / matrixBase.baseHeight)
    component.style.left = componentLeft
    component.style.height = componentTop
  }
}

export function findAllViewsId(componentData, idArray) {
  forEachCanvasComponent(componentData, item => {
    if (item.component === 'UserView' && item.innerType !== 'VQuery' && item.id != null) {
      idArray.push(item.id)
    }
  })
}

export function markTreeFolder(elementInfo) {
  if (elementInfo) {
    if (elementInfo instanceof Array) {
      elementInfo.forEach(elementSon => {
        elementSon['disabled'] = !elementSon['leaf']
        if (elementSon['children']) {
          markTreeFolder(elementSon['children'])
        }
      })
    } else {
      elementInfo['disabled'] = !elementInfo['leaf']
    }
  }
}

export function filterEmptyFolderTree(nodes) {
  // 递归过滤树节点数据，只显示包含子文件夹或文件的文件夹
  return nodes.filter(node => {
    if (node.leaf) {
      return true
    } else if (node.children && node.children.length > 0) {
      // 如果节点有子节点，继续递归过滤子节点
      node.children = filterEmptyFolderTree(node.children)
      return true
    } else {
      return false // 不显示空文件夹
    }
  })
}

export function findParentIdByChildIdRecursive(tree, targetChildId) {
  function findParentId(node, targetChildId) {
    if (node.children) {
      for (const childNode of node.children) {
        if (childNode.id === targetChildId) {
          return node.id // 找到匹配的子节点，返回其父节点的 ID
        }
        const parentId = findParentId(childNode, targetChildId)
        if (parentId !== null) {
          return parentId // 在子节点中找到匹配的父节点
        }
      }
    }
    return null // 没有找到匹配的子节点
  }

  for (const node of tree) {
    const parentId = findParentId(node, targetChildId)
    if (parentId !== null) {
      return parentId // 在整个树中找到匹配的父节点
    }
  }

  return null // 没有找到匹配的子节点
}

export async function decompressionPre(params, callBack, isCurrent = () => true) {
  const response = await decompression(params)
  if (!isCurrent()) return
  const deTemplateDataTemp = response.data
  const sourceComponentData = JSON.parse(deTemplateDataTemp['componentData'])
  const canvasViewInfo = deTemplateDataTemp['canvasViewInfo']
  clearCanvasViewLinkageFilters(canvasViewInfo)
  const appData = deTemplateDataTemp['appData']
  const sourceCanvasStyle = JSON.parse(deTemplateDataTemp['canvasStyleData'])
  sourceComponentData.forEach(componentItem => {
    // 2 为基础版本 此处需要增加仪表板矩阵密度
    if (
      (!deTemplateDataTemp.version || deTemplateDataTemp.version === 2) &&
      deTemplateDataTemp.type === 'dashboard'
    ) {
      matrixAdaptor(componentItem)
    }
  })
  //历史字段适配
  sourceCanvasStyle.component['seniorStyleSetting'] =
    sourceCanvasStyle.component['seniorStyleSetting'] || deepCopy(SENIOR_STYLE_SETTING_LIGHT)
  sourceCanvasStyle['scaleWidth'] = sourceCanvasStyle['scale']
  sourceCanvasStyle['scaleHeight'] = sourceCanvasStyle['scaleHeight']
  const deTemplateData = {
    canvasStyleData: sourceCanvasStyle,
    componentData: sourceComponentData,
    canvasViewInfo,
    appData: appData,
    materialBundle: deTemplateDataTemp.materialBundle,
    materialSourceTemplateId: deTemplateDataTemp.materialSourceTemplateId,
    baseInfo: {
      preName: deTemplateDataTemp.name,
      dvType: deTemplateDataTemp.type
    }
  }
  normalizeQueryPropValue(deTemplateData.componentData)
  historyAdaptor(
    deTemplateData.canvasStyleData,
    deTemplateData.componentData,
    null,
    { resourceTable: 'snapshot', dvType: deTemplateData.baseInfo.dvType },
    null
  )
  registerMaterialPreviews(deTemplateData.materialBundle)
  return callBack(deTemplateData)
}

export function isDashboard() {
  return curDvInfo.value.type === 'dashboard'
}

export function trackBarStyleCheck(element, trackbarStyle, _scale, trackMenuNumber) {
  const { width, height } = element.style
  const widthReal = width
  const heightReal = height
  // 浮窗高度
  function calculateTrackHeight(trackMenuNumber) {
    if (trackMenuNumber === 2) {
      return 75
    } else {
      const increment = Math.floor(trackMenuNumber - 2) * 35
      return 75 + increment
    }
  }
  if (trackbarStyle.left < 0) {
    trackbarStyle.left = 0
  } else if (widthReal - trackbarStyle.left < 60) {
    trackbarStyle.left = trackbarStyle.left - 60
  }
  const trackMenuHeight = calculateTrackHeight(trackMenuNumber)
  if (trackbarStyle.top < 0) {
    trackbarStyle.top = 0
  } else if (trackbarStyle.top + trackMenuHeight + 60 > heightReal) {
    trackbarStyle.top = trackbarStyle.top - trackMenuHeight
  }
}

// 优化仪表板图层排序 根据所处的Y轴位置预先进行排序再渲染矩阵 防止出现串位
export function componentPreSort(componentData) {
  if (componentData && Array.isArray(componentData)) {
    componentData.sort((c1, c2) => c1.y - c2.y)
    componentData.forEach(componentItem => {
      if (componentItem.component === 'DeTabs') {
        componentItem.propValue?.forEach(tabItem => {
          componentPreSort(tabItem.componentData)
        })
      }
    })
  }
}

export function maxYComponentCount() {
  if (componentData.value.length === 0) {
    return 1
  } else {
    return componentData.value
      .filter(item => item.y)
      .map(item => item.y + item.sizeY) // 计算每个元素的 y + sizeY
      .reduce((max, current) => Math.max(max, current), 0)
  }
}

export function componentSwitch(componentData, changeComponent) {
  componentData.map(obj => (obj.id === changeComponent.id ? changeComponent : obj))
}

export function findComponentById(componentId) {
  let result
  componentData.value.forEach(item => {
    if (item.id === componentId) {
      result = item
    } else if (item.component === 'Group') {
      item.propValue?.forEach(groupItem => {
        if (groupItem.id === componentId) {
          result = groupItem
        }
      })
    } else if (item.component === 'DeTabs') {
      item.propValue?.forEach(tabItem => {
        tabItem.componentData?.forEach(tabComponent => {
          if (tabComponent.id === componentId) {
            result = tabComponent
          }
        })
      })
    }
  })
  return result
}

export function onInitReady(params, eventName = 'canvas_init_ready') {
  try {
    console.info('event:' + eventName)
    const targetPm = {
      type: 'dataease-embedded-interactive',
      eventName: eventName,
      args: params
    }
    window.parent.postMessage(targetPm, '*')
  } catch (e) {
    console.warn('de_inner_params send error')
  }
}

export function mobileViewStyleSwitch(component) {
  if (component) {
    const viewInfo = canvasViewInfo.value[component.id]
    if (viewInfo.configError) return
    viewInfo.customStyle = component.customStyle
    viewInfo.customAttr = component.customAttr
    viewInfo.title = component.title
    viewInfo.name = component.name
  }
}

export function syncViewTitle(element) {
  if (element && canvasViewInfo.value[element.id]) {
    // 图层名称可以修改，但错误占位没有可同步的图表或查询组件配置
    if (canvasViewInfo.value[element.id].configError) return
    if (['UserView'].includes(element.component)) {
      canvasViewInfo.value[element.id].title = element.name
    } else if (['VQuery'].includes(element.component)) {
      canvasViewInfo.value[element.id].title = element.name
      canvasViewInfo.value[element.id].customStyle.component.title = element.name
    }
  }
}

export function getTransformParams() {
  const tOffsetX = (canvasStyleData.value.width * (1 - canvasStyleData.value.tScale)) / 2
  const tOffsetY = (dvMainStore.canvasStyleData.height * (1 - canvasStyleData.value.tScale)) / 2
  const tOffsetSpeed = 1 / canvasStyleData.value.tScale
  return {
    tOffsetX,
    tOffsetY,
    tOffsetSpeed,
    tScale: canvasStyleData.value.tScale
  }
}
