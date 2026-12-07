<script lang="ts" setup>
import dvFolder from '@/assets/svg/dv-folder.svg'
import { ref, reactive } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import { tree as getTree, nameCheck } from '../api/index'
import { ElMessage } from 'element-plus-secondary'
import type { BusiTreeNode } from '@/models/tree/TreeNode'
import { Icon } from '@/components/icon-custom'

const { t } = useI18n()
const props = defineProps<{ draftId?: string; saving: boolean }>()

const state = reactive({
  tData: [] as BusiTreeNode[]
})

const resourceDialogShow = ref(false)
const loading = ref(false)
const resourceForm = reactive({
  pid: '0' as number | string,
  name: ''
})

const emits = defineEmits<{
  (e: 'finish', destination: { name: string; pid: string | number }): void
  (e: 'cancel'): void
}>()

const resetForm = () => {
  if (props.saving) return
  resourceDialogShow.value = false
  resourceForm.name = ''
  resourceForm.pid = '0'
  emits('cancel')
}

const getFolderTree = (tree: BusiTreeNode[]): BusiTreeNode[] => {
  return tree
    .filter(node => !node.leaf)
    .map(node => ({
      ...node,
      children: node.children ? getFolderTree(node.children) : undefined
    }))
}

const findWritableFolder = (nodes: BusiTreeNode[], pid?: string | number): BusiTreeNode | null => {
  for (const node of nodes) {
    if (node.weight >= 7 && (pid === undefined || String(node.id) === String(pid))) {
      return node
    }
    if (node.children?.length) {
      const found = findWritableFolder(node.children, pid)
      if (found) return found
    }
  }
  return null
}

const optInit = (name: string, pid: number | string = 0) => {
  resourceForm.name = name
  resourceForm.pid = ''

  loading.value = true
  getTree({
    busiFlag: 'spreadsheet',
    leaf: false,
    resourceTable: 'core',
    weight: 7
  })
    .then(res => {
      const nodeData = (res as unknown as BusiTreeNode[]) || []
      if (nodeData.length && nodeData[0]['id'] === '0' && nodeData[0]['name'] === 'root') {
        nodeData[0]['name'] = t('spreadsheet.title')
      }
      state.tData = getFolderTree(nodeData)
      const folder = findWritableFolder(state.tData, pid) ?? findWritableFolder(state.tData)
      resourceForm.pid = folder?.id ?? ''
    })
    .finally(() => {
      loading.value = false
    })

  resourceDialogShow.value = true
}

const handleConfirm = async () => {
  if (loading.value || props.saving || resourceForm.pid === '') return
  if (!resourceForm.name?.trim()) {
    ElMessage.warning(t('spreadsheet.name_required'))
    return
  }

  loading.value = true
  try {
    const isNameRepeat = await nameCheck({
      // 首存成功但响应丢失时，同一副本可以用原名称重试。
      id: props.draftId,
      name: resourceForm.name,
      pid: resourceForm.pid,
      nodeType: 'sheet'
    })

    if (!resourceDialogShow.value) return
    if (isNameRepeat) {
      ElMessage.warning(t('visualization.name_repeat'))
      return
    }

    emits('finish', {
      name: resourceForm.name,
      pid: resourceForm.pid
    })
  } catch (e) {
  } finally {
    loading.value = false
  }
}

const propsTree = {
  label: 'name',
  children: 'children',
  disabled: (node: BusiTreeNode) => !(node.weight >= 7)
}

defineExpose({
  optInit
})
</script>

<template>
  <el-dialog
    v-model="resourceDialogShow"
    :title="t('common.save') + t('spreadsheet.title')"
    width="420px"
    :before-close="resetForm"
    @submit.prevent
    append-to-body
  >
    <el-form v-loading="loading || saving" label-position="top" :model="resourceForm">
      <el-form-item :label="t('visualization.name')" prop="name">
        <el-input
          v-model="resourceForm.name"
          :placeholder="t('spreadsheet.name_placeholder')"
          maxlength="50"
        />
      </el-form-item>

      <el-form-item :label="t('visualization.belong_folder')" prop="pid">
        <el-tree-select
          style="width: 100%"
          v-model="resourceForm.pid"
          :data="state.tData"
          :props="propsTree"
          node-key="id"
          filterable
          check-strictly
          :placeholder="t('spreadsheet.root_folder')"
        >
          <template #default="{ data }">
            <span class="custom-tree-node">
              <el-icon v-if="!data.leaf">
                <Icon name="dv-folder"><dvFolder class="svg-icon" /></Icon>
              </el-icon>
              <span>{{ data.name }}</span>
            </span>
          </template>
        </el-tree-select>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button :disabled="saving" @click="resetForm()">{{ t('common.cancel') }}</el-button>
      <el-button
        type="primary"
        :disabled="resourceForm.pid === ''"
        :loading="loading || saving"
        @click="handleConfirm()"
      >
        {{ t('common.sure') }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style lang="less" scoped>
.custom-tree-node {
  display: flex;
  align-items: center;
  span {
    margin-left: 8px;
  }
}
</style>
