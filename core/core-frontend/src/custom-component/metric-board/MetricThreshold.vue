<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { bignumber } from 'mathjs'
import { useI18n } from '@/hooks/web/useI18n'
import { initFormatCfgUnit, valueFormatter } from '@/views/chart/components/js/formatter'
import Control from './MetricControl.vue'
import { label, uid, type MetricRule } from './model'

const props = defineProps<{
  chart: ChartObj
  focus?: { viewId: string; uid: string }
  effect: 'light' | 'dark'
}>()
const emit = defineEmits(['render'])
const { t } = useI18n()
const colors = ['#e34d59', '#05a369', '#ff9635', '#3370ff']
const terms = ['lt', 'le', 'gt', 'ge']
const board = computed(() => props.chart.senior.metricBoard)
const selected = ref('')
const field = computed(
  () => props.chart.yAxis.find(f => uid(f) === selected.value) || props.chart.yAxis[0]
)
const id = computed(() => (field.value ? uid(field.value) : ''))
const rule = computed(() => {
  const current = board.value.thresholds?.[id.value]
  if (current) return current
  const old = board.value.rules?.[id.value]?.[0]
  return {
    enabled: !!old && board.value.rulesEnabled !== false,
    term: old?.term || old?.op || 'lt',
    value: old?.value ?? 0,
    color: old?.color || colors[0],
    min: old?.min,
    max: old?.max
  }
})
watch(
  () => props.focus,
  focus => {
    if (focus?.viewId === props.chart.id) selected.value = focus.uid
  },
  { immediate: true }
)

// 阈值按展示单位编辑，仍以原值存储，避免切换格式改变规则的命中范围
const unit = computed(() => {
  const cfg = { ...field.value?.formatterCfg }
  if (cfg.type === 'percent') return { factor: 0.01, text: '%' }
  if (cfg.type !== 'value' && cfg.type !== 'auto') return { factor: 1, text: '' }
  initFormatCfgUnit(cfg)
  // 用未保留小数的 0 取出项目格式化器拼接的单位和后缀
  const text = valueFormatter(0, { ...cfg, type: 'auto', suffix: cfg.suffix || '' }).slice(1)
  return { factor: cfg.unit, text }
})
const draft = ref<string>()
const invalid = ref(false)
watch([id, unit, rule], () => {
  draft.value = undefined
  invalid.value = false
})
function set(patch: Partial<MetricRule & { enabled: boolean }>) {
  board.value.thresholds = {
    ...board.value.thresholds,
    [id.value]: { ...rule.value, ...patch }
  }
  emit('render')
}
const display = (raw: number | string) => bignumber(Number(raw)).div(unit.value.factor).toNumber()
function update(input: string) {
  const value = bignumber(Number(input)).times(unit.value.factor).toNumber()
  invalid.value = !input.trim() || !Number.isFinite(value)
  if (!invalid.value) set({ value })
}
</script>
<template>
  <div v-if="field" class="mb-rules">
    <control label="ruleMetric">
      <el-select
        size="small"
        :effect="effect"
        filterable
        :model-value="id"
        @change="v => (selected = v)"
      >
        <el-option v-for="f in chart.yAxis" :key="uid(f)" :label="label(f)" :value="uid(f)" />
      </el-select>
    </control>
    <control label="ruleEnabled" :value="rule.enabled" @change="enabled => set({ enabled })" />
    <template v-if="rule.enabled">
      <control label="ruleTerm">
        <el-select
          size="small"
          :effect="effect"
          :model-value="rule.term"
          @change="term => set({ term })"
        >
          <el-option
            v-if="!terms.includes(rule.term)"
            disabled
            :label="t('chart.filter_' + rule.term)"
            :value="rule.term"
          />
          <el-option
            v-for="term in terms"
            :key="term"
            :label="t('chart.filter_' + term)"
            :value="term"
          />
        </el-select>
      </control>
      <control label="ruleValue">
        <div class="inline">
          <el-input
            v-if="rule.term === 'between'"
            size="small"
            :effect="effect"
            readonly
            :model-value="display(rule.min) + ' – ' + display(rule.max)"
          />
          <el-input
            v-else
            type="number"
            step="any"
            size="small"
            :effect="effect"
            :model-value="draft ?? display(rule.value)"
            @input="v => (draft = v)"
            @change="update"
          />
          <span v-if="unit.text" class="unit" :title="unit.text">{{ unit.text }}</span>
        </div>
      </control>
      <div v-if="invalid" class="invalid" role="alert">{{ t('chart.value_error') }}</div>
      <control label="ruleColor">
        <div class="swatches">
          <button
            v-for="color in colors"
            :key="color"
            type="button"
            :style="{ backgroundColor: color }"
            :aria-label="color"
            :aria-pressed="rule.color === color"
            @click="set({ color })"
          />
          <el-color-picker
            size="small"
            show-alpha
            :effect="effect"
            :model-value="rule.color"
            :title="t('chart.mb.custom')"
            @change="color => set({ color: color || colors[0] })"
          />
        </div>
      </control>
    </template>
  </div>
  <div v-else class="hint">{{ t('chart.mb.addMetricFirst') }}</div>
</template>
<style scoped lang="less">
.mb-rules {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 12px;
}
.swatches {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 6px;
  button {
    cursor: pointer;
    padding: 0;
    width: 19px;
    height: 19px;
    border-radius: 4px;
    border: 1px solid #15244312;
    &[aria-pressed='true'] {
      outline: 1px solid #3370ff;
      outline-offset: 2px;
    }
  }
  :deep(.ed-color-picker),
  :deep(.ed-color-picker__trigger) {
    padding: 0;
    width: 22px;
    height: 22px;
  }
  :deep(.ed-color-picker__color) {
    border-radius: 4px;
    overflow: hidden;
  }
  :deep(.ed-color-picker__icon) {
    display: none;
  }
}
.inline {
  display: flex;
  align-items: center;
  gap: 6px;
}
.inline > :first-child {
  min-width: 0;
  flex: 1;
}
.unit {
  max-width: 45%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.hint {
  color: var(--ed-text-color-secondary, #8f959e);
}
.invalid {
  color: var(--ed-color-danger, #f54a45);
}
</style>
