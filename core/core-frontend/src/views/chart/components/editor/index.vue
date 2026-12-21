<script lang="ts" setup>
import { Expand, Fold, Setting } from '@element-plus/icons-vue'
import dvInfoSvg from '@/assets/svg/dv-info.svg'
import icon_deleteTrash_outlined from '@/assets/svg/icon_delete-trash_outlined.svg'
import icon_info_outlined from '@/assets/svg/icon_info_outlined.svg'
import iconFilter from '@/assets/svg/icon-filter.svg'
import icon_edit_outlined from '@/assets/svg/icon_edit_outlined.svg'
import icon_refresh_outlined from '@/assets/svg/icon_refresh_outlined.svg'
import icon_add_outlined from '@/assets/svg/icon_add_outlined.svg'
import icon_searchOutline_outlined from '@/assets/svg/icon_search-outline_outlined.svg'
import icon_copy_outlined from '@/assets/svg/icon_copy_outlined.svg'
import {
  PropType,
  reactive,
  ref,
  watch,
  toRefs,
  computed,
  nextTick,
  onBeforeMount,
  provide,
  unref,
  toRaw,
  onBeforeUnmount,
  onMounted,
  defineAsyncComponent
} from 'vue'
import Icon from '@/components/icon-custom/src/Icon.vue'
import type { FormInstance, FormRules } from 'element-plus-secondary'
import { useAppStoreWithOut } from '@/store/modules/app'
import { useI18n } from '@/hooks/web/useI18n'
import { Tree } from '../../../visualized/data/dataset/form/CreatDsGroup.vue'
import { useEmitt } from '@/hooks/web/useEmitt'
import { ElMessage, ElTreeSelect } from 'element-plus-secondary'
import draggable from 'vuedraggable'
import DimensionItem from './drag-item/DimensionItem.vue'
import { fieldType } from '@/utils/attr'
import QuotaItem from '@/views/chart/components/editor/drag-item/QuotaItem.vue'
import DragPlaceholder from '@/views/chart/components/editor/drag-item/DragPlaceholder.vue'
import FilterTree from './filter/FilterTree.vue'
import QuotaFilterEditor from '@/views/chart/components/editor/filter/QuotaFilterEditor.vue'
import ResultFilterEditor from '@/views/chart/components/editor/filter/ResultFilterEditor.vue'
import { ElIcon } from 'element-plus-secondary'
import DrillItem from '@/views/chart/components/editor/drag-item/DrillItem.vue'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { storeToRefs } from 'pinia'
import { BASE_VIEW_CONFIG, getViewConfig } from '@/views/chart/components/editor/util/chart'
import { useRouter, useRoute } from 'vue-router_2'
import CompareEdit from '@/views/chart/components/editor/drag-item/components/CompareEdit.vue'
import { formatterItem as defaultFormatter } from '@/views/chart/components/js/formatter'
import ValueFormatterEdit from '@/views/chart/components/editor/drag-item/components/ValueFormatterEdit.vue'
import CustomSortEdit from '@/views/chart/components/editor/drag-item/components/CustomSortEdit.vue'
import SortPriorityEdit from '@/views/chart/components/editor/drag-item/components/SortPriorityEdit.vue'
import { snapshotStoreWithOut } from '@/store/modules/data-visualization/snapshot'
import CalcFieldEdit from '@/views/visualized/data/dataset/form/CalcFieldEdit.vue'
import { getFieldName, guid } from '@/views/visualized/data/dataset/form/util'
import { cloneDeep, get, debounce, set, concat, merge } from 'lodash-es'
import { deleteField, saveField } from '@/api/dataset'
import { getWorldTree, listCustomGeoArea } from '@/api/map'
import chartViewManager from '@/views/chart/components/js/panel'
import {
  matchesAxisFieldFilter,
  getAxisFieldError,
  getAxisLimit,
  getChartAxisErrors
} from '@/views/chart/components/js/panel/common/axis'
import DatasetSelect from '@/views/chart/components/editor/dataset-select/DatasetSelect.vue'
import { useDraggable } from '@vueuse/core'
import { PluginComponent } from '@/components/plugin'
import { legacyMetricThreshold, remapMetricDates } from '@/custom-component/metric-board/model'
import { Field, getFieldByDQ, copyChartField, deleteChartField } from '@/api/chart'
import ChartTemplateInfo from '@/views/chart/components/editor/common/ChartTemplateInfo.vue'
import { useEmbedded } from '@/store/modules/embedded'
import { iconFieldMap } from '@/components/icon-group/field-list'
import {
  iconFieldCalculatedMap,
  iconFieldCalculatedQMap
} from '@/components/icon-group/field-calculated-list'
import { useCache } from '@/hooks/web/useCache'
import { canvasSave } from '@/utils/canvasUtils'
const OpenHandler = defineAsyncComponent(
  () => import('@/views/component/embedded-iframe/OpenHandler.vue')
)

const { wsCache } = useCache('localStorage')
const embeddedStore = useEmbedded()
const snapshotStore = snapshotStoreWithOut()
const dvMainStore = dvMainStoreWithOut()
const {
  canvasCollapse,
  curComponent,
  componentData,
  editMode,
  mobileInPc,
  fullscreenFlag,
  dvInfo
} = storeToRefs(dvMainStore)
const router = useRouter()
let componentNameEdit = ref(false)
let inputComponentName = ref({ id: null, name: null })
let componentNameInput = ref(null)
const VQueryChartStyle = defineAsyncComponent(
  () => import('@/views/chart/components/editor/editor-style/VQueryChartStyle.vue')
)

const MetricData = defineAsyncComponent(
  () => import('@/custom-component/metric-board/MetricData.vue')
)
const MetricBasic = defineAsyncComponent(
  () => import('@/custom-component/metric-board/MetricBasic.vue')
)
const MetricStyle = defineAsyncComponent(
  () => import('@/custom-component/metric-board/MetricStyle.vue')
)
const ChartStyle = defineAsyncComponent(
  () => import('@/views/chart/components/editor/editor-style/ChartStyle.vue')
)

const Senior = defineAsyncComponent(
  () => import('@/views/chart/components/editor/editor-senior/Senior.vue')
)

const ChartTypeSelect = defineAsyncComponent(
  () => import('@/views/chart/components/editor/chart-type/ChartTypeSelect.vue')
)

const { t } = useI18n()
const loading = ref(false)
const tabActive = ref('data')
const curDatasetWeight = ref(0)
const onDatasetWeightChange = (weight?: number) => {
  curDatasetWeight.value = weight ?? 0
}
const renameForm = ref<FormInstance>()
const { emitter } = useEmitt({
  name: 'set-table-column-width',
  callback: args => onTableColumnWidthChange(args)
})
useEmitt({
  name: 'set-page-size',
  callback: args => onTablePageSizeChange(args)
})
const props = defineProps({
  view: {
    type: Object as PropType<ChartObj>,
    required: false,
    default() {
      return { ...BASE_VIEW_CONFIG }
    }
  },
  datasetTree: {
    type: Array as PropType<Tree[]>,
    default: () => []
  },
  themes: {
    type: String as PropType<EditorTheme>,
    default: 'dark'
  }
})

const editCalcField = ref(false)
const isCalcFieldAdd = ref(true)
const calcEdit = ref()
const route = useRoute()

const onComponentNameChange = () => {
  snapshotStore.recordSnapshotCache('onComponentNameChange')
}

const closeEditComponentName = () => {
  componentNameEdit.value = false
  if (curComponent.value.id !== inputComponentName.value.id) {
    return
  }
  if (!inputComponentName.value.name || !inputComponentName.value.name.trim()) {
    return
  }
  if (inputComponentName.value.name.trim() === view.value.title) {
    return
  }
  if (
    inputComponentName.value.name.trim().length > 64 ||
    inputComponentName.value.name.trim().length < 2
  ) {
    ElMessage.warning('名称字段长度2-64个字符')
    editComponentName()
    return
  }
  view.value.title = inputComponentName.value.name
  if (view.value.type === 'VQuery') {
    view.value.customStyle.component.title = inputComponentName.value.name
  }
  if (curComponent.value) {
    curComponent.value.label = inputComponentName.value.name
    curComponent.value.name = inputComponentName.value.name
  }
  inputComponentName.value.name = ''
  inputComponentName.value.id = ''
}

const editComponentName = () => {
  componentNameEdit.value = true
  inputComponentName.value.name = view.value.title
  inputComponentName.value.id = view.value.id
  nextTick(() => {
    componentNameInput.value.focus()
  })
}
const toolTip = computed(() => {
  return props.themes || 'dark'
})

const templateStatusShow = computed(() => {
  return (
    view.value['dataFrom'] === 'template' &&
    view.value.type !== 'picture-group' &&
    !mobileInPc.value
  )
})

const { view } = toRefs(props)
const metricFocus = ref()
const seniorRef = ref()
const seniorChart = computed(() => {
  const chart = view.value
  if (chart.type !== 'metric-board') return chart
  // 只在编辑条件样式时写回新结构，打开历史看板或取消编辑不改动原配置
  const legacy = legacyMetricThreshold(chart)
  if (!legacy && chart.senior.threshold) return chart
  const threshold = legacy ?? cloneDeep(BASE_VIEW_CONFIG.senior.threshold)
  return { ...chart, senior: { ...chart.senior, threshold } }
})
useEmitt({
  name: 'metric-board-focus',
  callback: target => {
    if (view.value?.type !== 'metric-board' || target.viewId !== view.value.id) return
    if (tabActive.value === 'senior' && target.part === 'current') {
      seniorRef.value?.openThreshold()
      return
    }
    tabActive.value = 'style'
    metricFocus.value = target
  }
})

const normalizeRichTextTitle = () => {
  if (view.value?.type !== 'rich-text') {
    return
  }
  const textStyle = view.value.customStyle?.text
  if (textStyle && textStyle.richTextTitleEnabled !== true) {
    textStyle.show = false
  }
}

watch(
  () => [view.value?.id, view.value?.type, view.value?.customStyle?.text?.richTextTitleEnabled],
  () => {
    normalizeRichTextTitle()
  },
  { immediate: true }
)

let cacheId = ''

const clearRemove = items => {
  if (items) {
    items.forEach(item => removeItems(item))
  }
}

onBeforeMount(() => {
  cacheId = route.query.id as unknown as string
})

onBeforeUnmount(() => {
  cacheId = ''
  fieldsRequestId++
})

onMounted(() => {
  useEmitt({
    name: 'clear-remove',
    callback: clearRemove
  })
})

const appStore = useAppStoreWithOut()
const isDataEaseBi = computed(() => appStore.getIsDataEaseBi || appStore.getIsIframe)
const itemFormRules = reactive<FormRules>({
  chartShowName: [
    { required: true, message: t('commons.input_content'), trigger: 'change' },
    { max: 50, message: t('commons.char_can_not_more_50'), trigger: 'change' }
  ]
})

const state = reactive({
  extData: '',
  moveId: -1,
  dimension: [],
  quota: [],
  dimensionData: [],
  quotaData: [],
  renameItem: false,
  itemForm: {
    name: '',
    chartShowName: '',
    index: 0,
    renameType: ''
  },
  quotaFilterEdit: false,
  quotaItem: {},
  resultFilterEdit: false,
  filterItem: {},
  chartForFilter: {},
  searchField: '',
  quotaItemCompare: {},
  showEditQuotaCompare: false,
  showValueFormatter: false,
  valueFormatterItem: null as Axis & { index: number; formatterType: string },
  showCustomSort: false,
  showSortPriority: false,
  sortPriority: [],
  customSortList: [],
  customSortField: {},
  currEditField: {},
  worldTree: [],
  areaId: '',
  chartTypeOptions: [],
  useless: null
})

const filedList = computed(() => {
  return [...state.dimension, ...state.quota].filter(ele => ele.id !== 'count' && !!ele.summary)
})

provide('filedList', () => filedList.value)
provide('quota', () => state.quota)
const quotaFieldsReady = ref(false)
let fieldsRequestId = 0
let metricDatasetChange: { chart: ChartObj; datasetId: Field['id']; previous: Field[] } | undefined
watch(
  [() => view.value['tableId'], () => view.value.id],
  () => {
    fieldsRequestId++
    quotaFieldsReady.value = false
    nextTick(() => {
      if ('picture-group' === props.view.type) {
        return
      }
      getFields(props.view.tableId, props.view.id, props.view.type)
      const nodeId = view.value['tableId']
      if (!!nodeId) {
        cacheId = nodeId as unknown as string
      }
    })
  },
  { deep: true, immediate: true }
)
const getFields = (id, chartId, type) => {
  const requestId = ++fieldsRequestId
  quotaFieldsReady.value = false
  if (id && chartId) {
    fieldLoading.value = true
    getFieldByDQ(id, chartId, { type: type })
      .then(res => {
        if (requestId !== fieldsRequestId) {
          return
        }
        state.dimension = (res.dimensionList as unknown as Field[]) || []
        state.quota = (res.quotaList as unknown as Field[]) || []
        state.dimensionData = JSON.parse(JSON.stringify(state.dimension))
        state.quotaData = JSON.parse(JSON.stringify(state.quota))

        if (
          metricDatasetChange?.chart === view.value &&
          metricDatasetChange.datasetId === id &&
          type === 'metric-board'
        ) {
          if (remapMetricDates(view.value, metricDatasetChange.previous, state.dimension)) {
            ElMessage.warning(t('chart.mb.reselectDate'))
          }
          metricDatasetChange = undefined
        }
        quotaFieldsReady.value = true
        fieldLoading.value = false
        emitter.emit('dataset-change')
      })
      .catch(() => {
        if (requestId !== fieldsRequestId) {
          return
        }
        state.dimension = []
        state.quota = []
        state.dimensionData = []
        state.quotaData = []

        fieldLoading.value = false
      })
  } else {
    state.dimension = []
    state.quota = []
    state.dimensionData = []
    state.quotaData = []

    fieldLoading.value = false
  }
}

const chartStyleShow = computed(() => {
  return (
    !['richText', 'Picture'].includes(view.value.type) &&
    curComponent.value &&
    curComponent.value.component === 'UserView'
  )
})

const chartViewInstance = computed(() => {
  return chartViewManager.getChartView(view.value.render, view.value.type)
})
const showAxis = (axis: AxisType) => chartViewInstance.value?.axis?.includes(axis)
const areaSelect = ref()
const expandKeys = ref([])
watch(
  () => [view.value.type, view.value],
  newVal => {
    if (showAxis('area')) {
      if (!state.worldTree?.length) {
        getWorldTree().then(async res => {
          const customAreaList = (await listCustomGeoArea()).data
          const customRoot = {
            id: 'customRoot',
            name: '自定义区域',
            disabled: true
          }
          if (customAreaList.length) {
            customRoot.children = customAreaList
          }
          state.worldTree.splice(0, state.worldTree.length, res.data, customRoot)
          state.areaId = view.value?.customAttr?.map?.id
        })
      } else {
        state.areaId = view.value?.customAttr?.map?.id
      }
      areaSelect.value?.blur()
      expandKeys.value.splice(0)
      areaSelect.value?.setCurrentKey(state.areaId)
    }
    state.chartTypeOptions.splice(0, state.chartTypeOptions.length, getViewConfig(newVal[0]))
    state.useless = newVal[0]
  },
  { immediate: true, deep: false }
)
const treeProps = {
  label: 'name',
  children: 'children',
  disabled: 'disabled'
}

const recordSnapshotInfo = type => {
  view.value['dataFrom'] = 'calc'
  snapshotStore.recordSnapshotCache(type, view.value.id)
}

const changeDataset = (datasetId: Field['id']) => {
  if (view.value.type === 'metric-board') {
    metricDatasetChange = { chart: view.value, datasetId, previous: state.dimension }
  }
  dvMainStore.invalidateChartLinkage(view.value.id)
  view.value['calParams'] = []
  recordSnapshotInfo('calcData')
}

const filterNode = (value, data) => {
  if (!value) {
    return true
  }
  return data.name?.includes(value)
}

const allFields = computed(() => {
  return concat(state.quotaData, state.dimensionData)
})

const queryList = computed(() => {
  let arr = []
  componentData.value.forEach(com => {
    if (com.innerType === 'VQuery') {
      arr.push(com)
    }
    if ('DeTabs' === com.innerType) {
      com.propValue?.forEach(itx => {
        arr = [...itx.componentData.filter(item => item.innerType === 'VQuery'), ...arr]
      })
    }
  })
  return arr
})

/**
 * 候选过滤由图表声明，轴上的组合条件仍在拖入时按当前配置检查
 */
const filterQuotaByChartType = quotaList => {
  const filter = chartViewInstance.value?.quotaFilter
  return filter ? quotaList?.filter(item => matchesAxisFieldFilter(item, filter)) : quotaList
}

const quotaData = computed(() => {
  let result = filterQuotaByChartType(JSON.parse(JSON.stringify(state.quota)))
  if (state.searchField) {
    result = result.filter(item =>
      item.name.toLowerCase().includes(state.searchField.toLowerCase())
    )
  }
  return result
})
const dimensionData = computed(() => {
  let result = JSON.parse(JSON.stringify(state.dimensionData))
  if (state.searchField) {
    result = result.filter(item =>
      item.name.toLowerCase().includes(state.searchField.toLowerCase())
    )
  }
  return result
})
const realQuota = computed(() => {
  return filterQuotaByChartType(JSON.parse(JSON.stringify(state.quota)))
})
provide('quotaData', realQuota)

const startToMove = (e: DragEvent, item) => {
  e.dataTransfer.setData(
    'dimension',
    JSON.stringify(
      item
        .filter(ele => ele.id)
        .map(ele => ({ ...cloneDeep(unref(ele)), datasetId: view.value.tableId }))
    )
  )
}

const dimensionItemChange = item => {
  recordSnapshotInfo('calcData')
  chartViewInstance.value?.onFieldChange?.(view.value, item)
}
const dimensionItemRemove = item => {
  recordSnapshotInfo('calcData')
  if (item.removeType === 'dimension') {
    view.value.xAxis.splice(item.index, 1)
  } else if (item.removeType === 'dimensionExt') {
    view.value.xAxisExt.splice(item.index, 1)
  } else if (item.removeType === 'dimensionStack') {
    view.value.extStack.splice(item.index, 1)
  } else if (item.removeType === 'quota') {
    view.value.yAxis.splice(item.index, 1)
  } else if (item.removeType === 'quotaExt') {
    view.value.yAxisExt.splice(item.index, 1)
  } else if (item.removeType === 'xAxisExtRight') {
    view.value.extBubble.splice(item.index, 1)
  } else if (item.removeType === 'flowMapStartName') {
    view.value.flowMapStartName.splice(item.index, 1)
  } else if (item.removeType === 'flowMapEndName') {
    view.value.flowMapEndName.splice(item.index, 1)
  } else if (item.removeType === 'extColor') {
    view.value.extColor.splice(item.index, 1)
  }
}

const quotaItemChange = (axis: Axis, axisType: AxisType) => {
  recordSnapshotInfo('calcData')
  // do quotaItemChange
  emitter.emit('updateAxis', { axisType, axis: [axis], editType: 'update' })
}

const aggregateChange = () => {
  recordSnapshotInfo('calcData')
}

const quotaItemRemove = item => {
  recordSnapshotInfo('calcData')
  let axisType: AxisType = item.removeType
  let axis
  if (item.removeType === 'quota') {
    axisType = 'yAxis'
    axis = view.value.yAxis.splice(item.index, 1)
  } else if (item.removeType === 'dimension') {
    axisType = 'xAxis'
    axis = view.value.xAxis.splice(item.index, 1)
  } else if (item.removeType === 'quotaExt') {
    axisType = 'yAxisExt'
    axis = view.value.yAxisExt.splice(item.index, 1)
  } else if (item.removeType === 'extLabel') {
    axis = view.value.extLabel.splice(item.index, 1)
  } else if (item.removeType === 'extTooltip') {
    axis = view.value.extTooltip.splice(item.index, 1)
  } else if (item.removeType === 'extBubble') {
    axis = view.value.extBubble.splice(item.index, 1)
  } else if (item.removeType === 'extColor') {
    axis = view.value.extColor.splice(item.index, 1)
  }
  useEmitt().emitter.emit('removeAxis', { axisType, axis, editType: 'remove' })
}

const isFilterActive = computed(() => {
  return !!view.value.customFilter?.items?.length
})

const drillItemChange = () => {
  recordSnapshotInfo('calcData')
  // temp do nothing
}
const drillItemRemove = item => {
  recordSnapshotInfo('calcData')
  view.value.drillFields.splice(item.index, 1)
}

