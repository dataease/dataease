<script lang="ts" setup>
import {
  ref,
  toRefs,
  PropType,
  onBeforeMount,
  onMounted,
  shallowRef,
  watch,
  nextTick,
  computed,
  inject,
  onBeforeUnmount,
  onUnmounted,
  defineAsyncComponent,
  Ref
} from 'vue'
import { enumValueObj, type EnumValue, getEnumValue } from '@/api/dataset'
import { cloneDeep, debounce, isEqual } from 'lodash-es'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import Flat from './Flat.vue'
import eventBus from '@/utils/eventBus'
import { useEmitt } from '@/hooks/web/useEmitt'
import { useI18n } from '@/hooks/web/useI18n'
import { colorStringToHex } from '@/utils/color'
import { isMobile } from '@/utils/utils'
import { mixColor } from '@/utils/color'
import { isCascadeParentCleared, isEmptyCascadeValue, cascadeResetState } from './cascade-utils'
import { ElMessage } from 'element-plus-secondary'
import { filterValueEquals } from '@/utils/componentUtils'
import { useLatestQuery } from '@/hooks/web/useQueryScope'
import { createCandidateLoader } from './candidate-loader'

interface SelectConfig {
  selectValue: any
  required: false
  defaultMapValue: any
  mapValue: any
  displayFormat?: number
  defaultValue: any
  checkedFieldsMap: object
  displayType: string
  showEmpty: boolean
  id: string
  sortList?: string[]
  queryConditionWidth: number
  placeholder: string
  resultMode: number
  displayId: string
  defaultValueFirstItem: boolean
  sort: string
  sortId: string
  checkedFields: string[]
  dataset: {
    id: string
  }
  field: {
    id: string
  }
  optionValueSource: number
  defaultValueCheck: boolean
  multiple: boolean
  valueSource: {
    label: string
    value: string
  }[]
  optionFilter: []
}

const { t } = useI18n()
const dvMainStore = dvMainStoreWithOut()
const props = defineProps({
  config: {
    type: Object as PropType<SelectConfig>,
    default: () => {
      return {
        selectValue: '',
        required: false,
        displayFormat: 0,
        queryConditionWidth: 0,
        resultMode: 0,
        defaultValue: '',
        displayType: '',
        defaultValueCheck: false,
        optionValueSource: 0,
        multiple: false,
        checkedFieldsMap: {},
        optionFilter: []
      }
    }
  },
  isConfig: {
    type: Boolean,
    default: false
  }
})
const { config } = toRefs(props)
let enumValueArr = []
const selectValue = ref()
const loading = ref(false)
const multiple = ref(false)
const options = shallowRef([])
const unMountSelect: Ref = inject('unmount-select')
const placeholder: Ref = inject('placeholder')
const releaseSelect = inject('release-unmount-select', Function, true)
const queryDataForId = inject('query-data-for-id', Function, true)
const isConfirmSearch = inject('is-confirm-search', Function, true)
const queryConditionWidth = inject('com-width', Function, true)
const cascadeList = inject('cascade-list', Function, true)
const setCascadeDefault = inject('set-cascade-default', Function, true)
const customStyle: any = inject('$custom-style-filter')

const placeholderText = computed(() => {
  if (placeholder?.value?.placeholderShow) {
    return ['', undefined].includes(props.config.placeholder) ? ' ' : props.config.placeholder
  }
  return ' '
})

const isMobileDataV = computed(() => {
  return dvMainStore.dvInfo.type === 'dataV' && isMobile()
})

const VanPopupSelect = defineAsyncComponent(() => import('./VanPopupSelect.vue'))

