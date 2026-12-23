<script lang="ts" setup>
import icon_admin_outlined from '@/assets/svg/icon_admin_outlined.svg'
import { ElSelect } from 'element-plus-secondary'
import { computed, nextTick, ref, toRefs, watch } from 'vue'
import RangeFilterTime from '@/custom-component/v-query/RangeFilterTime.vue'
import FilterTime from '@/custom-component/v-query/FilterTime.vue'
import { useI18n } from '@/hooks/web/useI18n'
import ClockOffsetEditor from './ClockOffsetEditor.vue'
import DynamicTime from '@/custom-component/v-query/DynamicTime.vue'
import DynamicTimeRange from '@/custom-component/v-query/DynamicTimeRange.vue'
import Time from '@/custom-component/v-query/Time.vue'
import Select from '@/custom-component/v-query/Select.vue'
import Tree from '@/custom-component/v-query/Tree.vue'
const { t } = useI18n()

const visiblePopover = ref(false)

const handleDialogClick = () => {
  visiblePopover.value = false
}

const handleVisiblePopover = ev => {
  ev.stopPropagation()
  visiblePopover.value = !visiblePopover.value
}

const filterTypeCom = computed(() => {
  const { displayType, timeType = 'fixed' } = curComponent.value
  return ['1', '7'].includes(displayType)
    ? timeType === 'dynamic'
      ? displayType === '1'
        ? DynamicTime
        : DynamicTimeRange
      : Time
    : '9' === displayType
    ? Tree
    : Select
})

const emits = defineEmits(['handleTimeTypeChange'])

const handleTimeTypeChange = val => {
  if (val === 'dynamic') {
    emits('handleTimeTypeChange')
  }
}

const props = defineProps({
  curComponent: {
    type: Object,
    required: true
  },
  showPosition: {
    type: String,
    default: 'main'
  }
})

const showFlag = computed(() => props.showPosition === 'main')
const { curComponent } = toRefs(props)
const loadingDefault = ref(true)
const previewNotesHeight = ref(0)
watch(
  () => curComponent.value.id,
  val => {
    if (!val) return
    loadingDefault.value = false
    nextTick(() => {
      loadingDefault.value = true
    })
  },
  { immediate: true }
)
const relativeToCurrentTypeList = computed(() => {
  if (!curComponent.value) return []
  let index = ['year', 'month', 'date', 'datetime'].indexOf(curComponent.value.timeGranularity) + 1
  if (+curComponent.value.displayType === 7) {
    index =
      ['yearrange', 'monthrange', 'daterange', 'datetimerange'].indexOf(
        curComponent.value.timeGranularityMultiple
      ) + 1
  }
  return [
    {
      label: t('dynamic_time.year'),
      value: 'year'
    },
    {
      label: t('dynamic_time.month'),
      value: 'month'
    },
    {
      label: t('dynamic_time.date'),
      value: 'date'
    }
  ].slice(0, index)
})

const relativeToCurrentList = computed(() => {
  let list = []
  if (!curComponent.value) return list
  switch (curComponent.value.timeGranularity) {
    case 'year':
      list = [
        {
          label: t('dynamic_year.current'),
          value: 'thisYear'
        },
        {
          label: t('dynamic_year.last'),
          value: 'lastYear'
        }
      ]
      break
    case 'month':
      list = [
        {
          label: t('cron.this_month'),
          value: 'thisMonth'
        },
        {
          label: t('dynamic_month.last'),
          value: 'lastMonth'
        }
      ]
      break
    case 'date':
      list = [
        {
          label: t('dynamic_time.today'),
          value: 'today'
        },
        {
          label: t('dynamic_time.yesterday'),
          value: 'yesterday'
        },
        {
          label: t('dynamic_time.firstOfMonth'),
          value: 'monthBeginning'
        },
        {
          label: t('dynamic_time.endOfMonth'),
          value: 'monthEnd'
        },
        {
          label: t('dynamic_time.firstOfYear'),
          value: 'yearBeginning'
        }
      ]
      break
    case 'datetime':
      list = [
        {
          label: t('dynamic_time.today'),
          value: 'today'
        },
        {
          label: t('dynamic_time.yesterday'),
          value: 'yesterday'
        },
        {
          label: t('dynamic_time.firstOfMonth'),
          value: 'monthBeginning'
        },
        {
          label: t('dynamic_time.endOfMonth'),
          value: 'monthEnd'
        },
        {
          label: t('dynamic_time.firstOfYear'),
          value: 'yearBeginning'
        }
      ]
      break

    default:
      break
  }

  return [
    ...list,
    {
      label: t('dynamic_time.custom'),
      value: 'custom'
    }
  ]
})

