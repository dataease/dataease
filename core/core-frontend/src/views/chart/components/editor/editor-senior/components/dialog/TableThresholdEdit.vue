<script lang="tsx" setup>
import icon_info_filled from '@/assets/svg/icon_info_filled.svg'
import icon_deleteTrash_outlined from '@/assets/svg/icon_delete-trash_outlined.svg'
import icon_add_outlined from '@/assets/svg/icon_add_outlined.svg'
import { computed, PropType, reactive } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import { COLOR_PANEL } from '../../../util/chart'
import { fieldType } from '@/utils/attr'
import { iconFieldMap } from '@/components/icon-group/field-list'
import { cloneDeep } from 'lodash-es'
import { getTableConditionScopes } from '@/views/chart/components/js/panel/common/tableConditionScope'
import {
  transDateFormat,
  transDatePickerType
} from '@/views/chart/components/editor/util/DateFormatUtil'

const { t } = useI18n()

const props = defineProps({
  chart: {
    type: Object as PropType<ChartObj>,
    required: true
  },
  threshold: {
    type: Array,
    required: true
  }
})

const emit = defineEmits(['onTableThresholdChange'])
const scopeOptions = computed(() => getTableConditionScopes(props.chart.type))
const scopeLabels = {
  detail: 'chart.condition_scope_detail',
  subtotal: 'chart.sub_total_show',
  total: 'chart.total_show'
}

const thresholdCondition = {
  term: '',
  field: '0',
  value: '0',
  color: '#ff0000ff',
  backgroundColor: '#ffffff00',
  min: '0',
  max: '1',
  type: 'fixed',
  dynamicField: { summary: 'value' },
  dynamicMinField: { summary: 'value' },
  dynamicMaxField: { summary: 'value' },
  target: 'self',
  targetFieldId: null
}
const textOptions = [
  {
    label: '',
    options: [
      {
        value: 'eq',
        label: t('chart.filter_eq')
      },
      {
        value: 'not_eq',
        label: t('chart.filter_not_eq')
      }
    ]
  },
  {
    label: '',
    options: [
      {
        value: 'like',
        label: t('chart.filter_like')
      },
      {
        value: 'not like',
        label: t('chart.filter_not_like')
      }
    ]
  },
  {
    label: '',
    options: [
      {
        value: 'null',
        label: t('chart.filter_null')
      },
      {
        value: 'not_null',
        label: t('chart.filter_not_null')
      }
    ]
  }
]
const dateOptions = [
  {
    label: '',
    options: [
      {
        value: 'eq',
        label: t('chart.filter_eq')
      },
      {
        value: 'not_eq',
        label: t('chart.filter_not_eq')
      }
    ]
  },
  {
    label: '',
    options: [
      {
        value: 'lt',
        label: t('chart.filter_lt')
      },
      {
        value: 'gt',
        label: t('chart.filter_gt')
      }
    ]
  },
  {
    label: '',
    options: [
      {
        value: 'le',
        label: t('chart.filter_le')
      },
      {
        value: 'ge',
        label: t('chart.filter_ge')
      }
    ]
  },
  {
    label: '',
    options: [
      {
        value: 'null',
        label: t('chart.filter_null')
      },
      {
        value: 'not_null',
        label: t('chart.filter_not_null')
      }
    ]
  }
]
const valueOptions = [
  {
    label: '',
    options: [
      {
        value: 'eq',
        label: t('chart.filter_eq')
      },
      {
        value: 'not_eq',
        label: t('chart.filter_not_eq')
      }
    ]
  },
  {
    label: '',
    options: [
      {
        value: 'lt',
        label: t('chart.filter_lt')
      },
      {
        value: 'gt',
        label: t('chart.filter_gt')
      }
    ]
  },
  {
    label: '',
    options: [
      {
        value: 'le',
        label: t('chart.filter_le')
      },
      {
        value: 'ge',
        label: t('chart.filter_ge')
      }
    ]
  },
  {
    label: '',
    options: [
      {
        value: 'between',
        label: t('chart.filter_between')
      }
    ]
  },
  {
    label: '',
    options: [
      {
        value: 'null',
        label: t('chart.filter_null')
      },
      {
        value: 'not_null',
        label: t('chart.filter_not_null')
      }
    ]
  }
]
const predefineColors = COLOR_PANEL