const cascade = computed(() => {
  return cascadeList() || []
})
let time: ReturnType<typeof setTimeout>
const optionsQuery = useLatestQuery('options')
const candidateLoader = createCandidateLoader(optionsQuery, loading)
let disposed = false
const invalidateOptionsRequest = () => {
  candidateLoader.invalidate()
  clearTimeout(time)
}
const disabledFirstItem = computed(() => {
  const { defaultValueFirstItem, optionValueSource } = props.config
  return defaultValueFirstItem && optionValueSource === 1
})
const setDefaultMapValue = arr => {
  const { displayId, field } = config.value
  if (config.value.optionValueSource !== 1) {
    return []
  }
  let defaultMapValue = {}
  let defaultValue = []
  arr.forEach(ele => {
    defaultMapValue[ele] = []
  })
  enumValueArr.forEach(ele => {
    if (defaultMapValue[ele[displayId || field?.id]]) {
      defaultMapValue[ele[displayId || field?.id]].push(ele[field?.id])
    }
  })
  Object.values(defaultMapValue).forEach(ele => {
    defaultValue = [...new Set([...defaultValue, ...(ele as unknown as string[])])]
  })
  return defaultValue
}

onUnmounted(() => {
  clearTimeout(time)
  enumValueArr = []
})

const setCascadeValueBack = val => {
  cascade.value.forEach(ele => {
    ele.forEach(item => {
      if (item.datasetId.split('--')[1] === config.value.id) {
        if (props.isConfig) {
          item.selectValue = Array.isArray(val) ? [...val] : val
        }
        item.currentSelectValue = Array.isArray(val) ? [...val] : val
      }
    })
  })
}

const clearCascadeSelectValue = () => {
  selectValue.value = config.value.multiple ? [] : undefined
  config.value.selectValue = cloneDeep(selectValue.value)
  config.value.mapValue = []
  if (props.isConfig) {
    config.value.defaultValue = cloneDeep(selectValue.value)
    config.value.defaultMapValue = []
  }
  setCascadeValueBack(config.value.mapValue)
}

const emitCascade = () => {
  cascade.value.forEach(ele => {
    let trigger = false
    ele.forEach(item => {
      if (item.datasetId.split('--')[1] === config.value.id) {
        trigger = true
      } else if (trigger) {
        useEmitt().emitter.emit(`${item.datasetId.split('--')[1]}-select`)
        trigger = false
      }
    })
  })
}

const emitCascadeConfig = () => {
  const arr = []
  cascade.value.forEach(ele => {
    let trigger = false
    ele.forEach(item => {
      if (item.datasetId.split('--')[1] === config.value.id) {
        trigger = true
      } else if (trigger) {
        arr.push(item.datasetId.split('--')[1])
        trigger = false
      }
    })
  })
  return arr
}

const getCascadeFieldId = () => {
  const filter = []
  cascade.value.forEach(ele => {
    let condition = null
    ele.forEach(item => {
      const [, queryId, fieldId] = item.datasetId.split('--')
      if (queryId === config.value.id && condition) {
        if (item.fieldId) {
          condition.fieldId = item.fieldId
        }
        filter.push(condition)
      } else {
        if (props.isConfig) {
          if (!!item.selectValue?.length) {
            condition = {
              fieldId: fieldId,
              operator: 'in',
              value: [...item.selectValue]
            }
          }
        } else {
          if (!!item.currentSelectValue?.length) {
            condition = {
              fieldId: fieldId,
              operator: 'in',
              value: [...item.currentSelectValue]
            }
          }
        }
      }
    })
  })
  return filter
}

const handleValueChange = () => {
  const value = Array.isArray(selectValue.value) ? [...selectValue.value] : selectValue.value
  if (!props.isConfig) {
    config.value.selectValue = Array.isArray(selectValue.value)
      ? [...selectValue.value]
      : selectValue.value
    config.value.mapValue = setDefaultMapValue(
      Array.isArray(selectValue.value) ? [...selectValue.value] : [selectValue.value]
    )
    setCascadeValueBack(config.value.mapValue)
    emitCascade()
    nextTick(() => {
      isConfirmSearch(config.value.id)
    })
    return
  }

  setCascadeDefault(emitCascadeConfig())

  config.value.defaultValue = value
  config.value.mapValue = setDefaultMapValue(
    Array.isArray(selectValue.value) ? [...selectValue.value] : [selectValue.value]
  )
  config.value.defaultMapValue = setDefaultMapValue(
    Array.isArray(selectValue.value) ? [...selectValue.value] : [selectValue.value]
  )
  setCascadeValueBack(config.value.mapValue)
}

