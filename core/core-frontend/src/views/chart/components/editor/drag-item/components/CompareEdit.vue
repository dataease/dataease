<script lang="tsx" setup>
import { useI18n } from '@/hooks/web/useI18n'
import { computed, reactive, ref, toRefs, watch } from 'vue'
import {
  compareYearList,
  compareMonthList,
  compareDayList
} from '@/views/chart/components/editor/drag-item/components/compare'

const { t } = useI18n()
const helpVisible = ref(false)

const props = defineProps({
  compareItem: {
    type: Object,
    required: true
  },
  chart: {
    type: Object,
    required: true
  },
  dimensionData: {
    type: Array,
    required: false
  },
  quotaData: {
    type: Array,
    required: false
  }
})

const { compareItem, chart } = toRefs(props)

const state = reactive({
  fieldList: [],
  compareList: [],
  dateFormatter: 'y_M_d'
})

const dateFormatterList = [
  { name: t('chart.y'), value: 'y' },
  { name: t('chart.y_M'), value: 'y_M' },
  { name: t('chart.y_M_d'), value: 'y_M_d' }
]

const changeDateFormatter = () => {
  const checkedField = state.fieldList.filter(ele => ele.id === compareItem.value.compareCalc.field)
  if (checkedField && checkedField.length > 0) {
    checkedField[0].dateStyle = state.dateFormatter
    if (!compareItem.value.compareCalc.custom) {
      compareItem.value.compareCalc.custom = { timeType: 'y_M_d' }
    }
    compareItem.value.compareCalc.custom.timeType = state.dateFormatter
  }
  initCompareType()
}

const initDateFormatter = () => {
  const timeType = compareItem.value.compareCalc.custom?.timeType
  if (isIndicator.value && timeType) {
    state.dateFormatter = timeType
    changeDateFormatter()
  }
}

const hintStr = computed<string>(() => {
  if (chart.value.type === 'metric-board') {
    const result = compareItem.value.compareCalc.resultData
    return t(
      'chart.mb.' +
        (result === 'pre' ? 'preFormula' : result === 'sub' ? 'subFormula' : 'percentFormula')
    )
  }
  let dataFormatter = state.dateFormatter
  const checkedField = state.fieldList.filter(ele => ele.id === compareItem.value.compareCalc.field)
  if (checkedField && checkedField.length > 0) {
    dataFormatter = checkedField[0].dateStyle
  }
  switch (dataFormatter) {
    case 'y_M_d':
      switch (compareItem.value.compareCalc.type) {
        case 'day_mom':
          switch (compareItem.value.compareCalc.resultData) {
            case 'pre':
              return t('chart.compare_calc_day_pre')
            case 'sub':
              return t('chart.compare_calc_day_sub')
            case 'percent':
              return t('chart.compare_calc_day_percent')
          }
          break
        case 'month_yoy':
        case 'month_mom':
          switch (compareItem.value.compareCalc.resultData) {
            case 'pre':
              return t('chart.compare_calc_month_pre')
            case 'sub':
              return t('chart.compare_calc_month_sub')
            case 'percent':
              return t('chart.compare_calc_month_percent')
          }
          break
        case 'year_yoy':
        case 'year_mom':
          switch (compareItem.value.compareCalc.resultData) {
            case 'pre':
              return t('chart.compare_calc_year_pre')
            case 'sub':
              return t('chart.compare_calc_year_sub')
            case 'percent':
              return t('chart.compare_calc_year_percent')
          }
          break
      }
      break
    case 'y_M':
      switch (compareItem.value.compareCalc.type) {
        case 'month_yoy':
        case 'month_mom':
          switch (compareItem.value.compareCalc.resultData) {
            case 'pre':
              return t('chart.compare_calc_month_pre_m')
            case 'sub':
              return t('chart.compare_calc_month_sub_m')
            case 'percent':
              return t('chart.compare_calc_month_percent_m')
          }
          break
        case 'year_yoy':
        case 'year_mom':
          switch (compareItem.value.compareCalc.resultData) {
            case 'pre':
              return t('chart.compare_calc_year_pre_m')
            case 'sub':
              return t('chart.compare_calc_year_sub_m')
            case 'percent':
              return t('chart.compare_calc_year_percent_m')
          }
          break
      }
      break
    case 'y':
      switch (compareItem.value.compareCalc.type) {
        case 'year_yoy':
        case 'year_mom':
          switch (compareItem.value.compareCalc.resultData) {
            case 'pre':
              return t('chart.compare_calc_year_pre_y')
            case 'sub':
              return t('chart.compare_calc_year_sub_y')
            case 'percent':
              return t('chart.compare_calc_year_percent_y')
          }
          break
      }
      break
  }
  return ''
})

watch(
  () => props.chart,
  () => {
    initFieldList()
    initCompareType()
    initDateFormatter()
  },
  { deep: true }
)

const isIndicator = computed(() => {
  return chart.value.type === 'indicator' || chart.value.type === 'metric-board'
})