const customSortAxis = ref<AxisType>('xAxis')
const customSort = () => {
  state.showCustomSort = true
}
const customSortChange = val => {
  state.customSortList = val
}
const closeCustomSort = () => {
  state.showCustomSort = false
  state.customSortField = {}
  state.customSortList = []
}
const saveCustomSort = () => {
  view.value[customSortAxis.value].forEach(ele => {
    if (ele.id === state.customSortField.id) {
      ele.sort = 'custom_sort'
      ele.customSort = state.customSortList
    }
  })
  closeCustomSort()
}
const onCustomSort = item => {
  recordSnapshotInfo('render')
  state.customSortField = view.value.xAxis[item.index]
  customSortAxis.value = 'xAxis'
  customSort()
}

const onStackCustomSort = item => {
  recordSnapshotInfo('render')
  state.customSortField = view.value.extStack[item.index]
  customSortAxis.value = 'extStack'
  customSort()
}

const onExtCustomSort = item => {
  recordSnapshotInfo('render')
  state.customSortField = view.value.xAxisExt[item.index]
  customSortAxis.value = 'xAxisExt'
  customSort()
}

const onExtCustomRightSort = item => {
  recordSnapshotInfo('render')
  state.customSortField = view.value.extBubble[item.index]
  customSortAxis.value = 'extBubble'
  customSort()
}

const onCustomFlowMapStartNameSort = item => {
  recordSnapshotInfo('render')
  state.customSortField = view.value.flowMapStartName[item.index]
  customSortAxis.value = 'flowMapStartName'
  customSort()
}

const onCustomFlowMapEndNameSort = item => {
  recordSnapshotInfo('render')
  state.customSortField = view.value.flowMapEndName[item.index]
  customSortAxis.value = 'flowMapEndName'
  customSort()
}
const onCustomExtColorSort = item => {
  recordSnapshotInfo('render')
  state.customSortField = view.value.extColor[item.index]
  customSortAxis.value = 'extColor'
  customSort()
}
const onDrillCustomSort = item => {
  recordSnapshotInfo('render')
  state.customSortField = view.value.drillFields[item.index]
  customSortAxis.value = 'drillFields'
  customSort()
}
const onMove = e => {
  recordSnapshotInfo('calcData')
  state.moveId = e.draggedContext.element.id
  return true
}
// drag
const dragCheckType = (list, type) => {
  const spec: AxisSpec = { name: '', type }
  let valid = true
  for (let i = list.length - 1; i >= 0; i--) {
    if (getAxisFieldError(list[i], spec)) {
      list.splice(i, 1)
      valid = false
    }
  }
  if (!valid) ElMessage.warning(t(type === 'd' ? 'chart.error_q_2_d' : 'chart.error_d_2_q'))
  return valid
}
const getDragAddIndex = (list, e) => {
  const dragIndex = e?.newDraggableIndex ?? e?.newIndex
  if (typeof dragIndex === 'number' && dragIndex >= 0 && dragIndex < list.length) {
    return dragIndex
  }
  // 字段列表原生拖拽可能插入到中间，索引异常时按 moveId 找回新增项
  for (let i = list.length - 1; i >= 0; i--) {
    if (list[i]?.id === state.moveId) {
      return i
    }
  }
  return list.length - 1
}
const dragMoveDuplicate = (list, e, mode) => {
  if (!list?.length) {
    return
  }
  const dragIndex = getDragAddIndex(list, e)
  if (mode === 'ds') {
    list.splice(dragIndex, 1)
  } else {
    if (list[dragIndex]?.id !== state.moveId) {
      return
    }
    const dup = list.filter(function (m) {
      return m.id === state.moveId
    })
    if (dup && dup.length > 1) {
      list.splice(dragIndex, 1)
      return dup
    }
  }
}
const dragRemoveAggField = (list, e) => {
  const dragIndex = getDragAddIndex(list, e)
  const dragItem = list[dragIndex]
  if (dragItem?.id === state.moveId && dragItem.summary === '') {
    list.splice(dragIndex, 1)
  }
}

const showAggregate = computed<boolean>(() => {
  if (chartViewInstance.value?.supportsDateAggregate) {
    const tempYAxis = view.value.yAxis[0]
    const tempYAxisExt = view.value.yAxisExt[0]
    if (
      (tempYAxis && tempYAxis.groupType === 'd') ||
      (tempYAxisExt && tempYAxisExt.groupType === 'd')
    ) {
      return true
    }
  }
  return false
})

// 只报告历史字段与当前声明的差异，打开编辑器时不删除字段或写回配置
const axisErrors = computed(() => getChartAxisErrors(view.value, chartViewInstance.value))
// 面板与手动更新按钮共用首条错误，保留具体轴名称便于用户定位
const axisErrorMessage = computed(() => {
  const error = axisErrors.value[0]
  return error ? `${chartViewInstance.value.axisConfig[error.axis].name}: ${t(error.message)}` : ''
})

const metricResultDisabled = computed(
  () => view.value.type === 'metric-board' && !view.value.xAxis?.length
)

const disableUpdate = computed(() => {
  if (view.value.type === 'metric-board' && !view.value.yAxis?.length) return true
  let flag = false
  if (view.value.type === 'table-info') {
    return flag
  }
  if (!chartViewInstance.value) {
    return flag
  }
  const axisConfig = chartViewInstance.value.axisConfig
  if (!axisConfig) {
    return flag
  }
  for (const key in axisConfig) {
    if (Object.prototype.hasOwnProperty.call(axisConfig, key)) {
      const axis = view.value[key]
      if (axis instanceof Array) {
        axis.forEach(a => {
          if (a.desensitized) {
            flag = true
          }
        })
      }
    }
  }
  return flag
})

/**
 * 原拖拽入口：列表已包含拖入字段，先校验该字段，再发出原有事件
 * 无效字段仅从本次加入的位置撤回，不顺带删除其他历史无效字段
 * 事件、快照及样式联动仍由编辑器负责，公共规则函数只给出判断
 */
const addAxis = (e, axis: AxisType) => {
  recordSnapshotInfo('calcData')
  const definition = chartViewInstance.value
  const spec = definition?.axisConfig[axis]
  if (!spec) return
  const list = view.value[axis]
  const index = getDragAddIndex(list, e)
  const field = list[index]
  if (!field) return
  const error = getAxisFieldError(field, spec, view.value)
  if (error) {
    list.splice(index, 1)
    ElMessage.warning(t(error))
    return
  }
  if (!spec.duplicate && list.some((item, i) => i !== index && item.id === field.id)) {
    list.splice(index, 1)
    ElMessage.warning(t('chart.axis_duplicate_invalid'))
    return
  }
  // 用户添加或切换拆分维度时，沿用原来的轴替换和数量收敛行为
  for (const [key, axisSpec] of Object.entries(definition.axisConfig)) {
    if (key !== axis && axisSpec.limitWhen?.axis !== axis) continue
    const limit = getAxisLimit(axisSpec, view.value)
    if (limit && view.value[key]?.length > limit) {
      const removed = view.value[key].splice(limit)
      const previouslySelected = key === axis ? removed.filter(item => item !== field) : removed
      if (previouslySelected.length) {
        emitter.emit('removeAxis', { axisType: key, axis: previouslySelected, editType: 'remove' })
      }
      if (key !== axis) ElMessage.warning(t('chart.axis_limit_invalid'))
    }
  }
  if (!list.includes(field)) {
    ElMessage.warning(t('chart.axis_limit_invalid'))
    return
  }
  definition.onAxisChange?.(view.value, axis)
  field.formatterCfg = merge(
    field.formatterCfg,
    dvMainStore.canvasStyleData.component.formatterItem
  )
  emitter.emit('addAxis', {
    axisType: axis,
    axis: [field],
    editType: 'add',
    ...(definition.needsQuotaData ? { quotaData: cloneDeep(state.quotaData) } : {})
  })
}

const addXaxis = e => {
  addAxis(e, 'xAxis')
}

const addXaxisExt = e => {
  addAxis(e, 'xAxisExt')
}

const addExtStack = e => {
  addAxis(e, 'extStack')
}

const addYaxis = e => {
  addAxis(e, 'yAxis')
}

const addYaxisExt = e => {
  addAxis(e, 'yAxisExt')
}

const addExtBubble = e => {
  addAxis(e, 'extBubble')
}

const addDrill = e => {
  recordSnapshotInfo('calcData')
  const typeValid = dragCheckType(view.value.drillFields, 'd') !== false
  if (!typeValid) {
    return
  }
  const dup = dragMoveDuplicate(view.value.drillFields, e, '')
  if (dup) {
    return
  }
  dragRemoveAggField(view.value.drillFields, e)
}

const addFlowMapStartName = e => {
  addAxis(e, 'flowMapStartName')
}

const addFlowMapEndName = e => {
  addAxis(e, 'flowMapEndName')
}

const addExtColor = e => {
  addAxis(e, 'extColor')
}

const onAxisChange = (e, axis: AxisType) => {
  if (e.removed) {
    const { element } = e.removed
    emitter.emit('removeAxis', { axisType: axis, axis: [element], editType: 'remove' })
  }
}

const calcData = (view, resetDrill = false, updateQuery = '') => {
  const refreshTime = Number(view.refreshTime)
  if (!Number.isInteger(refreshTime) || refreshTime < 1 || refreshTime > 3600) {
    ElMessage.error(t('chart.only_input_number'))
    return
  }
  if (resetDrill) {
    useEmitt().emitter.emit('resetDrill-' + view.id, 0)
  } else {
    if (mobileInPc.value) {
      //移动端设计
      useEmitt().emitter.emit('onMobileStatusChange', {
        type: 'componentStyleChange',
        value: { type: 'calcData', component: JSON.parse(JSON.stringify(view)) }
      })
    } else {
      useEmitt().emitter.emit('calcData-' + view.id, view)
      snapshotStore.recordSnapshotCache('renderChart', view.id)
    }
  }
  snapshotStore.recordSnapshotCache('calcData', view.id)
  if (updateQuery === 'updateQuery') {
    queryList.value.forEach(ele => {
      useEmitt().emitter.emit(`updateQueryCriteria${ele.id}`)
    })
  }
}

const updateChartData = view => {
  if (axisErrorMessage.value) {
    ElMessage.warning(axisErrorMessage.value)
    return
  }
  curComponent.value['state'] = 'ready'
  useEmitt().emitter.emit('checkShowEmpty', { allFields: allFields.value, view: view })
  calcData(view, true, 'updateQuery')
}

const renderChart = view => {
  if (mobileInPc.value) {
    //移动端设计
    useEmitt().emitter.emit('onMobileStatusChange', {
      type: 'componentStyleChange',
      value: { type: 'renderChart', component: JSON.parse(JSON.stringify(view)) }
    })
  } else {
    useEmitt().emitter.emit('renderChart-' + view.id, view)
    snapshotStore.recordSnapshotCache('renderChart', view.id)
  }
}

const onAreaChange = val => {
  if (val.id === 'customRoot') {
    return
  }
  view.value.customAttr.map = { id: val.id, level: val.level }
  renderChart(view.value)
}

const onTypeChange = (render, type) => {
  if (view.value.type !== type) {
    chartViewManager.getChartView(view.value.render, view.value.type)?.onTypeLeave?.(view.value)
    if (view.value.type === 'metric-board') delete curComponent.value.metricBoardImages
  }
  const viewConf = getViewConfig(type)
  if (viewConf.isPlugin) {
    view.value.plugin = {
      isPlugin: true,
      staticMap: viewConf.staticMap
    }
    view.value.isPlugin = true
  } else {
    view.value.isPlugin = false
    delete view.value.plugin
  }
  view.value.render = render
  view.value.type = type
  emitter.emit('chart-type-change')
  emitter.emit('chart-type-change-' + view.value.id)
  // 处理配置项默认值，不同图表的同一配置项默认值不同
  const chartViewInstance = chartViewManager.getChartView(view.value.render, view.value.type)
  if (chartViewInstance) {
    view.value = chartViewInstance.setupDefaultOptions(
      view.value,
      'type-change'
    ) as unknown as ChartObj
    // 切换类型是显式编辑操作；移除不兼容字段并告知，普通加载只提示不修改
    let removedCount = 0
    for (const [key, spec] of Object.entries(chartViewInstance.axisConfig)) {
      const fields: Axis[] = view.value[key] || []
      const removed: Axis[] = []
      const ids = new Set()
      for (let i = 0; i < fields.length; ) {
        if (
          getAxisFieldError(fields[i], spec, view.value) ||
          (!spec.duplicate && ids.has(fields[i].id))
        ) {
          removed.push(...fields.splice(i, 1))
        } else {
          ids.add(fields[i].id)
          i++
        }
      }
      const limit = getAxisLimit(spec, view.value)
      if (limit && fields.length > limit) removed.push(...fields.splice(limit))
      removedCount += removed.length
      if (removed.length)
        emitter.emit('removeAxis', { axisType: key, axis: removed, editType: 'remove' })
    }
    if (!chartViewInstance.axis.includes('drill') && view.value.drillFields?.length) {
      removedCount += view.value.drillFields.length
      removeItems('drillFields')
    }
    if (removedCount) ElMessage.warning(t('chart.axis_switch_removed', { count: removedCount }))
    if (!['line', 'area', 'bar', 'bar-group'].includes(view.value.type)) {
      // 清除图表标注
      const pointElement = document.getElementById('point_' + view.value.id)
      if (pointElement) {
        pointElement.remove()
        pointElement.parentNode?.removeChild(pointElement)
      }
    }
  }
  curComponent.value.innerType = type
  calcData(view.value, true)
}

const onBasicStyleChange = (chartForm: ChartEditorForm<ChartBasicStyle>, prop: string) => {
  const { data, requestData, render } = chartForm
  const val = get(data, prop)
  set(view.value.customAttr.basicStyle, prop, val)
  if (requestData) {
    calcData(view.value)
  }
  if (render !== false) {
    renderChart(view.value)
  }
}

const onTableHeaderChange = val => {
  view.value.customAttr.tableHeader = val
  renderChart(view.value)
}
const onTableCellChange = val => {
  view.value.customAttr.tableCell = val
  renderChart(view.value)
}
const onTableTotalChange = val => {
  view.value.customAttr.tableTotal = val
  renderChart(view.value)
}

const onColorChange = val => {
  view.value.customAttr.color = val
  renderChart(view.value)
}

const onMiscChange = val => {
  view.value.customAttr.misc = val.data
  if (val.requestData) {
    calcData(view.value)
  } else {
    renderChart(view.value)
  }
}

const onLabelChange = (chartForm: ChartEditorForm<ChartLabelAttr>, prop: string) => {
  const { data, requestData, render } = chartForm
  let labelObj = data
  if (!data) {
    labelObj = chartForm as unknown as ChartLabelAttr
  }
  if (prop) {
    const val = get(labelObj, prop)
    set(view.value.customAttr.label, prop, val)
  } else {
    view.value.customAttr.label = labelObj
  }
  // for compatibility
  if (render !== false) {
    renderChart(view.value)
  }
}

const onCenterContentChange = (val: ChartCenterContentAttr, prop: string) => {
  if (prop) {
    set(view.value.customAttr.centerContent, prop, get(val, prop))
  } else {
    view.value.customAttr.centerContent = val
  }
  renderChart(view.value)
}

const onIndicatorChange = (val, prop) => {
  if (prop === 'color' || prop === 'suffixColor') {
    view.value.customAttr.basicStyle.alpha = undefined
    if (val.indicatorName !== undefined) {
      view.value.customAttr.indicatorName = val.indicatorName
    }
  }
  view.value.customAttr.indicator = val.indicatorValue
  renderChart(view.value)
}

const onIndicatorNameChange = (val, prop) => {
  if (prop === 'color') {
    view.value.customAttr.basicStyle.alpha = undefined
    if (val.indicatorValue !== undefined) {
      view.value.customAttr.indicator = val.indicatorValue
    }
  }
  view.value.customAttr.indicatorName = val.indicatorName
  renderChart(view.value)
}

const onTooltipChange = (chartForm: ChartEditorForm<ChartTooltipAttr>, prop: string) => {
  const { data, requestData, render } = chartForm
  let tooltipObj = data
  if (!data) {
    tooltipObj = chartForm as unknown as ChartTooltipAttr
  }
  if (prop) {
    const val = get(tooltipObj, prop)
    set(view.value.customAttr.tooltip, prop, val)
  } else {
    view.value.customAttr.tooltip = tooltipObj
  }
  if (requestData) {
    calcData(view.value)
    return
  }
  // for compatibility
  if (render !== false) {
    renderChart(view.value)
  }
}

const onChangeXAxisForm = val => {
  view.value.customStyle.xAxis = val
  renderChart(view.value)
}

const onChangeYAxisForm = val => {
  view.value.customStyle.yAxis = val
  renderChart(view.value)
}

const onChangeYAxisExtForm = val => {
  view.value.customStyle.yAxisExt = val
  renderChart(view.value)
}

const onChangeMiscStyleForm = val => {
  view.value.customStyle.misc = val
  renderChart(view.value)
}

const onTextChange = val => {
  if (view.value.type === 'rich-text') {
    val.richTextTitleEnabled = true
  }
  view.value.customStyle.text = val
  if (curComponent.value) {
    curComponent.value.name = view.value.title
    curComponent.value.title = view.value.title
  }
  if (mobileInPc.value) {
    //移动端设计
    useEmitt().emitter.emit('onMobileStatusChange', {
      type: 'componentStyleChange',
      value: { type: 'updateTitle', component: JSON.parse(JSON.stringify(view.value)) }
    })
  } else {
    useEmitt().emitter.emit('updateTitle-' + view.value.id)
    snapshotStore.recordSnapshotCache('renderChart', view.value.id)
  }
}

const onLegendChange = val => {
  view.value.customStyle.legend = val
  renderChart(view.value)
}

const onFunctionCfgChange = val => {
  view.value.senior.functionCfg = val
  renderChart(view.value)
}

const onBackgroundChange = val => {
  // 修复#13299
  if (curComponent.value.id === view.value?.id) {
    curComponent.value.commonBackground = val
    if (mobileInPc.value) {
      //移动端设计
      useEmitt().emitter.emit('onMobileStatusChange', {
        type: 'componentStyleChange',
        value: {
          type: 'commonBackground',
          component: JSON.parse(JSON.stringify(curComponent.value))
        }
      })
    }
  }
}

const onStyleAttrChange = val => {
  curComponent.value.style[val.property] = val.value
  if (mobileInPc.value) {
    //移动端设计
    useEmitt().emitter.emit('onMobileStatusChange', {
      type: 'componentStyleChange',
      value: { type: 'style', component: JSON.parse(JSON.stringify(curComponent.value)) }
    })
  }
}

const onAssistLineChange = val => {
  view.value.senior.assistLineCfg = val.data
  if (val.requestData) {
    calcData(view.value)
  } else {
    renderChart(view.value)
  }
}

const onThresholdChange = val => {
  view.value.senior.threshold = val
  let type = undefined
  view.value.senior.threshold?.tableThreshold?.some(item => {
    if (item.conditions.some(i => i.type === 'dynamic')) {
      type = 'calcData'
      return true
    }
    return false
  })
  if (type || view.value.type === 'rich-text') {
    calcData(view.value)
  } else {
    renderChart(view.value)
  }
}

const onMapMappingChange = (val, useGlobalAreaMapping = false) => {
  view.value.senior.areaMapping = val
  view.value.senior.useGlobalAreaMapping = useGlobalAreaMapping
  renderChart(view.value)
}

const onScrollCfgChange = val => {
  view.value.senior.scrollCfg = val
  renderChart(view.value)
}

const onBubbleAnimateChange = val => {
  view.value.senior.bubbleCfg = val
  renderChart(view.value)
}

const onTableColumnWidthChange = val => {
  if (editMode.value !== 'edit') {
    return
  }
  view.value.customAttr.basicStyle.tableFieldWidth = val
  snapshotStore.recordSnapshotCache('renderChart', view.value.id)
}

const onTablePageSizeChange = val => {
  if (editMode.value !== 'edit') {
    return
  }
  view.value.customAttr.basicStyle.tablePageSize = val
  snapshotStore.recordSnapshotCache('renderChart', view.value.id)
}

const onExtTooltipChange = val => {
  view.value.extTooltip = val
}
const onChangeQuadrantForm = val => {
  view.value.customAttr.quadrant = val
  renderChart(view.value)
}
const onChangeFlowMapLineForm = (val, prop) => {
  const value = get(val, prop)
  set(view.value.customAttr.misc.flowMapConfig.lineConfig, prop, value)
  renderChart(view.value)
}
const onChangeFlowMapPointForm = val => {
  view.value.customAttr.misc.flowMapConfig.pointConfig = val
  renderChart(view.value)
}

const showRename = val => {
  recordSnapshotInfo('render')
  state.itemForm = JSON.parse(JSON.stringify(val))
  if (!state.itemForm.chartShowName) {
    state.itemForm.chartShowName = state.itemForm.name
  }
  state.renameItem = true
}