const displayTypeChange = () => {
  if (!props.isConfig) return
  config.value.defaultValue = config.value.multiple ? [] : undefined
  selectValue.value = config.value.multiple ? [] : undefined
  config.value.defaultValueFirstItem = false
}

const handleFieldIdDefaultChange = (val: string[], delay = 0) => {
  clearTimeout(time)
  return candidateLoader.run(
    { kind: 'fields', val, resultMode: config.value.resultMode || 0, id: config.value.id },
    async ({ signal, isCurrent }) => {
      await getEnumValue(
        {
          fieldIds: val,
          resultMode: config.value.resultMode || 0
        },
        signal
      )
        .then(res => {
          if (!isCurrent()) return
          options.value = (res || [])
            .filter(ele => {
              return (
                ele !== null &&
                ((config.value.optionFilter &&
                  config.value.optionFilter.length > 0 &&
                  config.value.optionFilter.some(item => filterValueEquals(item, ele))) ||
                  !config.value.optionFilter ||
                  config.value.optionFilter.length === 0)
              )
            })
            .map(ele => {
              return {
                label: `${ele}`,
                value: `${ele}`
              }
            })
        })
        .then(() => {
          if (!isCurrent()) return
          if (config.value.defaultValueCheck) {
            selectValue.value = Array.isArray(config.value.defaultValue)
              ? [...config.value.defaultValue]
              : config.value.defaultValue
          } else {
            selectValue.value = Array.isArray(selectValue.value)
              ? [...selectValue.value]
              : selectValue.value
          }
          requiredComp()
          if (options.value) setEmptyData()
        })
    },
    delay
  )
}

const customSort = () => {
  if (config.value.sortList?.length && config.value.sort === 'customSort') {
    options.value = [
      ...options.value
        .sort(a => {
          if (config.value.sortList.indexOf(a.value) !== -1) {
            return -1
          }
        })
        .sort((a, b) => {
          if (config.value.sortList.indexOf(a.value) === -1) {
            return 0
          }
          return config.value.sortList.indexOf(a.value) - config.value.sortList.indexOf(b.value)
        })
    ]
  }
}