const relativeToCurrentListRange = computed(() => {
  let list = []
  if (!curComponent.value) return list
  switch (curComponent.value.timeGranularityMultiple) {
    case 'yearrange':
      list = [
        {
          label: t('dynamic_year.current'),
          value: 'thisYear'
        },
        {
          label: t('dynamic_year.last'),
          value: 'lastYear'
        }
      ]
      break
    case 'monthrange':
      list = [
        {
          label: t('cron.this_month'),
          value: 'thisMonth'
        },
        {
          label: t('dynamic_month.last'),
          value: 'lastMonth'
        },
        {
          label: t('dynamic_time.tquarter'),
          value: 'thisQuarter'
        },
        {
          label: t('dynamic_time.last_quarter'),
          value: 'lastQuarter'
        },
        {
          label: t('v_query.last_3_months'),
          value: 'LastThreeMonths'
        },
        {
          label: t('v_query.last_6_months'),
          value: 'LastSixMonths'
        },
        {
          label: t('v_query.last_12_months'),
          value: 'LastTwelveMonths'
        },
        {
          label: t('common.to_this_month'),
          value: 'YearToThisMonth'
        },
        {
          label: t('v_query.year_to_last_month_end'),
          value: 'YearToLastMonthEnd'
        }
      ]
      break
    case 'daterange':
    case 'datetimerange':
      list = [
        {
          label: t('dynamic_time.today'),
          value: 'today'
        },
        {
          label: t('dynamic_time.yesterday'),
          value: 'yesterday'
        },
        {
          label: t('dynamic_time.cweek'),
          value: 'thisWeek'
        },
        {
          label: t('cron.this_month'),
          value: 'thisMonth'
        },
        {
          label: t('dynamic_time.tquarter'),
          value: 'thisQuarter'
        },
        {
          label: t('dynamic_time.last_quarter'),
          value: 'lastQuarter'
        },
        {
          label: t('v_query.last_3_days'),
          value: 'LastThreeDays'
        },
        {
          label: t('v_query.month_to_date'),
          value: 'monthBeginning'
        },
        {
          label: t('v_query.year_to_date'),
          value: 'yearBeginning'
        },
        {
          label: t('v_query.year_to_last_month_end'),
          value: 'YearToLastMonthEnd'
        },
        {
          label: t('common.month_to_yesterday'),
          value: 'monthToYesterday'
        },
        {
          label: t('v_query.last_month_full'),
          value: 'LastMonthFull'
        }
      ]
      break

    default:
      break
  }

  return [
    ...list,
    {
      label: t('dynamic_time.custom'),
      value: 'custom'
    }
  ]
})

const defaultValueFirstItemShow = computed(() => {
  const { displayType, optionValueSource } = curComponent.value
  return +displayType === 0 && optionValueSource === 1
})

const aroundList = [
  {
    label: t('dynamic_time.before'),
    value: 'f'
  },
  {
    label: t('dynamic_time.after'),
    value: 'b'
  }
]

const clockGranularity = computed(() =>
  curComponent.value.displayType === '7'
    ? curComponent.value.timeGranularityMultiple === 'datetimerange'
    : curComponent.value.timeGranularity === 'datetime'
)

const dynamicTime = computed(() => {
  const { displayType, timeType } = curComponent.value
  return timeType === 'dynamic' && [1, 7].includes(+displayType)
})

const operators = [
  {
    label: t('v_query.exact_match'),
    value: 'eq'
  },
  {
    label: t('v_query.fuzzy_match'),
    value: 'like'
  }
]

const separatorLabelMap = computed(() => ({
  comma: t('v_query.separator_comma'),
  chineseComma: t('v_query.separator_chinese_comma'),
  semicolon: t('v_query.separator_semicolon'),
  space: t('v_query.separator_space'),
  newline: t('v_query.separator_newline')
}))
const multiConditionHint = computed(() => {
  const { conditionSeparatorType = 'comma', conditionSeparatorCustom } = curComponent.value
  const separator =
    conditionSeparatorType === 'custom'
      ? conditionSeparatorCustom
      : separatorLabelMap.value[conditionSeparatorType]
  return t('v_query.default_separator_hint', { separator })
})

const multiple = ref(false)

