<script lang="tsx" setup>
import ResourceMoveDialog from '@/views/common/ResourceMoveDialog.vue'
import { canOfferMove } from '@/views/common/resourceMove'
import icon_down_outlined1 from '@/assets/svg/icon_down_outlined-1.svg'
import icon_down_outlined from '@/assets/svg/icon_down_outlined.svg'
import icon_copy_filled from '@/assets/svg/icon_copy_filled.svg'
import icon_dataset from '@/assets/svg/icon_dataset.svg'
import icon_deleteTrash_outlined from '@/assets/svg/icon_delete-trash_outlined.svg'
import icon_intoItem_outlined from '@/assets/svg/icon_into-item_outlined.svg'
import { throttle } from 'lodash-es'
import { clearCopiedCredentials } from '@/utils/copiedCredentials'
import icon_rename_outlined from '@/assets/svg/icon_rename_outlined.svg'
import icon_warning_colorful_red from '@/assets/svg/icon_warning_colorful_red.svg'
import dvFolder from '@/assets/svg/dv-folder.svg'
import dvNewFolder from '@/assets/svg/dv-new-folder.svg'
import icon_fileAdd_outlined from '@/assets/svg/icon_file-add_outlined.svg'
import icon_searchOutline_outlined from '@/assets/svg/icon_search-outline_outlined.svg'
import dvSortAsc from '@/assets/svg/dv-sort-asc.svg'
import dvSortDesc from '@/assets/svg/dv-sort-desc.svg'
import icon_add_outlined from '@/assets/svg/icon_add_outlined.svg'
import icon_info_outlined from '@/assets/svg/icon_info_outlined.svg'
import icon_dataset_outlined from '@/assets/svg/icon_dataset_outlined.svg'
import icon_newItem_outlined from '@/assets/svg/icon_new-item_outlined.svg'
import icon_describe_outlined from '@/assets/svg/icon_describe_outlined.svg'
import icon_edit_outlined from '@/assets/svg/icon_edit_outlined.svg'
import icon_succeed_filled from '@/assets/svg/icon_succeed_filled.svg'
import icon_close_filled from '@/assets/svg/icon_close_filled.svg'
import icon_replace_outlined from '@/assets/svg/icon_replace_outlined.svg'
import iconMaybe_outlined from '@/assets/svg/icon-maybe_outlined.svg'
import {
  computed,
  h,
  unref,
  reactive,
  ref,
  shallowRef,
  nextTick,
  watch,
  onMounted,
  defineAsyncComponent
} from 'vue'
import { dsTypes } from '@/views/visualized/data/datasource/form/option'
import type { TabPaneName, ElMessageBoxOptions } from 'element-plus-secondary'
import {
  ElIcon,
  ElButton,
  ElMessageBox,
  ElMessage,
  ElScrollbar,
  ElAside
} from 'element-plus-secondary'
import { treeDraggble } from '@/utils/treeDraggble'
import GridTable from '@/components/grid-table/src/GridTable.vue'
import ArrowSide from '@/views/common/DeResourceArrow.vue'
import relationChart from '@/components/relation-chart/index.vue'
import { HandleMore } from '@/components/handle-more'
import { Icon } from '@/components/icon-custom'
import { fieldType } from '@/utils/attr'
import { useEmitt } from '@/hooks/web/useEmitt'
import {
  getHidePwById,
  listSyncRecord,
  uploadFile,
  perDeleteDatasource,
  getSimpleDs,
  supportSetKey,
  getTableStatus
} from '@/api/datasource'
import CreatDsGroup from '@/views/visualized/data/datasource/form/CreatDsGroup.vue'
import type { Tree } from '@/views/visualized/data/dataset/form/CreatDsGroup.vue'
import { previewData, getById } from '@/api/datasource'
import { useI18n } from '@/hooks/web/useI18n'
import { useRoute, useRouter } from 'vue-router_2'
import DatasetDetail from '@/views/visualized/data/dataset/DatasetDetail.vue'
import { timestampFormatDate } from '@/views/visualized/data/dataset/form/util'
import EmptyBackground from '@/components/empty-background/src/EmptyBackground.vue'
import dayjs from 'dayjs'
import { useAppStoreWithOut } from '@/store/modules/app'
import {
  getTableField,
  listDatasourceTables,
  deleteById,
  move,
  reName,
  createFolder,
  validateById,
  syncApiDs,
  syncApiTable
} from '@/api/datasource'
import type { SyncSetting, Node } from '@/views/visualized/data/datasource/form/option'
import EditorDatasource from '@/views/pages/visualized/data/datasource/form/index.vue'
import ExcelAppend from '@/views/visualized/data/datasource/form/ExcelAppend.vue'
import ExcelInfoBase from '@/views/visualized/data/datasource/ExcelInfoBase.vue'
import SheetTabs from '@/views/visualized/data/datasource/SheetTabs.vue'
import BaseInfoItem from '@/views/visualized/data/datasource/BaseInfoItem.vue'
import DatasourceRelation from '@/views/visualized/data/datasource/DatasourceRelation.vue'
import DatasourceSemantic from '@/views/visualized/data/datasource/DatasourceSemantic.vue'
import { provideMetadataAiTasks } from '@/views/visualized/data/datasource/metadataAiTasks'
import BaseInfoContent from '@/views/visualized/data/datasource/BaseInfoContent.vue'
import type { BusiTreeNode, BusiTreeRequest } from '@/models/tree/TreeNode'
import { useMoveLine } from '@/hooks/web/useMoveLine'
import { cloneDeep } from 'lodash-es'
import { interactiveStoreWithOut } from '@/store/modules/interactive'
import treeSort from '@/utils/treeSortUtils'
import { useResourceTreeSearch } from '@/utils/resourceTreeSearch'
import { useCache } from '@/hooks/web/useCache'
import { useEmbedded } from '@/store/modules/embedded'
import { iconFieldMap } from '@/components/icon-group/field-list'
import { iconDatasourceMap } from '@/components/icon-group/datasource-list'
import { getHighlightSegments, isFreeFolder } from '@/utils/utils'
import { AnyColumns } from 'element-plus-secondary/es/components/table-v2/src/types'
const DatasourceDataFillingInfo = defineAsyncComponent(
  () => import('@/views/component/data-filling/DatasourceDataFillingInfo.vue')
)
const DsCategoryHandler = defineAsyncComponent(
  () => import('@/views/component/plugins-handler/DsCategoryHandler.vue')
)
provideMetadataAiTasks()
const route = useRoute()
const interactiveStore = interactiveStoreWithOut()
interface Field {
  fieldShortName: string
  name: string
  dataeaseName: string
  originName: string
  deType: number
}
const { wsCache } = useCache()
const { t } = useI18n()
const router = useRouter()
const appStore = useAppStoreWithOut()
const state = reactive({
  datasourceTree: [] as BusiTreeNode[],
  dsTableData: [],
  paginationConfig: {
    currentPage: 1,
    pageSize: 10,
    total: 0
  },
  curSortType: 'time_desc',
  filterTable: []
})

const recordState = reactive({
  paginationConfig: {
    currentPage: 1,
    pageSize: 10,
    total: 0
  }
})
const isDataEaseBi = computed(() => appStore.getIsDataEaseBi)
const isIframe = computed(() => appStore.getIsIframe)
const embedded = useEmbedded()
const createDataset = (tableName?: string) => {
  if (isDataEaseBi.value) {
    embedded.clearState()
    embedded.setDatasourceId(nodeInfo.id as string)
    embedded.setTableName(tableName)
    useEmitt().emitter.emit('changeCurrentComponent', 'DatasetEditor')
    return
  }
  wsCache.set('ds-info-id', nodeInfo.id)
  router.push({
    path: '/dataset-form',
    query: {
      datasourceId: nodeInfo.id,
      tableName
    }
  })
}

const { width, node } = useMoveLine('DATASOURCE')

const dsTableDetail = reactive({
  tableName: '',
  name: ''
})
const rootManage = ref(false)
const moveDialog = ref<InstanceType<typeof ResourceMoveDialog>>()
const nickName = ref('')
const dsName = ref('')
const userDrawer = ref(false)
const rawDatasourceList = ref([])
const showPriority = ref(false)
const showSSH = ref(true)
const datasourceEditor = ref()
const excelAppend = ref()
const appendUpload = ref()
const activeTab = ref('')
const menuList = [
  {
    label: t('chart.move_to'),
    svgName: icon_intoItem_outlined,
    command: 'move'
  },
  {
    label: t('data_set.rename'),
    svgName: icon_rename_outlined,
    command: 'rename'
  },
  {
    label: t('common.delete'),
    divided: true,
    svgName: icon_deleteTrash_outlined,
    command: 'delete'
  }
]

const typeMap = dsTypes.reduce((pre, next) => {
  pre[next.type] = next.name
  return pre
}, {})

const datasetTypeList = computed(() => {
  return [
    {
      label: t('datasource.create'),
      svgName: icon_dataset,
      command: 'datasource'
    },
    {
      label: t('deDataset.new_folder'),
      divided: true,
      svgName: dvFolder,
      command: 'folder'
    }
  ]
})

const dsTableDataLoading = ref(false)
const validateDsLoading = ref(false)
const selectDataset = row => {
  Object.assign(dsTableDetail, row)
  userDrawer.value = true
  dsTableDataLoading.value = true
  getTableField({ tableName: row.tableName, datasourceId: nodeInfo.id, isCross: false })
    .then(res => {
      state.dsTableData = res.data
    })
    .finally(() => {
      dsTableDataLoading.value = false
    })
}

const originResourceTree = shallowRef([])

const handleSortTypeChange = sortType => {
  state.datasourceTree = treeSort(originResourceTree.value, sortType)
  state.curSortType = sortType
  wsCache.set('TreeSort-datasource', state.curSortType)
}

const sortTypeChange = sortType => {
  state.datasourceTree = treeSort(originResourceTree.value, sortType)
  state.curSortType = sortType
}
const handleSizeChange = pageSize => {
  state.paginationConfig.currentPage = 1
  state.paginationConfig.pageSize = pageSize
}
const handleCurrentChange = currentPage => {
  state.paginationConfig.currentPage = currentPage
}

const handleRecordSizeChange = pageSize => {
  recordState.paginationConfig.currentPage = 1
  recordState.paginationConfig.pageSize = pageSize
  getRecord()
}
const handleRecordCurrentChange = currentPage => {
  recordState.paginationConfig.currentPage = currentPage
  getRecord()
}

let listScrollTop = 0
const handleScroll = val => {
  listScrollTop = val.scrollTop
}

const scrollbarRef = ref()

