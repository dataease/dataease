<script setup lang="ts">
import { computed, ref, shallowRef, watch } from 'vue'
import { DataEaseError } from '@/config/axios/error'
import { presentError } from '@/config/axios/errorPresenter'
import { ElMessage } from 'element-plus-secondary'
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
  type MoveNode,
  type MoveKind
} from './resourceMove'
import dvFolder from '@/assets/svg/dv-folder.svg'

const emit = defineEmits(['moved', 'refresh'])
const { t } = useI18n()
const app = useAppStoreWithOut()
const visible = ref(false)
const busy = ref(false)
const loading = ref(false)
const source = shallowRef<MoveNode>()
const target = shallowRef<MoveNode>()
const folders = shallowRef<MoveNode[]>([])
const kind = ref<MoveKind>('dashboard')
const tree = ref()
const search = ref('')
const keepUser = ref(false)
const keepRole = ref(false)
const cascade = ref(false)
let generation = 0
const enterprise = computed(() => app.getXpackValid)
const showCascade = computed(() => source.value?.children?.some(child => !child.leaf))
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
    String(target.value.id) !== String(source.value.pid)
)
const canSelect = (node: MoveNode) => !enterprise.value || (node.weight ?? 0) >= 7
watch(search, value => tree.value?.filter(value))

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
  if (!canOfferMove(selected, !app.getXpackValid) || busy.value) return
  const token = ++generation
  kind.value = type
  source.value = locateMoveSource(originalTree, selected.id) ?? selected
  target.value = undefined
  folders.value = []
  search.value = ''
  keepUser.value = false
  keepRole.value = false
  cascade.value = false
  visible.value = true
  loading.value = true
  try {
    const nodes = await loadFolders(type)
    if (token === generation) folders.value = folderChoices(nodes ?? [], selected.id)
  } catch (error) {
    if (token === generation) presentError(error)
  } finally {
    if (token === generation) loading.value = false
  }
}

function select(node: MoveNode) {
  if (!source.value || !canSelect(node)) return
  const sameOrg = defaultRetention(source.value, node)
  if (!target.value || sameOrg !== defaultRetention(source.value, target.value)) {
    keepUser.value = sameOrg
    keepRole.value = sameOrg
  }
  target.value = node
}

async function submit() {
  const from = source.value,
    to = target.value
  if (!canSubmit.value || !from || !to || busy.value) return
  const common = {
    id: from.id,
    pid: to.id,
    name: from.name,
    expectedSourcePid: from.pid,
    ...(enterprise.value
      ? {
          expectedSourceOrgId: expectedOrg(from),
          expectedTargetOrgId: expectedOrg(to),
          keepUser: keepUser.value,
          keepRole: keepRole.value,
          cascade: !!showCascade.value && cascade.value
        }
      : {})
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
    presentError(error)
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
    :title="t('visualization.move_to')"
    width="540px"
    :close-on-click-modal="false"
    :close-on-press-escape="!busy"
    :show-close="!busy"
  >
    <el-input v-model="search" clearable :placeholder="t('visualization.select_target_folder')" />
    <el-scrollbar height="260px" v-loading="loading">
      <el-tree
        ref="tree"
        :data="folders"
        node-key="id"
        :props="{ label: 'name' }"
        :filter-node-method="(value, data) => !value || data.name.includes(value)"
        @node-click="select"
      >
        <template #default="{ data }">
          <span
            :class="{ 'move-disabled': !canSelect(data), 'move-selected': target?.id === data.id }"
          >
            <dvFolder class="svg-icon" />
            {{
              data.name === 'root' && String(data.id) === '0'
                ? t('spreadsheet.root_folder')
                : data.name
            }}
          </span>
        </template>
      </el-tree>
    </el-scrollbar>
    <p v-if="source && !source.leaf">{{ t('resource_move.subtree') }}</p>
    <div v-if="enterprise">
      <el-checkbox v-model="keepUser" :disabled="!target">{{
        t('resource_move.keep_user')
      }}</el-checkbox>
      <el-checkbox v-model="keepRole" :disabled="!target">{{
        t('resource_move.keep_role')
      }}</el-checkbox>
      <el-checkbox v-if="showCascade" v-model="cascade">{{
        t('resource_move.cascade')
      }}</el-checkbox>
      <p v-if="missingOrg">{{ t('resource_move.refresh') }}</p>
    </div>
    <template #footer>
      <el-button secondary :disabled="busy" @click="visible = false">{{
        t('common.cancel')
      }}</el-button>
      <el-button type="primary" :loading="busy" :disabled="!canSubmit" @click="submit">{{
        t('common.sure')
      }}</el-button>
    </template>
  </el-dialog>
</template>
<style scoped>
.move-disabled {
  color: var(--ed-text-color-disabled);
}

.move-selected {
  font-weight: 600;
  color: var(--ed-color-primary);
}
</style>
