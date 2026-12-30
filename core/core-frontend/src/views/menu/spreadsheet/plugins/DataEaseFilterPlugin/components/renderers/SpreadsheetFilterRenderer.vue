<script setup lang="ts">
import { computed, onBeforeUnmount, ref, shallowRef, watch } from 'vue'
import { debounce, isEqual } from 'lodash-es'
import {
  getFilterOptionKey,
  getFirstFilterOption,
  loadFilterOptions,
  type SpreadsheetFilterOptions
} from '../../utils/filter-options'
import type { Options } from '@popperjs/core'
import type { SpreadsheetFilterCondition } from '../../../../types/plugin'
import SpreadsheetFilterTime from './SpreadsheetFilterTime.vue'
import SpreadsheetFilterNumberRange from './SpreadsheetFilterNumberRange.vue'
import SpreadsheetFilterTextSearch from './SpreadsheetFilterTextSearch.vue'
import SpreadsheetFilterTextSelect from './SpreadsheetFilterTextSelect.vue'
import SpreadsheetFilterTreeSelect from './SpreadsheetFilterTreeSelect.vue'

const props = defineProps<{
  modelValue: unknown
  condition: SpreadsheetFilterCondition
  resetOptions?: SpreadsheetFilterOptions
  placeholder?: string
  isConfig?: boolean
  disabled?: boolean
  popperAppendTo?: string
  popperOptions?: Partial<Options>
}>()

const emit = defineEmits<{
  'update:modelValue': [value: unknown]
  commit: []
  'options-ready': [firstValue: unknown]
}>()

const component = computed(() => {
  if (props.condition.displayType === 'textSearch') {
    return SpreadsheetFilterTextSearch
  }
  if (props.condition.displayType === 'treeSelect') {
    return SpreadsheetFilterTreeSelect
  }
  if (props.condition.displayType === 'numberRange') {
    return SpreadsheetFilterNumberRange
  }
  if (['time', 'timeRange'].includes(props.condition.displayType)) {
    return SpreadsheetFilterTime
  }
  return SpreadsheetFilterTextSelect
})

const options = shallowRef<SpreadsheetFilterOptions>()
const loading = ref(false)
const requestKey = computed(() => getFilterOptionKey(props.condition))
const optionProps = computed(() => {
  if (!requestKey.value) return {}
  if (props.condition.displayType === 'treeSelect') {
    const nodes = options.value?.type === 'tree' ? options.value.items : []
    return { nodes, loading: loading.value }
  }
  const items = options.value?.type === 'select' ? options.value.items : []
  return { options: items, loading: loading.value }
})

// 运行时由查询栏决定是否接收首项，只有配置弹窗实时更新默认值预览。
const syncDefaultPreview = () => {
  const { defaultValueEnabled, defaultValueFirstItem } = props.condition
  if (!props.isConfig || !defaultValueEnabled || !defaultValueFirstItem || !requestKey.value) return
  const first = getFirstFilterOption(props.condition, options.value)
  if (!isEqual(props.modelValue, first)) emit('update:modelValue', first)
}

let loadSequence = 0
const loadOptions = async (sequence: number) => {
  const key = requestKey.value
  loading.value = true
  let result: SpreadsheetFilterOptions | undefined
  try {
    result = await loadFilterOptions(props.condition)
  } catch {
    // 首次加载失败也要结束等待，必填校验会阻止相关区域无条件取数。
  }
  if (sequence !== loadSequence || key !== requestKey.value) return
  loading.value = false
  options.value = result
  syncDefaultPreview()
  emit('options-ready', getFirstFilterOption(props.condition, result))
}

const reloadOptions = debounce(loadOptions, 300)
watch(
  [requestKey, () => props.resetOptions],
  ([key, resetOptions], [previousKey, previousOptions]) => {
    const hasResetOptions = resetOptions && resetOptions !== previousOptions
    if (key === previousKey && !hasResetOptions) return
    // 换源时立即作废上一次请求，即使在防抖期间切回原来源也不能接收旧响应。
    const sequence = ++loadSequence
    reloadOptions.cancel()
    if (!key || hasResetOptions) {
      // 重置已取回整份候选，避免二次取数覆盖本次结果。
      loading.value = false
      options.value = resetOptions
    } else if (previousKey) {
      reloadOptions(sequence)
    } else {
      void loadOptions(sequence)
    }
  },
  { immediate: true }
)

onBeforeUnmount(() => {
  reloadOptions.cancel()
  loadSequence++
})

watch(
  [
    () => props.condition.defaultValueEnabled,
    () => props.condition.defaultValueFirstItem,
    () => props.condition.multiple
  ],
  syncDefaultPreview
)
</script>

<template>
  <component
    :is="component"
    v-bind="optionProps"
    :model-value="modelValue"
    :condition="condition"
    :placeholder="placeholder"
    :is-config="isConfig"
    :disabled="disabled"
    :popper-append-to="popperAppendTo"
    :popper-options="popperOptions"
    @update:model-value="value => emit('update:modelValue', value)"
    @commit="emit('commit')"
  />
</template>