const generateColumns = (arr: Field[]) =>
  arr.map(ele => ({
    key: ele.originName === 'id' ? 'ids' : ele.originName,
    deType: ele.deType,
    dataKey: ele.originName === 'id' ? 'ids' : ele.originName,
    title: ele.name,
    width: 150,
    headerCellRenderer: ({ column }) => (
      <div class="flex-align-center">
        <ElIcon style={{ marginRight: '6px' }}>
          <Icon className={`field-icon-${fieldType[column.deType]}`}>
            {h(iconFieldMap[fieldType[column.deType]], {
              class: `svg-icon field-icon-${fieldType[column.deType]}`
            })}
          </Icon>
        </ElIcon>
        <span class="ellipsis" title={column.title} style={{ width: '120px' }}>
          {column.title}
        </span>
      </div>
    )
  }))

const dataPreviewLoading = ref(false)
const columns = ref<any[]>([])
const handleLoadExcel = (data: Record<string, unknown>) => {
  dataPreviewLoading.value = true
  let num = +new Date()
  previewData(data)
    .then(res => {
      columns.value = generateColumns((res?.data?.fields as Field[]) || [])
      tabData.value = ((res?.data?.data as any) || []).map(ele => {
        return { ...ele, ids: ele.id, id: num++ }
      })
    })
    .finally(() => {
      dataPreviewLoading.value = false
    })
}

const validateDS = () => {
  let nodeTmpInfo = reactive<Node>(cloneDeep(defaultInfo))
  Object.assign(nodeTmpInfo, cloneDeep(nodeInfo))
  validateDsLoading.value = true
  validateById(nodeTmpInfo.id as number)
    .then(res => {
      validateDsLoading.value = false
      if (res.data.type.startsWith('API')) {
        let error = 0
        const dsStatus = JSON.parse(res.data.status)
        for (let i = 0; i < dsStatus.length; i++) {
          if (dsStatus[i].status === 'Error') {
            error++
          }
          for (let i = 0; i < nodeTmpInfo.apiConfiguration.length; i++) {
            if (nodeInfo.apiConfiguration[i].name === dsStatus[i].name) {
              nodeInfo.apiConfiguration[i].status = dsStatus[i].status
            }
          }
        }
        if (error === 0) {
          changeDsStatus(state.datasourceTree, nodeTmpInfo.id, Math.abs(nodeTmpInfo.extraFlag))
          ElMessage.success(t('data_source.verification_successful'))
        } else {
          changeDsStatus(state.datasourceTree, nodeTmpInfo.id, -Math.abs(nodeTmpInfo.extraFlag))
          ElMessage.error(t('data_source.verification_failed'))
        }
      } else {
        changeDsStatus(state.datasourceTree, nodeTmpInfo.id, Math.abs(nodeTmpInfo.extraFlag))
        ElMessage.success(t('data_source.verification_successful'))
      }
    })
    .catch(() => {
      validateDsLoading.value = false
      changeDsStatus(state.datasourceTree, nodeTmpInfo.id, -Math.abs(nodeTmpInfo.extraFlag))
    })
}

const dialogRecordInfo = ref(false)
const recordDetail = ref<any>(null)

const formatSimpleCron = (info?: SyncSetting) => {
  const { syncRate, simpleCronValue, simpleCronType, startTime, endTime, cron } = info
  let start = '-'
  let end = '-'
  if (startTime) {
    start = dayjs(new Date(startTime)).format('YYYY-MM-DD HH:mm:ss')
  }
  if (endTime) {
    end = dayjs(new Date(endTime)).format('YYYY-MM-DD HH:mm:ss')
  }
  let strArr = []
  switch (syncRate) {
    case 'RIGHTNOW':
      strArr.push(t('dataset.execute_once'))
      break
    case 'CRON':
      strArr.push(`${t('dataset.cron_config')}: ${cron}`)
      strArr.push(`${t('dataset.start_time')}: ${start}`)
      strArr.push(`${t('dataset.end_time')}: ${end}`)
      break
    case 'SIMPLE_CRON':
      const type = t(`common.${simpleCronType}`)
      strArr.push(
        `${t('dataset.simple_cron')}: ${t('common.every')}${simpleCronValue}${type}${t(
          'data_source.update_once'
        )}`
      )
      strArr.push(`${t('dataset.start_time')}: ${start}`)
      strArr.push(`${t('dataset.end_time')}: ${end}`)
      break
    default:
      break
  }

  return strArr
}

const showRecordDetail = row => {
  recordDetail.value = row
  dialogRecordInfo.value = true
}

const recordTriggerText = triggerType => {
  if (nodeInfo.type === 'Excel') {
    return t('data_source.local_upload')
  }
  if (nodeInfo.type === 'ExcelRemote' && triggerType === 'MANUAL') {
    return t('datasource.execute_once')
  }
  switch (triggerType) {
    case 'CRON':
      return t('datasource.cron_config')
    case 'RIGHTNOW':
      return t('datasource.execute_once')
    case 'SIMPLE_CRON':
      return t('datasource.simple_cron')
    case 'MANUAL':
      return t('datasource.manual')
    default:
      return triggerType || '-'
  }
}

const recordResultText = row => {
  if (row?.taskStatus === 'Completed') return t('data_source.append_status_success')
  if (row?.taskStatus === 'Error' || row?.taskStatus === 'Warning') {
    return t('data_source.append_status_failed')
  }
  if (row?.taskStatus === 'UnderExecution') return t('dataset.underway')
  return row?.taskStatus || '-'
}

const recordFailureText = computed(() => {
  const info = recordDetail.value?.info
  if (!info) return t('data_source.append_failed')
  const details = String(info)
    .split(/\r?\n|\/n/)
    .map(line => line.trim())
    .filter(Boolean)
    .map(line => {
      const syncFailed = line.match(/^failed to sync datatable:\s*[^,]*,\s*([\s\S]*)$/i)
      if (syncFailed) return syncFailed[1].trim()
      const appendFailed = line.match(/^append uploaded excel failed:\s*([\s\S]*)$/i)
      if (appendFailed) return appendFailed[1].trim()
      return ''
    })
    .filter(Boolean)
  return details.length ? details.join('\n') : t('data_source.append_failed')
})

const pluginDs = ref([])
const loadDsPlugin = data => {
  pluginDs.value = data
  pluginDs.value.forEach(ele => {
    typeMap[ele.type] = ele.name
  })
}
const getDsIcon = data => {
  if (pluginDs?.value.length === 0) return null
  if (!data.leaf) return null

  const arr = pluginDs.value.filter(ele => {
    return ele.type === data.type
  })
  return arr && arr.length > 0 ? arr[0].icon : null
}
const getDsIconType = type => {
  const arr = pluginDs.value.filter(ele => {
    return ele.type === type
  })
  return arr && arr.length > 0 ? arr[0].icon : null
}

const getDsIconName = data => {
  if (!data.leaf) return dvFolder
  return iconDatasourceMap[data.type]
}

const handleTabClick = tab => {
  activeTab.value = tab.value
  if (!nodeInfo.id) return
  handleLoadExcel({ table: tab.value, id: nodeInfo.id })
}

const tabList = shallowRef([])

const initSearch = () => {
  handleCurrentChange(1)
  state.filterTable = tableData.value.filter(ele =>
    ele.tableName.toLowerCase().includes(nickName.value.toLowerCase())
  )
  state.paginationConfig.total = state.filterTable.length
}

const pagingTable = computed(() => {
  const { currentPage, pageSize } = state.paginationConfig
  return state.filterTable.slice((currentPage - 1) * pageSize, currentPage * pageSize)
})

const defaultInfo = {
  name: '',
  createBy: '',
  creator: '',
  createTime: '',
  description: '',
  id: 0,
  size: 0,
  nodeType: '',
  type: '',
  fileName: '',
  configuration: null,
  syncSetting: null,
  apiConfiguration: [],
  weight: 0,
  enableDataFill: false,
  extraFlag: 0
}
const nodeInfo = reactive<Node>(cloneDeep(defaultInfo))
const infoList = computed(() => {
  return {
    creator: nodeInfo.creator,
    createTime: timestampFormatDate(nodeInfo.createTime)
  }
})
const saveDsFolder = (params, successCb, finallyCb, cmd) => {
  let method = move
  let message = t('data_set.moved_successfully')

  switch (cmd) {
    case 'move':
      method = move
      message = t('data_set.moved_successfully')

      break
    case 'rename':
      method = reName
      message = t('data_set.rename_successful')
      break
    default:
      method = createFolder
      message = t('data_source.create_successfully')
      break
  }
  method(params)
    .then(res => {
      if (res !== undefined) {
        successCb()
        ElMessage.success(message)
        listDs()
      }
    })
    .finally(() => {
      finallyCb()
    })
}

const dsLoading = ref(false)
const mounted = ref(false)
const isSupportSetKey = ref(false)

const listDs = () => {
  rawDatasourceList.value = []
  dsLoading.value = true
  let curSortType = sortList[Number(wsCache.get('TreeSort-backend')) ?? 1].value
  curSortType = wsCache.get('TreeSort-datasource') ?? curSortType
  const request = { busiFlag: 'datasource' } as BusiTreeRequest
  interactiveStore
    .setInteractive(request)
    .then(res => {
      const nodeData = (res as unknown as BusiTreeNode[]) || []
      if (nodeData.length && nodeData[0]['id'] === '0' && nodeData[0]['name'] === 'root') {
        rootManage.value = nodeData[0]['weight'] >= 7
        state.datasourceTree = nodeData[0]['children'] || []
        originResourceTree.value = cloneDeep(unref(state.datasourceTree))
        sortTypeChange(curSortType)
        return
      }
      state.datasourceTree = nodeData
      originResourceTree.value = cloneDeep(unref(state.datasourceTree))
      sortTypeChange(curSortType)
    })
    .finally(() => {
      mounted.value = true
      dsLoading.value = false
      updateTreeExpand()
      const id = nodeInfo.id
      if (!!id) {
        const found = dfsDatasourceTree(state.datasourceTree, id)
        if (!found) {
          Object.assign(nodeInfo, cloneDeep(defaultInfo))
        }
        setTimeout(() => {
          if (dsName.value) {
            dsListTree.value.filter(dsName.value)
          }
          if (nodeInfo.id) {
            dsListTree.value.setCurrentKey(nodeInfo.id, true)
          }
        }, 100)
      }
    })
}

const setSupportSetKey = () => {
  supportSetKey()
    .then(response => {
      isSupportSetKey.value = response.data
    })
    .catch(error => {
      console.warn(error?.message)
    })
}
const changeDsStatus = (ds, id, extraFlag) => {
  ds.some(ele => {
    if (ele.id === id) {
      ele.extraFlag = extraFlag
      return true
    }
    if (!!ele.children?.length) {
      changeDsStatus(ele.children, id, extraFlag)
    }
    return false
  })
}

