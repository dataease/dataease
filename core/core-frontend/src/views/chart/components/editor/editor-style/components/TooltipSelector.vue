<script lang="ts" setup>
import icon_info_outlined from '@/assets/svg/icon_info_outlined.svg'
import { PropType, computed, onMounted, reactive, watch, ref, inject } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import { COLOR_PANEL, DEFAULT_TOOLTIP } from '@/views/chart/components/editor/util/chart'
import { ElFormItem, ElIcon, ElSpace } from 'element-plus-secondary'
import cloneDeep from 'lodash-es/cloneDeep'
import defaultsDeep from 'lodash-es/defaultsDeep'
import {
  isEnLocal,
  formatterType,
  getUnitTypeList,
  initFormatCfgUnit,
  onChangeFormatCfgUnitLanguage
} from '@/views/chart/components/js/formatter'
import { fieldType } from '@/utils/attr'
import { defaultTo, partition, map, includes, isEmpty } from 'lodash-es'
import chartViewManager from '../../../js/panel'
import { bindEditedTooltipSeries } from '../../util/tooltipSeries'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { storeToRefs } from 'pinia'
import { useEmitt } from '@/hooks/web/useEmitt'
import Icon from '../../../../../../components/icon-custom/src/Icon.vue'
import { iconFieldMap } from '@/components/icon-group/field-list'
import { getTableTooltipFields } from '../../../js/panel/charts/table/common'

const { t } = useI18n()

const props = defineProps({
  chart: {
    type: Object as PropType<ChartObj>,
    required: true
  },
  themes: {
    type: String as PropType<EditorTheme>,
    default: 'dark'
  },
  allFields: {
    type: Array<any>,
    required: false
  },
  propertyInner: {
    type: Array<string>
  }
})
const dvMainStore = dvMainStoreWithOut()
const { batchOptStatus, mobileInPc } = storeToRefs(dvMainStore)
const predefineColors = COLOR_PANEL
const toolTip = computed(() => {
  return props.themes || 'dark'
})
const emit = defineEmits(['onTooltipChange', 'onExtTooltipChange'])
const curSeriesFormatter = ref<DeepPartial<SeriesFormatter>>({})
const quotaData = ref<Axis[]>(inject('quotaData'))
const isMultiScatter = computed(() => props.chart.type === 'multi-scatter')
const tooltipQuotaData = computed(() => {
  if (isMultiScatter.value) {
    return quotaData.value?.filter(item => item.id !== '-1') || []
  }
  return quotaData.value || []
})
const showSeriesTooltipFormatter = computed(() => {
  return (
    showProperty('seriesTooltipFormatter') &&
    !batchOptStatus.value &&
    !mobileInPc.value &&
    props.chart.id
  )
})

// 切换图表类型直接重置为默认
const changeChartType = () => {
  if (!showSeriesTooltipFormatter.value) {
    return
  }
  curSeriesFormatter.value = {}
  const formatter = state.tooltipForm.seriesTooltipFormatter
  formatter.splice(0, formatter.length)
  const axisIds = []
  quotaAxis.value.forEach(axis => {
    initFormatCfgUnit(axis.formatterCfg)
    formatter.push({
      ...axis,
      show: true
    })
    axisIds.push(axis.id)
  })
  tooltipQuotaData.value.forEach(quotaAxis => {
    if (!axisIds.includes(quotaAxis.id)) {
      initFormatCfgUnit(quotaAxis.formatterCfg)
      formatter.push({
        ...quotaAxis,
        seriesId: quotaAxis.id,
        show: false
      })
    }
  })
  if (formatter[0]) {
    curSeriesFormatter.value = formatter[0]
  }
  emit('onTooltipChange', { data: state.tooltipForm, render: false }, 'seriesTooltipFormatter')
  emit('onExtTooltipChange', extTooltip.value)
}
// 切换数据集
const changeDataset = () => {
  curSeriesFormatter.value = {}
  const formatter = state.tooltipForm.seriesTooltipFormatter
  const quotaIds = tooltipQuotaData.value.map(i => i.id)
  for (let i = formatter.length - 1; i >= 0; i--) {
    if (!quotaIds.includes(formatter[i].id)) {
      formatter.splice(i, 1)
    }
  }
  const formatterIds = formatter.map(i => i.id)
  tooltipQuotaData.value.forEach(axis => {
    if (!formatterIds.includes(axis.id)) {
      formatter.push({
        ...axis,
        seriesId: axis.id,
        show: false
      })
    }
  })
  if (formatter[0]) {
    curSeriesFormatter.value = formatter[0]
  }
}