const multipleChange = (val: boolean, isMultipleChange = false) => {
  if (isMultipleChange) {
    curComponent.value.defaultValue = val ? [] : undefined
  }
  const { defaultValue } = curComponent.value
  if (Array.isArray(defaultValue)) {
    curComponent.value.selectValue = val ? defaultValue : undefined
  } else {
    curComponent.value.selectValue = val
      ? defaultValue !== undefined
        ? [defaultValue]
        : []
      : defaultValue
  }

  if (curComponent.value.field.deType === 1) {
    curComponent.value.multiple = val
    return
  }

  curComponent.value.multiple = val
}

const changeMultiple = val => {
  multiple.value = val
}
const inputCom = ref()
const displayTypeChange = () => {
  inputCom.value?.displayTypeChange?.()
}

const mult = () => {
  inputCom.value?.mult?.handleClickOutside?.()
}

const single = () => {
  inputCom.value?.single?.handleClickOutside?.()
}

defineExpose({
  multipleChange,
  handleDialogClick,
  changeMultiple,
  displayTypeChange,
  mult,
  single
})
</script>

<template>
  <div class="list-item top-item" v-if="curComponent.displayType === '8'" @click.stop>
    <div class="label">{{ t('dynamic_time.set_default') }}</div>
    <div class="value" :class="curComponent.hideConditionSwitching && 'hide-condition_switching'">
      <div class="condition-type">
        <el-select
          class="condition-value-select"
          v-if="!curComponent.hideConditionSwitching && curComponent.conditionType !== 3"
          popper-class="condition-value-select-popper"
          v-model="curComponent.defaultConditionValueOperatorF"
        >
          <el-option
            v-for="ele in operators"
            :key="ele.value"
            :label="ele.label"
            :value="ele.value"
          >
          </el-option>
        </el-select>
        <el-input
          v-if="curComponent.conditionType === 3"
          class="condition-value-input"
          type="textarea"
          :rows="2"
          v-model="curComponent.defaultConditionValueF"
        />
        <el-input
          v-else
          class="condition-value-input"
          v-model="curComponent.defaultConditionValueF"
        />
        <div v-if="curComponent.conditionType !== 3" class="bottom-line"></div>
      </div>
      <div v-if="curComponent.conditionType === 3" class="multi-condition-hint">
        {{ multiConditionHint }}
      </div>
      <div class="condition-type" v-if="[1, 2].includes(curComponent.conditionType)">
        <span class="condition-type-tip">{{
          curComponent.conditionType === 1 ? t('chart.and') : t('chart.or')
        }}</span>
        <el-select
          v-if="!curComponent.hideConditionSwitching"
          class="condition-value-select"
          popper-class="condition-value-select-popper"
          v-model="curComponent.defaultConditionValueOperatorS"
        >
          <el-option
            v-for="ele in operators"
            :key="ele.value"
            :label="ele.label"
            :value="ele.value"
          >
          </el-option>
        </el-select>
        <el-input class="condition-value-input" v-model="curComponent.defaultConditionValueS" />
        <div class="bottom-line next-line"></div>
      </div>
    </div>
  </div>
  <div class="list-item top-item" v-if="curComponent.displayType === '22'" @click.stop>
    <div class="label">
      <el-checkbox
        v-model="curComponent.defaultValueCheck"
        :label="t('dynamic_time.set_default')"
      />
    </div>
    <div class="setting-content" style="display: flex; align-items: center">
      <el-input-number
        :disabled="!curComponent.defaultValueCheck"
        :placeholder="t('system.the_minimum_value')"
        style="width: 192.5px"
        controls-position="right"
        v-model="curComponent.defaultNumValueStart"
      />
      <div class="num-value_line"></div>
      <el-input-number
        :placeholder="t('system.the_maximum_value')"
        style="width: 192.5px"
        controls-position="right"
        :disabled="!curComponent.defaultValueCheck"
        v-model="curComponent.defaultNumValueEnd"
      />
    </div>
  </div>
  <div
    v-if="!['1', '7', '8', '22'].includes(curComponent.displayType) && showFlag"
    class="list-item"
  >
    <div class="label">{{ t('v_query.option_type') }}</div>
    <div class="value">
      <el-radio-group
        class="larger-radio"
        @change="val => multipleChange(val as boolean, true)"
        v-model="multiple"
      >
        <el-radio :label="false">{{ t('visualization.single_choice') }}</el-radio>
        <el-radio :label="true">{{ t('visualization.multiple_choice') }}</el-radio>
      </el-radio-group>
    </div>
  </div>
  <div v-if="['7', '1'].includes(curComponent.displayType) && showFlag" class="list-item">
    <div class="label">
      <el-checkbox v-model="curComponent.setTimeRange" :label="t('v_query.time_filter_range')" />
    </div>
    <div class="setting-content">
      <el-popover
        :show-arrow="false"
        popper-class="range-filter-time"
        placement="bottom-start"
        :width="452"
        :visible="visiblePopover"
        :offset="4"
      >
        <template #reference>
          <el-button
            :disabled="!curComponent.setTimeRange"
            @click="handleVisiblePopover($event)"
            text
            style="margin-left: -4px"
          >
            <template #icon>
              <Icon name="icon_admin_outlined"><icon_admin_outlined class="svg-icon" /></Icon>
            </template>
            {{ t('dynamic_time.set') }}
          </el-button>
        </template>
        <RangeFilterTime
          v-if="curComponent.displayType === '7'"
          :timeRange="curComponent.timeRange"
          :timeGranularityMultiple="curComponent.timeGranularityMultiple"
        />
        <FilterTime
          v-else
          :timeRange="curComponent.timeRange"
          :timeGranularity="curComponent.timeGranularity"
        />
      </el-popover>
      <span
        v-if="
          curComponent.timeRange &&
          (curComponent.timeRange.intervalType !== 'none' || curComponent.timeRange.dynamicWindow)
        "
        class="config-flag range-filter-time-flag"
        >{{ t('v_query.configured') }}</span
      >
    </div>
  </div>
  <div
    class="list-item"
    v-if="+curComponent.displayType === 0 && curComponent.optionValueSource !== 1 && showFlag"
  >
    <div class="label">
      <el-tooltip
        effect="dark"
        :content="t('v_query.is_not_supported')"
        :disabled="!curComponent.parametersCheck"
        placement="top"
      >
        <el-checkbox
          :disabled="curComponent.parametersCheck"
          v-model="curComponent.showEmpty"
          :label="t('v_query.contains_empty_data')"
        />
      </el-tooltip>
    </div>
  </div>
  <div v-if="!['8', '22'].includes(curComponent.displayType)" class="list-item">
    <div class="label">
      <el-checkbox
        v-model="curComponent.defaultValueCheck"
        :label="t('dynamic_time.set_default')"
      />
    </div>
    <div
      class="setting-content"
      v-if="curComponent.defaultValueCheck && ['1', '7'].includes(curComponent.displayType)"
    >
      <div class="setting">
        <el-radio-group @change="handleTimeTypeChange" v-model="curComponent.timeType">
          <el-radio value="fixed">{{ t('dynamic_time.fix') }}</el-radio>
          <el-radio value="dynamic">{{ t('dynamic_time.dynamic') }}</el-radio>
        </el-radio-group>
      </div>
      <template v-if="dynamicTime && curComponent.displayType === '1'">
        <div class="setting">
          <div :title="t('dynamic_time.relative')" class="setting-label ellipsis">
            {{ t('dynamic_time.relative') }}
          </div>
          <div class="setting-value select">
            <el-select @focus="handleDialogClick" v-model="curComponent.relativeToCurrent">
              <el-option
                v-for="item in relativeToCurrentList"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </div>
        </div>
        <div class="setting" v-if="curComponent.relativeToCurrent === 'custom'">
          <div v-if="clockGranularity" class="setting-label">
            {{ t('dynamic_time.date_offset') }}
          </div>
          <div class="setting-input" :class="clockGranularity && 'with-date date-offset-only pdl0'">
            <el-input-number
              :step-strictly="!clockGranularity"
              v-model="curComponent.timeNum"
              :min="clockGranularity ? undefined : 0"
              controls-position="right"
            />
            <el-select @focus="handleDialogClick" v-model="curComponent.relativeToCurrentType">
              <el-option
                v-for="item in relativeToCurrentTypeList"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
            <el-select @focus="handleDialogClick" v-model="curComponent.around">
              <el-option
                v-for="item in aroundList"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </div>
        </div>
        <ClockOffsetEditor
          v-if="clockGranularity && curComponent.relativeToCurrent === 'custom'"
          :config="curComponent"
        />
      </template>
      <template v-else-if="dynamicTime && curComponent.displayType === '7'">
        <div class="setting">
          <div class="setting-label">{{ t('dynamic_time.relative') }}</div>
          <div class="setting-value select">
            <el-select @focus="handleDialogClick" v-model="curComponent.relativeToCurrentRange">
              <el-option
                v-for="item in relativeToCurrentListRange"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </div>
        </div>
        <div
          class="setting"
          v-if="curComponent.relativeToCurrentRange === 'custom'"
          :class="
            ['yearrange', 'monthrange', 'daterange'].includes(
              curComponent.timeGranularityMultiple
            ) && 'is-year-month-range'
          "
        >
          <div class="setting-label">{{ t('datasource.start_time') }}</div>
          <div
            class="setting-input with-date range"
            :class="clockGranularity && 'date-offset-only'"
          >
            <el-input-number
              :step-strictly="!clockGranularity"
              v-model="curComponent.timeNum"
              :min="clockGranularity ? undefined : 0"
              controls-position="right"
            />
            <el-select @focus="handleDialogClick" v-model="curComponent.relativeToCurrentType">
              <el-option
                v-for="item in relativeToCurrentTypeList"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
            <el-select @focus="handleDialogClick" v-model="curComponent.around">
              <el-option
                v-for="item in aroundList"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
            <el-time-picker v-if="!clockGranularity" v-model="curComponent.arbitraryTime" />
          </div>
        </div>
        <ClockOffsetEditor
          v-if="clockGranularity && curComponent.relativeToCurrentRange === 'custom'"
          :config="curComponent"
        />
        <div
          class="setting"
          v-if="curComponent.relativeToCurrentRange === 'custom'"
          :class="
            ['yearrange', 'monthrange', 'daterange'].includes(
              curComponent.timeGranularityMultiple
            ) && 'is-year-month-range'
          "
        >
          <div class="setting-label">{{ t('datasource.end_time') }}</div>
          <div
            class="setting-input with-date range"
            :class="clockGranularity && 'date-offset-only'"
          >
            <el-input-number
              v-model="curComponent.timeNumRange"
              :min="clockGranularity ? undefined : 0"
              :step-strictly="!clockGranularity"
              controls-position="right"
            />
            <el-select @focus="handleDialogClick" v-model="curComponent.relativeToCurrentTypeRange">
              <el-option
                v-for="item in relativeToCurrentTypeList"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
            <el-select @focus="handleDialogClick" v-model="curComponent.aroundRange">
              <el-option
                v-for="item in aroundList"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
            <el-time-picker v-if="!clockGranularity" v-model="curComponent.arbitraryTimeRange" />
          </div>
        </div>
        <ClockOffsetEditor
          v-if="clockGranularity && curComponent.relativeToCurrentRange === 'custom'"
          :config="curComponent"
          end
        />
      </template>
    </div>
    <div
      v-if="curComponent.defaultValueCheck && loadingDefault"
      class="parameters"
      :class="dynamicTime && 'setting'"
      :style="{
        paddingBottom: dynamicTime && previewNotesHeight ? `${previewNotesHeight}px` : undefined
      }"
    >
      <div class="setting-label" v-if="dynamicTime">{{ t('template_manage.preview') }}</div>
      <div v-if="defaultValueFirstItemShow" class="first-item" style="margin-bottom: 8px">
        <el-checkbox v-model="curComponent.defaultValueFirstItem">{{
          $t('common.first_item')
        }}</el-checkbox>
      </div>
      <div :class="dynamicTime ? 'setting-value' : 'w100'">
        <component
          :config="curComponent"
          isConfig
          ref="inputCom"
          :is="filterTypeCom"
          @notes-height="previewNotesHeight = $event"
        ></component>
      </div>
    </div>
  </div>
