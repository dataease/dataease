<script lang="tsx" setup>
import RemoteTransferSettings from './RemoteTransferSettings.vue'
import icon_calendar_outlined from '@/assets/svg/icon_calendar_outlined.svg'
import icon_info_outlined from '@/assets/svg/icon_info_outlined.svg'
import icon_warning_colorful_red from '@/assets/svg/icon_warning_colorful_red.svg'
import {
  ref,
  reactive,
  h,
  computed,
  toRefs,
  nextTick,
  watch,
  shallowRef,
  onMounted,
  onBeforeUnmount
} from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import { type Action, ElIcon, FormInstance, FormRules } from 'element-plus-secondary'
import { cloneDeep, debounce } from 'lodash-es'
import { iconFieldMap } from '@/components/icon-group/field-list'
import { Icon } from '@/components/icon-custom'
import { ElForm, ElMessage, ElMessageBox } from 'element-plus-secondary'
import Cron from '@/components/cron/src/Cron.vue'
import { hasInvalidCronWeekdayW } from '@/components/cron/src/validation'
import { boolean } from 'mathjs'
import SheetTabs from '@/views/visualized/data/datasource/SheetTabs.vue'
import {
  loadRemoteFile,
  save,
  update,
  previewAppend,
  validateAppend,
  validateSourceFile,
  getAppendRule
} from '@/api/datasource'
import FieldMappingTable from './FieldMappingTable.vue'
import { Base64 } from 'js-base64'
import { useEmitt } from '@/hooks/web/useEmitt'
import { CustomPassword } from '@/components/custom-password'
import { fieldType as fieldTypeLowercase } from '@/utils/attr'
const { t } = useI18n()
export interface Param {
  editType: number
  copySourceId?: string | number
  pid?: string
  type?: string
  id?: string
  name?: string
  creator?: string
  isPlugin?: boolean
  staticMap?: any
}

export interface Field {
  accuracy: number
  originName: string
  fieldSize: number
  fieldType: string
  name: string
  deExtractType: number
  checked: boolean
  primaryKey: boolean
  length: number
}

const props = defineProps({
  form: {
    required: false,
    default() {
      return reactive<{
        id: string
        name: string
        desc: string
        type: string
        editType: number
      }>({
        id: '0',
        name: '',
        desc: '',
        type: 'Excel',
        editType: 0
      })
    },
    type: Object
  },
  isSupportSetKey: {
    type: boolean,
    required: true
  },
  activeStep: {
    required: false,
    default: 1,
    type: Number
  }
})

const { form, isSupportSetKey, activeStep } = toRefs(props)
const isEdit = computed(() => !!form.value.id && String(form.value.id) !== '0')
if (!form.value.syncSetting) {
  form.value.syncSetting = {
    updateType: 'add_scope',
    syncRate: 'RIGHTNOW',
    simpleCronValue: '1',
    simpleCronType: 'minute',
    startTime: '',
    endTime: '',
    endLimit: '0',
    cron: '0 0/1 * * * ? *'
  }
}
const isReplaceMode = computed(() => form.value.syncSetting?.updateType === 'all_scope')
const defaultSheetObj = {
  tableName: ' ',
  sheetExcelId: '',
  fields: [],
  jsonArray: [],
  nameExist: false,
  empty: '',
  overLength: false
}
const sheetObj = reactive(cloneDeep(defaultSheetObj))
const state = reactive({
  excelData: [],
  defaultExpandedKeys: [],
  defaultCheckedKeys: [],
  fileList: null,
  sheets: []
})

const currentMode = ref('preview')
const remoteExcelForm = ref<FormInstance>()
const uploading = ref(false)
const multipleSelection = shallowRef([])
const isResize = ref(true)
const initMultipleTable = ref(false)
const multipleTable = ref()
const { emitter } = useEmitt()
const columns = shallowRef([])
const tabList = shallowRef([])
const remoteSourceSheets = shallowRef<any[]>([])
const loading = ref(false)
const cronEdit = ref(true)
const defaultRule = {
  name: [
    {
      required: true,
      message: t('sync_datasource.input_ds_name'),
      trigger: 'blur'
    },
    {
      min: 1,
      max: 64,
      message: t('datasource.input_limit_1_64', [1, 64]),
      trigger: 'blur'
    }
  ],
  'configuration.url': [
    {
      required: true,
      message: t('datasource.remote_excel_url_empty'),
      trigger: 'blur'
    }
  ],
  'syncSetting.updateType': [
    {
      required: true,
      message: t('datasource.update_type'),
      trigger: 'change'
    }
  ]
}

const rule = ref<FormRules>(cloneDeep(defaultRule))
const activeTab = ref('')
// 追加规则（syncSetting.updateType === 'add_scope' 时使用）
const appendRule = reactive({
  fileKey: '',
  fileName: '',
  fileFingerprint: '',
  sheets: [] as any[],
  mappings: {} as Record<string, Record<string, string>>,
  dedupChecked: false,
  dedupKeys: [] as string[],
  incrementalConfirmed: true,
  notify: true,
  missingFields: 0,
  loaded: false
})
const advancedVisible = ref(false)
const remoteMappingTab = ref<'preview' | 'mapping'>('preview')
const appendValidateSuccess = ref(false)
const appendValidateResult = ref<any>(null)
const sourceValidateResult = ref<any>(null)
let validationRequestId = 0
// 追加预览加载的请求序号：只接受最后一次加载的结果，避免重叠请求互相覆盖。
let appendPreviewRequestId = 0
// 远程文件加载的请求序号：重置表单/关闭后重新打开时作废仍在途的加载，避免旧文件回写。
let remoteLoadRequestId = 0

const appendSheetErrors = computed<Record<string, string[]>>(() => {
  const errors: Record<string, string[]> = {}
  for (const sheet of appendValidateResult.value?.sheets || []) {
    if (sheet.status !== 'FAILED' && !(sheet.errorRows > 0)) continue
    const key = sheet.targetSheetName
    if (!key) continue
    const messages = (sheet.errors || []).map((error: any) => error.message).filter(Boolean)
    errors[key] = messages.length ? messages : [t('data_source.append_validation_failed')]
  }
  return errors
})

const sourceSheetErrors = computed<Record<string, string[]>>(() => {
  const errors: Record<string, string[]> = {}
  for (const sheet of sourceValidateResult.value?.sheets || []) {
    if (sheet.status !== 'FAILED' && !(sheet.errorRows > 0)) continue
    const source = (state.excelData[0]?.sheets || []).find(
      item => item.excelLabel === sheet.sheetName || item.excelLabel === sheet.targetSheetName
    )
    const key = source?.sheetId || sheet.sheetName || sheet.targetSheetName
    if (!key) continue
    const messages = (sheet.errors || []).map((error: any) => error.message).filter(Boolean)
    errors[key] = messages.length ? messages : [t('data_source.append_validation_failed')]
  }
  return errors
})

const sheetErrorMap = computed(() =>
  isEdit.value && !isReplaceMode.value ? appendSheetErrors.value : sourceSheetErrors.value
)

const invalidateValidationState = () => {
  validationRequestId++
  appendValidateSuccess.value = false
  appendValidateResult.value = null
  sourceValidateResult.value = null
}
const currentAppendRuleVersion = computed(() => {
  try {
    const config = form.value.configuration || {}
    const rule =
      typeof config.excelAppendRule === 'string'
        ? JSON.parse(config.excelAppendRule)
        : config.excelAppendRule
    return rule?.version || 1
  } catch (e) {
    return 1
  }
})
const nextAppendRuleVersion = computed(() => {
  if (!isEdit.value) return 1
  return currentAppendRuleVersion.value + 1
})
watch(
  () => form.value.configuration?.url,
  () => {
    invalidateValidationState()
    // URL 切换后作废仍在进行中的追加预览响应，避免旧 URL 的结果回写。
    appendPreviewRequestId++
    // URL 切换后同时作废仍在途的远程文件加载，避免旧 URL 的文件回写。
    remoteLoadRequestId++
    loading.value = false
    // URL 变化后作废已加载的远程文件与追加预览，强制下次校验重新拉取，避免沿用旧 fileKey 校验
    appendRule.loaded = false
    appendRule.fileKey = ''
    appendRule.fileName = ''
    appendRule.fileFingerprint = ''
    appendRule.sheets = []
    appendRule.mappings = {}
    appendRule.dedupChecked = false
    appendRule.dedupKeys = []
    appendRule.incrementalConfirmed = true
    appendRule.notify = true
    appendRule.missingFields = 0
    state.excelData = []
    remoteSourceSheets.value = []
    tabList.value = []
    activeTab.value = ''
    remoteMappingTab.value = 'preview'
    currentMode.value = 'preview'
  }
)
watch(
  () => form.value.syncSetting?.updateType,
  val => {
    if (!isEdit.value) return
    invalidateValidationState()
    // 更新方式切换后，之前仍在进行的追加预览响应不再代表当前模式，需作废。
    appendPreviewRequestId++
    if (val === 'all_scope') {
      appendRule.loaded = false
      appendRule.sheets = []
      appendRule.mappings = {}
      remoteMappingTab.value = 'preview'
      currentMode.value = 'preview'
      if (remoteSourceSheets.value.length) {
        tabList.value = remoteSourceSheets.value.map(ele => ({
          value: ele.sheetId,
          label: ele.tableName || ele.excelLabel,
          newSheet: ele.newSheet
        }))
        activeTab.value = tabList.value[0]?.value || ''
        const sheet = state.excelData[0]?.sheets.find(ele => ele.sheetId === activeTab.value)
        if (sheet) handleNodeClick(sheet)
      }
    } else if (val === 'add_scope' && state.excelData[0]?.path) {
      loadAppendPreview({ data: state.excelData[0] })
    }
  }
)
const activeTargetSheetIndex = computed(() => {
  const index = tabList.value.findIndex(tab => tab.value === activeTab.value)
  return index >= 0 ? index : 0
})
const activeTargetSheet = computed(() => appendRule.sheets[activeTargetSheetIndex.value] || null)
const sourceSheetByTarget = reactive<Record<string, string>>({})

