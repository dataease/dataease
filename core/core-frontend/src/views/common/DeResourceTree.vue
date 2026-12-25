<script setup lang="ts">
import ResourceMoveDialog from '@/views/common/ResourceMoveDialog.vue'
import aiCreate from '@/assets/svg/ai-authoring-create.svg'
import dvAi from '@/assets/svg/dv-ai.svg'
import { getAiAvailability } from '@/api/aiConversation'
import { useUserStoreWithOut } from '@/store/modules/user'
import { canOfferMove, type MoveKind } from '@/views/common/resourceMove'
import { useLatestQuery } from '@/hooks/web/useQueryScope'
const treeQuery = useLatestQuery('resource-tree')
import dvDashboardSpineMobile from '@/assets/svg/dv-dashboard-spine-mobile.svg'
import dvDashboardSpineMobileDisabled from '@/assets/svg/dv-dashboard-spine-mobile-disabled.svg'
import icon_add_outlined from '@/assets/svg/icon_add_outlined.svg'
import dvCopyDark from '@/assets/svg/dv-copy-dark.svg'
import dvDelete from '@/assets/svg/dv-delete.svg'
import dvMove from '@/assets/svg/dv-move.svg'
import dvCancelPublish from '@/assets/svg/icon_undo_outlined.svg'
import { treeDraggbleChart } from '@/utils/treeDraggbleChart'
import { cloneDeep, filter, forEach, throttle, union } from 'lodash-es'
import dvRename from '@/assets/svg/dv-rename.svg'
import dvDashboardSpine from '@/assets/svg/dv-dashboard-spine.svg'
import dvDashboardSpineDisabled from '@/assets/svg/dv-dashboard-spine-disabled.svg'
import dvScreenSpine from '@/assets/svg/dv-screen-spine.svg'
import dvNewFolder from '@/assets/svg/dv-new-folder.svg'
import icon_fileAdd_outlined from '@/assets/svg/icon_file-add_outlined.svg'
import dvUseTemplate from '@/assets/svg/dv-use-template.svg'
import icon_searchOutline_outlined from '@/assets/svg/icon_search-outline_outlined.svg'
import dvSortAsc from '@/assets/svg/dv-sort-asc.svg'
import dvSortDesc from '@/assets/svg/dv-sort-desc.svg'
import dvFolder from '@/assets/svg/dv-folder.svg'
import icon_operationAnalysis_outlined from '@/assets/svg/icon_operation-analysis_outlined.svg'
import icon_edit_outlined from '@/assets/svg/icon_edit_outlined.svg'
import {
  onMounted,
  onBeforeUnmount,
  reactive,
  ref,
  toRefs,
  watch,
  nextTick,
  computed,
  defineAsyncComponent
} from 'vue'
import {
  copyResource,
  deleteLogic,
  queryShareBaseApi,
  updateBase
} from '@/api/visualization/dataVisualization'
import { ElIcon, ElMessage, ElMessageBox, ElScrollbar } from 'element-plus-secondary'
import { Icon } from '@/components/icon-custom'
import { useEmitt } from '@/hooks/web/useEmitt'
import { HandleMore } from '@/components/handle-more'
import DeResourceGroupOpt from '@/views/common/DeResourceGroupOpt.vue'
import { useEmbedded } from '@/store/modules/embedded'
import { BusiTreeNode, BusiTreeRequest } from '@/models/tree/TreeNode'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { useAppStoreWithOut } from '@/store/modules/app'
import { storeToRefs } from 'pinia'
import DvHandleMore, { type Menu } from '@/components/handle-more/src/DvHandleMore.vue'
import { type InnerInteractive, interactiveStoreWithOut } from '@/store/modules/interactive'
import { useShareStoreWithOut } from '@/store/modules/share'
const shareStore = useShareStoreWithOut()
const interactiveStore = interactiveStoreWithOut()
import { useI18n } from '@/hooks/web/useI18n'
import DeResourceCreateOptV2 from '@/views/common/DeResourceCreateOptV2.vue'
import { useCache } from '@/hooks/web/useCache'
import { findParentIdByChildIdRecursive, onInitReady } from '@/utils/canvasUtils'
import treeSort from '@/utils/treeSortUtils'
import { useResourceTreeSearch } from '@/utils/resourceTreeSearch'
import router from '@/router'
import { getHighlightSegments, isFreeFolder } from '@/utils/utils'
const OpenHandler = defineAsyncComponent(
  () => import('@/views/component/embedded-iframe/OpenHandler.vue')
)
const AiCreateWizard = defineAsyncComponent(() => import('./ai-visualization/AiCreateWizard.vue'))
const { wsCache } = useCache()