const AXIS_PROP: AxisType[] = ['yAxis', 'yAxisExt', 'extBubble']
const tooltipAxisProp = computed<AxisType[]>(() => {
  if (props.chart.type === 'quadrant') {
    return [...AXIS_PROP, 'extColor']
  }
  return props.chart.type === 'multi-scatter' ? ['xAxis', ...AXIS_PROP] : AXIS_PROP
})
const quotaAxis = computed(() => {
  let result = []
  const axisList: AxisType[] = tooltipAxisProp.value
  axisList.forEach(prop => {
    if (!chartViewInstance.value?.axis?.includes(prop)) {
      return
    }
    const axis = props.chart[prop]
    axis?.forEach(item => {
      // 多维散点图 xAxis 可存维度或指标，tooltip 只跟踪指标，跳过维度
      if (isMultiScatter.value && prop === 'xAxis' && item.groupType !== 'q') {
        return
      }
      result.push({ ...item, seriesId: `${item.id}-${prop}` })
    })
  })
  return result
})

const quotaAxisIds = computed(() => {
  return map(quotaAxis.value, a => a.id)
})

function showOption(item) {
  if (isMultiScatter.value && item.id === '-1') {
    return false
  }
  if (props.chart.type.includes('chart-mix')) {
    return includes(quotaAxisIds.value, item.id)
  }
  return true
}

const getFormatterOptionName = item => {
  const matches =
    !item.name || item.summary == null
      ? quotaAxis.value.filter(field => String(field.id) === String(item.id))
      : []
  const field = matches.length === 1 ? matches[0] : undefined
  const summary = item.summary ?? field?.summary
  const name =
    (item.name ?? field?.name ?? item.id ?? '') + (summary ? '(' + t('chart.' + summary) + ')' : '')
  if (props.chart.type !== 'bidirectional-bar') {
    return name
  }
  const axisType =
    item.axisType ??
    (item.seriesId?.endsWith('-yAxisExt')
      ? 'yAxisExt'
      : item.seriesId?.endsWith('-yAxis')
      ? 'yAxis'
      : undefined)
  if (!axisType) {
    return name
  }
  const axisName =
    axisType === 'yAxisExt'
      ? t('chart.drag_block_value_axis_ext')
      : t('chart.drag_block_value_axis')
  return `${name}(${axisName})`
}

const extTooltip = computed(() => {
  // 保留既有额外提示字段的生成规则，避免校正选中项时顺带清空存量配置
  const quotaIds = quotaAxis.value?.map(i => i.id)
  return state.tooltipForm.seriesTooltipFormatter.filter(
    i =>
      !quotaIds.includes(i.id) &&
      i.show &&
      tooltipQuotaData.value?.findIndex(j => j.id === i.id) !== -1
  )
})
const showFormatterSummary = computed(() => {
  // 多维散点图不聚合，不显示汇总方式选择
  if (isMultiScatter.value) {
    return false
  }
  return (
    quotaAxis.value?.findIndex(i => curSeriesFormatter.value.id === i.id) === -1 &&
    curSeriesFormatter.value.id !== '-1'
  )
})
const formatterNameEditable = computed(() => {
  return quotaAxis.value?.findIndex(i => curSeriesFormatter.value.id === i.id) !== -1
})
const formatterEditable = computed(() => {
  return (
    showProperty('seriesTooltipFormatter') &&
    (props.chart.yAxis?.length ||
      props.chart.yAxisExt?.length ||
      (isMultiScatter.value && props.chart.xAxis?.some(i => i.groupType === 'q')))
  )
})
const chartViewInstance = computed(() => {
  return chartViewManager.getChartView(props.chart.render, props.chart.type)
})
const AGGREGATION_TYPE = [
  { name: t('chart.sum'), value: 'sum' },
  { name: t('chart.avg'), value: 'avg' },
  { name: t('chart.max'), value: 'max' },
  { name: t('chart.min'), value: 'min' },
  { name: t('chart.stddev_pop'), value: 'stddev_pop' },
  { name: t('chart.var_pop'), value: 'var_pop' },
  { name: t('chart.count'), value: 'count' },
  { name: t('chart.count_distinct'), value: 'count_distinct' }
]
const COUNT_AGGREGATION_TYPE = [
  { name: t('chart.count'), value: 'count' },
  { name: t('chart.count_distinct'), value: 'count_distinct' }
]
const COUNT_DE_TYPE = [0, 1, 5]

const aggregationList = computed(() => {
  if (COUNT_DE_TYPE.includes(curSeriesFormatter.value?.deType)) {
    return COUNT_AGGREGATION_TYPE
  }
  return AGGREGATION_TYPE
})

const isBarRangeTime = computed<boolean>(() => {
  if (props.chart.type === 'bar-range') {
    const tempYAxis = props.chart.yAxis[0]
    const tempYAxisExt = props.chart.yAxisExt[0]
    if (
      (tempYAxis && tempYAxis.groupType === 'd') ||
      (tempYAxisExt && tempYAxisExt.groupType === 'd')
    ) {
      return true
    }
  }
  return false
})

watch(
  [() => props.chart.customAttr.tooltip, () => props.chart.customAttr.tooltip.show],
  () => {
    init()
  },
  { deep: false }
)

const state = reactive({
  tooltipForm: {
    tooltipFormatter: DEFAULT_TOOLTIP.tooltipFormatter,
    carousel: DEFAULT_TOOLTIP.carousel
  } as DeepPartial<ChartTooltipAttr>
})

const selectableFormatters = computed(() =>
  (state.tooltipForm.seriesTooltipFormatter || []).filter(showOption)
)