const resetAppendPreview = () => {
  // 开始一次新的追加预览时，作废旧文件的预览规则与校验状态；最新预览成功前不允许校验。
  const requestId = ++appendPreviewRequestId
  invalidateValidationState()
  Object.assign(appendRule, {
    fileKey: '',
    fileName: '',
    fileFingerprint: '',
    sheets: [],
    mappings: {},
    dedupChecked: false,
    dedupKeys: [],
    incrementalConfirmed: true,
    notify: true,
    missingFields: 0,
    loaded: false
  })
  for (const key of Object.keys(sourceSheetByTarget)) delete sourceSheetByTarget[key]
  tabList.value = []
  activeTab.value = ''
  remoteMappingTab.value = 'preview'
  return requestId
}

// “无”选项：代表当前目标表放弃追加
const SKIP_SHEET_VALUE = '__DE_APPEND_SKIP__'
const targetSheetKey = (sheet: any) => sheet?.targetSheetName || sheet?.sheetName || ''
const isSkippedTarget = (key: string) => sourceSheetByTarget[key] === SKIP_SHEET_VALUE

const activeSourceSheetName = computed(() => {
  const target = activeTargetSheet.value
  if (!target) return ''
  return sourceSheetByTarget[targetSheetKey(target)] || ''
})

const activeSourceSheet = computed(() => {
  const target = activeTargetSheet.value
  if (!target) return null
  const source = sourceSheetByTarget[targetSheetKey(target)] || ''
  if (source === SKIP_SHEET_VALUE) {
    return {
      sheetName: SKIP_SHEET_VALUE,
      sourceColumns: [],
      data: [],
      estimatedRows: 0,
      status: 'SKIPPED'
    }
  }
  if (!source) {
    return {
      sheetName: '',
      sourceColumns: [],
      data: [],
      estimatedRows: 0,
      status: 'MISSING_SHEET'
    }
  }
  const fileSheet = remoteSourceSheets.value.find(s => s.excelLabel === source)
  if (fileSheet) {
    return {
      sheetName: fileSheet.excelLabel,
      sourceColumns: (fileSheet.fields || []).map((f: any) => f.name),
      data: fileSheet.data || [],
      estimatedRows: (fileSheet.data || []).length,
      status: 'MATCHED'
    }
  }
  return target
})

const isCurrentSheetSkipped = computed(() => {
  const target = activeTargetSheet.value
  return target ? isSkippedTarget(targetSheetKey(target)) : false
})

const isCurrentSheetMissing = computed(() => {
  const target = activeTargetSheet.value
  if (!target) return false
  if (target.status === 'MISSING_SHEET') return true
  return !sourceSheetByTarget[targetSheetKey(target)]
})

const activeSheetMissingCount = computed(() => {
  const target = activeTargetSheet.value
  if (!target || isCurrentSheetSkipped.value || isCurrentSheetMissing.value) return 0
  const mapping = appendRule.mappings[targetSheetKey(target)] || {}
  return (target.targetFields || []).filter(field => !mapping[field]).length
})

const activeSheetHasDuplicateSource = computed(() => {
  const target = activeTargetSheet.value
  if (!target || isCurrentSheetSkipped.value || isCurrentSheetMissing.value) return false
  const mapping = appendRule.mappings[targetSheetKey(target)] || {}
  const sources = (target.targetFields || []).map(f => mapping[f]).filter(Boolean)
  return new Set(sources).size !== sources.length
})

const newColumnsFor = (sheet: any) => {
  const key = targetSheetKey(sheet)
  const sourceName = sourceSheetByTarget[key] || ''
  if (!sourceName || sourceName === SKIP_SHEET_VALUE) return []
  const source = remoteSourceSheets.value.find(s => s.excelLabel === sourceName)
  if (!source) return []
  const mapping = appendRule.mappings[key] || {}
  const mappedSources = new Set(Object.values(mapping).filter(Boolean))
  return (source.fields || [])
    .map((f: any) => f.name)
    .filter(
      col =>
        !(sheet.targetFields || []).some(
          f => (f || '').replace(/\uFEFF/g, '') === (col || '').replace(/\uFEFF/g, '')
        ) && !mappedSources.has(col)
    )
}

const currentSheetNewColumns = computed(() => {
  const target = activeTargetSheet.value
  if (!target || isCurrentSheetSkipped.value || isCurrentSheetMissing.value) return []
  return newColumnsFor(target)
})

const remoteDiffNotice = computed(() => {
  const missing = activeSheetMissingCount.value
  const news = currentSheetNewColumns.value.length
  return t('data_source.append_missing_hint', { missing, news })
})

const remotePreviewColumns = computed(() => {
  if (!isEdit.value || !appendRule.loaded) return multipleSelection.value
  const source = activeSourceSheet.value
  if (!source) return multipleSelection.value
  return (source.sourceColumns || []).map(field => ({
    key: field,
    dataKey: field,
    title: field,
    width: 150
  }))
})

const remotePreviewData = computed(() => {
  if (!isEdit.value || !appendRule.loaded) return sheetObj.jsonArray || []
  const source = activeSourceSheet.value
  if (!source) return sheetObj.jsonArray || []
  const sourceColumns = source.sourceColumns || []
  const rows = source.data || []
  return rows.map(row => {
    const item = {}
    sourceColumns.forEach((column, index) => {
      item[column] = index < row.length ? row[index] : ''
    })
    return item
  })
})

let time
const initForm = type => {
  appendValidateSuccess.value = false
  appendValidateResult.value = null
  // 初始化表单时作废仍在进行中的追加预览响应，避免旧响应回写到新表单。
  appendPreviewRequestId++
  // 同时作废仍在途的远程文件加载并复位 loading，避免旧文件回写或 loading 卡住。
  remoteLoadRequestId++
  loading.value = false
  remoteMappingTab.value = 'preview'
  Object.assign(appendRule, {
    fileKey: '',
    fileName: '',
    fileFingerprint: '',
    sheets: [],
    mappings: {},
    dedupChecked: false,
    dedupKeys: [],
    incrementalConfirmed: true,
    notify: true,
    missingFields: 0,
    loaded: false
  })
  form.value.configuration = {
    url: '',
    userName: '',
    passwd: '',
    domain: '',
    maxFileSizeMb: 100,
    transferTimeoutSeconds: 120
  }
  form.value.syncSetting = {
    updateType: 'add_scope',
    syncRate: 'RIGHTNOW',
    simpleCronValue: '1',
    simpleCronType: 'minute',
    startTime: '',
    endTime: '',
    endLimit: '0',
    cron: '0 0/1 * * * ? *'
  }
  form.value.type = type

  time = setTimeout(() => {
    clearTimeout(time)
    remoteExcelForm.value.clearValidate()
  }, 0)
}

const handleResize = debounce(() => {
  isResize.value = false
  nextTick(() => {
    isResize.value = true
  })
}, 500)

onMounted(() => {
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
})

watch(
  () => form.value.type,
  val => {
    if (!val.startsWith('API')) {
      rule.value = cloneDeep(defaultRule)
    }
  },
  {
    immediate: true
  }
)

watch(
  () => activeStep.value,
  () => {
    showCron.value = form.value.syncSetting?.syncRate === 'CRON'
  }
)

const submitForm = () => {
  remoteExcelForm.value.clearValidate()
  return remoteExcelForm.value.validate
}

const submitSyncSettingForm = () => {
  dsApiForm.value.clearValidate()
  return dsApiForm.value.validate
}

const validateExcel = () => {
  // 编辑态追加使用追加规则（字段匹配）校验，字段选择表不展示，
  // 不应再按来源 sheet 的 checked 状态拦截“下一步”。
  if (isEdit.value && !isReplaceMode.value) {
    return true
  }
  let selectedSheet = []
  let sheetFileMd5 = []
  let selectNode = state.excelData[0]?.sheets
  if (selectNode === undefined) {
    ElMessage({
      message: t('datasource.file_not_empty'),
      type: 'error'
    })
    return false
  }
  for (let i = 0; i < selectNode.length; i++) {
    if (selectNode[i].sheet) {
      if (selectNode[i].fields.filter(field => field.checked).length == 0) {
        ElMessage({
          message: selectNode[i].excelLabel + t('datasource.api_field_not_empty'),
          type: 'error'
        })
        return false
      }
      for (let j = 0; j < selectNode[i].fields.length; j++) {
        if (
          selectNode[i].fields[j].checked &&
          selectNode[i].fields[j].primaryKey &&
          !selectNode[i].fields[j].length &&
          selectNode[i].fields[j].deExtractType === 0
        ) {
          ElMessage({
            message:
              t('datasource.primary_key_length') +
              selectNode[i].excelLabel +
              ': ' +
              selectNode[i].fields[j].name,
            type: 'error'
          })
          return false
        }
      }
      selectedSheet.push(selectNode[i])
      sheetFileMd5.push(selectNode[i].fieldsMd5)
    }
  }
  if (!selectedSheet.length) {
    ElMessage({
      message: t('dataset.ple_select_excel'),
      type: 'error'
    })
    return false
  }
  return true
}