const dvMainStore = dvMainStoreWithOut()
const appStore = useAppStoreWithOut()
const embeddedStore = useEmbedded()
const { dvInfo } = storeToRefs(dvMainStore)
const { t } = useI18n()

const props = defineProps({
  curCanvasType: {
    type: String,
    required: true
  },
  showPosition: {
    required: false,
    type: String,
    default: 'preview'
  },
  resourceTable: {
    required: false,
    type: String,
    default: 'core'
  }
})
const defaultProps = {
  children: 'children',
  label: 'name',
  disabled: (data: any) => data.extraFlag1 === 0 || !data.weight
}
const mounted = ref(false)
const rootManage = ref(false)
const anyManage = ref(false)
const moveDialog = ref<InstanceType<typeof ResourceMoveDialog>>()
const { curCanvasType, showPosition } = toRefs(props)
const resourceLabel =
  curCanvasType.value === 'dataV' ? t('work_branch.big_data_screen') : t('work_branch.dashboard')
const newResourceLabel =
  curCanvasType.value === 'dataV' ? t('visualization.new_screen') : t('visualization.new_dashboard')
const selectedNodeKey = ref(null)
const filterText = ref('')
const expandedArray = ref([])
const resourceListTree = ref()
const { filterNode: filterResourceNode, applyFilter } = useResourceTreeSearch(
  resourceListTree,
  filterText,
  { canView: data => data.weight > 0 }
)
const resourceGroupOpt = ref()
const resourceCreateOpt = ref()
const returnMounted = ref(false)
const folderMenuList: Menu[] = [
  {
    label: t('visualization.move_to'), //'移动到'
    command: 'move',
    svgName: dvMove
  },
  {
    label: t('visualization.rename'), //'重命名'
    command: 'rename',
    svgName: dvRename
  },
  {
    label: t('visualization.delete'), // 删除
    command: 'delete',
    svgName: dvDelete,
    divided: true
  }
]
const state = reactive({
  curSortType: 'time_desc',
  resourceTree: [] as BusiTreeNode[],
  originResourceTree: [] as BusiTreeNode[],
  sortType: [
    {
      label: t('visualization.time_asc'), //'按时间升序'
      value: 'time_asc'
    },
    {
      label: t('visualization.time_desc'), //'按时间降序'
      value: 'time_desc'
    },
    {
      label: t('visualization.name_asc'), //'按名称升序'
      value: 'name_asc'
    },
    {
      label: t('visualization.name_desc'), //'按名称降序'
      value: 'name_desc'
    }
  ],
  templateCreatePid: 0
})

const dvSvgType = computed(() =>
  curCanvasType.value === 'dashboard' ? dvDashboardSpine : dvScreenSpine
)

const isEmbedded = computed(() => appStore.getIsDataEaseBi || appStore.getIsIframe)
const aiAvailable = ref(false)
const aiDestination = ref<{ pid?: string }>()
const aiUser = useUserStoreWithOut()
const aiCreateLabel = computed(() =>
  t(curCanvasType.value === 'dataV' ? 'ai_authoring.create_screen' : 'ai_authoring.chat.create')
)
let aiAvailabilityRead: AbortController | undefined
async function refreshAiAvailability() {
  aiAvailabilityRead?.abort()
  if (isEmbedded.value || props.showPosition !== 'preview') return
  const read = new AbortController()
  aiAvailabilityRead = read
  try {
    const { available } = await getAiAvailability(read.signal)
    if (!read.signal.aborted) aiAvailable.value = available
  } catch {
    if (!read.signal.aborted) aiAvailable.value = false
  }
}
watch(
  () => [
    aiUser.uid,
    aiUser.oid,
    aiUser.proxyInfo?.proxy,
    aiUser.proxyInfo?.proxyOid,
    props.curCanvasType
  ],
  () => {
    aiAvailable.value = false
    aiDestination.value = undefined
    void refreshAiAvailability()
  }
)

const createOptions = computed(() => {
  const blank = { label: t('work_branch.new_empty'), svgName: dvSvgType.value, command: 'newLeaf' }
  const template = {
    label: t('work_branch.new_using_template'),
    svgName: dvUseTemplate,
    command: 'newFromTemplate'
  }
  if (!aiAvailable.value) return [blank, template]
  const dashboard = curCanvasType.value === 'dashboard'
  const ai = { label: aiCreateLabel.value, svgName: dashboard ? aiCreate : dvAi, command: 'newAi' }
  const wizard = {
    label: t('ai_authoring.chat.screenWizard'),
    svgName: dvAi,
    command: 'newAiWizard'
  }
  return dashboard ? [blank, ai, template] : [blank, ai, template, wizard]
})
const resourceTypeList = computed(() => [
  ...createOptions.value,
  {
    label: t('work_branch.new_folder'),
    divided: true,
    svgName: dvFolder,
    command: 'newFolder'
  }
])
const { handleDrop, allowDrop, handleDragStart } = treeDraggbleChart(
  state,
  'resourceTree',
  curCanvasType.value
)

