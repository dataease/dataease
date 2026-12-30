<script setup lang="ts">
import { computed, nextTick, ref, shallowRef } from 'vue'
import { DataEaseError } from '@/config/axios/error'
import { presentError } from '@/config/axios/errorPresenter'
import { ElMessage, ElMessageBox } from 'element-plus-secondary'
import { useAppStoreWithOut } from '@/store/modules/app'
import { useI18n } from '@/hooks/web/useI18n'
import { moveResource, queryTreeApi } from '@/api/visualization/dataVisualization'
import { moveDatasetTree, getDatasetTree } from '@/api/dataset'
import { move as moveDatasource, listDatasources } from '@/api/datasource'
import { move as moveForm, listDataFillingForms } from '@/views/menu/data/data-filling/data-filling'
import { move as moveSheet, tree as sheetTree } from '@/views/menu/spreadsheet/api'
import {
  canOfferMove,
  folderChoices,
  expectedOrg,
  defaultRetention,
  locateMoveSource,
  type MoveId,
  type MoveNode,
  type MoveKind
} from './resourceMove'
import dvFolder from '@/assets/svg/dv-folder.svg'
import dvSortAsc from '@/assets/svg/dv-sort-asc.svg'
import dvSortDesc from '@/assets/svg/dv-sort-desc.svg'
import infoIcon from '@/assets/svg/icon_info_outlined.svg'
import searchIcon from '@/assets/svg/icon_search-outline_outlined.svg'
import { emptyStateIcons } from '@/utils/emptyStateIcons'

const emit = defineEmits(['moved', 'refresh'])
const { t } = useI18n()
const app = useAppStoreWithOut()
const visible = ref(false)
const busy = ref(false)
const confirming = ref(false)
const loading = ref(false)
const loadFailed = ref(false)
const source = shallowRef<MoveNode>()
const target = shallowRef<MoveNode>()
const folders = shallowRef<MoveNode[]>([])
const kind = ref<MoveKind>('dashboard')
const treePanel = ref<HTMLElement>()
const search = ref('')
const sort = ref<'original' | 'name_asc' | 'name_desc'>('original')
const expanded = ref<MoveId[]>([])
const keepUser = ref(false)
const keepRole = ref(false)
const cascade = ref(false)
let generation = 0
const enterprise = computed(() => app.getXpackValid)
const locked = computed(() => busy.value || confirming.value)
const showCascade = computed(() => source.value?.leaf === false && !!source.value.children?.length)
const keyword = computed(() => search.value.trim().toLocaleLowerCase())
const currentFolder = (node: MoveNode) => String(node.id) === String(source.value?.pid)
const nodeLabel = (node: MoveNode) =>
  node.name === 'root' && String(node.id) === '0' ? t('spreadsheet.root_folder') : node.name

function displayFolders(nodes: MoveNode[]): MoveNode[] {
  const result = nodes.flatMap(node => {
    const children = displayFolders(node.children ?? [])
    return !keyword.value ||
      children.length ||
      nodeLabel(node).toLocaleLowerCase().includes(keyword.value)
      ? [{ ...node, children }]
      : []
  })
  if (sort.value !== 'original') {
    const order = sort.value === 'name_asc' ? 1 : -1
    result.sort((a, b) => order * nodeLabel(a).localeCompare(nodeLabel(b), 'zh-Hans-CN'))
  }
  return result
}

const displayed = computed(() => displayFolders(folders.value))

function folderPath(nodes: MoveNode[], id: MoveId | undefined): MoveId[] {
  for (const node of nodes) {
    if (String(node.id) === String(id)) return [node.id]
    const path = folderPath(node.children ?? [], id)
    if (path.length) return [node.id, ...path]
  }
  return []
}

const displayedKeys = (nodes: MoveNode[]): MoveId[] =>
  nodes.flatMap(node => [node.id, ...displayedKeys(node.children ?? [])])
const expandedKeys = computed(() =>
  keyword.value ? displayedKeys(displayed.value) : expanded.value
)
const targetHidden = computed(
  () => !!(keyword.value && target.value && !folderPath(displayed.value, target.value.id).length)
)
const missingOrg = computed(
  () =>
    enterprise.value &&
    target.value &&
    (expectedOrg(source.value) === undefined || expectedOrg(target.value) === undefined)
)
const canSubmit = computed(
  () =>
    target.value &&
    source.value?.pid != null &&
    !missingOrg.value &&
    !targetHidden.value &&
    String(target.value.id) !== String(source.value.pid)
)
const canSelect = (node: MoveNode) => !enterprise.value || (node.weight ?? 0) >= 7
const selectedFolder = (node: MoveNode) =>
  target.value ? String(node.id) === String(target.value.id) : currentFolder(node)

function setSort(command: unknown) {
  if (command === 'original' || command === 'name_asc' || command === 'name_desc')
    sort.value = command
}