const buildSourceValidatePayload = () => {
  const fileData = state.excelData?.[0]
  const sheets = (fileData?.sheets || [])
    .filter(sheet => sheet.sheet)
    .map(sheet => ({
      sheetName: sheet.excelLabel,
      fields: (sheet.fields || [])
        .filter(field => field.checked)
        .map(field => ({
          name: field.name || field.originName,
          fieldType: field.fieldType,
          length: field.length,
          primaryKey: field.primaryKey
        }))
    }))
  return {
    fileKey: fileData?.path,
    fileName: fileData?.sheets?.[0]?.fileName || fileData?.excelLabel || '',
    sheets
  }
}

const runSourceValidate = () => {
  const ok = validateExcel()
  if (!ok) {
    appendValidateSuccess.value = false
    sourceValidateResult.value = null
    return Promise.resolve(false)
  }
  sourceValidateResult.value = null
  return validateSourceFile(buildSourceValidatePayload())
    .then(res => {
      if (res?.code !== 0) {
        appendValidateSuccess.value = false
        return false
      }
      const data = res.data
      sourceValidateResult.value = data
      const failed = (data?.sheets || []).some(
        sheet => sheet.status === 'FAILED' || (sheet.errorRows || 0) > 0
      )
      if (failed) {
        appendValidateSuccess.value = false
        ElMessage.error(t('data_source.append_validation_failed'))
        return false
      }
      appendValidateSuccess.value = true
      ElMessage.success(t('data_source.verification_successful'))
      return true
    })
    .catch(() => {
      appendValidateSuccess.value = false
      return false
    })
}

const validateRemoteExcel = () => {
  if (isReplaceMode.value) {
    const runReplaceValidate = () => {
      const ok = validateExcel()
      appendValidateSuccess.value = ok
      if (ok) ElMessage.success(t('data_source.verification_successful'))
      return ok
    }
    const hasData = state.excelData?.[0]?.sheets?.length
    if (!hasData) {
      return loadData().then(loaded => (loaded ? runReplaceValidate() : false))
    }
    return Promise.resolve(runReplaceValidate())
  }
  if (!isEdit.value) {
    const hasData = state.excelData?.[0]?.sheets?.length
    if (!hasData) {
      return loadData().then(loaded => {
        if (!loaded) {
          appendValidateSuccess.value = false
          return false
        }
        return runSourceValidate()
      })
    }
    return runSourceValidate()
  }
  if (!appendRule.loaded || !appendRule.fileKey) {
    return loadData().then(loaded => {
      if (!loaded) return false
      return validateAppendRuleData()
    })
  }
  return validateAppendRuleData()
}

const clearForm = () => {
  state.excelData = []
  remoteSourceSheets.value = []
  activeTab.value = ''
  tabList.value = []
  Object.assign(sheetObj, cloneDeep(defaultSheetObj))
  invalidateValidationState()
  // 清空表单时作废仍在进行中的追加预览响应，避免旧响应回写到已清空的表单。
  appendPreviewRequestId++
  // 同时作废仍在途的远程文件加载并复位 loading，避免旧文件回写或 loading 卡住。
  remoteLoadRequestId++
  loading.value = false
  remoteMappingTab.value = 'preview'
  currentMode.value = 'preview'
  Object.assign(appendRule, {
    fileKey: '',
    fileName: '',
    fileFingerprint: '',
    sheets: [],
    mappings: {},
    dedupChecked: false,
    dedupKeys: [],
    incrementalConfirmed: true,
    notify: true,
    missingFields: 0,
    loaded: false
  })
  return remoteExcelForm.value.clearValidate()
}

const resetForm = () => {
  remoteExcelForm.value.resetFields()
}

const showCron = ref(false)

const onRateChange = () => {
  if (form.value.syncSetting.syncRate === 'SIMPLE') {
    form.value.syncSetting.endLimit = 0
    form.value.syncSetting.endTime = 0
    form.value.syncSetting.cron = ''
  }
  if (form.value.syncSetting.syncRate === 'SIMPLE_CRON') {
    form.value.syncSetting.cron = '0 0/1 * * * ? *'
    form.value.syncSetting.simpleCronType = 'minute'
  }
  if (form.value.syncSetting.syncRate === 'CRON') {
    form.value.syncSetting.cron = '00 00 * ? * * *'
  }
  nextTick(() => {
    showCron.value = form.value.syncSetting.syncRate === 'CRON'
  })
}

const onSimpleCronChange = () => {
  if (form.value.syncSetting.simpleCronType === 'minute') {
    if (form.value.syncSetting.simpleCronValue < 1 || form.value.syncSetting.simpleCronValue > 59) {
      ElMessage.warning(t('cron.minute_limit'))
      form.value.syncSetting.simpleCronValue = 59
    }
    form.value.syncSetting.cron = '0 0/' + form.value.syncSetting.simpleCronValue + ' * * * ? *'
    return
  }
  if (form.value.syncSetting.simpleCronType === 'hour') {
    if (form.value.syncSetting.simpleCronValue < 1 || form.value.syncSetting.simpleCronValue > 23) {
      ElMessage.warning(t('cron.hour_limit'))
      form.value.syncSetting.simpleCronValue = 23
    }
    form.value.syncSetting.cron = '0 0 0/' + form.value.syncSetting.simpleCronValue + ' * * ? *'
    return
  }
  if (form.value.syncSetting.simpleCronType === 'day') {
    if (form.value.syncSetting.simpleCronValue < 1 || form.value.syncSetting.simpleCronValue > 31) {
      ElMessage.warning(t('cron.day_limit'))
      form.value.syncSetting.simpleCronValue = 31
    }
    form.value.syncSetting.cron = '0 0 0 1/' + form.value.syncSetting.simpleCronValue + ' * ? *'
    return
  }
}

const dsApiForm = ref()
const apiRule = {
  'syncSetting.syncRate': [
    {
      required: true,
      message: t('datasource.sync_rate'),
      trigger: 'change'
    }
  ],
  'syncSetting.simpleCronValue': [
    {
      required: true,
      message: t('auth.set_rules'),
      trigger: 'change'
    }
  ],
  'syncSetting.cron': [
    {
      validator: (_rule, value, callback) => {
        callback(hasInvalidCronWeekdayW(value) ? new Error(t('cron.invalid_weekday_w')) : undefined)
      },
      trigger: ['change', 'blur']
    },
    {
      required: true,
      message: t('common.cron_exp'),
      trigger: 'change'
    }
  ],
  'syncSetting.startTime': [
    {
      required: true,
      message: t('datasource.start_time'),
      trigger: 'change'
    }
  ]
}

const handleTabClick = tab => {
  activeTab.value = tab.value
  if (isEdit.value && appendRule.loaded) return
  const sheet = state.excelData[0]?.sheets.find(ele => ele.sheetId === tab.value)
  handleNodeClick(sheet)
}

const handleNodeClick = data => {
  if (data.sheet) {
    Object.assign(sheetObj, data)
    columns.value = generateColumns(data.fields)
    multipleSelection.value = columns.value.filter(item => item.checked)
    currentMode.value = 'preview'
  }
}
const fieldType = {
  TEXT: 'text',
  DATETIME: 'time',
  LONG: 'value',
  DOUBLE: 'value'
}

const generateColumns = (arr: Field[]) =>
  arr.map(ele => ({
    key: ele.originName,
    fieldType: ele.fieldType,
    deExtractType: ele.deExtractType,
    dataKey: ele.originName,
    title: ele.name,
    checked: ele.checked,
    primaryKey: ele.primaryKey,
    length: ele.length,
    width: 150,
    headerCellRenderer: ({ column }) => (
      <div class="flex-align-center icon">
        <ElIcon>
          <Icon>
            {h(iconFieldMap[fieldType[column.fieldType]], {
              class: `svg-icon field-icon-${fieldType[column.fieldType]}`
            })}
          </Icon>
        </ElIcon>
        <span class="ellipsis" title={column.title} style={{ width: '100px' }}>
          {column.title}
        </span>
      </div>
    )
  }))