watch([selectableFormatters, () => props.chart.id], ([formatters]) => {
  // 组合图隐藏非绘图指标后，旧选中项可能失效；其他图表保留原有初始化和选择行为
  if (!props.chart.type.includes('chart-mix')) {
    return
  }
  curSeriesFormatter.value =
    formatters.find(item => item.seriesId === curSeriesFormatter.value?.seriesId) ||
    formatters[0] ||
    {}
})

const fontSizeList = computed(() => {
  const arr = []
  for (let i = 10; i <= 40; i = i + 2) {
    arr.push({
      name: i + '',
      value: i
    })
  }
  for (let i = 50; i <= 200; i = i + 10) {
    arr.push({
      name: i + '',
      value: i
    })
  }
  return arr
})

const changeTooltipAttr = (prop: string, requestData = false, render = true) => {
  // 多序列处理 extTooltip
  if (prop === 'seriesTooltipFormatter') {
    bindEditedTooltipSeries(
      props.chart,
      state.tooltipForm.seriesTooltipFormatter,
      curSeriesFormatter.value
    )
    emit('onExtTooltipChange', extTooltip.value)
  }
  emit('onTooltipChange', { data: state.tooltipForm, requestData, render }, prop)
}

const tableTooltipOptions = computed(() =>
  getTableTooltipFields(props.chart.type, props.chart.xAxis, props.chart.yAxis).map(field => {
    const name = field.chartShowName ?? field.name
    return {
      value: field.dataeaseName,
      label: field.hide ? `${name} (${t('visualization.hidden')})` : name
    }
  })
)
const tableDisplayFields = computed({
  get: () =>
    (state.tooltipForm.tableDisplayFields ?? []).filter(name =>
      tableTooltipOptions.value.some(option => option.value === name)
    ),
  set: (fields: string[]) => {
    state.tooltipForm.tableDisplayFields = fields
    changeTooltipAttr('tableDisplayFields')
  }
})

function changeUnitLanguage(cfg: BaseFormatter, lang, prop: string) {
  onChangeFormatCfgUnitLanguage(cfg, lang)
  changeTooltipAttr(prop)
}

const formatterSelector = ref()
const init = () => {
  const chart = JSON.parse(JSON.stringify(props.chart))
  if (chart.customAttr) {
    const customAttr = JSON.parse(JSON.stringify(chart.customAttr))
    if (customAttr.tooltip) {
      state.tooltipForm = defaultsDeep(customAttr.tooltip, cloneDeep(DEFAULT_TOOLTIP))

      initFormatCfgUnit(state.tooltipForm.tooltipFormatter)

      formatterSelector.value?.blur()
      // 新增图表
      const formatter = state.tooltipForm.seriesTooltipFormatter
      if (isMultiScatter.value) {
        for (let i = formatter.length - 1; i >= 0; i--) {
          if (formatter[i].id === '-1') {
            formatter.splice(i, 1)
          }
        }
      }
      if (!formatter.length) {
        tooltipQuotaData.value?.forEach(i => formatter.push({ ...i, seriesId: i.id, show: false }))
        curSeriesFormatter.value = {}
        return
      }
      formatter.forEach(f => {
        initFormatCfgUnit(f.formatterCfg)
      })
      const seriesAxisMap = formatter.reduce((pre, next) => {
        next.seriesId = next.seriesId ?? next.id
        pre[next.seriesId] = next
        return pre
      }, {})
      if (!curSeriesFormatter?.value || !seriesAxisMap[curSeriesFormatter.value?.seriesId]) {
        curSeriesFormatter.value = {}
        if (formatter[0]) {
          curSeriesFormatter.value = formatter[0]
        }
      } else {
        curSeriesFormatter.value = seriesAxisMap[curSeriesFormatter.value?.seriesId]
      }
    }
  }
}

