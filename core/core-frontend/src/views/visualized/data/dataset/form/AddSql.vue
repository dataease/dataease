<script lang="tsx" setup>
import icon_sql_preferences_outlined from '@/assets/svg/icon_sql_preferences_outlined.svg'
import icon_sql_admin_outlined from '@/assets/svg/icon_sql_admin_outlined.svg'
import icon_play_outlined from '@/assets/svg/icon_play_outlined.svg'
import icon_close_outlined from '@/assets/svg/icon_close_outlined.svg'
import icon_right_outlined from '@/assets/svg/icon_right_outlined.svg'
import icon_left_outlined from '@/assets/svg/icon_left_outlined.svg'
import referenceTable from '@/assets/svg/reference-table.svg'
import icon_searchOutline_outlined from '@/assets/svg/icon_search-outline_outlined.svg'
import icon_form_outlined from '@/assets/svg/icon_form_outlined.svg'
import icon_copy_outlined from '@/assets/svg/icon_copy_outlined.svg'
import icon_info_colorful from '@/assets/svg/icon_info_colorful.svg'
import icon_playRound_outlined from '@/assets/svg/icon_play-round_outlined.svg'
import { useUserStoreWithOut } from '@/store/modules/user'
import { authoringSqlQuestion } from '@/views/common/ai-visualization/datasetHandoff'
import type { AiSqlPreview } from '@/api/aiConversation'
import { isRequestError, type ErrorBody } from '@/config/axios/error'
import { presentError } from '@/config/axios/errorPresenter'
import { uuid } from 'vue-uuid'
import { searchVariableApi } from '@/api/variable'
import {
  ref,
  reactive,
  onMounted,
  PropType,
  toRefs,
  watch,
  onBeforeUnmount,
  shallowRef,
  computed,
  inject,
  h,
  Ref
} from 'vue'
import { debounce } from 'lodash-es'
import { onBeforeRouteLeave } from 'vue-router_2'
import { useI18n } from '@/hooks/web/useI18n'
import { Base64 } from 'js-base64'
import useClipboard from 'vue-clipboard3'
import { ElMessage, ElMessageBox, ElIcon } from 'element-plus-secondary'
import { Icon } from '@/components/icon-custom'
import { getTableField } from '@/api/dataset'
import CodeMirror from './CodeMirror.vue'
import DatasetEditorAssistant from './DatasetEditorAssistant.vue'
import type { Field, DataSource } from './util'
import { getDatasourceList, getTables, getPreviewSql } from '@/api/dataset'
import GridTable from '@/components/grid-table/src/GridTable.vue'
import { EmptyBackground } from '@/components/empty-background'
import { timestampFormatDate, defaultValueScopeList, fieldOptions } from './util'
import { fieldType } from '@/utils/attr'
import { removeSqlComments } from '@/utils/sqlUtil'
import { iconFieldMap } from '@/components/icon-group/field-list'
import { isDesktop } from '@/utils/ModelUtil'
import field_text from '@/assets/svg/field_text.svg'
import field_value from '@/assets/svg/field_value.svg'
import field_time from '@/assets/svg/field_time.svg'
export interface SqlNode {
  sql: string
  tableName: string
  datasourceId: string
  id: string
  changeFlag?: boolean
  variables?: Array<{
    variableName: string
    defaultValue: string
    defaultValueScope: string
  }>
  sqlVariableDetails?: string
}

const props = defineProps({
  sqlNode: {
    type: Object as PropType<SqlNode>,
    default: () => ({})
  }
})

const handoffQuestion = inject(authoringSqlQuestion, undefined)
const { sqlNode } = toRefs(props)
const { toClipboard } = useClipboard()
const { t } = useI18n()
const activeName = ref('')
const myCm = ref()
const codeCom = ref()
const assistantWidth = ref(420)
const assistantHost = ref<HTMLDivElement>()
const draftRevision = ref(0)
const targetRevision = ref(0)
const readDraft = (): string => codeCom.value.state.doc.toString()
const replaceDraft = (query: string) => {
  codeCom.value.dispatch({
    changes: { from: 0, to: codeCom.value.state.doc.length, insert: query }
  })
}
const onDraftChange = () => {
  changeFlagCode.value = true
  draftRevision.value++
  invalidateDraftPreview()
}
const dialogTitle = t('sql_variable.variable_mgm') + ' '
const tabActive = ref('result')
const searchTable = ref('')
const showVariableMgm = ref(false)
const dsLoading = ref(false)
const loading = ref(false)
const LeftWidth = ref(240)
const showLeft = ref(true)
const editorName = ref()
const state = reactive({
  plxTableData: [],
  variables: [],
  fields: [],
  sqlData: [],
  variablesTmp: [],
  dataSourceList: [],
  table: {
    name: '',
    id: ''
  },
  param: {
    tableId: 0
  }
})

const datasourceTableData = shallowRef([])
const isCross = inject<Ref<boolean>>('isCross')
const singleValData = inject<Ref>('singleVal')
const currentDsId = inject<Ref>('currentDsId')

const paginationConfig = reactive({
  currentPage: 1,
  pageSize: 10,
  total: 0
})

