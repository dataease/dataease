<script lang="ts" setup>
import ChartError from '@/views/chart/components/views/components/ChartError.vue'
import { useQueryScope } from '@/hooks/web/useQueryScope'
const queryScope = useQueryScope()
import icon_edit_outlined from '@/assets/svg/icon_edit_outlined.svg'
import icon_deleteTrash_outlined from '@/assets/svg/icon_delete-trash_outlined.svg'
import eventBus from '@/utils/eventBus'
import { isISOMobile, isMobile } from '@/utils/utils'
import { cloneDeep } from 'lodash-es'
import { ElMessage } from 'element-plus-secondary'
import { snapshotStoreWithOut } from '@/store/modules/data-visualization/snapshot'
import QueryConditionConfiguration from './QueryConditionConfiguration.vue'
import type { ComponentInfo } from '@/api/chart'
import { colorStringToHex, mixColor } from '@/utils/color'
import { DynamicTimeError, evaluateRuntimeDynamicDefault } from './dynamic-default-time'
import { normalizeFixedTimeConfig } from './fixed-time-value'
import { resolveConditionDisplayName } from './condition-display-name'
import { infoFormat, splitConditionValues } from './options'
import {
  onBeforeUnmount,
  reactive,
  ref,
  toRefs,
  unref,
  watch,
  computed,
  onMounted,
  onBeforeMount,
  CSSProperties,
  shallowRef,
  provide,
  nextTick
} from 'vue'
import { storeToRefs } from 'pinia'
import { useI18n } from '@/hooks/web/useI18n'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { comInfo } from './com-info'
import { useEmitt } from '@/hooks/web/useEmitt'
import StyleInject from './StyleInject.vue'
import { getKeyList, reRenderAll } from '@/custom-component/v-query/QueryUtils'
import { cascadeResetState } from '@/custom-component/v-query/cascade-utils'
const props = defineProps({
  view: {
    type: Object,
    default() {
      return {
        customStyle: ''
      }
    }
  },
  element: {
    type: Object,
    default() {
      return {
        id: null,
        propValue: []
      }
    }
  },
  showPosition: {
    type: String,
    required: true,
    default: ''
  },
  scale: {
    type: Number,
    required: false,
    default: 1
  }
})
const { element, view, scale } = toRefs(props)
const { t } = useI18n()
const vQueryRef = ref()
const dvMainStore = dvMainStoreWithOut()
const { curComponent, canvasViewInfo, mobileInPc, firstLoadMap, editMode } =
  storeToRefs(dvMainStore)
const canEdit = ref(false)
const queryConfig = ref()
const defaultStyle = {
  border: '',
  placeholderSize: 14,
  placeholderShow: true,
  background: '',
  text: '',
  layout: 'horizontal',
  alignActions: false,
  btnList: ['sure'],
  titleLayout: 'left',
  titleShow: false,
  titleColor: '',
  textColorShow: false,
  labelShow: true,
  title: '',
  labelColor: '#1f2329',
  fontSize: '14',
  fontWeight: '',
  fontStyle: '',
  fontSizeBtn: '14',
  fontWeightBtn: '',
  fontStyleBtn: '',
  queryConditionWidth: 227,
  nameboxSpacing: 8,
  queryConditionSpacing: 16,
  queryConditionHeight: 32,
  btnColor: '#3370ff',
  labelColorBtn: '#ffffff'
}
const customStyle = reactive({ ...defaultStyle })
const snapshotStore = snapshotStoreWithOut()
let instanceElMessage = null
let closeTime = null

const closeElMessage = requiredName => {
  if (instanceElMessage) {
    instanceElMessage.close()
  }
  instanceElMessage = ElMessage({
    message: `【${requiredName}】${t('v_query.before_querying')}`,
    type: 'error'
  })

  if (closeTime) {
    clearTimeout(closeTime)
  }
  closeTime = setTimeout(() => {
    instanceElMessage.close()
  }, 2000)
}
const btnStyle = computed(() => {
  const style = {
    color: customStyle.labelColorBtn
  } as CSSProperties
  if (customStyle.fontSizeBtn) {
    style.fontSize = customStyle.fontSizeBtn + 'px'
  }

  if (customStyle.fontWeightBtn) {
    style.fontWeight = customStyle.fontWeightBtn
  }

  if (customStyle.fontStyleBtn) {
    style.fontStyle = customStyle.fontStyleBtn
  }

  return style
})

function rgbaTo16color(color) {
  let val = color
    .replace(/rgba?\(/, '')
    .replace(/\)/, '')
    .replace(/[\s+]/g, '')
    .split(',')
  let a = parseFloat(val[3] || 1),
    r = Math.floor(a * parseInt(val[0]) + (1 - a) * 255),
    g = Math.floor(a * parseInt(val[1]) + (1 - a) * 255),
    b = Math.floor(a * parseInt(val[2]) + (1 - a) * 255)
  return (
    '#' +
    ('0' + r.toString(16)).slice(-2) +
    ('0' + g.toString(16)).slice(-2) +
    ('0' + b.toString(16)).slice(-2)
  )
}

const btnHoverStyle = computed(() => {
  let btnColor = customStyle.btnColor
  if (customStyle.btnColor.startsWith('rgb')) {
    btnColor = rgbaTo16color(customStyle.btnColor)
  }

  if (btnColor.startsWith('#')) {
    btnColor = btnColor.substr(1)
  }

  return {
    rawColor: customStyle.btnColor ?? '#3370ff',
    hoverColor: customStyle.btnColor ? mixColor('ffffff', btnColor, 15) : '#5285FF',
    activeColor: customStyle.btnColor ? mixColor('000000', btnColor, 15) : '#2B5FD9'
  }
})