const allowDrag = () => false

const menuListWithCopy: Menu[] = [
  {
    label: t('visualization.cancel_publish'), //取消发布
    command: 'cancelPublish',
    svgName: dvCancelPublish
  },
  {
    label: t('visualization.copy'), //'复制',
    command: 'copy',
    svgName: dvCopyDark,
    divided: true
  },
  {
    label: t('visualization.move_to'), //'移动到',
    command: 'move',
    svgName: dvMove
  },
  {
    label: t('visualization.rename'), //'重命名',
    command: 'rename',
    svgName: dvRename
  },
  {
    label: t('visualization.delete'), //'删除',
    command: 'delete',
    svgName: dvDelete,
    divided: true
  }
]

const infoId = wsCache.get(curCanvasType.value === 'dashboard' ? 'db-info-id' : 'dv-info-id')
const routerDvId = router.currentRoute.value.query.dvId
const dvId = embeddedStore.dvId || infoId || routerDvId
wsCache.delete(curCanvasType.value === 'dashboard' ? 'db-info-id' : 'dv-info-id')
if (dvId && showPosition.value === 'preview') {
  selectedNodeKey.value = dvId
  returnMounted.value = true
}
const nodeExpand = data => {
  if (data.id) {
    expandedArray.value.push(data.id)
  }
}

const nodeCollapse = data => {
  if (data.id) {
    expandedArray.value.splice(expandedArray.value.indexOf(data.id), 1)
  }
}

const filterNode = (value: string, data: BusiTreeNode, node?: any) => {
  if (showPosition.value === 'multiplexing' && data.id === dvInfo.value?.id) {
    return false
  }
  return filterResourceNode(value, data, node)
}
const nodeClick = (data: BusiTreeNode, node) => {
  dvMainStore.setCurComponent({ component: null, index: null })
  if (showPosition.value !== 'multiplexing') {
    dvMainStore.setEditMode('preview')
  }
  if (node.disabled) {
    nextTick(() => {
      // 找到当前高亮的节点，移除高亮样式
      const currentNode = resourceListTree.value.$el.querySelector('.is-current')
      if (currentNode) {
        currentNode.classList.remove('is-current')
      }
      return // 阻止后续逻辑
    })
  } else {
    selectedNodeKey.value = data.id
    if (data.leaf) {
      if (!embeddedStore.baseUrl) {
        let url = window.location.href
        const paramName = 'dvId'
        const paramValue = data.id
        // 检查是否已经有查询参数（在哈希部分）
        if (url.includes('?')) {
          const regex = new RegExp(`([?&])${paramName}=[^&]*`)
          if (regex.test(url)) {
            url = url.replace(regex, `$1${paramName}=${paramValue}`)
          } else {
            url += `&${paramName}=${paramValue}`
          }
        } else {
          url += `?${paramName}=${paramValue}`
        }
        window.history.replaceState(
          {
            path: url
          },
          '',
          url
        )
      }
      emit('nodeClick', data)
    } else {
      resourceListTree.value.setCurrentKey(null)
    }
  }
}

const getTree = async (notOpen = false) => {
  const request = {
    busiFlag: curCanvasType.value,
    resourceTable: props.resourceTable
  } as BusiTreeRequest
  const query = treeQuery.start()
  try {
    const interactiveData = (await interactiveStore.setInteractive(
      request,
      undefined,
      query.isCurrent,
      query
    )) as InnerInteractive
    if (!query.isCurrent()) return
    const nodeData = interactiveData.treeNodes
    rootManage.value = interactiveData.rootManage
    anyManage.value = interactiveData.anyManage
    if (
      dvInfo.value &&
      dvInfo.value.id &&
      !JSON.stringify(nodeData).includes(dvInfo.value.id) &&
      showPosition.value !== 'multiplexing'
    ) {
      dvMainStore.resetDvInfo()
    }
    let curSortType = sortList[Number(wsCache.get('TreeSort-backend')) ?? 1].value
    curSortType = wsCache.get(`TreeSort-${curCanvasType.value}`) ?? curSortType
    if (nodeData.length && nodeData[0]['id'] === '0' && nodeData[0]['name'] === 'root') {
      state.originResourceTree = nodeData[0]['children'] || []
      sortTypeChange(curSortType)
      afterTreeInit(notOpen, query.isCurrent)
      return
    }
    state.originResourceTree = nodeData
    sortTypeChange(curSortType)
    afterTreeInit(notOpen, query.isCurrent)
  } catch (error) {
    if (query.isCurrent()) throw error
  } finally {
    query.finish()
  }
}