function trackExpansion(node: MoveNode, open: boolean) {
  if (keyword.value) return
  if (open) {
    expanded.value = [...new Set([...expanded.value, node.id])]
  } else {
    const collapsed = new Set(displayedKeys([node]))
    expanded.value = expanded.value.filter(key => !collapsed.has(key))
  }
}

function scrollToCurrent() {
  const panel = treePanel.value
  const row = panel?.querySelector('.move-current-position')
  if (!panel || !row || target.value || keyword.value) return
  const bounds = panel.getBoundingClientRect()
  const position = row.getBoundingClientRect()
  if (position.top < bounds.top || position.bottom > bounds.bottom) {
    panel.scrollTop += position.top - bounds.top - 8
  }
}

async function loadFolders(type: MoveKind): Promise<MoveNode[]> {
  const args = { busiFlag: type, leaf: false, weight: 7 }
  switch (type) {
    case 'dataset':
      return (await getDatasetTree(args)) as unknown as MoveNode[]
    case 'datasource':
      return listDatasources(args)
    case 'data-filling':
      return listDataFillingForms(args)
    case 'spreadsheet':
      return sheetTree(args)
    default:
      return (await queryTreeApi({ ...args, resourceTable: 'core' })) as unknown as MoveNode[]
  }
}

async function open(type: MoveKind, selected: MoveNode, originalTree: MoveNode[]) {
  if (!canOfferMove(selected, !app.getXpackValid) || locked.value) return
  const token = ++generation
  kind.value = type
  source.value = locateMoveSource(originalTree, selected.id) ?? selected
  target.value = undefined
  folders.value = []
  expanded.value = []
  search.value = ''
  sort.value = 'original'
  loadFailed.value = false
  keepUser.value = false
  keepRole.value = false
  cascade.value = false
  visible.value = true
  loading.value = true
  try {
    const nodes = await loadFolders(type)
    if (token === generation) {
      folders.value = folderChoices(nodes ?? [], selected.id)
      expanded.value = [
        ...new Set([
          ...folders.value.map(node => node.id),
          ...folderPath(folders.value, source.value?.pid).slice(0, -1)
        ])
      ]
    }
  } catch (error) {
    if (token === generation) {
      loadFailed.value = true
      presentError(error)
    }
  } finally {
    if (token === generation) {
      loading.value = false
      await nextTick()
      if (token === generation) scrollToCurrent()
    }
  }
}

function select(node: MoveNode) {
  if (!source.value || locked.value || !canSelect(node)) return
  const sameOrg = defaultRetention(source.value, node)
  if (!target.value || sameOrg !== defaultRetention(source.value, target.value)) {
    keepUser.value = sameOrg
    keepRole.value = sameOrg
  }
  target.value = node
  if (keyword.value) {
    expanded.value = [
      ...new Set([...expanded.value, ...folderPath(folders.value, node.id).slice(0, -1)])
    ]
  }
}