const closeRename = () => {
  state.renameItem = false
}

const removeItems = (
  _type:
    | 'xAxis'
    | 'xAxisExt'
    | 'extStack'
    | 'yAxis'
    | 'yAxisExt'
    | 'extBubble'
    | 'customFilter'
    | 'drillFields'
    | 'flowMapStartName'
    | 'flowMapEndName'
    | 'extColor'
) => {
  recordSnapshotInfo('calcData')
  let axis = []
  switch (_type) {
    case 'xAxis':
      axis = view.value.xAxis?.splice(0)
      break
    case 'xAxisExt':
      axis = view.value.xAxisExt?.splice(0)
      break
    case 'extStack':
      axis = view.value.extStack?.splice(0)
      break
    case 'yAxis':
      axis = view.value.yAxis?.splice(0)
      break
    case 'yAxisExt':
      axis = view.value.yAxisExt?.splice(0)
      break
    case 'extBubble':
      axis = view.value.extBubble?.splice(0)
      break
    case 'customFilter':
      view.value.customFilter = {}
      return
      break
    case 'drillFields':
      axis = view.value.drillFields?.splice(0)
      break
    case 'flowMapStartName':
      axis = view.value.flowMapStartName?.splice(0)
      break
    case 'flowMapEndName':
      axis = view.value.flowMapEndName?.splice(0)
      break
    case 'extColor':
      axis = view.value.extColor?.splice(0)
      break
  }
  axis?.length && emitter.emit('removeAxis', { axisType: _type, axis, editType: 'remove' })
}

const saveRename = ref => {
  if (!ref) return
  ref.validate(valid => {
    if (valid) {
      const { renameType, index, chartShowName } = state.itemForm
      let axisType, axis
      switch (renameType) {
        case 'quota':
          axisType = 'yAxis'
          axis = view.value.yAxis[index]
          view.value.yAxis[index].chartShowName = chartShowName
          break
        case 'dimension':
          view.value.xAxis[index].chartShowName = chartShowName
          break
        case 'quotaExt':
          axisType = 'yAxisExt'
          axis = view.value.yAxisExt[index]
          view.value.yAxisExt[index].chartShowName = chartShowName
          break
        case 'dimensionExt':
          view.value.xAxisExt[index].chartShowName = chartShowName
          break
        case 'xAxisExtRight':
          view.value.extBubble[index].chartShowName = chartShowName
          break
        case 'dimensionStack':
          view.value.extStack[index].chartShowName = chartShowName
          break
        case 'extBubble':
          axisType = 'extBubble'
          axis = view.value.extBubble[index]
          view.value.extBubble[index].chartShowName = chartShowName
          break
        case 'extLabel':
          view.value.extLabel[index].chartShowName = chartShowName
          break
        case 'extTooltip':
          view.value.extTooltip[index].chartShowName = chartShowName
        case 'flowMapStartName':
          axisType = 'flowMapStartName'
          axis = view.value.flowMapStartName[index]
          view.value.flowMapStartName[index].chartShowName = chartShowName
          break
        case 'flowMapEndName':
          axisType = 'flowMapEndName'
          axis = view.value.flowMapEndName[index]
          view.value.flowMapEndName[index].chartShowName = chartShowName
          break
        case 'extColor':
          axisType = 'extColor'
          axis = view.value.extColor[index]
          view.value.extColor[index].chartShowName = chartShowName
          break
        case 'drillFields':
          axisType = 'drillFields'
          axis = view.value.drillFields[index]
          view.value.drillFields[index].chartShowName = chartShowName
        default:
          break
      }
      axisType && emitter.emit('updateAxis', { axisType, axis: [axis], editType: 'update' })
      if (
        renameType === 'drillFields' &&
        ['table-normal', 'table-info'].includes(view.value.type)
      ) {
        // 钻取列名来自本地配置，仅重绘支持该列头的 S2 表格
        renderChart(view.value)
      }
      closeRename()
    } else {
      return false
    }
  })
}

const showQuotaEditFilter = item => {
  recordSnapshotInfo('calcData')
  state.quotaItem = JSON.parse(JSON.stringify(item))
  if (!state.quotaItem.logic) {
    state.quotaItem.logic = 'and'
  }
  state.quotaFilterEdit = true
}
const closeQuotaFilter = () => {
  state.quotaFilterEdit = false
}
const saveQuotaFilter = () => {
  for (let i = 0; i < state.quotaItem.filter.length; i++) {
    const f = state.quotaItem.filter[i]
    if (!f.term.includes('null') && !f.term.includes('empty') && (!f.value || f.value === '')) {
      ElMessage.error(t('chart.filter_value_can_null'))
      return
    }
    if (!f.term.includes('null') && !f.term.includes('empty') && isNaN(f.value)) {
      ElMessage.error(t('chart.filter_value_can_not_str'))
      return
    }
  }
  if (state.quotaItem.filterType === 'quota') {
    view.value.yAxis[state.quotaItem.index].filter = state.quotaItem.filter
    view.value.yAxis[state.quotaItem.index].logic = state.quotaItem.logic
  } else if (state.quotaItem.filterType === 'quotaExt') {
    view.value.yAxisExt[state.quotaItem.index].filter = state.quotaItem.filter
    view.value.yAxisExt[state.quotaItem.index].logic = state.quotaItem.logic
  } else if (state.quotaItem.filterType === 'extColor') {
    view.value.extColor[state.quotaItem.index].filter = state.quotaItem.filter
    view.value.extColor[state.quotaItem.index].logic = state.quotaItem.logic
  }
  closeQuotaFilter()
}
const changeFilterData = customFilter => {
  view.value.customFilter = cloneDeep(customFilter)
}
const filterTree = ref()

const openTreeFilter = () => {
  filterTree.value.init(cloneDeep(view.value.customFilter))
}
const closeResultFilter = () => {
  state.resultFilterEdit = false
}
const saveResultFilter = () => {
  if (
    ((state.filterItem.deType === 0 || state.filterItem.deType === 5) &&
      state.filterItem.filterType !== 'enum') ||
    state.filterItem.deType === 1 ||
    state.filterItem.deType === 2 ||
    state.filterItem.deType === 3
  ) {
    for (let i = 0; i < state.filterItem.filter.length; i++) {
      const f = state.filterItem.filter[i]
      if (!f.term.includes('null') && !f.term.includes('empty') && (!f.value || f.value === '')) {
        ElMessage.error(t('chart.filter_value_can_null'))
        return
      }
      if (state.filterItem.deType === 2 || state.filterItem.deType === 3) {
        if (!f.term.includes('null') && !f.term.includes('empty') && isNaN(f.value)) {
          ElMessage.error(t('chart.filter_value_can_not_str'))
          return
        }
      }
    }
  }
  view.value.customFilter[state.filterItem.index].filter = state.filterItem.filter
  view.value.customFilter[state.filterItem.index].logic = state.filterItem.logic
  view.value.customFilter[state.filterItem.index].filterType = state.filterItem.filterType
  view.value.customFilter[state.filterItem.index].enumCheckField = state.filterItem.enumCheckField
  closeResultFilter()
}

const collapseChange = type => {
  canvasCollapse.value[type] = !canvasCollapse.value[type]
}
const openHandler = ref(null)
const initOpenHandler = newWindow => {
  if (openHandler?.value) {
    openHandler.value.initOpenHandler(newWindow)
  }
}
const addDsWindow = () => {
  if (!dvInfo.value.id) {
    ElMessage.warning(t('visualization.save_page_tips'))
    return
  }
  const path =
    embeddedStore.getToken && appStore.getIsIframe ? 'dataset-embedded-form' : '/dataset-form'
  let routeData = router.resolve(path)
  const openType = wsCache.get('open-backend') === '1' ? '_self' : '_blank'
  const newWindow = window.open(routeData.href, openType)
  initOpenHandler(newWindow)
}
const editDs = () => {
  const path =
    embeddedStore.getToken && appStore.getIsIframe ? 'dataset-embedded-form' : '/dataset-form'
  const openType = wsCache.get('open-backend') === '1' ? '_self' : '_blank'
  // 此处校验提前 防止router返回时找到错误的路径
  if (openType === '_self' && !dvInfo.value.id) {
    ElMessage.warning(t('visualization.save_page_tips'))
    return
  }
  const routeLocation = {
    path: path,
    query: {
      id: view.value.tableId
    }
  }
  const routeData = router.resolve(routeLocation)
  // 检查是否保存
  if (openType === '_self') {
    if (!dvInfo.value.id) {
      ElMessage.warning(t('visualization.save_page_tips'))
      return
    }
    canvasSave(() => {
      // 公共保存链已清理本地草稿，当前窗口用路由保留返回仪表板的历史记录
      router.push(routeLocation)
    })
  } else {
    const newWindow = window.open(routeData.href, openType)
    initOpenHandler(newWindow)
  }
}

const showQuotaEditCompare = item => {
  recordSnapshotInfo('calcData')
  state.quotaItemCompare = JSON.parse(JSON.stringify(item))
  state.showEditQuotaCompare = true
}

const closeQuotaEditCompare = () => {
  state.showEditQuotaCompare = false
}

const saveQuotaEditCompare = () => {
  // 更新指标
  if (state.quotaItemCompare.calcType === 'quota') {
    view.value.yAxis[state.quotaItemCompare.index].compareCalc = state.quotaItemCompare.compareCalc
  } else if (state.quotaItemCompare.calcType === 'quotaExt') {
    view.value.yAxisExt[state.quotaItemCompare.index].compareCalc =
      state.quotaItemCompare.compareCalc
  } else if (state.quotaItemCompare.calcType === 'extColor') {
    view.value.extColor[state.quotaItemCompare.index].compareCalc =
      state.quotaItemCompare.compareCalc
  } else if (state.quotaItemCompare.calcType === 'extLabel') {
    view.value.extLabel[state.quotaItemCompare.index].compareCalc =
      state.quotaItemCompare.compareCalc
  } else if (state.quotaItemCompare.calcType === 'extTooltip') {
    view.value.extTooltip[state.quotaItemCompare.index].compareCalc =
      state.quotaItemCompare.compareCalc
  }
  closeQuotaEditCompare()
}
const onToggleHide = item => {
  recordSnapshotInfo('render')
  switch (item.axisType) {
    case 'dimension':
      view.value.xAxis[item.index].hide = item.hide
      break
    case 'quota':
      view.value.yAxis[item.index].hide = item.hide
      break
    default:
      break
  }
  renderChart(view.value)
}
const editSortPriority = () => {
  state.showSortPriority = true
}
const closeSortPriority = () => {
  state.showSortPriority = false
}
const saveSortPriority = () => {
  view.value.sortPriority = state.sortPriority as ChartViewField[]
  recordSnapshotInfo('render')
  closeSortPriority()
}
const onPriorityChange = val => {
  state.sortPriority = val
}
const valueFormatter = item => {
  const draft = JSON.parse(JSON.stringify(item))
  if (view.value.type === 'metric-board') {
    draft.formatterCfg = { ...defaultFormatter, ...draft.formatterCfg }
  } else recordSnapshotInfo('render')
  state.valueFormatterItem = draft
  state.showValueFormatter = true
}
const closeValueFormatter = () => {
  state.showValueFormatter = false
}
const saveValueFormatter = () => {
  const ele = state.valueFormatterItem.formatterCfg.decimalCount?.toString()
  if (
    ele === undefined ||
    ele.includes('.') ||
    parseInt(ele).toString() === 'NaN' ||
    parseInt(ele) < 0 ||
    parseInt(ele) > 10
  ) {
    ElMessage.error(t('chart.formatter_decimal_count_error'))
    return
  }
  // 更新指标
  if (state.valueFormatterItem.formatterType === 'quota') {
    const field = view.value.yAxis[state.valueFormatterItem.index]
    field.formatterCfg = state.valueFormatterItem.formatterCfg
    if (view.value.type === 'metric-board') {
      const { prefix, note } = state.valueFormatterItem.metricBoard
      field.metricBoard.prefix = prefix
      field.metricBoard.note = note?.trim()
      renderChart(view.value)
    }
  } else if (state.valueFormatterItem.formatterType === 'quotaExt') {
    view.value.yAxisExt[state.valueFormatterItem.index].formatterCfg =
      state.valueFormatterItem.formatterCfg
  } else if (state.valueFormatterItem.formatterType === 'dimension') {
    view.value.xAxis[state.valueFormatterItem.index].formatterCfg =
      state.valueFormatterItem.formatterCfg
  }
  closeValueFormatter()
}

const elRowStyle = computed(() => {
  return {
    height: embeddedStore.getToken ? 'calc(100% - 45px)' : 'calc(100vh - 110px)'
  }
})

const addCalcField = groupType => {
  editCalcField.value = true
  isCalcFieldAdd.value = true
  nextTick(() => {
    calcEdit.value.initEdit(
      { groupType, id: guid() },
      state.dimension,
      state.quota.filter(ele => ele.id !== '-1')
    )
  })
}
const editField = item => {
  editCalcField.value = true
  isCalcFieldAdd.value = false
  nextTick(() => {
    calcEdit.value.initEdit(
      item,
      state.dimension,
      state.quota.filter(ele => ele.id !== '-1')
    )
  })
}
const closeEditCalc = () => {
  editCalcField.value = false
}
const confirmEditCalc = () => {
  calcEdit.value.setFieldForm()
  const obj = cloneDeep(calcEdit.value.fieldForm)
  setFieldDefaultValue(obj)
  saveField(obj).then(() => {
    getFields(view.value.tableId, view.value.id, view.value.type)
    closeEditCalc()
  })
}

const getIconName = (deType, extField, dimension = false) => {
  if (extField === 2) {
    const iconFieldCalculated = dimension ? iconFieldCalculatedMap : iconFieldCalculatedQMap
    return iconFieldCalculated[deType]
  }
  return iconFieldMap[fieldType[deType]]
}

const chartFieldEdit = param => {
  state.currEditField = JSON.parse(JSON.stringify(param.item))
  switch (param.type) {
    case 'copy':
      setFieldDefaultValue(state.currEditField)
      state.currEditField.id = null
      state.currEditField.originName =
        param.item.extField === 2 ? param.item.originName : '[' + param.item.id + ']'
      state.currEditField.name = getFieldName(state.dimension.concat(state.quota), param.item.name)

      saveField(state.currEditField).then(() => {
        getFields(view.value.tableId, view.value.id, view.value.type)
      })
      break
    case 'edit':
      editField(param.item)
      break
    case 'delete':
      deleteField(param.item?.id).then(() => {
        getFields(view.value.tableId, view.value.id, view.value.type)
      })
      break
  }
}
const handleChartFieldEdit = (item, type) => {
  return {
    type: type,
    item: item
  }
}
const setFieldDefaultValue = field => {
  field.extField = 2
  field.chartId = view.value.id
  field.datasetGroupId = view.value.tableId
  field.dataeaseName = null
  field.lastSyncTime = null
  field.columnIndex = state.dimension.length + state.quota.length
  field.deExtractType = field.deType
}

const el = ref<HTMLElement | null>(null)
const elDrag = ref<HTMLElement | null>(null)
const { y, isDragging } = useDraggable(el, {
  initialValue: { x: 0, y: 400 },
  draggingElement: elDrag
})
const previewHeight = ref(0)
const calcEle = debounce(() => {
  nextTick(() => {
    // 切换到移动端设计后，延迟回调对应的 PC 字段区可能已经卸载
    if (!elDrag.value) return
    previewHeight.value = elDrag.value.offsetHeight
    y.value = previewHeight.value / 2 + 200
  })
}, 500)

const setCacheId = debounce(() => {
  nextTick(() => {
    // 富文本不使用cacheId
    if (
      !cacheId ||
      !!view.value.tableId ||
      templateStatusShow.value ||
      ['rich-text', 'picture-group'].includes(view.value.type)
    )
      return
    view.value.tableId = cacheId as unknown as number
  })
}, 500)
watch(
  () => curComponent.value,
  val => {
    if (!val || !!previewHeight.value || mobileInPc.value) return
    calcEle()
  },
  { immediate: true }
)

watch(
  () => curComponent.value,
  val => {
    if (!val) return
    setCacheId()
  },
  { immediate: true }
)

const fieldDHeight = computed(() => {
  const h = y.value - 200
  if (h < 53) {
    return 53
  }
  return h > previewHeight.value - 50 ? previewHeight.value - 50 : h
})

const dragVerticalTop = computed(() => {
  const h = y.value - 200
  if (h < 50) {
    return 50
  }
  return h > previewHeight.value - 53 ? previewHeight.value - 53 : h
})

const onRefreshChange = (val: string | number) => {
  const refreshTime = Number(val)
  // 先将刷新时间修正为 1–3600 的整数，再记录快照，避免保存无效配置。
  if (!Number.isFinite(refreshTime)) {
    view.value.refreshTime = 1
  } else {
    view.value.refreshTime = Math.min(3600, Math.max(1, Math.trunc(refreshTime)))
  }
  recordSnapshotInfo('render')
}

const isCtrl = ref(false)

const isDraggingItem = ref(false)

const activeDimension = ref<Axis[]>([])
const activeQuota = ref<Axis[]>([])

const setActive = (ele, type = 'dimension') => {
  if (isCtrl.value) {
    isCtrl.value = false
  }
  const activeChild = type === 'dimension' ? activeDimension : activeQuota
  const deactivateChild = type === 'quota' ? activeDimension : activeQuota
  deactivateChild.value = []
  activeChild.value = activeChild.value.some(item => item.id === ele.id) ? [] : [ele]
  mergeFormatter(activeChild.value)
}

const setActiveCtrl = (ele, type = 'dimension') => {
  isCtrl.value = true
  const activeChild = type === 'dimension' ? activeDimension : activeQuota
  const deactivateChild = type === 'quota' ? activeDimension : activeQuota
  deactivateChild.value = []
  const index = activeChild.value.findIndex(item => item.id === ele.id)
  if (index !== -1) {
    activeChild.value.splice(index, 1)
    return
  }
  activeChild.value.push(ele)
  mergeFormatter(activeChild.value)
}

const setActiveShift = (ele, type = 'dimension') => {
  const activeChild = type === 'dimension' ? activeDimension : activeQuota
  const deactivateChild = type === 'quota' ? activeDimension : activeQuota
  const dataArr = type === 'dimension' ? dimensionData : quotaData
  deactivateChild.value = []
  const dimensionDataId = dataArr.value.map(ele => ele.id)
  const dimensionDataActiveChild = activeChild.value.filter(ele => dimensionDataId.includes(ele.id))
  if (!dimensionDataActiveChild.length) {
    const index = activeChild.value.findIndex(item => item.id === ele.id)
    if (index !== -1) {
      activeChild.value.splice(index, 1)
      return
    }
    activeChild.value.push(ele)
  } else {
    const startItx = dataArr.value.findIndex(
      item => item.id === dimensionDataActiveChild[dimensionDataActiveChild.length - 1].id
    )
    const endItx = dataArr.value.findIndex(item => item.id === ele.id)
    if (startItx === endItx) return
    if (startItx > endItx) {
      activeChild.value = [...activeChild.value, ...dataArr.value.slice(endItx, startItx)]
    }
    if (startItx < endItx) {
      activeChild.value = [...activeChild.value, ...dataArr.value.slice(startItx + 1, endItx + 1)]
    }
  }
  mergeFormatter(activeChild.value)
}

const mergeFormatter = (
  activeChildItems: any,
  value = dvMainStore.canvasStyleData.component.formatterItem
) => {
  activeChildItems.forEach(item => {
    item['formatterCfg'] = merge(item['formatterCfg'], value)
  })
}

const isDrag = ref(false)

const dragStartD = (e: DragEvent) => {
  isDrag.value = true
  setTimeout(() => {
    isDraggingItem.value = true
  }, 0)
}

const singleDragStartD = (e: DragEvent, ele, type) => {
  const activeChild = type === 'dimension' ? activeDimension : activeQuota
  const deactivateChild = type === 'quota' ? activeDimension : activeQuota
  deactivateChild.value = []
  if (!activeChild.value.length) {
    activeChild.value = [unref(ele)]
  }
  mergeFormatter(activeChild.value)
  startToMove(e, unref(activeDimension.value))
}

const dragStart = (e: DragEvent) => {
  isDrag.value = true
  setTimeout(() => {
    isDraggingItem.value = true
  }, 0)
}

const singleDragStart = (e: DragEvent, ele, type) => {
  const activeChild = type === 'dimension' ? activeDimension : activeQuota
  const deactivateChild = type === 'quota' ? activeDimension : activeQuota
  deactivateChild.value = []
  if (!activeChild.value.length) {
    activeChild.value = [ele]
  }
  mergeFormatter(activeChild.value)
  e.dataTransfer.setData(
    'quota',
    JSON.stringify(
      activeQuota.value
        .filter(ele => ele.id)
        .map(ele => ({ ...cloneDeep(unref(ele)), datasetId: view.value.tableId }))
    )
  )
}