const handleFieldIdChange = (val: EnumValue, delay = 0) => {
  clearTimeout(time)
  let change = false
  return candidateLoader.run(
    { kind: 'field', val, id: config.value.id },
    async ({ signal, isCurrent }) => {
      await enumValueObj(val, signal)
        .then(res => {
          if (!isCurrent()) return
          let oldArr = []
          if (selectValue.value?.length && config.value.multiple) {
            oldArr = [...selectValue.value]
          }
          enumValueArr = [...(res || [])] || []
          options.value = [
            ...new Set(
              (res || []).map(ele => {
                return `${ele[val.displayId || val.queryId]}`
              })
            )
          ]
            .filter(ele => {
              return (
                (config.value.optionFilter &&
                  config.value.optionFilter.length > 0 &&
                  config.value.optionFilter.some(item => filterValueEquals(item, ele))) ||
                !config.value.optionFilter ||
                config.value.optionFilter.length === 0
              )
            })
            .map(ele => {
              return {
                label: `${ele}`,
                value: `${ele}`,
                checked: oldArr.includes(ele)
              }
            })
          customSort()
          if (!res?.length) {
            options.value = []
            change =
              !isEmptyCascadeValue(selectValue.value) ||
              !isEmptyCascadeValue(config.value.selectValue) ||
              !!config.value.mapValue?.length
            selectValue.value = config.value.multiple ? [] : undefined
            config.value.defaultValue = selectValue.value
          }

          const valArr = options.value.map(ele => ele.value)

          if (
            config.value.multiple &&
            Array.isArray(selectValue.value) &&
            selectValue.value.length &&
            !selectValue.value.every(ele => valArr.includes(ele))
          ) {
            const delArr = selectValue.value.filter(ele => !valArr.includes(ele))
            selectValue.value = selectValue.value.filter(ele => valArr.includes(ele))
            options.value = options.value.filter(ele => !delArr.includes(ele.value))
            config.value.defaultValue = selectValue.value
            change = true
          }

          if (!config.value.multiple && selectValue.value && !valArr.includes(selectValue.value)) {
            options.value = options.value.filter(ele => selectValue.value !== ele.value)
            selectValue.value = undefined
            config.value.defaultValue = selectValue.value
            change = true
          }

          const mapValue = setDefaultMapValue(
            Array.isArray(selectValue.value) ? [...selectValue.value] : [selectValue.value]
          )
          if (!props.isConfig && !isEqual(config.value.mapValue || [], mapValue)) {
            change = true
          }
          if (change) {
            config.value.defaultMapValue = cloneDeep(mapValue)
            // 与用户改选走同一路径，同步查询值、下级级联及查询按钮规则。
            handleValueChange()
            // 运行态已安排查询，避免后续默认值分支重复查询或绕过查询按钮。
            if (!props.isConfig) change = false
          }
        })
        .then(() => {
          if (!isCurrent()) return
          let changeAuth = change
          change = false
          loading.value = false
          if (disabledFirstItem.value && config.value.defaultValueCheck) {
            time = setTimeout(() => {
              clearTimeout(time)
              if (isCurrent()) setDefaultValueFirstItem()
            }, 300)
            return
          }

          if (config.value.defaultValueCheck && !isFromRemote.value) {
            selectValue.value = Array.isArray(config.value.defaultValue)
              ? [...config.value.defaultValue]
              : config.value.defaultValue
            let shouldReSearch = false
            if (unMountSelect?.value.includes(config.value.id)) {
              const mapValue = setDefaultMapValue(
                Array.isArray(selectValue.value) ? [...selectValue.value] : [selectValue.value]
              )
              if (mapValue?.length !== config.value.defaultMapValue?.length) {
                shouldReSearch = true
              } else if (!mapValue.every(value => config.value.defaultMapValue.includes(value))) {
                shouldReSearch = true
              }
              releaseSelect(config.value.id)
            }
            config.value.mapValue = setDefaultMapValue(
              Array.isArray(selectValue.value) ? [...selectValue.value] : [selectValue.value]
            )

            if (shouldReSearch || changeAuth) {
              queryDataForId(config.value.id)
            }
          } else {
            selectValue.value = Array.isArray(selectValue.value)
              ? [...selectValue.value]
              : selectValue.value
          }
          if (config.value?.required && config.value?.optionFilter?.length > 0) {
            const isValid = selectValue.value?.some(value =>
              options.value?.some(option => option.value === value)
            )
            if (!isValid) {
              config.value.selectValue = null
              ElMessage({
                message: `【${config.value?.name}】${t('v_query.before_querying')}`,
                type: 'error',
                duration: 3000
              })
            }
          }
          setCascadeValueBack(config.value.mapValue)
          isFromRemote.value = false
        })
    },
    delay
  )
}

const visible = ref(false)

watch(
  () => config.value.showEmpty,
  () => {
    setEmptyData()
  }
)