const generateColumns = (arr: Field[]) =>
  arr.map(ele => ({
    key: ele.originName,
    deType: ele.deType,
    dataKey: ele.originName,
    title: ele.originName,
    width: 170,
    headerCellRenderer: ({ column }) => (
      <div class="flex-align-center">
        <ElIcon style={{ marginRight: '6px' }}>
          <Icon>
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

const referenceSetting = () => {
  if (!validateVariableNames()) {
    return
  }
  showVariableMgm.value = true
  parseVariable()
}
const fieldFormList = ref([])

const builtInList = ref([
  {
    id: 'sysParams.userId',
    name: t('common.account')
  },
  {
    id: 'sysParams.userName',
    name: t('datasource.user_name')
  },
  {
    id: 'sysParams.userEmail',
    name: t('commons.email')
  },
  {
    id: 'sysParams.userPhone',
    name: t('auth.sysParams_type.user_phone')
  },
  {
    id: 'sysParams.orgName',
    name: t('auth.sysParams_type.org_name')
  }
])

const iconName = type => {
  if (type === 'text') {
    return field_text
  }
  if (type === 'num') {
    return field_value
  }
  if (type === 'time') {
    return field_time
  }
}

const iconClassName = type => {
  if (type === 'text') {
    return 'field-icon-text'
  }
  if (type === 'num') {
    return 'field-icon-value'
  }
  if (type === 'time') {
    return 'field-icon-time'
  }
}

const fieldFormListComputed = computed(() => {
  return fieldFormList.value.filter(ele =>
    ele.name.toLowerCase().includes(searchField.value.toLowerCase())
  )
})
const desktop = isDesktop()
const showSysParams = ref(false)
const searchField = ref('')
const sysParams = () => {
  showSysParams.value = true
  handleSearchVariableApi()
}

const insertFieldToCodeMirror = (value: string) => {
  codeCom.value.dispatch({
    changes: { from: codeCom.value.viewState.state.selection.ranges[0].from, insert: value },
    selection: { anchor: codeCom.value.viewState.state.selection.ranges[0].from }
  })
}

const setNameIdTrans = (from, to, originName, name2Auto?: string[]) => {
  let name2Id = originName
  const ids = [...builtInList.value, ...fieldFormList.value].map(item => item.id)
  const names = [...builtInList.value, ...fieldFormList.value].map(item => item.name)
  const nameIdMap = [...builtInList.value, ...fieldFormList.value].reduce((pre, next) => {
    pre[next[from]] = next[to]
    return pre
  }, {})
  const on = originName.match(/\$f2cde\[(.+?)\]/g)
  if (on) {
    on.forEach(itm => {
      const ele = itm.slice(7, -1)
      if (name2Auto) {
        name2Auto.push(nameIdMap[ele])
      }
      if (from === 'id' && ids.includes(ele)) {
        name2Id = name2Id.replace(`$f2cde[${ele}]`, `$f2cde[${nameIdMap[ele]}]`)
      }
      if (from === 'name' && names.includes(ele)) {
        name2Id = name2Id.replace(`$f2cde[${ele}]`, `$f2cde[${nameIdMap[ele]}]`)
      }
    })
  }
  return name2Id
}
const showSystemParams = ref(false)
let variableRequest = 0
const handleSearchVariableApi = async () => {
  const request = ++variableRequest
  try {
    const res = await searchVariableApi({})
    if (request !== variableRequest) return
    fieldFormList.value = res?.data || []
    showSystemParams.value = true
  } catch {
    if (request !== variableRequest) return
    fieldFormList.value = []
    showSystemParams.value = showSysParams.value = false
  }
}
const user = useUserStoreWithOut()
watch(
  () => [user.uid, user.oid, user.proxyInfo?.proxyOid],
  () => {
    fieldFormList.value = []
    showSystemParams.value = showSysParams.value = false
    if (!desktop) void handleSearchVariableApi()
  },
  { flush: 'sync' }
)
const systemVariables = computed(() => {
  const variables =
    !desktop && showSystemParams.value ? [...builtInList.value, ...fieldFormList.value] : []
  return {
    names: variables.map(variable => variable.name),
    ids: Object.fromEntries(
      variables.filter(({ id }) => id != null).map(({ name, id }) => [name, String(id)])
    )
  }
})
onMounted(async () => {
  window.addEventListener('beforeunload', handleBeforeUnload)
  dsChange(sqlNode.value.datasourceId)
  if (!desktop) await handleSearchVariableApi()
  if (!myCm.value) return
  codeCom.value = myCm.value.codeComInit(
    setNameIdTrans('id', 'name', Base64.decode(sqlNode.value.sql)),
    true
  )
})

onBeforeUnmount(() => {
  disposed = true
  window.removeEventListener('beforeunload', handleBeforeUnload)
  codeCom.value?.destroy()
})

const tableTreeData = shallowRef([])
const tableTreeProps = {
  children: 'children',
  label: 'label',
  isLeaf: data => data.nodeType === 'field'
}

const buildTableTreeData = () =>
  datasourceTableData.value.map(table => ({
    ...table,
    key: table.tableName,
    label: table.tableName,
    nodeType: 'table'
  }))

const syncTableTreeData = () => {
  tableTreeData.value = buildTableTreeData()
}

watch(datasourceTableData, syncTableTreeData, { immediate: true })

const loadTableFields = (node, resolve) => {
  const table = node.data
  if (!table?.tableName) {
    // 懒加载树挂载时以根节点调用 load 且不读取 data，搜索无结果后重新挂载需在此返回表列表
    resolve(node.level === 0 ? buildTableTreeData() : [])
    return
  }
  getTableField({
    datasourceId: table.datasourceId,
    info: JSON.stringify({ table: table.tableName, sql: '' }),
    tableName: table.tableName,
    type: 'db',
    isCross: isCross.value
  })
    .then(res => {
      const fields = (res as unknown as Field[]) || []
      resolve(
        fields.map(field => ({
          key: `${table.tableName}.${field.originName}`,
          label: field.originName,
          nodeType: 'field',
          field
        }))
      )
    })
    .catch(() => resolve([]))
}

const handleTableTreeNodeClick = data => {
  if (data.nodeType === 'table') {
    activeName.value = data.tableName
  }
}

// 复制提示的 reference 只在 hover 时参与布局，鼠标移出节点时主动关闭，
// 并在关闭动画期间保持图标可见，避免 tooltip 被重新定位到页面左上角。
// 滚动时可能同时存在多个正在关闭的提示，需要按节点分别保留图标可见状态。
const copyTipOpenKeys = ref(new Set<string>())
const copyTooltipRefs = new Map<string, { hide: () => void }>()

const setCopyTooltipRef = (key: string) => (instance: { hide: () => void } | null) => {
  if (instance) {
    copyTooltipRefs.set(key, instance)
  } else {
    copyTooltipRefs.delete(key)
  }
}

const openCopyTip = (key: string) => {
  copyTipOpenKeys.value.add(key)
}

const closeCopyTip = (key: string) => {
  copyTipOpenKeys.value.delete(key)
}

const hideCopyTooltip = (key: string) => {
  copyTooltipRefs.get(key)?.hide()
}

const selectedDatasource = computed(() => {
  const pending: DataSource[] = [...state.dataSourceList]
  while (pending.length) {
    const item = pending.pop()!
    if (String(item.id) === String(sqlNode.value.datasourceId)) return item
    if (item.children) pending.push(...item.children)
  }
  return undefined
})
const resourceLabel = computed(() => selectedDatasource.value?.name ?? '')
const dialect = computed(() => (isCross.value ? 'calcite' : selectedDatasource.value?.type))
const getDatasource = () => {
  getDatasourceList().then(res => {
    const _list = (res as unknown as DataSource[]) || []
    if (_list && _list.length > 0 && _list[0].id === '0') {
      state.dataSourceList = _list[0].children
    } else {
      state.dataSourceList = _list
    }
  })
}
const dragHeight = ref(260)

const mousedownDragH = () => {
  document.querySelector('.sql-eidtor').addEventListener('mousemove', calculateHeight)
}

const calculateHeight = (e: MouseEvent) => {
  if (e.pageY - 164 < 64) {
    dragHeight.value = 64
    return
  }
  if (e.pageY - 164 > document.documentElement.clientHeight - 200) {
    dragHeight.value = document.documentElement.clientHeight - 200
    return
  }
  dragHeight.value = e.pageY - 164
}

const calculateWidth = (e: MouseEvent) => {
  if (e.pageX < 240) {
    LeftWidth.value = 240
    return
  }
  if (e.pageX > 400) {
    LeftWidth.value = 400
    return
  }
  LeftWidth.value = e.pageX
}

const insertParamToCodeMirror = (value: string) => {
  codeCom.value.dispatch({
    changes: { from: 0, to: codeCom.value.state.doc.toString().length, insert: '' }
  })
  codeCom.value.dispatch({
    changes: { from: codeCom.value.viewState.state.selection.ranges[0].from, insert: value },
    selection: { anchor: codeCom.value.viewState.state.selection.ranges[0].from }
  })
}

watch(
  () => sqlNode.value.datasourceId,
  val => {
    dsChange(val)
  }
)

watch(
  () => sqlNode.value.id,
  () => {
    state.variables = sqlNode.value.variables
    if (codeCom.value) {
      insertParamToCodeMirror(setNameIdTrans('id', 'name', Base64.decode(sqlNode.value.sql)))
    }
  },
  {
    immediate: true
  }
)

const treeProps = ref({
  children: 'children',
  label: 'name',
  disabled: data => {
    return !!currentDsId?.value && singleValData?.value && data.id !== currentDsId?.value
  }
})

getDatasource()

const emits = defineEmits(['close', 'save'])

let changeFlag = false
const changeFlagCode = ref(false)
const saving = ref(false)
let disposed = false
let sql = ''
const setFlag = () => {
  changeFlag = true
  changeFlagCode.value = true
}

const handleBeforeUnload = (event: BeforeUnloadEvent) => {
  if (!saving.value) return
  event.preventDefault()
  event.returnValue = ''
}

const confirmClose = async (): Promise<boolean> => {
  try {
    await ElMessageBox.confirm(t('data_set.saving_close_confirm'), {
      confirmButtonText: t('dataset.confirm'),
      cancelButtonText: t('common.cancel'),
      confirmButtonType: 'primary',
      type: 'warning',
      autofocus: false,
      showClose: false
    })
    return true
  } catch {
    return false
  }
}

onBeforeRouteLeave(async () => {
  if (!saving.value) return true
  if (!(await confirmClose())) return false
  close()
  return true
})

const save = () => {
  if (saving.value) return
  if (
    handoffQuestion &&
    (latestPreview.value?.outcome !== 'SUCCESS' ||
      latestPreview.value.revision !== draftRevision.value ||
      latestPreview.value.resourceId !== String(sqlNode.value.datasourceId) ||
      latestPreview.value.isCross !== Boolean(isCross.value))
  ) {
    ElMessage.info(t('ai_authoring.run_sql_first'))
    return
  }
  if (!sqlNode.value.tableName.trim()) {
    ElMessage.error(t('data_set.cannot_be_empty'))
    return
  }

  if (!validateVariableNames()) {
    return
  }
  parseVariable()
  const executedSql = setNameIdTrans('name', 'id', codeCom.value.state.doc.toString())
  sqlNode.value.changeFlag = true
  if (!executedSql.trim()) {
    ElMessage.error(t('data_set.cannot_be_empty_de'))
    return
  }
  sqlNode.value.sql = Base64.encode(executedSql)
  saving.value = true
  emits(
    'save',
    {
      ...sqlNode.value,
      sql: Base64.encode(executedSql),
      sqlVariableDetails: JSON.stringify(state.variables)
    },
    (success = true) => {
      saving.value = false
      if (!success) return
      sql = executedSql
      changeFlag = false
      if (!disposed) ElMessage.success(t('common.save_success'))
    }
  )
}

const close = () => {
  searchTable.value = ''
  invalidatePreview()
  if (codeCom.value) {
    insertParamToCodeMirror(setNameIdTrans('id', 'name', Base64.decode(sqlNode.value.sql)))
  }
  emits('close')
}

const handleClose = () => {
  if (saving.value) {
    confirmClose().then(confirmed => {
      if (!confirmed) return
      close()
      changeFlag = false
      changeFlagCode.value = false
    })
    return
  }
  let sqlNew = setNameIdTrans('name', 'id', codeCom.value.state.doc.toString())

  if (changeFlag || sql !== sqlNew || !sqlNew.trim()) {
    ElMessageBox.confirm(t('chart.tips'), {
      confirmButtonType: 'primary',
      tip: t('data_set.sure_to_exit'),
      type: 'warning',
      autofocus: false,
      showClose: false
    }).then(() => {
      close()
      changeFlag = false
      changeFlagCode.value = false
    })
  } else {
    close()
    changeFlagCode.value = false
  }
}

const dataPreviewLoading = ref(false)
const latestPreview = shallowRef<
  AiSqlPreview & { sql: string; executedSql: string; sourceLabel: string }
>()
let previewSequence = 0
let feedbackGeneration = 0
const previewStale = ref(false)
const forgetFeedback = () => {
  feedbackGeneration++
  latestPreview.value = undefined
}
const invalidatePreview = () => {
  previewSequence++
  dataPreviewLoading.value = false
  previewStale.value = false
  state.plxTableData = []
  state.fields = []
}
const invalidateDraftPreview = () => {
  const wasRunning = dataPreviewLoading.value
  previewSequence++
  dataPreviewLoading.value = false
  if (state.fields.length) previewStale.value = true
  if (wasRunning) ElMessage.info(t('deDataset.preview_discarded_after_edit'))
}
watch(
  () => [sqlNode.value.datasourceId, isCross.value],
  () => {
    targetRevision.value++
    invalidatePreview()
  },
  { flush: 'sync' }
)
watch(
  () => [sqlNode.value.id, user.uid, user.oid, user.proxyInfo?.proxyOid],
  () => {
    invalidatePreview()
    forgetFeedback()
  },
  { flush: 'sync' }
)
onBeforeUnmount(invalidatePreview)

const getSQLPreview = async () => {
  const sql = readDraft()
  if (!sql.trim()) {
    ElMessage.error(t('data_set.cannot_be_empty_de'))
    return
  }
  if (!validateVariableNames()) return
  parseVariable()
  const generation = feedbackGeneration
  const sequence = ++previewSequence
  const snapshot = {
    sql,
    executedSql: setNameIdTrans('name', 'id', sql),
    runId: uuid.v4(),
    sourceLabel: resourceLabel.value,
    revision: draftRevision.value,
    resourceId: String(sqlNode.value.datasourceId ?? ''),
    isCross: Boolean(isCross.value)
  }
  latestPreview.value = undefined
  dataPreviewLoading.value = true
  try {
    const res = await getPreviewSql({
      isCross: snapshot.isCross,
      sql: Base64.encode(snapshot.executedSql),
      datasourceId: snapshot.resourceId,
      sqlVariableDetails: JSON.stringify(state.variables),
      draftRevision: snapshot.revision,
      previewRunId: snapshot.runId
    })
    if (sequence !== previewSequence) return
    state.plxTableData = res.data.data
    state.fields = generateColumns(res.data.fields)
    previewStale.value = false
    if (generation === feedbackGeneration) {
      latestPreview.value = { ...snapshot, outcome: 'SUCCESS', evidence: res.previewEvidence }
    }
  } catch (error) {
    if (sequence !== previewSequence) return
    presentError(error)
    if (generation !== feedbackGeneration) return
    const details = isRequestError(error)
      ? (error.response?.data as ErrorBody | undefined)?.data
      : undefined
    const token =
      details && typeof details === 'object' && 'previewEvidence' in details
        ? details.previewEvidence
        : undefined
    latestPreview.value = {
      ...snapshot,
      outcome: 'FAILED',
      evidence: typeof token === 'string' ? token : undefined
    }
  } finally {
    if (sequence === previewSequence) dataPreviewLoading.value = false
  }
}

let tableList = []
watch(searchTable, val => {
  datasourceTableData.value = tableList.filter(ele =>
    ele.tableName.toLowerCase().includes(val.toLowerCase())
  )
})

const getIconName = (type: string) => {
  if (
    ['DATETIME-YEAR', 'DATETIME-YEAR-MONTH', 'DATETIME', 'DATETIME-YEAR-MONTH-DAY'].includes(type)
  ) {
    return 'time'
  }

  if (type === 'TEXT') {
    return 'text'
  }

  if (['LONG', 'DOUBLE'].includes(type)) {
    return 'value'
  }
}

const formatter = (_, __, cellValue) => {
  return cellValue ? `${cellValue} ${t(`commons.millisecond`)}` : '-'
}

const handleShowLeft = () => {
  showLeft.value = !showLeft.value
  LeftWidth.value = showLeft.value ? 240 : 0
}

const dsChange = debounce((val: string) => {
  dsLoading.value = true
  getTables({ datasourceId: val })
    .then(res => {
      tableList = res || []
      datasourceTableData.value = [...tableList]
    })
    .finally(() => {
      dsLoading.value = false
    })
}, 300)

const handleDsChange = () => {
  setFlag()
  dsChange()
}

const copyInfo = async (value: string) => {
  try {
    await toClipboard(value)
    ElMessage.success(t('data_set.copied_successfully'))
  } catch (e) {
    ElMessage.warning(t('data_set.not_support_copying'), e)
  }
}

const mouseupDrag = () => {
  const dom = document.querySelector('.sql-eidtor')
  dom.removeEventListener('mousemove', calculateWidth)
  dom.removeEventListener('mousemove', calculateHeight)
}

const validateVariableNames = () => {
  const sql = removeSqlComments(codeCom.value.state.doc.toString())
  const hasEmptyVariable = /\$\{\s*}/.test(sql)
  const hasEmptyDeParamVariable = /\$DE_PARAM\{[\s\S]*?\$\[\s*][\s\S]*?\}/.test(sql)
  if (hasEmptyVariable || hasEmptyDeParamVariable) {
    ElMessage.error(t('sql_variable.variable_name_empty'))
    return false
  }
  return true
}

const parseVariable = () => {
  state.variablesTmp = []
  const sql = removeSqlComments(codeCom.value.state.doc.toString())
  const variableReg = new RegExp('\\$DE_PARAM{(.*?)}', 'gim')
  const variableMatch = sql.match(variableReg)
  if (variableMatch !== null) {
    const names = []
    const reg = new RegExp('\\$\\[[^\\]]+\\]', 'gim')
    for (let index = 0; index < variableMatch.length; index++) {
      let sqlItem = variableMatch[index].substring(10, variableMatch[index].length - 1)
      const match = sqlItem.match(reg)
      if (match !== null) {
        for (let matchIndex = 0; matchIndex < match.length; matchIndex++) {
          let name = match[matchIndex].substring(2, match[matchIndex].length - 1)
          if (names.indexOf(name) < 0) {
            names.push(name)
            let obj = undefined
            for (let i = 0; i < state.variables?.length; i++) {
              if (state.variables[i].variableName === name) {
                obj = state.variables[i]
                if (!obj.hasOwnProperty('defaultValueScope')) {
                  obj.defaultValueScope = 'EDIT'
                }
              }
            }
            if (obj === undefined) {
              obj = {
                variableName: name,
                alias: '',
                type: [],
                required: false,
                defaultValue: '',
                details: '',
                defaultValueScope: 'EDIT'
              }
              obj.type.push('TEXT')
            }
            state.variablesTmp.push(obj)
          }
        }
      }
    }
  } else {
    const reg = new RegExp('\\${(.*?)}', 'gim')
    const match = sql.match(reg)
    const names = []
    if (match !== null) {
      for (let index = 0; index < match.length; index++) {
        let name = match[index].substring(2, match[index].length - 1)
        if (names.indexOf(name) < 0) {
          names.push(name)
          let obj = undefined
          for (let i = 0; i < state.variables?.length; i++) {
            if (state.variables[i].variableName === name) {
              obj = state.variables[i]
              if (!obj.hasOwnProperty('defaultValueScope')) {
                obj.defaultValueScope = 'EDIT'
              }
            }
          }
          if (obj === undefined) {
            obj = {
              variableName: name,
              alias: '',
              type: [],
              required: false,
              defaultValue: '',
              details: '',
              defaultValueScope: 'EDIT'
            }
            obj.type.push('TEXT')
          }
          state.variablesTmp.push(obj)
        }
      }
    }
  }
  state.variables = JSON.parse(JSON.stringify(state.variablesTmp))
}

const saveVariable = () => {
  const parameters = JSON.stringify(state.variablesTmp)
  if (parameters !== JSON.stringify(state.variables)) {
    draftRevision.value++
    invalidateDraftPreview()
  }
  state.variables = JSON.parse(parameters)
  showVariableMgm.value = false
  changeFlagCode.value = true
  ElMessage.success(t('data_set.parameters_set_successfully'))
}
const mousedownDrag = () => {
  document.querySelector('.sql-eidtor').addEventListener('mousemove', calculateWidth)
}
</script>

<template>
  <div class="add-sql-name">
    <el-input class="name" ref="editorName" v-model="sqlNode.tableName" @change="setFlag" />
    <div class="save-or-cancel flex-align-center">
      <DatasetEditorAssistant
        v-if="assistantHost && codeCom"
        :host="assistantHost"
        :editor-host="codeCom.dom.parentElement"
        :editor-reserve="220 + (showLeft ? LeftWidth : 0)"
        @resize="assistantWidth = $event"
        :is-cross="isCross"
        :sql-variable-details="JSON.stringify(state.variables)"
        :system-variable-names="systemVariables.names"
        :system-variable-ids="systemVariables.ids"
        :resource-id="String(sqlNode.datasourceId ?? '')"
        :read-draft="readDraft"
        :preview="latestPreview"
        @invalidate-preview="forgetFeedback"
        :draft-revision="draftRevision"
        :target-revision="targetRevision"
        :resource-label="resourceLabel"
        :dialect="dialect"
        @apply="replaceDraft"
      />
      <el-button @click="referenceSetting()" secondary>
        <template #icon>
          <el-icon>
            <Icon name="icon_sql_preferences_outlined"
              ><icon_sql_preferences_outlined class="svg-icon"
            /></Icon>
          </el-icon>
        </template>
        {{ t('data_set.parameter_settings') }}
      </el-button>
      <el-button v-if="!desktop && showSystemParams" @click="sysParams" secondary>
        <template #icon>
          <el-icon>
            <Icon name="icon_sql_admin_outlined"><icon_sql_admin_outlined class="svg-icon" /></Icon>
          </el-icon>
        </template>
        {{ t('auth.sysParams') }}
      </el-button>
      <el-button @click="getSQLPreview" secondary>
        <template #icon>
          <el-icon>
            <Icon name="icon_play_outlined"><icon_play_outlined class="svg-icon" /></Icon>
          </el-icon>
        </template>
        {{ t('data_set.run') }}
      </el-button>
      <el-button
        :disabled="!changeFlagCode || saving"
        :loading="saving"
        @click="save"
        type="primary"
      >
        {{ t('data_set.save') }}</el-button
      >
      <el-divider direction="vertical" />
      <el-icon class="hover-icon" @click="handleClose">
        <Icon name="icon_close_outlined"><icon_close_outlined class="svg-icon" /></Icon>
      </el-icon>
    </div>
  </div>

  <div class="sql-eidtor" @mouseup="mouseupDrag">
    <p v-show="!showLeft" class="arrow-right" @click="handleShowLeft">
      <el-icon>
        <Icon name="icon_right_outlined"><icon_right_outlined class="svg-icon" /></Icon>
      </el-icon>
    </p>
    <div
      v-show="showLeft"
      :style="{ left: LeftWidth + 'px' }"
      class="drag-left"
      @mousedown="mousedownDrag"
    />
    <div
      v-loading="dsLoading"
      v-show="showLeft"
      class="table-list"
      :style="{ width: LeftWidth + 'px' }"
    >
      <div class="table-list-top">
        <p class="select-ds">
          {{ t('data_set.current_data_source') }}
          <span class="left-outlined">
            <el-icon style="color: #1f2329" @click="showLeft = false">
              <Icon name="icon_left_outlined"><icon_left_outlined class="svg-icon" /></Icon>
            </el-icon>
          </span>
        </p>
        <el-tree-select
          :check-strictly="false"
          @change="handleDsChange"
          :placeholder="t('dataset.pls_slc_data_source')"
          class="ds-list"
          popper-class="tree-select-ds_popper"
          v-model="sqlNode.datasourceId"
          node-key="id"
          :props="treeProps"
          :data="state.dataSourceList"
          :render-after-expand="false"
        />
        <p class="select-ds table-num">
          {{ t('datasource.data_table')
          }}<span class="num">
            <el-icon class="icon-color">
              <Icon name="reference-table"><referenceTable class="svg-icon" /></Icon>
            </el-icon>
            {{ datasourceTableData.length }}
          </span>
        </p>
        <el-input
          v-model="searchTable"
          class="search"
          :placeholder="t('deDataset.by_table_name')"
          clearable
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
      <div v-if="!datasourceTableData.length && searchTable !== ''" class="el-empty">
        <div
          class="el-empty__description"
          style="margin-top: 80px; font-size: 14px; color: #5e6d82; text-align: center"
        >
          {{ t('data_set.relevant_content_found') }}
        </div>
      </div>
      <div v-else class="table-checkbox-list">
        <el-tree
          class="table-tree"
          :data="tableTreeData"
          :props="tableTreeProps"
          node-key="key"
          lazy
          :load="loadTableFields"
          highlight-current
          :current-node-key="activeName"
          @node-click="handleTableTreeNodeClick"
        >
          <template #default="{ data }">
            <div
              v-if="data.nodeType === 'table'"
              class="table-tree-node"
              :class="{
                active: activeName === data.tableName,
                'copy-tip-open': copyTipOpenKeys.has(data.key)
              }"
              :title="data.tableName"
              @mouseleave="hideCopyTooltip(data.key)"
            >
              <el-icon class="icon-color">
                <Icon name="icon_form_outlined"><icon_form_outlined class="svg-icon" /></Icon>
              </el-icon>
              <span class="label">{{ data.tableName }}</span>
              <span class="name-copy">
                <el-tooltip
                  :ref="setCopyTooltipRef(data.key)"
                  effect="dark"
                  :content="t('common.copy')"
                  placement="top"
                  @before-show="openCopyTip(data.key)"
                  @hide="closeCopyTip(data.key)"
                >
                  <el-icon class="hover-icon" @click.stop="copyInfo(data.tableName)">
                    <Icon name="icon_copy_outlined"><icon_copy_outlined class="svg-icon" /></Icon>
                  </el-icon>
                </el-tooltip>
              </span>
            </div>
            <div
              v-else
              class="table-tree-field"
              :class="{ 'copy-tip-open': copyTipOpenKeys.has(data.key) }"
              :title="data.field.description || data.field.originName"
              @mouseleave="hideCopyTooltip(data.key)"
            >
              <el-icon>
                <Icon
                  ><component
                    class="svg-icon"
                    :class="`field-icon-${fieldType[data.field.deType]}`"
                    :is="iconFieldMap[fieldType[data.field.deType]]"
                  ></component
                ></Icon>
              </el-icon>
              <span class="label">{{ data.field.originName }}</span>
              <span class="name-copy">
                <el-tooltip
                  :ref="setCopyTooltipRef(data.key)"
                  effect="dark"
                  :content="t('common.copy')"
                  placement="top"
                  @before-show="openCopyTip(data.key)"
                  @hide="closeCopyTip(data.key)"
                >
                  <el-icon class="hover-icon" @click.stop="copyInfo(data.field.originName)">
                    <Icon name="icon_copy_outlined"><icon_copy_outlined class="svg-icon" /></Icon>
                  </el-icon>
                </el-tooltip>
              </span>
            </div>
          </template>
        </el-tree>
      </div>
    </div>
    <div
      class="sql-code-right"
      :class="showSysParams && 'p280'"
      :style="{ width: `calc(100% - ${showLeft ? LeftWidth : 0}px)` }"
    >
      <code-mirror
        @change="onDraftChange"
        preview-kind="sql"
        :dialect="dialect"
        :height="`${dragHeight}px`"
        dom-id="sql-editor"
        :regexp="/\$f2cde\[(.*?)\]/g"
        ref="myCm"
        :quotaMap="fieldFormList.filter(ele => ['num'].includes(ele.type)).map(ele => ele.name)"
        :dimensionMap="
          builtInList
            .concat(fieldFormList.filter(ele => !['num'].includes(ele.type)))
            .map(ele => ele.name)
        "
      ></code-mirror>
      <div class="sql-result" :style="{ height: `calc(100% - ${dragHeight}px)` }">
        <div class="sql-title">
          <span class="drag" @mousedown="mousedownDragH" />
        </div>
        <div class="padding-24">
          <el-tabs v-model="tabActive">
            <el-tab-pane :label="t('deDataset.running_results')" name="result" />
          </el-tabs>
        </div>
        <div
          v-show="tabActive === 'result'"
          class="table-sql"
          :class="{ 'with-stale-tip': previewStale }"
        >
          <div v-if="previewStale" class="sql-stale-tip">
            <el-icon>
              <Icon name="icon_info_colorful"><icon_info_colorful class="svg-icon" /></Icon>
            </el-icon>
            {{ t('deDataset.preview_stale_after_edit') }}
          </div>
          <div class="table-scroll" v-if="state.fields.length">
            <el-auto-resizer>
              <template #default="{ height, width }">
                <el-table-v2
                  :columns="state.fields"
                  v-loading="dataPreviewLoading"
                  header-class="header-cell"
                  :data="state.plxTableData"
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
          <template v-else>
            <empty-background description=" " img-type="noneWhite">
              <div class="sql-tips flex-align-center">
                {{ t('data_set.click_above') }}
                <el-icon>
                  <icon name="icon_play-round_outlined"
                    ><icon_playRound_outlined class="svg-icon"
                  /></icon>
                </el-icon>
                {{ t('data_set.see_the_results') }}
              </div>
            </empty-background>
          </template>
        </div>
        <div v-show="tabActive === 'execLog'" class="table-container">
          <grid-table
            v-loading="loading"
            :table-data="state.sqlData"
            :show-pagination="!!state.param.tableId"
            :columns="[]"
            :pagination="paginationConfig"
          >
            <el-table-column
              key="startTimeTable"
              min-width="100px"
              prop="startTime"
              :label="t('dataset.start_time')"
            >
              <template #default="scope">
                <span>{{ timestampFormatDate(scope.row.startTime) }}</span>
              </template>
            </el-table-column>
            <el-table-column key="sql" prop="sql" show-overflow-tooltip :label="t('dataset.sql')" />
            <el-table-column
              key="spend"
              prop="spend"
              :formatter="formatter"
              :label="t('dataset.spend_time')"
            />
            <el-table-column key="status" prop="status" :label="t('dataset.sql_result')">
              <template #default="scope">
                <span v-if="scope.row.status" :class="[`de-${scope.row.status}-pre`, 'de-status']"
                  >{{ t(`dataset.${scope.row.status.toLocaleLowerCase()}`) }}
                </span>
                <span v-else>-</span>
              </template>
            </el-table-column>

            <el-table-column
              key="__operation"
              :label="t('commons.operating')"
              fixed="right"
              width="100"
            >
              <template #default="scope">
                <el-button text @click="copyInfo(scope.row.sql)">
                  {{ t('common.copy') }}
                </el-button>
              </template>
            </el-table-column>
          </grid-table>
        </div>
      </div>
      <div v-if="showSysParams" class="handle-system">
        <div class="handle-system_title">
          {{ t('auth.sysParams') }}
          <el-icon class="hover-icon" @click="showSysParams = false">
            <Icon name="icon_close_outlined"><icon_close_outlined class="svg-icon" /></Icon>
          </el-icon>
        </div>
        <div class="handle-system_list">
          <el-input
            style="width: 100%; margin-bottom: 16px"
            v-model="searchField"
            :placeholder="t('dataset.edit_search')"
            clearable
          >
            <template #prefix>
              <el-icon>
                <Icon><icon_searchOutline_outlined class="svg-icon" /></Icon>
              </el-icon>
            </template>
          </el-input>
          <div class="system-list">
            <div class="built-in">
              {{ t('system.system_built_in_variable') }}
            </div>
            <div
              class="variable-item flex-align-center"
              @click="insertFieldToCodeMirror(`$f2cde[${fieldForm.name}]`)"
              v-for="fieldForm in builtInList"
              :key="fieldForm.id"
            >
              {{ fieldForm.name }}
            </div>
            <div class="built-in" style="margin-top: 16px">
              {{ t('system.custom_variable') }}
            </div>
            <div
              class="variable-item flex-align-center"
              v-for="fieldForm in fieldFormListComputed"
              :key="fieldForm.id"
              @click="insertFieldToCodeMirror(`$f2cde[${fieldForm.name}]`)"
              :class="['num'].includes(fieldForm.type) && 'with-type'"
            >
              <el-icon>
                <Icon
                  ><component
                    class="svg-icon"
                    :class="iconClassName(fieldForm.type)"
                    :is="iconName(fieldForm.type)"
                  ></component
                ></Icon>
              </el-icon>
              <span :title="fieldForm.name" class="ellipsis">{{ fieldForm.name }}</span>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
  <div ref="assistantHost" class="assistant-host"></div>
  <el-drawer
    :title="dialogTitle"
    v-model="showVariableMgm"
    modal-class="sql-dataset-drawer"
    size="870px"
    direction="rtl"
  >
    <div class="content">
      <el-icon style="font-size: 16px">
        <Icon name="icon_info_colorful"><icon_info_colorful class="svg-icon" /></Icon>
      </el-icon>
      {{ t('dataset.sql_variable_limit_1') }}<br />
      {{ t('dataset.sql_variable_limit_2') }}<br />
    </div>
    <el-table header-cell-class-name="header-cell" :data="state.variablesTmp">
      <el-table-column width="220" prop="variableName" :label="t('visualization.param_name')" />
      <el-table-column width="200" :label="t('deDataset.parameter_type')">
        <template #default="scope">
          <el-cascader
            class="select-type"
            popper-class="cascader-panel no-scroll_bar"
            v-model="scope.row.type"
            :options="fieldOptions"
            @change="scope.row.defaultValue = ''"
          >
            <template v-slot="{ data }">
              <el-icon>
                <Icon
                  ><component
                    class="svg-icon"
                    :class="`field-icon-${getIconName(data.value)}`"
                    :is="iconFieldMap[getIconName(data.value)]"
                  ></component
                ></Icon>
              </el-icon>
              <span>{{ data.label }}</span>
            </template>
          </el-cascader>
          <span class="select-svg-icon">
            <el-icon>
              <Icon
                ><component
                  class="svg-icon"
                  :class="`field-icon-${getIconName(scope.row.type[0])}`"
                  :is="iconFieldMap[getIconName(scope.row.type[0])]"
                ></component
              ></Icon>
            </el-icon>
          </span>
        </template>
      </el-table-column>
      <el-table-column min-width="350" prop="defaultValue" :label="t('commons.params_value')">
        <template #header>
          {{ t('commons.params_value') }}
        </template>
        <template #default="scope">
          <el-input
            v-if="getIconName(scope.row.type[0]) === 'text'"
            v-model="scope.row.defaultValue"
            type="text"
            :placeholder="t('dataset.sql_variable_multiple_values')"
          >
            <template #prepend>
              <el-select v-model="scope.row.defaultValueScope" style="width: calc(100% + 22px)">
                <el-option
                  v-for="item in defaultValueScopeList"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
            </template>
          </el-input>
          <el-input
            v-if="getIconName(scope.row.type[0]) === 'value'"
            v-model="scope.row.defaultValue"
            :placeholder="t('common.please_input')"
            type="number"
          >
            <template #prepend>
              <el-select v-model="scope.row.defaultValueScope" style="width: calc(100% + 22px)">
                <el-option
                  v-for="item in defaultValueScopeList"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
            </template>
          </el-input>
          <div
            v-if="getIconName(scope.row.type[0]) === 'time'"
            class="ed-input ed-input--light ed-input-group ed-input-group--prepend de-group__prepend"
          >
            <div class="ed-input-group__prepend">
              <el-select v-model="scope.row.defaultValueScope" style="width: calc(100% + 22px)">
                <el-option
                  v-for="item in defaultValueScopeList"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
            </div>
            <el-date-picker
              v-if="scope.row.type[0] === 'DATETIME-YEAR'"
              v-model="scope.row.defaultValue"
              type="year"
              format="YYYY"
              value-format="YYYY"
              :placeholder="t('dataset.select_year')"
            />

            <el-date-picker
              v-if="scope.row.type[0] === 'DATETIME-YEAR-MONTH'"
              v-model="scope.row.defaultValue"
              type="month"
              :format="scope.row.type[1]"
              :value-format="scope.row.type[1]"
              :placeholder="t('dataset.select_month')"
            />

            <el-date-picker
              v-if="scope.row.type[0] === 'DATETIME-YEAR-MONTH-DAY'"
              v-model="scope.row.defaultValue"
              type="date"
              :format="scope.row.type[1]"
              :value-format="scope.row.type[1]"
              :placeholder="t('dataset.select_date')"
            />

            <el-date-picker
              v-if="scope.row.type[0] === 'DATETIME'"
              v-model="scope.row.defaultValue"
              type="datetime"
              :format="scope.row.type[1]"
              :value-format="scope.row.type[1]"
              :placeholder="t('dataset.select_time')"
            />
          </div>
        </template>
      </el-table-column>
      <template #empty>
        <empty-background :description="t('data_set.no_data')" img-type="noneWhite" />
      </template>
    </el-table>
    <template #footer>
      <el-button secondary @click="showVariableMgm = false">{{ t('dataset.cancel') }} </el-button>
      <el-button type="primary" @click="saveVariable()">{{ t('dataset.confirm') }} </el-button>
    </template>
  </el-drawer>
</template>

<style lang="less" scoped>
@import '@/style/mixin.less';
.assistant-host {
  position: absolute;
  top: 56px;
  bottom: 0;
  right: 0;
}
.sql-eidtor:has(+ .assistant-host > aside) {
  width: calc(100% - v-bind(assistantWidth) * 1px);
}
.sql-eidtor {
  width: 100%;
  height: calc(100vh - 156px);
  position: relative;
  .drag-left {
    position: absolute;
    height: calc(100vh - 156px);
    width: 2px;
    top: 0;
    z-index: 5;
    cursor: col-resize;
  }

  .arrow-right {
    position: absolute;
    top: 15px;
    z-index: 5;
    cursor: pointer;
    margin: 0;
    display: flex;
    align-items: center;
    left: 0;
    height: 24px;
    width: 20px;
    box-shadow: 0px 4px 8px rgba(0, 0, 0, 0.1);
    border: 1px solid var(--deCardStrokeColor, #dee0e3);
    display: flex;
    align-items: center;
    padding-left: 2px;
    border-top-right-radius: 12px;
    border-bottom-right-radius: 12px;
    font-size: 12px;
    background: #fff;
    &:hover {
      padding-left: 4px;
      width: 24px;
      .ed-icon {
        color: var(--ed-color-primary, #3370ff);
      }
    }
  }

  .table-list {
    height: 100%;
    width: 240px;
    float: left;
    display: flex;
    flex-direction: column;
    font-family: var(--de-custom_font, 'PingFang');
    border-right: 1px solid rgba(31, 35, 41, 0.15);

    .table-list-top {
      flex: none;
      padding: 16px;
      padding-bottom: 0;
    }

    .select-ds {
      font-size: 14px;
      font-weight: 500;
      display: flex;
      justify-content: space-between;
      color: var(--deTextPrimary, #1f2329);
      position: relative;

      i {
        cursor: pointer;
        font-size: 12px;
        color: var(--deTextPlaceholder, rgba(31, 35, 41, 0.15));
      }

      .left-outlined {
        position: absolute;
        font-size: 12px;
        right: -30px;
        top: -5px;
        height: 24px;
        border: 1px solid #dee0e3;
        width: 24px;
        border-radius: 50%;
        display: flex;
        align-items: center;
        justify-content: center;
        background: #fff;
        box-shadow: 0px 5px 10px 0px #1f23291a;
        z-index: 10;
        &:hover {
          .ed-icon {
            color: var(--ed-color-primary, #3370ff) !important;
          }
        }
      }
    }

    .table-num {
      .num {
        display: flex;
        align-items: center;
        font-weight: 400;
        font-size: 14px;
        color: #646a73;
        .ed-icon {
          margin-right: 5.33px;
        }
      }

      i {
        cursor: auto;
        font-size: 16px;
        color: var(--deTextPlaceholder, #646a73);
      }
    }

    .search {
      margin: 12px 0;
    }

    .ds-list {
      margin: 12px 0 24px 0;
      width: 100%;
    }

    .table-checkbox-list {
      flex: 1;
      min-height: 0;
      overflow-y: auto;
      padding: 0 8px;

      .table-tree {
        padding-bottom: 8px;

        :deep(.el-tree-node__content) {
          height: 40px;
          border-radius: 6px;
        }

        :deep(.el-tree-node__content:hover) {
          background: rgba(31, 35, 41, 0.1);
        }

        :deep(.el-tree-node.is-current > .el-tree-node__content) {
          background: var(--ed-color-primary-1a, rgba(51, 112, 255, 0.1));
        }
      }

      .table-tree-node,
      .table-tree-field {
        display: flex;
        align-items: center;
        width: 100%;
        min-width: 0;
        height: 40px;
        padding-right: 12px;
        color: var(--deTextPrimary, #1f2329);
        cursor: pointer;

        .label {
          flex: 1;
          min-width: 0;
          margin-left: 5.33px;
          overflow: hidden;
          text-overflow: ellipsis;
          white-space: nowrap;
          font-size: 14px;
        }
      }

      .table-tree-field {
        color: #646a73;
      }

      .table-tree-node.active {
        color: var(--ed-color-primary, #3370ff);
      }

      .name-copy {
        display: none;
        flex-shrink: 0;
        align-items: center;
        line-height: 24px;
        margin-left: 4px;
      }

      .table-tree-node:hover .name-copy,
      .table-tree-node.copy-tip-open .name-copy,
      .table-tree-field:hover .name-copy,
      .table-tree-field.copy-tip-open .name-copy {
        display: flex;
      }

      .not-allow {
        cursor: not-allowed;
        color: var(--deTextDisable, #bbbfc4);
      }
    }
  }

  .sql-code-right {
    float: right;
    height: calc(100vh - 156px);
    position: relative;
    .sql-result {
      font-family: var(--de-custom_font, 'PingFang');
      font-size: 14px;
      overflow-y: auto;
      box-sizing: border-box;
      width: 100%;

      .sql-title {
        user-select: none;
        display: flex;
        align-items: center;
        position: relative;
        z-index: 5;
        .drag {
          position: absolute;
          top: 4px;
          left: 0;
          height: 7px;
          width: 100%;
          cursor: row-resize;
          &::after {
            content: '';
            height: 7px;
            width: 100px;
            border-radius: 3.5px;
            position: absolute;
            left: 50%;
            top: 0;
            transform: translateX(-50%);
            background: rgba(31, 35, 41, 0.1);
          }
        }
      }

      .padding-24 {
        width: calc(100% - 48px);
        .border-bottom-tab(24px);
      }

      .table-sql {
        margin-top: 1px;
        height: calc(100% - 46px);
        width: 100%;
        overflow: auto;
        box-sizing: border-box;

        &.with-stale-tip .table-scroll {
          height: calc(100% - 32px);
        }

        .sql-stale-tip {
          display: flex;
          align-items: center;
          height: 32px;
          padding: 0 24px;
          font-size: 12px;
          line-height: 22px;
          color: #646a73;
          background: #fff7e9;
          box-shadow: inset 0 -1px 0 #ebc383;

          .ed-icon {
            margin-right: 4px;
            color: var(--deWarning, #ff8800);
          }
        }

        .table-scroll {
          .ed-table-v2 {
            --ed-table-header-bg-color: #f5f6f7;
            :deep(.header-cell) {
              border-top: none;
            }
          }
          width: 100%;
          height: 100%;
        }
      }

      .de-status {
        position: relative;
        margin-left: 15px;

        &::before {
          content: '';
          position: absolute;
          top: 50%;
          left: -13px;
          transform: translateY(-50%);
          width: 5px;
          height: 5px;
          border-radius: 50%;
        }
      }

      .de-Pending-result,
      .de-Underway-result {
        &::before {
          background: var(--deTextPlaceholder, #8f959e);
        }
      }

      .de-Exec-result,
      .de-Underway-pre {
        &::before {
          background: var(--ed-color-primary, #3370ff);
        }
      }

      .de-Stopped-result,
      .de-Completed-pre {
        &::before {
          background: var(--deSuccess, #34c724);
        }
      }

      .de-Error-pre {
        &::before {
          background: var(--deDanger, #f54a45);
        }

        .ed-icon-s-order {
          color: var(--ed-color-primary, #3370ff);
          cursor: pointer;
        }
      }
    }

    &.p280 {
      padding-right: 280px;
    }

    .handle-system {
      height: 100%;
      width: 280px;
      border-left: 1px solid #1f232926;
      position: absolute;
      right: 0;
      top: 0;
      overflow-y: auto;
      .handle-system_title {
        padding: 16px;
        font-size: 14px;
        font-weight: 500;
        line-height: 22px;
        display: flex;
        align-items: center;
        justify-content: space-between;
        height: 54px;
      }

      .handle-system_list {
        padding: 16px;
        border-top: 1px solid #1f232926;

        .system-list {
          height: calc(100vh - 300px);
          overflow-y: auto;

          .built-in {
            font-size: 14px;
            font-weight: 400;
            line-height: 22px;
          }

          .variable-item {
            cursor: pointer;
            padding: 1px 8px;
            border: solid 1px #dee0e3;
            margin-bottom: 8px;
            background-color: white;
            color: #1f2329;
            font-size: 14px;

            .ed-icon {
              font-size: 16px;
              margin-right: 4px;
            }
            height: 28px;
            margin-top: 4px;
            word-break: break-all;
            border-radius: 6px;

            .icon-right {
              display: none;
              margin-left: auto;
              align-items: center;
              .ed-icon {
                margin: 0 0 0 6px;
              }
            }
            &:hover {
              border-color: var(--ed-color-primary, #3370ff);
              background: var(--ed-color-primary-1a, rgba(51, 112, 255, 0.1));
            }
          }

          .with-type:hover {
            background: rgba(4, 180, 156, 0.1);
            border-color: #04b49c;
          }
        }
      }
    }

    .table-container {
      height: calc(100% - 46px);
      padding: 16px 24px;
    }
  }
}

.add-sql-name {
  height: 56px;
  width: 100%;
  padding: 0 16px;
  display: flex;
  align-items: center;
  border-bottom: 1px solid rgba(31, 35, 41, 0.15);
  .name {
    width: 240px;
    margin: 8px;
  }

  .save-or-cancel {
    margin-left: auto;

    .ed-button--primary:focus {
      color: var(--ed-button-hover-text-color);
      border-color: var(--ed-color-primary);
      background-color: var(--ed-color-primary);
    }

    .ed-button--primary:hover {
      color: var(--ed-button-hover-text-color);
      border-color: var(--ed-button-hover-border-color);
      background-color: var(--ed-button-hover-bg-color);
    }

    .ed-button--primary:active {
      color: var(--ed-button-active-text-color);
      border-color: var(--ed-button-active-border-color);
      background-color: var(--ed-button-active-bg-color);
    }
    .ed-divider--vertical {
      margin: 0 10px 0 16px;
    }

    .assistant-toggle + .ed-button {
      margin-left: 0;
    }

    .is-text:not(.system-text_bg):hover {
      background: rgba(31, 35, 41, 0.1);
    }
  }
}
.icon-color {
  color: #646a73;
}
</style>
<style lang="less">
.no-scroll_bar {
  .ed-cascader-menu__wrap.ed-scrollbar__wrap {
    height: 240px;
  }
}
.de-hover-icon-primary {
  color: var(--ed-color-primary) !important;
}
.sql-tips {
  color: #646a73;
  text-align: center;
  font-family: var(--de-custom_font, 'PingFang');
  font-size: 14px;
  font-style: normal;
  font-weight: 400;
  line-height: 22px;
  margin-top: -35px;
  .ed-icon {
    margin: 0 4px;
  }
}
.tree-select-ds_popper {
  .ed-tree-node.is-current > .ed-tree-node__content:not(.is-menu):after {
    display: none !important;
  }
}
.sql-eidtor {
  .cm-scroller {
    height: 250px;
    width: 100%;
    overflow-y: auto;
  }

  .cm-focused {
    outline: none;
  }
}
.sql-dataset-drawer {
  .ed-empty__description {
    margin-top: 8px;
    p {
      line-height: 22px;
    }
  }
  .ed-input-group__prepend {
    padding: 0 11px;
    width: 163px;
    // 下拉框需铺满 prepend，否则左侧留白露出内外两层边框
    .ed-select {
      flex: none;
      width: calc(100% + 22px);
      margin: 0 -11px;
    }
  }
  .de-group__prepend {
    .ed-date-editor {
      flex: 1;
      .ed-input__wrapper {
        border-top-left-radius: 0;
        border-bottom-left-radius: 0;
        width: 100%;
      }
    }
  }

  .ed-date-editor {
    width: 100%;
  }

  .select-type {
    .ed-input__wrapper {
      padding-left: 32px !important;
    }
  }

  .select-svg-icon {
    position: absolute;
    left: 24px;
    top: 19px;
  }

  .content {
    height: 80px;
    width: 822px;
    border-radius: 6px;
    background: var(--ed-color-primary-1a, rgba(51, 112, 255, 0.1));
    position: relative;
    line-height: 22px;
    padding: 9px 0 9px 40px;
    font-family: var(--de-custom_font, 'PingFang');
    font-size: 14px;
    font-weight: 400;

    .ed-icon {
      position: absolute;
      top: 10.6px;
      left: 16px;
      font-size: 14px;
      color: var(--ed-color-primary, #3370ff);
    }

    margin-bottom: 16px;
  }
}
.cascader-panel {
  .ed-cascader-node__label {
    display: flex;
    align-items: center;
    .ed-icon {
      margin-right: 5px;
    }
  }
}
</style>