const flattedTree = computed<BusiTreeNode[]>(() => {
  return filter(flatTree(state.resourceTree), node => node.leaf)
})

const hasData = computed<boolean>(() => flattedTree.value.length > 0)

function flatTree(tree: BusiTreeNode[]) {
  let result = cloneDeep(tree)
  forEach(tree, node => {
    if (node.children && node.children.length > 0) {
      result = union(result, flatTree(node.children))
    }
  })
  return result
}

const afterTreeInit = (notOpen = false, isCurrent = () => true) => {
  mounted.value = true
  if (selectedNodeKey.value && returnMounted.value) {
    expandedArray.value = getDefaultExpandedKeys()
    returnMounted.value = false
  }
  onInitReady({ type: curCanvasType.value }, 'resource_tree_init_ready')
  nextTick(() => {
    if (!isCurrent()) return
    resourceListTree.value.setCurrentKey(selectedNodeKey.value)
    applyFilter(filterText.value)
    if (notOpen) return
    nextTick(() => {
      if (!isCurrent()) return
      resourceListTree.value?.$el.querySelector('.is-current')?.firstChild?.click()
    })
  })
}

const copyLoading = ref(false)
const openType = wsCache.get('open-backend') === '1' ? '_self' : '_blank'
const emit = defineEmits(['nodeClick'])

const operation = (cmd: string, data: BusiTreeNode, nodeType: 'folder' | 'leaf') => {
  if (cmd === 'move') {
    moveDialog.value?.open(curCanvasType.value as MoveKind, data, state.originResourceTree)
    return
  }
  if (cmd === 'delete') {
    let msg = ''
    if (!data.leaf) {
      msg = data.orgRoot
        ? t('common.org_root_delete_tips', [data.name])
        : t('visualization.delete_tips')
    }
    const tips_label = data.leaf ? resourceLabel : t('visualization.folder')
    ElMessageBox.confirm(t('visualization.delete_warn', [tips_label]), {
      confirmButtonType: 'danger',
      type: 'warning',
      tip: msg,
      autofocus: false,
      showClose: false
    }).then(() => {
      deleteLogic({ id: data.id, busiFlag: curCanvasType.value, rootOrgNode: !!data.orgRoot }).then(
        () => {
          ElMessage.success(t('visualization.delete_success'))
          getTree(true)
        }
      )
    })
  } else if (cmd === 'cancelPublish') {
    const params = {
      id: data.id,
      nodeType: 'leaf',
      name: data.name,
      type: curCanvasType.value,
      mobileLayout: data?.extraFlag,
      status: 0
    }
    updateBase(params).then(() => {
      data['extraFlag1'] = 0
      if (dvInfo.value.id === data.id) {
        dvMainStore.updateDvInfoCall(0)
      }
      ElMessage.warning(t('visualization.cancel_publish_tips'))
    })
  } else if (cmd === 'edit') {
    resourceEdit(data.id)
  } else if (cmd === 'copy') {
    const targetPid = findParentIdByChildIdRecursive(state.resourceTree, data.id)
    const params = {
      nodeType,
      name: data.name + '-copy',
      type: curCanvasType.value,
      id: data.id,
      pid: targetPid || '0'
    }

    copyLoading.value = true

    copyResource(params)
      .then(data => {
        const baseUrl =
          curCanvasType.value === 'dataV'
            ? `#/dvCanvas?opt=copy&pid=${params.pid}&dvId=${data.data}`
            : `#/dashboard?opt=copy&pid=${params.pid}&resourceId=${data.data}`
        if (isEmbedded.value) {
          embeddedStore.clearState()
          embeddedStore.setPid(String(params.pid))
          embeddedStore.setOpt('copy')
          if (curCanvasType.value === 'dataV') {
            embeddedStore.setDvId(data.data)
          } else {
            embeddedStore.setResourceId(data.data)
          }
          useEmitt().emitter.emit(
            'changeCurrentComponent',
            curCanvasType.value === 'dataV' ? 'VisualizationEditor' : 'DashboardEditor'
          )
          return
        }
        const newWindow = window.open(baseUrl, openType)
        initOpenHandler(newWindow)
      })
      .finally(() => {
        copyLoading.value = false
      })
  } else {
    resourceGroupOpt.value.optInit(nodeType, data, cmd, ['copy'].includes(cmd))
  }
}