const loadData = () => {
  // 上一次加载尚未结束时忽略重复触发，避免两次加载互相覆盖。
  if (loading.value) return Promise.resolve(false)
  const requestId = ++remoteLoadRequestId
  return new Promise<boolean>(resolve => {
    remoteExcelForm.value.validate(val => {
      // 校验回调返回时，表单可能已被重置或重新打开，过期调用直接丢弃。
      if (requestId !== remoteLoadRequestId) {
        resolve(false)
        return
      }
      if (!val) {
        resolve(false)
        return
      }
      if (loading.value) {
        resolve(false)
        return
      }
      if (isEdit.value && !isReplaceMode.value) {
        // 新加载开始时先作废旧文件的追加规则，避免后续预览失败时仍沿用旧 fileKey 校验。
        resetAppendPreview()
      }
      const request = JSON.parse(JSON.stringify(form.value.configuration))
      request.userName = Base64.encode(request.userName)
      request.passwd = Base64.encode(request.passwd)
      request.copySourceId = form.value.copySourceId
      request.datasourceId = form.value.id || 0
      request.pid = form.value.pid || 0
      request.editType = form.value.editType
      request.persist = true
      loading.value = true
      loadRemoteFile(request)
        .then(async res => {
          // 表单已被重置/清空或已重新发起加载时，丢弃过期响应。
          if (requestId !== remoteLoadRequestId) {
            resolve(false)
            return
          }
          loading.value = true
          uploadSuccess(res)
          if (isEdit.value && !isReplaceMode.value) {
            await loadAppendPreview(res)
          }
          if (requestId !== remoteLoadRequestId) {
            resolve(false)
            return
          }
          loading.value = false
          resolve(true)
        })
        .catch(error => {
          if (requestId !== remoteLoadRequestId) {
            resolve(false)
            return
          }
          state.excelData = []
          activeTab.value = ''
          tabList.value = []
          Object.assign(sheetObj, cloneDeep(defaultSheetObj))
          // The shared interceptor already reports standard Axios timeouts and HTTP errors.
          // Report transport failures without a response; intentional cancellation stays silent.
          if (
            !error?.response &&
            !error?.message?.includes('timeout of') &&
            ['ERR_NETWORK', 'ECONNABORTED', 'ETIMEDOUT'].includes(error?.code)
          ) {
            ElMessage({
              type: 'error',
              message:
                error.code === 'ETIMEDOUT'
                  ? t('common.timeout_tips')
                  : t('datasource.remote_file_load_interrupted'),
              showClose: true
            })
          }
          loading.value = false
          resolve(false)
        })
    })
  })
}

const uploadSuccess = response => {
  if (!response) {
    state.excelData = []
    activeTab.value = ''
    tabList.value = []
    Object.assign(sheetObj, cloneDeep(defaultSheetObj))
    ElMessage.warning(response.msg)
    return
  }
  if (response?.code !== 0) {
    state.excelData = []
    activeTab.value = ''
    tabList.value = []
    Object.assign(sheetObj, cloneDeep(defaultSheetObj))
    ElMessage.warning(response.msg)
    return
  }
  columns.value = []
  Object.assign(sheetObj, cloneDeep(defaultSheetObj))
  multipleSelection.value = []
  uploading.value = false
  if (!form.value.name) {
    form.value.name = response.data.excelLabel
  }
  remoteSourceSheets.value = response.data.sheets || []
  state.excelData = [response.data]
  if (isEdit.value && !isReplaceMode.value) {
    // 编辑态追加：目标表 tabs 由 loadAppendPreview 设置，这里先不展示来源 Sheet tabs，避免 7 个 Sheet 闪跳成目标表数量。
    return
  }
  tabList.value = response.data.sheets.map(ele => {
    const { sheetId, tableName, newSheet } = ele
    return {
      value: sheetId,
      label: tableName,
      newSheet: newSheet
    }
  })
  const [sheet] = tabList.value
  sheet && handleTabClick(sheet)
}

const loadAppendPreview = async response => {
  if (!response?.data?.path) return
  const requestId = resetAppendPreview()
  const fileKey = response.data.path
  const fileName =
    response.data?.sheets?.[0]?.fileName ||
    response.data?.fileName ||
    response.data?.excelLabel ||
    ''
  let confirmedMappings = []
  let confirmedSheets = []
  if (isEdit.value && form.value.id) {
    try {
      const ruleRes = await getAppendRule(form.value.id)
      // 规则获取期间又发起了新的加载请求，丢弃本次过期结果。
      if (requestId !== appendPreviewRequestId) return
      if (ruleRes?.code === 0 && ruleRes.data) {
        form.value.configuration.excelAppendRule = JSON.stringify(ruleRes.data)
        confirmedMappings = (ruleRes.data?.sheets || []).flatMap(sheet =>
          (sheet.mappings || []).map(mapping => ({
            targetField: mapping.targetField,
            sourceColumn: mapping.sourceColumn
          }))
        )
        confirmedSheets = ruleRes.data?.sheets || []
      }
    } catch (e) {
      // 读取已有规则失败时，按无确认映射处理
    }
  }
  if (requestId !== appendPreviewRequestId) return
  return previewAppend({
    datasourceId: form.value.id || 0,
    fileKey,
    fileName: fileName || undefined,
    confirmedMappings,
    confirmedSheets
  })
    .then(pr => {
      // 预览响应返回时，如果已经不是最新一次加载，则整份丢弃，避免旧响应覆盖新结果。
      if (requestId !== appendPreviewRequestId) return
      if (pr?.code !== 0) {
        // 最新一次预览业务失败：保持清理后的空状态，不允许沿用旧文件校验。
        resetAppendPreview()
        return
      }
      const sheetList = pr.data?.sheets || []
      const mappings: Record<string, Record<string, string>> = {}
      let missing = 0
      for (const sheet of sheetList) {
        const key = targetSheetKey(sheet)
        mappings[key] = {}
        for (const m of sheet.mappings || []) {
          mappings[key][m.targetField] = m.sourceColumn
        }
        missing += (sheet.missingFields || []).length
      }
      // 文件标识、文件名、指纹、Sheet 与映射一次性原子切换，避免交叉拼接。
      Object.assign(appendRule, {
        fileKey,
        fileName,
        fileFingerprint: pr.data?.fileFingerprint || '',
        sheets: sheetList,
        mappings,
        missingFields: missing,
        dedupChecked: false,
        dedupKeys: sheetList[0]?.primaryKeys?.length ? [...sheetList[0].primaryKeys] : [],
        loaded: true
      })
      for (const key of Object.keys(sourceSheetByTarget)) delete sourceSheetByTarget[key]
      for (const sheet of sheetList) {
        sourceSheetByTarget[targetSheetKey(sheet)] = sheet.sheetName || ''
      }
      const targetTabs = sheetList.map(sheet => ({
        value: targetSheetKey(sheet),
        label: targetSheetKey(sheet)
      }))
      tabList.value = targetTabs
      if (targetTabs.length) activeTab.value = targetTabs[0].value
    })
    .catch(() => {
      // 最新一次预览失败或超时：保持 appendRule 已作废（fileKey 为空、loaded=false），
      // 后续 validateRemoteExcel 会重新触发加载，而不是沿用旧文件校验。
      if (requestId !== appendPreviewRequestId) return
      resetAppendPreview()
    })
}

const recomputeMissingFields = () => {
  let missing = 0
  for (const sheet of appendRule.sheets) {
    const mapping = appendRule.mappings[targetSheetKey(sheet)] || {}
    missing += (sheet.targetFields || []).filter(field => !mapping[field]).length
  }
  appendRule.missingFields = missing
  invalidateValidationState()
}

const applyDefaultMappings = (target: any, sourceColumns: string[]) => {
  const mapping = appendRule.mappings[targetSheetKey(target)]
  if (!mapping) return
  for (const key of Object.keys(mapping)) delete mapping[key]
  for (const field of target.targetFields || []) {
    const source =
      sourceColumns.find(
        s => (s || '').replace(/\uFEFF/g, '') === (field || '').replace(/\uFEFF/g, '')
      ) || ''
    mapping[field] = source
  }
}

const setAppendMapping = (sheetName: string, target: string, source: string) => {
  appendRule.mappings[sheetName][target] = source
  recomputeMissingFields()
}

const onSourceSheetChange = (sheetName: string) => {
  const target = activeTargetSheet.value
  if (!target) return
  const key = targetSheetKey(target)
  sourceSheetByTarget[key] = sheetName
  if (sheetName === SKIP_SHEET_VALUE) {
    recomputeMissingFields()
    return
  }
  if (target.status === 'MISSING_SHEET') target.status = 'MATCHED'
  const source = remoteSourceSheets.value.find(s => s.excelLabel === sheetName)
  if (source?.fields) {
    applyDefaultMappings(
      target,
      source.fields.map((f: any) => f.name)
    )
  }
  recomputeMissingFields()
}

const changeCurrentMode = val => {
  currentMode.value = val
  if (val === 'select') {
    nextTick(() => {
      initMultipleTable.value = true
      for (let i = 0; i < columns.value.length; i++) {
        if (columns.value[i].checked) {
          multipleTable?.value?.toggleRowSelection(columns.value[i], true)
        }
      }
      initMultipleTable.value = false
    })
  } else {
    const sheet = state.excelData[0]?.sheets.find(ele => ele.sheetId === activeTab.value)
    handleNodeClick(sheet)
  }
}

const handleSelectionChange = val => {
  if (!initMultipleTable.value) {
    multipleSelection.value = val
    multipleSelection.value.forEach(row => {
      row.checked = true
    })
    columns.value.forEach(row => {
      let item
      for (let i = 0; i < multipleSelection.value.length; i++) {
        if (row.dataKey === multipleSelection.value[i].dataKey) {
          item = multipleSelection.value[i]
        }
      }
      if (item) {
        row.checked = item.checked
      } else {
        row.checked = false
      }
    })

    const sheet = state.excelData[0]?.sheets.find(ele => ele.sheetId === activeTab.value)
    sheet.fields.forEach(row => {
      let item
      for (let i = 0; i < multipleSelection.value.length; i++) {
        if (row.originName === multipleSelection.value[i].dataKey) {
          item = multipleSelection.value[i]
        }
      }
      if (item) {
        row.checked = item.checked
      } else {
        row.checked = false
      }
    })
  }
}

const lengthChange = val => {
  const sheet = state.excelData[0]?.sheets.find(ele => ele.sheetId === activeTab.value)
  sheet.fields.forEach(row => {
    if (row.originName === val.dataKey) {
      row.length = val.length
    }
  })
}