const setDefaultValueFirstItem = () => {
  if (!options.value.length) return
  selectValue.value = config.value.multiple ? [options.value[0].value] : options.value[0].value
  const value = Array.isArray(selectValue.value) ? [...selectValue.value] : selectValue.value
  if (!props.isConfig) {
    config.value.selectValue = Array.isArray(selectValue.value)
      ? [...selectValue.value]
      : selectValue.value
    config.value.mapValue = setDefaultMapValue(
      Array.isArray(selectValue.value) ? [...selectValue.value] : [selectValue.value]
    )
    setCascadeValueBack(config.value.mapValue)
    emitCascade()
    nextTick(() => {
      isConfirmSearch(config.value.id, !isFromFromCascade)
      isFromFromCascade = false
    })
    return
  }

  setCascadeDefault(emitCascadeConfig())

  config.value.defaultValue = value
  config.value.mapValue = setDefaultMapValue(
    Array.isArray(selectValue.value) ? [...selectValue.value] : [selectValue.value]
  )
  config.value.defaultMapValue = setDefaultMapValue(
    Array.isArray(selectValue.value) ? [...selectValue.value] : [selectValue.value]
  )
  setCascadeValueBack(config.value.mapValue)
}

watch(
  () => config.value.defaultValueFirstItem,
  val => {
    if (!val) return
    setDefaultValueFirstItem()
  }
)

const setEmptyData = () => {
  const { showEmpty, displayType, optionValueSource } = config.value
  if (+displayType !== 0 || optionValueSource === 1) return
  const [s] = options.value
  if (showEmpty) {
    if (s?.value !== '_empty_$') {
      options.value = [{ label: t('v_query.empty_data'), value: '_empty_$' }, ...options.value]
    }
  } else {
    if (s?.value === '_empty_$') {
      options.value = options.value.slice(1)
    }
  }
}

watch(
  () => config.value.defaultValue,
  val => {
    if (config.value.multiple) {
      selectValue.value = Array.isArray(val) ? [...val] : val
    }
    nextTick(() => {
      multiple.value = config.value.multiple
    })
  }
)

watch(
  () => config.value.id,
  () => {
    init()
  }
)

watch(
  () => config.value.selectValue,
  val => {
    if (props.isConfig) return
    if (config.value.multiple) {
      selectValue.value = Array.isArray(val) ? [...val] : val
    }
    nextTick(() => {
      multiple.value = config.value.multiple
      if (!config.value.multiple) {
        selectValue.value = Array.isArray(config.value.selectValue)
          ? [...config.value.selectValue]
          : config.value.selectValue
      }
    })
  }
)

watch(
  () => config.value.multiple,
  val => {
    if (!props.isConfig) return
    if (val) {
      selectValue.value = []
      setDefaultValueFirstItem()
    }
    nextTick(() => {
      multiple.value = val
      if (!val) {
        nextTick(() => {
          selectValue.value = undefined
          if (!config.value.defaultValueFirstItem || !config.value.defaultValueCheck) return
          setDefaultValueFirstItem()
        })
      }
    })
  }
)

watch(
  [
    () => config.value.field.id,
    () => config.value.displayId,
    () => config.value.sort,
    () => config.value.sortId
  ],
  val => {
    if (!val) return
    debounceOptions(1)
  }
)

watch([() => config.value.sortList], val => {
  if (!val?.length || config.value.sort !== 'customSort') return
  customSort()
})

watch(
  () => config.value.optionValueSource,
  (valNew, newOld) => {
    if (!props.isConfig) return
    if ([valNew, newOld].includes(2)) {
      selectValue.value = Array.isArray(selectValue.value) ? [] : undefined
      config.value.selectValue = cloneDeep(selectValue.value)
      config.value.defaultValue = cloneDeep(selectValue.value)
    }
    debounceOptions(valNew)
    config.value.defaultValueFirstItem = false
  }
)

watch(
  [() => config.value.checkedFields, () => config.value.checkedFieldsMap],
  () => {
    debounceOptions(config.value.optionValueSource)
  },
  {
    deep: true
  }
)

const searchText = ref('')
const isFromRemote = ref(false)

watch(
  () => config.value.valueSource,
  () => {
    config.value.optionValueSource === 2 && debounceOptions(2)
  }
)