const btnPrimaryColor = computed(() => {
  return btnHoverStyle.value.rawColor
})

const btnPrimaryHoverColor = computed(() => {
  return btnHoverStyle.value.hoverColor
})

const btnPrimaryActiveColor = computed(() => {
  return btnHoverStyle.value.activeColor
})

const tagColor = computed(() => {
  if (customStyle.background && !customStyle.background.toLowerCase().includes('#ffffff')) {
    return mixColor('ffffff', customStyle.background.substr(1), 15)
  }
  return '#f0f2f5'
})

const tagTextColor = computed(() => {
  if (customStyle.text) return customStyle.text
  const background = customStyle.background
  if (!background) return ''
  const hexColor = background.startsWith('#') ? background : colorStringToHex(background)
  if (!hexColor) return ''
  const raw = hexColor.slice(1)
  const hex = raw.length === 3 ? [...raw].map(char => char + char).join('') : raw.slice(0, 6)
  const r = parseInt(hex.slice(0, 2), 16)
  const g = parseInt(hex.slice(2, 4), 16)
  const b = parseInt(hex.slice(4, 6), 16)
  if ([r, g, b].some(Number.isNaN)) return ''
  return (r * 299 + g * 587 + b * 114) / 1000 < 140 ? '#ffffff' : ''
})

const btnPlainStyle = computed(() => {
  const style = {
    backgroundColor: 'transparent',
    borderColor: customStyle.btnColor,
    color: customStyle.btnColor
  } as CSSProperties
  if (customStyle.fontSizeBtn) {
    style.fontSize = customStyle.fontSizeBtn + 'px'
  }

  if (customStyle.fontWeightBtn) {
    style.fontWeight = customStyle.fontWeightBtn
  }

  if (customStyle.fontStyleBtn) {
    style.fontStyle = customStyle.fontStyleBtn
  }

  return style
})
const curComponentView = computed(() => {
  return (canvasViewInfo.value[element.value.id] || {}).customStyle
})

const { datasetFieldList } = comInfo(props.showPosition)

const setCustomStyle = val => {
  const {
    borderColor,
    btnList,
    titleLayout,
    labelColor,
    text,
    bgColor,
    layout,
    titleShow,
    titleColor,
    title,
    fontSize,
    fontWeight,
    fontStyle,
    fontSizeBtn,
    fontWeightBtn,
    fontStyleBtn,
    queryConditionWidth,
    nameboxSpacing,
    queryConditionSpacing,
    queryConditionHeight,
    labelColorBtn,
    btnColor,
    placeholderSize,
    placeholderShow,
    labelShow
  } = val
  customStyle.background = bgColor || ''
  customStyle.border = borderColor || ''
  customStyle.btnList = [...btnList]
  customStyle.layout = layout
  customStyle.alignActions = val.alignActions === true
  customStyle.placeholderShow = placeholderShow ?? true
  customStyle.placeholderSize = placeholderSize ?? 14
  nextTick(() => {
    vQueryRef.value.style.setProperty(
      '--ed-component-size',
      `${customStyle.placeholderSize + 18}px`
    )
  })
  customStyle.titleShow = titleShow
  customStyle.titleColor = titleColor
  customStyle.labelColor = labelShow ? labelColor || '' : ''
  customStyle.fontSize = labelShow ? fontSize || '14' : '14'
  customStyle.fontWeight = labelShow ? fontWeight || '' : ''
  customStyle.fontStyle = labelShow ? fontStyle || '' : ''
  customStyle.title = title
  customStyle.text = customStyle.placeholderShow ? text || '' : ''
  customStyle.titleLayout = titleLayout
  customStyle.fontSizeBtn = fontSizeBtn || '14'
  customStyle.fontWeightBtn = fontWeightBtn
  customStyle.fontStyleBtn = fontStyleBtn
  customStyle.queryConditionWidth = queryConditionWidth ?? 227
  customStyle.nameboxSpacing = nameboxSpacing ?? 8
  customStyle.queryConditionSpacing = Math.min(600, Math.max(0, queryConditionSpacing ?? 16))
  customStyle.queryConditionHeight = Math.min(100, Math.max(32, queryConditionHeight ?? 32))
  customStyle.labelColorBtn = labelColorBtn || '#ffffff'
  customStyle.labelShow = labelShow ?? true
  customStyle.btnColor = btnColor || '#3370ff'
}

watch(
  () => view.value,
  val => {
    if (!val?.customStyle?.component) return
    setCustomStyle(val?.customStyle?.component)
  },
  {
    deep: true,
    immediate: true
  }
)

watch(
  () => curComponentView.value,
  val => {
    if (!val?.component) return
    setCustomStyle(val?.component)
  },
  {
    deep: true,
    immediate: true
  }
)
const list = ref([])
let oldList = []
let isResetData = false
const getConditionDisplayName = (condition, conditionList = list.value) => {
  return resolveConditionDisplayName(condition, conditionList, t('v_query.unnamed'))
}
watch(
  () => props.element.propValue,
  value => {
    const conditions = Array.isArray(value) ? value : []
    conditions.forEach(normalizeFixedTimeConfig)
    list.value = [...conditions]
    if (isResetData) {
      isResetData = false
      return
    }
    oldList = cloneDeep(conditions)
  },
  {
    immediate: true
  }
)
const onComponentClick = () => {
  if (curComponent.value.id !== element.value.id) {
    canEdit.value = false
  }
}