const showProperty = prop => {
  const instance = chartViewManager.getChartView(props.chart.render, props.chart.type)
  if (instance) {
    return instance.propertyInner['tooltip-selector']?.includes(prop)
  }
  return props.propertyInner?.includes(prop)
}
const tooltipFormatterDisabled = computed(
  () => showProperty('showQuota') && !state.tooltipForm.showQuota
)
const updateSeriesTooltipFormatter = (form: AxisEditForm) => {
  const { axisType, editType } = form
  if (
    !showSeriesTooltipFormatter.value ||
    !state.tooltipForm.seriesTooltipFormatter.length ||
    !tooltipQuotaData.value?.length ||
    !tooltipAxisProp.value.includes(axisType)
  ) {
    return
  }
  switch (editType) {
    case 'add':
      addAxis(form)
      break
    case 'remove':
      removeAxis(form)
      break
    case 'update':
      updateAxis(form)
      break
    default:
      break
  }
  emit('onTooltipChange', { data: state.tooltipForm, render: false }, 'seriesTooltipFormatter')
  emit('onExtTooltipChange', extTooltip.value)
}
const addAxis = (form: AxisEditForm) => {
  const { axis, axisType } = form
  const axisMap = axis.reduce((pre, next) => {
    if (!next) {
      return pre
    }
    const extAxis = next as Axis & { axisType?: AxisType; seriesId?: string }
    extAxis.axisType = axisType
    extAxis.seriesId = `${extAxis.id}-${axisType}`
    pre[extAxis.id] = extAxis
    return pre
  }, {})
  const dupAxis = []
  state.tooltipForm.seriesTooltipFormatter.forEach(ele => {
    if (axisMap[ele.id]) {
      // 数据集中的字段
      ele.show = true
      if (ele.seriesId === ele.id) {
        ele.seriesId = axisMap[ele.id].seriesId
        ele.axisType = axisMap[ele.id].axisType
        ele.summary = axisMap[ele.id].summary
        ele.chartShowName = axisMap[ele.id].chartShowName
      } else {
        // 其他轴已有的字段
        if (dupAxis.findIndex(i => i.id === ele.id) !== -1) {
          return
        }
        const tmp = cloneDeep(axisMap[ele.id])
        tmp.show = true
        dupAxis.push(tmp)
      }
    }
  })
  state.tooltipForm.seriesTooltipFormatter = partition(
    state.tooltipForm.seriesTooltipFormatter.concat(dupAxis),
    ele => quotaAxis.value.findIndex(item => item.id === ele.id) !== -1
  ).flat()
}
const removeAxis = (form: AxisEditForm) => {
  const { axis, axisType } = form
  const axisMap = axis.reduce((pre, next) => {
    if (!next) {
      return pre
    }
    const extAxis = next as Axis & { axisType?: AxisType; seriesId?: string }
    extAxis.axisType = axisType
    extAxis.seriesId = `${extAxis.id}-${axisType}`
    pre[extAxis.seriesId] = extAxis
    return pre
  }, {})
  const quotaIds = tooltipQuotaData.value?.map(i => i.id)
  const formatterDupMap = state.tooltipForm.seriesTooltipFormatter.reduce((pre, next) => {
    if (pre[next.id] !== undefined) {
      pre[`${next.id}-${axisType}`] = true
    } else {
      pre[next.id] = false
    }
    return pre
  }, {})
  state.tooltipForm.seriesTooltipFormatter = state.tooltipForm.seriesTooltipFormatter?.filter(
    i => quotaIds?.includes(i.id) && !formatterDupMap[i.seriesId]
  )
  state.tooltipForm.seriesTooltipFormatter.forEach(ele => {
    if (axisMap[ele.seriesId]) {
      // 数据集中的字段
      ele.show = false
      ele.summary = axisMap[ele.seriesId].summary
      ele.seriesId = ele.id
    }
  })
  state.tooltipForm.seriesTooltipFormatter = partition(
    state.tooltipForm.seriesTooltipFormatter,
    ele => quotaAxis.value.findIndex(item => item.id === ele.id) !== -1
  ).flat()
  if (!quotaAxis.value?.length) {
    curSeriesFormatter.value = {}
    return
  }
  if (axisMap[curSeriesFormatter.value?.seriesId]) {
    curSeriesFormatter.value = state.tooltipForm.seriesTooltipFormatter?.[0]
  }
}
const updateAxis = (form: AxisEditForm) => {
  const { axis, axisType } = form
  const axisMap = axis.reduce((pre, next) => {
    if (!next) {
      return pre
    }
    const extAxis = next as Axis & { axisType?: AxisType; seriesId?: string }
    extAxis.axisType = axisType
    extAxis.seriesId = `${extAxis.id}-${axisType}`
    pre[extAxis.seriesId] = extAxis
    return pre
  }, {})
  state.tooltipForm.seriesTooltipFormatter.forEach(ele => {
    if (axisMap[ele.seriesId]) {
      ele.chartShowName = axisMap[ele.seriesId]?.chartShowName
      ele.summary = axisMap[ele.seriesId]?.summary ?? ele.summary
    }
  })
}
const allFields = computed(() => {
  return defaultTo(props.allFields, [])
    .filter(item => !isMultiScatter.value || item.id !== '-1')
    .map(item => ({
      key: item.dataeaseName,
      name: item.name,
      value: `${item.dataeaseName}@${item.name}`,
      disabled: false
    }))
})
const defaultPlaceholder = computed(() => {
  if (state.tooltipForm.showFields && state.tooltipForm.showFields.length > 0) {
    return state.tooltipForm.showFields
      .filter(field => !isEmpty(field))
      .map(field => {
        const v = field.split('@')
        return v[1] + ': ${' + field.split('@')[1] + '}'
      })
      .join('\n')
  }
  return ''
})
watch(
  () => allFields.value,
  () => {
    if (!showProperty('showFields')) {
      return
    }
    let result = []
    state.tooltipForm.showFields?.forEach(field => {
      if (allFields.value?.map(i => i.value).includes(field)) {
        result.push(field)
      }
    })
    state.tooltipForm.showFields = result
    if (allFields.value.length > 0) {
      changeTooltipAttr('showFields')
    }
  }
)
const showTotalPercent = computed(() => props.chart.type === 'sankey')
onMounted(() => {
  init()
  useEmitt({ name: 'addAxis', callback: updateSeriesTooltipFormatter })
  useEmitt({ name: 'removeAxis', callback: updateSeriesTooltipFormatter })
  useEmitt({ name: 'updateAxis', callback: updateSeriesTooltipFormatter })
  useEmitt({ name: 'chart-type-change', callback: changeChartType })
  useEmitt({ name: 'dataset-change', callback: changeDataset })
})
</script>

