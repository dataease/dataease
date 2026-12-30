<script setup lang="ts">
import { ArrowDown, ArrowUp } from '@element-plus/icons-vue'
import type { Options } from '@popperjs/core'
import { useLocale, useNamespace } from 'element-plus-secondary/es'
import { computed } from 'vue'
import type { SpreadsheetFilterCondition } from '../../../../types/plugin'
import { parseSqlDecimal, parseSqlInteger } from '../../utils/sql-parameters'

const props = defineProps<{
  modelValue: unknown
  condition?: SpreadsheetFilterCondition
  placeholder?: string
  isConfig?: boolean
  disabled?: boolean
  popperAppendTo?: string
  popperOptions?: Partial<Options>
}>()

type RangeValue = string | number | null | undefined
const emit = defineEmits<{
  'update:modelValue': [value: [RangeValue, RangeValue]]
}>()

const { t } = useLocale()
const ns = useNamespace('input-number')
const sides = [0, 1] as const
const steps = [
  { name: 'increase', delta: 1, icon: ArrowUp },
  { name: 'decrease', delta: -1, icon: ArrowDown }
] as const
const range = computed<[RangeValue, RangeValue]>(() => {
  const values = Array.isArray(props.modelValue) ? props.modelValue : []
  return [values[0], values[1]]
})

// 同一端可绑定多个区域，只要包含整数参数，就按整数格式输入和步进。
const parameterTypes = computed(() =>
  sides.map(index => {
    const fields = props.condition?.linkedFields.filter(
      field => field.groupType === 'p' && !!field.rangeEnd === (index === 1)
    )
    if (!fields?.length) return
    return fields.some(field => field.deType === 2) ? 'integer' : 'decimal'
  })
)

const updateValue = (index: 0 | 1, value: RangeValue) => {
  const next: [RangeValue, RangeValue] = [...range.value]
  next[index] = value
  emit('update:modelValue', next)
}

const updateParameter = (index: 0 | 1, text: string) => {
  // 小数和长整数保留输入原文，避免 el-input-number 在校验前舍入。
  const number = Number(text)
  const exact = Number.isSafeInteger(number) && String(number) === text
  updateValue(index, exact ? number : text)
}

const stepParameter = (index: 0 | 1, delta: number) => {
  if (props.disabled) return
  const raw = range.value[index]
  const value = raw == null || raw === '' ? 0 : raw
  if (parameterTypes.value[index] === 'decimal') {
    const current = parseSqlDecimal(value)
    if (!current) return
    const next = current.plus(delta)
    if (next.minus(delta).eq(current)) updateParameter(index, next.toString())
    return
  }
  const current = parseSqlInteger(value)
  if (current === undefined) return
  const next = current + BigInt(delta)
  if (BigInt.asIntN(64, next) === next) updateParameter(index, String(next))
}

const numberValue = (value: RangeValue) => {
  if (value == null || value === '') return undefined
  return Number(value)
}
</script>

<template>
  <div class="spreadsheet-filter-number-range">
    <template v-for="index in sides" :key="index">
      <span v-if="index === 1" class="spreadsheet-filter-number-range__separator">-</span>
      <div
        v-if="parameterTypes[index]"
        :class="[ns.b(), ns.is('controls-right'), ns.is('disabled', disabled)]"
      >
        <button
          v-for="step in steps"
          :key="step.name"
          type="button"
          tabindex="-1"
          class="spreadsheet-filter-number-range__step"
          :class="ns.e(step.name)"
          :aria-label="t('el.inputNumber.' + step.name)"
          :disabled="disabled"
          @mousedown.prevent
          @click="stepParameter(index, step.delta)"
        >
          <el-icon :size="12"><component :is="step.icon" /></el-icon>
        </button>
        <el-input
          :model-value="range[index]"
          :title="String(range[index] ?? '')"
          :disabled="disabled"
          :placeholder="placeholder || (index === 0 ? '最小值' : '最大值')"
          :inputmode="parameterTypes[index] === 'integer' ? 'numeric' : 'decimal'"
          @update:model-value="value => updateParameter(index, value)"
          @keydown.up.stop.prevent="stepParameter(index, 1)"
          @keydown.down.stop.prevent="stepParameter(index, -1)"
        />
      </div>
      <el-input-number
        v-else
        :model-value="numberValue(range[index])"
        :disabled="disabled"
        controls-position="right"
        :placeholder="placeholder || (index === 0 ? '最小值' : '最大值')"
        @update:model-value="value => updateValue(index, value)"
      />
    </template>
  </div>
</template>

<style scoped lang="less">
.spreadsheet-filter-number-range {
  display: flex;
  align-items: center;
  gap: 6px;
  width: 100%;

  &__separator {
    color: #8f959e;
    flex-shrink: 0;
  }

  &__step {
    padding: 0;
    border: 0;
    border-left: var(--ed-border);
  }

  :deep(.ed-input-number),
  :deep(.el-input-number) {
    min-width: 0;
    flex: 1;
  }

  // 步进按钮使用默认白底时会遮住输入框的自定义粗边框，改为透明后保持边框和填充连续。
  :deep(.ed-input-number__increase),
  :deep(.ed-input-number__decrease) {
    background-color: transparent !important;
    // 配置弹窗未设置查询栏的自定义边框色，沿用输入框的主题边框色。
    border-color: var(--dataease-filter-border-color, var(--ed-border-color)) !important;

    [class*='ed-icon'] {
      color: var(--dataease-filter-control-color) !important;
    }
  }
}
</style>