const primaryKeyChange = val => {
  const sheet = state.excelData[0]?.sheets.find(ele => ele.sheetId === activeTab.value)
  sheet.fields.forEach(row => {
    if (row.originName === val.dataKey) {
      row.primaryKey = val.primaryKey
    }
  })
}

const disabledFieldLength = item => {
  if (!item.checked) {
    return true
  }
  if (item.deExtractType !== 0) {
    return true
  }
}

const saveExcelDs = (params, successCb, finallyCb) => {
  let validate = true
  let selectedSheet = []
  let sheetFileMd5 = []
  let effectExtField = false
  let changeFiled = false
  let selectNode = state.excelData[0]?.sheets
  // 编辑态追加模式使用追加规则（字段匹配）校验，字段选择表不展示，
  // 不应再按来源 sheet 的 checked 状态拦截保存。
  if (!(isEdit.value && !isReplaceMode.value)) {
    for (let i = 0; i < selectNode.length; i++) {
      if (selectNode[i].sheet) {
        if (selectNode[i].effectExtField) {
          effectExtField = true
        }
        if (selectNode[i].changeFiled) {
          changeFiled = true
        }
        if (selectNode[i].fields.filter(field => field.checked).length == 0) {
          ElMessage({
            message: selectNode[i].excelLabel + t('datasource.api_field_not_empty'),
            type: 'error'
          })
          finallyCb?.()
          return
        }
        for (let j = 0; j < selectNode[i].fields.length; j++) {
          if (
            selectNode[i].fields[j].checked &&
            selectNode[i].fields[j].primaryKey &&
            !selectNode[i].fields[j].length &&
            selectNode[i].fields[j].deExtractType === 0
          ) {
            ElMessage({
              message:
                t('datasource.primary_key_length') +
                selectNode[i].excelLabel +
                ': ' +
                selectNode[i].fields[j].name,
              type: 'error'
            })
            finallyCb?.()
            return
          }
        }
        selectedSheet.push(selectNode[i])
        sheetFileMd5.push(selectNode[i].fieldsMd5)
      }
    }
    if (!selectedSheet.length) {
      ElMessage({
        message: t('dataset.ple_select_excel'),
        type: 'error'
      })
      finallyCb?.()
      return
    }
  }
  if (!validate) {
    finallyCb?.()
    return
  }

  let table = {}
  if (params) {
    form.value.name = params.name
  }
  if (!isEdit.value || isReplaceMode.value) {
    form.value.configuration.sheets = selectedSheet
  }
  if (!props.form.id) {
    table = {
      id: props.form.id,
      name: props.form.name,
      type: 'ExcelRemote',
      configuration: JSON.parse(JSON.stringify(form.value.configuration)),
      editType: 0
    }
  } else {
    table = {
      id: props.form.id,
      name: props.form.name,
      type: 'ExcelRemote',
      configuration: JSON.parse(JSON.stringify(form.value.configuration)),
      editType: props.form.editType ? props.form.editType : 0
    }
  }
  table.copySourceId = form.value.copySourceId
  table.syncSetting = form.value.syncSetting
  if (props.form.editType === 0 && props.form.id && (effectExtField || changeFiled)) {
    ElMessageBox.confirm(t('deDataset.replace_the_data'), {
      confirmButtonText: t('dataset.confirm'),
      tip: t('data_source.to_replace_it'),
      cancelButtonText: 'Cancel',
      confirmButtonType: 'primary',
      type: 'warning',
      autofocus: false,
      showClose: false,
      callback: (action: Action) => {
        if (action === 'confirm') {
          saveExcelData(sheetFileMd5, table, params, successCb, finallyCb)
        }
      }
    })
  } else {
    saveExcelData(sheetFileMd5, table, params, successCb, finallyCb)
  }
}

const fieldOptions = [
  { label: t('dataset.text'), value: 0 },
  { label: t('dataset.value'), value: 2 },
  {
    label: t('dataset.value') + '(' + t('dataset.float') + ')',
    value: 3
  }
]

const deExtractTypeChange = item => {
  item.deType = item.deExtractType
  const sheet = state.excelData[0]?.sheets.find(ele => ele.sheetId === activeTab.value)
  sheet.fields.forEach(row => {
    if (row.originName === item.dataKey) {
      row.deExtractType = item.deExtractType
      row.deType = item.deExtractType
      row.fieldType = fieldTypeToStr[item.deExtractType]
    }
  })
}

const fieldTypeToStr = {
  0: 'TEXT',
  2: 'LONG',
  3: 'DOUBLE'
}
const buildAppendRuleSheets = () => {
  return appendRule.sheets
    .filter(sheet => !isSkippedTarget(targetSheetKey(sheet)))
    .map(sheet => {
      const key = targetSheetKey(sheet)
      const mapping = appendRule.mappings[key] || {}
      return {
        targetSheetName: key || undefined,
        sheetName: sourceSheetByTarget[key] || '',
        mappings: Object.keys(mapping).map(targetField => ({
          targetField,
          sourceColumn: mapping[targetField]
        }))
      }
    })
}

const buildInitialRuleSheets = () => {
  const sheets = state.excelData?.[0]?.sheets || []
  return sheets
    .filter(sheet => sheet.sheet)
    .map(sheet => ({
      sheetName: sheet.excelLabel,
      mappings: (sheet.fields || [])
        .filter(field => field.checked)
        .map(field => ({
          targetField: field.name,
          sourceColumn: field.name
        }))
    }))
}

const buildExistingRuleSheets = () => {
  try {
    const rule = form.value.configuration?.excelAppendRule
    const parsed = typeof rule === 'string' ? JSON.parse(rule) : rule
    return parsed?.sheets || []
  } catch (e) {
    return []
  }
}

const buildAppendRulePayload = (datasourceId: string | number | null) => {
  const sheets = appendRule.loaded
    ? buildAppendRuleSheets()
    : isEdit.value
    ? buildExistingRuleSheets()
    : buildInitialRuleSheets()
  return {
    datasourceId,
    cron: form.value.syncSetting.cron,
    dedupRule:
      appendRule.dedupChecked && appendRule.dedupKeys.length
        ? { keys: appendRule.dedupKeys }
        : null,
    sheets,
    version: currentAppendRuleVersion.value
  }
}

const readAppendRuleVersion = (savedDs: any) => {
  try {
    const config =
      typeof savedDs?.configuration === 'string'
        ? JSON.parse(savedDs.configuration)
        : savedDs?.configuration
    const rule =
      typeof config?.excelAppendRule === 'string'
        ? JSON.parse(config.excelAppendRule)
        : config?.excelAppendRule
    return rule?.version || 1
  } catch (e) {
    return 1
  }
}

const validateAppendRuleData = () => {
  const requestId = ++validationRequestId
  appendValidateResult.value = null
  appendValidateSuccess.value = false
  if (!appendRule.loaded || !appendRule.fileKey) {
    ElMessage.warning(t('datasource.load_data'))
    return Promise.resolve(false)
  }
  const hasAppendableSheets = appendRule.sheets.some(
    sheet => !isSkippedTarget(targetSheetKey(sheet))
  )
  if (!hasAppendableSheets) {
    ElMessage.warning(t('data_source.append_nothing'))
    appendValidateSuccess.value = false
    return Promise.resolve(false)
  }
  const missingTargetIndex = appendRule.sheets.findIndex(sheet => {
    const key = targetSheetKey(sheet)
    if (isSkippedTarget(key)) return false
    return (
      sheet.status === 'MISSING_SHEET' ||
      !sourceSheetByTarget[key] ||
      !(sheet.targetFields || []).length
    )
  })
  if (missingTargetIndex >= 0) {
    const sheet = appendRule.sheets[missingTargetIndex]
    ElMessage.warning(
      t('data_source.append_missing_target_sheet', { sheet: targetSheetKey(sheet) })
    )
    appendValidateSuccess.value = false
    remoteMappingTab.value = 'mapping'
    if (tabList.value[missingTargetIndex]) {
      handleTabClick(tabList.value[missingTargetIndex])
    }
    return Promise.resolve(false)
  }
  const diffIndex = appendRule.sheets.findIndex(sheet => {
    const key = targetSheetKey(sheet)
    if (isSkippedTarget(key)) return false
    const mapping = appendRule.mappings[key] || {}
    return (sheet.targetFields || []).some(field => !mapping[field])
  })
  if (diffIndex >= 0) {
    const sheet = appendRule.sheets[diffIndex]
    const key = targetSheetKey(sheet)
    const mapping = appendRule.mappings[key] || {}
    const missing = (sheet.targetFields || []).filter(field => !mapping[field]).length
    const news = newColumnsFor(sheet).length
    ElMessage.warning(t('data_source.append_missing_hint', { missing, news }))
    appendValidateSuccess.value = false
    remoteMappingTab.value = 'mapping'
    if (tabList.value[diffIndex]) {
      handleTabClick(tabList.value[diffIndex])
    }
    return Promise.resolve(false)
  }
  const duplicateIndex = appendRule.sheets.findIndex(sheet => {
    const key = targetSheetKey(sheet)
    if (isSkippedTarget(key)) return false
    const mapping = appendRule.mappings[key] || {}
    const sources = (sheet.targetFields || []).map(field => mapping[field]).filter(Boolean)
    return new Set(sources).size !== sources.length
  })
  if (duplicateIndex >= 0) {
    ElMessage.warning(t('data_source.append_duplicate_source'))
    appendValidateSuccess.value = false
    remoteMappingTab.value = 'mapping'
    if (tabList.value[duplicateIndex]) {
      handleTabClick(tabList.value[duplicateIndex])
    }
    return Promise.resolve(false)
  }
  return validateAppend({
    datasourceId: form.value.id || 0,
    fileKey: appendRule.fileKey,
    fileName: appendRule.fileName || undefined,
    fileFingerprint: appendRule.fileFingerprint,
    force: false,
    sheets: buildAppendRuleSheets()
  }).then(res => {
    if (requestId !== validationRequestId) return false
    if (res?.code !== 0) return false
    appendValidateResult.value = res.data
    const failed = (res.data?.sheets || []).some(
      sheet => sheet.status === 'FAILED' || (sheet.errorRows || 0) > 0
    )
    if (failed) {
      appendValidateSuccess.value = false
      ElMessage.error(t('data_source.append_validation_failed'))
      return false
    }
    appendValidateSuccess.value = true
    ElMessage.success(t('data_source.verification_successful'))
    return true
  })
}