// 过滤xaxis，extStack所有日期字段
const initFieldList = () => {
  if (chart.value.type === 'metric-board') {
    // 表单会更新日期格式，副本只供当前对比项使用
    state.fieldList = (props.dimensionData as Axis[]).map(field => ({ ...field }))
    return
  }
  let xAxis = null
  if (Object.prototype.toString.call(chart.value.xAxis) === '[object Array]') {
    xAxis = JSON.parse(JSON.stringify(chart.value.xAxis))
  } else {
    xAxis = JSON.parse(chart.value.xAxis)
  }
  const t1 = xAxis.filter(ele => {
    return ele.deType === 1
  })

  if (chart.value.type === 'table-pivot') {
    let xAxisExt = null
    if (Object.prototype.toString.call(chart.value.xAxisExt) === '[object Array]') {
      xAxisExt = JSON.parse(JSON.stringify(chart.value.xAxisExt))
    } else {
      xAxisExt = JSON.parse(chart.value.xAxisExt)
    }
    const t2 = xAxisExt.filter(ele => {
      return ele.deType === 1
    })

    t1.push(...t2)
  }
  if (isIndicator.value) {
    t1.length = 0
    t1.push(...props.dimensionData.filter(ele => ele.deType === 1))
    t1.push(...props.quotaData.filter(ele => ele.deType === 1))
  }

  state.fieldList = t1
  // 如果没有选中字段，则默认选中第一个
  if (
    (!compareItem.value.compareCalc.field || compareItem.value.compareCalc.field === '') &&
    state.fieldList.length > 0
  ) {
    compareItem.value.compareCalc.field = state.fieldList[0].id
  }
}
// 同环比计算类型
const yoyLabel = ['day_mom', 'month_yoy', 'year_yoy', 'month_mom', 'year_mom']
// 获得不同字段格式对应能计算的同环比列表
const initCompareType = () => {
  const checkedField = state.fieldList.filter(ele => ele.id === compareItem.value.compareCalc.field)
  if (checkedField && checkedField.length > 0) {
    switch (checkedField[0].dateStyle) {
      case 'y':
        state.compareList = compareYearList
        break
      case 'y_M':
        state.compareList = compareMonthList
        break
      case 'y_M_d':
        state.compareList = compareDayList
        break
      default:
        break
    }
  } else {
    state.compareList = []
  }
  // 如果没有选中一个同环比类型，则默认选中第一个
  if (!yoyLabel.includes(compareItem.value.compareCalc.type) && state.compareList.length > 0) {
    compareItem.value.compareCalc.type = state.compareList[0].value
  }
}

const fieldFormatter = field => {
  if (isIndicator.value) {
    return field.name
  } else {
    return field.name + '(' + t('chart.' + field.dateStyle) + ')'
  }
}
initFieldList()
initCompareType()
initDateFormatter()
</script>

<template>
  <div>
    <el-form ref="form" :model="compareItem.compareCalc" label-width="80px" class="compare-form">
      <el-form-item :label="t('chart.compare_date')">
        <el-select
          v-model="compareItem.compareCalc.field"
          :placeholder="t('chart.pls_select_field')"
          @change="chart.type === 'metric-board' ? changeDateFormatter() : initCompareType()"
        >
          <el-option
            v-for="field in state.fieldList"
            :key="field.id"
            :label="fieldFormatter(field)"
            :value="field.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item v-if="isIndicator" :label="t('chart.datePattern')">
        <el-select
          v-model="state.dateFormatter"
          :placeholder="t('chart.date_format')"
          @change="changeDateFormatter"
        >
          <el-option
            v-for="field in dateFormatterList"
            :key="field.value"
            :label="field.name"
            :value="field.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item :label="t('chart.compare_type')">
        <el-radio-group v-model="compareItem.compareCalc.type">
          <el-radio v-for="radio in state.compareList" :key="radio.value" :value="radio.value"
            >{{ t('chart.' + radio.value) }}
          </el-radio>
        </el-radio-group>
      </el-form-item>

      <el-form-item :label="t('chart.compare_data')">
        <el-radio-group v-model="compareItem.compareCalc.resultData">
          <el-radio value="pre">{{ t('chart.data_pre') }}</el-radio>
          <el-radio value="sub">{{ t('chart.data_sub') }}</el-radio>
          <el-radio value="percent">{{ t('chart.data_percent') }}</el-radio>
        </el-radio-group>
      </el-form-item>

      <el-form-item :label="t('chart.compare_calc_expression')">
        <span class="exp-style">
          {{ hintStr }}
        </span>
      </el-form-item>

      <el-form-item :label="t('chart.tip')">
        <span class="exp-style" style="padding-top: 2px">
          {{
            chart.type === 'metric-board' ? t('chart.mb.compareHint') : t('chart.compare_calc_tip')
          }}
        </span>
        <el-button
          v-if="chart.type === 'metric-board'"
          link
          type="primary"
          @click="helpVisible = true"
        >
          {{ t('chart.mb.calcHelp') }}
        </el-button>
      </el-form-item>
    </el-form>
    <el-dialog
      v-if="chart.type === 'metric-board'"
      v-model="helpVisible"
      append-to-body
      :close-on-press-escape="true"
      width="520px"
      :title="t('chart.mb.calcHelp')"
    >
      <div class="mb-rules">
        <p v-for="rule in ['scopeRule', 'compareHint', 'shiftRule', 'missingRule']" :key="rule">
          {{ t('chart.mb.' + rule) }}
        </p>
        <div v-for="result in ['pre', 'sub', 'percent']" :key="result">
          <b>{{ t('chart.data_' + result) }}</b> {{ t('chart.mb.' + result + 'Formula') }}
        </div>
      </div>
      <template #footer>
        <el-button @click="helpVisible = false">{{ t('commons.close') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style lang="less" scoped>
.mb-rules {
  line-height: 1.6;
  p {
    margin: 0 0 12px;
  }
  b {
    margin-right: 8px;
  }
}

.ed-form-item {
  margin-bottom: 10px !important;
}

.compare-form :deep(.ed-form-item__label) {
  font-size: 12px !important;
  font-weight: 400 !important;
  padding-top: 8px !important;
}

.compare-form :deep(.ed-radio__label) {
  font-size: 12px !important;
  font-weight: 400 !important;
}

.el-select-dropdown__item :deep(span) {
  font-size: 12px !important;
}

.exp-style {
  color: #c0c4cc;
  font-size: 12px;
}
</style>