const { emitter } = useEmitt()
const unMountSelect = shallowRef([])
// Dynamic defaults are resolved when the query component is actually rendered: a
// canvas load alone does not trigger the chart first-load path that resolves them.
const initializeDynamicTimeDefaults = () => {
  if (view.value?.configError) return
  const baseline = new Date()
  ;(element.value.propValue || []).forEach(next => {
    if (
      !next.defaultValueCheck ||
      ![1, 7].includes(+next.displayType) ||
      next.timeType !== 'dynamic'
    )
      return
    try {
      const value = evaluateRuntimeDynamicDefault(next, baseline)
      next.defaultValue = value
      next.selectValue = Array.isArray(value) ? [...value] : value
    } catch {
      // Legacy or invalid rules keep the saved value instead of breaking the canvas.
    }
  })
}
onBeforeMount(() => {
  initializeDynamicTimeDefaults()
  unMountSelect.value = list.value.map(ele => ele.id)
  ;(props.element.cascade || []).forEach(ele => {
    ele.forEach(item => {
      item.currentSelectValue = item.selectValue
    })
  })
})

const releaseSelect = id => {
  unMountSelect.value = unMountSelect.value.filter(ele => ele !== id)
}

const fillRequireVal = arr => {
  const conditionList = element.value.propValue
  if (!Array.isArray(conditionList)) return
  conditionList.forEach(next => {
    if (arr.some(itx => next.checkedFields.includes(itx)) && next.required) {
      if (next.displayType === '8') {
        const {
          conditionValueF,
          conditionValueS,
          conditionType,
          conditionSeparatorType,
          conditionSeparatorCustom
        } = next
        if (
          conditionType === 3 &&
          !splitConditionValues(conditionValueF, conditionSeparatorType, conditionSeparatorCustom)
            .length
        ) {
          next.conditionValueF = next.defaultConditionValueF
        } else if (conditionType === 0 && conditionValueF === '') {
          next.conditionValueF = next.defaultConditionValueF
        } else if (conditionType !== 3) {
          if (conditionValueF === '') {
            next.conditionValueF = next.defaultConditionValueF
          }
          if (conditionValueS === '') {
            next.conditionValueS = next.defaultConditionValueS
          }
        }
      } else if (next.displayType === '22') {
        if (next.numValueStart !== 0 && !next.numValueStart) {
          next.numValueStart = next.defaultNumValueStart
        }

        if (next.numValueEnd !== 0 && !next.numValueEnd) {
          next.numValueEnd = next.defaultNumValueEnd
        }
      } else if (
        (Array.isArray(next.selectValue) && !next.selectValue.length) ||
        (next.selectValue !== 0 && !next.selectValue)
      ) {
        if (
          next.optionValueSource === 1 &&
          (next.defaultMapValue?.length || next.displayId) &&
          ![1, 7].includes(+next.displayType)
        ) {
          next.mapValue = next.defaultMapValue
          next.selectValue = next.multiple ? next.defaultMapValue : next.defaultMapValue[0]
        } else {
          next.selectValue = next.defaultValue
        }
      }
    }
  })
}
const queryDataForId = id => {
  let requiredName = ''
  let numName = ''
  const conditionList = element.value.propValue || []
  const resolveName = condition => getConditionDisplayName(condition, conditionList)
  const emitterList = conditionList
    .filter(ele => ele.id === id)
    .reduce((pre, next) => {
      if (next.required) {
        if (!next.defaultValueCheck) {
          requiredName = resolveName(next)
        }

        if (next.displayType === '8') {
          const {
            conditionValueF,
            conditionValueS,
            conditionType,
            conditionSeparatorType,
            conditionSeparatorCustom
          } = next
          if (conditionType === 3) {
            requiredName = splitConditionValues(
              conditionValueF,
              conditionSeparatorType,
              conditionSeparatorCustom
            ).length
              ? ''
              : resolveName(next)
          } else if (conditionType === 0) {
            requiredName = conditionValueF === '' ? resolveName(next) : ''
          } else {
            requiredName =
              [conditionValueF || '', conditionValueS || ''].filter(ele => ele !== '').length < 2
                ? resolveName(next)
                : ''
          }
        } else if (next.displayType === '22') {
          if (
            (next.numValueStart !== 0 && !next.numValueStart) ||
            (next.numValueEnd !== 0 && !next.numValueEnd)
          ) {
            requiredName = resolveName(next)
          }
        } else if (
          (Array.isArray(next.selectValue) && !next.selectValue.length) ||
          (next.selectValue !== 0 && !next.selectValue)
        ) {
          requiredName = resolveName(next)
        }
      }

      if (next.displayType === '22') {
        if (
          !isNaN(next.numValueEnd) &&
          !isNaN(next.numValueStart) &&
          next.numValueEnd < next.numValueStart
        ) {
          numName = resolveName(next)
        }
        if (
          [next.numValueEnd, next.numValueStart].filter(itx => ![null, undefined, ''].includes(itx))
            .length === 1
        ) {
          requiredName = resolveName(next)
        }
      }

      const keyList = getKeyList(next)
      pre = [...new Set([...keyList, ...pre])]
      return pre
    }, [])
  if (!!requiredName) {
    closeElMessage(requiredName)
    return
  }
  if (!!numName) {
    ElMessage.error(`【${numName}】${t('v_query.the_minimum_value')}`)
    return
  }
  if (!emitterList.length) return
  if (!(dvMainStore.mobileInPc && !isMobile())) {
    dvMainStore.setFirstLoadMap([...new Set([...emitterList, ...firstLoadMap.value])])
  }
  fillRequireVal(emitterList)
  emitterList.forEach(ele => {
    queryScope?.loadedCharts.add(ele)
    emitter.emit(`query-data-${ele}`, { scopeId: queryScope?.scopeId })
  })
}
const getQueryConditionWidth = () => {
  return customStyle.queryConditionWidth
}