</template>

<style lang="less" scoped>
.list-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10.5px;
  flex-wrap: wrap;

  .setting-content {
    width: 100%;
    padding-left: 24px;

    .num-value_line {
      background: #1f2329;
      width: 12px;
      height: 1px;
      margin: 0 8px;
    }
  }

  &.top-item {
    .label {
      margin-bottom: auto;
      padding-top: 5.5px;
    }
  }
  .label {
    width: 105px;
    color: #1f2329;
  }

  .value {
    .ed-select {
      width: 321px;
    }
    width: 321px;
    .value {
      margin-top: 8px;
      &:first-child {
        margin-top: -0.5px;
      }
      .search-field {
        width: 257px;
      }

      .sort-field {
        width: 176px;
      }

      .label {
        line-height: 32px;
        font-size: 14px;
        margin-right: 8px;
      }
    }
  }

  .value {
    width: 321px;
    .condition-type {
      margin-top: 3px !important;
      display: flex;
      position: relative;
      .ed-input__wrapper {
        border: none;
        border-radius: 0;
        box-shadow: none;
        height: 26px;
        font-family: var(--de-custom_font, 'PingFang');
        word-wrap: break-word;
        text-align: left;
        color: rgba(0, 0, 0, 0.65);
        list-style: none;
        user-select: none;
        cursor: pointer;
        line-height: 26px;
        box-sizing: border-box;
        max-width: 100%;
        overflow: hidden;
        white-space: nowrap;
        text-overflow: ellipsis;
        opacity: 1;
      }

      .ed-select .ed-input.is-focus .ed-input__wrapper,
      .ed-select:hover:not(.ed-select--disabled) .ed-input__wrapper,
      .ed-select .ed-input__wrapper.is-focus {
        box-shadow: none !important;
      }

      .ed-select {
        width: 120px;
        .ed-input__wrapper {
          padding: 0;
        }
      }

      .condition-type-tip {
        font-size: 12px;
        color: #646a73;
        line-height: 26px;
        margin-right: 8px;
        width: 35px;
      }

      .bottom-line {
        box-sizing: border-box;
        height: 1px;
        background-color: #000;
        opacity: 0.3;
        position: absolute;
        right: 5px;
        bottom: 3px;
        width: 220px;
        z-index: 10;

        &.next-line {
          width: 206px;
        }
      }
      &:first-child {
        margin-top: -0.5px;
      }
    }

    .multi-condition-hint {
      margin-top: 4px;
      color: #8f959e;
      font-size: 12px;
      line-height: 18px;
    }

    &.hide-condition_switching {
      .bottom-line {
        width: 307px !important;

        &.next-line {
          width: 288px !important;
        }
      }
    }
  }
  .value {
    .sort-field {
      width: 240px;
    }
    .sort-type {
      width: 73px;
      margin-left: 8px;
    }
  }
  .parameters {
    margin-left: auto;
    margin-top: 8px;

    .w100 {
      width: 100%;
    }
    :deep(.ed-select),
    :deep(.ed-date-editor),
    :deep(.ed-date-editor--datetime .ed-input__wrapper),
    :deep(.ed-select-v2) {
      width: 415px;
    }

    :deep(.ed-date-editor) {
      .ed-input__wrapper {
        width: 100%;
      }
    }
  }
  .parameters-range {
    width: 100%;
    padding-left: 24px;
    display: flex;
    flex-wrap: wrap;

    .range-title,
    .params-start,
    .params-end {
      width: 50%;
    }

    .params-start,
    .params-end {
      margin-top: 8px;
      .ed-select {
        width: 100%;
      }
    }

    .params-end {
      padding-left: 4px;
    }

    .params-start {
      padding-right: 4px;
    }
  }

  .setting {
    &.setting {
      margin-top: 8px;
    }
    &.parameters {
      width: 100%;
      padding-left: 24px;
      .ed-date-editor {
        width: 322px !important;
      }
    }
    margin-left: auto;
    display: flex;
    justify-content: space-between;
    align-items: center;
    .setting-label {
      width: 80px;
      margin-right: 8px;
    }

    .setting-value {
      margin: 8px 0;
      &.select {
        margin-top: 0;
        .ed-select {
          width: 322px;
        }
      }
    }

    .setting-input {
      display: flex;
      justify-content: flex-end;
      align-items: center;
      width: 100%;
      .ed-select {
        --ed-select-width: 100px;
      }

      &.range {
        padding-left: 0px;
      }
      & > div + div {
        margin-left: 8px;
      }

      &.with-date {
        .ed-input-number {
          width: 71px;
        }
        .ed-select {
          width: 62px;
        }

        .ed-date-editor.ed-input {
          width: 106px;
        }
      }
    }

    .setting-input.with-date.date-offset-only {
      flex: 1;
      min-width: 0;
      .ed-input-number,
      .ed-select {
        flex: 1;
        width: 0;
        min-width: 0;
      }

      &.pdl0 {
        padding-left: 0 !important;
      }
    }

    &.is-year-month-range {
      .setting-input {
        &.with-date {
          .ed-input-number,
          .ed-select {
            width: 103px;
          }
        }
        .ed-date-editor.ed-input {
          display: none;
        }
      }
    }
  }
}
</style>
<style lang="less">
.condition-value-select-popper {
  .ed-select-dropdown__item.selected::after {
    display: none;
  }
}
</style>
