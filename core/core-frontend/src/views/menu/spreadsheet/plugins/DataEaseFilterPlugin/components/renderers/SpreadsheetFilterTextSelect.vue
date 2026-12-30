<script setup lang="ts">
import type { Options } from '@popperjs/core'
import { computed, ref, watch } from 'vue'
import type { SpreadsheetFilterCondition } from '../../../../types/plugin'
import type { SpreadsheetSelectOption } from '../../utils/filter-options'

const props = defineProps<{
  options: SpreadsheetSelectOption[]
  loading: boolean
  modelValue: unknown
  condition: SpreadsheetFilterCondition
  placeholder?: string
  isConfig?: boolean
  disabled?: boolean
  popperAppendTo?: string
  popperOptions?: Partial<Options>
}>()

const emit = defineEmits<{
  'update:modelValue': [value: unknown]
}>()

const selectedValues = computed(() =>
  (Array.isArray(props.modelValue) ? props.modelValue : [props.modelValue])
    .filter(value => value !== undefined && value !== null && value !== '')
    .map(String)
)
const configMultipleValue = ref<string[]>([])
const selectRef = ref()
const tileScrollbarRef = ref()

// 平铺没有输入框回显已选值。换源后缺失的值只用于展示及取消，不能成为默认首项。
const tileOptions = computed(() => {
  if (props.isConfig || !selectedValues.value.length) return props.options
  const available = new Set(props.options.map(option => option.value))
  const missing = Array.from(new Set(selectedValues.value))
    .filter(value => !available.has(value))
    .map(value => ({ value, label: value }))
  return [...missing, ...props.options]
})

watch(
  () => props.modelValue,
  value => {
    configMultipleValue.value = Array.isArray(value) ? value.map(String) : []
  },
  { immediate: true }
)

const isTileSelected = (value: string) => selectedValues.value.includes(value)

const toggleTileOption = (value: string) => {
  if (!props.condition.multiple) {
    emit('update:modelValue', isTileSelected(value) ? '' : value)
    return
  }
  const nextValues = isTileSelected(value)
    ? selectedValues.value.filter(item => item !== value)
    : [...selectedValues.value, value]
  emit('update:modelValue', nextValues)
}

const allOptionsSelected = computed(
  () => !!props.options.length && configMultipleValue.value.length === props.options.length
)
const someOptionsSelected = computed(
  () => configMultipleValue.value.length > 0 && !allOptionsSelected.value
)
const toggleAllOptions = (checked: boolean) => {
  configMultipleValue.value = checked ? props.options.map(option => option.value) : []
}
const clearConfigMultiple = () => {
  configMultipleValue.value = []
}
const confirmConfigMultiple = () => {
  emit('update:modelValue', [...configMultipleValue.value])
  selectRef.value?.blur?.()
}
const handleSelectUpdate = (value: unknown) => {
  if (props.isConfig && props.condition.multiple) {
    configMultipleValue.value = Array.isArray(value) ? value.map(String) : []
    return
  }
  emit('update:modelValue', value)
}

const handleTileWheel = (event: WheelEvent) => {
  const scrollbar = tileScrollbarRef.value
  const wrap = scrollbar?.wrapRef as HTMLElement | undefined
  if (!wrap || wrap.scrollWidth <= wrap.clientWidth) return
  event.preventDefault()
  scrollbar.setScrollLeft(wrap.scrollLeft + (event.deltaY || event.deltaX))
}
</script>

<template>
  <el-scrollbar
    v-if="condition.displayForm === 'tile'"
    ref="tileScrollbarRef"
    class="spreadsheet-filter-tile-scrollbar"
    @wheel="handleTileWheel"
  >
    <div class="spreadsheet-filter-tile" :class="{ 'is-disabled': disabled }">
      <button
        v-for="option in tileOptions"
        :key="option.value"
        type="button"
        class="spreadsheet-filter-tile__option"
        :class="{ 'is-selected': isTileSelected(option.value) }"
        :aria-pressed="isTileSelected(option.value)"
        :disabled="disabled"
        @click="toggleTileOption(option.value)"
      >
        {{ option.label }}
      </button>
    </div>
  </el-scrollbar>
  <el-select
    v-else
    ref="selectRef"
    :model-value="isConfig && condition.multiple ? configMultipleValue : modelValue"
    :multiple="condition.multiple"
    collapse-tags
    :max-collapse-tags="1"
    :placeholder="placeholder || `请选择（${condition.multiple ? '多选' : '单选'}）`"
    :loading="loading"
    :disabled="disabled"
    :append-to="popperAppendTo"
    popper-class="spreadsheet-filter-runtime-popper"
    :popper-options="popperOptions"
    filterable
    clearable
    @update:model-value="handleSelectUpdate"
  >
    <template v-if="isConfig && condition.multiple" #header>
      <el-checkbox
        :model-value="allOptionsSelected"
        :indeterminate="someOptionsSelected"
        @change="checked => toggleAllOptions(!!checked)"
      >
        全选
      </el-checkbox>
    </template>
    <el-option
      v-for="option in options"
      :key="option.value"
      :label="option.label"
      :value="option.value"
    />
    <template v-if="isConfig && condition.multiple" #footer>
      <div class="spreadsheet-filter-multiple-footer">
        <el-button text @click.stop="clearConfigMultiple">清空</el-button>
        <el-button type="primary" @click.stop="confirmConfigMultiple">确定</el-button>
      </div>
    </template>
  </el-select>
</template>

<style scoped lang="less">
.spreadsheet-filter-tile-scrollbar {
  width: 100%;
  background-color: var(--ed-fill-color-blank);
}

.spreadsheet-filter-tile {
  width: max-content;
  min-width: 100%;
  display: flex;
  align-items: center;
  gap: 24px;

  &.is-disabled {
    cursor: not-allowed;

    .spreadsheet-filter-tile__option {
      cursor: not-allowed;
    }
  }

  &__option {
    height: 32px;
    padding: 0 0 4px;
    border: 0;
    border-bottom: 2px solid transparent;
    flex-shrink: 0;
    background: transparent;
    color: #1f2329;
    font-size: 14px;
    cursor: pointer;

    &.is-selected {
      color: var(--ed-color-primary);
      border-bottom-color: var(--ed-color-primary);
    }
  }
}

.spreadsheet-filter-multiple-footer {
  display: grid;
  grid-template-columns: 1fr 1fr;
  margin: -8px -12px;

  .ed-button {
    height: 40px;
    margin: 0;
    border-radius: 0;
  }
}
</style>
