<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Operation } from '@element-plus/icons-vue'
import dayjs from 'dayjs'
import { ElConfigProvider } from 'element-plus-secondary'
import { useLocaleStoreWithOut } from '@/store/modules/locale'
import { useI18n } from '@/hooks/web/useI18n'
import type {
  SpreadsheetFilterCondition,
  SpreadsheetFilterTimeFilterRange
} from '../../../../types/plugin'
import SpreadsheetFilterRenderer from '../renderers/SpreadsheetFilterRenderer.vue'
import SpreadsheetFilterTimeRangeDialog from './SpreadsheetFilterTimeRangeDialog.vue'
import { getSpreadsheetFilterTimeGranularities } from '../../utils/filter-condition-rules'
import {
  getSingleRelativeOptions,
  getRangeRelativeOptions,
  isInvalidTimeRange,
  onPasteNumber,
  preventInvalidNumberKeys,
  resetTimeConditionOnGranularityChange,
  resolveDynamicTimeDefault
} from '../../utils/time-filter'

const localeStore = useLocaleStoreWithOut()
const { t } = useI18n()
const elLocale = computed(() => localeStore.getCurrentLocale.elLocale)

const props = defineProps<{ condition: SpreadsheetFilterCondition }>()
const rangePopoverVisible = ref(false)
const isRange = computed(() => props.condition.displayType === 'timeRange')
const granularityLabels = {
  year: 'dynamic_time.year',
  month: 'chart.y_M',
  date: 'chart.y_M_d',
  datetime: 'chart.y_M_d_H_m_s'
}
const granularityOptions = computed(() => getSpreadsheetFilterTimeGranularities(props.condition))
const allUnits = [
  { label: '年', value: 'year' },
  { label: '月', value: 'month' },
  { label: '日', value: 'day' }
]
const currentGranularity = computed(() =>
  isRange.value ? props.condition.timeRangeGranularity : props.condition.timeGranularity
)
const baseGranularity = computed(() => currentGranularity.value.replace('range', ''))
const units = computed(() => {
  const count = baseGranularity.value === 'year' ? 1 : baseGranularity.value === 'month' ? 2 : 3
  return allUnits.slice(0, count)
})
const relativeOptions = computed(() =>
  isRange.value
    ? getRangeRelativeOptions(currentGranularity.value)
    : getSingleRelativeOptions(currentGranularity.value)
)
const dynamicPreview = computed(() => resolveDynamicTimeDefault(props.condition))
const rangeConfigured = computed(() => {
  const range = props.condition.timeFilterRange
  return range?.intervalType !== 'none' || !!range?.dynamicWindow
})
const applyRange = (value: SpreadsheetFilterTimeFilterRange) => {
  props.condition.timeFilterRange = value
}
const normalizeRelativeDefaults = () => {
  props.condition.timeDynamicDefault.offset.value = Math.abs(
    props.condition.timeDynamicDefault.offset.value || 0
  )
  props.condition.timeDynamicDefault.offset.relativeToCurrent ||= 'custom'
  props.condition.timeDynamicDefault.offset.direction ||= 'before'
  props.condition.timeDynamicDefault.time ||= dayjs().format('HH:mm:ss')
  for (const side of ['start', 'end'] as const) {
    props.condition.timeRangeDynamicDefault[side].value = Math.abs(
      props.condition.timeRangeDynamicDefault[side].value || 0
    )
    props.condition.timeRangeDynamicDefault[side].relativeToCurrent ||= 'custom'
    props.condition.timeRangeDynamicDefault[side].direction ||= 'before'
    props.condition.timeRangeDynamicDefault[side].time ||= dayjs().format('HH:mm:ss')
  }
}
normalizeRelativeDefaults()
watch(
  () => [props.condition.id, currentGranularity.value] as const,
  ([conditionId, granularity], [previousConditionId, previousGranularity]) => {
    if (conditionId !== previousConditionId || granularity === previousGranularity) return
    resetTimeConditionOnGranularityChange(props.condition)
  },
  { flush: 'sync' }
)
watch(
  units,
  options => {
    const allowed = new Set(options.map(item => item.value))
    const fallback = options[options.length - 1]?.value || 'year'
    if (!allowed.has(props.condition.timeDynamicDefault.offset.unit)) {
      props.condition.timeDynamicDefault.offset.unit = fallback
    }
    for (const side of ['start', 'end'] as const) {
      if (!allowed.has(props.condition.timeRangeDynamicDefault[side].unit)) {
        props.condition.timeRangeDynamicDefault[side].unit = fallback
      }
      const filterRangeDynamic = props.condition.timeFilterRange[side]?.dynamic
      if (filterRangeDynamic && !allowed.has(filterRangeDynamic.unit)) {
        filterRangeDynamic.unit = fallback
      }
    }
  },
  { immediate: true }
)
</script>