const addOperation = (
  cmd: string,
  data?: BusiTreeNode,
  nodeType?: string,
  parentSelect?: boolean
) => {
  // 新建子节点的操作流程为先进行创建 后面选择所在目录
  if (cmd === 'newAi' || cmd === 'newAiWizard') {
    if (
      !aiAvailable.value ||
      isEmbedded.value ||
      !(data ? !data.leaf && data.weight >= 7 : rootManage.value)
    )
      return
    if (cmd === 'newAiWizard' && curCanvasType.value === 'dataV') {
      aiDestination.value = { pid: data ? String(data.id) : undefined }
      return
    }
  }
  if (cmd === 'newLeaf' || cmd === 'newAi') {
    const baseUrl =
      (curCanvasType.value === 'dataV' ? '#/dvCanvas?opt=create' : '#/dashboard?opt=create') +
      (cmd === 'newAi' ? '&createType=ai' : '')
    let newWindow = null
    if (isEmbedded.value) {
      embeddedStore.clearState()
      embeddedStore.setOpt('create')
      if (data?.id) {
        embeddedStore.setPid(data?.id as string)
      }
      useEmitt().emitter.emit(
        'changeCurrentComponent',
        curCanvasType.value === 'dataV' ? 'VisualizationEditor' : 'DashboardEditor'
      )
      return
    }
    if (data?.id) {
      newWindow = window.open(baseUrl + `&pid=${data.id}`, openType)
    } else {
      newWindow = window.open(baseUrl, openType)
    }
    initOpenHandler(newWindow)
  } else if (cmd === 'newFromTemplate') {
    const params = {
      curPosition: 'create',
      pid: data?.id,
      templateType: curCanvasType.value === 'dataV' ? 'SCREEN' : 'PANEL'
    }
    resourceCreateOpt.value.optInit(params)
  } else {
    resourceGroupOpt.value.optInit(nodeType, data || {}, cmd, parentSelect)
  }
}

function createNewObject() {
  return addOperation('newLeaf', null, 'leaf', true)
}

const resourceEdit = resourceId => {
  const baseUrl = curCanvasType.value === 'dataV' ? '#/dvCanvas?dvId=' : '#/dashboard?resourceId='
  if (isEmbedded.value) {
    embeddedStore.clearState()
    if (curCanvasType.value === 'dataV') {
      embeddedStore.setDvId(resourceId)
    } else {
      embeddedStore.setResourceId(resourceId)
    }
    useEmitt().emitter.emit(
      'changeCurrentComponent',
      curCanvasType.value === 'dataV' ? 'VisualizationEditor' : 'DashboardEditor'
    )
    return
  }

  const newWindow = window.open(baseUrl + resourceId, openType)
  initOpenHandler(newWindow)
}

const resourceOptFinish = () => {
  getTree(true)
}

function openAiDraft(id: string) {
  aiDestination.value = undefined
  const screen = curCanvasType.value === 'dataV'
  void router.push({
    path: screen ? '/dvCanvas' : '/dashboard',
    query: { [screen ? 'dvId' : 'resourceId']: id, aiDraft: id }
  })
}

const resourceCreateFinish = templateData => {
  // do create
  wsCache.set(`de-template-data`, JSON.stringify(templateData))
  const baseUrl =
    curCanvasType.value === 'dataV'
      ? '#/dvCanvas?opt=create&createType=template'
      : '#/dashboard?opt=create&createType=template'
  let newWindow = null
  if (isEmbedded.value) {
    embeddedStore.clearState()
    embeddedStore.setOpt('create')
    embeddedStore.setCreateType('template')
    if (state.templateCreatePid) {
      embeddedStore.setPid(state.templateCreatePid as unknown as string)
    }
    useEmitt().emitter.emit(
      'changeCurrentComponent',
      curCanvasType.value === 'dataV' ? 'VisualizationEditor' : 'DashboardEditor'
    )
    return
  }

  if (state.templateCreatePid) {
    newWindow = window.open(baseUrl + `&pid=${state.templateCreatePid}`, openType)
  } else {
    newWindow = window.open(baseUrl, openType)
  }
  initOpenHandler(newWindow)
}

const getParentKeys = (tree, targetKey, parentKeys = []) => {
  for (const node of tree) {
    if (node.id === targetKey) {
      return parentKeys
    }
    if (node.children) {
      const newParentKeys = [...parentKeys, node.id]
      const result = getParentKeys(node.children, targetKey, newParentKeys)
      if (result) {
        return result
      }
    }
  }
  return null
}

const getDefaultExpandedKeys = () => {
  const parentKeys = getParentKeys(state.resourceTree, selectedNodeKey.value)
  if (parentKeys) {
    return [selectedNodeKey.value, ...parentKeys]
  } else {
    return []
  }
}