const getCascadeList = () => {
  const { propValue, cascade = [] } = props.element
  const conditionList = Array.isArray(propValue) ? propValue : []
  const defaultValueFirstItemMap = conditionList.reduce((pre, next) => {
    pre[next.id] = next.defaultValueFirstItem
    return pre
  }, {})
  cascade.forEach(itx => {
    itx.forEach(ele => {
      ele.defaultValueFirstItem = defaultValueFirstItemMap[ele.datasetId.split('--')[1]]
    })
  })
  return cascade
}

const getPlaceholder = computed(() => {
  return {
    placeholderShow: customStyle.placeholderShow
  }
})

const isConfirmSearch = (id, disabledFirstItem = false) => {
  if (componentWithSure.value && !disabledFirstItem) return
  queryDataForId(id)
}

const isConfirmSearchNoRequiredName = id => {
  if (componentWithSure.value) return
  let requiredName = ''
  let numName = ''
  const conditionList = element.value.propValue || []
  const resolveName = condition => getConditionDisplayName(condition, conditionList)
  const emitterList = conditionList
    .filter(ele => ele.id === id)
    .reduce((pre, next) => {
      if (next.displayType === '22') {
        if (
          !isNaN(next.numValueEnd) &&
          !isNaN(next.numValueStart) &&
          next.numValueEnd < next.numValueStart
        ) {
          numName = resolveName(next)
        }
        if (
          [next.numValueEnd, next.numValueStart].filter(itx => ![null, undefined, ''].includes(itx))
            .length === 1
        ) {
          requiredName = resolveName(next)
        }
      }

      const keyList = getKeyList(next)
      pre = [...new Set([...keyList, ...pre])]
      return pre
    }, [])
  if (!!requiredName) {
    closeElMessage(requiredName)
    return
  }
  if (!!numName) {
    ElMessage.error(`【${numName}】${t('v_query.the_minimum_value')}`)
    return
  }
  if (!emitterList.length) return
  if (!(dvMainStore.mobileInPc && !isMobile())) {
    dvMainStore.setFirstLoadMap([...new Set([...emitterList, ...firstLoadMap.value])])
  }
  fillRequireVal(emitterList)
  emitterList.forEach(ele => {
    queryScope?.loadedCharts.add(ele)
    emitter.emit(`query-data-${ele}`, { scopeId: queryScope?.scopeId })
  })
}

provide('is-confirm-search', isConfirmSearch)
provide('unmount-select', unMountSelect)
provide('release-unmount-select', releaseSelect)
provide('query-data-for-id', queryDataForId)
provide('query-data-for-id-tree', isConfirmSearchNoRequiredName)
provide('com-width', getQueryConditionWidth)
provide('cascade-list', getCascadeList)
provide('placeholder', getPlaceholder)

onBeforeUnmount(() => {
  if (instanceElMessage) {
    instanceElMessage.close()
  }
  if (closeTime) {
    clearTimeout(closeTime)
  }
  emitter.off(`addQueryCriteria${element.value.id}`)
  emitter.off(`editQueryCriteria${element.value.id}`)
  emitter.off(`updateQueryCriteria${element.value.id}`)
  eventBus.off('componentClick', onComponentClick)
})

const updateQueryCriteria = () => {
  if (dvMainStore.mobileInPc && !isMobile()) return
  Array.isArray(element.value.propValue) &&
    element.value.propValue?.forEach(ele => {
      if (ele.auto) {
        const componentInfo = {
          datasetId: ele.dataset.id,
          id: ele.field.id,
          chartId: ele.field.chartId
        }
        const checkedFields = []
        const checkedFieldsMap = {}
        datasetFieldList.value.forEach(ele => {
          if (
            ele.tableId === componentInfo.datasetId &&
            (!componentInfo.chartId || String(ele.id) === String(componentInfo.chartId))
          ) {
            checkedFields.push(ele.id)
            checkedFieldsMap[ele.id] = componentInfo.id
          }
        })
        ele.checkedFields = checkedFields
        ele.checkedFieldsMap = checkedFieldsMap
      } else {
        if (
          !ele.dataset.id ||
          !!ele.parameters.length ||
          ele.optionValueSource !== 1 ||
          ![0, 2, 5].includes(+ele.displayType)
        )
          return
        const checkedFields = datasetFieldList.value.map(itx => itx.id)
        ele.checkedFields.forEach(itx => {
          if (!checkedFields.includes(itx)) {
            ele.checkedFieldsMap[itx] = ''
          }
        })
        ele.checkedFields = ele.checkedFields.filter(itx => checkedFields.includes(itx))
      }
    })
}

onMounted(() => {
  // 查询组件也由画布配置加载，损坏时不注册或触发查询
  if (view.value?.configError) return
  emitter.on(`addQueryCriteria${element.value.id}`, addCriteriaConfigOut)
  emitter.on(`editQueryCriteria${element.value.id}`, editQueryCriteria)
  emitter.on(`updateQueryCriteria${element.value.id}`, updateQueryCriteria)
  updateQueryCriteria()

  if (dvMainStore.mobileInPc && !isMobile()) {
    queryData()
  }
})

const dragover = () => {
  // do
}