async function submit() {
  const from = source.value,
    to = target.value
  if (!visible.value || !canSubmit.value || !from || !to || locked.value) return
  const token = generation
  const isEnterpriseMove = enterprise.value
  const common = {
    id: from.id,
    pid: to.id,
    name: from.name,
    expectedSourcePid: from.pid,
    ...(isEnterpriseMove
      ? {
          expectedSourceOrgId: expectedOrg(from),
          expectedTargetOrgId: expectedOrg(to),
          keepUser: keepUser.value,
          keepRole: keepRole.value,
          cascade: !!showCascade.value && cascade.value
        }
      : {})
  }
  if (isEnterpriseMove && !defaultRetention(from, to)) {
    confirming.value = true
    try {
      await ElMessageBox.confirm(t('resource_move.confirm_cross_org'), {
        type: 'warning',
        showClose: false,
        closeOnClickModal: false,
        confirmButtonText: t('common.sure'),
        cancelButtonText: t('common.cancel')
      })
    } catch {
      return
    } finally {
      confirming.value = false
    }
    if (
      !visible.value ||
      token !== generation ||
      !enterprise.value ||
      target.value !== to ||
      !canSubmit.value
    )
      return
  }
  busy.value = true
  try {
    switch (kind.value) {
      case 'dataset':
        await moveDatasetTree({ ...common, nodeType: from.leaf ? 'dataset' : 'folder' })
        break
      case 'datasource':
        await moveDatasource({ ...common, nodeType: from.leaf ? 'datasource' : 'folder' })
        break
      case 'data-filling':
        await moveForm({ ...common, nodeType: from.leaf ? 'data-filling' : 'folder' })
        break
      case 'spreadsheet':
        await moveSheet(common)
        break
      default:
        await moveResource({ ...common, type: kind.value, nodeType: from.leaf ? 'leaf' : 'folder' })
    }
    visible.value = false
    emit('moved', from)
    ElMessage.success(t('data_set.moved_successfully'))
  } catch (error) {
    const canvasMoveConflict =
      (kind.value === 'dashboard' || kind.value === 'dataV') &&
      error instanceof DataEaseError &&
      error.category === 'CONFLICT' &&
      error.messageKey === 'i18n_error_conflict'
    presentError(error, canvasMoveConflict ? t('resource_move.refresh') : undefined)
    if (
      error instanceof DataEaseError &&
      error.category === 'CONFLICT' &&
      error.messageKey !== 'i18n_resource_name_repeat'
    ) {
      visible.value = false
      emit('refresh')
    }
  } finally {
    busy.value = false
  }
}
defineExpose({ open })
</script>
<template>
  <el-dialog
    v-model="visible"
    class="resource-move-dialog"
    :title="t('visualization.move_to')"
    width="min(600px, calc(100vw - 32px))"
    :close-on-click-modal="false"
    :close-on-press-escape="!locked"
    :show-close="!locked"
    @opened="scrollToCurrent"
  >
    <div class="move-directory">
      <div class="move-toolbar">
        <el-input
          v-model="search"
          clearable
          :disabled="locked"
          :aria-label="t('resource_move.search')"
          :placeholder="t('resource_move.search')"
        >
          <template #prefix
            ><searchIcon class="svg-icon move-search-icon" aria-hidden="true"
          /></template>
        </el-input>
        <el-dropdown trigger="click" :disabled="locked" @command="setSort">
          <button
            type="button"
            class="move-sort"
            :disabled="locked"
            :aria-label="t('resource_move.sort')"
          >
            <dvSortAsc v-if="sort === 'name_asc'" class="svg-icon" aria-hidden="true" />
            <dvSortDesc v-else class="svg-icon" aria-hidden="true" />
          </button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="original" :class="{ selected: sort === 'original' }">
                {{ t('resource_move.original_order') }}
              </el-dropdown-item>
              <el-dropdown-item command="name_asc" :class="{ selected: sort === 'name_asc' }">
                {{ t('visualization.name_asc') }}
              </el-dropdown-item>
              <el-dropdown-item command="name_desc" :class="{ selected: sort === 'name_desc' }">
                {{ t('visualization.name_desc') }}
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
      <div ref="treePanel" v-loading="loading" class="move-tree" :aria-busy="loading">
        <div v-if="!loading && (loadFailed || !displayed.length)" class="move-empty" role="status">
          <img
            :src="loadFailed ? emptyStateIcons['load-failed'] : emptyStateIcons['no-data']"
            alt=""
          />
          <span>{{
            t(loadFailed ? 'resource_move.load_failed' : 'visualization.no_content')
          }}</span>
        </div>
        <el-tree
          v-else-if="!loading"
          :data="displayed"
          node-key="id"
          :props="{ label: 'name' }"
          :default-expanded-keys="expandedKeys"
          :expand-on-click-node="false"
          @node-expand="trackExpansion($event, true)"
          @node-collapse="trackExpansion($event, false)"
          @node-click="select"
        >
          <template #default="{ data }">
            <span
              class="move-row"
              :aria-current="currentFolder(data) ? 'location' : undefined"
              :class="{
                'move-disabled': !canSelect(data),
                'move-selected': selectedFolder(data),
                'move-current-position': currentFolder(data)
              }"
            >
              <dvFolder class="svg-icon" aria-hidden="true" />
              <span class="move-node-name" :title="nodeLabel(data)">{{ nodeLabel(data) }}</span>
              <span v-if="currentFolder(data)" class="move-current">{{
                t('resource_move.current_position')
              }}</span>
            </span>
          </template>
        </el-tree>
      </div>
    </div>
    <p v-if="source && !source.leaf && (!enterprise || !showCascade)" class="move-hint">
      {{ t('resource_move.subtree') }}
    </p>
    <div v-if="enterprise" class="move-options">
      <div class="move-option">
        <el-checkbox v-model="keepUser" :disabled="locked || !target">{{
          t('resource_move.keep_user')
        }}</el-checkbox>
        <el-tooltip
          :content="t('resource_move.keep_user_tip')"
          :trigger="['hover', 'focus']"
          placement="top"
        >
          <button type="button" class="move-info" :aria-label="t('resource_move.keep_user_tip')">
            <infoIcon class="svg-icon" aria-hidden="true" />
          </button>
        </el-tooltip>
      </div>
      <div class="move-option">
        <el-checkbox v-model="keepRole" :disabled="locked || !target">{{
          t('resource_move.keep_role')
        }}</el-checkbox>
        <el-tooltip
          :content="t('resource_move.keep_role_tip')"
          :trigger="['hover', 'focus']"
          placement="top"
        >
          <button type="button" class="move-info" :aria-label="t('resource_move.keep_role_tip')">
            <infoIcon class="svg-icon" aria-hidden="true" />
          </button>
        </el-tooltip>
      </div>
      <div v-if="showCascade" class="move-option">
        <el-checkbox v-model="cascade" :disabled="locked">{{
          t('resource_move.cascade')
        }}</el-checkbox>
        <el-tooltip
          :content="t('resource_move.cascade_tip')"
          :trigger="['hover', 'focus']"
          placement="top"
        >
          <button type="button" class="move-info" :aria-label="t('resource_move.cascade_tip')">
            <infoIcon class="svg-icon" aria-hidden="true" />
          </button>
        </el-tooltip>
      </div>
    </div>
    <p v-if="missingOrg" class="move-hint" role="status">{{ t('resource_move.refresh') }}</p>
    <p v-else-if="targetHidden" class="move-hint" role="status">
      {{ t('resource_move.hidden_target') }}
    </p>
    <template #footer>
      <el-button class="move-action" secondary :disabled="locked" @click="visible = false">{{
        t('common.cancel')
      }}</el-button>
      <el-button
        class="move-action"
        type="primary"
        :loading="busy"
        :disabled="locked || !canSubmit"
        @click="submit"
      >
        {{ t('common.sure') }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
:global(.resource-move-dialog) {
  --ed-dialog-border-radius: 12px;
  --ed-dialog-font-line-height: 24px;
  --ed-dialog-padding-primary: 24px;
  --ed-dialog-title-font-size: 16px;
  --ed-text-color-primary: #1f2329;
}

/* stylelint-disable-next-line selector-class-pattern -- Element Plus dialog header */
:global(.resource-move-dialog .ed-dialog__header) {
  padding-bottom: 24px;
}

.move-directory {
  display: flex;
  flex-direction: column;
  height: min(368px, 45vh);
  min-height: 160px;
  padding: 16px 16px 8px;
  border-radius: 12px;
  box-shadow: inset 0 0 0 1px #dee0e3;
  box-sizing: border-box;
}

.move-toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
}