const isTable = computed(() =>
  ['table-info', 'table-normal', 'table-pivot'].includes(props.chart.type)
)

const isHeatmap = computed(() => props.chart.type === 't-heatmap')

const targetOptions = computed(() => {
  if (isHeatmap.value) {
    return [{ label: t('chart.self'), value: 'self' }]
  }
  // 富文本和透视表不提供普通表格的整行应用范围
  if (['rich-text', 'table-pivot'].includes(props.chart.type)) {
    return [
      { label: t('chart.self'), value: 'self' },
      { label: t('chart.custom'), value: 'custom' }
    ]
  } else {
    return [
      { label: t('chart.self'), value: 'self' },
      { label: t('chart.total_row'), value: 'total_row' },
      { label: t('chart.custom'), value: 'custom' }
    ]
  }
})

const state = reactive({
  thresholdArr: [] as TableThreshold[],
  fields: [],
  thresholdObj: {
    fieldId: '',
    field: {},
    conditions: []
  } as TableThreshold
})

const init = () => {
  state.thresholdArr = JSON.parse(JSON.stringify(props.threshold)) as TableThreshold[]
  initFields()
}
const initOptions = (item, fieldObj) => {
  if (fieldObj) {
    if ([0, 5, 7].includes(fieldObj.deType)) {
      item.options = JSON.parse(JSON.stringify(textOptions))
    } else if (fieldObj.deType === 1) {
      item.options = JSON.parse(JSON.stringify(dateOptions))
    } else {
      item.options = JSON.parse(JSON.stringify(valueOptions))
    }
    item.conditions &&
      item.conditions.forEach(ele => {
        ele.term = ''
      })
  }
}
const initFields = () => {
  let fields = []
  if (props.chart.type === 'table-info') {
    fields = JSON.parse(JSON.stringify(props.chart.xAxis))
  } else if (props.chart.type === 'table-pivot') {
    const xAxis = JSON.parse(JSON.stringify(props.chart.xAxis))
    const xAxisExt = JSON.parse(JSON.stringify(props.chart.xAxisExt))
    const yAxis = JSON.parse(JSON.stringify(props.chart.yAxis))
    fields = [...xAxis, ...xAxisExt, ...yAxis]
  } else if (isHeatmap.value) {
    // 与 V2 一致，横轴、纵轴及颜色字段都可作为条件来源。
    fields = cloneDeep([
      ...(props.chart.xAxis || []),
      ...(props.chart.xAxisExt || []),
      ...(props.chart.extColor || [])
    ])
  } else {
    const xAxis = JSON.parse(JSON.stringify(props.chart.xAxis))
    const yAxis = JSON.parse(JSON.stringify(props.chart.yAxis))
    fields = [...xAxis, ...yAxis]
  }
  state.fields.splice(0, state.fields.length, ...fields)
  // 字段不存在时
  let change = false
  state.thresholdArr.forEach(item => {
    const fieldItemObj = state.fields.filter(ele => ele.id === item.fieldId)
    if (fieldItemObj.length === 0) {
      change = true
      item.fieldId = null
    }
    item.conditions?.forEach(condition => {
      if (scopeOptions.value.length && condition.applyTo == null) {
        condition.applyTo = [...scopeOptions.value]
        change = true
      }
      // 热力图条件统一作用于当前单元格，不保留表格的整行或自定义范围。
      if (isHeatmap.value) {
        if (condition.target !== 'self' || condition.targetFieldId != null) {
          change = true
          condition.target = 'self'
          condition.targetFieldId = null
        }
      } else if (!condition.target) {
        change = true
        condition.target = 'self'
      }
      if (
        condition.target === 'custom' &&
        !state.fields.some(ele => ele.id === condition.targetFieldId)
      ) {
        change = true
        condition.targetFieldId = null
      }
    })
  })
  if (change) {
    changeThreshold()
  }
}
const addThreshold = () => {
  state.thresholdArr.push(JSON.parse(JSON.stringify(state.thresholdObj)))
  changeThreshold()
}
const removeThreshold = index => {
  state.thresholdArr.splice(index, 1)
  changeThreshold()
}