<template>
  <el-form
    ref="tooltipForm"
    :disabled="!state.tooltipForm.show"
    :model="state.tooltipForm"
    label-position="top"
    size="small"
  >
    <el-form-item
      :label="t('chart.background') + t('chart.color')"
      class="form-item"
      :class="'form-item-' + themes"
    >
      <el-color-picker
        :effect="themes"
        v-model="state.tooltipForm.backgroundColor"
        class="color-picker-style"
        :predefine="predefineColors"
        @change="changeTooltipAttr('backgroundColor')"
        is-custom
        :trigger-width="108"
      />
    </el-form-item>
    <el-space>
      <el-form-item
        class="form-item"
        :class="'form-item-' + themes"
        v-if="showProperty('color')"
        :label="t('chart.text')"
      >
        <el-color-picker
          :effect="themes"
          v-model="state.tooltipForm.color"
          class="color-picker-style"
          :predefine="predefineColors"
          @change="changeTooltipAttr('color')"
          is-custom
        />
      </el-form-item>

      <el-form-item
        class="form-item"
        :class="'form-item-' + themes"
        v-if="showProperty('fontSize')"
      >
        <template #label>&nbsp;</template>
        <el-tooltip :content="t('chart.font_size')" :effect="toolTip" placement="top">
          <el-select
            size="small"
            style="width: 108px"
            :effect="themes"
            v-model.number="state.tooltipForm.fontSize"
            :placeholder="t('chart.text_fontsize')"
            @change="changeTooltipAttr('fontSize')"
          >
            <el-option
              v-for="option in fontSizeList"
              :key="option.value"
              :label="option.name"
              :value="option.value"
            />
          </el-select>
        </el-tooltip>
      </el-form-item>
    </el-space>

    <el-form-item
      v-if="showProperty('tableDisplayFields') && !batchOptStatus"
      class="form-item"
      :class="'form-item-' + themes"
    >
      <template #label>
        <span class="data-area-label">
          <span style="margin-right: 4px">{{ t('v_query.display_field') }}</span>
          <el-tooltip
            :content="t('chart.merged_cell_tooltip_tip')"
            :effect="toolTip"
            :trigger="['hover', 'focus']"
            placement="bottom"
          >
            <el-icon
              class="hint-icon"
              :class="{ 'hint-icon--dark': themes === 'dark' }"
              tabindex="0"
            >
              <Icon name="icon_info_outlined"><icon_info_outlined class="svg-icon" /></Icon>
            </el-icon>
          </el-tooltip>
        </span>
      </template>
      <el-select
        v-model="tableDisplayFields"
        :effect="themes"
        :tag-effect="toolTip"
        :tag-color="toolTip === 'dark' ? '#434343' : undefined"
        :placeholder="t('chart.pls_select_field')"
        style="width: 100%"
        filterable
        multiple
        clearable
        collapse-tags
        collapse-tags-tooltip
      >
        <el-option
          v-for="option in tableTooltipOptions"
          :key="option.value"
          :value="option.value"
          :label="option.label"
        />
      </el-select>
    </el-form-item>

    <div v-if="showProperty('showFields') && !batchOptStatus && !mobileInPc">
      <el-form-item :label="t('chart.tooltip')" class="form-item" :class="'form-item-' + themes">
        <el-select
          size="small"
          :effect="themes"
          filterable
          multiple
          collapse-tags
          collapse-tags-tooltip
          v-model="state.tooltipForm.showFields"
          @change="changeTooltipAttr('showFields')"
        >
          <el-option
            v-for="option in allFields"
            :key="option.key"
            :label="option.name"
            :value="option.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item v-if="showProperty('customContent')" :class="'form-item-' + themes">
        <template #label>
          <span class="data-area-label">
            <span style="margin-right: 4px">
              {{ t('chart.content_formatter') }}
            </span>
            <el-tooltip class="item" :effect="toolTip" placement="bottom">
              <template #content>
                <div>{{ t('chart.custom_tooltip_content_tip') }}</div>
              </template>
              <el-icon class="hint-icon" :class="{ 'hint-icon--dark': themes === 'dark' }">
                <Icon name="icon_info_outlined"><icon_info_outlined class="svg-icon" /></Icon>
              </el-icon>
            </el-tooltip>
          </span>
        </template>
        <el-input
          style="font-size: smaller; font-weight: normal"
          :effect="themes"
          v-model="state.tooltipForm.customContent"
          type="textarea"
          :autosize="{ minRows: 4, maxRows: 4 }"
          :placeholder="defaultPlaceholder"
          @blur="changeTooltipAttr('customContent')"
        />
      </el-form-item>
    </div>

    <el-form-item
      v-if="showProperty('showQuota')"
      class="form-item form-item-checkbox"
      :class="'form-item-' + themes"
    >
      <el-checkbox
        v-model="state.tooltipForm.showQuota"
        :effect="themes"
        size="small"
        label="quota"
        @change="changeTooltipAttr('showQuota')"
      >
        {{ t('chart.quota') }}
      </el-checkbox>
    </el-form-item>

    <el-form-item
      v-if="showProperty('showBoxPlotDetails')"
      class="form-item form-item-checkbox"
      :class="'form-item-' + themes"
    >
      <el-checkbox
        size="small"
        :effect="themes"
        v-model="state.tooltipForm.showBoxPlotDetails"
        @change="changeTooltipAttr('showBoxPlotDetails')"
      >
        <span class="data-area-label">
          <span style="margin-right: 4px">{{ t('chart.box_plot_show_details') }}</span>
          <el-tooltip :content="t('chart.box_plot_details_tip')" :effect="themes" placement="top">
            <el-icon class="hint-icon" :class="{ 'hint-icon--dark': themes === 'dark' }">
              <Icon name="icon_info_outlined"><icon_info_outlined class="svg-icon" /></Icon>
            </el-icon>
          </el-tooltip>
        </span>
      </el-checkbox>
    </el-form-item>

    <div
      v-if="showProperty('tooltipFormatter') && !isBarRangeTime"
      :style="{ paddingLeft: showProperty('showQuota') ? '22px' : '0' }"
    >
      <el-form-item
        :label="t('chart.value_formatter_type')"
        class="form-item"
        :class="'form-item-' + themes"
      >
        <el-select
          size="small"
          style="width: 100%"
          :effect="props.themes"
          :disabled="tooltipFormatterDisabled"
          v-model="state.tooltipForm.tooltipFormatter.type"
          @change="changeTooltipAttr('tooltipFormatter.type')"
        >
          <el-option
            v-for="type in formatterType"
            :key="type.value"
            :label="t('chart.' + type.name)"
            :value="type.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item
        v-if="state.tooltipForm.tooltipFormatter.type !== 'auto'"
        :label="t('chart.value_formatter_decimal_count')"
        class="form-item"
        :class="'form-item-' + themes"
      >
        <el-input-number
          controls-position="right"
          style="width: 100%"
          :effect="props.themes"
          :disabled="tooltipFormatterDisabled"
          v-model="state.tooltipForm.tooltipFormatter.decimalCount"
          :precision="0"
          :min="0"
          :max="10"
          size="small"
          @change="changeTooltipAttr('tooltipFormatter.decimalCount')"
        />
      </el-form-item>

      <template v-if="state.tooltipForm.tooltipFormatter.type !== 'percent'">
        <el-row :gutter="8">
          <el-col :span="12" v-if="!isEnLocal">
            <el-form-item
              :label="$t('chart.value_formatter_unit_language')"
              class="form-item"
              :class="'form-item-' + themes"
            >
              <el-select
                :disabled="
                  tooltipFormatterDisabled || state.tooltipForm.tooltipFormatter.type === 'percent'
                "
                size="small"
                :effect="themes"
                v-model="state.tooltipForm.tooltipFormatter.unitLanguage"
                :placeholder="$t('chart.pls_select_field')"
                @change="
                  v => changeUnitLanguage(state.tooltipForm.tooltipFormatter, v, 'tooltipFormatter')
                "
              >
                <el-option :label="$t('chart.value_formatter_unit_language_ch')" value="ch" />
                <el-option :label="$t('chart.value_formatter_unit_language_en')" value="en" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="isEnLocal ? 24 : 12">
            <el-form-item
              :label="t('chart.value_formatter_unit')"
              class="form-item"
              :class="'form-item-' + themes"
            >
              <el-select
                :disabled="
                  tooltipFormatterDisabled || state.tooltipForm.tooltipFormatter.type === 'percent'
                "
                :effect="props.themes"
                v-model="state.tooltipForm.tooltipFormatter.unit"
                :placeholder="t('chart.pls_select_field')"
                size="small"
                @change="changeTooltipAttr('tooltipFormatter')"
              >
                <el-option
                  v-for="item in getUnitTypeList(state.tooltipForm.tooltipFormatter.unitLanguage)"
                  :key="item.value"
                  :label="item.name"
                  :value="item.value"
                />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="8">
          <el-col :span="24">
            <el-form-item
              :label="t('chart.value_formatter_suffix')"
              class="form-item"
              :class="'form-item-' + themes"
            >
              <el-input
                :effect="props.themes"
                :disabled="tooltipFormatterDisabled"
                v-model="state.tooltipForm.tooltipFormatter.suffix"
                size="small"
                clearable
                :placeholder="t('commons.input_content')"
                @change="changeTooltipAttr('tooltipFormatter.suffix')"
              />
            </el-form-item>
          </el-col>
        </el-row>
      </template>

      <el-form-item class="form-item" :class="'form-item-' + themes">
        <el-checkbox
          size="small"
          :effect="props.themes"
          :disabled="tooltipFormatterDisabled"
          v-model="state.tooltipForm.tooltipFormatter.thousandSeparator"
          @change="changeTooltipAttr('tooltipFormatter.thousandSeparator')"
          :label="t('chart.value_formatter_thousand_separator')"
        />
      </el-form-item>
      <el-form-item v-if="showTotalPercent" class="form-item" :class="'form-item-' + themes">
        <el-checkbox
          size="small"
          :effect="props.themes"
          :disabled="tooltipFormatterDisabled"
          v-model="state.tooltipForm.tooltipFormatter.showTotalPercent"
          @change="changeTooltipAttr('tooltipFormatter.showTotalPercent')"
          :label="t('chart.value_formatter_total_out_percent')"
        />
      </el-form-item>
    </div>
    <div v-if="showSeriesTooltipFormatter">
      <el-form-item>
        <el-select
          size="small"
          v-model="curSeriesFormatter"
          :disabled="!formatterEditable"
          :effect="themes"
          ref="formatterSelector"
          value-key="seriesId"
          class="series-select"
        >
          <template #prefix>
            <el-icon v-if="curSeriesFormatter.seriesId" style="font-size: 14px">
              <Icon :className="`field-icon-${fieldType[curSeriesFormatter.deType]}`"
                ><component
                  class="svg-icon"
                  :class="`field-icon-${fieldType[curSeriesFormatter.deType]}`"
                  :is="iconFieldMap[fieldType[curSeriesFormatter.deType]]"
                ></component
              ></Icon>
            </el-icon>
          </template>
          <template v-for="item in selectableFormatters" :key="item.seriesId">
            <el-option
              class="series-select-option"
              :value="item"
              :label="getFormatterOptionName(item)"
            >
              <el-icon style="margin-right: 8px">
                <Icon :className="`field-icon-${fieldType[item.deType]}`"
                  ><component
                    class="svg-icon"
                    :class="`field-icon-${fieldType[item.deType]}`"
                    :is="iconFieldMap[fieldType[item.deType]]"
                  ></component
                ></Icon>
              </el-icon>
              {{ getFormatterOptionName(item) }}
            </el-option>
          </template>
        </el-select>
      </el-form-item>
      <template v-if="curSeriesFormatter?.seriesId">
        <el-form-item class="form-item form-item-checkbox" :class="'form-item-' + themes">
          <el-checkbox
            :disabled="!formatterEditable"
            v-model="curSeriesFormatter.show"
            :effect="themes"
            size="small"
            label="quota"
            @change="changeTooltipAttr('seriesTooltipFormatter', true)"
          >
            {{ t('chart.show') }}
          </el-checkbox>
        </el-form-item>
        <div style="padding-left: 22px">
          <el-form-item
            class="form-item"
            :class="'form-item-' + themes"
            :label="t('chart.show_name')"
          >
            <el-input
              :effect="themes"
              size="small"
              :maxlength="20"
              @change="changeTooltipAttr('seriesTooltipFormatter')"
              v-model="curSeriesFormatter.chartShowName"
              :disabled="!curSeriesFormatter.show || formatterNameEditable"
            />
          </el-form-item>
          <el-row v-if="showFormatterSummary">
            <el-col>
              <el-form-item
                :label="t('common.please_select') + t('chart.aggregation')"
                class="form-item"
                :class="'form-item-' + themes"
              >
                <el-select
                  size="small"
                  v-model="curSeriesFormatter.summary"
                  :disabled="!curSeriesFormatter.show"
                  :effect="props.themes"
                  @change="changeTooltipAttr('seriesTooltipFormatter', true)"
                >
                  <el-option
                    v-for="item in aggregationList"
                    :label="item.name"
                    :value="item.value"
                    :key="item.value"
                  />
                </el-select>
              </el-form-item>
            </el-col>
          </el-row>
          <el-form-item
            :label="t('chart.value_formatter_type')"
            class="form-item"
            :class="'form-item-' + themes"
          >
            <el-select
              size="small"
              :disabled="!curSeriesFormatter.show"
              style="width: 100%"
              :effect="props.themes"
              v-model="curSeriesFormatter.formatterCfg.type"
              @change="changeTooltipAttr('seriesTooltipFormatter')"
            >
              <el-option
                v-for="type in formatterType"
                :key="type.value"
                :label="t('chart.' + type.name)"
                :value="type.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item
            v-if="curSeriesFormatter.formatterCfg.type !== 'auto'"
            :label="t('chart.value_formatter_decimal_count')"
            class="form-item"
            :class="'form-item-' + themes"
          >
            <el-input-number
              controls-position="right"
              :disabled="!curSeriesFormatter.show"
              style="width: 100%"
              :effect="props.themes"
              v-model="curSeriesFormatter.formatterCfg.decimalCount"
              :precision="0"
              :min="0"
              :max="10"
              size="small"
              @change="changeTooltipAttr('seriesTooltipFormatter')"
            />
          </el-form-item>

          <template v-if="curSeriesFormatter.formatterCfg.type !== 'percent'">
            <el-row :gutter="8">
              <el-col :span="12" v-if="!isEnLocal">
                <el-form-item
                  :label="$t('chart.value_formatter_unit_language')"
                  class="form-item"
                  :class="'form-item-' + themes"
                >
                  <el-select
                    :disabled="
                      !curSeriesFormatter.show || curSeriesFormatter.formatterCfg.type == 'percent'
                    "
                    size="small"
                    :effect="themes"
                    v-model="curSeriesFormatter.formatterCfg.unitLanguage"
                    :placeholder="$t('chart.pls_select_field')"
                    @change="
                      v =>
                        changeUnitLanguage(
                          curSeriesFormatter.formatterCfg,
                          v,
                          'seriesTooltipFormatter'
                        )
                    "
                  >
                    <el-option :label="$t('chart.value_formatter_unit_language_ch')" value="ch" />
                    <el-option :label="$t('chart.value_formatter_unit_language_en')" value="en" />
                  </el-select>
                </el-form-item>
              </el-col>
              <el-col :span="isEnLocal ? 24 : 12">
                <el-form-item
                  :label="t('chart.value_formatter_unit')"
                  class="form-item"
                  :class="'form-item-' + themes"
                >
                  <el-select
                    :disabled="
                      !curSeriesFormatter.show || curSeriesFormatter.formatterCfg.type == 'percent'
                    "
                    :effect="props.themes"
                    v-model="curSeriesFormatter.formatterCfg.unit"
                    :placeholder="t('chart.pls_select_field')"
                    size="small"
                    @change="changeTooltipAttr('seriesTooltipFormatter')"
                  >
                    <el-option
                      v-for="item in getUnitTypeList(curSeriesFormatter.formatterCfg)"
                      :key="item.value"
                      :label="item.name"
                      :value="item.value"
                    />
                  </el-select>
                </el-form-item>
              </el-col>
            </el-row>
            <el-row :gutter="8">
              <el-col :span="24">
                <el-form-item
                  :label="t('chart.value_formatter_suffix')"
                  class="form-item"
                  :class="'form-item-' + themes"
                >
                  <el-input
                    :disabled="!curSeriesFormatter.show"
                    :effect="props.themes"
                    v-model="curSeriesFormatter.formatterCfg.suffix"
                    maxlength="30"
                    size="small"
                    clearable
                    :placeholder="t('commons.input_content')"
                    @change="changeTooltipAttr('seriesTooltipFormatter')"
                  />
                </el-form-item>
              </el-col>
            </el-row>
          </template>

          <el-form-item class="form-item" :class="'form-item-' + themes">
            <el-checkbox
              :disabled="!curSeriesFormatter.show"
              size="small"
              :effect="props.themes"
              v-model="curSeriesFormatter.formatterCfg.thousandSeparator"
              @change="changeTooltipAttr('seriesTooltipFormatter')"
              :label="t('chart.value_formatter_thousand_separator')"
            />
          </el-form-item>
        </div>
      </template>
    </div>
    <el-form-item class="form-item" :class="'form-item-' + themes" v-show="showProperty('showGap')">
      <el-checkbox
        :effect="themes"
        size="small"
        @change="changeTooltipAttr('showGap')"
        v-model="state.tooltipForm.showGap"
      >
        {{ t('chart.show_gap') }}
      </el-checkbox>
    </el-form-item>
    <div class="carousel" v-if="showProperty('carousel')">
      <el-form-item class="form-item" :class="'form-item-' + themes">
        <el-checkbox
          :effect="themes"
          size="small"
          @change="changeTooltipAttr('carousel')"
          v-model="state.tooltipForm.carousel.enable"
        >
          {{ t('chart.carousel_enable') }}
        </el-checkbox>
      </el-form-item>
      <el-row :gutter="8">
        <el-col :span="12">
          <el-form-item
            :label="t('chart.carousel_stay_time')"
            class="form-item w100"
            :class="'form-item-' + themes"
          >
            <el-input-number
              style="width: 100%"
              :effect="themes"
              controls-position="right"
              :precision="0"
              :min="1"
              :max="600"
              :disabled="!state.tooltipForm.carousel.enable"
              @change="changeTooltipAttr('carousel')"
              v-model="state.tooltipForm.carousel.stayTime"
            />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item
            :label="t('chart.carousel_interval')"
            class="form-item w100"
            :class="'form-item-' + themes"
          >
            <el-input-number
              style="width: 100%"
              :effect="themes"
              controls-position="right"
              :precision="0"
              :min="1"
              :max="600"
              :disabled="!state.tooltipForm.carousel.enable"
              @change="changeTooltipAttr('carousel')"
              v-model="state.tooltipForm.carousel.intervalTime"
            />
          </el-form-item>
        </el-col>
      </el-row>
    </div>
  </el-form>
</template>

<style lang="less" scoped>
.series-select {
  :deep(.ed-select__prefix::after) {
    display: none;
  }
}

.form-item-checkbox {
  margin-bottom: 8px !important;
}
.data-area-label {
  text-align: left;
  position: relative;
  width: 100%;
  display: flex;
  flex-direction: row;
  align-items: center;
}
</style>