.move-toolbar :deep(input::placeholder) {
  color: #8f959e;
}

.move-sort,
.move-info {
  display: inline-grid;
  color: var(--ed-text-color-regular);
  cursor: pointer;
  background: transparent;
  place-items: center;
}

.move-sort {
  width: 32px;
  height: 32px;
  border: 1px solid var(--ed-border-color);
  border-radius: 6px;
}

.move-info {
  padding: 0;
  border: 0;
}

.move-info .svg-icon,
.move-search-icon {
  width: 16px;
  height: 16px;
}

.move-tree {
  flex: 1;
  min-height: 0;
  overflow: auto;
}

/* stylelint-disable selector-class-pattern -- Element Plus tree row classes */
.move-tree :deep(.ed-tree-node__content) {
  min-height: 40px;
  color: #1f2329;
  border-radius: 6px;
}

.move-tree :deep(.ed-tree-node__content:has(> .move-selected)) {
  background: var(
    --ed-color-primary-1a,
    color-mix(in srgb, var(--ed-color-primary) 10%, transparent)
  );
}
/* stylelint-enable selector-class-pattern */

.move-empty {
  display: grid;
  height: 100%;
  align-content: center;
  justify-items: center;
  gap: 12px;
  font-size: 14px;
  line-height: 22px;
  color: #646a73;
}

.move-empty img {
  width: 96px;
}

.move-row,
.move-option {
  display: flex;
  align-items: center;
  gap: 8px;
}

.move-row {
  min-width: 0;
}

.move-row .svg-icon {
  flex: none;
  font-size: 18px;
}

.move-node-name {
  overflow: hidden;
  font-size: 14px;
  line-height: 22px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.move-selected .move-node-name {
  font-weight: 500;
  color: var(--ed-color-primary);
}

.move-current {
  flex: none;
  padding: 0 4px;
  font-size: 12px;
  line-height: 20px;
  color: #a75300;
  background: #fff1df;
  border-radius: 4px;
}

.move-disabled,
.move-hint {
  color: var(--ed-text-color-secondary);
}

.move-disabled {
  cursor: not-allowed;
}

.move-options {
  display: grid;
  gap: 8px;
  margin-top: 16px;
}

.move-hint {
  margin: 8px 0 0;
}

.move-option :deep(.ed-checkbox) {
  --ed-checkbox-text-color: #1f2329;

  height: 22px;
  margin-right: 0;
}

/* stylelint-disable-next-line selector-class-pattern -- Element Plus checkbox label */
.move-option :deep(.ed-checkbox__label) {
  font-weight: 400;
  line-height: 22px;
}

.move-action {
  height: 32px;
  min-width: 80px;
  border-radius: 6px;
}

.move-action + .move-action {
  margin-left: 10px;
}
</style>