const drop = e => {
  const componentInfoArr: ComponentInfo[] = JSON.parse(e.dataTransfer.getData('dimension') || '{}')
  componentInfoArr.forEach(componentInfo => {
    const checkedFields = []
    const checkedFieldsMap = {}
    datasetFieldList.value.forEach(ele => {
      if (
        ele.tableId === componentInfo.datasetId &&
        (!componentInfo.chartId || String(ele.id) === String(componentInfo.chartId))
      ) {
        checkedFields.push(ele.id)
        checkedFieldsMap[ele.id] = componentInfo.id
      }
    })
    // URL 字段类型换成文本字段类型
    const displayType = componentInfo.deType === 7 ? 0 : `${componentInfo.deType}`
    list.value.push({
      ...infoFormat(componentInfo),
      auto: true,
      optionValueSource: 1,
      checkedFields,
      checkedFieldsMap,
      displayType
    })
  })
  element.value.propValue = [...list.value]
  snapshotStore.recordSnapshotCache('drop')
}

const editeQueryConfig = (queryId: string) => {
  queryConfig.value.setCondition(queryId)
}

const editQueryCriteria = () => {
  if (!list.value.length) {
    addCriteriaConfigOut()
    return
  }
  editeQueryConfig(list.value[0].id)
}

const addCriteriaConfigOut = () => {
  queryConfig.value.setConditionOut()
}

const delQueryConfig = index => {
  const com = cloneDeep(unref(list))
  list.value.splice(index, 1)
  element.value.propValue = [...list.value]
  snapshotStore.recordSnapshotCache('delQueryConfig')
  reRenderAll(com, cloneDeep(unref(list)), queryScope?.scopeId)
}

const resetData = () => {
  const previous = cloneDeep(element.value.propValue)
  isResetData = true
  element.value.propValue = []
  nextTick(() => {
    element.value.propValue = cloneDeep(oldList)
    cascadeResetState.value = true
    try {
      const dynamicDefaults = new Map()
      const baseline = new Date()
      for (const next of element.value.propValue || []) {
        if (
          next.defaultValueCheck &&
          [1, 7].includes(+next.displayType) &&
          next.timeType === 'dynamic'
        ) {
          dynamicDefaults.set(next, evaluateRuntimeDynamicDefault(next, baseline))
        }
      }
      ;(element.value.propValue || []).reduce((pre, next) => {
        next.conditionValueF = next.defaultConditionValueF
        next.conditionValueOperatorF = next.defaultConditionValueOperatorF
        next.conditionValueS = next.defaultConditionValueS
        next.conditionValueOperatorS = next.defaultConditionValueOperatorS

        if (next.displayType === '22') {
          next.numValueEnd = next.defaultNumValueEnd
          next.numValueStart = next.defaultNumValueStart
        }

        if (!next.defaultValueCheck) {
          next.defaultValue = next.multiple || +next.displayType === 7 ? [] : undefined
        }
        next.selectValue = Array.isArray(next.defaultValue)
          ? [...next.defaultValue]
          : next.defaultValue
        if (next.optionValueSource === 1 && next.defaultMapValue?.length) {
          next.mapValue = Array.isArray(next.defaultMapValue)
            ? [...next.defaultMapValue]
            : next.defaultMapValue
        }

        if (
          next.defaultValueCheck &&
          [1, 7].includes(+next.displayType) &&
          next.timeType === 'dynamic'
        ) {
          const value = dynamicDefaults.get(next)
          next.defaultValue = value
          next.selectValue = Array.isArray(value) ? [...value] : value
        }

        ;(props.element.cascade || []).forEach(ele => {
          ele.forEach(item => {
            const comId = item.datasetId.split('--')[1]
            if (next.id === comId) {
              item.currentSelectValue = Array.isArray(next.selectValue)
                ? next.selectValue
                : [next.selectValue].filter(itx => ![null, undefined].includes(itx))
              useEmitt().emitter.emit(`${item.datasetId.split('--')[1]}-select`)
            }
          })
        })
        const keyList = getKeyList(next)
        pre = [...new Set([...keyList, ...pre])]
        return pre
      }, [])
    } catch (error) {
      element.value.propValue = previous
      isResetData = false
      if (!(error instanceof DynamicTimeError)) throw error
      ElMessage.error({ message: t(error.key), grouping: true })
      return
    } finally {
      cascadeResetState.value = false
    }
    !componentWithSure.value && queryData()
  })
}

const clearData = () => {
  ;(props.element.cascade || []).forEach(ele => {
    ele.forEach(item => {
      if (item.currentSelectValue?.length) {
        useEmitt().emitter.emit(`${item.datasetId.split('--')[1]}-select`)
        item.currentSelectValue = []
      }
    })
  })
  ;(list.value || []).reduce((pre, next) => {
    if (!next.visible) {
      return pre
    }
    next.selectValue = next.multiple || +next.displayType === 7 ? [] : undefined
    if (next.optionValueSource === 1 && next.defaultMapValue?.length) {
      next.mapValue = next.multiple ? [] : undefined
    }
    next.conditionValueF = ''
    next.conditionValueS = ''

    if (next.displayType === '22') {
      next.numValueEnd = undefined
      next.numValueStart = undefined
    }
    const keyList = getKeyList(next)
    pre = [...new Set([...keyList, ...pre])]
    return pre
  }, [])
  !componentWithSure.value && queryData()
}
const listVisible = computed(() => {
  return list.value.filter(itx => itx.visible)
})

const componentWithSure = computed(() => {
  return customStyle.btnList.includes('sure')
})

watch(
  () => componentWithSure.value,
  (val, oldVal) => {
    if (!val && oldVal) {
      queryData()
    }
  },
  {
    immediate: false
  }
)