const dragEnd = () => {
  isDrag.value = false
  isDraggingItem.value = false
}

const singleDragEnd = () => {
  activeDimension.value = []
  activeQuota.value = []
  dragEnd()
}

const dragEnter = (ev: MouseEvent) => {
  ev.preventDefault()
}

const dragOver = (ev: MouseEvent) => {
  ev.preventDefault()
}

const drop = (ev: MouseEvent, type = 'xAxis') => {
  ev.preventDefault()
  const arr = activeDimension.value.length ? activeDimension.value : activeQuota.value
  view.value[type] ??= []
  const targetId = ev.srcElement.offsetParent?.querySelector('.node-id_private')?.dataset?.id
  let insertIndex = view.value[type].findIndex(ele => ele.id === targetId)
  for (let i = 0; i < arr.length; i++) {
    const obj = cloneDeep(arr[i])
    state.moveId = obj.id as unknown as number
    let newDraggableIndex = view.value[type].length
    if (insertIndex !== -1) {
      // 多选拖入同一目标后方时持续推进插入游标，避免后插入项顶到前面
      newDraggableIndex = Math.min(insertIndex + 1, view.value[type].length)
      view.value[type].splice(newDraggableIndex, 0, obj)
    } else {
      view.value[type].push(obj)
    }

    const e = { newDraggableIndex }

    if ('drillFields' === type) {
      addDrill(e)
    } else {
      addAxis(e, type as AxisType)
    }
    // Vue reactive 数组读取到的是代理对象，需要还原后才能定位刚插入项
    const currentIndex = view.value[type]?.findIndex(ele => toRaw(ele) === obj)
    if (currentIndex !== -1) {
      insertIndex = currentIndex
    }
  }
}

const fieldLoading = ref(false)

const copyChartFieldItem = id => {
  fieldLoading.value = true
  copyChartField(id, view.value.id)
    .then(() => {
      getFields(view.value.tableId, view.value.id, view.value.type)
    })
    .catch(() => {
      fieldLoading.value = false
    })
}

const deleteChartFieldItem = id => {
  fieldLoading.value = true
  deleteChartField(id)
    .then(() => {
      getFields(view.value.tableId, view.value.id, view.value.type)
    })
    .catch(() => {
      fieldLoading.value = false
    })
}

let directionTop = 0
const scrollToTop = debounce(() => {
  chartStyleRef.value.setScrollTop(directionTop)
  directionTop = 0
}, 10)

const chartStyleRef = ref()
const chartStyleScroll = (val: any) => {
  if (chartStyleRef.value) {
    if (directionTop === 0) {
      directionTop = val.scrollTop
    }
    if (val.scrollTop - directionTop > 0) {
      // 向下滚
      directionTop = val.scrollTop - 1
      scrollToTop()
    } else if (val.scrollTop === 0) {
      // 向上滚
      directionTop = 1
      scrollToTop()
    }
  }
}
</script>