const saveExcelData = (sheetFileMd5, table, params, successCb, finallyCb) => {
  for (let i = 0; i < table.configuration.sheets.length; i++) {
    table.configuration.sheets[i].data = []
    table.configuration.sheets[i].jsonArray = []
  }
  if (form.value.syncSetting.updateType === 'add_scope') {
    const appendRuleJson = JSON.stringify(buildAppendRulePayload(table.id || form.value.id || null))
    table.configuration.excelAppendRule = appendRuleJson
    form.value.configuration.excelAppendRule = appendRuleJson
  }
  table.configuration = Base64.encode(JSON.stringify(table.configuration))
  table.syncSetting.startTime = new Date(table.syncSetting.startTime).getTime()
  table.syncSetting.endTime = new Date(table.syncSetting.endTime).getTime()
  let method = save
  if (!table.id || table.id === '0') {
    delete table.id
    table.pid = params.pid
  } else {
    method = update
  }
  if (loading.value) return
  loading.value = true
  method(table)
    .then(res => {
      emitter.emit('showFinishPage', res)
      const afterSave = () => successCb?.()
      if (form.value.syncSetting.updateType === 'add_scope') {
        afterSave()
      } else {
        ElMessage({
          message: t('commons.save_success'),
          type: 'success'
        })
        afterSave()
      }
    })
    .finally(() => {
      finallyCb?.()
      loading.value = false
    })
}

const resetAppendValidate = () => {
  appendValidateSuccess.value = false
  appendValidateResult.value = null
  remoteMappingTab.value = 'preview'
}

defineExpose({
  submitForm,
  resetForm,
  initForm,
  clearForm,
  submitSyncSettingForm,
  validateExcel,
  saveExcelDs,
  validateAppendRuleData,
  validateRemoteExcel,
  resetAppendValidate,
  appendValidateSuccess
})
</script>