const changeThreshold = () => {
  emit('onTableThresholdChange', state.thresholdArr)
}

const changeTarget = item => {
  // 非自定义范围不保留失效的目标字段
  if (item.target !== 'custom') {
    item.targetFieldId = null
  }
  changeThreshold()
}

const addConditions = item => {
  const newCondition = JSON.parse(JSON.stringify(thresholdCondition))
  if (scopeOptions.value.length) newCondition.applyTo = [...scopeOptions.value]
  // 获取单元格默认背景颜色
  const tableCell = props.chart?.customAttr?.tableCell
  if (tableCell) {
    newCondition.backgroundColor = cloneDeep(tableCell.tableItemBgColor)
  }
  item.conditions.push(newCondition)
  changeThreshold()
}
const removeCondition = (item, index) => {
  item.conditions.splice(index, 1)
  changeThreshold()
}

const addField = item => {
  // get field
  if (state.fields && state.fields.length > 0) {
    state.fields.forEach(ele => {
      if (item.fieldId === ele.id) {
        item.field = JSON.parse(JSON.stringify(ele))
        initOptions(item, item.field)
      }
      if (item.dynamicField?.fieldId === ele.id) {
        item.dynamicField.field = JSON.parse(JSON.stringify(ele))
        initOptions(item, item.dynamicField.field)
        if ([0, 5].includes(ele.deType)) {
          item.dynamicField.summary = 'value'
        }
      }
      if (item.dynamicMinField?.fieldId === ele.id) {
        item.dynamicMinField.field = JSON.parse(JSON.stringify(ele))
        initOptions(item, item.dynamicMinField.field)
      }
      if (item.dynamicMaxField?.fieldId === ele.id) {
        item.dynamicMaxField.field = JSON.parse(JSON.stringify(ele))
        initOptions(item, item.dynamicMaxField.field)
      }
    })
  }
  changeThreshold()
}

const fieldOptions = [
  { label: t('chart.field_fixed'), value: 'fixed' },
  { label: t('chart.field_dynamic'), value: 'dynamic' }
]
const dynamicSummaryOptions = [
  {
    id: 'value',
    name: t('chart.field') + t('chart.drag_block_label_value')
  },
  {
    id: 'avg',
    name: t('chart.avg') + t('chart.drag_block_label_value')
  },
  {
    id: 'max',
    name: t('chart.max')
  },
  {
    id: 'min',
    name: t('chart.min')
  }
]

const getConditionsFields = (fieldItem, conditionItem, conditionItemField) => {
  const fieldItemObj = state.fields.filter(ele => ele.id === fieldItem.fieldId)

  if (
    fieldItemObj.length === 0 ||
    fieldItemObj[0]?.deType === undefined ||
    fieldItemObj[0]?.deType === null
  ) {
    fieldItem.fieldId = null
    conditionItem.fieldId = null
    conditionItemField.fieldId = null
    return []
  }

  const fieldItemDeType = fieldItemObj[0]?.deType
  const result =
    state.fields.filter(item => {
      // 文本、时间、boole、地理位置时，需要同类型的字段
      if ([0, 1, 4, 5].includes(fieldItemDeType)) {
        return item.deType === fieldItemDeType
      } else if ([2, 3].includes(fieldItemDeType)) {
        // 整型浮点型时，需要整型或者浮点型类型的字段
        return item.deType === 2 || item.deType === 3
      } else {
        return false
      }
    }) ?? []
  if (!result.find(ele => ele.id === conditionItemField.fieldId)) {
    conditionItemField.fieldId = result[0]?.id
    addField(conditionItem)
  }
  return result
}