<template>
  <div class="chart-edit" :class="'editor-' + themes" @keydown.stop @keyup.stop>
    <!--移动端设计使用 注意与pc设计同步-->
    <template v-if="mobileInPc">
      <el-container direction="vertical">
        <el-scrollbar class="drag_main_area">
          <VQueryChartStyle
            v-if="view.type === 'VQuery' && curComponent"
            :element="curComponent"
            :common-background-pop="curComponent?.commonBackground"
            :chart="view"
            :themes="themes"
          />
          <template v-else-if="view.plugin?.isPlugin">
            <plugin-component
              :jsname="view.plugin.staticMap['editor-style']"
              :view="view"
              :dimension="state.dimension"
              :quota="state.quota"
              :themes="themes"
              :emitter="emitter"
            />
          </template>
          <template v-else>
            <metric-style
              v-if="view.type === 'metric-board'"
              :key="view.id"
              mobile
              :chart="view"
              :element="curComponent"
              :dates="state.dimension"
              :themes="themes"
              @render="renderChart(view)"
              @query="calcData({ ...view, metricTrendOnly: true })"
            />
            <chart-style
              v-if="chartStyleShow"
              :properties="chartViewInstance.properties"
              :property-inner-all="chartViewInstance.propertyInner"
              :selector-spec="chartViewInstance.selectorSpec"
              :common-background-pop="curComponent?.commonBackground"
              :common-border-pop="curComponent?.style"
              :event-info="curComponent?.events"
              :chart="view"
              :themes="themes"
              :dimension-data="state.dimension"
              :quota-data="state.quota"
              :quota-fields-ready="quotaFieldsReady"
              :all-fields="allFields"
              @onColorChange="onColorChange"
              @onMiscChange="onMiscChange"
              @onLabelChange="onLabelChange"
              @onCenterContentChange="onCenterContentChange"
              @onTooltipChange="onTooltipChange"
              @onChangeXAxisForm="onChangeXAxisForm"
              @onChangeYAxisForm="onChangeYAxisForm"
              @onChangeYAxisExtForm="onChangeYAxisExtForm"
              @onTextChange="onTextChange"
              @onIndicatorChange="onIndicatorChange"
              @onIndicatorNameChange="onIndicatorNameChange"
              @onLegendChange="onLegendChange"
              @onBackgroundChange="onBackgroundChange"
              @onStyleAttrChange="onStyleAttrChange"
              @onBasicStyleChange="onBasicStyleChange"
              @onTableHeaderChange="onTableHeaderChange"
              @onTableCellChange="onTableCellChange"
              @onTableTotalChange="onTableTotalChange"
              @onChangeMiscStyleForm="onChangeMiscStyleForm"
              @onExtTooltipChange="onExtTooltipChange"
              @onChangeQuadrantForm="onChangeQuadrantForm"
              @onChangeFlowMapLineForm="onChangeFlowMapLineForm"
              @onChangeFlowMapPointForm="onChangeFlowMapPointForm"
            />
          </template>
        </el-scrollbar>
      </el-container>
    </template>

    <!--pc端设计使用-->
    <template v-if="!mobileInPc">
      <el-row v-loading="loading" class="de-chart-editor">
        <div
          class="content-area"
          :class="{
            'content-area-close': canvasCollapse.chartAreaCollapse,
            'content-area-left-open': !canvasCollapse.chartAreaCollapse
          }"
        >
          <el-icon
            :title="view.title"
            class="custom-icon"
            size="16"
            @click="collapseChange('chartAreaCollapse')"
          >
            <Fold v-if="canvasCollapse.chartAreaCollapse" class="collapse-icon" />
            <Expand v-else class="collapse-icon" />
          </el-icon>
          <div v-if="canvasCollapse.chartAreaCollapse" class="collapse-title">
            <span style="font-size: 14px">{{ view.title }}</span>
          </div>
          <div v-if="!canvasCollapse.chartAreaCollapse" style="width: 240px" class="view-panel-row">
            <el-row class="editor-title">
              <div style="display: flex; align-items: center; width: calc(100% - 24px)">
                <div
                  id="component-name"
                  class="name-area"
                  style="max-width: 180px; text-overflow: ellipsis; white-space: nowrap"
                  :style="{ width: componentNameEdit ? '300px' : 'auto' }"
                  :class="{ 'component-name-dark': themes === 'dark' }"
                  @dblclick="editComponentName"
                >
                  {{ view.title }}
                </div>
                <el-popover show-arrow :offset="8" placement="bottom" width="200" trigger="click">
                  <template #reference>
                    <el-icon style="margin-left: 4px; cursor: pointer"
                      ><Icon><dvInfoSvg class="svg-icon" /></Icon
                    ></el-icon>
                  </template>
                  <div style="margin-bottom: 4px; font-size: 14px; color: #646a73">
                    {{ t('visualization.view_id') }}
                  </div>
                  <div style="font-size: 14px; color: #1f2329">
                    {{ view.id }}
                  </div>
                </el-popover>
              </div>
            </el-row>

            <el-row :style="elRowStyle">
              <el-scrollbar v-if="view.type === 'VQuery' && curComponent">
                <div class="query-style-tab">
                  <div style="padding-top: 1px">
                    <VQueryChartStyle
                      :element="curComponent"
                      :common-background-pop="curComponent?.commonBackground"
                      :chart="view"
                      :themes="themes"
                    />
                  </div>
                </div>
              </el-scrollbar>
              <el-tabs
                v-else
                v-model="tabActive"
                class="tab-header"
                :class="{ dark: themes === 'dark' }"
              >
                <el-tab-pane name="data" :label="t('chart.chart_data')" class="padding-tab">
                  <el-container direction="vertical">
                    <el-scrollbar class="has-footer drag_main_area attr-style theme-border-class">
                      <el-row
                        v-if="!['rich-text', 'Picture', 'picture-group'].includes(view.type)"
                        class="drag-data padding-lr"
                      >
                        <span class="data-area-label">{{ t('chart.switch_chart') }}</span>
                        <ChartTypeSelect
                          @onTypeChange="onTypeChange"
                          :type="view.type"
                          :themes="themes"
                          :state="state"
                        ></ChartTypeSelect>
                      </el-row>
                      <template v-if="view.plugin?.isPlugin">
                        <plugin-component
                          :jsname="view.plugin.staticMap['editor-data']"
                          :view="view"
                          :dimension="state.dimension"
                          :quota="state.quota"
                          :themes="themes"
                          :emitter="emitter"
                          @onDimensionItemChange="dimensionItemChange"
                          @onDimensionItemRemove="dimensionItemRemove"
                          @onNameEdit="showRename"
                          @onCustomSort="onCustomSort"
                          @valueFormatter="valueFormatter"
                        />
                      </template>
                      <template v-else>
                        <!--area-->
                        <el-row v-if="showAxis('area')" class="padding-lr drag-data">
                          <span class="data-area-label">
                            {{ t('chart.area') }}
                            <i class="required"></i>
                          </span>
                          <div class="area-tree-select">
                            <el-tree-select
                              ref="areaSelect"
                              v-model="state.areaId"
                              :effect="themes"
                              :data="state.worldTree"
                              :props="treeProps"
                              :filterNodeMethod="filterNode"
                              :current-node-key="state.areaId"
                              :teleported="false"
                              :default-expanded-keys="expandKeys"
                              empty-text="请选择区域"
                              node-key="id"
                              check-strictly
                              filterable
                              @node-click="onAreaChange"
                            />
                          </div>
                        </el-row>
                        <!--xAxis-->
                        <el-row
                          v-if="view.type !== 'multi-scatter' && showAxis('xAxis')"
                          class="padding-lr drag-data"
                        >
                          <div class="form-draggable-title">
                            <span>
                              {{ chartViewInstance.axisConfig.xAxis.name }}
                              <i
                                v-if="!chartViewInstance.axisConfig.xAxis?.allowEmpty"
                                class="required"
                              ></i>
                            </span>
                            <el-tooltip
                              :effect="toolTip"
                              placement="top"
                              :content="t('common.delete')"
                            >
                              <el-icon
                                class="remove-icon"
                                :class="{ 'remove-icon--dark': themes === 'dark' }"
                                size="14px"
                                @click="removeItems('xAxis')"
                              >
                                <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                                  ><icon_deleteTrash_outlined class="svg-icon inner-class"
                                /></Icon>
                              </el-icon>
                            </el-tooltip>
                          </div>
                          <div
                            class="qw"
                            @drop="$event => drop($event)"
                            @dragenter="dragEnter"
                            @dragover="$event => dragOver($event)"
                          >
                            <draggable
                              :list="view.xAxis"
                              :move="onMove"
                              item-key="id"
                              group="drag"
                              animation="300"
                              class="drag-block-style"
                              :class="{ dark: themes === 'dark' }"
                              @add="addXaxis"
                            >
                              <template #item="{ element, index }">
                                <dimension-item
                                  :dimension-data="state.dimension"
                                  :quota-data="state.quota"
                                  :chart="view"
                                  :item="element"
                                  :index="index"
                                  :themes="props.themes"
                                  type="dimension"
                                  @onDimensionItemChange="dimensionItemChange"
                                  @onDimensionItemRemove="dimensionItemRemove"
                                  @onNameEdit="showRename"
                                  @onCustomSort="onCustomSort"
                                  @valueFormatter="valueFormatter"
                                  @onToggleHide="onToggleHide"
                                  @editSortPriority="editSortPriority"
                                />
                              </template>
                            </draggable>
                            <drag-placeholder :themes="themes" :drag-list="view.xAxis" />
                          </div>
                        </el-row>

                        <!--xAxisExt-->
                        <el-row v-if="showAxis('xAxisExt')" class="padding-lr drag-data">
                          <div class="form-draggable-title">
                            <span>
                              {{ chartViewInstance.axisConfig.xAxisExt.name }}
                              <i
                                v-if="!chartViewInstance.axisConfig.xAxisExt?.allowEmpty"
                                class="required"
                              ></i>
                            </span>
                            <el-tooltip
                              :effect="toolTip"
                              placement="top"
                              :content="t('common.delete')"
                            >
                              <el-icon
                                class="remove-icon"
                                :class="{ 'remove-icon--dark': themes === 'dark' }"
                                size="14px"
                                @click="removeItems('xAxisExt')"
                              >
                                <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                                  ><icon_deleteTrash_outlined class="svg-icon inner-class"
                                /></Icon>
                              </el-icon>
                            </el-tooltip>
                          </div>
                          <div
                            @drop="$event => drop($event, 'xAxisExt')"
                            @dragenter="dragEnter"
                            @dragover="$event => dragOver($event)"
                          >
                            <draggable
                              :list="view.xAxisExt"
                              :move="onMove"
                              item-key="id"
                              group="drag"
                              animation="300"
                              class="drag-block-style"
                              :class="{ dark: themes === 'dark' }"
                              @add="addXaxisExt"
                            >
                              <template #item="{ element, index }">
                                <dimension-item
                                  :dimension-data="state.dimension"
                                  :quota-data="state.quota"
                                  :chart="view"
                                  :item="element"
                                  :index="index"
                                  :themes="props.themes"
                                  type="dimensionExt"
                                  @onDimensionItemChange="dimensionItemChange"
                                  @onDimensionItemRemove="dimensionItemRemove"
                                  @onNameEdit="showRename"
                                  @onCustomSort="onExtCustomSort"
                                  @editSortPriority="editSortPriority"
                                />
                              </template>
                            </draggable>
                            <drag-placeholder :drag-list="view.xAxisExt" />
                          </div>
                        </el-row>

                        <!--flowMapStartName-->
                        <el-row v-if="showAxis('flowMapStartName')" class="padding-lr drag-data">
                          <div class="form-draggable-title">
                            <span>
                              {{ chartViewInstance.axisConfig.flowMapStartName.name }}
                              <i
                                v-if="!chartViewInstance.axisConfig.flowMapStartName?.allowEmpty"
                                class="required"
                              ></i>
                            </span>
                            <el-tooltip
                              :effect="toolTip"
                              placement="top"
                              :content="t('common.delete')"
                            >
                              <el-icon
                                class="remove-icon"
                                :class="{ 'remove-icon--dark': themes === 'dark' }"
                                size="14px"
                                @click="removeItems('flowMapStartName')"
                              >
                                <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                                  ><icon_deleteTrash_outlined class="svg-icon inner-class"
                                /></Icon>
                              </el-icon>
                            </el-tooltip>
                          </div>
                          <div
                            class="qw"
                            @drop="$event => drop($event, 'flowMapStartName')"
                            @dragenter="dragEnter"
                            @dragover="$event => dragOver($event)"
                          >
                            <draggable
                              :list="view.flowMapStartName"
                              :move="onMove"
                              item-key="id"
                              group="drag"
                              animation="300"
                              class="drag-block-style"
                              :class="{ dark: themes === 'dark' }"
                              @add="addFlowMapStartName"
                            >
                              <template #item="{ element, index }">
                                <dimension-item
                                  :dimension-data="state.dimension"
                                  :quota-data="state.quota"
                                  :chart="view"
                                  :item="element"
                                  :index="index"
                                  :themes="props.themes"
                                  type="flowMapStartName"
                                  @onDimensionItemChange="dimensionItemChange"
                                  @onDimensionItemRemove="dimensionItemRemove"
                                  @onNameEdit="showRename"
                                  @onCustomSort="onCustomFlowMapStartNameSort"
                                  @valueFormatter="valueFormatter"
                                  @editSortPriority="editSortPriority"
                                />
                              </template>
                            </draggable>
                            <drag-placeholder :themes="themes" :drag-list="view.flowMapStartName" />
                          </div>
                        </el-row>

                        <!--flowMapEndName-->
                        <el-row v-if="showAxis('flowMapEndName')" class="padding-lr drag-data">
                          <div class="form-draggable-title">
                            <span>
                              {{ chartViewInstance.axisConfig.flowMapEndName.name }}
                              <i
                                v-if="!chartViewInstance.axisConfig.flowMapEndName?.allowEmpty"
                                class="required"
                              ></i>
                            </span>
                            <el-tooltip
                              :effect="toolTip"
                              placement="top"
                              :content="t('common.delete')"
                            >
                              <el-icon
                                class="remove-icon"
                                :class="{ 'remove-icon--dark': themes === 'dark' }"
                                size="14px"
                                @click="removeItems('flowMapEndName')"
                              >
                                <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                                  ><icon_deleteTrash_outlined class="svg-icon inner-class"
                                /></Icon>
                              </el-icon>
                            </el-tooltip>
                          </div>
                          <div
                            class="qw"
                            @drop="$event => drop($event, 'flowMapEndName')"
                            @dragenter="dragEnter"
                            @dragover="$event => dragOver($event)"
                          >
                            <draggable
                              :list="view.flowMapEndName"
                              :move="onMove"
                              item-key="id"
                              group="drag"
                              animation="300"
                              class="drag-block-style"
                              :class="{ dark: themes === 'dark' }"
                              @add="addFlowMapEndName"
                            >
                              <template #item="{ element, index }">
                                <dimension-item
                                  :dimension-data="state.dimension"
                                  :quota-data="state.quota"
                                  :chart="view"
                                  :item="element"
                                  :index="index"
                                  :themes="props.themes"
                                  type="flowMapEndName"
                                  @onDimensionItemChange="dimensionItemChange"
                                  @onDimensionItemRemove="dimensionItemRemove"
                                  @onNameEdit="showRename"
                                  @onCustomSort="onCustomFlowMapEndNameSort"
                                  @valueFormatter="valueFormatter"
                                  @editSortPriority="editSortPriority"
                                />
                              </template>
                            </draggable>
                            <drag-placeholder :themes="themes" :drag-list="view.flowMapEndName" />
                          </div>
                        </el-row>

                        <!--extStack-->
                        <el-row v-if="showAxis('extStack')" class="padding-lr drag-data">
                          <div class="form-draggable-title">
                            <span>
                              {{ chartViewInstance.axisConfig.extStack.name }}
                              <i
                                v-if="!chartViewInstance.axisConfig.extStack?.allowEmpty"
                                class="required"
                              ></i>
                            </span>
                            <el-tooltip
                              :effect="toolTip"
                              placement="top"
                              :content="t('common.delete')"
                            >
                              <el-icon
                                class="remove-icon"
                                :class="{ 'remove-icon--dark': themes === 'dark' }"
                                size="14px"
                                @click="removeItems('extStack')"
                              >
                                <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                                  ><icon_deleteTrash_outlined class="svg-icon inner-class"
                                /></Icon>
                              </el-icon>
                            </el-tooltip>
                          </div>
                          <div
                            @drop="$event => drop($event, 'extStack')"
                            @dragenter="dragEnter"
                            @dragover="$event => dragOver($event)"
                          >
                            <draggable
                              :list="view.extStack"
                              :move="onMove"
                              item-key="id"
                              group="drag"
                              animation="300"
                              class="drag-block-style"
                              :class="{ dark: themes === 'dark' }"
                              @add="addExtStack"
                            >
                              <template #item="{ element, index }">
                                <dimension-item
                                  :dimension-data="state.dimension"
                                  :quota-data="state.quota"
                                  :chart="view"
                                  :item="element"
                                  :index="index"
                                  :themes="props.themes"
                                  type="dimensionStack"
                                  @onDimensionItemChange="dimensionItemChange"
                                  @onDimensionItemRemove="dimensionItemRemove"
                                  @onNameEdit="showRename"
                                  @onCustomSort="onStackCustomSort"
                                  @editSortPriority="editSortPriority"
                                />
                              </template>
                            </draggable>
                            <drag-placeholder :drag-list="view.extStack" />
                          </div>
                        </el-row>

                        <el-row
                          v-if="view.type !== 'quadrant' && showAxis('extColor')"
                          class="padding-lr drag-data"
                        >
                          <div class="form-draggable-title">
                            <span>
                              {{ chartViewInstance.axisConfig.extColor.name }}
                              <i
                                v-if="!chartViewInstance.axisConfig.extColor?.allowEmpty"
                                class="required"
                              ></i>
                            </span>
                            <el-tooltip
                              :effect="toolTip"
                              placement="top"
                              :content="t('common.delete')"
                            >
                              <el-icon
                                class="remove-icon"
                                :class="{ 'remove-icon--dark': themes === 'dark' }"
                                size="14px"
                                @click="removeItems('extColor')"
                              >
                                <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                                  ><icon_deleteTrash_outlined class="svg-icon inner-class"
                                /></Icon>
                              </el-icon>
                            </el-tooltip>
                          </div>
                          <div
                            class="qw"
                            @drop="$event => drop($event, 'extColor')"
                            @dragenter="dragEnter"
                            @dragover="$event => dragOver($event)"
                          >
                            <draggable
                              :list="view.extColor"
                              :move="onMove"
                              item-key="id"
                              group="drag"
                              animation="300"
                              class="drag-block-style"
                              :class="{ dark: themes === 'dark' }"
                              @add="addExtColor"
                              @change="e => onAxisChange(e, 'extColor')"
                            >
                              <template #item="{ element, index }">
                                <dimension-item
                                  :dimension-data="state.dimension"
                                  :quota-data="state.quota"
                                  :chart="view"
                                  :item="element"
                                  :index="index"
                                  :themes="props.themes"
                                  type="extColor"
                                  @onDimensionItemChange="dimensionItemChange"
                                  @onDimensionItemRemove="dimensionItemRemove"
                                  @onNameEdit="showRename"
                                  @onCustomSort="onCustomExtColorSort"
                                  @valueFormatter="valueFormatter"
                                  @editSortPriority="editSortPriority"
                                />
                              </template>
                            </draggable>
                            <drag-placeholder :themes="themes" :drag-list="view.extColor" />
                          </div>
                        </el-row>

                        <!--xAxis multi-scatter-->
                        <el-row
                          v-if="view.type === 'multi-scatter' && showAxis('xAxis')"
                          class="padding-lr drag-data"
                        >
                          <div class="form-draggable-title">
                            <span>
                              {{ chartViewInstance.axisConfig.xAxis.name }}
                              <i
                                v-if="!chartViewInstance.axisConfig.xAxis?.allowEmpty"
                                class="required"
                              ></i>
                            </span>
                            <el-tooltip
                              :effect="toolTip"
                              placement="top"
                              :content="t('common.delete')"
                            >
                              <el-icon
                                class="remove-icon"
                                :class="{ 'remove-icon--dark': themes === 'dark' }"
                                size="14px"
                                @click="removeItems('xAxis')"
                              >
                                <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                                  ><icon_deleteTrash_outlined class="svg-icon inner-class"
                                /></Icon>
                              </el-icon>
                            </el-tooltip>
                          </div>
                          <div
                            class="qw"
                            @drop="$event => drop($event)"
                            @dragenter="dragEnter"
                            @dragover="$event => dragOver($event)"
                          >
                            <draggable
                              :list="view.xAxis"
                              :move="onMove"
                              item-key="id"
                              group="drag"
                              animation="300"
                              class="drag-block-style"
                              :class="{ dark: themes === 'dark' }"
                              @add="addXaxis"
                              @change="e => onAxisChange(e, 'xAxis')"
                            >
                              <template #item="{ element, index }">
                                <dimension-item
                                  v-if="element.groupType === 'd'"
                                  :dimension-data="state.dimension"
                                  :quota-data="state.quota"
                                  :chart="view"
                                  :item="element"
                                  :index="index"
                                  :themes="props.themes"
                                  type="dimension"
                                  @onDimensionItemChange="dimensionItemChange"
                                  @onDimensionItemRemove="dimensionItemRemove"
                                  @onNameEdit="showRename"
                                  @onCustomSort="onCustomSort"
                                  @valueFormatter="valueFormatter"
                                  @onToggleHide="onToggleHide"
                                  @editSortPriority="editSortPriority"
                                />
                                <quota-item
                                  v-else-if="element.groupType === 'q'"
                                  :dimension-data="state.dimension"
                                  :quota-data="state.quota"
                                  :chart="view"
                                  :item="element"
                                  :index="index"
                                  type="dimension"
                                  :themes="props.themes"
                                  @onQuotaItemChange="item => quotaItemChange(item, 'xAxis')"
                                  @onQuotaItemRemove="quotaItemRemove"
                                  @onNameEdit="showRename"
                                  @valueFormatter="valueFormatter"
                                  @onToggleHide="onToggleHide"
                                  @editSortPriority="editSortPriority"
                                />
                              </template>
                            </draggable>
                            <drag-placeholder :themes="themes" :drag-list="view.xAxis" />
                          </div>
                        </el-row>

                        <template v-if="view.type !== 'bar-range'">
                          <!--yAxis-->
                          <metric-data
                            class="padding-lr drag-data"
                            v-if="view.type === 'metric-board'"
                            :key="view.id"
                            :chart="view"
                            :element="curComponent"
                            :themes="themes"
                            :spec="chartViewInstance.axisConfig.yAxis"
                            :dates="state.dimension"
                            :dragging="activeDimension.length ? activeDimension : activeQuota"
                            @change="recordSnapshotInfo('calcData')"
                            @query="calcData(view)"
                            @render="renderChart(view)"
                          >
                            <template #default="{ field, index, compare, remove }">
                              <quota-item
                                :dimension-data="state.dimension"
                                :quota-data="state.quota"
                                :chart="view"
                                :item="field"
                                :index="index"
                                type="quota"
                                :themes="props.themes"
                                @onQuotaItemChange="item => quotaItemChange(item, 'yAxis')"
                                @onQuotaItemRemove="item => remove([item])"
                                @onNameEdit="showRename"
                                @editItemFilter="showQuotaEditFilter"
                                @editItemCompare="compare"
                                @valueFormatter="valueFormatter"
                                @editSortPriority="editSortPriority"
                              />
                            </template>
                          </metric-data>
                          <el-row v-else-if="showAxis('yAxis')" class="padding-lr drag-data">
                            <div class="form-draggable-title">
                              <span class="data-area-label">
                                <span style="margin-right: 4px">
                                  {{ chartViewInstance.axisConfig.yAxis.name }}
                                  <i
                                    v-if="!chartViewInstance.axisConfig.yAxis?.allowEmpty"
                                    class="required"
                                  ></i>
                                </span>
                                <el-tooltip
                                  v-if="chartViewInstance.axisConfig.yAxis.tooltip"
                                  class="item"
                                  :effect="toolTip"
                                  placement="top"
                                >
                                  <template #content>
                                    <span> {{ chartViewInstance.axisConfig.yAxis.tooltip }}</span>
                                  </template>
                                  <el-icon
                                    class="hint-icon"
                                    :class="{ 'hint-icon--dark': themes === 'dark' }"
                                  >
                                    <Icon name="icon_info_outlined"
                                      ><icon_info_outlined class="svg-icon"
                                    /></Icon>
                                  </el-icon>
                                </el-tooltip>
                              </span>
                              <el-tooltip
                                :effect="toolTip"
                                placement="top"
                                :content="t('common.delete')"
                              >
                                <el-icon
                                  class="remove-icon"
                                  :class="{ 'remove-icon--dark': themes === 'dark' }"
                                  size="14px"
                                  @click="removeItems('yAxis')"
                                >
                                  <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                                    ><icon_deleteTrash_outlined class="svg-icon inner-class"
                                  /></Icon>
                                </el-icon>
                              </el-tooltip>
                            </div>
                            <div
                              @drop="$event => drop($event, 'yAxis')"
                              @dragenter="dragEnter"
                              @dragover="$event => dragOver($event)"
                            >
                              <draggable
                                :list="view.yAxis"
                                :move="onMove"
                                item-key="id"
                                group="drag"
                                animation="300"
                                class="drag-block-style"
                                :class="{ dark: themes === 'dark' }"
                                @add="addYaxis"
                                @change="e => onAxisChange(e, 'yAxis')"
                              >
                                <template #item="{ element, index }">
                                  <quota-item
                                    :dimension-data="state.dimension"
                                    :quota-data="state.quota"
                                    :chart="view"
                                    :item="element"
                                    :index="index"
                                    type="quota"
                                    :themes="props.themes"
                                    @onQuotaItemChange="item => quotaItemChange(item, 'yAxis')"
                                    @onQuotaItemRemove="quotaItemRemove"
                                    @onNameEdit="showRename"
                                    @editItemFilter="showQuotaEditFilter"
                                    @editItemCompare="showQuotaEditCompare"
                                    @valueFormatter="valueFormatter"
                                    @onToggleHide="onToggleHide"
                                    @editSortPriority="editSortPriority"
                                  />
                                </template>
                              </draggable>
                              <drag-placeholder
                                :margin-top="view.type === 'stock-line' ? '9px' : '0'"
                                :drag-list="view.yAxis"
                              />
                            </div>
                          </el-row>
                          <!-- xAxisExtRight -->
                          <el-row v-if="showAxis('xAxisExtRight')" class="padding-lr drag-data">
                            <div class="form-draggable-title">
                              <span>
                                {{ chartViewInstance.axisConfig.extBubble.name }}
                                <i
                                  v-if="!chartViewInstance.axisConfig.extBubble?.allowEmpty"
                                  class="required"
                                ></i>
                              </span>
                              <el-tooltip
                                :effect="toolTip"
                                placement="top"
                                :content="t('common.delete')"
                              >
                                <el-icon
                                  class="remove-icon"
                                  :class="{ 'remove-icon--dark': themes === 'dark' }"
                                  size="14px"
                                  @click="removeItems('extBubble')"
                                >
                                  <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                                    ><icon_deleteTrash_outlined class="svg-icon inner-class"
                                  /></Icon>
                                </el-icon>
                              </el-tooltip>
                            </div>
                            <div
                              @drop="$event => drop($event, 'extBubble')"
                              @dragenter="dragEnter"
                              @dragover="$event => dragOver($event)"
                            >
                              <draggable
                                :list="view.extBubble"
                                :move="onMove"
                                item-key="id"
                                group="drag"
                                animation="300"
                                class="drag-block-style"
                                :class="{ dark: themes === 'dark' }"
                                @add="addExtBubble"
                                @change="e => onAxisChange(e, 'extBubble')"
                              >
                                <template #item="{ element, index }">
                                  <dimension-item
                                    :dimension-data="state.dimension"
                                    :quota-data="state.quota"
                                    :chart="view"
                                    :item="element"
                                    :index="index"
                                    :themes="props.themes"
                                    type="xAxisExtRight"
                                    @onDimensionItemChange="dimensionItemChange"
                                    @onDimensionItemRemove="dimensionItemRemove"
                                    @onNameEdit="showRename"
                                    @onCustomSort="onExtCustomRightSort"
                                    @editSortPriority="editSortPriority"
                                  />
                                </template>
                              </draggable>
                              <drag-placeholder :drag-list="view.extBubble" />
                            </div>
                          </el-row>
                          <!--yAxisExt-->
                          <el-row v-if="showAxis('yAxisExt')" class="padding-lr drag-data">
                            <div class="form-draggable-title">
                              <span>
                                {{ chartViewInstance.axisConfig.yAxisExt.name }}
                                <i
                                  v-if="!chartViewInstance.axisConfig.yAxisExt?.allowEmpty"
                                  class="required"
                                ></i>
                              </span>
                              <el-tooltip
                                :effect="toolTip"
                                placement="top"
                                :content="t('common.delete')"
                              >
                                <el-icon
                                  class="remove-icon"
                                  :class="{ 'remove-icon--dark': themes === 'dark' }"
                                  size="14px"
                                  @click="removeItems('yAxisExt')"
                                >
                                  <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                                    ><icon_deleteTrash_outlined class="svg-icon inner-class"
                                  /></Icon>
                                </el-icon>
                              </el-tooltip>
                            </div>
                            <div
                              @drop="$event => drop($event, 'yAxisExt')"
                              @dragenter="dragEnter"
                              @dragover="$event => dragOver($event)"
                            >
                              <draggable
                                :list="view.yAxisExt"
                                :move="onMove"
                                item-key="id"
                                group="drag"
                                animation="300"
                                class="drag-block-style"
                                :class="{ dark: themes === 'dark' }"
                                @add="addYaxisExt"
                                @change="e => onAxisChange(e, 'yAxisExt')"
                              >
                                <template #item="{ element, index }">
                                  <quota-item
                                    :dimension-data="state.dimension"
                                    :quota-data="state.quota"
                                    :chart="view"
                                    :item="element"
                                    :index="index"
                                    type="quotaExt"
                                    :themes="props.themes"
                                    @onQuotaItemChange="item => quotaItemChange(item, 'yAxisExt')"
                                    @onQuotaItemRemove="quotaItemRemove"
                                    @onNameEdit="showRename"
                                    @editItemFilter="showQuotaEditFilter"
                                    @editItemCompare="showQuotaEditCompare"
                                    @valueFormatter="valueFormatter"
                                    @editSortPriority="editSortPriority"
                                  />
                                </template>
                              </draggable>
                              <drag-placeholder :drag-list="view.yAxisExt" />
                            </div>
                          </el-row>
                        </template>
                        <template v-else-if="view.type === 'bar-range'">
                          <!--yAxis-->
                          <el-row v-if="showAxis('yAxis')" class="padding-lr drag-data">
                            <div class="form-draggable-title">
                              <span>
                                {{ chartViewInstance.axisConfig.yAxis.name }}
                                <i
                                  v-if="!chartViewInstance.axisConfig.yAxis?.allowEmpty"
                                  class="required"
                                ></i>
                              </span>
                              <el-tooltip
                                :effect="toolTip"
                                placement="top"
                                :content="t('common.delete')"
                              >
                                <el-icon
                                  class="remove-icon"
                                  :class="{ 'remove-icon--dark': themes === 'dark' }"
                                  size="14px"
                                  @click="removeItems('yAxis')"
                                >
                                  <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                                    ><icon_deleteTrash_outlined class="svg-icon inner-class"
                                  /></Icon>
                                </el-icon>
                              </el-tooltip>
                            </div>
                            <div
                              @drop="$event => drop($event, 'yAxis')"
                              @dragenter="dragEnter"
                              @dragover="$event => dragOver($event)"
                            >
                              <draggable
                                :list="view.yAxis"
                                :move="onMove"
                                item-key="id"
                                group="drag"
                                animation="300"
                                class="drag-block-style"
                                :class="{ dark: themes === 'dark' }"
                                @add="addYaxis"
                                @change="e => onAxisChange(e, 'yAxis')"
                              >
                                <template #item="{ element, index }">
                                  <dimension-item
                                    v-if="element.groupType === 'd'"
                                    :dimension-data="state.dimension"
                                    :quota-data="state.quota"
                                    :chart="view"
                                    :item="element"
                                    :index="index"
                                    :themes="props.themes"
                                    type="quota"
                                    @onDimensionItemChange="dimensionItemChange"
                                    @onDimensionItemRemove="dimensionItemRemove"
                                    @onNameEdit="showRename"
                                    @onCustomSort="onExtCustomSort"
                                    @editSortPriority="editSortPriority"
                                  />
                                  <quota-item
                                    v-else-if="element.groupType === 'q'"
                                    :dimension-data="state.dimension"
                                    :quota-data="state.quota"
                                    :chart="view"
                                    :item="element"
                                    :index="index"
                                    type="quota"
                                    :themes="props.themes"
                                    @onQuotaItemChange="item => quotaItemChange(item, 'yAxis')"
                                    @onQuotaItemRemove="quotaItemRemove"
                                    @onNameEdit="showRename"
                                    @editItemFilter="showQuotaEditFilter"
                                    @editItemCompare="showQuotaEditCompare"
                                    @valueFormatter="valueFormatter"
                                    @editSortPriority="editSortPriority"
                                  />
                                </template>
                              </draggable>
                              <drag-placeholder :drag-list="view.yAxis" />
                            </div>
                          </el-row>
                          <!--yAxisExt-->
                          <el-row v-if="showAxis('yAxisExt')" class="padding-lr drag-data">
                            <div class="form-draggable-title">
                              <span>
                                {{ chartViewInstance.axisConfig.yAxisExt.name }}
                                <i
                                  v-if="!chartViewInstance.axisConfig.yAxisExt?.allowEmpty"
                                  class="required"
                                ></i>
                              </span>
                              <el-tooltip
                                :effect="toolTip"
                                placement="top"
                                :content="t('common.delete')"
                              >
                                <el-icon
                                  class="remove-icon"
                                  :class="{ 'remove-icon--dark': themes === 'dark' }"
                                  size="14px"
                                  @click="removeItems('yAxisExt')"
                                >
                                  <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                                    ><icon_deleteTrash_outlined class="svg-icon inner-class"
                                  /></Icon>
                                </el-icon>
                              </el-tooltip>
                            </div>
                            <div
                              @drop="$event => drop($event, 'yAxisExt')"
                              @dragenter="dragEnter"
                              @dragover="$event => dragOver($event)"
                            >
                              <draggable
                                :list="view.yAxisExt"
                                :move="onMove"
                                item-key="id"
                                group="drag"
                                animation="300"
                                class="drag-block-style"
                                :class="{ dark: themes === 'dark' }"
                                @add="addYaxisExt"
                                @change="e => onAxisChange(e, 'yAxisExt')"
                              >
                                <template #item="{ element, index }">
                                  <dimension-item
                                    v-if="element.groupType === 'd'"
                                    :dimension-data="state.dimension"
                                    :quota-data="state.quota"
                                    :chart="view"
                                    :item="element"
                                    :index="index"
                                    :themes="props.themes"
                                    type="quotaExt"
                                    @onDimensionItemChange="dimensionItemChange"
                                    @onDimensionItemRemove="dimensionItemRemove"
                                    @onNameEdit="showRename"
                                    @onCustomSort="onExtCustomSort"
                                    @editSortPriority="editSortPriority"
                                  />
                                  <quota-item
                                    v-else-if="element.groupType === 'q'"
                                    :dimension-data="state.dimension"
                                    :quota-data="state.quota"
                                    :chart="view"
                                    :item="element"
                                    :index="index"
                                    type="quotaExt"
                                    :themes="props.themes"
                                    @onQuotaItemChange="item => quotaItemChange(item, 'yAxisExt')"
                                    @onQuotaItemRemove="quotaItemRemove"
                                    @onNameEdit="showRename"
                                    @editItemFilter="showQuotaEditFilter"
                                    @editItemCompare="showQuotaEditCompare"
                                    @valueFormatter="valueFormatter"
                                    @editSortPriority="editSortPriority"
                                  />
                                </template>
                              </draggable>
                              <drag-placeholder :drag-list="view.yAxisExt" />
                            </div>
                          </el-row>
                        </template>
                        <!-- extBubble -->
                        <el-row v-if="showAxis('extBubble')" class="padding-lr drag-data">
                          <div class="form-draggable-title">
                            <span class="data-area-label">
                              <span style="margin-right: 4px">
                                {{ chartViewInstance.axisConfig.extBubble.name }}
                                <i
                                  v-if="!chartViewInstance.axisConfig.extBubble?.allowEmpty"
                                  class="required"
                                ></i>
                              </span>
                              <el-tooltip
                                v-if="chartViewInstance.axisConfig.extBubble.tooltip"
                                class="item"
                                :effect="toolTip"
                                placement="top"
                              >
                                <template #content>
                                  <span> {{ chartViewInstance.axisConfig.extBubble.tooltip }}</span>
                                </template>
                                <el-icon
                                  class="hint-icon"
                                  :class="{ 'hint-icon--dark': themes === 'dark' }"
                                >
                                  <Icon name="icon_info_outlined"
                                    ><icon_info_outlined class="svg-icon"
                                  /></Icon>
                                </el-icon>
                              </el-tooltip>
                            </span>
                            <el-tooltip
                              :effect="toolTip"
                              placement="top"
                              :content="t('common.delete')"
                            >
                              <el-icon
                                class="remove-icon"
                                :class="{ 'remove-icon--dark': themes === 'dark' }"
                                size="14px"
                                @click="removeItems('extBubble')"
                              >
                                <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                                  ><icon_deleteTrash_outlined class="svg-icon inner-class"
                                /></Icon>
                              </el-icon>
                            </el-tooltip>
                          </div>
                          <div
                            @drop="$event => drop($event, 'extBubble')"
                            @dragenter="dragEnter"
                            @dragover="$event => dragOver($event)"
                          >
                            <draggable
                              :list="view.extBubble"
                              :move="onMove"
                              item-key="id"
                              group="drag"
                              animation="300"
                              class="drag-block-style"
                              :class="{ dark: themes === 'dark' }"
                              @add="addExtBubble"
                              @change="e => onAxisChange(e, 'extBubble')"
                            >
                              <template #item="{ element, index }">
                                <quota-item
                                  :dimension-data="state.dimension"
                                  :quota-data="state.quota"
                                  :chart="view"
                                  :item="element"
                                  :index="index"
                                  type="extBubble"
                                  :themes="props.themes"
                                  @onQuotaItemChange="item => quotaItemChange(item, 'extBubble')"
                                  @onQuotaItemRemove="quotaItemRemove"
                                  @onNameEdit="showRename"
                                  @editItemFilter="showQuotaEditFilter"
                                  @editItemCompare="showQuotaEditCompare"
                                  @valueFormatter="valueFormatter"
                                  @editSortPriority="editSortPriority"
                                />
                              </template>
                            </draggable>
                            <drag-placeholder :drag-list="view.extBubble" />
                          </div>
                        </el-row>

                        <!-- 明暗指标 -->
                        <el-row
                          v-if="view.type === 'quadrant' && showAxis('extColor')"
                          class="padding-lr drag-data"
                        >
                          <div class="form-draggable-title">
                            <span>
                              {{ chartViewInstance.axisConfig.extColor.name }}
                              <i
                                v-if="!chartViewInstance.axisConfig.extColor?.allowEmpty"
                                class="required"
                              ></i>
                            </span>
                            <el-tooltip
                              :effect="toolTip"
                              placement="top"
                              :content="t('common.delete')"
                            >
                              <el-icon
                                class="remove-icon"
                                :class="{ 'remove-icon--dark': themes === 'dark' }"
                                size="14px"
                                @click="removeItems('extColor')"
                              >
                                <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                                  ><icon_deleteTrash_outlined class="svg-icon inner-class"
                                /></Icon>
                              </el-icon>
                            </el-tooltip>
                          </div>
                          <div
                            class="qw"
                            @drop="$event => drop($event, 'extColor')"
                            @dragenter="dragEnter"
                            @dragover="$event => dragOver($event)"
                          >
                            <draggable
                              :list="view.extColor"
                              :move="onMove"
                              item-key="id"
                              group="drag"
                              animation="300"
                              class="drag-block-style"
                              :class="{ dark: themes === 'dark' }"
                              @add="addExtColor"
                              @change="e => onAxisChange(e, 'extColor')"
                            >
                              <template #item="{ element, index }">
                                <quota-item
                                  :dimension-data="state.dimension"
                                  :quota-data="state.quota"
                                  :chart="view"
                                  :item="element"
                                  :index="index"
                                  :themes="props.themes"
                                  type="extColor"
                                  @onQuotaItemChange="item => quotaItemChange(item, 'extColor')"
                                  @onQuotaItemRemove="quotaItemRemove"
                                  @onNameEdit="showRename"
                                  @editItemFilter="showQuotaEditFilter"
                                  @editItemCompare="showQuotaEditCompare"
                                  @editSortPriority="editSortPriority"
                                />
                              </template>
                            </draggable>
                            <drag-placeholder :themes="themes" :drag-list="view.extColor" />
                          </div>
                        </el-row>

                        <!--drill-->
                        <el-row v-if="showAxis('drill')" class="padding-lr drag-data">
                          <div class="form-draggable-title">
                            <span class="data-area-label">
                              <span style="margin-right: 4px">
                                {{ t('chart.drill') }} / {{ t('chart.dimension') }}
                              </span>
                              <el-tooltip class="item" :effect="toolTip" placement="top">
                                <template #content>
                                  <span> {{ t('chart.drill_dimension_tip') }}</span>
                                </template>
                                <el-icon
                                  class="hint-icon"
                                  :class="{ 'hint-icon--dark': themes === 'dark' }"
                                >
                                  <Icon name="icon_info_outlined"
                                    ><icon_info_outlined class="svg-icon"
                                  /></Icon>
                                </el-icon>
                              </el-tooltip>
                            </span>
                            <el-tooltip
                              :effect="toolTip"
                              placement="top"
                              :content="t('common.delete')"
                            >
                              <el-icon
                                class="remove-icon"
                                :class="{ 'remove-icon--dark': themes === 'dark' }"
                                size="14px"
                                @click="removeItems('drillFields')"
                              >
                                <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                                  ><icon_deleteTrash_outlined class="svg-icon inner-class"
                                /></Icon>
                              </el-icon>
                            </el-tooltip>
                          </div>
                          <div
                            @drop="$event => drop($event, 'drillFields')"
                            @dragenter="dragEnter"
                            @dragover="$event => dragOver($event)"
                          >
                            <draggable
                              :list="view.drillFields"
                              item-key="id"
                              group="drag"
                              animation="300"
                              :move="onMove"
                              class="drag-block-style"
                              :class="{ dark: themes === 'dark' }"
                              @add="addDrill"
                            >
                              <template #item="{ element, index }">
                                <drill-item
                                  :key="element.id"
                                  :index="index"
                                  :chart="view"
                                  :item="element"
                                  :dimension-data="state.dimension"
                                  :quota-data="state.quota"
                                  :themes="props.themes"
                                  @onDimensionItemChange="drillItemChange"
                                  @onDimensionItemRemove="drillItemRemove"
                                  @onNameEdit="showRename"
                                  @onCustomSort="onDrillCustomSort"
                                  @editSortPriority="editSortPriority"
                                />
                              </template>
                            </draggable>
                            <drag-placeholder :drag-list="view.drillFields" />
                          </div>
                        </el-row>

                        <!--filter-->
                        <el-row class="padding-lr drag-data no-top-border no-top-padding">
                          <div class="form-draggable-title">
                            <span>
                              {{ t('chart.result_filter') }}
                            </span>
                            <el-tooltip
                              :effect="toolTip"
                              placement="top"
                              :content="t('common.delete')"
                            >
                              <el-icon
                                class="remove-icon"
                                :class="{ 'remove-icon--dark': themes === 'dark' }"
                                size="14px"
                                @click="removeItems('customFilter')"
                              >
                                <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                                  ><icon_deleteTrash_outlined class="svg-icon inner-class"
                                /></Icon>
                              </el-icon>
                            </el-tooltip>
                          </div>

                          <div
                            class="tree-btn"
                            v-if="isFilterActive || themes === 'dark'"
                            :class="{ 'tree-btn--dark': themes === 'dark', active: isFilterActive }"
                            @click="openTreeFilter"
                          >
                            <el-icon style="margin-right: 2px; font-size: 12px">
                              <Icon class="svg-background" name="icon-filter"
                                ><iconFilter class="svg-icon svg-background"
                              /></Icon>
                            </el-icon>

                            <span>{{ $t('chart.filter') }}</span>
                          </div>
                          <el-button
                            v-else
                            class="tree-btn_secondary"
                            secondary
                            @click="openTreeFilter"
                          >
                            <template #icon>
                              <Icon><iconFilter class="svg-icon svg-background" /></Icon>
                            </template>
                            <span>{{ $t('chart.filter') }}</span>
                          </el-button>
                        </el-row>

                        <el-row v-if="showAggregate" class="refresh-area">
                          <el-form-item
                            class="form-item no-margin-bottom"
                            :class="'form-item-' + themes"
                          >
                            <el-checkbox
                              v-model="view.aggregate"
                              :effect="themes"
                              size="small"
                              @change="aggregateChange"
                            >
                              {{ t('chart.aggregate_time') }}
                            </el-checkbox>
                          </el-form-item>
                        </el-row>
                      </template>
                    </el-scrollbar>
                    <el-footer :class="{ 'refresh-active-footer': view.refreshViewEnable }">
                      <el-row class="refresh-area">
                        <el-form-item
                          class="form-item no-margin-bottom"
                          :class="'form-item-' + themes"
                        >
                          <el-checkbox
                            v-model="view.refreshViewEnable"
                            :effect="themes"
                            size="small"
                            @change="recordSnapshotInfo('render')"
                          >
                            {{ t('visualization.refresh_frequency') }}
                          </el-checkbox>
                        </el-form-item>
                        <el-row v-if="view.refreshViewEnable">
                          <el-form-item
                            class="form-item no-margin-bottom select-append"
                            :class="'form-item-' + themes"
                          >
                            <el-input
                              v-model.number="view.refreshTime"
                              :effect="themes"
                              :class="[themes === 'dark' && 'dv-dark']"
                              size="small"
                              inputmode="numeric"
                              :min="1"
                              :max="3600"
                              :disabled="!view.refreshViewEnable"
                              @change="onRefreshChange"
                            >
                              <template #append>
                                <el-select
                                  v-model="view.refreshUnit"
                                  :effect="themes"
                                  size="small"
                                  placeholder="Select"
                                  style="width: 80px"
                                  @change="recordSnapshotInfo('render')"
                                >
                                  <el-option
                                    :effect="themes"
                                    :label="t('visualization.minute')"
                                    :value="'minute'"
                                  />
                                  <el-option
                                    :effect="themes"
                                    :label="t('visualization.second')"
                                    :value="'second'"
                                  />
                                </el-select>
                              </template>
                            </el-input>
                          </el-form-item>
                        </el-row>
                      </el-row>
                      <el-row class="result-style" :class="'result-style-' + themes">
                        <div class="result-style-input">
                          <span v-if="view.type !== 'richTextView'">
                            {{ t('chart.result_count') }}
                            <el-tooltip
                              v-if="metricResultDisabled"
                              :effect="toolTip"
                              :content="t('chart.mb.resultDimensionHint')"
                              placement="top"
                            >
                              <el-icon
                                class="hint-icon"
                                :class="{ 'hint-icon--dark': themes === 'dark' }"
                                tabindex="0"
                                :aria-label="t('chart.mb.resultDimensionHint')"
                              >
                                <Icon name="icon_info_outlined"
                                  ><icon_info_outlined class="svg-icon"
                                /></Icon>
                              </el-icon>
                            </el-tooltip>
                          </span>
                          <span style="padding-left: 8px" v-if="view.type !== 'richTextView'">
                            <el-radio-group
                              v-model="view.resultMode"
                              :disabled="metricResultDisabled"
                              :effect="themes"
                              class="radio-span"
                              size="small"
                              @change="recordSnapshotInfo('render')"
                            >
                              <el-radio class="margin20-radio" label="all" :effect="themes">
                                <span
                                  :class="{
                                    'result-count-label': !metricResultDisabled,
                                    dark: themes === 'dark'
                                  }"
                                >
                                  {{ t('chart.result_mode_all') }}
                                </span>
                              </el-radio>
                              <el-radio label="custom" :effect="themes">
                                <el-input-number
                                  :key="
                                    view.type === 'metric-board' &&
                                    (metricResultDisabled || view.resultMode === 'all')
                                  "
                                  v-model="view.resultCount"
                                  :min="1"
                                  :max="1000000"
                                  :controls="false"
                                  :effect="themes"
                                  :step-strictly="true"
                                  :value-on-clear="1000"
                                  :disabled="metricResultDisabled || view.resultMode === 'all'"
                                  class="result-count"
                                  size="small"
                                  @change="recordSnapshotInfo('calcData')"
                                />
                              </el-radio>
                            </el-radio-group>
                          </span>
                        </div>

                        <el-alert
                          v-if="axisErrorMessage"
                          :title="axisErrorMessage"
                          type="warning"
                          :closable="false"
                          show-icon
                        />
                        <el-button
                          :disabled="disableUpdate"
                          type="primary"
                          class="result-style-button"
                          @click="updateChartData(view)"
                        >
                          <span style="font-size: 12px">
                            {{ t('chart.update_chart_data') }}
                          </span>
                        </el-button>
                      </el-row>
                    </el-footer>
                  </el-container>
                </el-tab-pane>

                <el-tab-pane
                  name="style"
                  :label="t('chart.chart_style')"
                  class="padding-tab"
                  style="width: 100%"
                >
                  <el-container direction="vertical">
                    <el-scrollbar
                      ref="chartStyleRef"
                      @scroll="chartStyleScroll"
                      class="drag_main_area"
                    >
                      <template v-if="view.plugin?.isPlugin">
                        <plugin-component
                          :jsname="view.plugin.staticMap['editor-style']"
                          :view="view"
                          :dimension="state.dimension"
                          :quota="state.quota"
                          :themes="themes"
                          :emitter="emitter"
                        />
                      </template>
                      <template v-else>
                        <chart-style
                          v-if="chartStyleShow"
                          :properties="chartViewInstance.properties"
                          :property-inner-all="chartViewInstance.propertyInner"
                          :selector-spec="chartViewInstance.selectorSpec"
                          :common-background-pop="curComponent?.commonBackground"
                          :common-border-pop="curComponent?.style"
                          :event-info="curComponent?.events"
                          :chart="view"
                          :themes="themes"
                          :dimension-data="state.dimension"
                          :quota-data="state.quota"
                          :quota-fields-ready="quotaFieldsReady"
                          :all-fields="allFields"
                          @onColorChange="onColorChange"
                          @onMiscChange="onMiscChange"
                          @onLabelChange="onLabelChange"
                          @onCenterContentChange="onCenterContentChange"
                          @onTooltipChange="onTooltipChange"
                          @onChangeXAxisForm="onChangeXAxisForm"
                          @onChangeYAxisForm="onChangeYAxisForm"
                          @onChangeYAxisExtForm="onChangeYAxisExtForm"
                          @onTextChange="onTextChange"
                          @onIndicatorChange="onIndicatorChange"
                          @onIndicatorNameChange="onIndicatorNameChange"
                          @onLegendChange="onLegendChange"
                          @onBackgroundChange="onBackgroundChange"
                          @onStyleAttrChange="onStyleAttrChange"
                          @onBasicStyleChange="onBasicStyleChange"
                          @onTableHeaderChange="onTableHeaderChange"
                          @onTableCellChange="onTableCellChange"
                          @onTableTotalChange="onTableTotalChange"
                          @onChangeMiscStyleForm="onChangeMiscStyleForm"
                          @onExtTooltipChange="onExtTooltipChange"
                          @onChangeQuadrantForm="onChangeQuadrantForm"
                          @onChangeFlowMapLineForm="onChangeFlowMapLineForm"
                          @onChangeFlowMapPointForm="onChangeFlowMapPointForm"
                        >
                          <template v-if="view.type === 'metric-board'" #after-position>
                            <metric-basic
                              :key="view.id"
                              :chart="view"
                              :themes="themes"
                              @render="renderChart(view)"
                            />
                          </template>
                        </chart-style>
                        <metric-style
                          v-if="view.type === 'metric-board'"
                          :key="view.id"
                          :focus="metricFocus"
                          :basic-in-chart="chartStyleShow"
                          :chart="view"
                          :element="curComponent"
                          :dates="state.dimension"
                          :themes="themes"
                          @render="renderChart(view)"
                          @query="calcData({ ...view, metricTrendOnly: true })"
                        />
                      </template>
                    </el-scrollbar>
                  </el-container>
                </el-tab-pane>

                <el-tab-pane
                  name="senior"
                  :label="t('chart.senior')"
                  class="padding-tab"
                  style="width: 100%"
                >
                  <el-container direction="vertical">
                    <el-scrollbar class="drag_main_area">
                      <template v-if="view.plugin?.isPlugin">
                        <plugin-component
                          :jsname="view.plugin.staticMap['editor-senior']"
                          :view="view"
                          :dimension="state.dimension"
                          :quota="state.quota"
                          :themes="themes"
                          :emitter="emitter"
                        />
                      </template>
                      <template v-else>
                        <senior
                          ref="seniorRef"
                          :chart="seniorChart"
                          :quota-data="view.yAxis"
                          :quota-ext-data="view.yAxisExt"
                          :fields-data="allFields"
                          :themes="themes"
                          :properties="chartViewInstance.properties"
                          :property-inner-all="chartViewInstance.propertyInner"
                          :event-info="curComponent?.events"
                          @onFunctionCfgChange="onFunctionCfgChange"
                          @onAssistLineChange="onAssistLineChange"
                          @onScrollCfgChange="onScrollCfgChange"
                          @onThresholdChange="onThresholdChange"
                          @onMapMappingChange="onMapMappingChange"
                          @onBubbleAnimateChange="onBubbleAnimateChange"
                        />
                      </template>
                    </el-scrollbar>
                  </el-container>
                </el-tab-pane>
              </el-tabs>
            </el-row>
          </div>
        </div>
        <div
          class="dataset-main content-area"
          :class="{
            'content-area-close': canvasCollapse.datasetAreaCollapse,
            'content-area-right-open': !canvasCollapse.datasetAreaCollapse
          }"
        >
          <el-icon
            :title="$t('visualization.dataset')"
            class="custom-icon"
            size="16"
            @click="collapseChange('datasetAreaCollapse')"
          >
            <Fold v-if="canvasCollapse.datasetAreaCollapse" class="collapse-icon" />
            <Expand v-else class="collapse-icon" />
          </el-icon>
          <div v-if="canvasCollapse.datasetAreaCollapse" class="collapse-title">
            <span style="font-size: 14px">{{ t('visualization.dataset') }}</span>
          </div>
          <el-container
            v-if="!canvasCollapse.datasetAreaCollapse"
            direction="vertical"
            class="dataset-area view-panel-row"
          >
            <el-header class="editor-title">
              <span style="font-size: 14px">{{ t('visualization.dataset') }}</span>
            </el-header>
            <el-main class="dataset-main-top">
              <el-row class="dataset-select">
                <dataset-select
                  v-model="view.tableId"
                  style="flex: 1"
                  :view-id="view.id"
                  :state-obj="state"
                  :themes="themes"
                  @add-ds-window="addDsWindow"
                  @on-dataset-change="changeDataset"
                  @on-dataset-weight-change="onDatasetWeightChange"
                />
                <el-tooltip
                  v-if="curDatasetWeight >= 7 && !isDataEaseBi"
                  :effect="toolTip"
                  :content="$t('deDataset.edit_dataset')"
                  placement="top"
                >
                  <el-icon
                    class="field-search-icon-btn"
                    :class="{ dark: themes === 'dark' }"
                    style="margin-left: 8px"
                    @click="editDs"
                  >
                    <Icon name="icon_edit_outlined"
                      ><icon_edit_outlined class="svg-icon el-icon-arrow-down el-icon-delete"
                    /></Icon>
                  </el-icon>
                </el-tooltip>
              </el-row>
              <el-row class="dataset-search padding-lr">
                <div class="dataset-search-label" :class="{ dark: themes === 'dark' }">
                  <span>{{ t('chart.field') }}</span>
                  <span>
                    <el-tooltip
                      :effect="toolTip"
                      :content="$t('visualization.refresh')"
                      placement="top"
                    >
                      <el-icon
                        class="field-search-icon-btn"
                        :class="{ dark: themes === 'dark' }"
                        @click="getFields(view.tableId, view.id, view.type)"
                      >
                        <Icon name="icon_refresh_outlined"
                          ><icon_refresh_outlined
                            class="svg-icon el-icon-arrow-down el-icon-delete"
                        /></Icon>
                      </el-icon>
                    </el-tooltip>
                    <el-icon
                      v-if="false"
                      class="field-search-icon-btn"
                      :class="{ dark: themes === 'dark' }"
                      @click="addCalcField('d')"
                    >
                      <Icon name="icon_add_outlined"
                        ><icon_add_outlined class="svg-icon el-icon-arrow-down el-icon-delete"
                      /></Icon>
                    </el-icon>
                  </span>
                </div>
                <el-input
                  v-model="state.searchField"
                  :effect="themes"
                  class="dataset-search-input"
                  :class="{ dark: themes === 'dark' }"
                  :placeholder="t('chart.search') + ' ' + t('chart.field')"
                  clearable
                >
                  <template #prefix>
                    <el-icon class="el-input__icon">
                      <Icon name="icon_search-outline_outlined"
                        ><icon_searchOutline_outlined class="svg-icon"
                      /></Icon>
                    </el-icon>
                  </template>
                </el-input>
              </el-row>
              <div
                ref="elDrag"
                v-loading="fieldLoading && !fullscreenFlag"
                style="height: calc(100% - 137px); min-height: 120px"
              >
                <div
                  class="padding-lr field-height first right-dimension"
                  :class="{ dark: themes === 'dark', 'user-select': isDragging }"
                  :style="{
                    height: fieldDHeight + 'px'
                  }"
                >
                  <div style="margin-top: 12px" class="label-top">
                    {{ t('chart.dimension') }}
                  </div>
                  <el-scrollbar class="drag-list">
                    <div
                      v-for="element in dimensionData"
                      :key="element.id"
                      :draggable="true"
                      class="item father"
                      @click.ctrl="setActiveCtrl(element)"
                      @click.meta="setActiveCtrl(element)"
                      @click.exact="setActive(element)"
                      @click.shift="setActiveShift(element)"
                      @dragstart="$event => singleDragStartD($event, element, 'dimension')"
                      @dragend="singleDragEnd"
                    >
                      <div
                        class="items flex-align-center"
                        :class="[
                          'item-dimension--' + themes,
                          isDraggingItem && 'is-dragging-item',
                          activeDimension.map(itx => itx.id).includes(element.id) && 'active'
                        ]"
                      >
                        <el-icon>
                          <Icon
                            ><component
                              class="svg-icon"
                              :class="`field-icon-${
                                fieldType[[2, 3].includes(element.deType) ? 2 : 0]
                              }`"
                              :is="getIconName(element.deType, element.extField)"
                            ></component
                          ></Icon>
                        </el-icon>
                        <span
                          class="field-name ellipsis"
                          :class="{ dark: themes === 'dark' }"
                          :title="element.name"
                          >{{ element.name }}</span
                        >
                        <el-icon
                          v-if="element.id !== '-1' && !element.chartId"
                          class="field-setting child"
                          :class="{ 'remove-icon--dark': themes === 'dark' }"
                          size="14px"
                          @click.stop="copyChartFieldItem(element.id)"
                        >
                          <Icon class-name="inner-class" name="icon_copy_outlined"
                            ><icon_copy_outlined class="svg-icon inner-class"
                          /></Icon>
                        </el-icon>
                        <el-icon
                          v-if="element.id !== '-1' && element.chartId"
                          class="field-setting child"
                          :class="{ 'remove-icon--dark': themes === 'dark' }"
                          size="14px"
                          @click.stop="deleteChartFieldItem(element.id)"
                        >
                          <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                            ><icon_deleteTrash_outlined class="svg-icon inner-class"
                          /></Icon>
                        </el-icon>
                        <el-dropdown
                          v-if="element.id !== '-1' && false"
                          :effect="props.themes"
                          placement="right-start"
                          trigger="click"
                          size="small"
                          class="field-setting child"
                          @command="chartFieldEdit"
                        >
                          <span class="el-dropdown-link">
                            <el-icon class="icon-setting"><Setting /></el-icon>
                          </span>
                          <template #dropdown>
                            <el-dropdown-menu :effect="props.themes">
                              <el-dropdown-item :command="handleChartFieldEdit(element, 'copy')">
                                {{ t('common.copy') }}
                              </el-dropdown-item>
                              <span v-if="element.chartId">
                                <el-dropdown-item :command="handleChartFieldEdit(element, 'edit')">
                                  {{ t('common.edit') }}
                                </el-dropdown-item>
                                <el-dropdown-item
                                  :command="handleChartFieldEdit(element, 'delete')"
                                >
                                  {{ t('common.delete') }}
                                </el-dropdown-item>
                              </span>
                            </el-dropdown-menu>
                          </template>
                        </el-dropdown>
                      </div>
                      <div
                        v-if="activeDimension.map(itx => itx.id).includes(element.id)"
                        :draggable="true"
                        class="shadow"
                        :class="isDraggingItem && 'is-dragging'"
                        @dragstart="dragStartD"
                        @dragend="dragEnd"
                      >
                        <template v-if="isDrag">
                          <div
                            v-for="ele in activeDimension"
                            :key="ele.id"
                            class="items flex-align-center"
                          >
                            <el-icon>
                              <Icon
                                ><component
                                  class="svg-icon"
                                  :class="`field-icon-${
                                    fieldType[[2, 3].includes(ele.deType) ? 2 : 0]
                                  }`"
                                  :is="iconFieldMap[fieldType[ele.deType]]"
                                ></component
                              ></Icon>
                            </el-icon>
                            <span
                              class="field-name ellipsis"
                              :class="{ dark: themes === 'dark' }"
                              >{{ ele.name }}</span
                            >
                            <el-dropdown
                              v-if="ele.id !== '-1' && false"
                              :effect="props.themes"
                              placement="right-start"
                              trigger="click"
                              size="small"
                              class="field-setting child"
                              @command="chartFieldEdit"
                            >
                              <span class="el-dropdown-link">
                                <el-icon class="icon-setting"><Setting /></el-icon>
                              </span>
                              <template #dropdown>
                                <el-dropdown-menu :effect="props.themes">
                                  <el-dropdown-item :command="handleChartFieldEdit(ele, 'copy')">
                                    {{ t('common.copy') }}
                                  </el-dropdown-item>
                                  <span v-if="ele.chartId">
                                    <el-dropdown-item :command="handleChartFieldEdit(ele, 'edit')">
                                      {{ t('common.edit') }}
                                    </el-dropdown-item>
                                    <el-dropdown-item
                                      :command="handleChartFieldEdit(ele, 'delete')"
                                    >
                                      {{ t('common.delete') }}
                                    </el-dropdown-item>
                                  </span>
                                </el-dropdown-menu>
                              </template>
                            </el-dropdown>
                          </div>
                        </template>
                      </div>
                    </div>
                  </el-scrollbar>
                  <div
                    ref="el"
                    :style="{
                      top: dragVerticalTop + 'px'
                    }"
                    :class="['drag-vertical', isDragging && 'is-hovering']"
                  ></div>
                </div>
                <div
                  class="padding-lr field-height right-dimension"
                  :class="{ dark: themes === 'dark' }"
                >
                  <div class="divider"></div>
                  <div style="margin-top: 8px" class="label-top">{{ t('chart.quota') }}</div>
                  <el-scrollbar class="drag-list">
                    <div
                      v-for="element in quotaData"
                      :key="element.id"
                      class="item father"
                      :draggable="true"
                      @click.ctrl="setActiveCtrl(element, 'quota')"
                      @click.meta="setActiveCtrl(element, 'quota')"
                      @click.exact="setActive(element, 'quota')"
                      @click.shift="setActiveShift(element, 'quota')"
                      @dragstart="$event => singleDragStart($event, element, 'quota')"
                      @dragend="singleDragEnd"
                    >
                      <div
                        class="items flex-align-center"
                        :class="[
                          'item-dimension--' + themes,
                          isDraggingItem && 'is-dragging-item',
                          activeQuota.map(itx => itx.id).includes(element.id) && 'active'
                        ]"
                      >
                        <el-icon>
                          <Icon :class-name="`field-icon-${fieldType[element.deType]}`"
                            ><component
                              class="svg-icon"
                              :class="`field-icon-${fieldType[element.deType]}`"
                              :is="getIconName(element.deType, element.extField, true)"
                            ></component
                          ></Icon>
                        </el-icon>
                        <span
                          class="field-name ellipsis"
                          :class="{ dark: themes === 'dark' }"
                          :title="element.name"
                          >{{ element.name }}</span
                        >
                        <el-icon
                          v-if="element.id !== '-1' && !element.chartId"
                          class="field-setting child"
                          :class="{ 'remove-icon--dark': themes === 'dark' }"
                          size="14px"
                          @click.stop="copyChartFieldItem(element.id)"
                        >
                          <Icon class-name="inner-class" name="icon_copy_outlined"
                            ><icon_copy_outlined class="svg-icon inner-class"
                          /></Icon>
                        </el-icon>
                        <el-icon
                          v-if="element.id !== '-1' && element.chartId"
                          class="field-setting child"
                          :class="{ 'remove-icon--dark': themes === 'dark' }"
                          size="14px"
                          @click.stop="deleteChartFieldItem(element.id)"
                        >
                          <Icon class-name="inner-class" name="icon_delete-trash_outlined"
                            ><icon_deleteTrash_outlined class="svg-icon inner-class"
                          /></Icon>
                        </el-icon>
                        <el-dropdown
                          v-if="element.id !== '-1' && false"
                          :effect="props.themes"
                          placement="right-start"
                          trigger="click"
                          size="small"
                          class="field-setting child"
                          @command="chartFieldEdit"
                        >
                          <span class="el-dropdown-link">
                            <el-icon class="icon-setting"><Setting /></el-icon>
                          </span>
                          <template #dropdown>
                            <el-dropdown-menu :effect="props.themes">
                              <el-dropdown-item :command="handleChartFieldEdit(element, 'copy')">
                                {{ t('common.copy') }}
                              </el-dropdown-item>
                              <span v-if="element.chartId">
                                <el-dropdown-item :command="handleChartFieldEdit(element, 'edit')">
                                  {{ t('common.edit') }}
                                </el-dropdown-item>
                                <el-dropdown-item
                                  :command="handleChartFieldEdit(element, 'delete')"
                                >
                                  {{ t('common.delete') }}
                                </el-dropdown-item>
                              </span>
                            </el-dropdown-menu>
                          </template>
                        </el-dropdown>
                      </div>
                      <div
                        v-if="activeQuota.map(itx => itx.id).includes(element.id)"
                        :draggable="true"
                        class="shadow"
                        :class="isDraggingItem && 'is-dragging'"
                        @dragstart="dragStart"
                        @dragend="dragEnd"
                      >
                        <template v-if="isDrag">
                          <div
                            v-for="ele in activeQuota"
                            :key="ele.id"
                            class="items flex-align-center"
                          >
                            <el-icon>
                              <Icon :class-name="`field-icon-${fieldType[ele.deType]}`"
                                ><component
                                  class="svg-icon"
                                  :class-name="`field-icon-${fieldType[ele.deType]}`"
                                  :is="iconFieldMap[fieldType[ele.deType]]"
                                ></component
                              ></Icon>
                            </el-icon>
                            <span
                              class="field-name ellipsis"
                              :class="{ dark: themes === 'dark' }"
                              >{{ ele.name }}</span
                            >
                            <el-dropdown
                              v-if="ele.id !== '-1' && false"
                              :effect="props.themes"
                              placement="right-start"
                              trigger="click"
                              size="small"
                              class="field-setting child"
                              @command="chartFieldEdit"
                            >
                              <span class="el-dropdown-link">
                                <el-icon class="icon-setting"><Setting /></el-icon>
                              </span>
                              <template #dropdown>
                                <el-dropdown-menu :effect="props.themes">
                                  <el-dropdown-item :command="handleChartFieldEdit(ele, 'copy')">
                                    {{ t('common.copy') }}
                                  </el-dropdown-item>
                                  <span v-if="ele.chartId">
                                    <el-dropdown-item :command="handleChartFieldEdit(ele, 'edit')">
                                      {{ t('common.edit') }}
                                    </el-dropdown-item>
                                    <el-dropdown-item
                                      :command="handleChartFieldEdit(ele, 'delete')"
                                    >
                                      {{ t('common.delete') }}
                                    </el-dropdown-item>
                                  </span>
                                </el-dropdown-menu>
                              </template>
                            </el-dropdown>
                          </div>
                        </template>
                      </div>
                    </div>
                  </el-scrollbar>
                </div>
              </div>
            </el-main>
          </el-container>
        </div>
      </el-row>
    </template>
    <chart-template-info v-if="templateStatusShow" :themes="themes"></chart-template-info>
    <!--显示名修改-->
    <el-dialog
      v-model="state.renameItem"
      :title="t('chart.show_name_set')"
      :visible="state.renameItem"
      width="420px"
      :close-on-click-modal="false"
    >
      <div @keydown.stop @keyup.stop>
        <el-form
          ref="renameForm"
          label-width="80px"
          require-asterisk-position="right"
          :model="state.itemForm"
          :rules="itemFormRules"
          label-position="top"
          @submit.prevent
        >
          <el-form-item :label="t('dataset.field_origin_name')" class="name-edit-form">
            <span class="text">{{ state.itemForm.name }}</span>
          </el-form-item>
          <el-form-item
            :label="t('chart.show_name')"
            class="name-edit-form no-margin-bottom"
            prop="chartShowName"
          >
            <el-input v-model="state.itemForm.chartShowName" class="text" clearable />
          </el-form-item>
        </el-form>
      </div>
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="closeRename">{{ t('chart.cancel') }} </el-button>
          <el-button type="primary" @click="saveRename(renameForm)"
            >{{ t('chart.confirm') }}
          </el-button>
        </div>
      </template>
    </el-dialog>

    <!--指标过滤器-->
    <el-dialog
      v-if="state.quotaFilterEdit"
      v-model="state.quotaFilterEdit"
      :title="t('chart.add_filter')"
      :visible="state.quotaFilterEdit"
      :close-on-click-modal="false"
      width="600px"
      class="dialog-css"
    >
      <quota-filter-editor :item="state.quotaItem" />
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="closeQuotaFilter">{{ t('chart.cancel') }} </el-button>
          <el-button type="primary" @click="saveQuotaFilter">{{ t('chart.confirm') }} </el-button>
        </div>
      </template>
    </el-dialog>

    <el-dialog
      v-if="state.resultFilterEdit"
      v-model="state.resultFilterEdit"
      :title="t('chart.add_filter')"
      :visible="state.resultFilterEdit"
      :close-on-click-modal="false"
      width="600px"
      class="dialog-css"
    >
      <result-filter-editor :chart="state.chartForFilter" :item="state.filterItem" />
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="closeResultFilter">{{ t('chart.cancel') }} </el-button>
          <el-button type="primary" @click="saveResultFilter">{{ t('chart.confirm') }} </el-button>
        </div>
      </template>
    </el-dialog>

    <!--同环比设置-->
    <el-dialog
      v-if="state.showEditQuotaCompare"
      v-model="state.showEditQuotaCompare"
      :title="t('chart.yoy_setting')"
      :visible="state.showEditQuotaCompare"
      :close-on-click-modal="false"
      width="600px"
      class="dialog-css"
    >
      <compare-edit
        :compare-item="state.quotaItemCompare"
        :chart="view"
        :dimension-data="dimensionData"
        :quota-data="quotaData"
      />
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="closeQuotaEditCompare">{{ t('chart.cancel') }} </el-button>
          <el-button type="primary" @click="saveQuotaEditCompare">
            {{ t('chart.confirm') }}
          </el-button>
        </div>
      </template>
    </el-dialog>

    <!--数值格式化-->
    <el-dialog
      v-if="state.showValueFormatter"
      v-model="state.showValueFormatter"
      :title="t('chart.value_formatter') + ' - ' + state.valueFormatterItem.name"
      :visible="state.showValueFormatter"
      :class="{ 'metric-format-dialog': view.type === 'metric-board' }"
      :close-on-click-modal="false"
      width="420px"
      class="dialog-css"
    >
      <value-formatter-edit :formatter-item="state.valueFormatterItem" :chart="view" />
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="closeValueFormatter">{{ t('chart.cancel') }} </el-button>
          <el-button type="primary" @click="saveValueFormatter"
            >{{ t('chart.confirm') }}
          </el-button>
        </div>
      </template>
    </el-dialog>

    <!--xAxis自定义排序-->
    <el-dialog
      v-if="state.showCustomSort"
      v-model="state.showCustomSort"
      :title="t('chart.custom_sort') + t('chart.sort')"
      :visible="state.showCustomSort"
      :close-on-click-modal="false"
      width="372px"
      class="dialog-css custom_sort_dialog"
    >
      <custom-sort-edit
        :chart="view"
        :field-type="customSortAxis"
        :field="state.customSortField"
        @on-sort-change="customSortChange"
      />
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="closeCustomSort">{{ t('chart.cancel') }} </el-button>
          <el-button type="primary" @click="saveCustomSort">{{ t('chart.confirm') }} </el-button>
        </div>
      </template>
    </el-dialog>

    <el-dialog
      v-model="state.showSortPriority"
      :close-on-click-modal="false"
      width="372px"
      class="dialog-css custom_sort_dialog"
      destroy-on-close
    >
      <template #header>
        <span style="font-size: 15px; font-weight: bold; color: #1f2329">
          {{ t('chart.sort_priority') }}
        </span>
        <span style="color: #1f2329">({{ t('chart.sort_priority_tip') }})</span>
      </template>
      <sort-priority-edit :chart="view" @on-priority-change="onPriorityChange" />
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="closeSortPriority">{{ t('chart.cancel') }} </el-button>
          <el-button type="primary" @click="saveSortPriority">{{ t('chart.confirm') }} </el-button>
        </div>
      </template>
    </el-dialog>

    <!--图表计算字段-->
    <el-dialog
      v-model="editCalcField"
      width="1000px"
      :title="isCalcFieldAdd ? t('dataset.add_calc_field') : t('dataset.edit_calc_field')"
      :close-on-click-modal="false"
    >
      <calc-field-edit ref="calcEdit" />
      <template #footer>
        <el-button secondary @click="closeEditCalc()">{{ t('dataset.cancel') }} </el-button>
        <el-button type="primary" @click="confirmEditCalc()">{{ t('dataset.confirm') }} </el-button>
      </template>
    </el-dialog>
  </div>
  <FilterTree ref="filterTree" @filter-data="changeFilterData" />
  <OpenHandler v-if="appStore.getXpackValid" ref="openHandler" />
  <Teleport v-if="componentNameEdit" :to="'#component-name'">
    <input
      ref="componentNameInput"
      v-model="inputComponentName.name"
      :effect="themes"
      width="100%"
      @change="onComponentNameChange"
      @blur="closeEditComponentName"
    />
  </Teleport>
</template>

<style lang="less">
.ed-dialog.metric-format-dialog {
  max-width: calc(100vw - 24px);
  margin-top: min(8vh, 40px);
  max-height: calc(100dvh - 64px);
  overflow: auto;
}
</style>
<style lang="less" scoped>
@import '@/style/mixin.less';

.right-dimension {
  .item {
    width: 100%;
    height: 28px;
    position: relative;
    overflow: hidden;

    & + .item {
      margin-top: 2px;
    }

    .items {
      width: 100%;
      height: 28px;
      border-radius: 6px;
      border: 1px solid transparent;
      color: #a6a6a6;
      font-size: 12px;
      font-style: normal;
      font-weight: 400;
      line-height: 20px;
      float: left;
      padding: 4px 10px;
      position: relative;
      cursor: pointer;
      &:hover {
        background: #1f23291a;
      }

      &.item-dimension--dark:hover {
        background: #ebebeb1a;
      }

      .ed-icon {
        font-size: 14px;
      }
      &.active {
        border-color: var(--ed-color-primary, #3370ff);
      }
    }

    .is-dragging-item {
      z-index: 10;
    }

    .shadow {
      position: absolute;
      width: 100%;
      top: 0;
      left: 0;
      cursor: pointer;
      min-height: 100%;
      z-index: 5;
      .items {
        border-color: var(--ed-color-primary, #3370ff);
        & + .items {
          margin-top: 2px;
        }
      }

      &.is-dragging {
        float: left;
        position: relative;
      }
    }
  }
}
.collapse-icon {
  color: #a6a6a6;
}

.hint-icon {
  cursor: pointer;
  font-size: 14px;
  color: #646a73;

  &.hint-icon--dark {
    color: #a6a6a6;
  }
}

.editor-light {
  border-left: solid 1px @side-outline-border-color-light !important;
  color: @canvas-main-font-color-light!important;
  background-color: @side-area-background-light!important;
  :deep(.ed-tabs__header) {
    border-top: solid 1px @side-outline-border-color-light !important;
  }
  :deep(.drag_main_area) {
    border-top: solid 1px @side-outline-border-color-light !important;
  }
  :deep(.drag-data) {
    border-top: solid 1px @side-outline-border-color-light !important;
  }
  :deep(.result-style) {
    border-top: 1px solid @side-outline-border-color-light !important;
  }
  :deep(.dataset-select) {
    border-top: 1px solid @side-outline-border-color-light !important;
  }
  :deep(.dataset-main) {
    border-left: 1px solid @side-outline-border-color-light !important;
  }
  :deep(input) {
    font-size: 12px;
    font-weight: 400;
  }
  :deep(.divider) {
    background-color: @side-outline-border-color-light !important;
  }
  :deep(.item-span-style) {
    color: @canvas-main-font-color-light!important;
  }

  :deep(.editor-title) {
    color: #1f2329 !important;
  }
  :deep(.collapse-title) {
    color: #1f2329 !important;
  }
  :deep(.collapse-icon) {
    color: #646a73 !important;
  }
  .query-style-tab {
    width: 100%;
    border-top: solid 1px @side-outline-border-color-light !important;

    .tab-container {
      .border-bottom-tab(8px);
    }

    margin-left: 0px !important;

    :deep(.ed-tabs__header) {
      border-top: none !important;
    }

    :deep(.ed-tabs__nav-wrap::after) {
      background-color: rgba(31, 35, 41, 0.15);
    }
    :deep(.ed-tabs__nav-scroll) {
      .ed-tabs__item {
        height: 35px;
        line-height: 35px;
        color: var(--ed-color-primary, #3370ff);
        font-family: var(--de-custom_font, 'PingFang');
        font-size: 12px;
        font-style: normal;
        font-weight: 500;
      }
    }
  }
  .query-style-tab {
    width: 100%;
    border-top: solid 1px @side-outline-border-color-light !important;

    .tab-container {
      .border-bottom-tab(8px);
    }

    margin-left: 0px !important;

    :deep(.ed-tabs__header) {
      border-top: none !important;
    }

    :deep(.ed-tabs__nav-wrap::after) {
      background-color: rgba(31, 35, 41, 0.15);
    }
    :deep(.ed-tabs__nav-scroll) {
      .ed-tabs__item {
        height: 35px;
        line-height: 35px;
        color: var(--ed-color-primary, #3370ff);
        font-family: var(--de-custom_font, 'PingFang');
        font-size: 12px;
        font-style: normal;
        font-weight: 500;
      }
    }
  }
}

// editor form 全局样式
.editor-dark {
  border-left: solid 1px @main-collapse-border-dark !important;
  .dataset-selector {
    :deep(.ed-input__inner),
    :deep(.ed-input__wrapper),
    :deep(.ed-input.is-disabled .ed-input__wrapper) {
      color: var(--ed-color-white);
      background-color: @side-content-background;
      border: none;
    }
    :deep(.ed-input__inner) {
      border: none;
    }
    :deep(.ed-input__wrapper) {
      box-shadow: 0 0 0 1px hsla(0, 0%, 100%, 0.15) inset !important;
    }
    :deep(.ed-input__wrapper:hover) {
      box-shadow: 0 0 0 1px var(--ed-color-primary, #3370ff) inset !important;
    }
  }
  .query-style-tab {
    width: 100%;
    border-top: solid 1px @main-collapse-border-dark !important;

    .tab-container {
      .border-bottom-tab(8px);
    }

    margin-left: 0px !important;

    :deep(.ed-tabs__header) {
      border-top: none !important;
    }

    :deep(.ed-tabs__nav-wrap::after) {
      background-color: rgba(31, 35, 41, 0.15);
    }
    :deep(.ed-tabs__nav-scroll) {
      .ed-tabs__item {
        height: 35px;
        line-height: 35px;
        color: var(--ed-color-primary, #3370ff);
        font-family: var(--de-custom_font, 'PingFang');
        font-size: 12px;
        font-style: normal;
        font-weight: 500;
      }
    }
  }
}

.chart-edit {
  position: relative;
  transition: 0.5s;
  height: 100%;
  color: white;
  background-color: @side-area-background;
}
.ed-row {
  display: block;
}

span {
  font-size: 12px;
}

.de-chart-editor {
  height: 100%;
  overflow-y: hidden;
  width: 100%;
  display: flex;
  transition: 0.5s;
  .padding-lr {
    padding: 0 16px;

    &.no-top-border {
      border-top: none !important;
    }
    &.no-top-padding {
      padding-top: 0 !important;

      :deep(.drag-placeholder-style) {
        top: calc(50% - 8px);
      }
    }
  }
  .view-title-name {
    display: -moz-inline-box;
    display: inline-block;
    width: 130px;
    white-space: nowrap;
    text-overflow: ellipsis;
    overflow: hidden;
    margin-left: 38px;
  }

  .view-panel-row {
    overflow-y: auto;
    overflow-x: hidden;
    height: 100%;

    :deep(.ed-collapse-item__content) {
      padding: 16px 10px 0;
    }
  }

  .tab-header {
    --ed-tabs-header-height: 34px;
    --custom-tab-color: #646a73;

    :deep(.ed-tabs__nav-wrap::after) {
      background-color: unset;
    }

    &.dark {
      --custom-tab-color: #a6a6a6;
    }

    height: 100%;
    :deep(.ed-tabs__header) {
      border-top: solid 1px @side-outline-border-color;
    }
    :deep(.ed-tabs__item) {
      font-weight: 400;
      font-size: 12px;
      padding: 0 8px !important;
      margin-right: 12px;
    }

    :deep(.ed-tabs__item:not(.is-active)) {
      color: var(--custom-tab-color);
    }

    :deep(.ed-tabs__item.is-active) {
      font-weight: 500;
    }

    :deep(.ed-tabs__nav-scroll) {
      padding-left: 0 !important;
    }

    :deep(.ed-tabs__header) {
      margin: 0 !important;
    }

    :deep(.ed-tabs__content) {
      height: calc(100% - 35px);
      overflow-y: auto;
      overflow-x: hidden;
    }
  }

  .field-height {
    height: 50%;

    .label-top {
      color: #646a73;
      font-size: 12px;
      font-style: normal;
      font-weight: 500;
      line-height: 20px;
    }

    &.first {
      border-top: none !important;
      position: relative;
    }

    .drag-vertical {
      width: 100%;
      height: 4px;
      position: absolute;
      left: 0;
      cursor: row-resize;

      &.is-hovering::after,
      &:hover::after {
        width: calc(100% - 32px);
        height: 1px;
        content: '';
        position: absolute;
        left: 16px;
        top: 0;
        background: var(--ed-color-primary, #3370ff);
      }
    }

    &.dark {
      label {
        color: #a6a6a6;
      }
    }

    .divider {
      width: 100%;
      height: 1px;
      padding: 0 16px;
      background-color: rgba(255, 255, 255, 0.15);
    }
  }

  .drag-list {
    height: calc(100% - 26px);
    min-height: 24px;
    padding: 2px 0;
  }

  .item-dimension {
    padding: 4px 10px;
    margin: 0 2px;
    text-align: left;
    color: #606266;
    display: block;
    word-break: break-all;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
    position: relative;
    border-radius: 6px;
    border: 1px solid transparent;

    font-size: 12px;
    font-weight: 400;
    line-height: 20px;
    vertical-align: middle;

    height: 28px;

    cursor: pointer;

    &:hover {
      background: rgba(31, 35, 41, 0.1);
    }

    &.item-dimension--dark {
      &:hover {
        background: rgba(235, 235, 235, 0.1);
      }
    }

    &.sortable-chosen {
      border: 1px solid var(--ed-color-primary, #3370ff);
      background: #fff;

      &:hover {
        background: #fff;
      }

      &.item-dimension--dark {
        background: #1a1a1a;
        &:hover {
          background: #1a1a1a;
        }
      }
    }
  }

  .father .child {
    visibility: hidden;
  }

  .father:hover .child {
    visibility: visible;
  }

  .field-name {
    display: inline-block;
    width: 90px;
    word-break: break-all;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
    padding-left: 4px;
    font-weight: 400;
    color: #646a73;

    &.dark {
      color: #ebebeb;
    }
  }

  .padding-tab {
    padding: 0;
    height: 100%;
    width: 100%;
    display: flex;

    :deep(.ed-scrollbar) {
      &.has-footer {
        height: calc(100% - 81px);
      }
    }

    :deep(.ed-footer) {
      padding: 0;
      height: 114px;
    }
  }

  .result-count {
    width: 60px;

    :deep(.ed-input__wrapper) {
      padding: 1px 2px;
    }
  }

  .result-count :deep(input) {
    padding: 0 4px;
  }

  .data-area-label {
    text-align: left;
    position: relative;
    width: 100%;
    display: flex;
    flex-direction: row;
    align-items: center;
    :deep(.required::after) {
      content: '*';
      color: var(--ed-color-danger);
      margin-left: 4px;
      font-family: var(--de-custom_font, 'PingFang');
      font-style: normal;
      font-weight: 400;
    }
  }

  .form-draggable-title {
    display: flex;
    flex-direction: row;
    flex-wrap: nowrap;
    justify-content: space-between;

    span {
      cursor: default;
    }

    :deep(.required::after) {
      content: '*';
      color: var(--ed-color-danger);
      margin-left: 2px;
      font-family: var(--de-custom_font, 'PingFang');
      font-style: normal;
      font-weight: 400;
    }

    .remove-icon {
      color: #646a73;
      cursor: pointer;
      margin-top: 2px;
      margin-right: 2px;

      &.remove-icon--dark {
        color: #a6a6a6;
      }

      .inner-class {
        font-size: 14px;
      }
    }
  }

  .drag-block-style {
    padding: 2px 0 0 0;
    width: 100%;
    min-height: 32px;
    border-radius: 6px;
    overflow-x: hidden;
    overflow-y: hidden;
    display: block;
    align-items: center;
    border: 1px dashed #bbbfc4;
    background-color: rgba(31, 35, 41, 0.05);
    margin-top: 8px;

    &.dark {
      border: 1px dashed #5f5f5f;
      background-color: rgba(235, 235, 235, 0.05);
    }

    &:has(span) {
      background-color: transparent !important;
    }
  }

  .draggable-group {
    display: block;
    width: 100%;
    height: calc(100% - 6px);
  }

  .ed-input-refresh-time {
    width: calc(50% - 4px) !important;
  }

  .ed-input-refresh-unit {
    margin-left: 8px;
    width: calc(50% - 4px) !important;
  }

  .ed-input-refresh-loading {
    margin-left: 4px;
    font-size: 12px !important;
  }

  .drag-data {
    padding-top: 8px;
    padding-bottom: 16px;

    .tree-btn {
      width: 100%;
      margin-top: 8px;
      background: #fff;
      height: 28px;
      border-radius: 6px;
      border: 1px solid #dcdfe6;
      display: flex;
      color: #cccccc;
      align-items: center;
      cursor: pointer;
      justify-content: center;
      font-size: 12px;
      &.tree-btn--dark {
        background: rgba(235, 235, 235, 0.05);
        border-color: #5f5f5f;
      }

      &.active {
        color: var(--ed-color-primary, #3370ff);
        border-color: var(--ed-color-primary, #3370ff);
      }
    }

    :deep(.tree-btn_secondary) {
      width: 100%;
      margin-top: 8px;
      line-height: 28px;
      height: 28px;
      font-size: 12px;

      & > [class*='ed-icon'] + span {
        margin-left: 2px !important;
      }
    }

    &.no-top-border {
      border-top: none !important;
    }
    &.no-top-padding {
      padding-top: 0 !important;
    }
    &:nth-child(n + 2) {
      border-top: 1px solid @side-outline-border-color;
    }
    &:first-child {
      border-top: none !important;
    }
  }

  .editor-title {
    color: @dv-canvas-main-font-color;
    font-weight: 500;
    height: @component-toolbar-height;
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 0 8px;
    line-height: 22px;

    span {
      width: calc(100% - 24px);
      overflow-x: hidden;
      text-overflow: ellipsis;
      word-break: break-all;
      white-space: nowrap;
    }
  }

  .ed-tabs {
    --el-tabs-header-height: 38px !important;
  }

  .switch-chart {
    display: flex;
    align-items: center;
    height: 100%;
    justify-content: space-between;
  }

  .dataset-selector :deep(.ed-input__inner) {
    height: 24px;
    width: 110px;
  }

  .result-style {
    position: absolute;
    bottom: 0;
    width: 100%;
    border-top: 1px solid @side-outline-border-color;
  }
  .result-style-dark {
    :deep(.ed-button) {
      color: #ffffff;
      background-color: var(--ed-color-primary, #3370ff);
      border: none;
      border-radius: 0;
    }
    :deep(.ed-button:hover) {
      background-color: var(--ed-color-primary-light-3);
    }
    :deep(.ed-button:active) {
      background-color: var(--ed-color-primary);
    }
  }
  .result-style-input {
    display: flex;
    align-items: center;
    justify-content: space-between;
    height: 40px;
    padding: 0 6px;

    .margin20-radio {
      margin-right: 20px;
    }

    .result-count-label {
      color: #1f2329;
      font-size: 12px;
      font-weight: 400;

      &.dark {
        color: #fff;
      }
    }
  }
  .result-style-button {
    height: 40px;
    width: 100%;
    border-radius: 0;
  }

  .switch-chart-dark {
    :deep(.ed-button) {
      color: #ffffff;
      background-color: #1a1a1a;
      border: 1px solid hsla(0, 0%, 100%, 0.15);
      border-radius: 2px;
    }
    :deep(.ed-button:hover) {
      border: 1px solid var(--ed-color-primary, #3370ff);
    }
  }

  .dataset-search {
    height: 51px;
    width: 100%;
  }
  .dataset-search-label {
    height: 20px;
    display: flex;
    align-items: center;
    justify-content: space-between;
    color: #1f2329;
    font-weight: 500;

    &.dark {
      color: #ebebeb;
    }
  }
  .field-search-icon-btn {
    font-size: 16px;
    color: #646a73;
    cursor: pointer;
    position: relative;
    &:hover {
      &::after {
        content: '';
        position: absolute;
        width: 24px;
        height: 24px;
        border-radius: 6px;
        top: -4px;
        left: -4px;
        background: rgba(31, 35, 41, 0.1);
      }
    }

    &.dark {
      color: #a6a6a6;
      &:hover {
        &::after {
          background: rgba(235, 235, 235, 0.1);
        }
      }
    }
  }

  .dataset-search-input {
    font-size: 12px;

    :deep(.ed-input__inner) {
      background-color: @side-area-background-light;
      color: @canvas-main-font-color-light;
    }
    :deep(.ed-input__wrapper) {
      box-shadow: none !important;
      border-bottom: 1px solid rgba(31, 35, 41, 0.15);
      background-color: @side-area-background-light;
      border-radius: 0;
      padding: 1px 4px;
    }

    &.dark {
      :deep(.ed-input__inner) {
        background-color: @side-area-background;
        color: #ffffff;
      }
      :deep(.ed-input__wrapper) {
        border-bottom: 1px solid hsla(0, 0%, 100%, 0.15);
        background-color: @side-area-background;
      }
    }
  }
}

.chart_type_area {
  height: 54px;
  overflow: auto;
  padding: 8px;
}

.drag_main_area {
  border-top: 1px solid @side-outline-border-color;
  overflow: auto;
  height: calc(100% - 1px);
  :deep(.is-horizontal) {
    display: none !important;
  }
  :deep(.ed-scrollbar__wrap) {
    overflow-x: hidden;
  }
}

.collapse-title {
  color: @dv-canvas-main-font-color;
  width: 35px;
  text-align: center;
  padding: 5px;
  margin-top: 35px;
  span {
    writing-mode: vertical-rl;
    text-orientation: mixed;
  }
}

.custom-icon {
  position: absolute;
  right: 9px;
  top: 13px;
  cursor: pointer;
  z-index: 2;
}
:deep(.ed-collapse) {
  width: 100%;
  border-top: unset;
  border-bottom: unset;
}
:deep(.ed-form-item) {
  .ed-radio.ed-radio--small .ed-radio__inner {
    width: 14px;
    height: 14px;
  }
  .ed-input__inner {
    font-size: 12px;
    font-weight: 400;
  }
  .ed-input {
    --ed-input-height: 28px;

    .ed-input__suffix {
      height: 26px;
    }
  }
  .ed-input-number {
    width: 100%;

    .ed-input-number__decrease {
      --ed-input-number-controls-height: 13px;
    }
    .ed-input-number__increase {
      --ed-input-number-controls-height: 13px;
    }

    .ed-input__inner {
      text-align: start;
    }
  }
  .ed-select {
    width: 100%;
    .ed-input__inner {
      height: 26px;
    }
  }
  .ed-checkbox {
    .ed-checkbox__label {
      font-size: 12px;
    }
  }
  .ed-color-picker {
    .ed-color-picker__mask {
      height: 26px;
      width: calc(100% - 2px) !important;
    }
  }
  .ed-radio {
    height: 20px;
    .ed-radio__label {
      font-size: 12px;
      font-style: normal;
      font-weight: 400;
      line-height: 20px;
    }
  }
}
:deep(.ed-form-item__label) {
  color: @canvas-main-font-color;
  font-size: 12px;
  font-style: normal;
  font-weight: 400;

  height: unset;
  line-height: 20px;
  margin-bottom: 8px;
}
:deep(.form-item-dark) {
  .ed-form-item__label {
    color: @canvas-main-font-color-dark;
  }

  &.select-append {
    .ed-input-group__append {
      background-color: transparent;
    }
    .dv-dark {
      & > .ed-input__wrapper {
        background-color: #1a1a1a;
      }
      .ed-input-group__append .ed-select {
        margin: 0 -20px;
      }
    }
  }
}

:deep(.form-item-light) {
  &.select-append {
    .ed-input-group__append {
      padding: 0 20px;
    }
  }
}
:deep(.ed-checkbox__label) {
  color: #1f2329;
  font-size: 12px;
  font-style: normal;
  font-weight: 400;
  line-height: 20px;
}
:deep(.ed-checkbox--dark) {
  .ed-checkbox__label {
    color: @dv-canvas-main-font-color;
  }
}
:deep(.ed-checkbox) {
  color: @canvas-main-font-color;
  font-size: 12px;
}
.dataset-area {
  width: 180px;
  position: relative;
}
.dataset-main {
  border-left: 1px solid @side-outline-border-color;
}

.content-area {
  height: 100%;
  position: relative;
  transition: 0.5s;
  overflow-x: hidden;
}

.content-area-close {
  width: 35px;
}

.content-area-left-open {
  width: 240px;
}

.content-area-right-open {
  width: 179px;
}

.dataset-main-top {
  padding: 0;

  &::-webkit-scrollbar {
    display: none;
  }
}

.dataset-select {
  padding: 8px;
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  z-index: 1000;
  border-top: 1px solid rgba(255, 255, 255, 0.15);
}
.style-collapse {
  :deep(.ed-collapse-item__header),
  :deep(.ed-collapse-item__wrap) {
    border-bottom: none !important;
  }
  :deep(.ed-collapse-item__content) {
    padding-left: 0 !important;
    padding-bottom: 10px !important;
  }

  &.data-tab-collapse {
    border-bottom: none;
    border-top: 1px solid var(--ed-collapse-border-color);

    :deep(.ed-collapse-item.ed-collapse--dark .ed-collapse-item__wrap) {
      background-color: #1a1a1a;
    }

    :deep(.ed-collapse-item__wrap) {
      border-top: none !important;
    }
    :deep(.ed-collapse-item__content) {
      padding: 0 !important;
      border-top: none !important;
    }
    :deep(.ed-collapse-item__header) {
      background-color: transparent;
      border-bottom: none !important;
    }
  }
}
.field-setting {
  position: absolute;
  right: 8px;
  color: #646a73;
  &.remove-icon--dark {
    color: #a6a6a6;
  }
}
.father .child {
  visibility: hidden;
}

.father:hover .child {
  visibility: visible;
}

.icon-setting {
  color: #a6a6a6;
}

.label-icon {
  top: 2px;
  margin-left: 6px;
  font-size: 14px;
  cursor: pointer;
}
.area-tree-select {
  margin-top: 8px;
  :deep(.ed-select) {
    display: block;
  }
  :deep(div.ed-select--dark div[data-key='customRoot'] li.is-disabled span) {
    color: white;
  }
  :deep(div[data-key='customRoot'] li.is-disabled span) {
    color: black;
  }
}

.name-edit-form {
  margin-bottom: 16px !important;

  .text {
    font-family: var(--de-custom_font, 'PingFang');
    font-size: 14px;
    font-style: normal;
    font-weight: 400;
    line-height: 22px;

    --ed-input-height: 32px;

    :deep(.ed-input__inner) {
      font-family: var(--de-custom_font, 'PingFang');
      font-size: 14px;
      font-style: normal;
      font-weight: 400;
      line-height: 22px;
    }
  }

  :deep(.ed-form-item__label) {
    color: #1f2329;

    font-family: var(--de-custom_font, 'PingFang');
    font-size: 14px;
    font-style: normal;
    font-weight: 400;
    line-height: 22px;
  }

  &.no-margin-bottom {
    margin-bottom: 0 !important;
  }
}
</style>

<style lang="less">
.ed-dropdown__popper.ed-popper.is-dark:has(.dark-dimension-quota) {
  border: none;
}
:deep(.ed-select-dropdown__item) {
  display: flex;
  align-items: center;
}
.chart-type-hide-options {
  display: none;
}

.custom_sort_dialog {
  max-height: calc(100vh - 100px);
  min-height: 152px;

  display: flex;
  flex-direction: column;
  margin: 0;
  position: absolute !important;
  top: 50%;
  left: 50%;
  transform: translate(-50%, -50%);

  .ed-dialog__body {
    flex: 1;
  }
}

.refresh-active-footer {
  height: 150px !important;
}

.refresh-area {
  width: 100%;
  padding: 0 8px;

  .no-margin-bottom {
    margin-bottom: 8px;
  }
}

.name-area {
  position: relative;
  line-height: 24px;
  height: 24px;
  font-size: 14px !important;
  overflow: hidden;
  cursor: pointer;
  input {
    position: absolute;
    left: 0;
    width: 100%;
    outline: none;
    border: 1px solid #295acc;
    border-radius: 6px;
    padding: 0 4px;
    height: 100%;
  }
}

.component-name-dark {
  input {
    position: absolute;
    left: 0;
    width: 100%;
    color: @dv-canvas-main-font-color;
    background-color: #050e21;
    outline: none;
    border: 1px solid #295acc;
    border-radius: 6px;
    padding: 0 4px;
    height: 100%;
  }
}
</style>
