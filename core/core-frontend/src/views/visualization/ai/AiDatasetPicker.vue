<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import type { DatasetOption } from './authoringDatasets'
import DatasetIcon from '@/assets/svg/icon_dataset_outlined.svg'
import DatasetMark from '@/assets/svg/ai-authoring-dataset.svg'
import FolderIcon from '@/assets/svg/icon_folder_filled.svg'
import CloseIcon from '@/assets/svg/icon_close_outlined.svg'
import SearchIcon from '@/assets/svg/icon_search-outline_outlined.svg'

const props = defineProps<{
  popperClass?: string
  options: DatasetOption[]
  selected: string[]
  disabled: boolean
  loading: boolean
  failed: boolean
}>()
const emit = defineEmits<{ select: [ids: string[]]; refresh: []; done: [] }>()
const { t } = useI18n('ai_authoring')
const { t: tr } = useI18n()
const search = ref('')
const popover = ref<{ hide: () => void }>()
const trigger = ref<HTMLButtonElement>()
const searchField = ref<{ focus: () => void }>()
const treeView = ref<{
  filter: (query: string) => void
  setCheckedKeys: (keys: string[]) => void
  getNode: (key: string) => { data: DatasetOption; expanded: boolean } | undefined
}>()

// Match the server's explicit dataset scope. Never truncate an author's selection.
const limit = 128
const checked = computed(() => new Set(props.selected))
const full = computed(() => checked.value.size >= limit)
const unavailable = (item: DatasetOption) =>
  !checked.value.has(item.id) && (item.disabled || full.value)
const match = (query: string, data: DatasetOption) =>
  !query || data.name.toLocaleLowerCase().includes(query.toLocaleLowerCase())
watch([search, () => props.options, treeView], () => treeView.value?.filter(search.value.trim()), {
  flush: 'post'
})
watch(
  [treeView, () => props.options, () => props.selected],
  () => treeView.value?.setCheckedKeys(props.selected),
  { flush: 'post' }
)
watch(
  () => props.disabled,
  disabled => {
    if (disabled) popover.value?.hide()
  }
)
function opened() {
  search.value = ''
  nextTick(() => searchField.value?.focus())
}
function dismiss() {
  popover.value?.hide()
  trigger.value?.focus()
}
function choose(item: DatasetOption) {
  if (item.children || props.disabled || unavailable(item)) return
  const ids = new Set(props.selected)
  if (!ids.delete(item.id)) ids.add(item.id)
  emit('select', [...ids])
}
// The built-in tree shortcut clicks the first descendant checkbox even on folder rows.
// Keep keyboard navigation separate from selecting a dataset.
function onTreeKey(event: KeyboardEvent) {
  const row = event.target
  if (!(row instanceof HTMLElement) || row.getAttribute('role') !== 'treeitem') return
  const node = treeView.value?.getNode(row.dataset.key || '')
  if (!node || !['Enter', ' ', 'ArrowLeft', 'ArrowRight'].includes(event.key)) return
  event.stopPropagation()
  event.preventDefault()
  const activate = event.key === 'Enter' || event.key === ' '
  if (node.data.children) {
    if (activate || node.expanded !== (event.key === 'ArrowRight')) row.click()
  } else if (activate) choose(node.data)
}
function done() {
  popover.value?.hide()
  emit('done')
}
defineExpose({ open: () => trigger.value?.click() })
</script>

