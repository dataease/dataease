import { normalizeChartConfig } from '@/views/chart/components/js/panel/common/config'
import { defineStore } from 'pinia'
import type { MaterialBundle } from '@/api/material'
import { store } from '../../index'
import { deepCopy } from '@/utils/utils'
import {
  BASE_VIEW_CONFIG,
  DEFAULT_COLOR_CASE_DARK,
  DEFAULT_COLOR_CASE_LIGHT,
  DEFAULT_INDICATOR_NAME_STYLE,
  DEFAULT_INDICATOR_STYLE,
  SENIOR_STYLE_SETTING_LIGHT
} from '@/views/chart/components/editor/util/chart'
import {
  DEFAULT_CANVAS_STYLE_DATA_DARK,
  DEFAULT_CANVAS_STYLE_DATA_LIGHT,
  DEFAULT_CANVAS_STYLE_DATA_SCREEN_DARK
} from '@/views/chart/components/editor/util/dataVisualization'
import { useEmitt } from '@/hooks/web/useEmitt'
import chartViewManager from '@/views/chart/components/js/panel'
import { ChartLibraryType } from '@/views/chart/components/js/panel/types'
import {
  COMMON_COMPONENT_BACKGROUND_DARK,
  COMMON_COMPONENT_BACKGROUND_LIGHT,
  defaultStyleValue,
  findBaseDeFaultAttr
} from '@/custom-component/component-list'
import { get, merge, set } from 'lodash-es'
import { checkIsSameDs, viewFieldTimeTrans } from '@/utils/viewUtils'
import { useAppearanceStoreWithOut } from '@/store/modules/appearance'
import { ElMessage } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import {
  filterEnumParams,
  filterEnumParamsReduce,
  filterParamsOptions
} from '@/utils/componentUtils'
import { formatterItem } from '@/views/chart/components/js/formatter'
import { checkFilterRemove } from '@/custom-component/v-query/QueryUtils'
import { forEachCanvasComponent } from '@/utils/canvasComponentTree'
const { t } = useI18n()

const normalizeOuterTreePath = (path: string) =>
  path.includes('-de-') ? path : path.replace(/,/g, '-de-')

const getOuterTreePaths = (value: unknown): string[] =>
  Array.isArray(value)
    ? value
        .filter(
          path =>
            Array.isArray(path) && path.length && path.every(level => typeof level === 'string')
        )
        .map(path => path.join('-de-'))
    : []

type LinkageTrackInfo = Record<string, string[]>
const linkageViewId = (key: string) => key.split('#')[0]
let linkageChangeSequence = 0

const BATCH_MISC_EXCLUDE_PROPS: Record<string, string[]> = {
  gauge: ['gaugeMinType', 'gaugeMinField', 'gaugeMin', 'gaugeMaxType', 'gaugeMaxField', 'gaugeMax'],
  liquid: ['liquidMaxType', 'liquidMaxField']
}

const filterBatchMiscProps = (
  chartType: string,
  propertyInner: EditorPropertyInner
): EditorPropertyInner => {
  const excludeProps = BATCH_MISC_EXCLUDE_PROPS[chartType]
  if (!excludeProps?.length || !propertyInner?.['misc-selector']) {
    return propertyInner
  }
  return {
    ...propertyInner,
    // 批量配置不下发仪表盘最大最小值、水波图目标值设置
    'misc-selector': propertyInner['misc-selector'].filter(prop => !excludeProps.includes(prop))
  }
}

const collectComponentIds = (component, ids = new Set<string>()) => {
  if (!component) {
    return ids
  }
  if (component.id) {
    ids.add(component.id)
  }
  if (component.component === 'Group' && Array.isArray(component.propValue)) {
    component.propValue.forEach(child => collectComponentIds(child, ids))
  }
  if (component.component === 'DeTabs' && Array.isArray(component.propValue)) {
    component.propValue.forEach(tabItem => {
      tabItem.componentData?.forEach(child => collectComponentIds(child, ids))
    })
  }
  return ids
}

const filterCopyCanvasViewIdMap = (component, idMap) => {
  if (!idMap) {
    return idMap
  }
  const componentIds = collectComponentIds(component)
  return Object.keys(idMap).reduce((result, oldComponentId) => {
    const newComponentId = idMap[oldComponentId]
    if (componentIds.has(newComponentId)) {
      result[oldComponentId] = newComponentId
    }
    return result
  }, {})
}

