<script lang="ts" setup>
import icon_bold_outlined from '@/assets/svg/icon_bold_outlined.svg'
import icon_italic_outlined from '@/assets/svg/icon_italic_outlined.svg'
import icon_info_outlined from '@/assets/svg/icon_info_outlined.svg'
import { computed, onMounted, PropType, reactive, ref, watch } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import { COLOR_PANEL, DEFAULT_LABEL } from '@/views/chart/components/editor/util/chart'
import { ElFormItem, ElIcon, ElInput, ElSpace } from 'element-plus-secondary'
import {
  isEnLocal,
  formatterType,
  getUnitTypeList,
  initFormatCfgUnit,
  onChangeFormatCfgUnitLanguage
} from '@/views/chart/components/js/formatter'
import { defaultsDeep, cloneDeep, intersection, union, defaultTo, map, isEmpty } from 'lodash-es'
import { includesAny } from '../../util/StringUtils'
import { fieldType } from '@/utils/attr'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { storeToRefs } from 'pinia'
import Icon from '../../../../../../components/icon-custom/src/Icon.vue'
import { iconFieldMap } from '@/components/icon-group/field-list'
import { normalizeMixLabelPosition } from '@/views/chart/components/js/panel/charts/g2/mix/common'

const { t } = useI18n()