const requiredComp = () => {
  if (config.value?.required && config.value?.optionFilter?.length > 0) {
    const isValid = hasIntersection(options.value, selectValue.value)
    if (!isValid) {
      config.value.selectValue = null
      ElMessage({
        message: `【${config.value?.name}】${t('v_query.before_querying')}`,
        type: 'error',
        duration: 3000
      })
    }
  }
}

const hasIntersection = (options, selectValue) => {
  if (!Array.isArray(options) || options.length === 0) {
    return false
  }
  if (selectValue == null) {
    return false
  }
  const selectedValues = Array.isArray(selectValue) ? selectValue : [selectValue]
  if (selectedValues.length === 0) {
    return false
  }
  const optionValues = options.map(option => option.value)

  return selectedValues.some(value => optionValues.includes(value))
}

const setOptions = (num: number) => {
  if (disposed || num !== config.value.optionValueSource) return
  const {
    optionValueSource,
    checkedFieldsMap,
    checkedFields,
    field,
    valueSource,
    displayId,
    sort,
    sortId
  } = config.value
  switch (optionValueSource) {
    case 0:
      const arr = Object.values(checkedFieldsMap).filter(ele => !!ele) as string[]
      if (!!checkedFields.length && !!arr.length) {
        handleFieldIdDefaultChange(
          checkedFields.map(ele => checkedFieldsMap[ele]).filter(ele => !!ele),
          300
        )
      } else {
        invalidateOptionsRequest()
        options.value = []
      }
      break
    case 1:
      if (field.id) {
        handleFieldIdChange(
          {
            queryId: field.id,
            displayId: displayId || field.id,
            sort: sort === 'customSort' ? 'asc' : sort,
            sortId: sort === 'customSort' ? '' : sortId,
            resultMode: config.value.resultMode || 0,
            searchText: searchText.value,
            filter: getCascadeFieldId()
          },
          300
        )
      } else {
        invalidateOptionsRequest()
        options.value = []
      }
      break
    case 2:
      invalidateOptionsRequest()
      options.value = cloneDeep(
        (valueSource || [])
          .filter(ele => {
            return (
              ele !== null &&
              ((config.value.optionFilter &&
                config.value.optionFilter.length > 0 &&
                config.value.optionFilter.some(item => filterValueEquals(item, ele))) ||
                !config.value.optionFilter ||
                config.value.optionFilter.length === 0)
            )
          })
          .map(ele => {
            return {
              label: `${ele}`,
              value: `${ele}`,
              checked: Array.isArray(selectValue.value)
                ? selectValue.value.includes(`${ele}`)
                : selectValue.value === ele
            }
          })
      )
      requiredComp()
      setEmptyData()
      break
    default:
      break
  }
}

const pendingOptions = debounce(setOptions, 300)
const debounceOptions = (num: number) => {
  if (disposed) return
  pendingOptions.cancel()
  if (num === 2) {
    invalidateOptionsRequest()
    pendingOptions(num)
  } else {
    setOptions(num)
  }
}

const init = () => {
  const { defaultValueCheck, multiple: plus, defaultValue, optionValueSource } = config.value
  if (defaultValueCheck) {
    config.value.selectValue = Array.isArray(defaultValue) ? [...defaultValue] : defaultValue
    selectValue.value = Array.isArray(defaultValue) ? [...defaultValue] : defaultValue
  } else {
    config.value.selectValue = plus ? [] : undefined
    selectValue.value = plus ? [] : undefined
  }
  nextTick(() => {
    multiple.value = config.value.multiple
  })
  debounceOptions(optionValueSource)
}

const getCustomWidth = () => {
  if (placeholder?.value?.placeholderShow) {
    if (props.config.queryConditionWidth === undefined) {
      return queryConditionWidth()
    }
    return props.config.queryConditionWidth
  }
  return 227
}