const dfsDatasourceTree = (ds, id) => {
  return ds.some(ele => {
    if (ele.id === id) {
      handleNodeClick(ele)
      return true
    }
    if (!!ele.children?.length) {
      return dfsDatasourceTree(ele.children, id)
    }
    return false
  })
}

const creatDsFolder = ref()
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
const tableData = shallowRef([])
const tabData = shallowRef([])
const handleNodeClick = data => {
  if (!data.leaf) {
    dsListTree.value.setCurrentKey(null)
    return
  }
  let method = getHidePwById
  if (data.weight < 7) {
    method = getSimpleDs
  }
  return method(data.id).then(async res => {
    let {
      name,
      createBy,
      id,
      createTime,
      creator,
      type,
      pid,
      configuration,
      syncSetting,
      apiConfigurationStr,
      paramsStr,
      fileName,
      size,
      description,
      lastSyncTime,
      enableDataFill
    } = res.data
    if (configuration) {
      configuration = JSON.parse(configuration)
    }
    if (paramsStr) {
      paramsStr = JSON.parse(paramsStr)
    }
    if (apiConfigurationStr) {
      apiConfigurationStr = JSON.parse(apiConfigurationStr)
    }
    Object.assign(nodeInfo, {
      name,
      pid,
      description,
      fileName,
      size,
      createTime,
      creator,
      createBy,
      id,
      type,
      configuration,
      syncSetting,
      apiConfiguration: apiConfigurationStr,
      paramsConfiguration: paramsStr,
      weight: data.weight,
      lastSyncTime,
      enableDataFill,
      extraFlag: data.extraFlag
    })
    activeTab.value = ''
    activeName.value = 'config'
    nickName.value = ''
    handleCurrentChange(1)
    handleClick(activeName.value)
  })
}
const createDatasource = (data?: Tree) => {
  datasourceEditor.value.init(null, data?.id, null, isSupportSetKey.value)
}
const showRecord = ref(false)
const dsListTree = ref()
const expandedKey = ref([])
const dsListTreeShow = ref(true)
const { filterNode: filterResourceNode } = useResourceTreeSearch(dsListTree, dsName, {
  canView: data => data.weight > 0
})
const updateTreeExpand = () => {
  dsListTreeShow.value = false
  nextTick(() => {
    dsListTreeShow.value = true
    nextTick(() => {
      scrollbarRef.value?.setScrollTop(listScrollTop)
    })
  })
}

const recordData = ref([])

const getRecord = () => {
  showRecord.value = true
  listSyncRecord(
    recordState.paginationConfig.currentPage,
    recordState.paginationConfig.pageSize,
    nodeInfo.id
  ).then(res => {
    recordData.value = res.data.records
    recordState.paginationConfig.total = res.data.total
  })
}

const updateApiTable = api => {
  syncApiTable({ name: api.name, tableName: api.deTableName, datasourceId: nodeInfo.id }).then(
    () => {
      ElMessage.success(t('datasource.req_completed'))
    }
  )
}

const updateApiDs = () => {
  syncApiDs({ datasourceId: nodeInfo.id }).then(() => {
    ElMessage.success(t('datasource.req_completed'))
  })
}

const syncRemoteExcelDsLoading = ref(false)
const updateRemoteExcelDs = () => {
  if (syncRemoteExcelDsLoading.value) {
    return
  }
  syncRemoteExcelDsLoading.value = true
  syncApiDs({ datasourceId: nodeInfo.id, force: true })
    .then(() => {
      ElMessage.success(t('datasource.req_completed'))
      if (showRecord.value) {
        getRecord()
      }
    })
    .finally(() => {
      syncRemoteExcelDsLoading.value = false
    })
}

const nodeExpand = data => {
  if (data.id) {
    expandedKey.value.push(data.id)
  }
}

const nodeCollapse = data => {
  if (data.id) {
    expandedKey.value.splice(expandedKey.value.indexOf(data.id), 1)
  }
}

const filterNode = (value: string, data: BusiTreeNode, node?: any) =>
  filterResourceNode(value, data, node)

const editDatasource = (editType?: number) => {
  if (nodeInfo.type.startsWith('Excel')) {
    nodeInfo.editType = editType
  }
  return getById(nodeInfo.id).then(async res => {
    let arr = pluginDs.value.filter(ele => {
      return ele.type == res.data.type
    })
    let {
      name,
      createBy,
      id,
      createTime,
      creator,
      type,
      pid,
      configuration,
      syncSetting,
      apiConfigurationStr,
      paramsStr,
      fileName,
      size,
      description,
      lastSyncTime,
      enableDataFill
    } = res.data
    if (configuration) {
      configuration = JSON.parse(configuration)
    }
    if (paramsStr) {
      paramsStr = JSON.parse(paramsStr)
    }
    if (apiConfigurationStr) {
      apiConfigurationStr = JSON.parse(apiConfigurationStr)
    }
    let datasource = reactive<Node>(cloneDeep(defaultInfo))
    Object.assign(datasource, {
      name,
      pid,
      description,
      fileName,
      size,
      createTime,
      creator,
      createBy,
      id,
      type,
      configuration,
      syncSetting,
      apiConfiguration: apiConfigurationStr,
      paramsConfiguration: paramsStr,
      lastSyncTime,
      enableDataFill,
      isPlugin: arr && arr.length > 0,
      staticMap: arr[0]?.staticMap
    })
    datasourceEditor.value.init(datasource, null, null, isSupportSetKey.value)
  })
}

const handleEdit = async data => {
  await handleNodeClick(data)
  editDatasource()
}

const { handleDrop, allowDrop, handleDragStart } = treeDraggble(
  state,
  'datasourceTree',
  move,
  'datasource',
  originResourceTree
)

const allowDrag = () => false

const handleCopy = async data => {
  getById(data.id).then(async res => {
    let {
      name,
      createBy,
      id,
      createTime,
      creator,
      type,
      pid,
      configuration,
      syncSetting,
      apiConfigurationStr,
      paramsStr,
      fileName,
      size,
      description,
      lastSyncTime,
      enableDataFill
    } = res.data
    let arr = pluginDs.value.filter(ele => {
      return ele.type == res.data.type
    })
    if (configuration) {
      configuration = clearCopiedCredentials(JSON.parse(configuration))
    }
    if (paramsStr) {
      paramsStr = clearCopiedCredentials(JSON.parse(paramsStr))
    }
    if (apiConfigurationStr) {
      apiConfigurationStr = clearCopiedCredentials(JSON.parse(apiConfigurationStr))
    }
    let datasource = reactive<Node>(cloneDeep(defaultInfo))
    Object.assign(datasource, {
      name,
      pid,
      description,
      fileName,
      size,
      createTime,
      creator,
      createBy,
      id,
      type,
      configuration,
      syncSetting,
      apiConfiguration: apiConfigurationStr,
      paramsConfiguration: paramsStr,
      lastSyncTime,
      enableDataFill,
      isPlugin: arr && arr.length > 0,
      staticMap: arr[0]?.staticMap
    })
    datasource.id = ''
    datasource.copy = true
    datasource.name = t('datasource.copy')
    if (datasource.type.startsWith('API')) {
      for (let i = 0; i < datasource.apiConfiguration.length; i++) {
        datasource.apiConfiguration[i].deTableName = ''
      }
    }
    datasourceEditor.value.init(datasource, null, null, isSupportSetKey.value)
  })
}

const handleDatasourceTree = (cmd: string, data?: Tree) => {
  if (cmd === 'datasource') {
    createDatasource(data)
  }
  if (cmd === 'folder') {
    creatDsFolder.value.createInit(cmd, data || {})
  }
}
const relationChartRef = ref()
const operation = (cmd: string, data: Tree, nodeType: string) => {
  if (cmd === 'move') {
    moveDialog.value?.open('datasource', data, originResourceTree.value)
    return
  }
  if (cmd === 'copy') {
    handleCopy(data)
    return
  }
  if (cmd === 'delete') {
    let options = {
      confirmButtonText: t('common.sure'),
      cancelButtonText: t('common.cancel'),
      confirmButtonType: 'danger',
      type: 'warning',
      tip: '',
      autofocus: false,
      showClose: false
    }
    if (data?.orgRoot) {
      options.tip = t('common.org_root_delete_tips', [data.name])
    } else if (!!data.children?.length) {
      options.tip = t('data_source.operate_with_caution')
    } else {
      delete options.tip
    }

    if (nodeType !== 'folder') {
      perDeleteDatasource(data.id).then(res => {
        if (res === true) {
          const onClick = () => {
            relationChartRef.value.getChartData({
              queryType: 'datasource',
              num: data.id,
              label: data.name
            })
          }

          ElMessageBox.confirm('', {
            confirmButtonType: 'danger',
            type: 'warning',
            autofocus: false,
            confirmButtonText: t('common.sure'),
            showClose: false,
            dangerouslyUseHTMLString: true,
            message: h('div', null, [
              h('p', { style: 'margin-bottom: 8px;' }, t('datasource.this_data_source')),
              h('p', { class: 'tip' }, t('data_source.confirm_to_delete')),
              h(
                ElButton,
                { text: true, onClick: onClick, style: 'margin-left: -4px;' },
                t('data_source.view_blood_relationship')
              )
            ])
          }).then(() => {
            deleteById({ id: data.id as number, rootOrgNode: !!data.orgRoot }).then(() => {
              if (data.id === nodeInfo.id) {
                Object.assign(nodeInfo, cloneDeep(defaultInfo))
              }
              listDs()
              ElMessage.success(t('dataset.delete_success'))
            })
          })
        } else {
          ElMessageBox.confirm(
            t('datasource.this_data_source'),
            options as ElMessageBoxOptions
          ).then(() => {
            deleteById({ id: data.id as number, rootOrgNode: !!data.orgRoot }).then(() => {
              if (data.id === nodeInfo.id) {
                Object.assign(nodeInfo, cloneDeep(defaultInfo))
              }
              listDs()
              ElMessage.success(t('dataset.delete_success'))
            })
          })
        }
      })
    } else {
      ElMessageBox.confirm(t('data_set.delete_this_folder'), options as ElMessageBoxOptions).then(
        () => {
          deleteById({ id: data.id as number, rootOrgNode: !!data.orgRoot }).then(() => {
            if (data.id === nodeInfo.id) {
              Object.assign(nodeInfo, cloneDeep(defaultInfo))
            }
            listDs()
            ElMessage.success(t('dataset.delete_success'))
          })
        }
      )
    }
  } else {
    creatDsFolder.value.createInit(nodeType, data, cmd)
  }
}

