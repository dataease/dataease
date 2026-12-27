<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import type { AuthoringDataset } from '@/api/visualization/authoringTypes'
import type { Tree } from '@/views/visualized/data/dataset/form/CreatDsGroup.vue'
import DatasetIcon from '@/assets/svg/icon_dataset_outlined.svg'
import DatasetMark from '@/assets/svg/ai-authoring-dataset.svg'
import FolderIcon from '@/assets/svg/icon_folder_filled.svg'
import CloseIcon from '@/assets/svg/icon_close_outlined.svg'
import SearchIcon from '@/assets/svg/icon_search-outline_outlined.svg'

const props = defineProps<{
  popperClass?: string
  catalog: AuthoringDataset[]
  tree?: Tree[]
  selected: string
  disabled: boolean
  loading: boolean
  failed: boolean
}>()
const emit = defineEmits<{ select: [id: string]; refresh: [] }>()
const { t } = useI18n('ai_authoring')
const { t: tr } = useI18n()
const search = ref('')
const popover = ref<{ hide: () => void }>()
const trigger = ref<HTMLButtonElement>()
const searchField = ref<{ focus: () => void }>()
const treeView = ref<{ filter: (query: string) => void }>()

interface Option {
  id: string
  name: string
  children?: Option[]
}

// Preserve the native folder order but expose only leaves authorized for this AI session.
// A just-created dataset can reach the catalog before the editor refreshes its tree.
const options = computed(() => {
  const available = new Map(props.catalog.map(item => [item.id, item.name]))
  function visit(nodes: Tree[]): Option[] {
    const choices: Option[] = []
    for (const node of nodes) {
      const id = String(node.id)
      if (available.has(id)) {
        choices.push({ id, name: available.get(id)! })
        available.delete(id)
      } else if (node.children?.length) {
        const children = visit(node.children)
        if (id === '0') choices.push(...children)
        else if (children.length) choices.push({ id: 'folder-' + id, name: node.name, children })
      }
    }
    return choices
  }
  const items = visit(props.tree || [])
  for (const [id, name] of available) items.push({ id, name })
  return items
})
const match = (query: string, data: Option) =>
  !query || data.name.toLocaleLowerCase().includes(query.toLocaleLowerCase())
watch([search, options, treeView], () => treeView.value?.filter(search.value.trim()), {
  flush: 'post'
})
watch(
  () => props.disabled,
  disabled => {
    if (disabled) popover.value?.hide()
  }
)
function opened() {
  nextTick(() => searchField.value?.focus())
}
function dismiss() {
  popover.value?.hide()
  trigger.value?.focus()
}
function choose(data: Option) {
  if (!data.children && !props.disabled) {
    popover.value?.hide()
    emit('select', data.id)
  }
}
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
    @before-enter="search = ''"
    @show="opened"
  >
    <template #reference>
      <button ref="trigger" type="button" class="dataset-picker" :disabled="disabled">
        <DatasetIcon aria-hidden="true" />{{ t('chat.choose') }}
      </button>
    </template>
    <div class="dataset-menu" @keydown.stop @keydown.esc.prevent="dismiss">
      <header>
        <span>{{ t('dataset') }}</span>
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
        v-else
        ref="treeView"
        :data="options"
        :props="{ label: 'name', children: 'children' }"
        :filter-node-method="match"
        node-key="id"
        class="dataset-tree"
        :current-node-key="selected"
        :default-expanded-keys="selected ? [selected] : []"
        highlight-current
        @node-click="choose"
      >
        <template #default="{ data }">
          <span class="dataset-row" :title="data.name">
            <FolderIcon v-if="data.children" class="folder" aria-hidden="true" />
            <DatasetMark v-else aria-hidden="true" />
            <span>{{ data.name }}</span>
          </span>
        </template>
      </el-tree>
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