const selectStyle = computed(() => {
  return props.isConfig ? {} : { width: getCustomWidth() + 'px' }
})

const selectStyleFlat = computed(() => {
  return props.isConfig ? { width: '415px' } : { width: getCustomWidth() + 'px' }
})

const mult = ref()
const single = ref()

const getOptionFromCascade = () => {
  if (config.value.optionValueSource !== 1 || ![0, 2, 5].includes(+config.value.displayType)) return
  // 上级级联值一旦变化（含清空），本级已选值即失效：同步清空并向下级传播，
  // 避免上级触发的即时查询仍携带旧的本级值；批量应用默认值的重置过程中保留原值。
  const parentCleared = isCascadeParentCleared(cascade.value, config.value.id, props.isConfig)
  if (!cascadeResetState.value || parentCleared) {
    const hadValue =
      !isEmptyCascadeValue(selectValue.value) ||
      !isEmptyCascadeValue(config.value.selectValue) ||
      !!config.value.mapValue?.length
    clearCascadeSelectValue()
    emitCascade()
    // 本级可能关联不同于上级的图表，清空条件后也需按查询按钮规则通知刷新。
    if (!props.isConfig && hadValue) {
      nextTick(() => {
        if (!disposed) isConfirmSearch(config.value.id)
      })
    }
  }
  isFromFromCascade = true
  isFromRemote.value = true
  debounceOptions(1)
}
const selectHideClick = () => {
  useEmitt().emitter.emit('select-hide_lick', config.value.id)
}

const hideClick = id => {
  if (id === config.value.id) return
  const vnode = single.value || mult.value
  vnode?.handleClickOutside?.()
}
let isFromFromCascade = false
onBeforeMount(() => {
  init()
  useEmitt({
    name: `${config.value.id}-select`,
    callback: getOptionFromCascade
  })

  useEmitt({
    name: 'select-hide_lick',
    callback: hideClick
  })
})

const isDataV = ref(false)

const popperClass = computed(() => {
  let str = 'filter-select-popper_class'
  if (visible.value) {
    str = 'load-select ' + str
  }

  if (isDataV.value) {
    str = str + ' color-scrollbar__thumb'
  }
  return str
})

onMounted(() => {
  isDataV.value =
    Boolean(document.querySelector('#canvas-dv-outer')) ||
    Boolean(document.querySelector('.datav-preview'))
})

const tagColor = computed(() => {
  if (
    !customStyle ||
    !customStyle.background ||
    ['#FFFFFF', 'rgba(255, 255, 255, 1)', 'rgb(255, 255, 255)'].includes(customStyle.background)
  )
    return ''
  if (customStyle.background === '#131C42') return 'rgb(38, 53, 82)'
  const hexColor = customStyle.background.startsWith('#')
    ? customStyle.background
    : colorStringToHex(customStyle.background)
  if (!hexColor) return ''

  return mixColor('ffffff', hexColor.substr(1), 20)
})