<template>
  <el-config-provider :locale="elLocale" namespace="ed">
    <el-form-item label="时间粒度">
      <el-select v-if="!isRange" v-model="condition.timeGranularity">
        <el-option
          v-for="unit in granularityOptions"
          :key="unit"
          :label="t(granularityLabels[unit])"
          :value="unit"
        />
      </el-select>
      <el-select v-else v-model="condition.timeRangeGranularity">
        <el-option
          v-for="unit in granularityOptions"
          :key="unit"
          :label="t(granularityLabels[unit])"
          :value="`${unit}range`"
        />
      </el-select>
    </el-form-item>

    <div class="time-config__full-row">
      <div class="time-config__block">
        <el-checkbox v-model="condition.timeFilterRangeEnabled">设置时间筛选范围</el-checkbox>
        <div class="time-config__range-actions">
          <el-popover
            v-model:visible="rangePopoverVisible"
            trigger="click"
            :show-arrow="false"
            placement="bottom-start"
            :width="520"
            popper-class="spreadsheet-filter-time-range-popper"
            :disabled="!condition.timeFilterRangeEnabled"
          >
            <template #reference>
              <el-button
                class="time-config__setting"
                link
                type="primary"
                :disabled="!condition.timeFilterRangeEnabled"
              >
                <el-icon><Operation /></el-icon>设置
              </el-button>
            </template>
            <SpreadsheetFilterTimeRangeDialog
              :value="condition.timeFilterRange"
              :is-range="isRange"
              :granularity="isRange ? condition.timeRangeGranularity : condition.timeGranularity"
              @change="applyRange"
            />
          </el-popover>
          <span v-if="rangeConfigured" class="time-config__configured">已配置</span>
        </div>
      </div>
    </div>

    <div class="time-config__full-row">
      <el-checkbox v-model="condition.defaultValueEnabled">设置默认值</el-checkbox>
    </div>
    <template v-if="condition.defaultValueEnabled">
      <el-form-item label="默认值类型">
        <el-radio-group v-model="condition.timeDefaultType">
          <el-radio label="dynamic">动态时间</el-radio>
          <el-radio label="fixed">固定时间</el-radio>
        </el-radio-group>
      </el-form-item>
      <div v-if="condition.timeDefaultType === 'fixed'" class="time-config__fixed-value">
        <SpreadsheetFilterRenderer
          v-model="condition.defaultValue"
          :condition="condition"
          is-config
        />
      </div>
      <template v-else-if="!isRange">
        <div class="time-config__nested-row">
          <el-select
            v-model="condition.timeDynamicDefault.offset.relativeToCurrent"
            class="time-config__relative-select"
          >
            <el-option
              v-for="item in relativeOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </div>
        <el-form-item
          v-if="condition.timeDynamicDefault.offset.relativeToCurrent === 'custom'"
          label="时间"
        >
          <div
            class="time-config__custom"
            :class="{ 'time-config__custom--with-time': condition.timeGranularity === 'datetime' }"
          >
            <el-input-number
              v-model="condition.timeDynamicDefault.offset.value"
              :min="0"
              :step="1"
              :precision="0"
              step-strictly
              controls-position="right"
              @keydown="preventInvalidNumberKeys"
              @paste="onPasteNumber"
            />
            <el-select v-model="condition.timeDynamicDefault.offset.unit"
              ><el-option v-for="unit in units" :key="unit.value" v-bind="unit"
            /></el-select>
            <el-select v-model="condition.timeDynamicDefault.offset.direction"
              ><el-option label="前" value="before" /><el-option label="后" value="after"
            /></el-select>
            <div v-if="condition.timeGranularity === 'datetime'" class="time-config__time-control">
              <el-time-picker
                v-model="condition.timeDynamicDefault.time"
                value-format="HH:mm:ss"
                format="HH:mm:ss"
                style="width: 100%"
              />
            </div>
          </div>
        </el-form-item>
        <el-form-item label="预览"
          ><SpreadsheetFilterRenderer :model-value="dynamicPreview" :condition="condition" disabled
        /></el-form-item>
      </template>
      <template v-else>
        <div class="time-config__nested-row">
          <el-select
            v-model="condition.timeRangeDynamicDefault.start.relativeToCurrent"
            class="time-config__relative-select"
          >
            <el-option
              v-for="item in relativeOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </div>
        <template v-if="condition.timeRangeDynamicDefault.start.relativeToCurrent === 'custom'">
          <el-form-item
            v-for="side in (['start', 'end'] as const)"
            :key="side"
            :label="side === 'start' ? '开始时间' : '结束时间'"
          >
            <div
              class="time-config__custom"
              :class="{
                'time-config__custom--with-time': condition.timeRangeGranularity === 'datetimerange'
              }"
            >
              <el-input-number
                v-model="condition.timeRangeDynamicDefault[side].value"
                :min="0"
                :step="1"
                :precision="0"
                step-strictly
                controls-position="right"
                @keydown="preventInvalidNumberKeys"
                @paste="onPasteNumber"
              />
              <el-select v-model="condition.timeRangeDynamicDefault[side].unit"
                ><el-option v-for="unit in units" :key="unit.value" v-bind="unit"
              /></el-select>
              <el-select v-model="condition.timeRangeDynamicDefault[side].direction"
                ><el-option label="前" value="before" /><el-option label="后" value="after"
              /></el-select>
              <div
                v-if="condition.timeRangeGranularity === 'datetimerange'"
                class="time-config__time-control"
              >
                <el-time-picker
                  v-model="condition.timeRangeDynamicDefault[side].time"
                  value-format="HH:mm:ss"
                  format="HH:mm:ss"
                  style="width: 100%"
                />
              </div>
            </div>
          </el-form-item>
        </template>
        <el-form-item label="预览">
          <el-text v-if="isInvalidTimeRange(condition, dynamicPreview)" type="danger">
            {{ t('spreadsheet.filter_time_range_invalid') }}
          </el-text>
          <SpreadsheetFilterRenderer
            v-else
            :model-value="dynamicPreview"
            :condition="condition"
            disabled
          />
        </el-form-item>
      </template>
    </template>
  </el-config-provider>