const props = defineProps({
  chart: {
    type: Object as PropType<ChartObj>,
    required: true
  },
  dimensionData: {
    type: Array<any>,
    required: false
  },
  quotaData: {
    type: Array<any>,
    required: false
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
const toolTip = computed(() => {
  return props.themes || 'dark'
})
const { batchOptStatus } = storeToRefs(dvMainStore)
watch(
  [() => props.chart.customAttr.label, () => props.chart.customAttr.label.show],
  () => {
    init()
  },
  { deep: false }
)
const yAxis = computed(() => {
  if (props.chart.type.includes('chart-mix') || props.chart.type.includes('bidirectional-bar')) {
    return union(
      defaultTo(
        map(props.chart.yAxis, y => {
          return { ...y, axisType: 'yAxis', seriesId: y.id + '-yAxis' }
        }),
        []
      ),
      defaultTo(
        map(props.chart.yAxisExt, y => {
          return { ...y, axisType: 'yAxisExt', seriesId: y.id + '-yAxisExt' }
        }),
        []
      )
    )
  } else {
    return defaultTo(
      map(props.chart.yAxis, y => {
        return { ...y, axisType: 'yAxis', seriesId: y.id + '-yAxis' }
      }),
      []
    )
  }
})

const yAxisIds = computed(() => {
  return map(yAxis.value, y => y.seriesId)
})

const isAxisSpecificSeries = computed(() => {
  return props.chart.type.includes('chart-mix') || props.chart.type === 'bidirectional-bar'
})

const isMixChart = computed(() =>
  ['chart-mix', 'chart-mix-group', 'chart-mix-stack', 'chart-mix-dual-line'].includes(
    props.chart.type
  )
)

watch(
  [() => yAxisIds.value, () => props.chart.type],
  () => {
    initSeriesLabel()
  },
  { deep: true }
)

const computedIdKey = computed(() => {
  if (isAxisSpecificSeries.value) {
    return 'seriesId'
  }
  return 'id'
})

const curSeriesFormatter = ref<Partial<SeriesFormatter>>({})
const formatterEditable = computed(() => {
  return showProperty('seriesLabelFormatter') && yAxis.value?.length
})
const formatterSelector = ref()
// 初始化系列标签
const initSeriesLabel = () => {
  // 批量设置阶段 没有此标签
  if (!showProperty('seriesLabelFormatter') || batchOptStatus.value) {
    return
  }
  const formatter = state.labelForm.seriesLabelFormatter

  const seriesAxisMap = formatter.reduce((pre, next) => {
    const id = next.seriesId ?? next.id
    const key = isAxisSpecificSeries.value ? id : next.id
    pre[key] = { ...next, seriesId: id }
    return pre
  }, {})
  formatter.splice(0, formatter.length)
  if (!yAxis.value.length) {
    curSeriesFormatter.value = {}
    return
  }
  const migrateSeriesPosition = isMixChart.value && !state.labelForm.seriesLabelPositionEnabled
  let initFlag = migrateSeriesPosition
  const themeColor = dvMainStore.canvasStyleData.dashboard.themeColor
  const axisMap = yAxis.value.reduce((pre, next) => {
    const axisName = props.chart.type.includes('chart-mix')
      ? next.axisType === 'yAxis'
        ? t('chart.left_axis')
        : t('chart.right_axis')
      : props.chart.type === 'bidirectional-bar'
      ? next.axisType === 'yAxis'
        ? t('chart.drag_block_value_axis')
        : t('chart.drag_block_value_axis_ext')
      : ''
    const optionLabel: string = `${next.chartShowName ?? next.name}${
      next.summary !== '' ? '(' + t('chart.' + next.summary) + ')' : ''
    }${axisName ? `(${axisName})` : ''}` as string
    const optionShowName: string = `${next.chartShowName ?? next.name}${
      next.summary !== '' ? '(' + t('chart.' + next.summary) + ')' : ''
    }${axisName ? `(${axisName})` : ''}` as string
    let tmp = {
      ...next,
      optionLabel: optionLabel,
      optionShowName: optionShowName,
      show: true,
      color: themeColor === 'dark' ? '#fff' : '#000',
      fontSize: COMPUTED_DEFAULT_LABEL.value.fontSize,
      showExtremum: false,
      position: 'top'
    } as SeriesFormatter
    const seriesFormatter = seriesAxisMap[next[computedIdKey.value]] ?? seriesAxisMap[next.id]
    if (seriesFormatter) {
      initFormatCfgUnit(seriesFormatter.formatterCfg)
      tmp = {
        ...tmp,
        formatterCfg: seriesFormatter.formatterCfg,
        show: seriesFormatter.show,
        color: seriesFormatter.color,
        fontSize: seriesFormatter.fontSize,
        showExtremum: seriesFormatter.showExtremum,
        position: seriesFormatter.position
      }
    } else {
      initFlag = true
    }
    if (isMixChart.value) {
      tmp.position = normalizeMixLabelPosition(
        migrateSeriesPosition
          ? state.labelForm.position
          : seriesFormatter?.position ?? state.labelForm.position
      )
    }
    formatter.push(tmp)
    next.seriesId = next.seriesId ?? next.id
    pre[next[computedIdKey.value]] = tmp
    return pre
  }, {})
  if (migrateSeriesPosition) {
    state.labelForm.seriesLabelPositionEnabled = true
  }
  // 初始化一下序列数组，用于主题适配
  if (initFlag) {
    changeLabelAttr('seriesLabelFormatter', false)
  }
  if (!curSeriesFormatter.value || !axisMap[curSeriesFormatter.value[computedIdKey.value]]) {
    curSeriesFormatter.value = axisMap[formatter[0][computedIdKey.value]]
    return
  }
  curSeriesFormatter.value = axisMap[curSeriesFormatter.value[computedIdKey.value]]
}

const labelPositionR = [
  { name: t('chart.inside'), value: 'inner' },
  { name: t('chart.outside'), value: 'outer' }
]
const labelPositionH = [
  { name: t('chart.text_pos_left'), value: 'left' },
  { name: t('chart.center'), value: 'middle' },
  { name: t('chart.text_pos_right'), value: 'right' }
]
const labelPositionVList = [
  { name: t('chart.text_pos_top'), value: 'top' },
  { name: t('chart.center'), value: 'middle' },
  { name: t('chart.text_pos_bottom'), value: 'bottom' }
]

const labelPositionV = computed(() => {
  if (['line', 'area-stack', 'area', 'box-plot'].includes(chartType.value)) {
    return labelPositionVList.filter(item => item.value !== 'middle')
  }
  return labelPositionVList
})

const chartType = computed(() => {
  const chart = JSON.parse(JSON.stringify(props.chart))
  return chart?.type
})

const fontSizeList = computed(() => {
  const arr = []
  for (let i = 10; i <= 40; i = i + 2) {
    if (i === 10 && chartType.value === 'liquid') {
      continue
    }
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

const COMPUTED_DEFAULT_LABEL = computed(() => {
  if (chartType.value === 'liquid') {
    return {
      ...DEFAULT_LABEL,
      fontSize: fontSizeList.value[0].value
    }
  }
  return DEFAULT_LABEL
})

const state = reactive<{ labelForm: DeepPartial<ChartLabelAttr> }>({
  labelForm: {
    quotaLabelFormatter: DEFAULT_LABEL.quotaLabelFormatter,
    seriesLabelFormatter: [],
    labelFormatter: DEFAULT_LABEL.labelFormatter,
    conversionTag: DEFAULT_LABEL.conversionTag,
    totalFormatter: DEFAULT_LABEL.totalFormatter,
    proportionSeriesFormatter: DEFAULT_LABEL.proportionSeriesFormatter
  }
})

const emit = defineEmits(['onLabelChange'])
const changeLabelAttr = (prop: string, render = true) => {
  // 上层按属性保存，指标位置与迁移标记需要一同写回
  if (
    isMixChart.value &&
    prop === 'seriesLabelFormatter' &&
    state.labelForm.seriesLabelPositionEnabled
  ) {
    emit('onLabelChange', { data: state.labelForm, render: false }, 'seriesLabelPositionEnabled')
  }
  emit('onLabelChange', { data: state.labelForm, render }, prop)
}

function changeLabelUnitLanguage(cfg: BaseFormatter, lang, prop: string, render = true) {
  onChangeFormatCfgUnitLanguage(cfg, lang)
  changeLabelAttr(prop, render)
}

const init = () => {
  const chart = JSON.parse(JSON.stringify(props.chart))
  if (chart.customAttr) {
    const customAttr = chart.customAttr
    if (customAttr.label) {
      configCompat(customAttr.label)
      state.labelForm = defaultsDeep(customAttr.label, cloneDeep(COMPUTED_DEFAULT_LABEL.value))
      //初始化format单位语言
      initFormatCfgUnit(state.labelForm.labelFormatter)
      initFormatCfgUnit(state.labelForm.quotaLabelFormatter)
      initFormatCfgUnit(state.labelForm.totalFormatter)
      if (chartType.value === 'liquid' && state.labelForm.fontSize < fontSizeList.value[0].value) {
        state.labelForm.fontSize = fontSizeList.value[0].value
      }
      initSeriesLabel()
      formatterSelector.value?.blur()
    }
    //初始化标签位置
    initPosition()
  }
}
const configCompat = (labelAttr: DeepPartial<ChartLabelAttr>) => {
  if (labelAttr.showStackQuota === undefined) {
    labelAttr.showStackQuota = labelAttr.show
  }
}
const checkLabelContent = contentProp => {
  // 漏斗图和水波图允许独立关闭所有标签内容项
  if (chartType.value === 'funnel' || chartType.value === 'liquid') {
    return false
  }
  const propIntersection = intersection(props.propertyInner, [
    'showDimension',
    'showQuota',
    'showProportion'
  ])
  if (!propIntersection?.includes(contentProp)) {
    return false
  }
  let trueCount = 0
  propIntersection?.forEach(prop => {
    state.labelForm?.[prop] && trueCount++
  })
  return trueCount === 1 && state.labelForm?.[contentProp]
}
const showProperty = prop => {
  return props.propertyInner?.includes(prop)
}

const fontToggles = computed(() =>
  [
    { key: 'isBolder' as const, title: t('chart.bolder'), icon: icon_bold_outlined },
    { key: 'isItalic' as const, title: t('chart.italic'), icon: icon_italic_outlined }
  ].filter(item => showProperty(item.key))
)
const toggleFont = (key: 'isBolder' | 'isItalic') => {
  state.labelForm[key] = !state.labelForm[key]
  changeLabelAttr(key)
}

const showEmpty = computed(() => {
  return (
    props.propertyInner.length === 0 ||
    (batchOptStatus.value && showProperty('seriesLabelFormatter'))
  )
})
const showSeriesLabelFormatter = computed(() => {
  return !batchOptStatus.value && showProperty('seriesLabelFormatter')
})
const showDivider = computed(() => {
  const DIVIDER_PROPS = ['labelFormatter', 'showDimension', 'showQuota', 'showProportion']
  return (
    includesAny(props.propertyInner, ...DIVIDER_PROPS) &&
    !isBarRangeTime.value &&
    !isGroupBar.value &&
    !isGauge.value
  )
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
const showPositionH = computed(() => {
  if (showProperty('hPosition')) {
    if (props.chart.type === 'bullet-graph') {
      return props.chart.customAttr.basicStyle.layout === 'horizontal'
    }
    if (props.chart.type !== 'bidirectional-bar') {
      return true
    }
    return props.chart.customAttr.basicStyle.layout === 'horizontal'
  }
  return false
})
const showPositionV = computed(() => {
  if (showProperty('vPosition')) {
    if (props.chart.type === 'bullet-graph') {
      return props.chart.customAttr.basicStyle.layout !== 'horizontal'
    }
    if (props.chart.type !== 'bidirectional-bar' && props.chart.type !== 'bar-group') {
      return true
    }
    return props.chart.customAttr.basicStyle.layout === 'vertical'
  }
  return false
})
function initLayoutPosition() {
  const layout = props.chart.customAttr.basicStyle.layout
  const oldPosition = state?.labelForm?.position
  if (state?.labelForm?.position === 'inner' || state?.labelForm?.position === 'outer') {
    state.labelForm.position = 'middle'
  }
  if (layout === 'horizontal') {
    if (state?.labelForm?.position === 'top') {
      state.labelForm.position = 'right'
    }
    if (state?.labelForm?.position === 'bottom') {
      state.labelForm.position = 'left'
    }
  } else {
    if (state?.labelForm?.position === 'left') {
      state.labelForm.position = 'bottom'
    }
    if (state?.labelForm?.position === 'right') {
      state.labelForm.position = 'top'
    }
  }
  if (oldPosition !== state.labelForm.position) {
    changeLabelAttr('position')
  }
}
function initBidirectionalBarPosition() {
  if (chartType.value === 'bidirectional-bar') {
    initLayoutPosition()
  }
}

function initPosition() {
  if (chartType.value === 'bidirectional-bar') {
    initBidirectionalBarPosition()
  } else if (chartType.value === 'bullet-graph') {
    initLayoutPosition()
  } else {
    const oldPosition = state?.labelForm?.position
    if (showProperty('rPosition')) {
      if (state?.labelForm?.position !== 'inner') {
        state.labelForm.position = 'outer'
      }
    } else if (showProperty('hPosition')) {
      if (state?.labelForm?.position === 'top') {
        state.labelForm.position = 'right'
      } else if (state?.labelForm?.position === 'bottom') {
        state.labelForm.position = 'left'
      } else if (state?.labelForm?.position === 'inner' || state?.labelForm?.position === 'outer') {
        state.labelForm.position = 'middle'
      }
    } else if (chartType.value === 'box-plot') {
      state.labelForm.position = oldPosition === 'bottom' ? 'bottom' : 'top'
    } else if (showProperty('vPosition')) {
      if (state?.labelForm?.position === 'left') {
        state.labelForm.position = 'bottom'
      } else if (state?.labelForm?.position === 'right') {
        state.labelForm.position = 'top'
      } else if (state?.labelForm?.position === 'inner' || state?.labelForm?.position === 'outer') {
        state.labelForm.position = 'middle'
      }
    }
    if (oldPosition !== state.labelForm.position) {
      changeLabelAttr('position')
    }
  }
}

watch(
  () => props.chart.customAttr.basicStyle.layout,
  () => {
    initBidirectionalBarPosition()
    if (chartType.value === 'bullet-graph') {
      initLayoutPosition()
    }
  },
  { deep: true }
)

watch(chartType, () => {
  initPosition()
})

const allFields = computed(() => {
  return defaultTo(props.allFields, []).map(item => ({
    key: item.dataeaseName,
    name: item.name,
    value: `${item.dataeaseName}@${item.name}`,
    disabled: false
  }))
})

const defaultPlaceholder = computed(() => {
  if (state.labelForm.showFields && state.labelForm.showFields.length > 0) {
    return state.labelForm.showFields
      .filter(field => !isEmpty(field))
      ?.map(field => {
        return '${' + field.split('@')[1] + '}'
      })
      .join(',')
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
    state.labelForm.showFields?.forEach(field => {
      if (allFields.value?.map(i => i.value).includes(field)) {
        result.push(field)
      }
    })
    state.labelForm.showFields = result
    if (allFields.value.length > 0) {
      changeLabelAttr('showFields')
    }
  }
)
onMounted(() => {
  init()
})
const isGroupBar = computed(() => {
  return props.chart.type === 'bar-group'
})
const conversionPrecision = [
  { name: t('chart.reserve_zero'), value: 0 },
  { name: t('chart.reserve_one'), value: 1 },
  { name: t('chart.reserve_two'), value: 2 }
]
const noFullDisplay = computed(() => {
  return !['liquid', 'gauge', 'indicator'].includes(props.chart.type)
})
const isGauge = computed(() => {
  return props.chart.type === 'gauge'
})
const isProgressBar = computed(() => {
  return props.chart.type === 'progress-bar'
})
</script>

<template>
  <el-form
    ref="labelForm"
    :disabled="!state.labelForm.show"
    :model="state.labelForm"
    label-position="top"
    size="small"
  >
    <el-row v-show="showEmpty" style="margin-bottom: 12px">
      {{ t('chart.no_other_configurable_properties') }}</el-row
    >
    <div>
      <el-form-item v-if="noFullDisplay" class="form-item" :class="'form-item-' + themes">
        <el-checkbox
          size="small"
          :effect="themes"
          v-model="state.labelForm.fullDisplay"
          @change="changeLabelAttr('fullDisplay')"
          :label="t('chart.full_display')"
        />
      </el-form-item>
      <el-form-item
        v-if="showProperty('showStackQuota')"
        class="form-item"
        :class="'form-item-' + themes"
        style="display: inline-block; margin-right: 8px"
      >
        <el-checkbox
          size="small"
          :effect="themes"
          v-model="state.labelForm.showStackQuota"
          @change="changeLabelAttr('showStackQuota')"
          :label="t('chart.quota')"
        />
      </el-form-item>
      <el-form-item
        v-if="showProperty('showTotal')"
        class="form-item"
        :class="'form-item-' + themes"
        style="display: inline-block"
      >
        <el-checkbox
          size="small"
          :effect="themes"
          v-model="state.labelForm.showTotal"
          @change="changeLabelAttr('showTotal')"
          :label="t('chart.total_show')"
        />
      </el-form-item>
    </div>
    <div v-if="!isGroupBar && !isGauge">
      <el-space>
        <el-form-item
          class="form-item"
          :class="'form-item-' + themes"
          v-if="showProperty('color')"
          :label="t('chart.text')"
        >
          <el-color-picker
            :effect="themes"
            v-model="state.labelForm.color"
            class="color-picker-style"
            :predefine="COLOR_PANEL"
            @change="changeLabelAttr('color')"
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
              :style="{ width: fontToggles.length ? '64px' : '108px' }"
              :effect="themes"
              v-model.number="state.labelForm.fontSize"
              :placeholder="t('chart.text_fontsize')"
              @change="changeLabelAttr('fontSize')"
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
        <el-form-item
          v-for="item in fontToggles"
          :key="item.key"
          class="form-item"
          :class="'form-item-' + themes"
        >
          <template #label>&nbsp;</template>
          <el-tooltip :content="item.title" :effect="toolTip" placement="top">
            <button
              type="button"
              class="label-font-toggle"
              :class="{ dark: themes === 'dark' }"
              :aria-label="item.title"
              :aria-pressed="!!state.labelForm[item.key]"
              :disabled="!state.labelForm.show"
              @click="toggleFont(item.key)"
            >
              <el-icon><component :is="item.icon" class="svg-icon" /></el-icon>
            </button>
          </el-tooltip>
        </el-form-item>
      </el-space>
    </div>
    <div v-if="showProperty('showFields') && !batchOptStatus">
      <el-form-item :label="t('chart.label')" class="form-item" :class="'form-item-' + themes">
        <el-select
          size="small"
          :effect="themes"
          filterable
          multiple
          collapse-tags
          collapse-tags-tooltip
          v-model="state.labelForm.showFields"
          @change="changeLabelAttr('showFields')"
        >
          <el-option
            v-for="option in allFields"
            :key="option.key"
            :label="option.name"
            :value="option.value"
            :disabled="option.disabled"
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
                <div>{{ t('chart.custom_label_content_tip') }}</div>
              </template>
              <el-icon class="hint-icon" :class="{ 'hint-icon--dark': themes === 'dark' }">
                <Icon name="icon_info_outlined"><icon_info_outlined class="svg-icon" /></Icon>
              </el-icon>
            </el-tooltip>
          </span>
        </template>
        <el-input
          style="font-size: smaller; font-weight: normal"
          v-model="state.labelForm.customContent"
          :effect="themes"
          type="textarea"
          :autosize="{ minRows: 4, maxRows: 4 }"
          :placeholder="defaultPlaceholder"
          @blur="changeLabelAttr('customContent')"
        />
      </el-form-item>
    </div>
    <el-form-item
      v-if="showProperty('rPosition')"
      :label="t('chart.label')"
      class="form-item"
      :class="'form-item-' + themes"
    >
      <el-select
        size="small"
        :effect="themes"
        v-model="state.labelForm.position"
        :placeholder="t('chart.label_position')"
        @change="changeLabelAttr('position')"
      >
        <el-option
          v-for="option in labelPositionR"
          :key="option.value"
          :label="option.name"
          :value="option.value"
        />
      </el-select>
    </el-form-item>
    <el-form-item
      v-if="showPositionH"
      :label="t('chart.label_position')"
      class="form-item"
      :class="'form-item-' + themes"
    >
      <el-select
        size="small"
        :effect="themes"
        v-model="state.labelForm.position"
        :placeholder="t('chart.label_position')"
        @change="changeLabelAttr('position')"
      >
        <el-option
          v-for="option in labelPositionH"
          :key="option.value"
          :label="option.name"
          :value="option.value"
        />
      </el-select>
    </el-form-item>
    <el-form-item
      v-if="showPositionV"
      class="form-item"
      :class="'form-item-' + themes"
      :label="t('chart.label_position')"
    >
      <el-select
        v-model="state.labelForm.position"
        size="small"
        :effect="themes"
        :placeholder="t('chart.label_position')"
        @change="changeLabelAttr('position')"
      >
        <el-option
          v-for="option in labelPositionV"
          :key="option.value"
          :label="option.name"
          :value="option.value"
        />
      </el-select>
    </el-form-item>
    <el-divider
      class="m-divider"
      :class="{ 'divider-dark': themes === 'dark' }"
      v-if="showDivider"
    />
    <template v-if="showProperty('labelFormatter') && !isBarRangeTime && !isGroupBar && !isGauge">
      <el-form-item
        :label="$t('chart.value_formatter_type')"
        class="form-item"
        :class="'form-item-' + themes"
      >
        <el-select
          size="small"
          :effect="themes"
          v-model="state.labelForm.labelFormatter.type"
          @change="changeLabelAttr('labelFormatter.type')"
        >
          <el-option
            v-for="type in formatterType"
            :key="type.value"
            :label="$t('chart.' + type.name)"
            :value="type.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item
        v-if="state.labelForm.labelFormatter && state.labelForm.labelFormatter.type !== 'auto'"
        :label="$t('chart.value_formatter_decimal_count')"
        class="form-item"
        :class="'form-item-' + themes"
      >
        <el-input-number
          controls-position="right"
          :effect="themes"
          v-model="state.labelForm.labelFormatter.decimalCount"
          :precision="0"
          :min="0"
          :max="10"
          @change="changeLabelAttr('labelFormatter.decimalCount')"
        />
      </el-form-item>

      <template
        v-if="state.labelForm.labelFormatter && state.labelForm.labelFormatter.type !== 'percent'"
      >
        <el-row :gutter="8">
          <el-col :span="12" v-if="!isEnLocal">
            <el-form-item
              :label="$t('chart.value_formatter_unit_language')"
              class="form-item"
              :class="'form-item-' + themes"
            >
              <el-select
                size="small"
                :effect="themes"
                v-model="state.labelForm.labelFormatter.unitLanguage"
                :placeholder="$t('chart.pls_select_field')"
                @change="
                  v => changeLabelUnitLanguage(state.labelForm.labelFormatter, v, 'labelFormatter')
                "
              >
                <el-option :label="$t('chart.value_formatter_unit_language_ch')" value="ch" />
                <el-option :label="$t('chart.value_formatter_unit_language_en')" value="en" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="isEnLocal ? 24 : 12">
            <el-form-item
              :label="$t('chart.value_formatter_unit')"
              class="form-item"
              :class="'form-item-' + themes"
            >
              <el-select
                size="small"
                :effect="themes"
                v-model="state.labelForm.labelFormatter.unit"
                :placeholder="$t('chart.pls_select_field')"
                @change="changeLabelAttr('labelFormatter')"
              >
                <el-option
                  v-for="item in getUnitTypeList(state.labelForm.labelFormatter.unitLanguage)"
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
              :label="$t('chart.value_formatter_suffix')"
              class="form-item"
              :class="'form-item-' + themes"
            >
              <el-input
                :effect="themes"
                v-model="state.labelForm.labelFormatter.suffix"
                clearable
                :placeholder="$t('commons.input_content')"
                @change="changeLabelAttr('labelFormatter.suffix')"
              />
            </el-form-item>
          </el-col>
        </el-row>
      </template>

      <el-form-item class="form-item" :class="'form-item-' + themes">
        <el-checkbox
          size="small"
          :effect="themes"
          v-model="state.labelForm.labelFormatter.thousandSeparator"
          @change="changeLabelAttr('labelFormatter.thousandSeparator')"
          :label="t('chart.value_formatter_thousand_separator')"
        />
      </el-form-item>
    </template>
    <template v-if="false && showProperty('totalFormatter')">
      <el-divider class="m-divider" :class="{ 'divider-dark': themes === 'dark' }" />
      <div v-show="state.labelForm.showTotal">
        <el-space>
          <el-form-item
            class="form-item"
            :class="'form-item-' + themes"
            v-if="showProperty('totalColor')"
            :label="t('chart.text')"
          >
            <el-color-picker
              :effect="themes"
              v-model="state.labelForm.totalColor"
              class="color-picker-style"
              :predefine="COLOR_PANEL"
              @change="changeLabelAttr('totalColor')"
              is-custom
            />
          </el-form-item>
          <el-form-item
            class="form-item"
            :class="'form-item-' + themes"
            v-if="showProperty('totalFontSize')"
          >
            <template #label>&nbsp;</template>
            <el-tooltip :content="t('chart.font_size')" :effect="toolTip" placement="top">
              <el-select
                size="small"
                style="width: 108px"
                :effect="themes"
                v-model.number="state.labelForm.totalFontSize"
                :placeholder="t('chart.text_fontsize')"
                @change="changeLabelAttr('totalFontSize')"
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
          :label="$t('chart.value_formatter_type')"
          class="form-item"
          :class="'form-item-' + themes"
        >
          <el-select
            size="small"
            :effect="themes"
            v-model="state.labelForm.totalFormatter.type"
            @change="changeLabelAttr('totalFormatter.type')"
          >
            <el-option
              v-for="type in formatterType"
              :key="type.value"
              :label="$t('chart.' + type.name)"
              :value="type.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item
          v-if="state.labelForm.totalFormatter && state.labelForm.totalFormatter.type !== 'auto'"
          :label="$t('chart.value_formatter_decimal_count')"
          class="form-item"
          :class="'form-item-' + themes"
        >
          <el-input-number
            controls-position="right"
            :effect="themes"
            v-model="state.labelForm.totalFormatter.decimalCount"
            :precision="0"
            :min="0"
            :max="10"
            @change="changeLabelAttr('totalFormatter.decimalCount')"
          />
        </el-form-item>

        <template
          v-if="state.labelForm.totalFormatter && state.labelForm.totalFormatter.type !== 'percent'"
        >
          <el-row :gutter="8">
            <el-col :span="12" v-if="!isEnLocal">
              <el-form-item
                :label="$t('chart.value_formatter_unit_language')"
                class="form-item"
                :class="'form-item-' + themes"
              >
                <el-select
                  size="small"
                  :effect="themes"
                  v-model="state.labelForm.totalFormatter.unitLanguage"
                  :placeholder="$t('chart.pls_select_field')"
                  @change="
                    v =>
                      changeLabelUnitLanguage(state.labelForm.totalFormatter, v, 'totalFormatter')
                  "
                >
                  <el-option :label="$t('chart.value_formatter_unit_language_ch')" value="ch" />
                  <el-option :label="$t('chart.value_formatter_unit_language_en')" value="en" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="isEnLocal ? 24 : 12">
              <el-form-item
                :label="$t('chart.value_formatter_unit')"
                class="form-item"
                :class="'form-item-' + themes"
              >
                <el-select
                  size="small"
                  :effect="themes"
                  v-model="state.labelForm.totalFormatter.unit"
                  :placeholder="$t('chart.pls_select_field')"
                  @change="changeLabelAttr('totalFormatter')"
                >
                  <el-option
                    v-for="item in getUnitTypeList(state.labelForm.totalFormatter.unitLanguage)"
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
                :label="$t('chart.value_formatter_suffix')"
                class="form-item"
                :class="'form-item-' + themes"
              >
                <el-input
                  :effect="themes"
                  v-model="state.labelForm.totalFormatter.suffix"
                  clearable
                  :placeholder="$t('commons.input_content')"
                  @change="changeLabelAttr('totalFormatter.suffix')"
                />
              </el-form-item>
            </el-col>
          </el-row>
        </template>

        <el-form-item class="form-item" :class="'form-item-' + themes">
          <el-checkbox
            size="small"
            :effect="themes"
            v-model="state.labelForm.totalFormatter.thousandSeparator"
            @change="changeLabelAttr('totalFormatter.thousandSeparator')"
            :label="t('chart.value_formatter_thousand_separator')"
          />
        </el-form-item>
      </div>
    </template>

    <el-form-item
      class="form-item"
      :class="'form-item-' + themes"
      v-if="showProperty('showDimension')"
    >
      <el-checkbox
        v-model="state.labelForm.showDimension"
        :effect="themes"
        :disabled="checkLabelContent('showDimension')"
        size="small"
        label="dimension"
        @change="changeLabelAttr('showDimension')"
      >
        {{ t('chart.dimension') }}
      </el-checkbox>
    </el-form-item>
    <template v-if="showProperty('showQuota')">
      <el-form-item class="form-item form-item-checkbox" :class="'form-item-' + themes">
        <el-checkbox
          v-model="state.labelForm.showQuota"
          :effect="themes"
          :disabled="isProgressBar ? false : checkLabelContent('showQuota')"
          size="small"
          label="quota"
          @change="changeLabelAttr('showQuota')"
        >
          {{ t('chart.quota') }}
        </el-checkbox>
      </el-form-item>

      <div style="padding-left: 22px">
        <el-form-item
          :label="t('chart.value_formatter_type')"
          class="form-item"
          :class="'form-item-' + themes"
        >
          <el-select
            size="small"
            :disabled="!state.labelForm.showQuota"
            style="width: 100%"
            :effect="themes"
            v-model="state.labelForm.quotaLabelFormatter.type"
            @change="changeLabelAttr('quotaLabelFormatter.type')"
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
          v-if="
            state.labelForm.quotaLabelFormatter &&
            state.labelForm.quotaLabelFormatter.type !== 'auto'
          "
          :label="t('chart.value_formatter_decimal_count')"
          class="form-item"
          :class="'form-item-' + themes"
        >
          <el-input-number
            controls-position="right"
            :disabled="!state.labelForm.showQuota"
            style="width: 100%"
            :effect="themes"
            v-model="state.labelForm.quotaLabelFormatter.decimalCount"
            :precision="0"
            :min="0"
            :max="10"
            size="small"
            @change="changeLabelAttr('quotaLabelFormatter.decimalCount')"
          />
        </el-form-item>

        <template
          v-if="
            state.labelForm.quotaLabelFormatter &&
            state.labelForm.quotaLabelFormatter.type !== 'percent'
          "
        >
          <el-row :gutter="8">
            <el-col :span="12" v-if="!isEnLocal">
              <el-form-item
                :label="$t('chart.value_formatter_unit_language')"
                class="form-item"
                :class="'form-item-' + themes"
              >
                <el-select
                  :disabled="!state.labelForm.showQuota"
                  size="small"
                  :effect="themes"
                  v-model="state.labelForm.quotaLabelFormatter.unitLanguage"
                  :placeholder="$t('chart.pls_select_field')"
                  @change="
                    v =>
                      changeLabelUnitLanguage(
                        state.labelForm.quotaLabelFormatter,
                        v,
                        'quotaLabelFormatter'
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
                  :disabled="!state.labelForm.showQuota"
                  :effect="themes"
                  v-model="state.labelForm.quotaLabelFormatter.unit"
                  :placeholder="t('chart.pls_select_field')"
                  size="small"
                  @change="changeLabelAttr('quotaLabelFormatter')"
                >
                  <el-option
                    v-for="item in getUnitTypeList(
                      state.labelForm.quotaLabelFormatter.unitLanguage
                    )"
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
                  :disabled="!state.labelForm.showQuota"
                  :effect="themes"
                  v-model="state.labelForm.quotaLabelFormatter.suffix"
                  size="small"
                  clearable
                  :placeholder="t('commons.input_content')"
                  @change="changeLabelAttr('quotaLabelFormatter.suffix')"
                />
              </el-form-item>
            </el-col>
          </el-row>
        </template>

        <el-form-item class="form-item" :class="'form-item-' + themes">
          <el-checkbox
            :disabled="!state.labelForm.showQuota"
            size="small"
            :effect="themes"
            v-model="state.labelForm.quotaLabelFormatter.thousandSeparator"
            @change="changeLabelAttr('quotaLabelFormatter.thousandSeparator')"
            :label="t('chart.value_formatter_thousand_separator')"
          />
        </el-form-item>
      </div>
    </template>
    <template v-if="showProperty('showProportion')">
      <el-form-item class="form-item form-item-checkbox" :class="'form-item-' + themes">
        <el-checkbox
          v-model="state.labelForm.showProportion"
          :effect="themes"
          :disabled="isProgressBar ? false : checkLabelContent('showProportion')"
          size="small"
          label="proportion"
          @change="changeLabelAttr('showProportion')"
        >
          {{ isProgressBar ? t('chart.value_formatter_percent') : t('chart.proportion') }}
        </el-checkbox>
      </el-form-item>
      <div style="padding-left: 22px">
        <el-form-item
          :label="t('chart.label_reserve_decimal_count')"
          class="form-item"
          :class="'form-item-' + themes"
        >
          <el-select
            size="small"
            :effect="themes"
            :disabled="!state.labelForm.showProportion"
            v-model="state.labelForm.reserveDecimalCount"
            @change="changeLabelAttr('reserveDecimalCount')"
          >
            <el-option :label="t('chart.reserve_zero')" :value="0" />
            <el-option :label="t('chart.reserve_one')" :value="1" />
            <el-option :label="t('chart.reserve_two')" :value="2" />
          </el-select>
        </el-form-item>
      </div>
    </template>
    <el-form-item
      v-if="showProperty('reserveDecimalCount')"
      :label="t('chart.label_reserve_decimal_count')"
      class="form-item"
      :class="'form-item-' + themes"
    >
      <el-select
        size="small"
        :effect="themes"
        v-model="state.labelForm.reserveDecimalCount"
        @change="changeLabelAttr('reserveDecimalCount')"
      >
        <el-option :label="t('chart.reserve_zero')" :value="0" />
        <el-option :label="t('chart.reserve_one')" :value="1" />
        <el-option :label="t('chart.reserve_two')" :value="2" />
      </el-select>
    </el-form-item>
    <div v-if="showSeriesLabelFormatter">
      <el-form-item class="form-item" :class="'form-item-' + themes">
        <el-select
          v-model="curSeriesFormatter"
          :effect="themes"
          :teleported="false"
          :disabled="!formatterEditable"
          ref="formatterSelector"
          :value-key="computedIdKey"
          class="series-select"
          size="small"
        >
          <template #prefix>
            <el-icon v-if="curSeriesFormatter[computedIdKey]" style="font-size: 14px">
              <Icon :className="`field-icon-${fieldType[curSeriesFormatter.deType]}`"
                ><component
                  :class="`field-icon-${fieldType[curSeriesFormatter.deType]}`"
                  class="svg-icon"
                  :is="iconFieldMap[fieldType[curSeriesFormatter.deType]]"
                ></component
              ></Icon>
            </el-icon>
          </template>
          <template v-for="item in state.labelForm.seriesLabelFormatter" :key="item[computedIdKey]">
            <el-option class="series-select-option" :value="item" :label="item.optionLabel">
              <el-icon style="margin-right: 8px">
                <Icon :className="`field-icon-${fieldType[item.deType]}`"
                  ><component
                    :class="`field-icon-${fieldType[item.deType]}`"
                    class="svg-icon"
                    :is="iconFieldMap[fieldType[item.deType]]"
                  ></component
                ></Icon>
              </el-icon>
              {{ item.optionShowName }}
            </el-option>
          </template>
        </el-select>
      </el-form-item>
      <template v-if="curSeriesFormatter?.id">
        <el-form-item class="form-item form-item-checkbox" :class="'form-item-' + themes">
          <el-checkbox
            :effect="themes"
            size="small"
            @change="changeLabelAttr('seriesLabelFormatter')"
            v-model="curSeriesFormatter.show"
            label="quota"
          >
            {{ t('chart.show_label') }}
          </el-checkbox>
        </el-form-item>

        <div style="padding-left: 22px">
          <el-form-item
            v-if="showProperty('seriesLabelVPosition')"
            class="form-item"
            :class="'form-item-' + themes"
            :label="t('chart.position')"
          >
            <el-select
              :disabled="!curSeriesFormatter.show"
              size="small"
              :effect="themes"
              v-model="curSeriesFormatter.position"
              :placeholder="t('chart.label_position')"
              @change="changeLabelAttr('seriesLabelFormatter')"
            >
              <el-option
                v-for="option in labelPositionV"
                :key="option.value"
                :label="option.name"
                :value="option.value"
              />
            </el-select>
          </el-form-item>
          <el-space>
            <el-form-item class="form-item" :class="'form-item-' + themes" :label="t('chart.text')">
              <el-color-picker
                :disabled="!curSeriesFormatter.show"
                style="width: 100%"
                :effect="themes"
                v-model="curSeriesFormatter.color"
                class="color-picker-style"
                :predefine="COLOR_PANEL"
                @change="changeLabelAttr('seriesLabelFormatter')"
                is-custom
              />
            </el-form-item>
            <el-form-item class="form-item" :class="'form-item-' + themes">
              <template #label>&nbsp;</template>
              <el-tooltip :content="t('chart.font_size')" :effect="toolTip" placement="top">
                <el-select
                  size="small"
                  :disabled="!curSeriesFormatter.show"
                  style="width: 108px"
                  :effect="themes"
                  v-model.number="curSeriesFormatter.fontSize"
                  :placeholder="t('chart.text_fontsize')"
                  @change="changeLabelAttr('seriesLabelFormatter')"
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
            :label="t('chart.value_formatter_type')"
            class="form-item"
            :class="'form-item-' + themes"
            v-if="curSeriesFormatter.formatterCfg"
          >
            <el-select
              size="small"
              :disabled="!curSeriesFormatter.show"
              style="width: 100%"
              :effect="props.themes"
              v-model="curSeriesFormatter.formatterCfg.type"
              @change="changeLabelAttr('seriesLabelFormatter')"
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
            v-if="
              curSeriesFormatter.formatterCfg && curSeriesFormatter.formatterCfg.type !== 'auto'
            "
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
              @change="changeLabelAttr('seriesLabelFormatter')"
            />
          </el-form-item>

          <template
            v-if="
              curSeriesFormatter.show &&
              curSeriesFormatter.formatterCfg &&
              curSeriesFormatter.formatterCfg.type !== 'percent'
            "
          >
            <el-row :gutter="8">
              <el-col :span="12" v-if="!isEnLocal">
                <el-form-item
                  :label="$t('chart.value_formatter_unit_language')"
                  class="form-item"
                  :class="'form-item-' + themes"
                >
                  <el-select
                    :disabled="!curSeriesFormatter.show"
                    size="small"
                    :effect="themes"
                    v-model="curSeriesFormatter.formatterCfg.unitLanguage"
                    :placeholder="$t('chart.pls_select_field')"
                    @change="
                      v =>
                        changeLabelUnitLanguage(
                          curSeriesFormatter.formatterCfg,
                          v,
                          'seriesLabelFormatter'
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
                    :disabled="!curSeriesFormatter.show"
                    :effect="props.themes"
                    v-model="curSeriesFormatter.formatterCfg.unit"
                    :placeholder="t('chart.pls_select_field')"
                    size="small"
                    @change="changeLabelAttr('seriesLabelFormatter')"
                  >
                    <el-option
                      v-for="item in getUnitTypeList(curSeriesFormatter.formatterCfg.unitLanguage)"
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
                    size="small"
                    maxlength="30"
                    clearable
                    :placeholder="t('commons.input_content')"
                    @change="changeLabelAttr('seriesLabelFormatter')"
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
              @change="changeLabelAttr('seriesLabelFormatter')"
              :label="t('chart.value_formatter_thousand_separator')"
            />
          </el-form-item>
        </div>
        <el-form-item
          class="form-item form-item-checkbox"
          :class="'form-item-' + themes"
          v-if="showProperty('showExtremum')"
        >
          <el-checkbox
            :effect="themes"
            size="small"
            @change="changeLabelAttr('seriesLabelFormatter')"
            v-model="curSeriesFormatter.showExtremum"
            label="quota"
          >
            {{ t('chart.show_extremum') }}
          </el-checkbox>
        </el-form-item>
      </template>
    </div>
    <template v-if="isGroupBar">
      <el-form-item class="form-item form-item-checkbox" :class="'form-item-' + themes">
        <el-checkbox
          :effect="themes"
          size="small"
          @change="changeLabelAttr('childrenShow')"
          v-model="state.labelForm.childrenShow"
          label="quota"
        >
          {{ t('chart.show_label') }}
        </el-checkbox>
      </el-form-item>
      <div style="padding-left: 22px">
        <el-space>
          <el-form-item
            class="form-item"
            :class="'form-item-' + themes"
            v-if="showProperty('color')"
            :label="t('chart.text')"
          >
            <el-color-picker
              :disabled="!state.labelForm.childrenShow"
              :effect="themes"
              v-model="state.labelForm.color"
              class="color-picker-style"
              :predefine="COLOR_PANEL"
              @change="changeLabelAttr('color')"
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
                :disabled="!state.labelForm.childrenShow"
                size="small"
                style="width: 108px"
                :effect="themes"
                v-model.number="state.labelForm.fontSize"
                :placeholder="t('chart.text_fontsize')"
                @change="changeLabelAttr('fontSize')"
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
          v-if="showProperty('vPosition')"
          class="form-item"
          :class="'form-item-' + themes"
        >
          <template #label>
            {{ t('chart.label_position') }}
            <el-tooltip
              class="item"
              :effect="toolTip"
              placement="top"
              v-if="chart.type.includes('chart-mix')"
            >
              <template #content>
                <span v-dompurify-html="t('chart.chart_mix_label_only_left')"></span>
              </template>
              <span style="vertical-align: middle">
                <el-icon style="cursor: pointer">
                  <Icon name="icon_info_outlined"><icon_info_outlined class="svg-icon" /></Icon>
                </el-icon>
              </span>
            </el-tooltip>
          </template>
          <el-select
            :disabled="!state.labelForm.childrenShow"
            size="small"
            :effect="themes"
            v-model="state.labelForm.position"
            :placeholder="t('chart.label_position')"
            @change="changeLabelAttr('position')"
          >
            <el-option
              v-for="option in labelPositionV"
              :key="option.value"
              :label="option.name"
              :value="option.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item
          :label="$t('chart.value_formatter_type')"
          class="form-item"
          :class="'form-item-' + themes"
        >
          <el-select
            :disabled="!state.labelForm.childrenShow"
            size="small"
            :effect="themes"
            v-model="state.labelForm.labelFormatter.type"
            @change="changeLabelAttr('labelFormatter.type')"
          >
            <el-option
              v-for="type in formatterType"
              :key="type.value"
              :label="$t('chart.' + type.name)"
              :value="type.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item
          v-if="state.labelForm.labelFormatter && state.labelForm.labelFormatter.type !== 'auto'"
          :label="$t('chart.value_formatter_decimal_count')"
          class="form-item"
          :class="'form-item-' + themes"
        >
          <el-input-number
            :disabled="!state.labelForm.childrenShow"
            controls-position="right"
            :effect="themes"
            v-model="state.labelForm.labelFormatter.decimalCount"
            :precision="0"
            :min="0"
            :max="10"
            @change="changeLabelAttr('labelFormatter.decimalCount')"
          />
        </el-form-item>

        <template
          v-if="state.labelForm.labelFormatter && state.labelForm.labelFormatter.type !== 'percent'"
        >
          <el-row :gutter="8">
            <el-col :span="12" v-if="!isEnLocal">
              <el-form-item
                :label="$t('chart.value_formatter_unit_language')"
                class="form-item"
                :class="'form-item-' + themes"
              >
                <el-select
                  :disabled="!state.labelForm.childrenShow"
                  size="small"
                  :effect="themes"
                  v-model="state.labelForm.labelFormatter.unitLanguage"
                  :placeholder="$t('chart.pls_select_field')"
                  @change="
                    v =>
                      changeLabelUnitLanguage(state.labelForm.labelFormatter, v, 'labelFormatter')
                  "
                >
                  <el-option :label="$t('chart.value_formatter_unit_language_ch')" value="ch" />
                  <el-option :label="$t('chart.value_formatter_unit_language_en')" value="en" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="isEnLocal ? 24 : 12">
              <el-form-item
                :label="$t('chart.value_formatter_unit')"
                class="form-item"
                :class="'form-item-' + themes"
              >
                <el-select
                  :disabled="!state.labelForm.childrenShow"
                  size="small"
                  :effect="themes"
                  v-model="state.labelForm.labelFormatter.unit"
                  :placeholder="$t('chart.pls_select_field')"
                  @change="changeLabelAttr('labelFormatter')"
                >
                  <el-option
                    v-for="item in getUnitTypeList(state.labelForm.labelFormatter.unitLanguage)"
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
                :label="$t('chart.value_formatter_suffix')"
                class="form-item"
                :class="'form-item-' + themes"
              >
                <el-input
                  :disabled="!state.labelForm.childrenShow"
                  :effect="themes"
                  v-model="state.labelForm.labelFormatter.suffix"
                  clearable
                  :placeholder="$t('commons.input_content')"
                  @change="changeLabelAttr('labelFormatter.suffix')"
                />
              </el-form-item>
            </el-col>
          </el-row>
        </template>

        <el-form-item class="form-item" :class="'form-item-' + themes">
          <el-checkbox
            size="small"
            :effect="themes"
            v-model="state.labelForm.labelFormatter.thousandSeparator"
            @change="changeLabelAttr('labelFormatter.thousandSeparator')"
            :label="t('chart.value_formatter_thousand_separator')"
            :disabled="!state.labelForm.childrenShow"
          />
        </el-form-item>
      </div>
    </template>
    <el-form-item
      class="form-item form-item-checkbox"
      :class="'form-item-' + themes"
      v-if="showProperty('showExtremum') && !showSeriesLabelFormatter"
    >
      <el-checkbox
        :effect="themes"
        size="small"
        @change="changeLabelAttr('showExtremum')"
        v-model="state.labelForm.showExtremum"
        label="quota"
      >
        {{ t('chart.show_extremum') }}
      </el-checkbox>
    </el-form-item>
    <el-form-item class="form-item" :class="'form-item-' + themes" v-show="showProperty('showGap')">
      <el-checkbox
        :effect="themes"
        size="small"
        @change="changeLabelAttr('showGap')"
        v-model="state.labelForm.showGap"
      >
        {{ t('chart.show_gap') }}
      </el-checkbox>
    </el-form-item>
    <el-form-item
      class="form-item"
      :class="'form-item-' + themes"
      v-if="showProperty('conversionTag')"
    >
      <el-checkbox
        :effect="themes"
        size="small"
        @change="changeLabelAttr('conversionTag')"
        v-model="state.labelForm.conversionTag.show"
      >
        {{ t('chart.conversion_rate') }}
      </el-checkbox>
    </el-form-item>
    <div style="padding-left: 22px" v-if="showProperty('conversionTag')">
      <el-row :gutter="8">
        <el-col :span="12">
          <el-form-item
            :label="t('chart.label_reserve_decimal_count')"
            class="form-item"
            :class="'form-item-' + themes"
          >
            <el-select
              size="small"
              style="width: 108px"
              :effect="themes"
              :disabled="!state.labelForm.conversionTag.show"
              v-model.number="state.labelForm.conversionTag.precision"
              @change="changeLabelAttr('conversionTag')"
            >
              <el-option
                v-for="option in conversionPrecision"
                :key="option.value"
                :label="option.name"
                :value="option.value"
              />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item
            :label="t('chart.conversion_rate') + t('chart.name')"
            class="form-item"
            :class="'form-item-' + themes"
          >
            <el-input
              :effect="themes"
              v-model="state.labelForm.conversionTag.text"
              size="small"
              maxlength="100"
              :disabled="!state.labelForm.conversionTag.show"
              @blur="changeLabelAttr('conversionTag')"
            />
          </el-form-item>
        </el-col>
      </el-row>
    </div>
    <template v-if="isGauge">
      <el-form-item class="form-item form-item-checkbox" :class="'form-item-' + themes">
        <el-checkbox
          :effect="themes"
          size="small"
          @change="changeLabelAttr('childrenShow')"
          v-model="state.labelForm.childrenShow"
          label="quota"
        >
          {{ t('chart.quota') }}
        </el-checkbox>
      </el-form-item>
      <div style="padding-left: 22px">
        <el-space>
          <el-form-item
            class="form-item"
            :class="'form-item-' + themes"
            v-if="showProperty('color')"
            :label="t('chart.text')"
          >
            <el-color-picker
              :disabled="!state.labelForm.childrenShow"
              :effect="themes"
              v-model="state.labelForm.color"
              class="color-picker-style"
              :predefine="COLOR_PANEL"
              @change="changeLabelAttr('color')"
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
                :disabled="!state.labelForm.childrenShow"
                size="small"
                style="width: 108px"
                :effect="themes"
                v-model.number="state.labelForm.fontSize"
                :placeholder="t('chart.text_fontsize')"
                @change="changeLabelAttr('fontSize')"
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
          :label="$t('chart.value_formatter_type')"
          class="form-item"
          :class="'form-item-' + themes"
        >
          <el-select
            :disabled="!state.labelForm.childrenShow"
            size="small"
            :effect="themes"
            v-model="state.labelForm.labelFormatter.type"
            @change="changeLabelAttr('labelFormatter.type')"
          >
            <el-option
              v-for="type in formatterType"
              :key="type.value"
              :label="$t('chart.' + type.name)"
              :value="type.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item
          v-if="state.labelForm.labelFormatter && state.labelForm.labelFormatter.type !== 'auto'"
          :label="$t('chart.value_formatter_decimal_count')"
          class="form-item"
          :class="'form-item-' + themes"
        >
          <el-input-number
            :disabled="!state.labelForm.childrenShow"
            controls-position="right"
            :effect="themes"
            v-model="state.labelForm.labelFormatter.decimalCount"
            :precision="0"
            :min="0"
            :max="10"
            @change="changeLabelAttr('labelFormatter.decimalCount')"
          />
        </el-form-item>

        <template
          v-if="state.labelForm.labelFormatter && state.labelForm.labelFormatter.type !== 'percent'"
        >
          <el-row :gutter="8">
            <el-col :span="12" v-if="!isEnLocal">
              <el-form-item
                :label="$t('chart.value_formatter_unit_language')"
                class="form-item"
                :class="'form-item-' + themes"
              >
                <el-select
                  :disabled="!state.labelForm.childrenShow"
                  size="small"
                  :effect="themes"
                  v-model="state.labelForm.labelFormatter.unitLanguage"
                  :placeholder="$t('chart.pls_select_field')"
                  @change="
                    v =>
                      changeLabelUnitLanguage(state.labelForm.labelFormatter, v, 'labelFormatter')
                  "
                >
                  <el-option :label="$t('chart.value_formatter_unit_language_ch')" value="ch" />
                  <el-option :label="$t('chart.value_formatter_unit_language_en')" value="en" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="isEnLocal ? 24 : 12">
              <el-form-item
                :label="$t('chart.value_formatter_unit')"
                class="form-item"
                :class="'form-item-' + themes"
              >
                <el-select
                  :disabled="!state.labelForm.childrenShow"
                  size="small"
                  :effect="themes"
                  v-model="state.labelForm.labelFormatter.unit"
                  :placeholder="$t('chart.pls_select_field')"
                  @change="changeLabelAttr('labelFormatter')"
                >
                  <el-option
                    v-for="item in getUnitTypeList(state.labelForm.labelFormatter.unitLanguage)"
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
                :label="$t('chart.value_formatter_suffix')"
                class="form-item"
                :class="'form-item-' + themes"
              >
                <el-input
                  :disabled="!state.labelForm.childrenShow"
                  :effect="themes"
                  v-model="state.labelForm.labelFormatter.suffix"
                  clearable
                  :placeholder="$t('commons.input_content')"
                  @change="changeLabelAttr('labelFormatter.suffix')"
                />
              </el-form-item>
            </el-col>
          </el-row>
        </template>

        <el-form-item class="form-item" :class="'form-item-' + themes">
          <el-checkbox
            size="small"
            :effect="themes"
            v-model="state.labelForm.labelFormatter.thousandSeparator"
            @change="changeLabelAttr('labelFormatter.thousandSeparator')"
            :label="t('chart.value_formatter_thousand_separator')"
            :disabled="!state.labelForm.childrenShow"
          />
        </el-form-item>
      </div>
      <el-form-item class="form-item form-item-checkbox" :class="'form-item-' + themes">
        <el-checkbox
          :effect="themes"
          size="small"
          @change="changeLabelAttr('proportionSeriesFormatter')"
          v-model="state.labelForm.proportionSeriesFormatter.show"
          label="quota"
        >
          {{ t('chart.proportion') }}
        </el-checkbox>
      </el-form-item>
      <div style="padding-left: 22px">
        <el-space>
          <el-form-item
            class="form-item"
            :class="'form-item-' + themes"
            v-if="showProperty('color')"
            :label="t('chart.text')"
          >
            <el-color-picker
              :disabled="!state.labelForm.proportionSeriesFormatter.show"
              :effect="themes"
              v-model="state.labelForm.proportionSeriesFormatter.color"
              class="color-picker-style"
              :predefine="COLOR_PANEL"
              @change="changeLabelAttr('proportionSeriesFormatter.color')"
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
                :disabled="!state.labelForm.proportionSeriesFormatter.show"
                size="small"
                style="width: 108px"
                :effect="themes"
                v-model.number="state.labelForm.proportionSeriesFormatter.fontSize"
                :placeholder="t('chart.text_fontsize')"
                @change="changeLabelAttr('proportionSeriesFormatter.fontSize')"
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
          :label="t('chart.label_reserve_decimal_count')"
          class="form-item"
          :class="'form-item-' + themes"
        >
          <el-select
            size="small"
            :effect="themes"
            :disabled="!state.labelForm.proportionSeriesFormatter.show"
            v-model="state.labelForm.proportionSeriesFormatter.formatterCfg.decimalCount"
            @change="changeLabelAttr('proportionSeriesFormatter')"
          >
            <el-option :label="t('chart.reserve_zero')" :value="0" />
            <el-option :label="t('chart.reserve_one')" :value="1" />
            <el-option :label="t('chart.reserve_two')" :value="2" />
          </el-select>
        </el-form-item>
      </div>
    </template>
  </el-form>
</template>

<style lang="less" scoped>
.label-font-toggle {
  display: grid;
  place-items: center;
  width: 24px;
  height: 24px;
  padding: 0;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: #1f2329;
  font-size: 16px;
  cursor: pointer;

  &.dark {
    color: #a6a6a6;
  }
  &:enabled:hover {
    background: rgba(31, 35, 41, 0.1);
  }
  &.dark:enabled:hover {
    background: rgba(255, 255, 255, 0.1);
  }
  &[aria-pressed='true'] {
    color: var(--ed-color-primary);
    background: var(--ed-color-primary-1a, rgba(51, 112, 255, 0.1));
  }
  &:disabled {
    opacity: 0.5;
    cursor: not-allowed;
  }
}

.form-item-checkbox {
  margin-bottom: 8px !important;
}

.series-select {
  :deep(.ed-select__prefix::after) {
    display: none;
  }

  :deep(.ed-select__prefix--dark) {
    padding-right: unset;
    border-right: unset;
  }
}

.m-divider {
  margin: 0 0 16px;
  border-color: rgba(31, 35, 41, 0.15);

  &.divider-dark {
    border-color: rgba(255, 255, 255, 0.15);
  }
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