const boxWidth = computed(() => {
  return `${customStyle.placeholderSize}px`
})

const boxHeight = computed(() => {
  return `${customStyle.queryConditionHeight || 32}px`
})

const queryData = () => {
  if (view.value?.configError) return
  let requiredName = ''
  let numName = ''
  const conditionList = element.value.propValue || []
  const resolveName = condition => getConditionDisplayName(condition, conditionList)
  const emitterList = conditionList.reduce((pre, next) => {
    if (next.required) {
      if (!next.defaultValueCheck) {
        requiredName = resolveName(next)
      }

      if (next.displayType === '8') {
        const {
          conditionValueF,
          conditionValueS,
          conditionType,
          conditionSeparatorType,
          conditionSeparatorCustom
        } = next
        if (conditionType === 3) {
          requiredName = splitConditionValues(
            conditionValueF,
            conditionSeparatorType,
            conditionSeparatorCustom
          ).length
            ? ''
            : resolveName(next)
        } else if (conditionType === 0) {
          requiredName = conditionValueF === '' ? resolveName(next) : ''
        } else {
          requiredName =
            [conditionValueF || '', conditionValueS || ''].filter(ele => ele !== '').length < 2
              ? resolveName(next)
              : ''
        }
      } else if (next.displayType === '22') {
        if (
          (next.numValueEnd !== 0 && !next.numValueEnd) ||
          (next.numValueStart !== 0 && !next.numValueStart)
        ) {
          requiredName = resolveName(next)
        }
      } else if (
        (Array.isArray(next.selectValue) && !next.selectValue.length) ||
        (next.selectValue !== 0 && !next.selectValue)
      ) {
        requiredName = resolveName(next)
      }
    }

    if (next.displayType === '22') {
      if (
        !isNaN(next.numValueEnd) &&
        !isNaN(next.numValueStart) &&
        next.numValueEnd < next.numValueStart
      ) {
        numName = resolveName(next)
      }
      if (
        [next.numValueEnd, next.numValueStart].filter(itx => ![null, undefined, ''].includes(itx))
          .length === 1
      ) {
        requiredName = resolveName(next)
      }
    }
    const keyList = getKeyList(next)
    pre = [...new Set([...keyList, ...pre])]
    return pre
  }, [])
  if (!!requiredName) {
    closeElMessage(requiredName)
    return
  }

  if (!!numName) {
    ElMessage.error(`【${numName}】${t('v_query.the_minimum_value')}`)
    return
  }
  if (!emitterList.length) return
  if (!(dvMainStore.mobileInPc && !isMobile())) {
    dvMainStore.setFirstLoadMap([...new Set([...emitterList, ...firstLoadMap.value])])
  }
  emitterList.forEach(ele => {
    queryScope?.loadedCharts.add(ele)
    emitter.emit(`query-data-${ele}`, { scopeId: queryScope?.scopeId })
  })
}
const titleStyle = computed(() => {
  return {
    textAlign: customStyle.titleLayout || 'left',
    color: customStyle.titleColor || '#1f2329'
  } as CSSProperties
})

const labelStyle = computed(() => {
  const style = {
    fontSize: customStyle.fontSize + 'px',
    lineHeight: +customStyle.fontSize + 8 + 'px'
  } as CSSProperties
  if (customStyle.fontWeight) {
    style.fontWeight = customStyle.fontWeight
  }

  if (customStyle.fontStyle) {
    style.fontStyle = customStyle.fontStyle
  }

  if (customStyle.labelColor) {
    style.color = customStyle.labelColor
  }
  return style
})

const comLayout = computed(() => {
  return customStyle.labelShow ? customStyle.layout : 'horizontal'
})

const paddingTop = computed<CSSProperties>(() => {
  return {
    paddingTop: comLayout.value !== 'horizontal' ? customStyle.nameboxSpacing + 22 + 'px' : '0'
  }
})

const marginRight = computed<CSSProperties>(() => {
  return {
    marginRight: comLayout.value === 'horizontal' ? customStyle.nameboxSpacing + 'px' : '8px'
  }
})

const autoStyle = computed(() => {
  if (isISOMobile()) {
    return {
      position: 'absolute',
      height: 100 / scale.value + '%!important',
      width: 100 / scale.value + '%!important',
      left: 50 * (1 - 1 / scale.value) + '%', // 放大余量 除以 2
      top: 50 * (1 - 1 / scale.value) + '%', // 放大余量 除以 2
      transform: 'scale(' + scale.value + ') translateZ(0)'
    } as CSSProperties
  } else {
    return { zoom: scale.value }
  }
})
</script>