const sortList = [
  {
    name: t('visualization.time_asc'),
    value: 'time_asc'
  },
  {
    name: t('visualization.time_desc'),
    value: 'time_desc',
    divided: true
  },
  {
    name: t('visualization.name_asc'),
    value: 'name_asc'
  },
  {
    name: t('visualization.name_desc'),
    value: 'name_desc'
  }
]

const sortTypeTip = computed(() => {
  return sortList.find(ele => ele.value === state.curSortType).name
})

const handleSortTypeChange = sortType => {
  state.resourceTree = treeSort(state.originResourceTree, sortType)
  state.curSortType = sortType
  wsCache.set('TreeSort-' + curCanvasType.value, state.curSortType)
}

const sortTypeChange = sortType => {
  state.resourceTree = treeSort(state.originResourceTree, sortType)
  state.curSortType = sortType
}

const proxyAllowDrop = throttle((arg1, arg2) => {
  const flagArray = ['dashboard', 'dataV', 'dataset', 'datasource']
  const flag = flagArray.findIndex(item => item === curCanvasType.value)
  if (flag < 0 || !isFreeFolder(arg2, flag + 1)) {
    return allowDrop(arg1, arg2)
  }
  ElMessage.warning(t('free.save_error'))
  return false
}, 300)

const openHandler = ref(null)
const initOpenHandler = newWindow => {
  if (openHandler?.value) {
    openHandler.value?.initOpenHandler(newWindow)
  }
}

const loadInit = () => {
  const historyTreeSort = wsCache.get('TreeSort-' + curCanvasType.value)
  if (historyTreeSort) {
    state.curSortType = historyTreeSort
  }
}

const loadShareBase = () => {
  queryShareBaseApi().then(res => {
    const param = {
      shareDisable: res.data?.disable,
      sharePeRequire: res.data?.peRequire
    }
    shareStore.setData(param)
  })
}
onMounted(() => {
  loadInit()
  getTree()
  loadShareBase()
  void refreshAiAvailability()
  window.addEventListener('focus', refreshAiAvailability)
})
onBeforeUnmount(() => {
  aiAvailabilityRead?.abort()
  window.removeEventListener('focus', refreshAiAvailability)
})

defineExpose({
  rootManage,
  hasData,
  createNewObject,
  mounted
})
</script>