export const dvMainStore = defineStore('dataVisualization', {
  state: () => {
    return {
      canvasAttachInfo: {}, // 仪表板附加信息
      fullscreenFlag: false, // 全屏启用标识
      staticResourcePath: '/static-resource/',
      canvasCollapse: {
        defaultSide: false,
        realTimeComponent: false,
        canvas: false,
        componentProp: false,
        chartAreaCollapse: false,
        datasetAreaCollapse: false
      },
      canvasState: {
        curPointArea: 'base' // 当前焦点所在画布区域  base 主画布区域 hidden 隐藏画布区域
      },
      embeddedCallBack: 'no', // 嵌入模式是否允许反馈参数
      editMode: 'preview', // 编辑器模式 edit preview
      mobileInPc: false,
      inMobile: false,
      firstLoadMap: [],
      canvasStyleData: { ...deepCopy(DEFAULT_CANVAS_STYLE_DATA_DARK), backgroundColor: null },
      appData: null, //应用信息
      // 当前展示画布缓存数据
      componentDataCache: null,
      // PC布局画布组件数据
      pcComponentData: [],
      // 移动端布局画布组件数据
      mobileComponentData: [],
      isInEditor: false, // 是否在编辑器中，用于判断复制、粘贴组件时是否生效，如果在编辑器外，则无视这些操作
      componentData: [], // 画布组件数据
      componentDataMultiply: [], // 复用仪表板组件
      curComponent: null,
      curTabName: null, // 当前选中的tabName 大屏图层区域使用
      curComponentIndex: null,
      curCanvasScaleMap: {},
      // 预览仪表板缩放信息
      previewCanvasScale: {
        scalePointWidth: 1,
        scalePointHeight: 1
      },
      // 点击画布时是否点中组件，主要用于取消选中组件用。
      // 如果没点中组件，并且在画布空白处弹起鼠标，则取消当前组件的选中状态
      isClickComponent: false,
      // 大屏基础信息
      dvInfo: {
        ...({} as {
          contentId?: string | null
          materialBundle?: MaterialBundle
          materialSourceTemplateId?: string
        }),
        dataState: null,
        optType: null,
        id: null,
        name: null,
        pid: null,
        status: null,
        selfWatermarkStatus: null,
        watermarkInfo: {},
        type: null,
        mobileLayout: false
      },
      // 图表信息
      canvasViewInfo: {},
      // 图表信息
      canvasViewInfoMultiply: {},
      // 图表展示数据信息
      canvasViewDataInfo: {},
      // 图表实例信息
      canvasViewInstanceInfo: {},
      // 图表原始数据，未被联动、查询、下钻过滤
      canvasViewOriginDataInfo: {},
      // 图表最新请求信息
      lastViewRequestInfo: {},
      // 仪表板基础矩阵信息
      bashMatrixInfo: {
        baseWidth: 0,
        baseHeight: 0,
        baseMarginLeft: 0,
        baseMarginTop: 0
      },
      // 当前tab页内组件
      curActiveTabInner: null,
      // 联动设置状态
      linkageSettingStatus: false,
      // 当前设置联动的组件
      curLinkageView: null,
      // 和当前组件联动的目标组件
      targetLinkageInfo: [],
      // 当前仪表板联动 下钻 上卷等信息
      nowPanelTrackInfo: {} as LinkageTrackInfo,
      // 数据集及组件的未保存变更优先于服务端的联动配置。
      invalidatedLinkageViewIds: {} as Record<string, number>,
      // 当前仪表板的跳转信息基础信息
      nowPanelJumpInfo: {},
      // 当前仪表板的跳转信息(只包括仪表板)
      nowPanelJumpInfoTargetPanel: {},
      // 当前仪表板的外部参数信息 兼容多仪表板嵌入式div
      nowPanelOuterParamsInfoV2: {},
      // 当前仪表板的外部参数基础信息 兼容多仪表板嵌入式div
      nowPanelOuterParamsBaseInfoV2: {},
      // 拖拽的组件信息
      dragComponentInfo: null,
      // 移动端布局状态
      mobileLayoutStatus: false,
      // 公共链接状态(当前是否是公共链接打开)
      publicLinkStatus: false,
      // 不带钻取的原始数据
      pureCanvasViewDataInfo: {},
      pcTabMatrixCount: {
        x: 36,
        y: 36
      },
      basePcScreenSize: {
        width: 1920,
        height: 1080
      },
      pcMatrixCount: {
        x: 72,
        y: 36
      },
      mobileMatrixCount: {
        x: 6,
        y: 12
      },
      mobileLayoutStyle: {
        x: 300,
        y: 600
      },
      scrollAutoMove: 0,
      // 系统管理菜单是否收缩
      isCollapse: false,
      // 图表是否编辑记录
      panelViewEditInfo: {},
      // 仪表板图表明细
      panelViewDetailsInfo: {},
      // 批量操作组件类型 单一类型 or mix 混合类型,如果类型是UserView 走图表批量逻辑，
      // mix 或者其他目前走 CommonAttr 公共属性处理逻辑
      batchOptComponentType: null,
      // panel edit batch operation status
      batchOptStatus: false,
      // 隐藏组件打开状态
      hiddenListStatus: false,
      // 最后隐藏组件
      lastHiddenComponent: [],
      // Currently selected components
      curBatchOptComponents: [],
      // Currently selected Multiplexing components
      curMultiplexingComponents: {},
      mixProperties: [],
      mixPropertiesInner: {},
      batchOptComponentInfo: null,
      batchOptComponents: {},
      // properties changed
      changeProperties: {
        customStyle: {},
        customAttr: {}
      },
      allViewRender: [],
      tabCollisionActiveId: null, // 当前在碰撞的Tab组件ID
      tabMoveInActiveId: null, // 当前在移入的Tab ID
      tabMoveOutActiveId: null, // 当前在移出的Tab ID
      tabMoveOutComponentId: null, // 当前在移出Tab de组件ID
      tabActiveTabNameMap: {}, // 编辑器中 tab组件中的活动tab页,
      // 鼠标处于drag状态的坐标点
      mousePointShadowMap: {
        mouseX: 0,
        mouseY: 0,
        width: 0,
        height: 0
      },
      previewVisible: false,
      previewComponentData: [],
      currentCanvasNewId: [],
      // 初始状态下当前默认的系统色 dvInfo.type ==== 'dashboard'?'light':'dark'
      curOriginThemes: 'light',
      // 基础网格信息
      baseCellInfo: {},
      dataPrepareState: false, //数据准备状态
      multiplexingStyleAdapt: true, //复用样式跟随主题
      mainScrollTop: 0, //主画布运动量
      isIframe: false, // 当前是否在iframe中
      isPopWindow: false, // 当前是否在iframe弹框中
      viewPageInfo: {} //表格分页信息
    }
  },
  actions: {
    setPureCanvasViewDataInfo(viewId, chartDataInfo) {
      this.pureCanvasViewDataInfo[viewId] = chartDataInfo.data
    },
    getPureCanvasViewDataInfo(viewId) {
      return this.pureCanvasViewDataInfo[viewId]
    },
    setLastHiddenComponent(value?) {
      if (value) {
        this.lastHiddenComponent = [value]
      } else if (this.lastHiddenComponent.length > 0) {
        this.lastHiddenComponent = []
      }
    },
    setIframeFlag(value) {
      this.isIframe = value
    },
    setIsPopWindow(value) {
      this.isPopWindow = value
    },
    setCanvasAttachInfo(value) {
      this.canvasAttachInfo = value
    },
    setEmbeddedCallBack(value) {
      this.embeddedCallBack = value
    },
    setPublicLinkStatus(value) {
      this.publicLinkStatus = value
    },
    setFirstLoadMap(value) {
      this.firstLoadMap = value
    },
    setDataPrepareState(value) {
      this.dataPrepareState = value
    },
    setBaseCellInfo(value) {
      this.baseCellInfo = value
    },
    aceSetCanvasData(value) {
      this.canvasStyleData = value
    },
    setInMobile(value) {
      this.inMobile = value
    },

    aceSetCurComponent(value) {
      for (let i = 0; i < this.componentData.length; i++) {
        if (this.componentData[i].id === value.id) {
          this.componentData.splice(i, 1)
        }
      }
      this.componentData.push(value)
      this.curComponent = value
    },

    setClickComponentStatus(status) {
      this.isClickComponent = status
    },

    setEditMode(mode) {
      this.editMode = mode
    },
    setMobileInPc(mobileInPc) {
      this.mobileInPc = mobileInPc
    },

    setInEditorStatus(status) {
      this.isInEditor = status
    },

    setCanvasStyle(style) {
      const dvType = style.dvType || this.dvInfo?.type
      const setDefaultTransformScale = (
        key: 'tScale' | 'tScaleWidth' | 'tScaleHeight',
        fallback: number
      ) => {
        const currentScale = Number(style[key])
        if (Number.isFinite(currentScale) && currentScale > 0) {
          return
        }
        style[key] = Number.isFinite(fallback) && fallback > 0 ? fallback : 1
      }
      // 仪表板风格和旧模板整对象替换 canvasStyleData 时，可能缺少 transform 缩放字段
      // 仅补齐缺失或非法值，避免拖拽及缩放坐标变为 NaN，并保留已有合法配置
      setDefaultTransformScale('tScale', dvType === 'dataV' ? Number(style.scale) / 100 : 1)
      setDefaultTransformScale(
        'tScaleWidth',
        dvType === 'dataV' ? Number(style.scaleWidth) / 100 : 1
      )
      setDefaultTransformScale(
        'tScaleHeight',
        dvType === 'dataV' ? Number(style.scaleHeight) / 100 : 1
      )
      style.component = style.component || {}
      const isLightTheme = style.dashboard?.themeColor === 'light'
      const defaultColorCase = isLightTheme ? DEFAULT_COLOR_CASE_LIGHT : DEFAULT_COLOR_CASE_DARK
      style.component['chartColor'] = merge(
        deepCopy(defaultColorCase),
        style.component['chartColor'] || {}
      )
      const useLegacyDefaultLabelColor =
        style.component.chartColor.label?.color === DEFAULT_COLOR_CASE_LIGHT.label.color
      // 如果当前是深色主题 且使用了旧的默认label颜色 则将label颜色设置为深色主题的默认label颜色
      if (!isLightTheme && useLegacyDefaultLabelColor) {
        style.component.chartColor.label.color = DEFAULT_COLOR_CASE_DARK.label.color
      }
      style.component['seniorStyleSetting'] =
        style.component['seniorStyleSetting'] || deepCopy(SENIOR_STYLE_SETTING_LIGHT)
      style['component']['formatterItem'] =
        style['component']['formatterItem'] || deepCopy(formatterItem)
      this.canvasStyleData = style
    },
    setCanvasStyleScale(value) {
      this.canvasStyleData.scale = value
    },
    setCanvasViewInfo(canvasViewInfo) {
      // 历史图表只补公共缺省项，不执行类型切换，也不改写已选择的字段或显式样式
      this.canvasViewInfo = Object.fromEntries(
        Object.entries(canvasViewInfo || {}).map(([id, view]) => [
          id,
          normalizeChartConfig(view as ChartObj)
        ])
      )
      this.ensureVQueryViewInfo()
    },
    getAppDataInfo() {
      return this.appData
    },
    setAppDataInfo(appDataInfo) {
      this.appData = appDataInfo
    },
    setCurComponentMobileConfig(component) {
      this.curComponent = component
    },
    setCurTabName(val) {
      this.curTabName = val
    },
    setCurComponent({ component, index }) {
      this.setCurTabName(null)
      this.setHiddenListStatus(false)
      if (!component && this.curComponent) {
        this.curComponent['editing'] = false
        this.curComponent['resizing'] = false
        this.curComponent['dragging'] = false
        this.curComponent['canvasActive'] = false
        if (!this.curComponent['multiDimensional']['x']) {
          this.curComponent['multiDimensional']['x'] = 0
        }
        if (!this.curComponent['multiDimensional']['y']) {
          this.curComponent['multiDimensional']['y'] = 0
        }
        if (!this.curComponent['multiDimensional']['z']) {
          this.curComponent['multiDimensional']['z'] = 0
        }
        // 如果当前组件不在主画布中 对应的分组的canvasActive 也要设置为false
        if (this.curComponent.canvasId !== 'canvas-main') {
          this.componentData.forEach(componentItem => {
            if (this.curComponent.canvasId.includes(componentItem.id)) {
              componentItem['canvasActive'] = false
            }
          })
        }
      }
      if (!this.curComponent) {
        this.componentData.forEach(componentItem => {
          componentItem['canvasActive'] = false
        })
      }
      if (component) {
        this.componentData.forEach(componentItem => {
          if (!component.canvasId.includes(componentItem.id)) {
            componentItem['canvasActive'] = false
          }
        })
        // Is the current component in editing status
        if (!this.curComponent) {
          component['editing'] = false
        } else if (component.id !== this.curComponent.id) {
          component['editing'] = false
        }
      }
      this.curComponent = component
      this.curComponentIndex = index
      // 更新当前活动区域
      if (this.curComponent && this.curComponent['category']) {
        // 如果是图片 且图片配置了切换显示区
        const isPicture =
          this.curComponent.component === 'Picture' || this.curComponent.materialPicture
        if (
          !isPicture ||
          !this.curComponent.events?.checked ||
          this.curComponent.events.type !== 'displayChange'
        ) {
          this.canvasState['curPointArea'] = this.curComponent['category']
        }
      }
      // 移动端通知
      if (this.mobileInPc) {
        useEmitt().emitter.emit('curComponentChange', {
          type: 'curComponentChange',
          value: this.curComponent ? JSON.parse(JSON.stringify(this.curComponent)) : null
        })
      }
    },
    setBashMatrixInfo(bashMatrixInfo) {
      this.bashMatrixInfo = bashMatrixInfo
    },

    setShapeStyle(
      { top, left, width, height, rotate },
      areaDataComponents = [],
      moveType = 'move',
      baseGroupComponentsRadio = {}
    ) {
      if (this.curComponent.component === 'GroupArea' && areaDataComponents.length > 0) {
        const topOffset = top - this.curComponent.style.top
        const leftOffset = left - this.curComponent.style.left
        const widthOffset = width - this.curComponent.style.width
        const heightOffset = height - this.curComponent.style.height
        if (moveType === 'move') {
          areaDataComponents.forEach(component => {
            component.style.top = component.style.top + topOffset
            component.style.left = component.style.left + leftOffset
            component.style.width = component.style.width + widthOffset
            component.style.height = component.style.height + heightOffset
          })
        } else {
          areaDataComponents.forEach(component => {
            const componentRadio = baseGroupComponentsRadio[component.id]
            if (componentRadio) {
              component.style.top = top + height * componentRadio.topRadio
              component.style.left = left + width * componentRadio.leftRadio
              component.style.width = width * componentRadio.widthRadio
              component.style.height = height * componentRadio.heightRadio
            }
          })
        }
      }
      if (this.dvInfo.type === 'dashboard') {
        if (top) this.curComponent.style.top = top < 0 ? 0 : Math.round(top)
        if (left) this.curComponent.style.left = left < 0 ? 0 : Math.round(left)
        if (width) this.curComponent.style.width = Math.round(width)
        if (height) this.curComponent.style.height = Math.round(height)
        if (rotate) this.curComponent.style.rotate = Math.round(rotate)
      } else {
        if (top) this.curComponent.style.top = top
        if (left) this.curComponent.style.left = left
        if (width) this.curComponent.style.width = width
        if (height) this.curComponent.style.height = height
        if (rotate) this.curComponent.style.rotate = rotate
      }
    },

    setShapeSingleStyle({ key, value }) {
      this.curComponent.style[key] = value
    },

    setComponentData(componentData = []) {
      this.componentData = componentData
    },

    setCanvasMultiply(componentDataMultiply = [], canvasViewInfoMultiply = {}) {
      this.componentDataMultiply = componentDataMultiply
      this.canvasViewInfoMultiply = canvasViewInfoMultiply
    },

    addCopyComponent(component, idMap, canvasViewInfoPre = this.canvasViewInfo) {
      // 查找所属画布
      if (component.canvasId === 'canvas-main') {
        this.componentData.push(component)
      } else {
        this.componentData.forEach(componentItem => {
          if (
            component.canvasId.includes(componentItem.id) &&
            componentItem.component == 'DeTabs'
          ) {
            componentItem.propValue?.forEach(tabItem => {
              if (component.canvasId.includes(tabItem.name)) {
                tabItem.componentData.push(component)
              }
            })
          }
        })
      }
      // 只初始化本次实际加入组件的视图信息，避免多选复用时覆盖其他组件已适配的新主题样式
      this.updateCopyCanvasView(filterCopyCanvasViewIdMap(component, idMap), canvasViewInfoPre)
    },
    updateCopyCanvasView(idMap, canvasViewInfoPre = this.canvasViewInfo) {
      // eslint-disable-next-line @typescript-eslint/no-this-alias
      const _this = this
      //组件组内部可能还有多个图表
      if (idMap) {
        Object.keys(idMap).forEach(function (oldComponentId) {
          if (canvasViewInfoPre[oldComponentId]) {
            const newComponentId = idMap[oldComponentId]
            // 复制保留移动配置和扩展成员；ID 及联动开关仍由当前复制流程重建
            const newView = {
              ...normalizeChartConfig(canvasViewInfoPre[oldComponentId]),
              id: newComponentId,
              linkageActive: false,
              jumpActive: false
            }
            _this.canvasViewInfo[newComponentId] = newView
          }
        })
      }
    },

    initUserView(component, currentFont) {
      // 新建初始化：传 {} 取得完整公共默认配置，再设置实际图表类型
      // 此处不能提前传 type，否则新表格会套用旧配置缺少 mergeCells 时不合并的兼容规则
      // 图表专属初始化在下方调用 setupDefaultOptions，普通历史读取不执行这一步
      const defaultConfig = normalizeChartConfig({}) as typeof BASE_VIEW_CONFIG
      let newView = {
        ...defaultConfig,
        id: component.id,
        type: component.innerType,
        render: component.render,
        isPlugin: component.isPlugin,
        plugin: {
          isPlugin: component.isPlugin,
          staticMap: component.staticMap
        }
      } as unknown as ChartObj
      // 应用该图表的新建设置，允许在公共默认值基础上调整，而非仅补缺失项
      const chartViewInstance = chartViewManager.getChartView(newView.render, newView.type)
      if (chartViewInstance) {
        newView = chartViewInstance.setupDefaultOptions(newView, 'create')
        if (!component.isPlugin && chartViewInstance.library === ChartLibraryType.G2) {
          // 原有图表默认项装配完成后，仅让新建 G2 图表的轴线颜色跟随主题
          const axisStyles = [
            newView.customStyle?.xAxis,
            newView.customStyle?.yAxis,
            newView.customStyle?.yAxisExt
          ]
          axisStyles.forEach(axisStyle => {
            if (axisStyle?.axisLine) {
              axisStyle.axisLine.colorMode = 'theme'
            }
          })
        }
      }
      newView['title'] = component.name
      currentFont && (newView.customStyle.text.fontFamily = currentFont.name)
      this.canvasViewInfo[component.id] = newView
      return newView
    },
    addComponent({ component, index, isFromGroup = false, componentData = this.componentData }) {
      if (isFromGroup) {
        componentData.push(component)
        return
      }
      if (index !== undefined) {
        componentData.splice(index, 0, component)
        this.setCurComponent({ component: component, index: index })
      } else {
        componentData.push(component)
        this.setCurComponent({ component: component, index: componentData.length - 1 })
      }
      const currentFont = useAppearanceStoreWithOut().fontList.find(ele => ele.isDefault)
      //如果当前的组件是UserView 图表，则想canvasView中增加一项 UserView ID 和componentID保持一致
      if (component.component === 'UserView') {
        this.initUserView(component, currentFont)
      }
      if (component.component === 'VQuery') {
        this.initVQueryView(component)
      }
    },
    initVQueryView(component) {
      const { color, titleColor, labelColor, borderColor, bgColor, text, titleLayout, layout } =
        this.canvasStyleData.component.filterStyle || {}
      const newView = {
        ...JSON.parse(JSON.stringify(BASE_VIEW_CONFIG)),
        id: component.id,
        title: t('visualization.query_component'),
        type: component.innerType,
        customStyle: {
          component: {
            show: true,
            color,
            titleShow: false,
            text,
            textColorShow: false,
            labelColor,
            borderColor,
            title: '',
            borderWidth: 1,
            bgColor,
            titleColor,
            titleLayout,
            layout,
            btnList: ['sure'],
            fontSize: '14',
            labelShow: true,
            fontWeight: '',
            fontStyle: '',
            fontSizeBtn: '14',
            fontWeightBtn: '',
            fontStyleBtn: '',
            queryConditionWidth: 227,
            nameboxSpacing: 8,
            placeholderShow: true,
            placeholderSize: 14,
            queryConditionSpacing: 16,
            queryConditionHeight: 32,
            labelColorBtn: '#ffffff',
            btnColor: '#3370ff'
          }
        }
      }
      this.canvasViewInfo[component.id] = newView
      return newView
    },
    // 查询组件的样式存在视图里，历史画布缺失视图时补一份默认配置，保证样式面板可用
    ensureVQueryViewInfo() {
      if (!this.canvasViewInfo) return
      const walk = list => {
        if (!list) return
        list.forEach(component => {
          if (component.component === 'VQuery') {
            if (!this.canvasViewInfo[component.id]) {
              this.initVQueryView(component)
            }
          } else if (component.component === 'Group') {
            walk(component.propValue)
          } else if (component.component === 'DeTabs') {
            component.propValue?.forEach(tab => walk(tab.componentData))
          }
        })
      }
      walk(this.componentData)
    },
    setLinkageTargetInfo(targetLinkageInfo) {
      this.linkageSettingStatus = true
      this.curLinkageView = this.curComponent
      this.targetLinkageInfo = targetLinkageInfo
    },
    setFullscreenFlag(val) {
      this.fullscreenFlag = val
    },
    removeViewFilter(componentId) {
      this.componentData = this.componentData.map(item => {
        const newItem = item
        newItem.filters =
          (newItem.filters &&
            newItem.filters.filter(filter => filter.componentId !== componentId)) ||
          []
        return newItem
      })
    },

    deleteComponentById(
      componentId,
      componentData = this.componentData,
      deep = false,
      preserveLinkage = false
    ) {
      if (componentId) {
        const indexResult = []
        componentData.forEach((component, index) => {
          if (componentId === component.id) {
            indexResult.push(index)
          } else if (deep && component.component === 'Group') {
            this.deleteComponentById(componentId, component.propValue || [], true, preserveLinkage)
          } else if (deep && ['DeTabs', 'DeScreen'].includes(component.component)) {
            component.propValue.forEach(ele => {
              this.deleteComponentById(componentId, ele.componentData || [], true, preserveLinkage)
            })
          }
        })
        indexResult.forEach(indexItem => {
          this.deleteComponent(indexItem, componentData, preserveLinkage)
        })
      }
    },

    deleteComponent(index?, componentData = this.componentData, preserveLinkage = false) {
      if (index === undefined) {
        index = this.curComponentIndex
      }

      if (/\d/.test(index)) {
        const deletedComponent = componentData[index]
        this.curComponentIndex = null
        componentData.splice(index, 1)
        if (deletedComponent && !preserveLinkage) {
          this.removeCanvasComponentLinkage(deletedComponent)
        }
        // VQuery 组件
        checkFilterRemove(deletedComponent)
      }
    },
    updateCurDvInfo(dvInfo) {
      if (String(this.dvInfo.id) !== String(dvInfo.id)) {
        this.invalidatedLinkageViewIds = {}
      }
      this.dvInfo = dvInfo
      this.curOriginThemes = dvInfo.type === 'dashboard' ? 'light' : 'dark'
    },
    matrixSizeAdaptor() {
      const { baseWidth, baseHeight, baseMarginLeft, baseMarginTop } = this.bashMatrixInfo
      this.componentData.forEach(function (component) {
        component.style.width = baseWidth * component.sizeX - baseMarginLeft
        component.style.height = baseHeight * component.sizeY - baseMarginTop
        component.style.left = baseWidth * (component.x - 1) + baseMarginLeft
        component.style.top = baseHeight * (component.y - 1) + baseMarginTop
      })
    },
    clearViewLinkage(viewId) {
      const id = String(viewId)
      forEachCanvasComponent(this.componentData, item => {
        const filters = item.linkageFilters
        if (!filters?.length) return
        const remaining = filters.filter(filter => String(filter.sourceViewId) !== id)
        if (remaining.length !== filters.length) {
          filters.splice(0, filters.length, ...remaining)
          useEmitt().emitter.emit('query-data-' + item.id)
        }
      })
    },
    addCurBatchComponent(componentInfo) {
      const id = componentInfo.id
      const componentType = componentInfo.component
      // 错误占位没有样式配置，不参与批量样式编辑
      if (componentType === 'UserView' && this.canvasViewInfo[id]?.configError) return
      this.curBatchOptComponents.push(id)
      // 图表批量操作
      if (componentType === 'UserView') {
        // get view base info
        const viewBaseInfo = this.canvasViewInfo[id]
        // get properties
        const chartViewInstance = chartViewManager.getChartView(
          viewBaseInfo.render,
          viewBaseInfo.type
        )
        if (chartViewInstance) {
          if (this.curBatchOptComponents.length === 1) {
            this.changeProperties.customAttr = viewBaseInfo.customAttr
            this.changeProperties.customStyle = viewBaseInfo.customStyle
            // 补充历史指标卡缺失属性
            this.changeProperties.customAttr['indicator'] =
              this.changeProperties.customAttr.indicator || deepCopy(DEFAULT_INDICATOR_STYLE)
            this.changeProperties.customAttr['indicatorName'] =
              this.changeProperties.customAttr.indicatorName ||
              deepCopy(DEFAULT_INDICATOR_NAME_STYLE)
          }
          this.batchOptComponents[id] = {
            properties: chartViewInstance.properties,
            propertyInner: chartViewInstance.propertyInner,
            value: chartViewInstance.name,
            componentType: componentType
          }
          this.setBatchOptComponentInfo()
        }
      } else {
        // 其他组件批量操作 do other
        this.batchOptComponents[id] = findBaseDeFaultAttr(componentType)
        this.setBatchOptComponentInfo()
      }
      if (this.batchOptComponentType !== 'UserView') {
        this.batchOptComponentInfo = {
          collapseName: 'background',
          commonBackground: deepCopy(
            this.curOriginThemes === 'light'
              ? COMMON_COMPONENT_BACKGROUND_LIGHT
              : COMMON_COMPONENT_BACKGROUND_DARK
          ),
          style: {}
        }

        this.mixPropertiesInner['common-style']?.forEach(styleKey => {
          this.batchOptComponentInfo['style'][styleKey] = defaultStyleValue[styleKey]
        })
      }
    },
    setBatchOptComponentInfo() {
      if (this.batchOptComponents && JSON.stringify(this.batchOptComponents) !== '{}') {
        const batchAttachInfo = {
          render: null,
          type: null
        }
        this.mixPropertiesAdaptor(batchAttachInfo)
        // 根据batchOptComponentType类型判断 组装batchOptComponentInfo信息
        if (this.batchOptComponentType === 'UserView') {
          // Assembly history settings 'customAttr' & 'customStyle'
          this.batchOptComponentInfo = {
            ...deepCopy(BASE_VIEW_CONFIG),
            mode: 'batchOpt',
            render: batchAttachInfo.render,
            type: batchAttachInfo.type,
            commonBackground: deepCopy(
              this.curOriginThemes === 'light'
                ? COMMON_COMPONENT_BACKGROUND_LIGHT
                : COMMON_COMPONENT_BACKGROUND_DARK
            ),
            customAttr: this.changeProperties.customAttr,
            customStyle: this.changeProperties.customStyle
          }
        } else {
          this.batchOptComponentInfo = {
            collapseName: 'background',
            commonBackground: deepCopy(
              this.curOriginThemes === 'light'
                ? COMMON_COMPONENT_BACKGROUND_LIGHT
                : COMMON_COMPONENT_BACKGROUND_DARK
            ),
            style: {}
          }
          this.mixPropertiesInner['common-style']?.forEach(styleKey => {
            this.batchOptComponentInfo['style'][styleKey] = defaultStyleValue[styleKey]
          })
        }
      } else {
        this.batchOptComponentInfo = null
      }
    },
    mixPropertiesAdaptor(batchAttachInfo) {
      this.mixProperties = []
      this.mixPropertiesInner = {}
      let mixPropertiesTemp = []
      let mixPropertyInnerTemp = {}
      let componentType = null

      for (const key in this.batchOptComponents) {
        const componentInfo = this.batchOptComponents[key]
        const componentPropertyInner = filterBatchMiscProps(
          componentInfo.value,
          deepCopy(componentInfo.propertyInner)
        )
        if (componentType) {
          componentType =
            componentType === componentInfo.componentType ? componentInfo.componentType : 'mix'
        } else {
          componentType = componentInfo.componentType
        }
        if (mixPropertiesTemp.length > 0) {
          // If it exists , taking the intersection
          mixPropertiesTemp = mixPropertiesTemp.filter(
            property => componentInfo.properties.indexOf(property) > -1
          )
          // 根据当前的mixPropertiesTemp 再对 mixPropertyInnerTemp 进行过滤
          mixPropertiesTemp.forEach(propertyInnerItem => {
            if (
              mixPropertyInnerTemp[propertyInnerItem] &&
              componentPropertyInner[propertyInnerItem]
            ) {
              mixPropertyInnerTemp[propertyInnerItem] = mixPropertyInnerTemp[
                propertyInnerItem
              ].filter(
                propertyInnerItemValue =>
                  componentPropertyInner[propertyInnerItem].indexOf(propertyInnerItemValue) > -1
              )
            }
          })
        } else {
          // If it doesn't exist, assignment directly
          mixPropertiesTemp = deepCopy(componentInfo.properties)
          mixPropertyInnerTemp = componentPropertyInner
        }
        batchAttachInfo.type =
          batchAttachInfo.type === null || batchAttachInfo.type === componentInfo.value
            ? componentInfo.value
            : 'mix'
      }
      mixPropertiesTemp.forEach(property => {
        if (mixPropertyInnerTemp[property]) {
          this.mixPropertiesInner[property] = mixPropertyInnerTemp[property]
          this.mixProperties.push(property)
        }
      })
      this.batchOptComponentType = componentType
    },
    setChangeProperties(propertyInfo) {
      if (this.batchOptComponentType === 'UserView') {
        if (propertyInfo.subProp) {
          const subValue = get(propertyInfo.value, propertyInfo.subProp)
          const target = this.changeProperties[propertyInfo.custom][propertyInfo.property]
          set(target, propertyInfo.subProp, subValue)
        } else {
          this.changeProperties[propertyInfo.custom][propertyInfo.property] = propertyInfo.value
        }
        // 修改对应图表的参数
        this.curBatchOptComponents.forEach(viewId => {
          const viewInfo = this.canvasViewInfo[viewId]
          if (viewInfo.configError) return
          //针对双轴图chart-mix
          if (
            viewInfo.type.includes('chart-mix') &&
            propertyInfo.property === 'basicStyle' &&
            propertyInfo.subProp
          ) {
            const subValue = get(propertyInfo.value, propertyInfo.subProp)
            const target = viewInfo[propertyInfo.custom][propertyInfo.property]
            set(target, propertyInfo.subProp, subValue)
            switch (propertyInfo.subProp) {
              case 'alpha':
                const subAlpha = get(propertyInfo.value, 'subAlpha')
                set(target, 'subAlpha', subAlpha)
                break
              case 'colorScheme':
                const subColorScheme = get(propertyInfo.value, 'subColorScheme')
                set(target, 'subColorScheme', subColorScheme)
                break
              case 'seriesColor':
                const subSeriesColor = get(propertyInfo.value, 'subSeriesColor')
                set(target, 'subSeriesColor', subSeriesColor)
                break
              case 'colors':
                const subColors = get(propertyInfo.value, 'subColors')
                set(target, 'subColors', subColors)
                break
              case 'lineWidth':
                const leftLineWidth = get(propertyInfo.value, 'leftLineWidth')
                set(target, 'leftLineWidth', leftLineWidth)
                break
              case 'lineSymbol':
                const leftLineSymbol = get(propertyInfo.value, 'leftLineSymbol')
                set(target, 'leftLineSymbol', leftLineSymbol)
                break
              case 'lineSymbolSize':
                const leftLineSymbolSize = get(propertyInfo.value, 'leftLineSymbolSize')
                set(target, 'leftLineSymbolSize', leftLineSymbolSize)
                break
              case 'lineSmooth':
                const leftLineSmooth = get(propertyInfo.value, 'leftLineSmooth')
                set(target, 'leftLineSmooth', leftLineSmooth)
                break
            }
          } else if (propertyInfo.subProp) {
            const subValue = get(propertyInfo.value, propertyInfo.subProp)
            const target = viewInfo[propertyInfo.custom][propertyInfo.property]
            set(target, propertyInfo.subProp, subValue)
          } else {
            viewInfo[propertyInfo.custom][propertyInfo.property] = propertyInfo.value
          }
          if (['tablePageMode', 'tablePageSize'].includes(propertyInfo.subProp)) {
            useEmitt().emitter.emit('calcData-' + viewId, viewInfo)
          } else {
            setTimeout(() => {
              useEmitt().emitter.emit('renderChart-' + viewId, viewInfo)
            }, 0)
          }
        })
      } else {
        this.componentData.forEach(component => {
          if (this.curBatchOptComponents.includes(component.id)) {
            if (propertyInfo.custom === 'commonBackground') {
              component.commonBackground = deepCopy(this.batchOptComponentInfo.commonBackground)
            } else if (propertyInfo.custom === 'style' && component.style[propertyInfo.property]) {
              component.style[propertyInfo.property] = propertyInfo.value
            }
          }
          if (component.component === 'Group') {
            component.propValue?.forEach(groupItem => {
              if (this.curBatchOptComponents.includes(groupItem.id)) {
                if (propertyInfo.custom === 'commonBackground') {
                  groupItem.commonBackground = deepCopy(this.batchOptComponentInfo.commonBackground)
                } else if (
                  propertyInfo.custom === 'style' &&
                  groupItem.style[propertyInfo.property]
                ) {
                  groupItem.style[propertyInfo.property] = propertyInfo.value
                }
              }
            })
          } else if (component.component === 'DeTabs') {
            component.propValue?.forEach(tabItem => {
              tabItem.componentData?.forEach(tabComponent => {
                if (this.curBatchOptComponents.includes(tabComponent.id)) {
                  if (propertyInfo.custom === 'commonBackground') {
                    tabComponent.commonBackground = deepCopy(
                      this.batchOptComponentInfo.commonBackground
                    )
                  } else if (
                    propertyInfo.custom === 'style' &&
                    tabComponent.style[propertyInfo.property]
                  ) {
                    tabComponent.style[propertyInfo.property] = propertyInfo.value
                  }
                }
              })
            })
          }
        })
      }
    },
    setBatchChangeBackground(newBackground) {
      this.componentData.forEach(component => {
        if (component.component === 'UserView') {
          if (this.curBatchOptComponents.includes(component.id)) {
            component.commonBackground = deepCopy(newBackground)
          }
        } else if (component.component === 'Group') {
          component.propValue?.forEach(groupItem => {
            if (this.curBatchOptComponents.includes(groupItem.id)) {
              groupItem.commonBackground = deepCopy(newBackground)
            }
          })
        } else if (component.component === 'DeTabs') {
          component.propValue?.forEach(tabItem => {
            tabItem.componentData?.forEach(tabComponent => {
              if (this.curBatchOptComponents.includes(tabComponent.id)) {
                tabComponent.commonBackground = deepCopy(newBackground)
              }
            })
          })
        }
      })
    },
    setBatchOptStatus(status) {
      this.batchOptStatus = status
      // Currently selected components
      this.curBatchOptComponents = []
      this.mixProperties = []
      this.mixPropertiesInner = {}
      this.batchOptComponentType = null
      this.batchOptComponentInfo = null
      this.batchOptComponents = {}
      this.componentViewsData = {}
      this.changeProperties = {
        customStyle: {},
        customAttr: {}
      }
    },
    setHiddenListStatus(status?) {
      if (status != undefined) {
        this.hiddenListStatus = !!status
      } else {
        this.hiddenListStatus = !this.hiddenListStatus
      }
      if (this.dvInfo.type === 'dashboard') {
        this.setBatchOptStatus(false)
      }
    },
    removeCurBatchComponentWithId(id) {
      for (let index = 0; index < this.curBatchOptComponents.length; index++) {
        const element = this.curBatchOptComponents[index]
        if (element === id) {
          delete this.batchOptComponents[id]
          this.curBatchOptComponents.splice(index, 1)
          break
        }
      }
      if (
        this.curBatchOptComponents.length === 1 &&
        this.canvasViewInfo &&
        this.canvasViewInfo[this.curBatchOptComponents[0]]
      ) {
        const lastViewId = this.curBatchOptComponents[0]
        const viewBaseInfo = this.canvasViewInfo[lastViewId]
        this.changeProperties.customAttr = viewBaseInfo.customAttr
        this.changeProperties.customStyle = viewBaseInfo.customStyle
      }
      if (this.curBatchOptComponents.length === 0) {
        this.changeProperties = {
          customStyle: {},
          customAttr: {}
        }
      }
      this.setBatchOptComponentInfo()
    },
    removeCurMultiplexingComponentWithId(id) {
      delete this.curMultiplexingComponents[id]
    },
    addCurMultiplexingComponent(componentInfo) {
      if (componentInfo.componentId) {
        this.curMultiplexingComponents[componentInfo.componentId] = componentInfo.component
      }
    },
    initCurMultiplexingComponents() {
      this.curMultiplexingComponents = {}
    },
    addCanvasViewInfo(viewId, viewInfo) {
      this.canvasViewInfo[viewId] = normalizeChartConfig(viewInfo)
    },
    removeCanvasViewInfo(viewId) {
      delete this.canvasViewInfo[viewId]
    },
    clearLinkageSettingInfo() {
      this.linkageSettingStatus = false
      this.curLinkageView = null
      this.targetLinkageInfo = []
    },
    setNowPanelTrackInfo(trackInfo: LinkageTrackInfo) {
      const invalidated = this.invalidatedLinkageViewIds
      const chartIds = new Set<string>()
      forEachCanvasComponent(this.componentData, item => {
        if (item.component === 'UserView' && item.innerType !== 'VQuery' && item.id != null) {
          chartIds.add(String(item.id))
        }
      })
      const isCurrentChart = (key: string) => {
        const id = linkageViewId(key)
        return chartIds.has(id) && !invalidated[id]
      }
      const filtered: LinkageTrackInfo = {}
      Object.entries(trackInfo ?? {}).forEach(([source, targets]) => {
        if (!isCurrentChart(source)) return
        const remaining = targets.filter(isCurrentChart)
        if (remaining.length) filtered[source] = remaining
      })
      this.nowPanelTrackInfo = filtered
    },
    restorePanelTrackInfo(trackInfo: LinkageTrackInfo, invalidated: Record<string, number> = {}) {
      this.invalidatedLinkageViewIds = { ...invalidated }
      // 本地草稿可能来自另一次浏览器会话，后续变更使用更新的编号。
      linkageChangeSequence = Math.max(linkageChangeSequence, ...Object.values(invalidated))
      this.setNowPanelTrackInfo(trackInfo)
    },
    confirmLinkageChanges(saved: Record<string, number>) {
      Object.entries(saved).forEach(([id, generation]) => {
        if (this.invalidatedLinkageViewIds[id] === generation) {
          delete this.invalidatedLinkageViewIds[id]
        }
      })
    },
    setNowPanelJumpInfo(jumpInfo) {
      this.nowPanelJumpInfo = jumpInfo.baseJumpInfoMap
    },
    setNowPanelJumpInfoInner(jumpInfo) {
      this.nowPanelJumpInfo = jumpInfo
    },
    setNowTargetPanelJumpInfo(jumpInfo) {
      this.nowPanelJumpInfoTargetPanel = jumpInfo.baseJumpInfoVisualizationMap
    },
    setNowPanelOuterParamsInfoV2(outerParamsInfo, dvId = this.dvInfo.id) {
      this.nowPanelOuterParamsInfoV2[dvId] = outerParamsInfo.outerParamsInfoMap
      this.nowPanelOuterParamsBaseInfoV2[dvId] = outerParamsInfo.outerParamsInfoBaseMap
    },
    // 添加联动 下钻 等查询组件
    addViewTrackFilter(data, sourceData?) {
      const viewId = String(data.viewId)
      let trackInfo
      if (data.option === 'linkage') {
        // 维度日期类型转换
        viewFieldTimeTrans(
          sourceData === undefined ? this.canvasViewDataInfo[viewId] : sourceData,
          data
        )
        trackInfo = this.nowPanelTrackInfo
      } else {
        trackInfo = this.nowPanelJumpInfoTargetPanel
      }
      const affectedTargetIds = new Set<string>()
      let applied = false
      const checkQDList = [...data.dimensionList, ...data.quotaList]
      // 仅箱线图联动维度支持精确空值条件，跳转和指标沿用原有规则
      const boxPlotDimensions =
        data.option === 'linkage' && this.canvasViewInfo[viewId]?.type === 'box-plot'
          ? data.dimensionList
          : []
      const customFilterInfo = data.customFilter
      forEachCanvasComponent(this.componentData, element => {
        if (String(element.id) === viewId || !['UserView', 'VQuery'].includes(element.component)) {
          return
        }
        const targetApplied = this.trackFilterCursor(
          element,
          checkQDList,
          trackInfo,
          affectedTargetIds,
          viewId,
          customFilterInfo,
          boxPlotDimensions
        )
        applied ||= targetApplied
      })
      affectedTargetIds.forEach(id => useEmitt().emitter.emit('query-data-' + id))
      return applied
    },
    addWebParamsFilter(params, curComponentData = this.componentData) {
      if (params) {
        for (let index = 0; index < curComponentData.length; index++) {
          const element = curComponentData[index]
          if (['UserView'].includes(element.component)) {
            this.trackWebFilterCursor(element, params)
            this.componentData[index] = element
          } else if (element.component === 'Group') {
            element.propValue?.forEach((groupItem, index) => {
              this.trackWebFilterCursor(groupItem, params)
              element.propValue[index] = groupItem
            })
          } else if (element.component === 'DeTabs') {
            element.propValue?.forEach(tabItem => {
              tabItem.componentData?.forEach((tabComponent, index) => {
                this.trackWebFilterCursor(tabComponent, params)
                tabItem.componentData[index] = tabComponent
              })
            })
          }
        }
      }
    },
    // 添加外部参数的过滤条件
    // 添加外部参数的过滤条件
    addOuterParamsFilter(
      paramsPre,
      curComponentData = this.componentData,
      source = 'inner',
      dvId = this.dvInfo.id
    ) {
      // params 结构 {key1:value1,key2:value2}
      const params = {}
      const paramsVersion = (paramsPre && paramsPre['outerParamsVersion']) || 'v1'
      if (this.nowPanelOuterParamsBaseInfoV2[dvId]) {
        let errorCount = 0
        let errorMes = ''
        Object.keys(this.nowPanelOuterParamsBaseInfoV2[dvId]).forEach(key => {
          const targetInfo = this.nowPanelOuterParamsBaseInfoV2[dvId][key]
          const userParams = paramsPre ? paramsPre[key] : null
          const userParamsIsNull = !userParams || userParams.length === 0
          if (targetInfo.required && userParamsIsNull) {
            // 要求用户必填 但是用户没有输入参数
            errorCount++
            errorMes = errorMes + '[' + key + ']'
          } else if (
            userParamsIsNull &&
            targetInfo.enabledDefault &&
            targetInfo.defaultValue &&
            targetInfo.defaultValue.length > 0
          ) {
            // 非必填时 用户没有填写参数 但是启用默认值且有预设默认值时
            if (paramsVersion === 'v2') {
              params[key] = {
                operator: 'in',
                value: JSON.parse(targetInfo.defaultValue)
              }
            } else {
              params[key] = JSON.parse(targetInfo.defaultValue)
            }
          } else if (!userParamsIsNull) {
            params[key] = paramsPre[key]
          }
        })
        if (errorCount > 0) {
          ElMessage.error('参数' + errorMes + '不能为空')
          throw new Error('参数' + errorMes + '不能为空')
        }
      } else {
        return
      }

      if (params) {
        const preActiveComponentIds = []
        const trackInfo = this.nowPanelOuterParamsInfoV2[dvId]
        for (let index = 0; index < curComponentData.length; index++) {
          const element = curComponentData[index]
          if (['UserView', 'VQuery'].includes(element.component)) {
            this.trackOuterFilterCursor(
              element,
              params,
              preActiveComponentIds,
              trackInfo,
              source,
              paramsVersion
            )
            this.componentData[index] = element
          } else if (element.component === 'Group') {
            element.propValue?.forEach((groupItem, index) => {
              this.trackOuterFilterCursor(
                groupItem,
                params,
                preActiveComponentIds,
                trackInfo,
                source,
                paramsVersion
              )
              element.propValue[index] = groupItem
            })
          } else if (element.component === 'DeTabs') {
            element.propValue?.forEach(tabItem => {
              tabItem.componentData?.forEach((tabComponent, index) => {
                if (['UserView', 'VQuery'].includes(tabComponent.component)) {
                  this.trackOuterFilterCursor(
                    tabComponent,
                    params,
                    preActiveComponentIds,
                    trackInfo,
                    source,
                    paramsVersion
                  )
                  tabItem.componentData[index] = tabComponent
                } else if (tabComponent.component === 'Group') {
                  tabComponent.propValue?.forEach((groupItem, index) => {
                    this.trackOuterFilterCursor(
                      groupItem,
                      params,
                      preActiveComponentIds,
                      trackInfo,
                      source,
                      paramsVersion
                    )
                    tabComponent.propValue[index] = groupItem
                  })
                }
              })
            })
          }
        }
      }
    },
    trackWebFilterCursor(element, params) {
      if (params[element.id]) {
        element['webParamsFilters'] = params[element.id]
        useEmitt().emitter.emit('query-data-' + element.id)
      }
    },
    trackOuterFilterCursor(
      element,
      params,
      preActiveComponentIds,
      trackInfo,
      source,
      outerParamsVersion = 'v1'
    ) {
      // 弹窗区域禁用时 在弹窗区域的组件不生效
      if (
        !['UserView', 'VQuery'].includes(element.component) ||
        (element.category === 'hidden' && !this.canvasStyleData.popupAvailable)
      ) {
        return
      }
      const currentFilters = [] // 外部参数信息
      const defaultValueMap = {}
      // 外部参数 可能会包含多个参数
      Object.keys(params).forEach(function (sourceInfo) {
        // 获取外部参数的值 sourceInfo 是外部参数名称 支持数组传入
        let operatorV2, paramValue, paramValueStr, parmaValueSource
        if (outerParamsVersion === 'v2') {
          operatorV2 = params[sourceInfo].operator
          paramValue = params[sourceInfo].value
          paramValueStr = params[sourceInfo].value
          parmaValueSource = params[sourceInfo].value
        } else {
          paramValue = params[sourceInfo]
          paramValueStr = params[sourceInfo]
          parmaValueSource = params[sourceInfo]
        }
        const treePaths =
          outerParamsVersion === 'v2' ? getOuterTreePaths(params[sourceInfo].treePaths) : []
        let operator = 'in'
        if (paramValue && !Array.isArray(paramValue)) {
          paramValue = [paramValue]
          operator = 'eq'
        } else if (paramValue && Array.isArray(paramValue)) {
          if (paramValue.length === 1) {
            operator = 'eq'
          }
          paramValueStr = ''
          paramValue.forEach((innerValue, index) => {
            if (index === 0) {
              paramValueStr = innerValue
            } else {
              paramValueStr = paramValueStr + ',' + innerValue
            }
          })
        }
        // 获取所有目标联动信息
        const targetInfoList = trackInfo[sourceInfo] || []

        targetInfoList.forEach(targetInfo => {
          const targetInfoArray = targetInfo.split('#')
          const targetViewId = targetInfoArray[0] // 目标图表
          // DE_EMPTY 为清空条件标志
          if (element.component === 'UserView' && element.id === targetViewId) {
            if ('DE_EMPTY' !== paramValueStr && paramValueStr !== null && paramValueStr !== '') {
              // 如果目标图表 和 当前循环组件id相等 则进行条件增减
              const targetFieldId = targetInfoArray[1] // 目标图表列ID
              const condition = {
                fieldId: targetFieldId,
                operator: operatorV2 || operator,
                value: paramValue,
                viewIds: [targetViewId]
              }
              let j = currentFilters.length
              while (j--) {
                const filter = currentFilters[j]
                // 兼容性准备 viewIds 只会存放一个值
                if (targetFieldId === filter.fieldId && filter.viewIds.includes(targetViewId)) {
                  currentFilters.splice(j, 1)
                }
              }
              // 不存在该条件 且 条件有效 直接保存该条件

              currentFilters.push(condition)
            }
            preActiveComponentIds.push(element.id)
          }
          if (element.component === 'VQuery' && Array.isArray(element.propValue)) {
            element.propValue.forEach(filterItem => {
              if (filterItem.id === targetViewId) {
                const isTree = filterItem.displayType === '9'
                const originalPaths = isTree && treePaths.length ? treePaths : undefined
                let queryParams = originalPaths || paramValue
                if (!queryParams || (!isTree && treePaths.length && !paramValue?.length)) return

                const targetMatchMode = targetInfoArray[2] // 目标匹配模式
                if (targetMatchMode === 'filter') {
                  if (!originalPaths) {
                    queryParams = paramValue.map(option => {
                      if (isTree && option != null) {
                        return normalizeOuterTreePath(String(option))
                      }
                      if (typeof option === 'string' && option.includes(',')) {
                        return option.replace(/,/g, '-de-')
                      }
                      return option
                    })
                  }
                  // do filter
                  filterItem['optionFilter'] = queryParams
                  if (filterItem.defaultValueCheck) {
                    const result = filterParamsOptions(
                      deepCopy(filterItem['selectValue']),
                      deepCopy(queryParams)
                    )
                    if (result) {
                      filterItem['selectValue'] = result
                      filterItem['defaultValue'] = result
                    } else if (!filterItem.defaultValueFirstItem && !filterItem.required) {
                      filterItem.defaultValueCheck = false
                    }
                  }
                } else {
                  if (!originalPaths && !['1', '7'].includes(filterItem.displayType)) {
                    // 查询组件除了时间组件 其他入参只支持文本 这里全部转为文本
                    queryParams = paramValue.map(number => String(number))
                  }
                  filterItem.defaultMapValue = []
                  filterItem.mapValue = []
                  filterItem.defaultValueCheck = true
                  filterItem.defaultValueFirstItem = false
                  filterItem.timeType = 'fixed'
                  if (['0', '2'].includes(filterItem.displayType)) {
                    const { optionValueSource, field, displayId } = filterItem
                    const queryMapFlag = optionValueSource === 1 && field.id !== displayId
                    let queryMapParams = queryParams
                    if (queryMapFlag) {
                      queryParams = filterEnumParamsReduce(queryParams, field.id)
                      queryMapParams = filterEnumParams(queryParams, field.id)
                    }
                    // 0 文本类型 1 数字类型
                    if (filterItem.multiple) {
                      // multiple === true 多选
                      filterItem['selectValue'] = queryParams
                      filterItem['defaultValue'] = queryParams
                    } else {
                      // 单选
                      filterItem['selectValue'] = queryParams[0]
                      filterItem['defaultValue'] = queryParams[0]
                    }
                    filterItem['defaultMapValue'] = queryMapParams
                    filterItem['mapValue'] = queryMapParams
                  } else if (filterItem.displayType === '1') {
                    // 1 时间类型
                    filterItem['selectValue'] = queryParams[0]
                    filterItem['defaultValue'] = queryParams[0]
                  } else if (filterItem.displayType === '7') {
                    // 7 时间范围类型
                    filterItem['selectValue'] = queryParams
                    filterItem['defaultValue'] = queryParams
                  } else if (filterItem.displayType === '8') {
                    // 8 文本搜索
                    filterItem['conditionValueF'] = parmaValueSource + ''
                    filterItem['defaultConditionValueF'] = parmaValueSource + ''
                  } else if (isTree) {
                    const paths = originalPaths || queryParams.map(normalizeOuterTreePath)
                    if (filterItem.multiple) {
                      filterItem['selectValue'] = paths
                      filterItem['defaultValue'] = paths
                    } else {
                      filterItem['selectValue'] = paths[0]
                      filterItem['defaultValue'] = paths[0]
                    }
                  } else if (filterItem.displayType === '22') {
                    filterItem['defaultNumValueStart'] = queryParams[0]
                    filterItem['defaultNumValueEnd'] = queryParams[1]
                    filterItem['numValueStart'] = queryParams[0]
                    filterItem['numValueEnd'] = queryParams[1]
                  }
                  if (!originalPaths && 'DE_EMPTY' === paramValueStr) {
                    filterItem['selectValue'] = null
                    filterItem['defaultValue'] = null
                    filterItem['conditionValueF'] = null
                    filterItem['defaultConditionValueF'] = null
                  }
                  if (filterItem['defaultValue']) {
                    defaultValueMap[filterItem.id] = filterItem['defaultValue']
                  }
                }
              }
            })
            // 级联条件处理
            if (element.cascade?.length && Object.keys(defaultValueMap).length) {
              const allCascadeDataset = element.cascade
                .flat()
                .map(item => `--${item.datasetId}`)
                .join('')
              element.cascade.forEach(cascadeItem => {
                Object.keys(defaultValueMap).forEach(key => {
                  const curDefaultValue = defaultValueMap[key]
                  if (cascadeItem.length) {
                    cascadeItem.forEach(itemInner => {
                      if (itemInner.datasetId.includes(key) && curDefaultValue) {
                        itemInner['currentSelectValue'] = Array.isArray(curDefaultValue)
                          ? curDefaultValue
                          : [curDefaultValue]
                        itemInner['selectValue'] = Array.isArray(curDefaultValue)
                          ? curDefaultValue
                          : [curDefaultValue]
                      } else if (!allCascadeDataset.includes(key)) {
                        itemInner['currentSelectValue'] = []
                        itemInner['selectValue'] = []
                      }
                    })
                  }
                })
              })
            }
          }
        })
      })
      if (element.component === 'UserView') {
        element['outerParamsFilters'] = currentFilters
      }
      if (source === 'outer') {
        preActiveComponentIds.forEach(viewId => {
          useEmitt().emitter.emit('query-data-' + viewId)
        })
      }
    },
    trackFilterCursor(
      element,
      checkQDList,
      trackInfo,
      affectedTargetIds: Set<string>,
      viewId,
      customFilter?,
      boxPlotDimensions = []
    ) {
      const previousFilters = element.linkageFilters || []
      // 每个来源只替换自己的条件，表格和指标过滤沿用同样的规则。
      const currentFilters = previousFilters.filter(
        filter => String(filter.sourceViewId) !== viewId
      )
      let applied = false
      let appliedCustomFilter = false
      // 联动的图表情况历史条件
      const skipEmptyValue = this.canvasViewInfo[viewId]?.type === 'multi-scatter'
      checkQDList.forEach(QDItem => {
        const hasTimeRange = QDItem.timeValue && Array.isArray(QDItem.timeValue)
        const hasValue = QDItem.value !== null && QDItem.value !== undefined && QDItem.value !== ''
        // 多维散点图点击字段可能包含无效值，保留空值过滤
        if (skipEmptyValue && !hasTimeRange && !hasValue) {
          return
        }
        const sourceInfo = viewId + '#' + QDItem.id
        // 获取所有目标联动信息
        const targetInfoList = trackInfo?.[sourceInfo] || []
        const paramValue = [QDItem.value]
        targetInfoList.forEach(targetInfo => {
          const targetInfoArray = targetInfo.split('#')
          const targetViewId = targetInfoArray[0] // 目标图表
          if (element.component === 'UserView' && String(element.id) === targetViewId) {
            // 如果含有customFilter 仅加入customFilter
            if (customFilter && checkIsSameDs(this.canvasViewInfo, viewId, element.id)) {
              if (!appliedCustomFilter && customFilter.items?.length) {
                currentFilters.push({ filterType: 3, customFilter, sourceViewId: viewId })
                appliedCustomFilter = true
                applied = true
              }
            } else {
              // 如果目标图表 和 当前循环组件id相等 则进行条件增减
              const targetFieldId = targetInfoArray[1] // 目标图表列ID
              let condition
              // 原始 NULL 优先于日期转换结果，不将空分组解释为清除过滤
              const boxPlotDimension = boxPlotDimensions.includes(QDItem)
              if (boxPlotDimension && QDItem.value === null) {
                condition = {
                  fieldId: targetFieldId,
                  operator: 'null',
                  value: [],
                  viewIds: [targetViewId],
                  sourceViewId: viewId
                }
              } else if (hasTimeRange) {
                // 如果dimension.timeValue存在值且是数组 目前判断为是时间组件
                condition = {
                  fieldId: targetFieldId,
                  operator: 'between',
                  value: QDItem.timeValue,
                  viewIds: [targetViewId],
                  sourceViewId: viewId
                }
              } else if (hasValue || (boxPlotDimension && QDItem.value === '')) {
                condition = {
                  fieldId: targetFieldId,
                  operator: 'eq',
                  value: [QDItem.value],
                  ...(QDItem.linkageDateStyle === 'H_m_s' ? { dateStyle: 'H_m_s' } : {}),
                  ...(QDItem.linkageDateStyle === 'M_d'
                    ? { dateStyle: 'M_d', datePattern: QDItem.linkageDatePattern }
                    : {}),
                  viewIds: [targetViewId],
                  sourceViewId: viewId
                }
              }
              if (condition) {
                let j = currentFilters.length
                while (j--) {
                  const filter = currentFilters[j]
                  // 兼容性准备 viewIds 只会存放一个值
                  if (
                    targetFieldId === filter.fieldId &&
                    filter.viewIds?.some(id => String(id) === targetViewId) &&
                    (!filter.sourceViewId || String(filter.sourceViewId) === viewId)
                  ) {
                    currentFilters.splice(j, 1)
                  }
                }
                // 不存在该条件 且 条件有效 直接保存该条件
                currentFilters.push(condition)
                applied = true
              }
            }
          }
          if (element.component === 'VQuery' && Array.isArray(element.propValue)) {
            element.propValue?.forEach(filterItem => {
              if (String(filterItem.id) === targetViewId) {
                if (
                  ['H_m_s', 'M_d'].includes(QDItem.linkageDateStyle) &&
                  ['1', '7'].includes(filterItem.displayType)
                ) {
                  ElMessage.warning({
                    message: t(
                      QDItem.linkageDateStyle === 'M_d'
                        ? 'visualization.month_day_query_linkage_unsupported'
                        : 'visualization.time_only_query_linkage_unsupported'
                    ),
                    grouping: true
                  })
                  return
                }
                let queryParams = paramValue
                if (!['1', '7'].includes(filterItem.displayType)) {
                  // 查询组件除了时间组件 其他入参只支持文本 这里全部转为文本
                  queryParams = paramValue.map(number => String(number))
                }
                filterItem.defaultValueCheck = true
                filterItem.defaultValueFirstItem = false
                filterItem.timeType = 'fixed'
                if (['0', '2'].includes(filterItem.displayType)) {
                  const { optionValueSource, field, displayId } = filterItem
                  const queryMapFlag = optionValueSource === 1 && field.id !== displayId
                  let queryMapParams = queryParams
                  if (queryMapFlag) {
                    queryParams = filterEnumParamsReduce(queryParams, field.id)
                    queryMapParams = filterEnumParams(queryParams, field.id)
                  }
                  // 0 文本类型 1 数字类型
                  if (filterItem.multiple) {
                    // multiple === true 多选
                    filterItem['selectValue'] = queryParams
                    filterItem['defaultValue'] = queryParams
                  } else {
                    // 单选
                    filterItem['selectValue'] = queryParams[0]
                    filterItem['defaultValue'] = queryParams[0]
                  }
                  filterItem['defaultMapValue'] = queryMapParams
                  filterItem['mapValue'] = queryMapParams
                } else if (filterItem.displayType === '1') {
                  // 1 时间类型
                  filterItem['selectValue'] = queryParams[0]
                  filterItem['defaultValue'] = queryParams[0]
                } else if (filterItem.displayType === '7') {
                  // 7 时间范围类型
                  if (QDItem.timeValue && Array.isArray(QDItem.timeValue)) {
                    // 如果dimension.timeValue存在值且是数组 目前判断为是时间组件
                    filterItem['selectValue'] = QDItem.timeValue
                    filterItem['defaultValue'] = QDItem.timeValue
                  } else {
                    filterItem['selectValue'] = queryParams
                    filterItem['defaultValue'] = queryParams
                  }
                } else if (filterItem.displayType === '8') {
                  // 8 文本搜索
                  filterItem['conditionValueF'] = queryParams[0]
                  filterItem['defaultConditionValueF'] = queryParams[0]
                }
                applied = true
              }
            })
          }
        })
      })
      if (
        element.component === 'UserView' &&
        (applied || previousFilters.length !== currentFilters.length)
      ) {
        element.linkageFilters = currentFilters
        affectedTargetIds.add(String(element.id))
      }
      return applied
    },

    clearPanelLinkageInfo() {
      forEachCanvasComponent(this.componentData, item => {
        if (item.linkageFilters?.length) {
          item.linkageFilters.splice(0)
          useEmitt().emitter.emit('query-data-' + item.id)
        }
      })
    },
    setTabCollisionActiveId(tabId) {
      this.tabCollisionActiveId = tabId
    },
    setTabMoveInActiveId(tabId) {
      this.tabMoveInActiveId = tabId
    },
    setMousePointShadowMap(mousePoint) {
      this.mousePointShadowMap.mouseX = mousePoint.mouseX
      this.mousePointShadowMap.mouseY = mousePoint.mouseY
      this.mousePointShadowMap.width = mousePoint.width
      this.mousePointShadowMap.height = mousePoint.height
    },
    setTabMoveOutComponentId(componentId) {
      this.tabMoveOutComponentId = componentId
    },
    resetDvInfo() {
      this.invalidatedLinkageViewIds = {}
      this.dvInfo = {
        dataState: null,
        optType: null,
        id: null,
        name: null,
        pid: null,
        status: null,
        selfWatermarkStatus: null,
        watermarkInfo: {},
        type: null,
        mobileLayout: false,
        contentId: 0
      }
      this.mainScrollTop = 0
    },
    setViewDataDetails(viewId, chartDataInfo) {
      this.canvasViewDataInfo[viewId] = chartDataInfo.data
      const viewInfo = this.canvasViewInfo[viewId]
      if (viewInfo) {
        const oldCalParams = viewInfo.calParams
          ? viewInfo.calParams.reduce((map, params) => {
              map[params.id] = params.value
              return map
            }, {})
          : {}
        if (chartDataInfo.calParams) {
          chartDataInfo.calParams.forEach(paramsItem => {
            if (oldCalParams[paramsItem.id]) {
              paramsItem.value = oldCalParams[paramsItem.id]
            }
          })
        }
        this.canvasViewInfo[viewId]['calParams'] = chartDataInfo.calParams || null
      }
    },
    getViewDataDetails(viewId) {
      return this.canvasViewDataInfo[viewId]
    },
    setViewOriginData(viewId, dataInfo) {
      this.canvasViewOriginDataInfo[viewId] = dataInfo
    },
    getViewOriginData(viewId) {
      return this.canvasViewOriginDataInfo[viewId]
    },
    setViewInstanceInfo(viewId, instance) {
      this.canvasViewInstanceInfo[viewId] = instance
    },
    getViewInstanceInfo(viewId) {
      return this.canvasViewInstanceInfo[viewId]
    },
    setLastViewRequestInfo(viewId, viewRequestInfo) {
      this.lastViewRequestInfo[viewId] = viewRequestInfo
    },
    getLastViewRequestInfo(viewId) {
      return this.lastViewRequestInfo[viewId]
    },
    getViewDetails(viewId) {
      return this.canvasViewInfo[viewId]
    },
    updateDvInfoCall(status = 1, newId?, contentId?) {
      if (this.dvInfo) {
        this.dvInfo.dataState = 'ready'
        this.dvInfo.optType = null
        if (newId) {
          this.dvInfo.id = newId
        }
        if (contentId) {
          this.dvInfo.contentId = contentId
        }
        this.dvInfo.status = status
      }
    },
    popAreaActiveSwitch() {
      if (this.canvasState['curPointArea'] === 'base') {
        this.canvasState['curPointArea'] = 'hidden'
      } else {
        this.canvasState['curPointArea'] = 'base'
      }
    },
    canvasStateChange({ key, value }) {
      if (this.canvasState[key] && value) {
        this.canvasState[key] = value
      }
    },
    createInit(dvType, resourceId?, pid?, watermarkInfo?, preName) {
      const optName =
        dvType === 'dashboard' ? t('visualization.new_dashboard') : t('visualization.new_screen')
      const name = preName ? preName : optName
      this.hiddenListStatus = false
      this.dvInfo = {
        dataState: 'prepare',
        optType: null,
        id: resourceId,
        name: name,
        pid: pid,
        type: dvType,
        status: 0,
        selfWatermarkStatus: true,
        watermarkInfo: watermarkInfo,
        mobileLayout: false,
        contentId: '0',
        weight: 9
      }
      const canvasStyleDataNew =
        dvType === 'dashboard'
          ? DEFAULT_CANVAS_STYLE_DATA_LIGHT
          : DEFAULT_CANVAS_STYLE_DATA_SCREEN_DARK

      this.canvasStyleData = deepCopy(canvasStyleDataNew)
      this.canvasStyleData.dvType = dvType
      if (dvType === 'dataV') {
        this.canvasStyleData.scale = 100
        this.canvasStyleData.scaleWidth = 100
        this.canvasStyleData.scaleHeight = 100
        this.canvasStyleData.tScale = 0.6
        this.canvasStyleData.tScaleWidth = 0.6
        this.canvasStyleData.tScaleHeight = 0.6
      } else {
        this.canvasStyleData.scale = 60
        this.canvasStyleData.scaleWidth = 60
        this.canvasStyleData.scaleHeight = 60
        this.canvasStyleData.tScale = 1
        this.canvasStyleData.tScaleWidth = 1
        this.canvasStyleData.tScaleHeight = 1
      }
      this.componentData = []
      this.canvasViewInfo = {}
    },
    invalidateChartLinkage(viewId: string | number) {
      if (viewId) this.invalidateChartLinkages(new Set([String(viewId)]))
    },
    removeCanvasComponentLinkage(component: Parameters<typeof forEachCanvasComponent>[0][number]) {
      const viewIds = new Set<string>()
      const sourceIds = new Set<string>()
      forEachCanvasComponent([component], item => {
        if (item.component !== 'UserView' || !item.id) return
        viewIds.add(String(item.id))
        item.linkageFilters?.forEach(filter => {
          if (filter.sourceViewId) sourceIds.add(String(filter.sourceViewId))
        })
      })
      this.invalidateChartLinkages(viewIds, sourceIds)
    },
    invalidateChartLinkages(viewIds: Set<string>, sourceIds = new Set<string>()) {
      if (!viewIds.size) return
      const trackInfo: LinkageTrackInfo = this.nowPanelTrackInfo
      viewIds.forEach(id => {
        this.invalidatedLinkageViewIds[id] = ++linkageChangeSequence
      })
      Object.entries(trackInfo).forEach(([source, targets]) => {
        if (targets.some(target => viewIds.has(linkageViewId(target)))) {
          sourceIds.add(linkageViewId(source))
        }
      })
      this.setNowPanelTrackInfo(trackInfo)

      const remainingSources = new Set<string>()
      const emitter = useEmitt().emitter
      forEachCanvasComponent(this.componentData, item => {
        const filters = item.linkageFilters
        if (!filters?.length) return
        if (viewIds.has(String(item.id))) {
          filters.forEach(filter => {
            if (filter.sourceViewId) sourceIds.add(String(filter.sourceViewId))
          })
          filters.splice(0)
          return
        }
        const remaining = filters.filter(filter => !viewIds.has(String(filter.sourceViewId)))
        remaining.forEach(filter => remainingSources.add(String(filter.sourceViewId)))
        if (remaining.length !== filters.length) {
          filters.splice(0, filters.length, ...remaining)
          emitter.emit('query-data-' + item.id)
        }
      })
      sourceIds.forEach(id => {
        if (!remainingSources.has(id)) viewIds.add(id)
      })
      viewIds.forEach(viewId => emitter.emit('clearPanelLinkage', { viewId }))
    },
    canvasDataInit() {
      this.invalidatedLinkageViewIds = {}
      this.canvasViewInfo = {}
      this.componentData = []
      this.componentDataMultiply = []
      this.canvasViewInfoMultiply = {}
      this.dvInfo = {
        dataState: null,
        optType: null,
        id: null,
        name: null,
        pid: null,
        status: null,
        selfWatermarkStatus: null,
        watermarkInfo: {},
        type: null,
        mobileLayout: false,
        contentId: '0'
      }
      this.canvasStyleData = { ...deepCopy(DEFAULT_CANVAS_STYLE_DATA_DARK), backgroundColor: null }
    },
    removeGroupArea(curComponentData = this.componentData) {
      // 清理临时组件
      const groupAreaHis = curComponentData?.filter(ele => ele?.component === 'GroupArea')
      if (groupAreaHis && groupAreaHis.length > 0) {
        groupAreaHis.forEach(ele => {
          this.deleteComponentById(ele.id, curComponentData)
        })
      }
    },
    setViewPageInfo(viewId, pageInfo) {
      if (this.canvasViewInfo[viewId]) {
        this.canvasViewInfo[viewId].pageInfo = pageInfo
      }
    },
    getViewPageInfo(viewId) {
      return this.canvasViewInfo[viewId]?.pageInfo
    }
  }
})

export const dvMainStoreWithOut = () => {
  return dvMainStore(store)
}