const getDynamicSummaryOptions = itemId => {
  const deType = state.fields.filter(ele => ele.id === itemId)?.[0]?.deType
  if (deType === 1) {
    // 时间
    return dynamicSummaryOptions.filter(ele => {
      return ele.id !== 'avg'
    })
  } else if (deType === 0 || deType === 5) {
    // 文本、地理位置
    return dynamicSummaryOptions.filter(ele => {
      return ele.id === 'value'
    })
  } else {
    return dynamicSummaryOptions
  }
}

const isNotEmptyAndNull = item => {
  return !item.term.includes('null') && !item.term.includes('empty')
}

const getTermSpan = item => {
  if (isNotEmptyAndNull(item)) return 3
  return isHeatmap.value ? 16 : 11
}

const isBetween = item => {
  return item.term === 'between'
}

const isDynamic = item => {
  return item.type === 'dynamic'
}
const changeConditionItemType = item => {
  if (item.type === 'dynamic') {
    item.dynamicField.summary = 'value'
    item.dynamicMinField.summary = 'value'
    item.dynamicMaxField.summary = 'value'
  }
  changeThreshold()
}
const getFieldOptions = () => {
  return fieldOptions
}

const datePickerFormat = (fieldItem: { dateStyle?: string; datePattern?: string }) => {
  return transDateFormat(fieldItem.dateStyle, fieldItem.datePattern)
}

const datePickerType = (fieldItem: { dateStyle?: string }) => {
  return transDatePickerType(fieldItem.dateStyle)
}

init()
</script>