<template>
  <div class="resource-tree">
    <div class="tree-header">
      <div class="icon-methods" v-show="showPosition === 'preview'">
        <span class="title"> {{ resourceLabel }} </span>
        <div v-if="rootManage" class="flex-align-center">
          <el-tooltip
            offset="14"
            :content="t('work_branch.new_folder')"
            placement="top"
            effect="dark"
          >
            <el-icon
              class="custom-icon btn"
              style="margin-right: 20px"
              @click="addOperation('newFolder', null, 'folder', true)"
            >
              <Icon name="dv-new-folder"><dvNewFolder class="svg-icon" /></Icon>
            </el-icon>
          </el-tooltip>

          <el-dropdown placement="bottom-start" popper-class="menu-outer-dv_popper" trigger="hover">
            <el-icon class="custom-icon btn" @click="addOperation('newLeaf', null, 'leaf', true)">
              <Icon name="icon_file-add_outlined"><icon_fileAdd_outlined class="svg-icon" /></Icon>
            </el-icon>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item
                  v-for="item in createOptions"
                  :key="item.command"
                  @click="addOperation(item.command, null, 'leaf', true)"
                >
                  <el-icon
                    class="handle-icon"
                    :class="item.command === 'newLeaf' && `color-${curCanvasType}`"
                  >
                    <Icon><component class="svg-icon" :is="item.svgName" /></Icon>
                  </el-icon>
                  {{ item.label }}
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </div>
      <el-input
        :placeholder="t('commons.search')"
        v-model="filterText"
        clearable
        class="search-bar"
      >
        <template #prefix>
          <el-icon>
            <Icon name="icon_search-outline_outlined"
              ><icon_searchOutline_outlined class="svg-icon"
            /></Icon>
          </el-icon>
        </template>
      </el-input>
      <el-dropdown @command="handleSortTypeChange" trigger="click">
        <el-icon class="filter-icon-span">
          <el-tooltip
            v-if="state.curSortType.includes('asc')"
            :offset="16"
            effect="dark"
            :content="sortTypeTip"
            placement="top"
          >
            <Icon name="dv-sort-asc" class="opt-icon"><dvSortAsc class="svg-icon opt-icon" /></Icon>
          </el-tooltip>
          <el-tooltip
            v-if="state.curSortType.includes('desc')"
            :offset="16"
            effect="dark"
            :content="sortTypeTip"
            placement="top"
          >
            <Icon name="dv-sort-desc" class="opt-icon"
              ><dvSortDesc class="svg-icon opt-icon"
            /></Icon>
          </el-tooltip>
        </el-icon>
        <template #dropdown>
          <el-dropdown-menu style="width: 246px">
            <template :key="ele.value" v-for="ele in sortList">
              <el-dropdown-item
                class="ed-select-dropdown__item"
                :class="ele.value === state.curSortType && 'selected'"
                :command="ele.value"
              >
                {{ ele.name }}
              </el-dropdown-item>
              <li v-if="ele.divided" class="ed-dropdown-menu__item--divided"></li>
            </template>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>
    <el-scrollbar class="custom-tree" v-loading="copyLoading">
      <el-tree
        menu
        ref="resourceListTree"
        :default-expanded-keys="expandedArray"
        :data="state.resourceTree"
        :props="defaultProps"
        node-key="id"
        highlight-current
        :expand-on-click-node="true"
        :filter-node-method="filterNode"
        @node-expand="nodeExpand"
        @node-collapse="nodeCollapse"
        @node-click="nodeClick"
        @node-drag-start="handleDragStart"
        :allow-drop="proxyAllowDrop"
        :allow-drag="allowDrag"
        @node-drop="handleDrop"
        draggable
      >
        <template #default="{ node, data }">
          <span
            class="custom-tree-node"
            :class="{ 'node-disabled-custom': data.extraFlag1 === 0 || !data.weight }"
          >
            <el-icon style="font-size: 18px" v-if="!data.leaf">
              <Icon name="dv-folder"><dvFolder class="svg-icon" /></Icon>
            </el-icon>
            <el-icon style="font-size: 18px" v-else-if="curCanvasType === 'dashboard'">
              <Icon v-if="data.extraFlag1 && data.weight"
                ><component
                  :is="data.extraFlag ? dvDashboardSpineMobile : dvDashboardSpine"
                ></component
              ></Icon>
              <Icon v-if="!data.extraFlag1 || !data.weight"
                ><component
                  :is="data.extraFlag ? dvDashboardSpineMobileDisabled : dvDashboardSpineDisabled"
                ></component
              ></Icon>
            </el-icon>
            <el-icon
              class="icon-screen-new color-dataV"
              :class="{
                'color-dataV': data.extraFlag1 && data.weight,
                'color-dataV-disabled': !data.extraFlag1 || !data.weight
              }"
              style="font-size: 18px"
              v-else
            >
              <Icon name="icon_operation-analysis_outlined"
                ><icon_operationAnalysis_outlined class="svg-icon"
              /></Icon>
            </el-icon>
            <span :title="node.label" class="label-tooltip">
              <el-tooltip
                v-if="!data.weight"
                effect="dark"
                :content="t('common.no_permission_node')"
                placement="top-start"
              >
                <span>
                  <template
                    v-for="(segment, index) in getHighlightSegments(node.label, filterText)"
                    :key="index"
                  >
                    <span v-if="segment.highlight" class="resource-tree-highlight">{{
                      segment.text
                    }}</span>
                    <template v-else>{{ segment.text }}</template>
                  </template>
                </span>
              </el-tooltip>
              <el-tooltip
                v-else
                class="box-item"
                effect="dark"
                :content="t('visualization.publish_tips1')"
                :disabled="data.extraFlag1"
                placement="top-start"
              >
                <span>
                  <template
                    v-for="(segment, index) in getHighlightSegments(node.label, filterText)"
                    :key="index"
                  >
                    <span v-if="segment.highlight" class="resource-tree-highlight">{{
                      segment.text
                    }}</span>
                    <template v-else>{{ segment.text }}</template>
                  </template>
                </span>
              </el-tooltip>
            </span>
            <div class="icon-more" v-if="data.weight >= 7 && showPosition === 'preview'">
              <el-icon
                v-on:click.stop
                v-if="data.leaf"
                class="hover-icon"
                @click="resourceEdit(data.id)"
              >
                <Icon><icon_edit_outlined class="svg-icon" /></Icon>
              </el-icon>
              <handle-more
                @handle-command="
                  cmd => addOperation(cmd, data, cmd === 'newFolder' ? 'folder' : 'leaf')
                "
                :menu-list="resourceTypeList"
                :icon-name="icon_add_outlined"
                placement="bottom-start"
                v-if="!data.leaf"
              ></handle-more>
              <dv-handle-more
                @handle-command="cmd => operation(cmd, data, data.leaf ? 'leaf' : 'folder')"
                :node="data"
                :any-manage="anyManage"
                :disabled-move="!canOfferMove(data, !appStore.getXpackValid)"
                :resource-type="curCanvasType"
                :menu-list="data.leaf ? menuListWithCopy : folderMenuList"
              ></dv-handle-more>
            </div>
          </span>
        </template>
      </el-tree>
      <de-resource-group-opt
        :cur-canvas-type="curCanvasType"
        @finish="resourceOptFinish"
        ref="resourceGroupOpt"
      />
      <de-resource-create-opt-v2
        :cur-canvas-type="curCanvasType"
        ref="resourceCreateOpt"
        @finish="resourceCreateFinish"
      ></de-resource-create-opt-v2>
    </el-scrollbar>
  </div>
  <OpenHandler v-if="appStore.getXpackValid" ref="openHandler" />
  <AiCreateWizard
    v-if="aiDestination"
    :canvas-type="curCanvasType === 'dataV' ? 'dataV' : 'dashboard'"
    :parent-id="aiDestination.pid"
    @close="aiDestination = undefined"
    @created="openAiDraft"
  />
  <ResourceMoveDialog ref="moveDialog" @moved="getTree(true)" @refresh="getTree(true)" />