<template>
  <chart-error v-if="view?.configError" :err-msg="view.configError" />
  <div
    v-else
    class="v-query-container"
    :class="{ 'custom-tag-text': !!tagTextColor }"
    ref="vQueryRef"
    :style="autoStyle"
    @keydown.stop
    @keyup.stop
  >
    <p v-if="customStyle.titleShow" class="title" :style="titleStyle">
      {{ customStyle.title }}
    </p>
    <div
      :class="[
        'v-query',
        comLayout,
        {
          'title-show': customStyle.titleShow && !!customStyle.title,
          'align-actions': customStyle.alignActions
        }
      ]"
      @dragover.prevent.stop="dragover"
      @drop.prevent.stop="drop"
    >
      <div v-if="!listVisible.length" class="no-list-label flex-align-center">
        <div class="container flex-align-center">
          {{ t('v_query.here_or_click') }}
          <el-button
            :disabled="showPosition === 'preview' || mobileInPc"
            @click="addCriteriaConfigOut"
            style="font-family: inherit"
            text
          >
            {{ t('v_query.add_query_condition') }}
          </el-button>
        </div>
      </div>
      <div class="query-fields-container">
        <div
          class="query-item"
          :style="{ marginRight: `${customStyle.queryConditionSpacing}px` }"
          :key="ele.id"
          v-for="(ele, index) in listVisible"
        >
          <div class="query-field" :style="paddingTop">
            <div class="label" :style="marginRight">
              <div class="label-wrapper" v-show="customStyle.labelShow">
                <div class="label-wrapper-text" :style="labelStyle">
                  <el-tooltip
                    popper-class="label-wrapper-text_tooltip"
                    effect="dark"
                    :content="ele.name"
                    :show-arrow="false"
                    placement="top-start"
                  >
                    {{ ele.name }}
                  </el-tooltip>
                </div>
                <span v-if="ele.required" class="required">*</span>
              </div>
              <div
                class="label-wrapper-tooltip"
                v-if="
                  !['preview', 'edit-preview'].includes(showPosition) &&
                  !dvMainStore.mobileInPc &&
                  editMode === 'edit'
                "
              >
                <el-tooltip
                  effect="dark"
                  :content="t('v_query.set_filter_condition')"
                  placement="top"
                >
                  <el-icon @click="editeQueryConfig(ele.id)">
                    <Icon name="icon_edit_outlined"><icon_edit_outlined class="svg-icon" /></Icon>
                  </el-icon>
                </el-tooltip>
                <el-tooltip effect="dark" :content="t('v_query.delete_condition')" placement="top">
                  <el-icon style="margin-left: 8px" @click="delQueryConfig(index)">
                    <Icon name="icon_delete-trash_outlined"
                      ><icon_deleteTrash_outlined class="svg-icon"
                    /></Icon>
                  </el-icon>
                </el-tooltip>
              </div>
            </div>
            <div class="query-select">
              <StyleInject
                v-if="customStyle.queryConditionWidth !== 0"
                :customStyle="customStyle"
                :config="ele"
              ></StyleInject>
            </div>
          </div>
        </div>
        <div class="query-button" v-if="!!listVisible.length">
          <el-button
            @click.stop="clearData"
            :style="btnPlainStyle"
            v-if="customStyle.btnList.includes('clear')"
            plain
          >
            {{ t('commons.clear') }}
          </el-button>
          <el-button
            @click.stop="resetData"
            :style="btnPlainStyle"
            v-if="customStyle.btnList.includes('reset')"
            plain
          >
            {{ t('chart.reset') }}
          </el-button>
          <el-button
            @click.stop="queryData"
            style="margin-right: 7px"
            :style="btnStyle"
            v-if="componentWithSure"
            type="primary"
          >
            {{ t('commons.adv_search.search') }}
          </el-button>
        </div>
      </div>
    </div>
  </div>
  <Teleport to="body">
    <QueryConditionConfiguration
      :query-element="element"
      @queryData="queryData"
      ref="queryConfig"
      @reRenderAll="reRenderAll"
    ></QueryConditionConfiguration>
  </Teleport>
</template>