<template>
  <el-popover
    ref="popover"
    :popper-class="popperClass"
    trigger="click"
    :width="320"
    :disabled="disabled"
    :persistent="false"
    :show-arrow="false"
    :offset="6"
    :popper-style="{ padding: '4px', maxWidth: 'calc(100vw - 24px)', borderRadius: '10px' }"
    placement="top-start"
    @before-enter="opened"
  >
    <template #reference>
      <button ref="trigger" type="button" class="dataset-picker" :disabled="disabled">
        <DatasetIcon aria-hidden="true" />{{ t('chat.choose') }}
      </button>
    </template>
    <div class="dataset-menu" @keydown.stop @keyup.space.stop @keydown.esc.prevent="dismiss">
      <header>
        <span>{{ t('chat.chooseMultiple') }}</span>
        <button type="button" :aria-label="tr('commons.close')" @click="dismiss">
          <CloseIcon aria-hidden="true" />
        </button>
      </header>
      <div class="search">
        <el-input
          ref="searchField"
          v-model="search"
          :placeholder="tr('commons.search')"
          :aria-label="tr('commons.search')"
          clearable
          :prefix-icon="SearchIcon"
        />
      </div>
      <p v-if="failed" role="status">
        {{ t('editor.retry_access') }}
        <button type="button" @click="emit('refresh')">{{ t('retry') }}</button>
      </p>
      <p v-else-if="loading" role="status">{{ t('chat.steps.catalog') }}</p>
      <el-tree
        v-if="options.length"
        ref="treeView"
        :data="options"
        :props="{ label: 'name', children: 'children' }"
        :filter-node-method="match"
        node-key="id"
        class="dataset-tree"
        :default-expanded-keys="selected"
        check-strictly
        @keydown.capture="onTreeKey"
        @node-click="choose"
      >
        <template #default="{ data }">
          <span
            class="dataset-row"
            :class="{ unavailable: !data.children && unavailable(data) }"
            :title="data.disabled ? t('chat.noFields') : data.name"
          >
            <FolderIcon v-if="data.children" class="folder" aria-hidden="true" />
            <template v-else>
              <input
                type="checkbox"
                :aria-label="data.name"
                :checked="checked.has(data.id)"
                :disabled="disabled || unavailable(data)"
                @click.stop
                @change="choose(data)"
              />
              <DatasetMark aria-hidden="true" />
            </template>
            <span>{{ data.name }}</span>
          </span>
        </template>
      </el-tree>
      <footer>
        <span role="status">{{
          t(full ? 'chat.datasetLimit' : 'chat.selectedCount', { count: selected.length })
        }}</span>
        <button v-if="selected.length" type="button" @click="emit('select', [])">
          {{ t('chat.clearSelection') }}
        </button>
        <button type="button" class="done" @click="done">{{ t('chat.done') }}</button>
      </footer>
    </div>
  </el-popover>
</template>

<style scoped lang="less">
button {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px;
  border: 0;
  border-radius: 6px;
  font: inherit;
  color: inherit;
  background: transparent;
  cursor: pointer;

  &:disabled {
    color: var(--placeholder, #8f959e);
    cursor: not-allowed;
  }

  &:hover:not(:disabled),
  &:focus-visible {
    background: var(--control-hover, #f0f1f3);
  }

  svg {
    width: 16px;
    height: 16px;
    fill: currentColor;
  }
}

.dataset-picker {
  height: 32px;
  margin-left: -4px;
}

.dataset-menu {
  color: var(--text, #1f2329);
  font-size: 14px;

  header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    font-weight: 500;
    height: 34px;
    padding: 0 4px 0 8px;
  }

  .search {
    padding: 8px;
  }

  p {
    padding: 8px;
    color: var(--muted, #646a73);

    button {
      color: var(--accent, #3370ff);
    }
  }

  footer {
    display: flex;
    align-items: center;
    gap: 8px;
    margin-top: 6px;
    padding: 8px 8px 4px;
    border-top: 1px solid var(--line, #e4e6eb);

    span {
      margin-right: auto;
      font-size: 12px;
      color: var(--muted, #646a73);
    }

    .done {
      color: var(--accent, #3370ff);
      font-weight: 500;
    }
  }

  .dataset-tree {
    max-height: min(240px, 40vh);
    overflow: auto;
    overscroll-behavior: contain;
  }
}

.dataset-row {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-width: 0;

  svg {
    flex: none;
    width: 16px;
    height: 16px;
  }

  input {
    flex: none;
    margin: 0;
    width: 14px;
    height: 14px;
    cursor: pointer;
    accent-color: #3370ff;
  }

  &.unavailable {
    color: var(--placeholder, #8f959e);
    cursor: not-allowed;
  }

  .folder {
    fill: #ffb600;
  }

  span {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}
</style>