</template>
<style lang="less" scoped>
.filter-icon-span {
  border: 1px solid #d9dcdf;
  width: 32px;
  height: 32px;
  border-radius: 6px;
  color: #1f2329;
  padding: 8px;
  margin-left: 8px;
  font-size: 16px;
  cursor: pointer;

  .opt-icon:focus {
    outline: none !important;
  }
  &:hover {
    background: #f5f6f7;
  }

  &:active {
    background: #eff0f1;
  }
}
.resource-tree {
  padding: 16px 0 0;
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;

  .tree-header {
    padding: 0 16px;
  }

  .icon-methods {
    display: flex;
    align-items: center;
    justify-content: flex-end;
    font-size: 20px;
    font-weight: 500;
    color: var(--TextPrimary, #1f2329);
    padding-bottom: 16px;
    .title {
      margin-right: auto;
      font-size: 16px;
      font-style: normal;
      font-weight: 500;
      line-height: 24px;
    }
    .custom-icon {
      font-size: 20px;
      position: relative;
      outline: none;
      &.btn {
        color: var(--ed-color-primary);
      }
      &:hover {
        cursor: pointer;
        &::after {
          content: '';
          background-color: var(--ed-color-primary-1a, #3370ff1a);
          width: 28px;
          height: 28px;
          position: absolute;
          top: 50%;
          left: 50%;
          border-radius: 6px;
          transform: translate(-50%, -50%);
        }
      }
    }
  }
  .search-bar {
    padding-bottom: 10px;
    width: calc(100% - 40px);
  }
}
.title-area {
  margin-left: 6px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.title-area-outer {
  display: flex;
  flex: 1 1 0%;
  width: 0px;
}
.custom-tree-node-list {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 14px;
  padding: 0 8px;
}
.father .child {
  visibility: hidden;
}

.father:hover .child {
  visibility: visible;
}

:deep(.ed-input__wrapper) {
  width: 80px;
}

.custom-tree {
  height: calc(100vh - 148px);
  padding: 0 8px;
}

.custom-tree-node {
  width: calc(100% - 30px);
  display: flex;
  align-items: center;
  box-sizing: content-box;
  padding-right: 4px;
  position: relative;

  .label-tooltip {
    width: calc(100% - 40px);
    margin-left: 8.75px;
    position: absolute;
    top: 50%;
    transform: translateY(-50%);
    left: 18px;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  .icon-more {
    margin-left: auto;
    opacity: 0;
  }

  &:hover {
    .label-tooltip {
      width: calc(100% - 78px);
    }

    .icon-more {
      opacity: 1;
    }
  }

  .icon-screen-new {
    border-radius: 6px;
    color: #fff;
    padding: 3px;
  }
}
</style>

<style lang="less">
.menu-outer-dv_popper {
  --ed-border-color-light: #dee0e3;
  min-width: 140px;
  margin-top: 6px !important;
  margin-left: -4px !important;

  .ed-dropdown-menu__item:not(.is-disabled):hover {
    background-color: #1f23291a;
    color: #1f2329;
  }

  .ed-icon {
    border-radius: 6px;
  }
}

.sort-type-normal {
  i {
    display: none;
  }
}

.sort-type-checked {
  color: var(--ed-color-primary);
  i {
    display: block;
  }
}

.node-disabled-custom {
  color: rgba(187, 191, 196, 1);
  cursor: not-allowed;
}

.color-dataV-disabled {
  background: #bbbfc4 !important;
}
</style>