<template>
  <el-col>
    <div class="tip">
      <Icon name="icon_info_filled" class="icon-style"
        ><icon_info_filled class="svg-icon icon-style"
      /></Icon>
      <span style="padding-left: 10px">{{ t('chart.table_threshold_tip') }}</span>
    </div>

    <div @keydown.stop @keyup.stop style="max-height: 50vh; overflow-y: auto">
      <div
        v-for="(fieldItem, fieldIndex) in state.thresholdArr"
        :key="fieldIndex"
        class="field-item"
      >
        <el-row style="margin-top: 6px; align-items: center; justify-content: space-between">
          <el-form-item class="form-item">
            <el-select
              style="width: 181px"
              v-model="fieldItem.fieldId"
              @change="addField(fieldItem)"
            >
              <!-- 明细表和汇总表的 URL 字段不支持作为条件字段 -->
              <el-option
                class="series-select-option"
                v-for="fieldOption in state.fields"
                :key="fieldOption.id"
                :label="fieldOption.name"
                :value="fieldOption.id"
                :disabled="
                  ['table-info', 'table-normal'].includes(chart.type) && fieldOption.deType === 7
                "
              >
                <el-icon style="margin-right: 8px">
                  <Icon
                    ><component
                      :class="`field-icon-${
                        fieldType[[2, 3].includes(fieldOption.deType) ? 2 : 0]
                      }`"
                      class="svg-icon"
                      :is="iconFieldMap[fieldType[fieldOption.deType]]"
                    ></component
                  ></Icon>
                </el-icon>
                {{ fieldOption.name }}
              </el-option>
            </el-select>
          </el-form-item>

          <el-button
            class="circle-button m-icon-btn"
            text
            :style="{ float: 'right' }"
            @click="removeThreshold(fieldIndex)"
          >
            <el-icon size="20px" style="color: #646a73">
              <Icon name="icon_delete-trash_outlined"
                ><icon_deleteTrash_outlined class="svg-icon"
              /></Icon>
            </el-icon>
          </el-button>
        </el-row>

        <el-row :style="{ marginTop: '16px', borderTop: '1px solid #d5d6d8' }">
          <el-row
            v-for="(item, index) in fieldItem.conditions"
            :key="index"
            class="line-item"
            :gutter="12"
          >
            <el-col :span="getTermSpan(item)">
              <el-form-item class="form-item">
                <el-select v-model="item.term" @change="changeThreshold">
                  <el-option-group
                    v-for="(group, idx) in fieldItem.options"
                    :key="idx"
                    :label="group.label"
                  >
                    <el-option
                      v-for="opt in group.options"
                      :key="opt.value"
                      :label="opt.label"
                      :value="opt.value"
                    />
                  </el-option-group>
                </el-select>
              </el-form-item>
            </el-col>
            <el-col
              :span="2"
              v-if="isNotEmptyAndNull(item) && chart.type !== 'rich-text'"
              class="condition-value-type"
              style="padding-left: 0 !important"
            >
              <el-form-item class="form-item">
                <el-select
                  v-model="item.type"
                  class="select-item"
                  @change="changeConditionItemType(item)"
                  style="width: 100%"
                >
                  <el-option
                    v-for="opt in getFieldOptions()"
                    :key="opt.value"
                    :label="opt.label"
                    :value="opt.value"
                  />
                </el-select>
              </el-form-item>
            </el-col>
            <!--不是between 不是动态值-->
            <el-col
              v-if="isNotEmptyAndNull(item) && !isBetween(item) && !isDynamic(item)"
              :span="isHeatmap ? 11 : 6"
              style="text-align: center"
            >
              <el-form-item class="form-item">
                <el-input-number
                  v-model="item.value"
                  v-if="[2, 3].includes(fieldItem.field.deType)"
                  :placeholder="t('chart.drag_block_label_value')"
                  controls-position="right"
                  class="value-item"
                  clearable
                  @change="changeThreshold"
                />
                <el-date-picker
                  v-model="item.value"
                  v-else-if="fieldItem.field.deType === 1"
                  :type="datePickerType(fieldItem.field)"
                  :placeholder="t('chart.drag_block_label_value')"
                  :format="datePickerFormat(fieldItem.field)"
                  :value-format="datePickerFormat(fieldItem.field)"
                  size="default"
                  class="value-item"
                  clearable
                  style="width: 100%"
                  @change="changeThreshold"
                />
                <el-input
                  v-model="item.value"
                  v-else
                  :placeholder="t('chart.drag_block_label_value')"
                  controls-position="right"
                  clearable
                  @change="changeThreshold"
                />
              </el-form-item>
            </el-col>
            <!--不是between 是动态值-->
            <!--动态值 字段-->
            <el-col
              v-if="isNotEmptyAndNull(item) && !isBetween(item) && isDynamic(item)"
              :span="isHeatmap ? 6 : 3"
            >
              <el-form-item class="form-item">
                <el-select
                  v-model="item.dynamicField.fieldId"
                  @change="addField(item)"
                  style="width: 100%"
                >
                  <el-option
                    class="series-select-option"
                    v-for="itemFieldOption in getConditionsFields(
                      fieldItem,
                      item,
                      item.dynamicField
                    )"
                    :key="itemFieldOption.id"
                    :label="itemFieldOption.name"
                    :value="itemFieldOption.id"
                    :disabled="
                      ['table-info', 'table-normal'].includes(chart.type) &&
                      itemFieldOption.deType === 7
                    "
                  >
                    <el-icon style="margin-right: 8px">
                      <Icon
                        ><component
                          :class="`field-icon-${
                            fieldType[[2, 3].includes(itemFieldOption.deType) ? 2 : 0]
                          }`"
                          class="svg-icon"
                          :is="iconFieldMap[fieldType[itemFieldOption.deType]]"
                        ></component
                      ></Icon>
                    </el-icon>
                    {{ itemFieldOption.name }}
                  </el-option>
                </el-select>
              </el-form-item>
            </el-col>
            <!--动态值聚合方式-->
            <el-col
              v-if="isNotEmptyAndNull(item) && !isBetween(item) && isDynamic(item)"
              :span="isHeatmap ? 5 : 3"
              style="text-align: center"
            >
              <el-form-item class="form-item">
                <el-select
                  :placeholder="t('chart.aggregation')"
                  v-model="item.dynamicField.summary"
                  @change="changeThreshold"
                  style="width: 100%"
                >
                  <el-option
                    v-for="opt in getDynamicSummaryOptions(item.dynamicField.fieldId)"
                    :key="opt.id"
                    :label="opt.name"
                    :value="opt.id"
                  />
                </el-select>
              </el-form-item>
            </el-col>
            <!--是between 不是动态值-->
            <!--between 开始值-->
            <el-col
              v-if="isNotEmptyAndNull(item) && isBetween(item) && !isDynamic(item)"
              :span="isHeatmap ? 4 : 2"
              style="text-align: center"
            >
              <el-form-item class="form-item">
                <el-input-number
                  v-model="item.min"
                  controls-position="right"
                  class="between-item"
                  :placeholder="t('chart.axis_value_min')"
                  clearable
                  @change="changeThreshold"
                />
              </el-form-item>
            </el-col>
            <el-col
              v-if="isBetween(item) && !isDynamic(item)"
              :class="{ 'table-between-operator': isTable }"
              :span="isHeatmap ? 3 : 2"
              style="margin-top: 4px; text-align: center"
            >
              <span :style="{ margin: isTable ? '0' : '0 -5px' }">
                ≤&nbsp;{{ t('chart.drag_block_label_value') }}&nbsp;≤
              </span>
            </el-col>
            <!--between 结束值-->
            <el-col
              v-if="isNotEmptyAndNull(item) && isBetween(item) && !isDynamic(item)"
              :span="isHeatmap ? 4 : 2"
              style="text-align: center"
            >
              <el-form-item class="form-item">
                <el-input-number
                  v-model="item.max"
                  controls-position="right"
                  class="between-item"
                  :placeholder="t('chart.axis_value_max')"
                  clearable
                  @change="changeThreshold"
                />
              </el-form-item>
            </el-col>

            <!--是between 动态值-->
            <!--开始值 动态值字段-->
            <el-col
              v-if="isNotEmptyAndNull(item) && isBetween(item) && isDynamic(item)"
              class="minField"
              :span="isHeatmap ? 3 : 2"
            >
              <el-form-item class="form-item">
                <el-select v-model="item.dynamicMinField.fieldId" @change="addField(item)">
                  <el-option
                    class="series-select-option"
                    v-for="itemFieldOption in getConditionsFields(
                      fieldItem,
                      item,
                      item.dynamicMinField
                    )"
                    :key="itemFieldOption.id"
                    :label="itemFieldOption.name"
                    :value="itemFieldOption.id"
                    :disabled="
                      ['table-info', 'table-normal'].includes(chart.type) &&
                      itemFieldOption.deType === 7
                    "
                  >
                    <el-icon style="margin-right: 8px">
                      <Icon
                        ><component
                          :class="`field-icon-${
                            fieldType[[2, 3].includes(itemFieldOption.deType) ? 2 : 0]
                          }`"
                          class="svg-icon"
                          :is="iconFieldMap[fieldType[itemFieldOption.deType]]"
                        ></component
                      ></Icon>
                    </el-icon>
                    {{ itemFieldOption.name }}
                  </el-option>
                </el-select>
              </el-form-item>
            </el-col>
            <!--开始值 动态值聚合方式-->
            <el-col
              v-if="isNotEmptyAndNull(item) && isBetween(item) && isDynamic(item)"
              class="minValue"
              :span="isHeatmap ? 3 : 2"
              style="padding-left: 0 !important"
            >
              <el-form-item class="form-item">
                <el-select v-model="item.dynamicMinField.summary" @change="changeThreshold">
                  <el-option
                    v-for="opt in getDynamicSummaryOptions(item.dynamicMinField.fieldId)"
                    :key="opt.id"
                    :label="opt.name"
                    :value="opt.id"
                  />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col
              v-if="isBetween(item) && isDynamic(item)"
              class="term"
              :class="{ 'table-between-operator': isTable }"
              :span="isHeatmap ? 2 : 1"
              style="margin-top: 4px; text-align: center"
            >
              <span :style="{ margin: isTable ? '0' : '0 -5px' }">
                ≤&nbsp;{{ t('chart.drag_block_label_value') }}&nbsp;≤
              </span>
            </el-col>
            <!--结束值 动态值字段-->
            <el-col
              v-if="isNotEmptyAndNull(item) && isBetween(item) && isDynamic(item)"
              class="maxField"
              :span="isHeatmap ? 3 : 2"
            >
              <el-form-item class="form-item">
                <el-select v-model="item.dynamicMaxField.fieldId" @change="addField(item)">
                  <el-option
                    class="series-select-option"
                    v-for="itemFieldOption in getConditionsFields(
                      fieldItem,
                      item,
                      item.dynamicMaxField
                    )"
                    :key="itemFieldOption.id"
                    :label="itemFieldOption.name"
                    :value="itemFieldOption.id"
                    :disabled="
                      ['table-info', 'table-normal'].includes(chart.type) &&
                      itemFieldOption.deType === 7
                    "
                  >
                    <el-icon style="margin-right: 8px">
                      <Icon
                        ><component
                          :class="`field-icon-${
                            fieldType[[2, 3].includes(itemFieldOption.deType) ? 2 : 0]
                          }`"
                          class="svg-icon"
                          :is="iconFieldMap[fieldType[itemFieldOption.deType]]"
                        ></component
                      ></Icon>
                    </el-icon>
                    {{ itemFieldOption.name }}
                  </el-option>
                </el-select>
              </el-form-item>
            </el-col>
            <!--结束值 动态值聚合方式-->
            <el-col
              v-if="isNotEmptyAndNull(item) && isBetween(item) && isDynamic(item)"
              class="maxValue"
              :span="isHeatmap ? 3 : 2"
              style="padding-left: 0 !important"
            >
              <el-form-item class="form-item">
                <el-select v-model="item.dynamicMaxField.summary" @change="changeThreshold">
                  <el-option
                    v-for="opt in getDynamicSummaryOptions(item.dynamicMaxField.fieldId)"
                    :key="opt.id"
                    :label="opt.name"
                    :value="opt.id"
                  />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col v-if="!isHeatmap" :span="item.target === 'custom' ? 3 : 5">
              <el-form-item class="form-item">
                <el-select
                  v-model="item.target"
                  style="width: 100%"
                  :placeholder="t('chart.apply_to')"
                  @change="changeTarget(item)"
                >
                  <el-option
                    v-for="opt in targetOptions"
                    :key="opt.value"
                    :label="opt.label"
                    :value="opt.value"
                  />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col v-if="!isHeatmap && item.target === 'custom'" :span="2">
              <el-form-item class="form-item">
                <el-select
                  v-model="item.targetFieldId"
                  :placeholder="t('chart.field')"
                  style="width: 100%"
                  @change="changeThreshold"
                >
                  <el-option
                    v-for="targetField in state.fields"
                    :key="targetField.id"
                    class="series-select-option"
                    :label="targetField.name"
                    :value="targetField.id"
                    :disabled="chart.type === 'table-normal' && targetField.deType === 7"
                  >
                    <el-icon style="margin-right: 8px">
                      <Icon
                        ><component
                          :class="`field-icon-${
                            fieldType[[2, 3].includes(targetField.deType) ? 2 : 0]
                          }`"
                          class="svg-icon"
                          :is="iconFieldMap[fieldType[targetField.deType]]"
                        ></component
                      ></Icon>
                    </el-icon>
                    {{ targetField.name }}
                  </el-option>
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="8" class="condition-presentation">
              <el-form-item class="form-item" :label="t('chart.textColor')">
                <el-color-picker
                  is-custom
                  v-model="item.color"
                  show-alpha
                  :trigger-width="54"
                  class="color-picker-style"
                  :predefine="predefineColors"
                  @change="changeThreshold"
                />
              </el-form-item>
              <el-form-item class="form-item" :label="t('chart.backgroundColor')">
                <el-color-picker
                  is-custom
                  size="default"
                  v-model="item.backgroundColor"
                  :trigger-width="54"
                  show-alpha
                  class="color-picker-style"
                  :predefine="predefineColors"
                  @change="changeThreshold"
                />
              </el-form-item>
              <div style="display: flex; align-items: center; justify-content: center">
                <el-button
                  class="circle-button m-icon-btn"
                  text
                  @click="removeCondition(fieldItem, index)"
                >
                  <el-icon size="20px" style="color: #646a73">
                    <Icon name="icon_delete-trash_outlined"
                      ><icon_deleteTrash_outlined class="svg-icon"
                    /></Icon>
                  </el-icon>
                </el-button>
              </div>
            </el-col>
            <el-col v-if="scopeOptions.length" :span="24" class="condition-scope">
              <el-form-item :label="t('chart.condition_apply_to')">
                <el-checkbox-group
                  v-model="item.applyTo"
                  :aria-label="t('chart.condition_apply_to')"
                  @change="changeThreshold"
                >
                  <el-checkbox v-for="scope in scopeOptions" :key="scope" :label="scope">
                    {{ t(scopeLabels[scope]) }}
                  </el-checkbox>
                </el-checkbox-group>
              </el-form-item>
            </el-col>
          </el-row>
        </el-row>

        <el-button
          style="margin-top: 10px"
          class="circle-button"
          type="primary"
          text
          @click="addConditions(fieldItem)"
        >
          <template #icon>
            <Icon name="icon_add_outlined"><icon_add_outlined class="svg-icon" /></Icon>
          </template>
          {{ t('chart.add_style') }}
        </el-button>
      </div>
    </div>

    <el-button
      class="circle-button"
      text
      type="primary"
      style="margin-top: 10px"
      @click="addThreshold"
    >
      <template #icon>
        <Icon name="icon_add_outlined"><icon_add_outlined class="svg-icon" /></Icon>
      </template>
      {{ t('chart.add_condition') }}
    </el-button>
  </el-col>
</template>

<style lang="less" scoped>
// 区间连接文字按内容占宽，避免被固定栅格压成两行
.table-between-operator {
  flex: 0 0 auto;
  width: max-content;
  max-width: none;
  white-space: nowrap;
}

.condition-scope {
  :deep(.ed-form-item__content) {
    min-width: 0;
  }

  :deep(.ed-checkbox-group) {
    display: flex;
    flex-wrap: wrap;
    gap: 0 16px;
  }

  :deep(.ed-checkbox) {
    --ed-checkbox-font-size: 14px;
    --ed-checkbox-font-weight: 400;
    height: 28px;
    margin-right: 0;
  }
}

.condition-value-type {
  min-width: 96px;
}

.condition-presentation {
  display: flex;
  flex: 0 1 auto;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 16px;
  min-width: 256px;
  max-width: 100%;
}

.condition-scope,
.form-item {
  :deep(.ed-form-item__label) {
    font-size: 14px;
    font-weight: 400;
    line-height: 28px;
    height: 28px;
    padding-right: 8px;
  }
}

.field-item {
  width: 100%;
  border-radius: 6px;
  padding: 10px 16px;
  margin-top: 10px;
  background: #f5f6f7;
}

.line-item {
  width: 100%;
  display: flex;
  justify-content: left;
  align-items: center;
  row-gap: 12px;
  margin-top: 16px;
}

.form-item {
  height: 28px !important;
}

span {
  font-size: 14px;
}

.value-item {
  position: relative;
  display: inline-block;
  width: 100% !important;
}

.between-item {
  position: relative;
  display: inline-block;
  width: 100% !important;
}

.select-item {
  position: relative;
  display: inline-block;
  width: 100% !important;
}

.el-select-dropdown__item {
  padding: 0 20px;
  font-size: 14px;
}

:deep(.color-picker-style) {
  cursor: pointer;
  z-index: 1003;
  height: 32px;
  line-height: 32px;
}
.color-title {
  color: #646a73;
  font-size: 14px;
  font-style: normal;
  font-weight: 400;
  line-height: 22px;
  padding: 0 8px;
}

.tip {
  font-size: 12px;
  background: var(--ed-color-primary-light-7);
  border-radius: 6px;
  padding: 10px 20px;
  display: flex;
  align-items: center;

  span {
    font-size: inherit;
  }
}

:deep(.ed-form-item) {
  margin-bottom: 0 !important;
}

.icon-style {
  width: 14px;
  height: 14px;
  color: var(--ed-color-primary);
}

.m-icon-btn {
  &:hover {
    background: rgba(31, 35, 41, 0.1) !important;
  }
  &:focus {
    background: rgba(31, 35, 41, 0.1) !important;
  }
  &:active {
    background: rgba(31, 35, 41, 0.2) !important;
  }
}
</style>