let tableRequestId = 0
const handleClick = (tabName: TabPaneName) => {
  switch (tabName) {
    case 'config':
      tableData.value = []
      if (nodeInfo.type.startsWith('Excel')) {
        const requestId = ++tableRequestId
        listDatasourceTables({ datasourceId: nodeInfo.id })
          .then(res => {
            if (requestId !== tableRequestId) return
            tabList.value = res.data.map(ele => {
              const { name, tableName } = ele
              return {
                value: name,
                label: tableName
              }
            })
            if (!!tabList.value.length && !activeTab.value) {
              activeTab.value = tabList.value[0].value
              handleTabClick(activeTab)
            }
            tableData.value = res.data
          })
          .catch(() => {
            if (requestId === tableRequestId) {
              tabList.value = []
              tableData.value = []
            }
          })
      }
      break
    case 'table':
      tableData.value = []
      {
        const requestId = ++tableRequestId
        listDatasourceTables({ datasourceId: nodeInfo.id })
          .then(res => {
            if (requestId !== tableRequestId) return
            tableData.value = res.data
            initSearch()
            if (nodeInfo.type.startsWith('API') || nodeInfo.type === 'ExcelRemote') {
              getTableStatus({ datasourceId: nodeInfo.id }).then(res => {
                if (requestId !== tableRequestId) return
                for (let i = 0; i < state.filterTable.length; i++) {
                  for (let j = 0; j < res.data.length; j++) {
                    if (state.filterTable[i].tableName === res.data[j].tableName) {
                      state.filterTable[i].lastUpdateTime = res.data[j].lastUpdateTime
                      state.filterTable[i].status = res.data[j].status
                    }
                  }
                }
                for (let i = 0; i < tableData.value.length; i++) {
                  for (let j = 0; j < res.data.length; j++) {
                    if (tableData.value[i].tableName === res.data[j].tableName) {
                      tableData.value[i].lastUpdateTime = res.data[j].lastUpdateTime
                      tableData.value[i].status = res.data[j].status
                    }
                  }
                }
              })
            }
          })
          .catch(() => {
            if (requestId === tableRequestId) {
              tableData.value = []
              initSearch()
            }
          })
      }
      break
    default:
      break
  }
}
const refresh = () => {
  listDs()
  if (nodeInfo.id) {
    handleNodeClick({ ...nodeInfo, leaf: true })
  }
}

let fileList = null
const onChange = file => {
  fileList = file
}

const replaceLoading = ref(false)
const addLoading = ref(false)

const handleAppendReupload = () => {
  nextTick(() => {
    const input =
      appendUpload.value?.$el?.querySelector('input[type=file]') ||
      document.querySelector('.append-upload input[type=file]')
    input?.click()
  })
}

const uploadExcel = editType => {
  const formData = new FormData()
  formData.append('file', fileList.raw)
  formData.append('type', '')
  formData.append('editType', editType)
  formData.append('id', (nodeInfo.id || 0) as string)
  replaceLoading.value = editType === 0
  addLoading.value = editType === 1
  return uploadFile(formData)
    .then(res => {
      if (res?.code !== 0) {
        return
      }
      if (editType === 1) {
        excelAppend.value.open(nodeInfo, res.data)
      } else {
        nodeInfo.editType = editType
        datasourceEditor.value.init(nodeInfo, nodeInfo.id, res, isSupportSetKey.value)
      }
    })
    .finally(() => {
      replaceLoading.value = false
      addLoading.value = false
    })
}
const activeName = ref('table')
const relationTableFilter = ref('')
const semanticSelectedTable = ref('')
watch(activeName, (tab, previousTab) => {
  if (previousTab === 'relations' && tab !== 'relations') {
    relationTableFilter.value = ''
  }
})
watch(
  () => nodeInfo.id,
  () => {
    relationTableFilter.value = ''
    semanticSelectedTable.value = ''
  }
)
const showTableRelations = (tableName: string) => {
  relationTableFilter.value = tableName
  activeName.value = 'relations'
}
const hasPhysicalTables = computed(() => !!nodeInfo.type && !/^folder$/i.test(nodeInfo.type))
const remoteAppendRuleVersion = computed(() => {
  if (nodeInfo.type !== 'ExcelRemote') return 1
  try {
    const config =
      typeof nodeInfo.configuration === 'string'
        ? JSON.parse(nodeInfo.configuration)
        : nodeInfo.configuration || {}
    const rule =
      typeof config?.excelAppendRule === 'string'
        ? JSON.parse(config.excelAppendRule)
        : config?.excelAppendRule
    return rule?.version || 1
  } catch (e) {
    return 1
  }
})
const defaultProps = {
  children: 'children',
  label: 'name',
  disabled: data => !data.weight
}

const loadInit = () => {
  const historyTreeSort = wsCache.get('TreeSort-datasource')
  if (historyTreeSort) {
    state.curSortType = historyTreeSort
  }
}

const proxyAllowDrop = throttle((arg1, arg2) => {
  const flagArray = ['dashboard', 'dataV', 'dataset', 'datasource']
  const flag = flagArray.findIndex(item => item === 'datasource')
  if (flag < 0 || !isFreeFolder(arg2, flag + 1)) {
    return allowDrop(arg1, arg2)
  }
  ElMessage.warning(t('free.save_error'))
  return false
}, 300)
onMounted(() => {
  const dsId = wsCache.get('ds-info-id') || route.params.id
  nodeInfo.id = (dsId as string) || (route.query.id as string) || ''
  wsCache.delete('ds-info-id')
  loadInit()
  listDs()
  setSupportSetKey()
  const { opt } = router?.currentRoute?.value?.query || {}
  if (opt && opt === 'create') {
    datasourceEditor.value.init(null, null, null, isSupportSetKey.value)
  }
})

const sideTreeStatus = ref(true)
const changeSideTreeStatus = val => {
  sideTreeStatus.value = val
}

const mouseenter = () => {
  appStore.setArrowSide(true)
}

const mouseleave = () => {
  appStore.setArrowSide(false)
}

const getMenuList = (val: boolean, data?: any) => {
  let list = !val
    ? menuList
    : [
        {
          label: t('common.copy'),
          svgName: icon_copy_filled,
          command: 'copy'
        }
      ].concat(menuList)
  return list.filter(item => {
    if (item.command === 'move') return canOfferMove(data, !appStore.getXpackValid)
    return true
  })
}
</script>