<style lang="less" scoped>
.v-query-container {
  width: 100%;
  height: 100%;
  overflow: auto;
  position: relative;
  --ed-font-size-base: v-bind(boxWidth);

  :deep(.ed-select-v2 .ed-select-v2__selection .ed-tag),
  :deep(.select-trigger .ed-select__tags .ed-tag) {
    background-color: v-bind(tagColor);
  }

  :deep(.ed-input),
  :deep(.ed-date-editor) {
    --ed-input-height: v-bind(boxHeight);
  }

  :deep(.ed-select__wrapper),
  :deep(.text-search-select .ed-input__wrapper),
  :deep(.text-search-select .ed-select__wrapper) {
    height: v-bind(boxHeight);
    /* clip the value when its font size exceeds the configured height */
    overflow: hidden;
  }

  /* element-plus hardcodes line-height/height at 24px, which clips the custom font size */
  :deep(.ed-select__input),
  :deep(.ed-select__placeholder) {
    height: auto;
    line-height: normal;
  }

  .ed-button--primary {
    --ed-button-bg-color: v-bind(btnHoverStyle.rawColor);
    --ed-button-border-color: v-bind(btnHoverStyle.rawColor);
    --ed-button-hover-border-color: v-bind(btnHoverStyle.hoverColor);
    --ed-button-hover-bg-color: v-bind(btnHoverStyle.hoverColor);
    background-color: v-bind(btnPrimaryColor);
  }

  .ed-button--primary.ed-button--primary.ed-button--primary:hover,
  .ed-button--primary.ed-button--primary.ed-button--primary:focus {
    background-color: v-bind(btnPrimaryHoverColor);
  }

  .ed-button--primary.ed-button--primary.ed-button--primary:active {
    background-color: v-bind(btnPrimaryActiveColor);
    border-color: v-bind(btnPrimaryHoverColor);
  }

  :deep(.ed-tag) {
    --ed-tag-font-size: v-bind(boxWidth);
  }

  &.custom-tag-text {
    :deep(.ed-select__selection .ed-tag) {
      --ed-tag-text-color: v-bind(tagTextColor) !important;
    }

    :deep(.ed-select__selection .ed-tag .ed-tag__content),
    :deep(.ed-select__selection .ed-tag .ed-tag__close),
    :deep(.ed-select__selection .ed-tag .ed-select__tags-text) {
      color: v-bind(tagTextColor) !important;
    }
  }

  :deep(.ed-select-v2),
  :deep(.ed-select__wrapper) {
    font-size: v-bind(boxWidth);
  }

  .no-list-label {
    width: 100%;
    position: absolute;
    top: 50%;
    left: 50%;
    transform: translate(-50%, -50%);
    z-index: 0;
    .container {
      width: 100%;
      justify-content: center;
      color: #646a73;
      text-align: center;
      font-size: 16px;
      font-style: normal;
      font-weight: 400;
      line-height: 24px;
      .ed-button {
        font-size: 16px;
        font-style: normal;
        font-weight: 400;
        line-height: 24px;
      }
    }
  }
  .title {
    color: #1f2329;
    font-feature-settings: 'clig' off, 'liga' off;
    font-size: 14px;
    font-style: normal;
    font-weight: 500;
    line-height: 22px;
    letter-spacing: -0.1px;
  }
}
.v-query {
  width: 100%;
  height: 100%;
  line-height: 1.5;
  color: rgba(0, 0, 0, 0.87);
  align-items: center;
  position: relative;
  display: flex;
  margin: auto 0;
  padding: 16px 4px 4px 4px;
  .query-fields-container {
    display: flex;
    flex-wrap: wrap;
    width: 100%;
    height: 100%;
  }
  .query-item {
    position: relative;
    line-height: 28px;
    margin: 5px 16px 5px 0;
    max-width: 100%;
    min-width: 60px;
    .query-field {
      position: relative;
      .label {
        display: flex;
        overflow: hidden;
        color: #1f2329;

        .label-wrapper {
          visibility: visible;
          pointer-events: auto;
          cursor: auto;
          line-height: 16px;
          color: #575757;
          box-sizing: border-box;
          margin: 0;
          padding: 0;
          display: flex;
          flex: 1 1 0;
          overflow: hidden;
        }
        .label-wrapper-text {
          position: relative;
          cursor: pointer;
          flex: 0 1 auto;
          max-width: 100%;
          overflow: hidden;
          text-overflow: ellipsis;
          white-space: nowrap;
          color: #1f2329;
          font-size: 14px;
          font-style: normal;
          font-weight: 400;
          line-height: 22px;
        }

        .required {
          font-size: 14px;
          color: #f54a45;
          margin-left: 3px;
          line-height: 22px;
        }
        .label-wrapper-tooltip {
          align-items: center;
          background: #fff;
          border-radius: 2px;
          font-size: 16px;
          display: none;
          flex: 0 0 auto;
          height: 16px;
          line-height: 16px;
          color: #575757;
          white-space: nowrap;
        }
      }

      .query-select {
        display: flex;
        flex-wrap: wrap;
        line-height: 28px;
        position: relative;

        :deep(.ed-date-editor) {
          .ed-input__wrapper {
            width: 100%;
          }
        }
      }
    }
  }
  .query-button {
    align-self: flex-end;
    line-height: 40px;
    margin: auto 0 5px auto;
    z-index: 0;
  }

  &.title-show {
    height: calc(100% - 22px);
  }

  &.vertical {
    .query-fields-container {
      .query-field {
        padding-top: 30px;

        &:hover {
          .label-wrapper-tooltip {
            display: inline-flex !important;
            cursor: pointer;
            padding: 4px 8px;
            height: 26px;
            width: 58px;
            border-radius: 6px;
            border: 1px solid #dee0e3;
            background: #fff;
            box-shadow: 0px 4px 8px 0px rgba(31, 35, 41, 0.1);
          }
        }
        .label {
          align-items: center;
          height: 16px;
          left: 0;
          line-height: 16px;
          max-width: 100%;
          position: absolute;
          right: 0;
          top: 0;
          overflow: visible;
        }
      }
    }
  }

  &.horizontal {
    line-height: 1.5;
    color: rgba(0, 0, 0, 0.87);
    align-items: center;
    display: flex;
    margin: auto 0;
    // Opt in on generated pages. Keep controls on the same baseline when the
    // dashboard scales or the last row wraps, without changing existing filters.
    &.align-actions {
      padding-block: 0;
      .query-fields-container {
        height: auto;
        margin-block: auto;
        align-items: center;
      }
      .query-item {
        margin-block: 3px;
      }
      .query-button {
        display: flex;
        align-items: center;
        align-self: center;
        margin-block: 3px;
      }
    }
    .query-fields-container {
      align-items: flex-start;

      .query-field {
        align-items: center;
        display: flex;
        .label {
          visibility: visible;
          pointer-events: auto;
          cursor: auto;
          line-height: 28px;
          box-sizing: border-box;
          flex: 0 0 auto;
          margin-right: 8px;

          .label-wrapper {
            max-width: 200px;
          }
          .label-wrapper-tooltip {
            position: absolute;
            right: 0;
            top: -21px;
            z-index: 11;
            padding: 4px 8px;
            height: 26px;
            width: 58px;
            border-radius: 6px;
            border: 1px solid #dee0e3;
            background: #fff;
            box-shadow: 0px 4px 8px 0px rgba(31, 35, 41, 0.1);
          }
        }
        &:hover {
          .label-wrapper-tooltip {
            display: block;
            cursor: pointer;
          }
        }
      }
    }
  }
}
</style>
<style lang="less">
.label-wrapper-text_tooltip {
  max-width: 200px;
  white-space: wrap;
}
.load-select {
  .ed-select-dropdown__list {
    & > div {
      &:nth-child(1) {
        .ed-radio__inner::after {
          display: none !important;
        }
      }
    }
  }
  .ed-select-dropdown {
    &:nth-child(1) {
      .ed-checkbox__inner::after {
        display: none !important;
      }
    }
  }
}
</style>