<template>
  <div class="editor-detail">
    <div class="detail-inner create-dialog">
      <div class="info-update">
        <div :class="activeStep === 1 && 'active'" class="info-text">
          {{ t('data_source.source_configuration_information') }}
        </div>
        <div class="update-info-line"></div>
        <div :class="activeStep === 2 && 'active'" class="update-text">
          {{ t('data_source.data_update_settings') }}
        </div>
      </div>
      <div class="title-form_primary base-info" v-show="activeStep !== 2">
        {{ t('datasource.basic_info') }}
      </div>
      <el-form
        ref="remoteExcelForm"
        @submit.prevent
        :model="form"
        :rules="rule"
        label-width="180px"
        label-position="top"
        require-asterisk-position="right"
        v-loading="loading"
        v-show="activeStep !== 2"
      >
        <el-form-item
          :label="t('data_source.data_source_name')"
          prop="name"
          v-show="activeStep !== 2"
        >
          <el-input
            v-model="form.name"
            autocomplete="off"
            :placeholder="t('data_source.data_source_name_de')"
          />
        </el-form-item>
        <el-form-item
          :label="t('datasource.remote_excel_url')"
          prop="configuration.url"
          v-show="activeStep !== 2"
        >
          <el-input
            v-model="form.configuration.url"
            autocomplete="off"
            :placeholder="t('datasource.remote_excel_url_placeholder')"
          />
        </el-form-item>
        <el-form-item :label="t('datasource.username')" v-show="activeStep !== 2">
          <el-input
            v-model="form.configuration.userName"
            autocomplete="off"
            :placeholder="t('datasource.please_input_user_name')"
          />
        </el-form-item>
        <el-form-item :label="t('datasource.password')" v-show="activeStep !== 2">
          <CustomPassword
            :reveal-resource-id="form.id"
            reveal-secret-type="DATASOURCE_REMOTE_PASSWORD"
            :placeholder="t('common.inputText') + t('common.empty') + t('datasource.password')"
            show-password
            type="password"
            v-model="form.configuration.passwd"
          />
        </el-form-item>
        <el-form-item
          v-if="/^smb:\/\//i.test(form.configuration.url?.trim() || '')"
          v-show="activeStep !== 2"
          :label="t('datasource.smb_domain')"
        >
          <el-input
            v-model="form.configuration.domain"
            autocomplete="off"
            :placeholder="t('datasource.smb_domain_placeholder')"
          />
        </el-form-item>
        <remote-transfer-settings
          v-show="activeStep !== 2"
          v-model:model="form.configuration"
          file
          prefix="configuration."
        />
        <el-form-item :label="t('datasource.update_type')" prop="syncSetting.updateType">
          <el-radio-group v-model="form.syncSetting.updateType">
            <el-radio label="add_scope"> {{ t('data_source.append_data') }}</el-radio>
            <el-radio label="all_scope">{{ t('data_source.replace_data') }}</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-show="activeStep !== 2">
          <el-button type="primary" @click="loadData()">
            {{ t('datasource.load_data') }}
          </el-button>
        </el-form-item>
      </el-form>
      <template v-if="activeTab">
        <div class="title-form_primary" v-show="activeStep !== 2">
          {{ t('chart.data_preview') }}
        </div>
        <SheetTabs
          v-show="activeStep !== 2"
          :activeTab="activeTab"
          :error-map="sheetErrorMap"
          @tab-click="handleTabClick"
          :tab-list="tabList"
        ></SheetTabs>

        <div
          v-if="appendRule.loaded && appendRule.sheets.length && isEdit && !isReplaceMode"
          class="remote-mapping-tabs"
          v-show="activeStep !== 2"
        >
          <div class="preview-actions">
            <div class="inline-tabs">
              <button
                :class="remoteMappingTab === 'preview' ? 'active' : ''"
                @click="remoteMappingTab = 'preview'"
              >
                {{ t('chart.data_preview') }}
              </button>
              <button
                :class="remoteMappingTab === 'mapping' ? 'active' : ''"
                @click="remoteMappingTab = 'mapping'"
              >
                {{ t('data_source.append_field_mapping') }}
                <span v-if="activeSheetMissingCount > 0" class="small-error">{{
                  activeSheetMissingCount
                }}</span>
              </button>
            </div>
            <span class="spacer" />
          </div>
          <div v-if="isCurrentSheetSkipped" class="append-notice warning">
            <component :is="icon_info_outlined" class="notice-icon" />
            <span>{{ t('data_source.append_sheet_skipped_hint') }}</span>
          </div>
          <div v-else-if="isCurrentSheetMissing" class="append-notice error">
            <component :is="icon_warning_colorful_red" class="notice-icon" />
            <span>{{ t('data_source.append_source_sheet_missing') }}</span>
            <el-button
              v-if="remoteMappingTab === 'preview'"
              link
              class="handle-diff"
              @click="remoteMappingTab = 'mapping'"
            >
              {{ t('data_source.append_handle_diff') }}
            </el-button>
          </div>
          <div
            v-else-if="activeSheetMissingCount > 0 || activeSheetHasDuplicateSource"
            class="append-notice error"
          >
            <component :is="icon_warning_colorful_red" class="notice-icon" />
            <span>{{
              activeSheetMissingCount > 0
                ? remoteDiffNotice
                : t('data_source.append_duplicate_source')
            }}</span>
            <el-button
              v-if="remoteMappingTab === 'preview'"
              link
              class="handle-diff"
              @click="remoteMappingTab = 'mapping'"
            >
              {{ t('data_source.append_handle_diff') }}
            </el-button>
          </div>
          <div v-else-if="currentSheetNewColumns.length" class="append-notice warning">
            <component :is="icon_info_outlined" class="notice-icon" />
            <span>{{
              t('data_source.append_new_columns_ignored', {
                columns: currentSheetNewColumns.join('、')
              })
            }}</span>
          </div>
          <div
            v-if="remoteMappingTab === 'mapping' && activeTargetSheet"
            class="append-mapping-block"
          >
            <div class="remote-sheet-map">
              <span
                >{{ t('data_source.append_target_table')
                }}{{ targetSheetKey(activeTargetSheet) }}</span
              >
              <span>{{ t('data_source.append_source_sheet') }}</span>
              <el-select
                :model-value="activeSourceSheetName"
                :class="['sheet-select', { 'is-error': isCurrentSheetMissing }]"
                :placeholder="t('data_source.append_select_sheet')"
                @change="onSourceSheetChange"
              >
                <el-option
                  :key="SKIP_SHEET_VALUE"
                  :label="t('data_source.append_source_sheet_none')"
                  :value="SKIP_SHEET_VALUE"
                />
                <el-option
                  v-for="s in remoteSourceSheets"
                  :key="s.excelLabel"
                  :label="s.excelLabel"
                  :value="s.excelLabel"
                />
              </el-select>
            </div>
            <div class="append-mapping-sheet">
              <FieldMappingTable
                v-if="!isCurrentSheetSkipped"
                :target-fields="activeTargetSheet.targetFields"
                :source-columns="activeSourceSheet?.sourceColumns || []"
                :mapping="appendRule.mappings[targetSheetKey(activeTargetSheet)]"
                :field-types="activeTargetSheet.targetFieldTypes"
                @change="
                  (target, source) =>
                    setAppendMapping(targetSheetKey(activeTargetSheet), target, source)
                "
              />
            </div>
          </div>
        </div>

        <div class="table-select_mode" v-if="!isEdit || isReplaceMode" v-show="activeStep !== 2">
          <div class="btn-select">
            <el-button
              @click="changeCurrentMode('preview')"
              :class="[currentMode === 'preview' && 'is-active']"
              text
            >
              {{ t('chart.data_preview') }}
            </el-button>
            <el-button
              @click="changeCurrentMode('select')"
              :class="[currentMode === 'select' && 'is-active']"
              text
            >
              {{ t('data_set.field_selection') }}
            </el-button>
          </div>
        </div>
        <div
          class="info-table"
          :class="(!isEdit || isReplaceMode) && 'info-table_height'"
          v-if="isResize"
          v-show="activeStep !== 2 && (!isEdit || isReplaceMode || remoteMappingTab === 'preview')"
        >
          <el-auto-resizer v-if="currentMode === 'preview'">
            <template #default="{ height, width }">
              <el-table-v2
                :columns="isEdit ? remotePreviewColumns : multipleSelection"
                header-class="excel-header-cell"
                :data="isEdit ? remotePreviewData : sheetObj.jsonArray"
                :width="width"
                :height="height"
                fixed
              />
            </template>
          </el-auto-resizer>
          <el-table
            header-class="header-cell"
            v-else
            ref="multipleTable"
            :data="columns"
            style="width: 100%"
            @selection-change="handleSelectionChange"
          >
            <el-table-column type="selection" width="55" />
            <el-table-column :label="t('data_set.field_name')">
              <template #default="scope">{{ scope.row.title }}</template>
            </el-table-column>

            <el-table-column prop="deExtractType" :label="t('datasource.target_field_type')">
              <template #default="scope">
                <el-select
                  v-model="scope.row.deExtractType"
                  class="select-type"
                  style="display: inline-block; width: 120px"
                  @change="deExtractTypeChange(scope.row)"
                >
                  <template #prefix>
                    <el-icon>
                      <Icon :className="`field-icon-${fieldTypeLowercase[scope.row.deExtractType]}`"
                        ><component
                          class="svg-icon"
                          :class="`field-icon-${fieldTypeLowercase[scope.row.deExtractType]}`"
                          :is="iconFieldMap[fieldTypeLowercase[scope.row.deExtractType]]"
                        ></component
                      ></Icon>
                    </el-icon>
                  </template>
                  <el-option
                    v-for="item in fieldOptions"
                    :key="item.value"
                    :label="item.label"
                    :value="item.value"
                  >
                    <span style="float: left">
                      <el-icon>
                        <Icon :className="`field-icon-${fieldTypeLowercase[item.value]}`"
                          ><component
                            class="svg-icon"
                            :class="`field-icon-${fieldTypeLowercase[item.value]}`"
                            :is="iconFieldMap[fieldTypeLowercase[item.value]]"
                          ></component
                        ></Icon>
                      </el-icon>
                    </span>
                    <span style="float: left; font-size: 12px; color: #8492a6">{{
                      item.label
                    }}</span>
                  </el-option>
                </el-select>
              </template>
            </el-table-column>

            <el-table-column :label="t('datasource.source_field_type')">
              <template #default="scope">
                <div class="flex-align-center">
                  <el-icon>
                    <Icon>
                      <component
                        :class="`svg-icon field-icon-${fieldType[scope.row.fieldType]}`"
                        :is="iconFieldMap[fieldType[scope.row.fieldType]]"
                      ></component>
                    </Icon>
                  </el-icon>

                  {{ t(`dataset.${fieldType[scope.row.fieldType]}`) }}
                </div>
              </template>
            </el-table-column>
            <el-table-column
              prop="length"
              :label="t('datasource.length')"
              v-if="form.editType === 0"
            >
              <template #default="scope">
                <el-input-number
                  :disabled="disabledFieldLength(scope.row)"
                  v-model="scope.row.length"
                  autocomplete="off"
                  step-strictly
                  class="text-left edit-all-line"
                  :min="1"
                  :max="512"
                  :placeholder="t('common.inputText')"
                  controls-position="right"
                  type="number"
                  @change="lengthChange(scope.row)"
                />
              </template>
            </el-table-column>
            <el-table-column
              prop="primaryKey"
              class-name="checkbox-table"
              :label="t('datasource.set_key')"
              width="100"
              v-if="form.editType === 0 && isSupportSetKey"
            >
              <template #default="scope">
                <el-checkbox
                  :key="scope.row.dataKey"
                  v-model="scope.row.primaryKey"
                  :disabled="!scope.row.checked"
                  @change="primaryKeyChange(scope.row)"
                >
                </el-checkbox>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </template>
      <el-form
        @submit.prevent
        ref="dsApiForm"
        :model="form"
        style="margin-top: 24px"
        :rules="apiRule"
        label-width="180px"
        label-position="top"
        require-asterisk-position="right"
      >
        <el-form-item
          :label="t('datasource.sync_rate')"
          prop="syncSetting.syncRate"
          v-if="activeStep === 2"
        >
          <el-radio-group v-model="form.syncSetting.syncRate" @change="onRateChange">
            <el-radio label="RIGHTNOW">{{ t('data_source.update_now') }}</el-radio>
            <el-radio label="CRON">{{ t('datasource.cron_config') }}</el-radio>
            <el-radio label="SIMPLE_CRON">{{ t('datasource.simple_cron') }}</el-radio>
          </el-radio-group>
        </el-form-item>
        <div
          v-if="activeStep === 2 && form.syncSetting.syncRate !== 'RIGHTNOW'"
          class="execute-rate-cont"
        >
          <el-form-item
            :label="t('auth.set_rules')"
            v-if="form.syncSetting.syncRate === 'SIMPLE_CRON'"
            prop="syncSetting.simpleCronValue"
          >
            <div class="simple-cron">
              {{ t('common.every') }}
              <el-input-number
                v-model="form.syncSetting.simpleCronValue"
                controls-position="right"
                :min="1"
                @change="onSimpleCronChange()"
              />
              <el-select
                v-model="form.syncSetting.simpleCronType"
                filterable
                @change="onSimpleCronChange()"
              >
                <el-option :label="t('common.minute')" value="minute" />
                <el-option :label="t('common.hour')" value="hour" />
                <el-option :label="t('common.day')" value="day" />
              </el-select>
              {{ t('data_source.update_once') }}
            </div>
          </el-form-item>
          <el-form-item v-if="form.syncSetting.syncRate === 'CRON'" prop="syncSetting.cron">
            <el-popover :width="834" v-model="cronEdit" trigger="click">
              <template #default>
                <div style="width: 814px; height: 450px; overflow-y: auto">
                  <cron
                    v-if="showCron"
                    v-model="form.syncSetting.cron"
                    :is-rate="form.syncRate === 'CRON'"
                    @close="cronEdit = false"
                  />
                </div>
              </template>
              <template #reference>
                <el-input v-model="form.syncSetting.cron" @click="cronEdit = true" />
              </template>
            </el-popover>
          </el-form-item>
          <el-form-item
            v-if="form.syncSetting.syncRate !== 'RIGHTNOW'"
            :label="t('datasource.start_time')"
            prop="syncSetting.startTime"
          >
            <el-date-picker
              v-model="form.syncSetting.startTime"
              class="de-date-picker"
              :prefix-icon="icon_calendar_outlined"
              type="datetime"
              :placeholder="t('datasource.start_time')"
            />
          </el-form-item>
          <el-form-item
            v-if="form.syncSetting.syncRate !== 'RIGHTNOW'"
            :label="t('datasource.end_time')"
            prop="syncSetting.endLimit"
          >
            <div style="width: 100%">
              <el-date-picker
                v-model="form.syncSetting.endTime"
                class="de-date-picker"
                :prefix-icon="icon_calendar_outlined"
                type="datetime"
                :placeholder="t('datasource.end_time')"
              />
            </div>
          </el-form-item>
        </div>
      </el-form>
    </div>
  </div>
</template>