<template>
  <div class="datasource-manage" v-loading="dsLoading">
    <ArrowSide
      :style="{ left: (sideTreeStatus ? width - 12 : 0) + 'px' }"
      @change-side-tree-status="changeSideTreeStatus"
      :isInside="!sideTreeStatus"
    ></ArrowSide>
    <el-aside
      @mouseenter="mouseenter"
      @mouseleave="mouseleave"
      class="resource-area"
      :class="{ retract: !sideTreeStatus }"
      ref="node"
      :style="{ width: width + 'px' }"
    >
      <ArrowSide
        :isInside="!sideTreeStatus"
        :style="{ left: (sideTreeStatus ? width - 12 : 0) + 'px' }"
        @change-side-tree-status="changeSideTreeStatus"
      ></ArrowSide>
      <div class="resource-tree">
        <div class="tree-header">
          <div class="icon-methods">
            <span class="title"> {{ t('datasource.datasource') }} </span>
            <div v-if="rootManage" class="flex-align-center">
              <el-tooltip
                offset="14"
                effect="dark"
                :content="t('deDataset.new_folder')"
                placement="top"
              >
                <el-icon
                  class="custom-icon btn"
                  :style="{ marginRight: '20px' }"
                  @click="handleDatasourceTree('folder')"
                >
                  <Icon name="dv-new-folder"><dvNewFolder class="svg-icon" /></Icon>
                </el-icon>
              </el-tooltip>
              <el-tooltip
                offset="14"
                effect="dark"
                :content="t('datasource.create')"
                placement="top"
              >
                <el-icon class="custom-icon btn" @click="createDatasource">
                  <Icon name="icon_file-add_outlined"
                    ><icon_fileAdd_outlined class="svg-icon"
                  /></Icon>
                </el-icon>
              </el-tooltip>
            </div>
          </div>

          <el-input
            :placeholder="t('commons.search')"
            v-model="dsName"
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
              <el-tooltip :offset="16" effect="dark" :content="sortTypeTip" placement="top">
                <Icon name="dv-sort-asc" class="opt-icon"
                  ><dvSortAsc v-if="state.curSortType.includes('asc')" class="svg-icon opt-icon"
                /></Icon>
              </el-tooltip>
              <el-tooltip :offset="16" effect="dark" :content="sortTypeTip" placement="top">
                <Icon name="dv-sort-desc" class="opt-icon"
                  ><dvSortDesc v-if="state.curSortType.includes('desc')" class="svg-icon opt-icon"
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
        <el-scrollbar @scroll="handleScroll" ref="scrollbarRef" class="custom-tree">
          <el-tree
            menu
            v-if="dsListTreeShow"
            ref="dsListTree"
            node-key="id"
            @node-expand="nodeExpand"
            @node-collapse="nodeCollapse"
            :filter-node-method="filterNode"
            :default-expanded-keys="expandedKey"
            :data="state.datasourceTree"
            :props="defaultProps"
            @node-drag-start="handleDragStart"
            :allow-drop="proxyAllowDrop"
            :allow-drag="allowDrag"
            @node-drop="handleDrop"
            draggable
            @node-click="handleNodeClick"
          >
            <template #default="{ node, data }">
              <span
                class="custom-tree-node"
                style="position: relative"
                :class="{ 'node-disabled-custom': !data.weight }"
              >
                <el-icon :class="data.leaf && 'icon-border'" style="font-size: 18px">
                  <Icon :static-content="getDsIcon(data)"
                    ><component class="svg-icon" :is="getDsIconName(data)"></component
                  ></Icon>
                </el-icon>
                <el-icon
                  style="position: absolute; top: 10px; left: 10px; font-size: 12px"
                  v-if="data.extraFlag <= -1"
                >
                  <Icon><icon_warning_colorful_red class="svg-icon" /></Icon>
                </el-icon>
                <el-tooltip
                  v-if="!data.weight"
                  effect="dark"
                  :content="t('common.no_permission_node')"
                  placement="top-start"
                >
                  <span
                    :title="node.label"
                    class="label-tooltip ellipsis"
                    :class="data.type === 'Excel' && 'excel'"
                    ><template
                      v-for="(segment, index) in getHighlightSegments(node.label, dsName)"
                      :key="index"
                    >
                      <span v-if="segment.highlight" class="resource-tree-highlight">{{
                        segment.text
                      }}</span>
                      <template v-else>{{ segment.text }}</template>
                    </template></span
                  >
                </el-tooltip>
                <span
                  v-else-if="data.extraFlag > -1"
                  :title="node.label"
                  class="label-tooltip ellipsis"
                  :class="data.type === 'Excel' && 'excel'"
                  ><template
                    v-for="(segment, index) in getHighlightSegments(node.label, dsName)"
                    :key="index"
                  >
                    <span v-if="segment.highlight" class="resource-tree-highlight">{{
                      segment.text
                    }}</span>
                    <template v-else>{{ segment.text }}</template>
                  </template></span
                >
                <el-tooltip
                  v-else
                  effect="dark"
                  :content="`${t('data_set.invalid_data_source')}: ${node.label}`"
                  placement="top"
                >
                  <span
                    :title="node.label"
                    class="label-tooltip ellipsis"
                    :class="data.type === 'Excel' && 'excel'"
                    ><template
                      v-for="(segment, index) in getHighlightSegments(node.label, dsName)"
                      :key="index"
                    >
                      <span v-if="segment.highlight" class="resource-tree-highlight">{{
                        segment.text
                      }}</span>
                      <template v-else>{{ segment.text }}</template>
                    </template></span
                  >
                </el-tooltip>
                <div class="icon-more" v-if="data.weight >= 7">
                  <handle-more
                    icon-size="24px"
                    @handle-command="cmd => handleDatasourceTree(cmd, data)"
                    :menu-list="datasetTypeList"
                    :icon-name="icon_add_outlined"
                    placement="bottom-start"
                    v-if="!data.leaf"
                  ></handle-more>
                  <el-icon
                    class="hover-icon"
                    @click.stop="handleEdit(data)"
                    v-else-if="data.type !== 'Excel'"
                  >
                    <icon name="icon_edit_outlined"><icon_edit_outlined class="svg-icon" /></icon>
                  </el-icon>
                  <handle-more
                    @handle-command="
                      cmd => operation(cmd, data, data.leaf ? 'datasource' : 'folder')
                    "
                    :menu-list="getMenuList(!['Excel'].includes(data.type) && data.leaf, data)"
                  ></handle-more>
                </div>
              </span>
            </template>
          </el-tree>
        </el-scrollbar>
      </div>
    </el-aside>

    <div
      class="datasource-content"
      :class="{
        auto: isIframe || isDataEaseBi,
        h100: isDataEaseBi || isIframe,
        'semantic-content': hasPhysicalTables && activeName === 'semantics'
      }"
    >
      <template v-if="!state.datasourceTree.length && mounted">
        <empty-background :description="t('data_source.no_data_source')" img-type="none">
          <el-button v-if="rootManage" @click="() => createDatasource()" type="primary">
            <template #icon>
              <Icon name="icon_add_outlined"><icon_add_outlined class="svg-icon" /></Icon>
            </template>
            {{ t('datasource.create') }}</el-button
          >
        </empty-background>
      </template>
      <template v-else-if="!!nodeInfo.id">
        <div class="datasource-info">
          <div class="info-method">
            <el-icon class="icon-border">
              <Icon :static-content="getDsIconType(nodeInfo.type)"
                ><component class="svg-icon" :is="iconDatasourceMap[nodeInfo.type]"></component
              ></Icon>
            </el-icon>
            <span :title="nodeInfo.name" class="name ellipsis">
              {{ nodeInfo.name }}
            </span>
            <el-divider style="margin: 0 12px" direction="vertical" />
            <span class="create-user">
              {{ t('visualization.create_by') }}:{{ nodeInfo.creator }}
            </span>
            <el-popover :offset="8" show-arrow placement="bottom" width="290" trigger="hover">
              <template #reference>
                <el-icon size="16px" class="create-user">
                  <Icon name="icon_info_outlined"><icon_info_outlined class="svg-icon" /></Icon>
                </el-icon>
              </template>
              <dataset-detail
                :create-time="infoList.createTime"
                :creator="infoList.creator"
              ></dataset-detail>
            </el-popover>
            <div class="right-btn flex-align-center">
              <el-button
                secondary
                @click="createDataset(null)"
                v-permission="['dataset']"
                v-if="nodeInfo.weight >= 2"
              >
                <template #icon>
                  <Icon name="icon_dataset_outlined"
                    ><icon_dataset_outlined class="svg-icon"
                  /></Icon>
                </template>
                {{ t('data_set.a_new_dataset') }}
              </el-button>
              <el-button
                v-if="nodeInfo.type !== 'Excel' && nodeInfo.weight >= 7"
                secondary
                v-loading="validateDsLoading"
                @click="validateDS"
              >
                {{ t('datasource.validate') }}</el-button
              >

              <template v-if="nodeInfo.type === 'Excel'">
                <el-upload
                  v-if="nodeInfo.weight >= 7"
                  action=""
                  :multiple="false"
                  ref="uploadAgain"
                  :show-file-list="false"
                  accept=".xls,.xlsx,.csv"
                  :on-change="onChange"
                  :http-request="() => uploadExcel(0)"
                  name="file"
                >
                  <template #trigger>
                    <el-button :loading="replaceLoading" class="replace-excel" type="primary">
                      <template #icon>
                        <Icon name="icon_edit_outlined"
                          ><icon_edit_outlined class="svg-icon"
                        /></Icon>
                      </template>
                      {{ t('data_source.replace_data') }}
                    </el-button>
                  </template>
                </el-upload>

                <el-upload
                  v-if="nodeInfo.weight >= 7"
                  action=""
                  :multiple="false"
                  ref="appendUpload"
                  class="append-upload"
                  :show-file-list="false"
                  accept=".xls,.xlsx,.csv"
                  :on-change="onChange"
                  :http-request="() => uploadExcel(1)"
                  name="file"
                >
                  <template #trigger>
                    <el-button :loading="addLoading" type="primary">
                      <template #icon>
                        <Icon name="icon_new-item_outlined"
                          ><icon_newItem_outlined class="svg-icon"
                        /></Icon>
                      </template>
                      {{ t('data_source.append_data') }}
                    </el-button>
                  </template>
                </el-upload>
              </template>
              <el-button v-else-if="nodeInfo.weight >= 7" @click="editDatasource()" type="primary">
                <template #icon>
                  <Icon name="icon_edit_outlined"><icon_edit_outlined class="svg-icon" /></Icon>
                </template>
                {{ t('chart.edit') }}
              </el-button>
            </div>
          </div>
          <div class="tab-border">
            <el-tabs v-model="activeName" @tab-change="handleClick">
              <el-tab-pane :label="t('datasource.config')" name="config"></el-tab-pane>
              <el-tab-pane :label="t('datasource.table')" name="table"></el-tab-pane>
              <el-tab-pane
                v-if="hasPhysicalTables"
                :label="t('datasourceMetadata.relations')"
                name="relations"
              />
              <el-tab-pane
                v-if="hasPhysicalTables"
                :label="t('datasourceMetadata.semantics')"
                name="semantics"
              />
            </el-tabs>
          </div>
        </div>
        <div v-if="activeName === 'table'" class="datasource-table">
          <div class="search-operate">
            <el-input
              ref="search"
              v-model="nickName"
              :placeholder="t('commons.search')"
              clearable
              @input="initSearch"
              style="width: 240px"
            >
              <template #prefix>
                <el-icon>
                  <Icon name="icon_search-outline_outlined"
                    ><icon_searchOutline_outlined class="svg-icon"
                  /></Icon>
                </el-icon>
              </template>
            </el-input>
          </div>
          <div class="info-table">
            <grid-table
              :pagination="state.paginationConfig"
              :table-data="pagingTable"
              :is-search="!!nickName.trim()"
              @size-change="handleSizeChange"
              @current-change="handleCurrentChange"
            >
              <el-table-column
                key="tableName"
                prop="tableName"
                show-overflow-tooltip
                :label="t('datasource.table_name')"
              />
              <el-table-column
                key="name"
                prop="name"
                show-overflow-tooltip
                :label="t('datasource.table_remarks')"
              />
              <el-table-column
                key="status"
                prop="status"
                v-if="nodeInfo.type.startsWith('API')"
                :label="t('data_source.latest_update_status')"
              >
                <template #default="scope">
                  <div class="flex-align-center">
                    <template v-if="scope.row.status === 'Completed'">
                      <el-icon style="margin-right: 8px">
                        <icon name="icon_succeed_filled"
                          ><icon_succeed_filled class="svg-icon"
                        /></icon>
                      </el-icon>
                      {{ t('dataset.completed') }}
                    </template>
                    <template v-if="scope.row.status === 'UnderExecution'">
                      {{ t('dataset.underway') }}
                    </template>
                    <template v-if="scope.row.status === 'Error' || scope.row.status === 'Warning'">
                      <el-icon style="margin-right: 8px">
                        <icon class="field-icon-red" name="icon_close_filled"
                          ><icon_close_filled class="svg-icon field-icon-red"
                        /></icon>
                      </el-icon>
                      {{ t('dataset.error') }}
                    </template>
                  </div>
                </template>
              </el-table-column>
              <el-table-column
                key="lastUpdateTime"
                prop="lastUpdateTime"
                v-if="
                  ['excel', 'api'].includes(nodeInfo.type.toLowerCase()) ||
                  nodeInfo.type.startsWith('API')
                "
                :label="t('data_source.latest_update_time')"
              >
                <template v-slot:default="scope">
                  <span>{{ timestampFormatDate(scope.row.lastUpdateTime) }}</span>
                </template>
              </el-table-column>
              <el-table-column
                key="__operation"
                :label="t('commons.operating')"
                fixed="right"
                width="108"
              >
                <template #default="scope">
                  <el-tooltip
                    v-if="nodeInfo.weight >= 2"
                    effect="dark"
                    :content="t('data_set.a_new_dataset')"
                    placement="top"
                  >
                    <el-button
                      @click.stop="createDataset(scope.row.tableName)"
                      text
                      v-permission="['dataset']"
                    >
                      <template #icon>
                        <Icon name="icon_dataset_outlined"
                          ><icon_dataset_outlined class="svg-icon"
                        /></Icon>
                      </template>
                    </el-button>
                  </el-tooltip>
                  <el-tooltip effect="dark" :content="t('visualization.details')" placement="top">
                    <el-button @click.stop="selectDataset(scope.row)" text>
                      <template #icon>
                        <Icon name="icon_describe_outlined"
                          ><icon_describe_outlined class="svg-icon"
                        /></Icon>
                      </template>
                    </el-button>
                  </el-tooltip>
                </template>
              </el-table-column>
            </grid-table>
          </div>
        </div>
        <DatasourceRelation
          v-else-if="hasPhysicalTables && activeName === 'relations'"
          :key="`relations-${nodeInfo.id}`"
          v-model:table-filter="relationTableFilter"
          :datasource-id="String(nodeInfo.id)"
          :datasource-name="nodeInfo.name"
          :can-manage="nodeInfo.weight >= 7"
        />
        <DatasourceSemantic
          v-else-if="hasPhysicalTables && activeName === 'semantics'"
          :key="`semantics-${nodeInfo.id}`"
          v-model:selected-table="semanticSelectedTable"
          :datasource-id="String(nodeInfo.id)"
          :datasource-name="nodeInfo.name"
          :can-manage="nodeInfo.weight >= 7"
          @show-relations="showTableRelations"
        />
        <template v-else>
          <BaseInfoContent v-slot="slotProps" :name="t('datasource.base_info')">
            <template v-if="slotProps.active">
              <el-row :gutter="24">
                <el-col :span="12">
                  <BaseInfoItem :label="t('data_source.data_source_name')">{{
                    nodeInfo.name
                  }}</BaseInfoItem>
                </el-col>
                <el-col :span="12">
                  <BaseInfoItem :label="t('datasource.type')">{{
                    typeMap[nodeInfo.type]
                  }}</BaseInfoItem>
                </el-col>
              </el-row>
              <el-row :gutter="24">
                <el-col v-if="nodeInfo.type === 'Excel'" :span="12">
                  <BaseInfoItem :label="t('data_source.document')">
                    <ExcelInfoBase :name="nodeInfo.fileName" :size="nodeInfo.size"></ExcelInfoBase>
                  </BaseInfoItem>
                </el-col>
                <el-col v-if="nodeInfo.type === 'ExcelRemote' && nodeInfo.configuration" :span="12">
                  <BaseInfoItem :label="t('datasource.remote_excel_url')">
                    {{ nodeInfo.configuration.url }}
                  </BaseInfoItem>
                </el-col>
                <el-col v-if="nodeInfo.type === 'ExcelRemote'" :span="12">
                  <BaseInfoItem :label="t('data_source.document')">
                    <ExcelInfoBase :name="nodeInfo.fileName" :size="nodeInfo.size"></ExcelInfoBase>
                  </BaseInfoItem>
                </el-col>
                <el-col v-if="!nodeInfo.type.startsWith('Excel')" :span="24">
                  <BaseInfoItem :label="t('common.description')">{{
                    nodeInfo.description || '-'
                  }}</BaseInfoItem>
                </el-col>
              </el-row>
              <template
                v-if="
                  nodeInfo.configuration &&
                  !['Excel', 'es'].includes(nodeInfo.type) &&
                  !nodeInfo.type.startsWith('API') &&
                  !nodeInfo.type.startsWith('Excel') &&
                  nodeInfo.weight >= 7
                "
              >
                <el-row
                  :gutter="24"
                  v-show="nodeInfo.configuration.urlType !== 'jdbcUrl' && nodeInfo.type !== 'h2'"
                >
                  <el-col :span="12">
                    <BaseInfoItem :label="t('datasource.host')">{{
                      nodeInfo.configuration.host
                    }}</BaseInfoItem>
                  </el-col>
                </el-row>
                <el-row
                  :gutter="24"
                  v-show="nodeInfo.configuration.urlType !== 'jdbcUrl' && nodeInfo.type !== 'h2'"
                >
                  <el-col :span="12">
                    <BaseInfoItem :label="t('datasource.port')">{{
                      nodeInfo.configuration.port
                    }}</BaseInfoItem>
                  </el-col>
                  <el-col :span="12">
                    <BaseInfoItem :label="t('datasource.data_base')">{{
                      nodeInfo.configuration.dataBase
                    }}</BaseInfoItem>
                  </el-col>
                </el-row>
                <el-row
                  :gutter="24"
                  v-show="nodeInfo.configuration.urlType !== 'jdbcUrl' && nodeInfo.type !== 'h2'"
                >
                  <el-col :span="12">
                    <BaseInfoItem :label="t('datasource.user_name')">{{
                      nodeInfo.configuration.username
                    }}</BaseInfoItem>
                  </el-col>
                  <el-col :span="12">
                    <BaseInfoItem :label="t('datasource.extra_params')">{{
                      nodeInfo.configuration.extraParams
                    }}</BaseInfoItem>
                  </el-col>
                </el-row>
                <el-row
                  :gutter="24"
                  v-show="nodeInfo.configuration.urlType === 'jdbcUrl' || nodeInfo.type === 'h2'"
                >
                  <el-col :span="12">
                    <BaseInfoItem :label="t('datasource.jdbcUrl')">{{
                      nodeInfo.configuration.jdbcUrl || nodeInfo.configuration.jdbc
                    }}</BaseInfoItem>
                  </el-col>
                </el-row>
                <el-row
                  :gutter="24"
                  v-show="nodeInfo.configuration.urlType === 'jdbcUrl' || nodeInfo.type === 'h2'"
                >
                  <el-col :span="12">
                    <BaseInfoItem :label="t('datasource.user_name')">{{
                      nodeInfo.configuration.username
                    }}</BaseInfoItem>
                  </el-col>
                </el-row>
                <el-row :gutter="24">
                  <span
                    v-if="
                      !['es', 'api'].includes(nodeInfo.type.toLowerCase()) &&
                      nodeInfo.configuration.urlType !== 'jdbcUrl'
                    "
                    class="de-expand"
                    @click="showSSH = !showSSH"
                    >{{ t('data_source.ssh_settings') }}
                    <el-icon>
                      <Icon
                        ><component
                          :is="showSSH ? icon_down_outlined : icon_down_outlined1"
                        ></component
                      ></Icon>
                    </el-icon>
                  </span>
                </el-row>
                <template v-if="showSSH">
                  <el-row :gutter="24" v-if="nodeInfo.configuration.useSSH">
                    <el-col :span="12">
                      <BaseInfoItem :label="t('data_source.host')">{{
                        nodeInfo.configuration.sshHost
                      }}</BaseInfoItem>
                    </el-col>
                    <el-col :span="12">
                      <BaseInfoItem :label="t('data_source.port')">{{
                        nodeInfo.configuration.sshPort
                      }}</BaseInfoItem>
                    </el-col>
                  </el-row>
                  <el-row :gutter="24" v-if="nodeInfo.configuration.useSSH">
                    <el-col :span="12">
                      <BaseInfoItem :label="t('datasource.user_name')">{{
                        nodeInfo.configuration.sshUserName
                      }}</BaseInfoItem>
                    </el-col>
                  </el-row>
                </template>
                <el-row :gutter="24">
                  <span
                    v-if="!['es', 'api'].includes(nodeInfo.type.toLowerCase())"
                    class="de-expand"
                    @click="showPriority = !showPriority"
                    >{{ t('datasource.priority') }}
                    <el-icon>
                      <Icon
                        ><component
                          :is="showPriority ? icon_down_outlined : icon_down_outlined1"
                        ></component
                      ></Icon>
                    </el-icon>
                  </span>
                </el-row>

                <template v-if="showPriority">
                  <el-row :gutter="24">
                    <el-col :span="12">
                      <BaseInfoItem :label="t('datasource.initial_pool_size')">{{
                        nodeInfo.configuration.initialPoolSize || 5
                      }}</BaseInfoItem>
                    </el-col>
                    <el-col :span="12">
                      <BaseInfoItem :label="t('datasource.min_pool_size')">{{
                        nodeInfo.configuration.minPoolSize || 5
                      }}</BaseInfoItem>
                    </el-col>
                  </el-row>
                  <el-row :gutter="24">
                    <el-col :span="12">
                      <BaseInfoItem :label="t('datasource.max_pool_size')">{{
                        nodeInfo.configuration.maxPoolSize || 100
                      }}</BaseInfoItem>
                    </el-col>
                    <el-col :span="12">
                      <BaseInfoItem
                        :value="nodeInfo.configuration.queryTimeout"
                        :label="t('datasource.query_timeout')"
                        >{{ nodeInfo.configuration.queryTimeout || '30'
                        }}{{ t('common.second') }}</BaseInfoItem
                      >
                    </el-col>
                  </el-row>
                </template>

                <!--    数据填报      -->
                <DatasourceDataFillingInfo v-if="appStore.getXpackValid" :nodeInfo="nodeInfo" />
              </template>
              <template v-if="['es'].includes(nodeInfo.type) && nodeInfo.weight >= 7">
                <el-row :gutter="24">
                  <el-col :span="12">
                    <BaseInfoItem :label="t('datasource.datasource_url')">{{
                      nodeInfo.configuration.url
                    }}</BaseInfoItem>
                  </el-col>
                </el-row>
              </template>
            </template>
          </BaseInfoContent>
          <BaseInfoContent
            v-if="nodeInfo.type.startsWith('API') && nodeInfo.weight >= 7"
            v-slot="slotProps"
            :name="t('datasource.data_table')"
          >
            <div class="api-card-content" v-if="slotProps.active && nodeInfo.apiConfiguration">
              <div v-for="api in nodeInfo.apiConfiguration" :key="api.id" class="api-card">
                <el-row>
                  <el-col :span="19">
                    <span class="name">
                      <span class="ellipsis" :title="api.name">{{ api.name }}</span>
                    </span>
                    <span v-if="api.status === 'Error'" class="de-tag error-color">{{
                      t('datasource.invalid')
                    }}</span>
                    <span v-if="api.status === 'Success'" class="de-tag success-color">{{
                      t('datasource.valid')
                    }}</span>
                  </el-col>
                  <el-col style="text-align: right" :span="5">
                    <el-button @click="updateApiTable(api)" text>
                      <template #icon>
                        <icon name="icon_replace_outlined"
                          ><icon_replace_outlined class="svg-icon"
                        /></icon>
                      </template>
                    </el-button>
                  </el-col>
                </el-row>
                <div>
                  {{ t('data_source.data_time') }} {{ timestampFormatDate(api['updateTime']) }}
                </div>

                <div class="req-title">
                  <span>{{ t('datasource.method') }}</span>
                  <span>{{ t('datasource.url') }}</span>
                </div>
                <div class="req-value">
                  <span>{{ api.method }}</span>
                  <el-tooltip effect="dark" :content="api.url" placement="top">
                    <span>{{ api.url }}</span>
                  </el-tooltip>
                </div>
              </div>
            </div>
            <el-button @click="updateApiDs" class="update-records" text>
              <template #icon>
                <icon name="icon_replace_outlined"><icon_replace_outlined class="svg-icon" /></icon>
              </template>
              {{ t('data_source.update_all') }}
            </el-button>
          </BaseInfoContent>
          <BaseInfoContent
            v-if="nodeInfo.type.startsWith('Excel')"
            v-slot="slotProps"
            :name="t('dataset.data_preview')"
            :time="nodeInfo.lastSyncTime"
            :showTime="nodeInfo.type === 'ExcelRemote'"
          >
            <template v-if="slotProps.active">
              <div class="excel-table">
                <SheetTabs
                  :active-tab="activeTab"
                  @tab-click="handleTabClick"
                  :tab-list="tabList"
                ></SheetTabs>
                <div class="sheet-table-content">
                  <el-auto-resizer>
                    <template #default="{ height, width }">
                      <el-table-v2
                        :columns="columns"
                        v-loading="dataPreviewLoading"
                        header-class="excel-header-cell"
                        :data="tabData"
                        :width="width"
                        :height="height"
                        fixed
                        ><template #empty>
                          <empty-background
                            :description="t('data_set.no_data')"
                            img-type="noneWhite"
                          /> </template
                      ></el-table-v2>
                    </template>
                  </el-auto-resizer>
                </div>
              </div>
            </template>
            <div class="update-actions">
              <el-button @click="getRecord" class="update-records" text>
                <template #icon>
                  <icon name="icon_describe_outlined"
                    ><icon_describe_outlined class="svg-icon"
                  /></icon>
                </template>
                {{ t('dataset.update_records') }}
              </el-button>
            </div>
          </BaseInfoContent>
          <BaseInfoContent
            v-if="
              (nodeInfo.type.startsWith('API') || nodeInfo.type === 'ExcelRemote') &&
              nodeInfo.weight >= 7
            "
            v-slot="slotProps"
            :name="t('dataset.update_setting')"
            :time="(nodeInfo.lastSyncTime as string)"
          >
            <template v-if="slotProps.active">
              <el-row :gutter="24">
                <el-col :span="12">
                  <BaseInfoItem :label="t('dataset.update_type')">
                    {{
                      nodeInfo.type === 'ExcelRemote'
                        ? nodeInfo.syncSetting.updateType === 'add_scope'
                          ? t('data_source.append_data')
                          : t('data_source.replace_data')
                        : t(`dataset.${nodeInfo.syncSetting.updateType}`)
                    }}
                  </BaseInfoItem>
                </el-col>
                <el-col :span="12">
                  <BaseInfoItem :label="t('dataset.execute_rate')">
                    <p
                      class="value"
                      :key="ele"
                      v-for="ele in formatSimpleCron(nodeInfo.syncSetting)"
                    >
                      {{ ele }}
                    </p>
                  </BaseInfoItem>
                </el-col>
              </el-row>
            </template>
            <div class="update-actions">
              <el-button
                v-if="nodeInfo.type === 'ExcelRemote'"
                @click="updateRemoteExcelDs"
                :loading="syncRemoteExcelDsLoading"
                class="update-records"
                text
              >
                <template #icon>
                  <icon name="icon_replace_outlined"
                    ><icon_replace_outlined class="svg-icon"
                  /></icon>
                </template>
                {{ t('datasource.execute_once') }}
              </el-button>
              <el-button
                v-if="nodeInfo.type.startsWith('API')"
                @click="getRecord"
                class="update-records"
                text
              >
                <template #icon>
                  <icon name="icon_describe_outlined"
                    ><icon_describe_outlined class="svg-icon"
                  /></icon>
                </template>
                {{ t('dataset.update_records') }}
              </el-button>
            </div>
          </BaseInfoContent>
        </template>
      </template>
      <template v-else-if="mounted">
        <empty-background
          :description="t('data_source.on_the_left')"
          img-type="select-left-resource"
        />
      </template>
    </div>
    <EditorDatasource @refresh="refresh" ref="datasourceEditor"></EditorDatasource>
    <ExcelAppend
      @refresh="refresh"
      @reupload="handleAppendReupload"
      ref="excelAppend"
    ></ExcelAppend>
    <el-dialog
      :title="t('common.detail')"
      v-model="userDrawer"
      class="ds-table-drawer"
      width="840px"
      top="60px"
    >
      <div style="overflow: hidden">
        <el-row :gutter="24">
          <el-col :span="12">
            <p class="table-name">
              {{ t('datasource.table_name') }}
            </p>
            <p :title="dsTableDetail.tableName" class="table-value">
              {{ dsTableDetail.tableName }}
            </p>
          </el-col>
          <el-col :span="12">
            <p class="table-name">
              {{ t('datasource.table_description') }}
            </p>
            <p :title="dsTableDetail.name" class="table-value">
              {{ dsTableDetail.name || '-' }}
            </p>
          </el-col>
        </el-row>
      </div>
      <el-scrollbar>
        <el-table
          v-loading="dsTableDataLoading"
          header-cell-class-name="header-cell"
          :data="state.dsTableData"
          stripe
          style="width: 100%"
        >
          <el-table-column prop="originName" :label="t('datasource.column_name')" />
          <el-table-column prop="type" :label="t('datasource.field_type')">
            <template #default="scope">
              <div class="flex-align-center icon">
                <el-icon>
                  <icon :class="`field-icon-${fieldType[scope.row.deType]}`"
                    ><component
                      class="svg-icon"
                      :class="`field-icon-${fieldType[scope.row.deType]}`"
                      :is="iconFieldMap[fieldType[scope.row.deType]]"
                    ></component
                  ></icon>
                </el-icon>
                {{
                  t(`dataset.${fieldType[scope.row.deType]}`) +
                  `${scope.row.deType === 3 ? '(' + t('dataset.float') + ')' : ''}`
                }}
              </div>
            </template>
          </el-table-column>
          <el-table-column
            prop="name"
            show-overflow-tooltip
            :label="t('datasource.field_description')"
          />
        </el-table>
      </el-scrollbar>
    </el-dialog>
    <creat-ds-group @finish="saveDsFolder" ref="creatDsFolder"></creat-ds-group>
    <el-drawer
      v-model="showRecord"
      :title="t('dataset.update_records')"
      :close-on-press-escape="false"
      :close-on-click-modal="false"
      modal-class="record-drawer"
      direction="rtl"
      size="840px"
    >
      <grid-table
        :pagination="recordState.paginationConfig"
        :table-data="recordData"
        @size-change="handleRecordSizeChange"
        @current-change="handleRecordCurrentChange"
      >
        <el-table-column :label="t('datasource.data_table')">
          <template #default="scope">
            <span>{{ scope.row.name || scope.row.tableName }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="triggerType" :label="t('datasource.sync_rate')">
          <template #default="scope">
            <div class="flex-align-center">
              <template v-if="nodeInfo.type === 'Excel'">
                {{ t('data_source.local_upload') }}
              </template>
              <template
                v-else-if="nodeInfo.type === 'ExcelRemote' && scope.row.triggerType === 'MANUAL'"
              >
                {{ t('datasource.execute_once') }}
              </template>
              <template v-else>
                <template v-if="scope.row.triggerType === 'CRON'">
                  {{ t('datasource.cron_config') }}
                </template>
                <template v-if="scope.row.triggerType === 'RIGHTNOW'">
                  {{ t('datasource.execute_once') }}
                </template>
                <template v-if="scope.row.triggerType === 'SIMPLE_CRON'">
                  {{ t('datasource.simple_cron') }}
                </template>
                <template v-if="scope.row.triggerType === 'MANUAL'">
                  {{ t('datasource.manual') }}
                </template>
              </template>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="startTime" :label="t('datasource.start_time')">
          <template v-slot:default="scope">
            <span>{{ timestampFormatDate(scope.row.startTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="endTime" :label="t('datasource.end_time')">
          <template v-slot:default="scope">
            <span>{{ timestampFormatDate(scope.row.endTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column :label="t('data_source.append_add_skip')">
          <template #default="scope">
            <span> {{ scope.row.insertedRows ?? 0 }} / {{ scope.row.updatedRows ?? 0 }} </span>
          </template>
        </el-table-column>
        <el-table-column prop="taskStatus" :label="t('data_source.update_result')">
          <template #default="scope">
            <div class="flex-align-center">
              <template v-if="scope.row.taskStatus === 'Completed'">
                <el-icon style="margin-right: 8px">
                  <icon name="icon_succeed_filled"><icon_succeed_filled class="svg-icon" /></icon>
                </el-icon>
                {{ t('dataset.completed') }}
              </template>
              <template v-if="scope.row.taskStatus === 'UnderExecution'">
                {{ t('dataset.underway') }}
              </template>

              <template
                v-if="scope.row.taskStatus === 'Error' || scope.row.taskStatus === 'Warning'"
              >
                <el-icon style="margin-right: 8px">
                  <icon class="field-icon-red" name="icon_close_filled"
                    ><icon_close_filled class="svg-icon field-icon-red"
                  /></icon>
                </el-icon>
                {{ t('dataset.error') }}
              </template>
              <el-icon class="record-info" @click="showRecordDetail(scope.row)">
                <icon name="icon-maybe_outlined"><iconMaybe_outlined class="svg-icon" /></icon>
              </el-icon>
            </div>
          </template>
        </el-table-column>
      </grid-table>
    </el-drawer>
    <el-dialog
      v-model="dialogRecordInfo"
      :close-on-press-escape="false"
      :close-on-click-modal="false"
      :title="
        recordDetail?.taskStatus === 'Error' || recordDetail?.taskStatus === 'Warning'
          ? t('data_source.failure_details')
          : t('data_source.update_details')
      "
      width="600px"
    >
      <div class="record-detail">
        <p class="record-task-line">
          {{ recordDetail?.name || recordDetail?.tableName }} ·
          {{ recordTriggerText(recordDetail?.triggerType) }}
        </p>
        <div
          class="record-notice"
          :class="
            recordDetail?.taskStatus === 'Error' || recordDetail?.taskStatus === 'Warning'
              ? 'error'
              : 'info'
          "
        >
          <component
            :is="
              recordDetail?.taskStatus === 'Error' || recordDetail?.taskStatus === 'Warning'
                ? icon_close_filled
                : icon_info_outlined
            "
            class="record-notice-icon"
          />
          <span>
            {{
              recordDetail?.taskStatus === 'Error' || recordDetail?.taskStatus === 'Warning'
                ? recordFailureText
                : t('data_source.append_detail_success')
            }}
          </span>
        </div>
        <table class="data-table record-detail-table">
          <thead>
            <tr>
              <th>{{ t('data_source.append_table') }}</th>
              <th>{{ t('data_source.append_check_result') }}</th>
              <th>{{ t('data_source.append_result_added') }}</th>
              <th>{{ t('data_source.append_result_updated') }}</th>
            </tr>
          </thead>
          <tbody>
            <tr>
              <td>{{ recordDetail?.name || recordDetail?.tableName }}</td>
              <td
                :class="{
                  'error-text':
                    recordDetail?.taskStatus === 'Error' || recordDetail?.taskStatus === 'Warning'
                }"
              >
                {{ recordResultText(recordDetail) }}
              </td>
              <td>{{ recordDetail?.insertedRows ?? 0 }}</td>
              <td>{{ recordDetail?.updatedRows ?? 0 }}</td>
            </tr>
          </tbody>
        </table>
        <div class="record-audit">
          <span
            >{{ t('datasource.start_time') }}：{{
              timestampFormatDate(recordDetail?.startTime)
            }}</span
          >
          <span v-if="recordDetail?.id">批次：{{ recordDetail.id }}</span>
        </div>
      </div>
      <template #footer>
        <span class="dialog-footer">
          <el-button secondary @click="dialogRecordInfo = false">
            {{ t('chart.close') }}
          </el-button>
        </span>
      </template>
    </el-dialog>
    <relationChart ref="relationChartRef"></relationChart>

    <DsCategoryHandler v-if="appStore.getXpackValid" @load-ds-plugin="loadDsPlugin" />
    <ResourceMoveDialog ref="moveDialog" @moved="listDs()" @refresh="listDs()" />
  </div>
</template>

<style lang="less" scoped>
@import '@/style/mixin.less';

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
.datasource-manage {
  display: flex;
  width: 100%;
  height: 100%;
  background: #fff;
  position: relative;

  .resource-area {
    position: relative;
    height: 100%;
    width: 279px;
    padding: 0;
    border-right: 1px solid #1f232926;
    overflow: visible;
    &.retract {
      display: none;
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
  }

  .update-policy {
    display: flex;
    align-items: center;
    gap: 16px;
    padding-top: 16px;
    margin-top: 16px;
    border-top: 1px solid #eff0f1;
    font-size: 13px;
    color: #646a73;
    flex-wrap: wrap;

    .view-mapping {
      padding: 0;
      font-size: 13px;
    }
  }

  .update-actions {
    position: absolute;
    top: 19px;
    right: 12px;
    display: flex;
    align-items: center;
    gap: 8px;
  }

  .update-records {
    margin: 0;
  }

  .update-info {
    display: inline-flex;
    height: 24px;
    padding: 1px 6px;
    align-items: center;
    border-radius: 2px;

    &.to-be-updated {
      background: rgba(31, 35, 41, 0.1);
      color: #646a73;
    }
    &.updating {
      color: var(--ed-color-primary-dark-2, #2b5fd9);
      background: var(--ed-color-primary-33, rgba(51, 112, 255, 0.2));
    }
    &.pause {
      background: rgba(31, 35, 41, 0.1);
      color: #646a73;
    }
    &.updated {
      color: #2ca91f;
      background: rgba(52, 199, 36, 0.2);
    }
  }

  .icon-border {
    font-size: 18px;
  }

  .excel-table {
    margin-top: 16px;

    .sheet-table-content {
      height: 400px;
    }
  }

  .api-card-content {
    display: flex;
    flex-wrap: wrap;
    margin-top: 16px;
    margin-left: -16px;
  }

  .api-card {
    width: calc(50% - 16px);
    height: 140px;
    border-radius: 6px;
    border: 1px solid var(--deCardStrokeColor, #dee0e3);
    border-radius: 6px;
    margin: 0 0 16px 16px;
    padding: 16px;
    font-family: var(--de-custom_font, 'PingFang');
    .name {
      font-size: 16px;
      font-weight: 500;
      margin-right: 8px;
      max-width: 70%;
      display: inline-flex;
    }
    .req-title,
    .req-value {
      display: flex;
      font-size: 14px;
      font-weight: 400;
      :nth-child(1) {
        width: 110px;
      }

      :nth-child(2) {
        margin-left: 24px;
        max-width: calc(100% - 124px);
        overflow: hidden;
        text-overflow: ellipsis;
        white-space: nowrap;
      }
    }
    .req-title {
      color: var(--deTextSecondary, #646a73);
      margin: 16px 0 4px 0;
    }
    .req-value {
      color: var(--deTextPrimary, #1f2329);
    }
    .de-copy-icon {
      cursor: pointer;
      margin-right: 20px;
      color: var(--deTextSecondary, #646a73);
    }
    .de-delete-icon:not(.not-allow) {
      cursor: pointer;
      &:hover {
        color: var(--deDanger, #f54a45);
      }
    }
    .de-tag {
      display: inline-flex;
      justify-content: center;
      align-items: center;
      border-radius: 2px;
      padding: 1px 6px;
      height: 24px;
      font-size: 14px;
    }

    .error-color {
      color: #646a73;
      background-color: rgba(31, 35, 41, 10%);
    }
    .success-color {
      color: green;
      background-color: rgba(52, 199, 36, 20%);
    }
  }

  .de-expand {
    font-family: var(--de-custom_font, 'PingFang');
    font-size: 14px;
    font-weight: 400;
    line-height: 22px;
    color: var(--ed-color-primary);
    cursor: pointer;
    margin-top: 16px;
    display: inline-flex;
    align-items: center;

    .ed-icon {
      margin-left: 4px;
    }
  }

  .datasource-height,
  .datasource-content {
    height: calc(100vh - 56px);
    overflow: auto;
    position: relative;
    &.h100 {
      .datasource-table {
        height: calc(100% - 140px);
      }
    }
  }

  .datasource-list {
    width: 279px;
    padding: 16px 8px;
  }

  .datasource-content {
    background: #f5f6f7;
    overflow-y: auto;
    &.auto {
      height: auto;
    }
  }

  .m24 {
    margin: 24px 0;
  }

  .w100 {
    width: 100%;
  }

  .datasource-content {
    flex: 1;
    position: relative;

    &.semantic-content {
      display: flex;
      height: calc(100dvh - 56px);
      flex-direction: column;
      overflow: hidden;

      .datasource-info {
        flex-shrink: 0;
      }
    }

    .datasource-info {
      background: #fff;
      padding: 0 24px;
      padding-top: 12px;
      height: 90px;
      position: sticky;
      top: 0;
      z-index: 6;
      .info-method {
        width: 100%;
        display: flex;
        align-items: center;
        font-family: var(--de-custom_font, 'PingFang');
        font-size: 16px;
        font-weight: 500;
        height: 32px;

        .ed-icon {
          font-size: 24px;
        }

        .name {
          margin-left: 8px;
          max-width: 400px;
        }

        .create-user {
          font-size: 14px;
          font-weight: 400;
          line-height: 22px;
          color: #646a73;
          margin-right: 4px;
        }

        .mr8 {
          margin-left: 8px;
        }

        .right-btn {
          margin-left: auto;
          .replace-excel {
            margin: 0 12px;
          }
        }
      }
      .tab-border {
        .border-bottom-tab(24px);
        :deep(.ed-tabs__item) {
          font-size: 14px;
        }
        :deep(.ed-tabs__nav-wrap::after) {
          border-color: rgba(31, 35, 41, 0.15);
        }
        margin-left: 0;
      }
    }

    .datasource-table {
      padding: 24px;
      margin: 24px;
      background: #fff;
      border-radius: 6px;
      height: calc(100vh - 200px);

      .search-operate {
        width: 280px;
        margin-bottom: 16px;
      }
    }

    .info-table {
      height: calc(100% - 49px);
    }
  }
}

.custom-tree {
  height: calc(100vh - 148px);
  padding: 0 8px;
}

.custom-tree-node {
  width: calc(100% - 34px);
  display: flex;
  align-items: center;
  box-sizing: content-box;
  padding-right: 4px;

  .label-tooltip {
    width: calc(100% - 40px);
    margin-left: 8.75px;
    position: absolute;
    top: 50%;
    transform: translateY(-50%);
    left: 18px;
  }

  .icon-more {
    margin-left: auto;
    opacity: 0;
  }

  &:hover {
    .label-tooltip {
      width: calc(100% - 78px);

      &.excel {
        width: calc(100% - 54px);
      }
    }

    .icon-more {
      opacity: 1;
    }
  }
}
.node-disabled-custom {
  color: rgba(187, 191, 196, 1);
  cursor: not-allowed;
}
</style>
<style lang="less">
.record-drawer {
  .ed-drawer__body {
    padding: 24px;
  }

  .flex-align-center {
    .ed-icon {
      margin: 0 4px;
    }

    .error-info,
    .record-info {
      cursor: pointer;
    }
  }
}

.record-detail {
  font-size: 14px;
  line-height: 22px;

  .record-task-line {
    margin-bottom: 16px;
    color: #646a73;
    font-size: 13px;
  }

  .record-notice {
    display: flex;
    align-items: flex-start;
    gap: 8px;
    padding: 12px 14px;
    border-radius: 4px;
    line-height: 22px;
    font-size: 13px;
    margin-bottom: 16px;

    .record-notice-icon {
      display: block;
      width: 16px;
      height: 16px;
      margin-top: 2px;
      flex-shrink: 0;
    }

    &.info {
      background: #f0f5ff;
      color: #526681;
    }

    &.error {
      background: #fff1f0;
      color: #a83630;
    }
  }

  .record-detail-table {
    border-collapse: separate;
    border-spacing: 0;
    width: 100%;
    font-size: 13px;
    text-align: left;
    margin-bottom: 16px;

    th {
      background: #f5f6f7;
      color: #646a73;
      font-weight: 400;
      padding: 10px 12px;
      border-bottom: 1px solid #dee0e3;
    }

    td {
      padding: 10px 12px;
      border-bottom: 1px solid #dee0e3;
    }
  }

  .record-audit {
    display: flex;
    flex-direction: column;
    gap: 4px;
    margin-top: 16px;
    color: #8f959e;
    font-size: 11px;
  }
}
.ds-table-drawer {
  max-height: calc(100% - 120px);
  display: flex;
  flex-direction: column;

  .ed-dialog__body {
    overflow-y: auto;
  }

  .table-value,
  .table-name {
    font-family: var(--de-custom_font, 'PingFang');
    font-size: 14px;
    font-weight: 400;
    margin: 0;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    width: 100%;
  }

  .table-name {
    color: var(--deTextSecondary, #646a73);
  }

  .table-value {
    margin: 4px 0 24px 0;
    color: var(--deTextPrimary, #1f2329);
  }
}
</style>
