<script setup lang="ts">
import type { Options } from '@popperjs/core'
import { computed } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import type {
  SpreadsheetFilterCondition,
  SpreadsheetFilterTreePath
} from '../../../../types/plugin'
import type { SpreadsheetFilterTreeNode } from '../../../../api/filter-option'
import {
  normalizeSpreadsheetFilterTreePath,
  resolveSpreadsheetFilterTreeLevelValue
} from '../../utils/filter-tree-values'

interface TreeOption {
  value: string
  label: string
  children: TreeOption[]
}

const props = defineProps<{
  nodes: SpreadsheetFilterTreeNode[]
  loading: boolean
  modelValue: unknown
  condition: SpreadsheetFilterCondition
  placeholder?: string
  isConfig?: boolean
  disabled?: boolean
  popperAppendTo?: string
  popperOptions?: Partial<Options>
}>()

const { t } = useI18n()
const defaultPlaceholder = computed(() => {
  const mode = props.condition.multiple
    ? 'visualization.multiple_choice'
    : 'visualization.single_choice'
  return `${t('common.please_select').trim()}（${t(mode)}）`
})

const emit = defineEmits<{
  'update:modelValue': [value: SpreadsheetFilterTreePath | SpreadsheetFilterTreePath[] | undefined]
}>()

const makeKey = (path: SpreadsheetFilterTreePath) =>
  path
    .map(item => `${String(item.treeFieldId)}:${encodeURIComponent(String(item.value))}`)
    .join('/')

const mapOptions = (
  nodes: SpreadsheetFilterTreeNode[],
  targetPathMap: Map<string, SpreadsheetFilterTreePath>,
  parentPath: SpreadsheetFilterTreePath = []
): TreeOption[] =>
  (nodes || []).map((node, index) => {
    const treeField = props.condition.treeFields[parentPath.length]
    const path = treeField
      ? [
          ...parentPath,
          {
            treeFieldId: treeField.fieldId,
            value: resolveSpreadsheetFilterTreeLevelValue(node.id, parentPath.length)
          }
        ]
      : parentPath
    const value = makeKey(path) || `unknown-${index}`
    targetPathMap.set(value, path)
    return {
      value,
      label: node.text ?? String(node.id),
      children: mapOptions(node.children || [], targetPathMap, path)
    }
  })

const normalizePaths = (value: unknown): SpreadsheetFilterTreePath[] => {
  if (!Array.isArray(value) || !value.length) return []
  const first = value[0] as Record<string, unknown> | unknown[]
  const paths =
    !Array.isArray(first) && first && 'treeFieldId' in first
      ? [value as SpreadsheetFilterTreePath]
      : (value as SpreadsheetFilterTreePath[])
  return paths.map(normalizeSpreadsheetFilterTreePath)
}

const tree = computed(() => {
  const paths = new Map<string, SpreadsheetFilterTreePath>()
  const options = mapOptions(props.nodes, paths)
  return { options, paths }
})

const selectedKeys = computed({
  get: () => {
    const keys = normalizePaths(props.modelValue).map(makeKey)
    return props.condition.multiple ? keys : keys[0]
  },
  set: value => {
    const keys = Array.isArray(value) ? value : value ? [value] : []
    const paths = keys
      .map(key => tree.value.paths.get(String(key)))
      .filter((path): path is SpreadsheetFilterTreePath => !!path)
    emit('update:modelValue', props.condition.multiple ? paths : paths[0])
  }
})
</script>

<template>
  <el-tree-select
    v-model="selectedKeys"
    class="spreadsheet-filter-tree-select"
    :data="tree.options"
    :loading="loading"
    :disabled="disabled"
    :multiple="condition.multiple"
    :show-checkbox="condition.multiple"
    :check-strictly="!condition.multiple"
    :render-after-expand="false"
    :placeholder="placeholder || defaultPlaceholder"
    :append-to="popperAppendTo"
    popper-class="spreadsheet-filter-runtime-popper"
    :popper-options="popperOptions"
    collapse-tags
    collapse-tags-tooltip
    clearable
    filterable
  />
</template>

<style scoped>
.spreadsheet-filter-tree-select {
  width: 100%;
}
</style>