<style lang="less" scoped>
.editor-detail {
  width: 100%;
  display: flex;
  justify-content: center;
  .ed-radio {
    height: 22px;
  }

  .mb16 {
    :deep(.ed-form-item) {
      margin-bottom: 16px;
    }
  }

  .execute-rate-cont {
    border-radius: 6px;
    margin-top: -8px;
  }

  .remote-mapping-tabs {
    margin-top: 12px;
  }

  .append-notice {
    display: flex;
    align-items: flex-start;
    gap: 8px;
    padding: 9px 12px;
    border-radius: 4px;
    font-size: 13px;
    line-height: 22px;
    margin-bottom: 12px;

    > span {
      min-width: 0;
      flex: 1;
    }

    .notice-icon {
      display: block;
      width: 16px;
      height: 16px;
      margin-top: 2px;
      flex-shrink: 0;
    }

    &.error {
      background: #fff1f0;
      color: #a83630;
    }

    &.warning {
      background: #fff8e9;
      color: #976115;
    }
  }

  .handle-diff {
    padding: 0;
    font-size: 13px;
    min-height: 20px;
    color: #3370ff;
  }

  .preview-actions {
    display: flex;
    align-items: center;
    min-height: 48px;
    gap: 16px;
  }

  .inline-tabs {
    display: flex;
    align-items: center;
  }

  .inline-tabs button {
    font-size: 14px;
    color: #646a73;
    padding: 0 12px;
    border: 0;
    border-right: 1px solid #dee0e3;
    background: transparent;
    line-height: 18px;
    height: 18px;
    cursor: pointer;
  }

  .inline-tabs button:first-child {
    padding-left: 0;
  }

  .inline-tabs button:last-child {
    border-right: 0;
  }

  .inline-tabs button.active {
    color: #3370ff;
  }

  .small-error {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    min-width: 16px;
    height: 16px;
    margin-left: 4px;
    border-radius: 9px;
    background: #fff0ef;
    color: #d83931;
    font-size: 11px;
  }

  .append-validate-success {
    margin-bottom: 16px;
    padding: 9px 12px;
    border-radius: 4px;
    background: #edf9f2;
    color: #277751;
    font-size: 13px;
    line-height: 22px;
  }

  .append-rule-text {
    font-size: 13px;
    color: #646a73;
    line-height: 22px;
  }
  .append-rule-text.muted {
    color: #8f959e;
  }
  .append-shared-note {
    margin-top: 16px;
  }
  .append-dedup-select {
    width: 240px;
    margin-left: 12px;
  }
  .append-mapping-block {
    width: 100%;
  }

  .remote-sheet-map {
    display: flex;
    align-items: center;
    gap: 16px;
    min-height: 40px;
    margin-bottom: 12px;
    font-size: 14px;
  }

  .sheet-select {
    width: 200px;
  }

  .sheet-select.is-error :deep(.ed-select__wrapper),
  .sheet-select.is-error :deep(.ed-input__wrapper) {
    box-shadow: 0 0 0 1px #f54a45 inset;
  }

  .append-mapping-sheet {
    margin-bottom: 16px;
  }

  .remote-mapping-tabs .muted {
    font-size: 12px;
    line-height: 20px;
    color: #8f959e;
  }

  .de-select {
    width: 100%;
  }
  .ed-input-number {
    width: 100%;
  }

  :deep(.is-controls-right > span) {
    background: #fff;
  }

  .de-expand {
    font-family: var(--de-custom_font, 'PingFang');
    font-size: 14px;
    font-weight: 400;
    line-height: 22px;
    color: var(--ed-color-primary);
    cursor: pointer;
    display: inline-flex;
    align-items: center;

    .ed-icon {
      margin-left: 4px;
    }
  }

  :deep(.ed-date-editor.ed-input) {
    .ed-input__wrapper {
      width: 100%;
    }
    width: 100%;
  }
  .simple-cron {
    height: 32px;
    .ed-select,
    .ed-input-number {
      width: 140px;
      margin: 0 8px;
    }
  }
  .detail-inner {
    height: calc(100vh - 280px);
    min-height: 700px;

    .dropdown-icon {
      .down-outlined {
        transform: rotate(180deg);
      }
      &[aria-expanded='true'] {
        .down-outlined {
          transform: rotate(0);
        }
      }
      cursor: pointer;
    }

    .error-status {
      margin-top: 32px;
    }

    .upload-tip {
      color: #8f959e;
      font-family: var(--de-custom_font, 'PingFang');
      font-size: 14px;
      font-style: normal;
      font-weight: 400;
      line-height: 22px;
    }

    .title-form_primary {
      margin: 16px 0;
      margin-top: 32px;
    }

    .info-table {
      width: 100%;
      height: calc(100% - 200px);
      &.info-table_height {
        height: calc(100% - 379px);
      }
    }
    width: 800px;
    padding-top: 8px;

    .description-text {
      :deep(.ed-textarea__inner) {
        height: 92px;
      }
    }

    .base-info {
      margin: 24px 0 16px 0;
    }

    .left-api_params {
      border-top-left-radius: 6px;
      border-bottom-left-radius: 6px;
      border: 1px solid #d9dcdf;
      width: 300px;
      padding: 16px;
      .name-copy {
        display: none;
        line-height: 24px;
        margin-left: 4px;
      }

      .list-item_primary:hover {
        .name-copy {
          display: inline;
        }

        .label {
          width: 74% !important;
        }
      }
    }

    .right-api_params {
      border-top-right-radius: 6px;
      border-bottom-right-radius: 6px;
      border: 1px solid #d9dcdf;
      border-left: none;
      width: calc(100% - 200px);
    }

    .table-info-mr {
      margin: 28px 0 12px 0;
      .api-tabs {
        :deep(.ed-tabs__nav-wrap::after) {
          display: none;
        }
      }
    }

    .info-update {
      height: 22px;
      width: 100%;
      display: flex;
      align-items: center;
      font-family: var(--de-custom_font, 'PingFang');
      font-size: 14px;
      font-style: normal;
      font-weight: 400;
      line-height: 22px;
      justify-content: center;

      .update-info-line {
        width: 208px;
        height: 1px;
        background: #bcbdbf;
        margin: 0 8px;
      }

      .info-text,
      .update-text {
        padding-left: 16px;
        position: relative;
        color: #1f2329;
        font-weight: 400;
        font-family: var(--de-custom_font, 'PingFang');
        font-size: 14px;
        font-style: normal;
        line-height: 22px;
        &::before {
          width: 8px;
          height: 8px;
          content: '';
          position: absolute;
          left: 0;
          top: 50%;
          transform: translateY(-50%);
          border: 1px solid var(--ed-color-primary);
          border-radius: 50%;
        }

        &.active {
          font-weight: 500;
        }

        &.active::before {
          border: none;
          background: var(--ed-color-primary);
        }
      }
    }

    .detail-operate {
      text-align: right;
      padding: 8px 0;
    }

    .flex-space {
      display: flex;
      align-items: center;
    }
  }
  .table-select_mode {
    display: flex;
    align-items: center;
    justify-content: space-between;
    background: #f5f6f7;
    padding: 16px;
    .btn-select {
      min-width: 164px;
      padding: 0 6px;
      height: 32px;
      display: flex;
      align-items: center;
      justify-content: center;
      background: #ffffff;
      border: 1px solid #d9dcdf;
      border-radius: 6px;

      .is-active {
        background: var(--ed-color-primary-1a, rgba(51, 112, 255, 0.1));
      }

      .ed-button:not(.is-active) {
        color: #1f2329;
      }
      .ed-button.is-text {
        height: 24px;
        min-width: 74px;
        line-height: 24px;
      }
      .ed-button + .ed-button {
        margin-left: 4px;
      }
    }
  }
  .detail-operate {
    height: 56px;
    padding: 16px 24px;
    font-size: 16px;
    font-weight: 500;
    width: 100%;
    border-bottom: 1px solid rgba(31, 35, 41, 0.15);
  }
}

.api-card-content {
  display: flex;
  flex-wrap: wrap;
  margin-left: -16px;
}
.api-card {
  height: 120px;
  width: 392px;
  border-radius: 6px;
  border: 1px solid var(--deCardStrokeColor, #dee0e3);
  border-radius: 6px;
  margin: 0 0 16px 16px;
  padding: 16px;
  font-family: var(--de-custom_font, 'PingFang');
  cursor: pointer;

  &:hover {
    border-color: var(--ed-color-primary);
  }
  .name {
    font-size: 16px;
    font-weight: 500;
    margin-right: 8px;
    max-width: 70%;
  }
  .req-title,
  .req-value {
    display: flex;
    font-size: 14px;
    font-weight: 400;
    :nth-child(1) {
      width: 120px;
    }
    :nth-child(2) {
      margin-left: 24px;
      max-width: 230px;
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
    margin-right: 16px;
    color: var(--deTextSecondary, #646a73);
  }
  .de-delete-icon {
    cursor: pointer;
  }
  .de-tag {
    display: inline-flex;
    justify-content: center;
    align-items: center;
    border-radius: 2px;
    padding: 1px 6px;
    height: 24px;
    font-size: 14px;

    &.invalid {
      color: #646a73;
      background: rgba(31, 35, 41, 0.1);
    }

    &.valid {
      color: green;
      background: rgba(52, 199, 36, 0.2);
    }
  }
}
</style>

<style lang="less">
.api-table-delete {
  padding: 20px 24px !important;
  display: flex;
  flex-wrap: wrap;
  .small {
    height: 28px;
    min-width: 48px !important;
  }

  .icon-warning {
    transform: translateY(3px);
  }

  .tips {
    font-family: var(--de-custom_font, 'PingFang');
    font-size: 14px;
    font-weight: 500;
    line-height: 22px;
    margin-left: 8.67px;
    color: var(--deTextPrimary, #1f2329);
  }
  i {
    font-size: 14.666666030883789px;
    color: var(--deWarning, #ff8800);
    line-height: 22px;
  }
  .foot {
    text-align: right;
    width: 100%;
    margin-top: 16px;
  }
}

.schema-label {
  .ed-form-item__label {
    display: flex !important;
    justify-content: space-between;
    padding-right: 0;
    &::after {
      display: none;
    }
    .name {
      .required::after {
        content: '*';
        color: #f54a45;
        margin-left: 2px;
      }
    }
  }
}
</style>