</template>

<style scoped>
.time-config__block {
  width: 100%;
}
.time-config__full-row {
  margin-bottom: 18px;
}
.time-config__nested-row {
  margin-bottom: 18px;
  padding-left: 48px;
}
.time-config__relative-select {
  width: 100%;
}
.time-config__fixed-value {
  width: calc(100% - 48px);
  margin-bottom: 18px;
  padding-left: 48px;
}
.time-config__range-actions {
  display: flex;
  align-items: center;
  gap: 0;
  margin-top: 4px;
}
.time-config__setting {
  margin: 0;
  padding: 0;
}
.time-config__configured {
  display: inline-block;
  padding: 1px 4px;
  line-height: 14px;
  margin-left: 2px;
  border-radius: 2px;
  font-size: 10px;
  color: #646a73;
  background: #f0f1f3;
}
.time-config__custom {
  display: flex;
  gap: 8px;
  width: 100%;
  min-width: 0;
}
.time-config__custom > * {
  flex: 1 1 0;
  width: 0;
  min-width: 0;
}
.time-config__custom > :first-child {
  flex-grow: 0.8;
}
.time-config__custom :deep(.el-input-number) {
  width: 100%;
  min-width: 0;
}
.time-config__custom--with-time > :first-child {
  flex-grow: 0.8;
}
.time-config__custom--with-time > :nth-child(2),
.time-config__custom--with-time > :nth-child(3) {
  flex-grow: 0.7;
}
.time-config__custom--with-time > :nth-child(4) {
  flex-grow: 1.5;
}
.time-config__time-control {
  width: 0;
  min-width: 0;
}
.time-config__time-control :deep(.el-date-editor) {
  width: 100% !important;
  min-width: 0;
}
</style>