const singleRadioTextColor = computed(() => {
  if (customStyle?.text) return customStyle.text
  const background = customStyle?.background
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

const getTagContainerWidth = () => (props.isConfig ? 415 : getCustomWidth())

const tagWidth = computed(() => {
  return (getTagContainerWidth() - 65) / 2 + 'px'
})

const tagTextWidth = computed(() => {
  return (getTagContainerWidth() - 65) / 2 - 20 + 'px'
})

const activeItems = computed(() => {
  return Array.isArray(selectValue.value) ? selectValue.value : [selectValue.value]
})

const handleItemClick = (item: any) => {
  if (multiple.value) {
    if (selectValue.value.includes(item)) {
      selectValue.value = selectValue.value.filter(ele => ele !== item)
    } else {
      selectValue.value = [...selectValue.value, item]
    }
  } else {
    selectValue.value = selectValue.value === item ? undefined : item
  }

  handleValueChange()
}

const componentClick = (target?: Element | null) => {
  const select = single.value || mult.value
  if (target && select?.$el?.contains(target)) return
  select?.blur()
}

onMounted(() => {
  eventBus.on('componentClick', componentClick)
})
onBeforeUnmount(() => {
  disposed = true
  pendingOptions.cancel()
  invalidateOptionsRequest()
  candidateLoader.dispose()
  eventBus.off('componentClick', componentClick)
})

const onClear = () => {
  selectValue.value = multiple.value ? [] : undefined
  handleValueChange()
}

const onConfirm = (val: any) => {
  selectValue.value = multiple.value ? [...val] : val[0]
  handleValueChange()
}

defineExpose({
  displayTypeChange,
  mult,
  single
})
</script>

<template>
  <Flat
    @handleItemClick="handleItemClick"
    :options="options"
    :selectStyle="selectStyleFlat"
    v-loading="loading"
    :multiple="multiple"
    :disabled="disabledFirstItem && props.isConfig"
    :activeItems="activeItems"
    v-if="config.displayFormat === 1"
  ></Flat>
  <el-select-v2
    v-else-if="multiple"
    key="multiple"
    ref="mult"
    v-model="selectValue"
    :placeholder="placeholderText"
    v-loading="loading"
    filterable
    @click="selectHideClick"
    @change="handleValueChange"
    :popper-class="popperClass"
    multiple
    show-checked
    :tagColor="tagColor"
    scrollbar-always-on
    :disabled="disabledFirstItem && props.isConfig"
    clearable
    :style="selectStyle"
    collapse-tags
    :persistent="false"
    :options="options"
    collapse-tags-tooltip
  ></el-select-v2>
  <el-select-v2
    v-else
    v-model="selectValue"
    key="single"
    @click="selectHideClick"
    :placeholder="placeholderText"
    scrollbar-always-on
    v-loading="loading"
    @change="handleValueChange"
    clearable
    :disabled="disabledFirstItem && props.isConfig"
    ref="single"
    :style="selectStyle"
    filterable
    radio
    :popper-class="popperClass"
    :options="options"
  >
    <template #default="{ item }">
      <el-radio-group v-model="selectValue">
        <el-radio
          :title="item.label"
          :label="item.value"
          :style="singleRadioTextColor ? { color: singleRadioTextColor } : undefined"
          >{{ item.label }}</el-radio
        >
      </el-radio-group>
    </template>
  </el-select-v2>
  <VanPopupSelect
    @onClear="onClear"
    @onConfirm="onConfirm"
    :options="options"
    :selectValue="selectValue"
    :multiple="multiple"
    v-if="isMobileDataV"
  ></VanPopupSelect>
</template>

<style lang="less">
.filter-select-popper_class {
  --ed-fill-color-light: #f5f7fa47;
  font-family: var(--de-canvas_custom_font);
  .ed-vl__window.ed-select-dropdown__list {
    min-width: 200px;
  }
  .ed-select-dropdown {
    width: auto !important;
    min-width: 150px;
  }
  .ed-select-dropdown__option-item {
    .ed-checkbox__label:hover {
      color: #1f2329;
    }
    .ed-radio-group,
    .ed-checkbox {
      width: 100%;
      .ed-radio {
        width: 100%;
      }
      .ed-radio__label,
      .ed-checkbox__label {
        width: calc(100% - 16px);
        white-space: nowrap;
        overflow: hidden;
        text-overflow: ellipsis;
      }
    }
  }

  .ed-select-btn-group {
    color: #1f2329;
  }
}

.color-scrollbar__thumb {
  .ed-scrollbar__thumb {
    background: #bbbfc4 !important;
    opacity: 1 !important;
  }
}
</style>

<style lang="less" scoped>
:deep(.ed-select__selected-item) {
  .ed-tag {
    max-width: v-bind(tagWidth) !important;
  }

  .ed-select__tags-text {
    max-width: v-bind(tagTextWidth) !important;
  }
}
</style>
