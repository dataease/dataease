<script lang="tsx" setup>
import { emptyStateIcons } from '@/utils/emptyStateIcons'
import { ref, reactive, computed, watch, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { ElMessage } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import { previewAppend, validateAppend, confirmAppend } from '@/api/datasource'
import { Icon } from '@/components/icon-custom'
import icon_excel from '@/assets/svg/icon_excel.svg'
import icon_delete_trash_outlined from '@/assets/svg/icon_delete-trash_outlined.svg'
import icon_expandLeft_filled from '@/assets/svg/icon_expand-left_filled.svg'
import icon_expandRight_filled from '@/assets/svg/icon_expand-right_filled.svg'
import icon_warning_colorful_red from '@/assets/svg/icon_warning_colorful_red.svg'
import icon_info_outlined from '@/assets/svg/icon_info_outlined.svg'
import field_text from '@/assets/svg/field_text.svg'
import FieldMappingTable from './FieldMappingTable.vue'

const emit = defineEmits(['refresh', 'reupload'])
const { t } = useI18n()

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const validating = ref(false)
const validationPassed = ref(false)

const datasourceId = ref<string | number>('')
const fileName = ref('')
const fileSize = ref('')
const fileKey = ref('')
const fileFingerprint = ref('')

const sheets = ref<any[]>([])
const currentSheet = ref('')
const activeTab = ref<'preview' | 'mapping'>('preview')
const sheetTabsScroller = ref<HTMLElement | null>(null)
const sheetTabsCanScrollLeft = ref(false)
const sheetTabsCanScrollRight = ref(false)
const sheetTabRefs = new Map<string, HTMLElement>()
let sheetTabsResizeObserver: ResizeObserver | undefined

// 每个目标表：targetField -> sourceColumn
const mappingState = reactive<Record<string, Record<string, string>>>({})
// 每个目标表：选中的来源 Sheet 名
const sourceSheetByTarget = reactive<Record<string, string>>({})

const targetName = (sheet: any) => sheet?.targetSheetName || sheet?.sheetName || ''
const resultTargetName = (sheet: any) => sheet?.targetSheetName || sheet?.sheetName || ''

// “无”选项：代表当前目标表放弃追加
const SKIP_SHEET_VALUE = '__DE_APPEND_SKIP__'
const isSkippedTarget = (target: string) => sourceSheetByTarget[target] === SKIP_SHEET_VALUE
const sourceSheetNameOf = (sheet: any) => {
  const target = targetName(sheet)
  const source = sourceSheetByTarget[target]
  return source !== undefined ? source : sheet.sheetName
}

const activeTargetPreview = computed(() => {
  return sheets.value.find(s => targetName(s) === currentSheet.value) || sheets.value[0] || null
})

const sourceSheetFromUpload = (name: string) => {
  const fileData = uploadedFileData.value
  if (!fileData || !name) return null
  const sheet = (fileData.sheets || []).find((s: any) => s.excelLabel === name)
  if (!sheet) return null
  return {
    sheetName: sheet.excelLabel,
    sourceColumns: (sheet.fields || []).map((f: any) => f.name),
    data: sheet.data || [],
    estimatedRows: (sheet.data || []).length,
    status: 'MATCHED'
  }
}

const activeSourceSheet = computed(() => {
  const target = activeTargetPreview.value
  if (!target) return null
  const source = sourceSheetByTarget[targetName(target)] || ''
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
  return (
    sheets.value.find(s => s.sheetName === source) ||
    sourceSheetFromUpload(source) || {
      ...target,
      sourceColumns: target.sourceColumns || [],
      data: target.data || [],
      estimatedRows: target.estimatedRows || 0
    }
  )
})

const currentSourceSheetName = computed(() => {
  const target = activeTargetPreview.value
  return target ? sourceSheetByTarget[targetName(target)] || '' : ''
})

const isCurrentSheetSkipped = computed(() => {
  const target = activeTargetPreview.value
  return target ? isSkippedTarget(targetName(target)) : false
})

const isCurrentSheetMissing = computed(() => {
  const target = activeTargetPreview.value
  if (!target) return false
  if (target.status === 'MISSING_SHEET') return true
  return !sourceSheetByTarget[targetName(target)]
})

const validateResult = ref<any>(null)
const initialValidateResult = ref<any>(null)
const validationFailed = ref(false)
const confirmVisible = ref(false)
const confirmSubmitting = ref(false)
const confirmValidating = ref(false)
const forceAppend = ref(false)
const selectedSheets = ref<string[]>([])
const uploadedFileData = ref<any>(null)
let validationRequestId = 0

const isEmptyUploadedFile = computed(() => {
  const fileSheets = uploadedFileData.value?.sheets || []
  return fileSheets.length === 0 || fileSheets.every((sheet: any) => !(sheet.data || []).length)
})

const invalidateValidationState = () => {
  validationRequestId++
  validateResult.value = null
  initialValidateResult.value = null
  validationFailed.value = false
  validationPassed.value = false
  confirmVisible.value = false
  confirmSubmitting.value = false
  confirmValidating.value = false
  forceAppend.value = false
  selectedSheets.value = []
}

const currentSheetData = computed(() => activeSourceSheet.value)

const currentMapping = computed(() => {
  const target = activeTargetPreview.value
  return target ? mappingState[targetName(target)] || {} : {}
})

const setSource = (name: string, val: string) => {
  const target = activeTargetPreview.value
  if (target) {
    invalidateValidationState()
    mappingState[targetName(target)][name] = val || ''
  }
}

const normalizeField = (name: string) => (name || '').replace(/\uFEFF/g, '')

const applyDefaultMappings = (target: any, sourceColumns: string[]) => {
  const mapping = mappingState[targetName(target)]
  if (!mapping) return
  for (const key of Object.keys(mapping)) delete mapping[key]
  for (const field of target.targetFields || []) {
    const source = sourceColumns.find(s => normalizeField(s) === normalizeField(field)) || ''
    mapping[field] = source
  }
}

const onSourceSheetChange = (sheetName: string) => {
  const target = activeTargetPreview.value
  if (target) {
    invalidateValidationState()
    sourceSheetByTarget[targetName(target)] = sheetName
    if (sheetName === SKIP_SHEET_VALUE) return
    if (target.status === 'MISSING_SHEET') target.status = 'MATCHED'
    const source =
      sheets.value.find(s => s.sheetName === sheetName) || sourceSheetFromUpload(sheetName)
    if (source?.sourceColumns) {
      applyDefaultMappings(target, source.sourceColumns)
    }
  }
}

const previewRows = computed(() => {
  const sheet = currentSheetData.value
  const columns = sheet?.sourceColumns || []
  const previewData = sheet?.data
  if (previewData?.length) {
    return previewData.map((row: any[]) => {
      const obj: Record<string, any> = {}
      columns.forEach((col, i) => {
        obj[col] = row[i]
      })
      return obj
    })
  }

  const fileData = uploadedFileData.value
  if (!fileData || !currentSourceSheetName.value) return []
  const uploadedSheet = (fileData.sheets || []).find(
    (s: any) => s.excelLabel === currentSourceSheetName.value
  )
  if (!uploadedSheet) return []
  const fields = (uploadedSheet.fields || []).map((f: any) => f.name)
  return (uploadedSheet.data || []).map((row: any[]) => {
    const obj: Record<string, any> = {}
    fields.forEach((f, i) => {
      obj[f] = row[i]
    })
    return obj
  })
})

const previewTableStyle = computed(() => {
  const count = currentSheetData.value?.sourceColumns?.length || 1
  return { minWidth: `${count * 150}px` }
})

const sheetErrorMessages = (sheet: any) => {
  const result = validateResult.value
  if (!result) return []
  const sourceName = sourceSheetNameOf(sheet)
  const target = targetName(sheet)
  const sheetResult =
    (result.sheets || []).find((s: any) => s.targetSheetName === target) ||
    (result.sheets || []).find(
      (s: any) => !s.targetSheetName && (s.sheetName === target || s.sheetName === sourceName)
    )
  if (!sheetResult) return []
  if (sheetResult.status !== 'FAILED' && !(sheetResult.errorRows > 0)) return []
  const messages = (sheetResult.errors || []).map((e: any) => e.message).filter(Boolean)
  return messages.length ? messages : [t('data_source.append_validation_failed')]
}

const hasUnmatched = computed(() => {
  for (const sheet of sheets.value) {
    const target = targetName(sheet)
    if (isSkippedTarget(target)) continue
    const mapping = mappingState[target] || {}
    if ((sheet.targetFields || []).some(f => !mapping[f])) return true
  }
  return false
})

const hasDuplicateSource = computed(() => {
  for (const sheet of sheets.value) {
    const target = targetName(sheet)
    if (isSkippedTarget(target)) continue
    const mapping = mappingState[target] || {}
    const sources = (sheet.targetFields || []).map(f => mapping[f]).filter(Boolean)
    if (new Set(sources).size !== sources.length) return true
  }
  return false
})

const hasBlockingSheetIssue = computed(() =>
  sheets.value.some(s => {
    const target = targetName(s)
    if (isSkippedTarget(target)) return false
    const sourceName = sourceSheetNameOf(s)
    if (!sourceName) return true
    const source =
      sheets.value.find(x => x.sheetName === sourceName) || sourceSheetFromUpload(sourceName)
    if (!source) return true
    const columns = source.sourceColumns || []
    const seen = new Set<string>()
    for (const col of columns) {
      const key = normalizeField(col)
      if (seen.has(key)) return true
      seen.add(key)
    }
    return false
  })
)

const activeSheetMissingCount = computed(() => {
  const target = activeTargetPreview.value
  if (!target || isCurrentSheetSkipped.value) return 0
  const mapping = currentMapping.value || {}
  return (target.targetFields || []).filter(f => !mapping[f]).length
})

const activeSheetHasDuplicateSource = computed(() => {
  const target = activeTargetPreview.value
  if (!target || isCurrentSheetSkipped.value) return false
  const mapping = currentMapping.value || {}
  const sources = (target.targetFields || []).map(f => mapping[f]).filter(Boolean)
  return new Set(sources).size !== sources.length
})

const currentSheetNewColumns = computed(() => {
  const target = activeTargetPreview.value
  const source = activeSourceSheet.value
  if (!target || !source || isCurrentSheetSkipped.value) return []
  const mapping = currentMapping.value || {}
  const mappedSources = new Set(Object.values(mapping).filter(Boolean))
  return (source.sourceColumns || []).filter(
    col =>
      !(target.targetFields || []).some(f => normalizeField(f) === normalizeField(col)) &&
      !mappedSources.has(col)
  )
})

const diffNotice = computed(() => {
  const missing = activeSheetMissingCount.value
  const news = currentSheetNewColumns.value.length
  return t('data_source.append_missing_hint', { missing, news })
})

const hasAppendableSheets = computed(() =>
  sheets.value.some(sheet => !isSkippedTarget(targetName(sheet)))
)

const footerNote = computed(() => {
  if (!hasAppendableSheets.value) return t('data_source.append_nothing')
  if (hasBlockingSheetIssue.value || hasUnmatched.value || hasDuplicateSource.value) {
    return ''
  }
  if (validationFailed.value) return t('data_source.append_validation_failed')
  return t('data_source.append_no_change_tip')
})

const hasDuplicateSheets = computed(() => {
  return (initialValidateResult.value?.sheets || []).some((s: any) => s.status === 'DUPLICATE')
})

const hasFailedSheets = computed(() => {
  return (initialValidateResult.value?.sheets || []).some((s: any) => s.status === 'FAILED')
})

const confirmNotice = computed(() => {
  const result = validateResult.value
  if (!result) return ''
  if (hasDuplicateSheets.value) return t('data_source.append_duplicate_imported')
  if (hasFailedSheets.value) return t('data_source.append_partial_pass')
  if (result.status === 'EMPTY') return t('data_source.append_empty_file')
  return t('data_source.append_validate_pass')
})

const sourceSheetOptions = computed(() => {
  const options = (uploadedFileData.value?.sheets || [])
    .map((s: any) => s.excelLabel)
    .filter(Boolean)
  if (options.length) return [...new Set(options)]
  return [...new Set(sheets.value.map(s => s.sheetName).filter(Boolean))]
})

const targetSheets = computed(() => {
  const seen = new Set<string>()
  return sheets.value.filter(sheet => {
    const name = targetName(sheet)
    if (seen.has(name)) return false
    seen.add(name)
    return true
  })
})

const hasOverflowingSheetTabs = computed(
  () => sheetTabsCanScrollLeft.value || sheetTabsCanScrollRight.value
)

const setSheetTabRef = (name: string, el: unknown) => {
  if (el instanceof HTMLElement) {
    sheetTabRefs.set(name, el)
  } else {
    sheetTabRefs.delete(name)
  }
}

const updateSheetTabsState = () => {
  const scroller = sheetTabsScroller.value
  if (!scroller) {
    sheetTabsCanScrollLeft.value = false
    sheetTabsCanScrollRight.value = false
    return
  }
  const maxScrollLeft = Math.max(0, scroller.scrollWidth - scroller.clientWidth)
  sheetTabsCanScrollLeft.value = scroller.scrollLeft > 1
  sheetTabsCanScrollRight.value = scroller.scrollLeft < maxScrollLeft - 1
}

const scrollActiveSheetTabIntoView = (behavior: ScrollBehavior = 'smooth') => {
  const scroller = sheetTabsScroller.value
  const tab = sheetTabRefs.get(currentSheet.value)
  if (!scroller || !tab) return
  const scrollerRect = scroller.getBoundingClientRect()
  const tabRect = tab.getBoundingClientRect()
  if (tabRect.left < scrollerRect.left - 1) {
    scroller.scrollBy({ left: tabRect.left - scrollerRect.left, behavior })
  } else if (tabRect.right > scrollerRect.right + 1) {
    scroller.scrollBy({ left: tabRect.right - scrollerRect.right, behavior })
  }
}

const scrollSheetTabs = (direction: -1 | 1) => {
  const scroller = sheetTabsScroller.value
  if (!scroller) return
  const distance = Math.max(scroller.clientWidth * 0.8, 120)
  scroller.scrollBy({ left: distance * direction, behavior: 'smooth' })
}

const selectSheet = (name: string) => {
  if (currentSheet.value === name) {
    nextTick(() => {
      scrollActiveSheetTabIntoView()
      updateSheetTabsState()
    })
    return
  }
  currentSheet.value = name
}

const observeSheetTabsScroller = () => {
  if (!sheetTabsResizeObserver) return
  sheetTabsResizeObserver.disconnect()
  if (sheetTabsScroller.value) sheetTabsResizeObserver.observe(sheetTabsScroller.value)
}

onMounted(() => {
  sheetTabsResizeObserver = new ResizeObserver(() => {
    updateSheetTabsState()
    scrollActiveSheetTabIntoView('auto')
  })
  observeSheetTabsScroller()
  updateSheetTabsState()
})

onBeforeUnmount(() => {
  sheetTabsResizeObserver?.disconnect()
  sheetTabsResizeObserver = undefined
  sheetTabRefs.clear()
})

watch(
  sheetTabsScroller,
  () => {
    observeSheetTabsScroller()
    nextTick(updateSheetTabsState)
  },
  { flush: 'post' }
)

watch(
  targetSheets,
  async () => {
    await nextTick()
    if (sheetTabsScroller.value) sheetTabsScroller.value.scrollLeft = 0
    updateSheetTabsState()
    scrollActiveSheetTabIntoView('auto')
  },
  { flush: 'post' }
)

watch(
  currentSheet,
  async () => {
    await nextTick()
    scrollActiveSheetTabIntoView()
    updateSheetTabsState()
  },
  { flush: 'post' }
)

const reupload = () => {
  emit('reupload')
}

const open = async (node: any, fileData: any) => {
  datasourceId.value = node?.id || ''
  fileName.value =
    fileData?.sheets?.[0]?.fileName || fileData?.fileName || fileData?.excelLabel || ''
  fileSize.value = fileData?.sheets?.[0]?.size || ''
  fileKey.value = fileData?.path || ''
  uploadedFileData.value = fileData
  visible.value = true
  forceAppend.value = false
  selectedSheets.value = []
  validateResult.value = null
  initialValidateResult.value = null
  validationFailed.value = false
  validationPassed.value = false
  confirmVisible.value = false
  confirmValidating.value = false
  if (isEmptyUploadedFile.value) {
    sheets.value = []
    loading.value = false
    currentSheet.value = ''
    activeTab.value = 'preview'
    return
  }
  await loadPreview()
}

const loadPreview = async () => {
  loading.value = true
  try {
    const res: any = await previewAppend({
      datasourceId: datasourceId.value,
      fileKey: fileKey.value,
      fileName: fileName.value || undefined
    })
    if (res?.code !== 0) return
    sheets.value = res.data?.sheets || []
    fileFingerprint.value = res.data?.fileFingerprint || ''
    for (const key of Object.keys(mappingState)) delete mappingState[key]
    for (const key of Object.keys(sourceSheetByTarget)) delete sourceSheetByTarget[key]
    for (const sheet of sheets.value) {
      const target = targetName(sheet)
      mappingState[target] = {}
      sourceSheetByTarget[target] = sheet.sheetName || ''
      for (const m of sheet.mappings || []) {
        mappingState[target][m.targetField] = m.sourceColumn
      }
    }
    currentSheet.value = targetName(sheets.value[0]) || sheets.value[0]?.sheetName || ''
    activeTab.value = 'preview'
    validationFailed.value = false
  } finally {
    loading.value = false
  }
}

const buildSheets = () => {
  return sheets.value
    .filter(sheet => !isSkippedTarget(targetName(sheet)))
    .map(sheet => {
      const target = targetName(sheet)
      const sourceSheetName = sourceSheetNameOf(sheet)
      return {
        targetSheetName: target || undefined,
        sheetName: sourceSheetName,
        mappings: (sheet.targetFields || [])
          .map(field => ({
            targetField: field,
            sourceColumn: mappingState[target]?.[field] || null
          }))
          .filter(m => m.sourceColumn)
      }
    })
}

const blockingIssue = () => {
  for (const sheet of sheets.value) {
    const target = targetName(sheet)
    if (isSkippedTarget(target)) continue
    const displayName = target || sheet.sheetName || ''
    const sourceName = sourceSheetNameOf(sheet)
    if (!sourceName) {
      return {
        name: displayName,
        message: t('data_source.append_missing_target_sheet', { sheet: displayName })
      }
    }
    const source =
      sheets.value.find(x => x.sheetName === sourceName) || sourceSheetFromUpload(sourceName)
    if (!source) {
      return {
        name: displayName,
        message: t('data_source.append_missing_target_sheet', { sheet: displayName })
      }
    }
    const columns = source.sourceColumns || []
    const seen = new Set<string>()
    for (const col of columns) {
      const key = normalizeField(col)
      if (seen.has(key)) {
        return { name: displayName, message: t('data_source.append_duplicate_source') }
      }
      seen.add(key)
    }
  }
  return { name: '', message: t('data_source.append_handle_diff') }
}

const checkMapping = (): boolean => {
  if (hasBlockingSheetIssue.value) {
    const issue = blockingIssue()
    ElMessage.warning(issue.message)
    if (issue.name) {
      selectSheet(issue.name)
    }
    return false
  }
  for (const sheet of sheets.value) {
    const target = targetName(sheet)
    if (isSkippedTarget(target)) continue
    const mapping = mappingState[target] || {}
    const missing = (sheet.targetFields || []).filter(f => !mapping[f])
    if (missing.length) {
      ElMessage.warning(t('data_source.append_unmatched_sheet', { sheet: target }))
      return false
    }
    const sources = (sheet.targetFields || []).map(f => mapping[f])
    if (new Set(sources).size !== sources.length) {
      ElMessage.warning(t('data_source.append_duplicate_source'))
      return false
    }
  }
  return true
}

const buildPayload = (force: boolean, sheetNames?: string[]) => ({
  datasourceId: datasourceId.value,
  fileKey: fileKey.value,
  fileName: fileName.value || undefined,
  fileFingerprint: fileFingerprint.value,
  force,
  sheets: buildSheets().filter(
    s => !sheetNames || sheetNames.includes(s.targetSheetName || s.sheetName)
  )
})

const runValidation = async () => {
  if (isEmptyUploadedFile.value) {
    ElMessage.warning(t('data_source.append_empty_file'))
    validationPassed.value = false
    return false
  }
  if (!hasAppendableSheets.value) {
    ElMessage.warning(t('data_source.append_nothing'))
    validationPassed.value = false
    return false
  }
  if (!checkMapping()) {
    validationPassed.value = false
    return false
  }
  const requestId = ++validationRequestId
  const res: any = await validateAppend(buildPayload(false))
  if (requestId !== validationRequestId) return false
  if (res?.code !== 0) {
    validationPassed.value = false
    ElMessage.error(res?.msg || t('data_source.append_validation_failed'))
    return false
  }
  validateResult.value = res.data
  initialValidateResult.value = res.data
  const failed = (res.data?.sheets || []).some(
    (s: any) => s.status === 'FAILED' || (s.errorRows || 0) > 0
  )
  if (failed) {
    validationPassed.value = false
    validationFailed.value = true
    confirmVisible.value = false
    ElMessage.error(t('data_source.append_validation_failed'))
    return false
  }
  validationPassed.value = true
  validationFailed.value = false
  forceAppend.value = false
  selectedSheets.value = (res.data?.sheets || [])
    .filter((s: any) => s.status !== 'FAILED')
    .map((s: any) => resultTargetName(s))
  return true
}

const onValidate = async () => {
  validating.value = true
  try {
    const ok = await runValidation()
    if (ok) {
      ElMessage.success(t('data_source.verification_successful'))
    }
  } finally {
    validating.value = false
  }
}

const onSave = async () => {
  saving.value = true
  try {
    const ok = await runValidation()
    if (!ok) return
    confirmVisible.value = true
  } finally {
    saving.value = false
  }
}

const refreshValidation = async (force: boolean) => {
  if (!confirmVisible.value) return
  const requestId = ++validationRequestId
  confirmValidating.value = true
  try {
    const res: any = await validateAppend(buildPayload(force))
    if (requestId !== validationRequestId) return
    if (res?.code !== 0) return
    validateResult.value = res.data
  } finally {
    if (requestId === validationRequestId) {
      confirmValidating.value = false
    }
  }
}

watch(forceAppend, val => {
  refreshValidation(val)
})

const toggleSheet = (name: string, checked: boolean) => {
  if (checked) {
    if (!selectedSheets.value.includes(name)) selectedSheets.value.push(name)
  } else {
    selectedSheets.value = selectedSheets.value.filter(s => s !== name)
  }
}

const sheetStatusText = (sheet: any) => {
  if (sheet.status === 'FAILED') {
    return sheet.errors?.[0]?.message || t('data_source.append_validation_failed')
  }
  if (sheet.status === 'DUPLICATE') {
    return t('data_source.append_status_duplicate')
  }
  return t('data_source.append_check_pass')
}

const onConfirm = async () => {
  confirmSubmitting.value = true
  try {
    const res: any = await confirmAppend(buildPayload(forceAppend.value, selectedSheets.value))
    if (res?.code !== 0) return
    confirmVisible.value = false
    visible.value = false
    emit('refresh')
    ElMessage.success(t('datasource.req_completed'))
  } finally {
    confirmSubmitting.value = false
  }
}

const close = () => {
  if (confirmVisible.value) {
    confirmVisible.value = false
    return
  }
  visible.value = false
}

defineExpose({ open })
</script>

<template>
  <el-drawer
    v-model="visible"
    :title="t('data_source.append_data')"
    direction="btt"
    size="calc(100% - 100px)"
    :close-on-click-modal="false"
    append-to-body
    class="append-data-drawer"
    body-class="append-drawer-body"
    @closed="emit('refresh')"
  >
    <div v-loading="loading" class="excel-append">
      <label class="form-label">
        {{ t('data_source.append_file_label') }}<span class="required">*</span>
      </label>
      <div v-if="fileName" class="file-info">
        <Icon name="icon_excel" class="file-icon"><icon_excel class="svg-icon" /></Icon>
        <div class="file-meta">
          <span class="file-name">{{ fileName }}</span>
          <small v-if="fileSize">{{ fileSize }}</small>
        </div>
        <button
          type="button"
          class="icon-btn file-remove"
          :aria-label="t('data_source.append_remove_file')"
          @click="reupload"
        >
          <Icon name="icon_delete-trash_outlined"
            ><icon_delete_trash_outlined class="svg-icon"
          /></Icon>
        </button>
      </div>
      <el-button link class="reupload-link" @click="reupload">{{
        t('data_source.reupload')
      }}</el-button>

      <template v-if="currentSheetData">
        <h3 class="section-title">{{ t('data_source.append_data_preview') }}</h3>
        <div class="sheet-tabs">
          <div
            ref="sheetTabsScroller"
            class="sheet-tabs-scroller"
            @scroll.passive="updateSheetTabsState"
          >
            <button
              v-for="sheet in targetSheets"
              :key="targetName(sheet)"
              :ref="el => setSheetTabRef(targetName(sheet), el)"
              type="button"
              :class="['sheet-tab', { active: currentSheet === targetName(sheet) }]"
              :title="targetName(sheet)"
              :aria-current="currentSheet === targetName(sheet) ? 'true' : undefined"
              @click="selectSheet(targetName(sheet))"
            >
              <span class="sheet-tab-content">
                <span class="sheet-tab-name">{{ targetName(sheet) }}</span>
                <el-tooltip
                  v-if="sheetErrorMessages(sheet).length"
                  placement="top"
                  popper-class="excel-append-error-tooltip"
                >
                  <template #content>
                    <div class="excel-append-error-tooltip__body">
                      <div
                        v-for="(message, index) in sheetErrorMessages(sheet)"
                        :key="index"
                        class="excel-append-error-tooltip__item"
                      >
                        {{ message }}
                      </div>
                    </div>
                  </template>
                  <component :is="icon_warning_colorful_red" class="sheet-error-icon" />
                </el-tooltip>
              </span>
            </button>
          </div>
          <div v-if="hasOverflowingSheetTabs" class="sheet-tab-nav">
            <button
              type="button"
              :disabled="!sheetTabsCanScrollLeft"
              :aria-label="t('data_source.append_scroll_sheet_tabs_left')"
              :title="t('data_source.append_scroll_sheet_tabs_left')"
              @click="scrollSheetTabs(-1)"
            >
              <Icon name="icon_expand-left_filled"
                ><icon_expandLeft_filled class="svg-icon"
              /></Icon>
            </button>
            <button
              type="button"
              :disabled="!sheetTabsCanScrollRight"
              :aria-label="t('data_source.append_scroll_sheet_tabs_right')"
              :title="t('data_source.append_scroll_sheet_tabs_right')"
              @click="scrollSheetTabs(1)"
            >
              <Icon name="icon_expand-right_filled"
                ><icon_expandRight_filled class="svg-icon"
              /></Icon>
            </button>
          </div>
        </div>
        <div class="preview-actions">
          <div class="inline-tabs">
            <button :class="activeTab === 'preview' ? 'active' : ''" @click="activeTab = 'preview'">
              {{ t('data_source.append_data_preview') }}
            </button>
            <button :class="activeTab === 'mapping' ? 'active' : ''" @click="activeTab = 'mapping'">
              {{ t('data_source.append_field_mapping') }}
              <span v-if="activeSheetMissingCount > 0" class="small-error">{{
                activeSheetMissingCount
              }}</span>
            </button>
          </div>
          <span class="spacer" />
          <span class="muted field-count">
            {{
              t('data_source.append_field_count', {
                count: activeTargetPreview?.targetFields?.length || 0
              })
            }}
            ·
            {{ t('data_source.append_row_count', { rows: activeSourceSheet?.estimatedRows || 0 }) }}
          </span>
        </div>

        <div v-if="isCurrentSheetSkipped" class="append-notice warning">
          <component :is="icon_info_outlined" class="notice-icon" />
          <span>{{ t('data_source.append_sheet_skipped_hint') }}</span>
        </div>
        <div v-else-if="isCurrentSheetMissing" class="append-notice error">
          <component :is="icon_warning_colorful_red" class="notice-icon" />
          <span>{{ t('data_source.append_source_sheet_missing') }}</span>
          <el-button
            link
            :class="['handle-diff', { 'is-invisible': activeTab !== 'preview' }]"
            @click="activeTab = 'mapping'"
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
            activeSheetMissingCount > 0 ? diffNotice : t('data_source.append_duplicate_source')
          }}</span>
          <el-button
            link
            :class="['handle-diff', { 'is-invisible': activeTab !== 'preview' }]"
            @click="activeTab = 'mapping'"
          >
            {{ t('data_source.append_handle_diff') }}
          </el-button>
        </div>
        <div v-else-if="currentSheetNewColumns.length" class="append-notice warning">
          <component :is="icon_info_outlined" class="notice-icon" />
          <span>
            {{
              t('data_source.append_new_columns_ignored', {
                columns: currentSheetNewColumns.join('、')
              })
            }}
          </span>
        </div>

        <div
          v-if="activeTab === 'preview'"
          class="editor-preview"
          :class="{ 'is-empty': !previewRows.length }"
        >
          <div class="table-scroll preview-scroll">
            <table
              v-if="previewRows.length"
              class="data-table preview-table"
              :style="previewTableStyle"
            >
              <thead>
                <tr>
                  <th v-for="col in currentSheetData.sourceColumns" :key="col" :title="col">
                    <field_text class="field-icon" />
                    <span>{{ col }}</span>
                  </th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(row, rowIndex) in previewRows" :key="rowIndex">
                  <td v-for="col in currentSheetData.sourceColumns" :key="col" :title="row[col]">
                    {{ row[col] }}
                  </td>
                </tr>
              </tbody>
            </table>
            <div v-else class="empty-state">
              {{ t('data_source.append_no_data') }}
            </div>
          </div>
        </div>
        <div v-else-if="activeTab === 'mapping'" class="mapping-area">
          <div
            v-if="
              !isCurrentSheetSkipped &&
              !isCurrentSheetMissing &&
              activeSheetMissingCount === 0 &&
              !activeSheetHasDuplicateSource &&
              currentSheetNewColumns.length === 0
            "
            class="append-hint muted"
          >
            {{ t('data_source.append_mapping_only') }}
          </div>
          <div class="sheet-map">
            <span>{{
              t('data_source.append_target_table') + targetName(activeTargetPreview)
            }}</span>
            <span>{{ t('data_source.append_source_sheet') }}</span>
            <el-select
              :model-value="currentSourceSheetName"
              size="small"
              :class="['sheet-select', { 'is-error': isCurrentSheetMissing }]"
              :placeholder="t('data_source.append_select_sheet')"
              @change="onSourceSheetChange"
            >
              <el-option
                :key="SKIP_SHEET_VALUE"
                :label="t('data_source.append_source_sheet_none')"
                :value="SKIP_SHEET_VALUE"
              />
              <el-option v-for="s in sourceSheetOptions" :key="s" :label="s" :value="s" />
            </el-select>
          </div>
          <FieldMappingTable
            v-if="!isCurrentSheetSkipped"
            :target-fields="activeTargetPreview?.targetFields || []"
            :source-columns="currentSheetData?.sourceColumns || []"
            :mapping="currentMapping"
            :field-types="activeTargetPreview?.targetFieldTypes || {}"
            @change="setSource"
          />
        </div>
      </template>
      <el-empty
        v-else-if="!loading"
        :image="emptyStateIcons['no-data']"
        :description="
          isEmptyUploadedFile ? t('data_source.append_empty_file') : t('data_source.append_nothing')
        "
      />
    </div>

    <template #footer>
      <div class="append-drawer-footer">
        <span class="footer-note">{{ footerNote }}</span>
        <span class="flex" />
        <el-button @click="close">取消</el-button>
        <el-button :loading="validating" @click="onValidate">
          {{ t('datasource.validate') }}
        </el-button>
        <el-button
          type="primary"
          :loading="saving"
          :disabled="
            !hasAppendableSheets ||
            hasUnmatched ||
            hasDuplicateSource ||
            hasBlockingSheetIssue ||
            validationFailed ||
            !validationPassed
          "
          @click="onSave"
        >
          保存
        </el-button>
      </div>
    </template>
  </el-drawer>

  <el-dialog
    v-model="confirmVisible"
    :title="t('data_source.append_data')"
    width="600px"
    append-to-body
    :close-on-click-modal="false"
    class="append-confirm-dialog"
  >
    <div v-if="validateResult" v-loading="confirmValidating" class="confirm-body">
      <div
        class="confirm-notice"
        :class="hasDuplicateSheets || hasFailedSheets ? 'warning' : 'info'"
      >
        <component
          :is="
            hasDuplicateSheets || hasFailedSheets ? icon_warning_colorful_red : icon_info_outlined
          "
          class="notice-icon"
        />
        <span>{{ confirmNotice }}</span>
      </div>
      <table class="data-table confirm-table">
        <thead>
          <tr>
            <th>{{ t('data_source.append_select') }}</th>
            <th>{{ t('data_source.append_table') }}</th>
            <th>{{ t('data_source.append_check_result') }}</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="sheet in validateResult.sheets"
            :key="resultTargetName(sheet) + '::' + sheet.sheetName"
          >
            <td>
              <el-checkbox
                :model-value="selectedSheets.includes(resultTargetName(sheet))"
                :disabled="sheet.status === 'FAILED'"
                @change="val => toggleSheet(resultTargetName(sheet), val)"
              />
            </td>
            <td>{{ resultTargetName(sheet) }}</td>
            <td :class="{ 'error-text': sheet.status === 'FAILED' }">
              {{ sheetStatusText(sheet) }}
            </td>
          </tr>
        </tbody>
      </table>
      <el-checkbox
        v-if="hasDuplicateSheets"
        v-model="forceAppend"
        class="check-line"
        :disabled="confirmValidating"
      >
        {{ t('data_source.append_force_reappend') }}
      </el-checkbox>
    </div>
    <template #footer>
      <el-button @click="confirmVisible = false">取消</el-button>
      <el-button
        type="primary"
        :loading="confirmSubmitting"
        :disabled="!selectedSheets.length || confirmValidating"
        @click="onConfirm"
      >
        {{
          hasDuplicateSheets && !forceAppend
            ? t('data_source.append_confirm_skip')
            : t('data_source.append_confirm_add')
        }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style lang="less" scoped>
.append-data-drawer {
  :deep(.ed-drawer__header) {
    height: 56px;
    padding: 0 24px;
    margin-bottom: 0;
    border-bottom: 1px solid #dee0e3;
    color: #1f2329;
  }
  :deep(.ed-drawer__title) {
    font-size: 16px;
    font-weight: 500;
  }
}

:global(.append-data-drawer .ed-drawer__footer) {
  position: static;
  flex: 0 0 auto;
  height: 64px;
  padding: 0 24px;
  border-top: 1px solid #dee0e3;
  display: flex;
  align-items: center;
  justify-content: flex-start;
  gap: 12px;
}

:global(.append-data-drawer .ed-drawer__footer .ed-button) {
  min-width: 80px;
  border-radius: 6px;
}

:global(.append-drawer-body) {
  padding: 0;
}

.excel-append {
  width: 800px;
  max-width: calc(100% - 48px);
  margin: 0 auto;
  padding: 25px 0 0;
  min-height: 100%;
}

.form-label {
  display: block;
  font-size: 14px;
  line-height: 22px;
}

.required {
  color: #f54a45;
  margin-left: 4px;
}

.file-info {
  height: 58px;
  display: flex;
  gap: 14px;
  align-items: center;
  flex-shrink: 0;
  margin-top: 8px;
}

.file-icon {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
}

.file-meta {
  min-width: 0;
}

.file-name {
  display: block;
  font-size: 14px;
  line-height: 22px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.file-meta small {
  display: block;
  font-size: 12px;
  margin-top: 2px;
  color: #8f959e;
}

.file-remove {
  margin-left: auto;
  width: 30px;
  height: 30px;
  border-radius: 4px;
  flex-shrink: 0;
  border: 0;
  background: transparent;
  cursor: pointer;
  color: #646a73;
}

.file-remove:hover {
  background: #f0f2f5;
}

.reupload-link {
  align-self: flex-start;
  font-size: 14px;
  padding: 0;
  min-height: 22px;
  color: #3370ff;
}

.section-title {
  font-size: 16px;
  font-weight: 500;
  line-height: 24px;
  margin: 24px 0 16px;
  flex-shrink: 0;
}

.sheet-tabs {
  display: flex;
  align-items: flex-start;
  width: 100%;
  min-width: 0;
  flex-shrink: 0;
  min-height: 36px;
  border-bottom: 1px solid #dee0e3;
}

.sheet-tabs-scroller {
  display: flex;
  flex: 1 1 auto;
  min-width: 0;
  overflow-x: auto;
  overflow-y: hidden;
  scrollbar-width: none;
}

.sheet-tabs-scroller::-webkit-scrollbar {
  display: none;
}

.sheet-tab {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 auto;
  gap: 4px;
  height: 36px;
  padding: 0 20px;
  border: 1px solid transparent;
  border-bottom: 0;
  background: transparent;
  font-size: 14px;
  max-width: 200px;
  cursor: pointer;
  color: #646a73;
}

.sheet-tab:hover {
  color: #3370ff;
}

.sheet-tab-content {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  max-width: 100%;
  overflow: hidden;
}

.sheet-tab-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sheet-error-icon {
  width: 16px;
  height: 16px;
  flex-shrink: 0;
}

:global(.excel-append-error-tooltip) {
  max-width: min(480px, calc(100vw - 24px));
  padding: 10px 12px;
  line-height: 20px;
}

:global(.excel-append-error-tooltip .excel-append-error-tooltip__body) {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-height: 260px;
  overflow-y: auto;
}

:global(.excel-append-error-tooltip .excel-append-error-tooltip__item) {
  white-space: normal;
  word-break: break-all;
}

.sheet-tab.active {
  color: #3370ff;
  border-color: #dee0e3;
  border-top: 2px solid #3370ff;
  background: #fff;
  border-bottom: 1px solid #fff;
  margin-bottom: -1px;
  border-radius: 3px 3px 0 0;
}

.sheet-tab-nav {
  display: flex;
  align-items: center;
  flex: 0 0 auto;
  gap: 4px;
  height: 36px;
  padding-left: 8px;
}

.sheet-tab-nav button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  line-height: 1;
  width: 24px;
  height: 24px;
  padding: 0;
  border: 1px solid #dee0e3;
  border-radius: 4px;
  background: #fff;
  color: #646a73;
  cursor: pointer;
}

.sheet-tab-nav button:hover:not(:disabled) {
  border-color: #3370ff;
  background: #f0f5ff;
  color: #3370ff;
}

.sheet-tab-nav button:disabled {
  border-color: #edeef0;
  background: #f5f6f7;
  color: #bbbfc4;
  cursor: not-allowed;
}

.sheet-tab-nav button .svg-icon {
  width: 12px;
  height: 12px;
  display: block;
  flex-shrink: 0;
}

.preview-actions {
  display: flex;
  align-items: center;
  height: 48px;
  min-height: 48px;
  gap: 16px;
  flex-shrink: 0;
}

.inline-tabs {
  display: flex;
  height: 32px;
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
  border-radius: 9px;
  align-items: center;
  justify-content: center;
  min-width: 16px;
  height: 16px;
  padding: 0 6px;
  background: #fff0ef;
  color: #d83931;
  font-size: 11px;
  margin-left: 4px;
  width: fit-content;
}

.spacer {
  flex: 1;
}

.field-count {
  font-size: 12px;
  color: #8f959e;
  white-space: nowrap;
  flex-shrink: 0;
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
  flex-shrink: 0;
}

.append-notice > span {
  min-width: 0;
  flex: 1;
}

.append-notice .notice-icon {
  display: block;
  width: 16px;
  height: 16px;
  margin-top: 2px;
  flex-shrink: 0;
}

.append-notice.error {
  background: #fff1f0;
  color: #a83630;
}

.append-notice.warning {
  background: #fff8e9;
  color: #976115;
}

.handle-diff {
  font-size: 13px;
  padding: 0;
  min-height: 20px;
  color: #3370ff;
}

.handle-diff.is-invisible {
  visibility: hidden;
  pointer-events: none;
}

.append-hint {
  font-size: 12px;
  line-height: 20px;
  color: #8f959e;
  margin-bottom: 12px;
}

.mapping-area {
  margin-top: 4px;
}

.editor-preview {
  display: flex;
  height: auto;
  max-height: 200px;
  border: 1px solid #dee0e3;
  border-radius: 4px;
  overflow: hidden;
}

.editor-preview.is-empty {
  height: 360px;
  max-height: none;
}

.preview-scroll {
  position: relative;
  overflow: auto;
  min-height: 0;
  flex: 1;
}

.editor-preview.is-empty .preview-scroll {
  overflow: hidden;
}

.preview-table {
  border-collapse: separate;
  border-spacing: 0;
  width: 100%;
  table-layout: fixed;
  white-space: nowrap;
  text-align: left;
  font-size: 14px;
}

.preview-table th {
  position: sticky;
  top: 0;
  z-index: 1;
  background: #f5f6f7;
  color: #646a73;
  font-weight: 400;
  border-bottom: 1px solid #dee0e3;
  padding: 10px 12px;
  overflow: hidden;
  text-overflow: ellipsis;
}

.preview-table th .field-icon {
  width: 14px;
  height: 14px;
  margin-right: 8px;
  vertical-align: -2px;
  filter: invert(47%) sepia(71%) saturate(2480%) hue-rotate(211deg);
}

.preview-table td {
  padding: 9px 12px;
  height: 40px;
  border-bottom: 1px solid #dee0e3;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.preview-table th:last-child,
.preview-table td:last-child {
  position: sticky;
  right: 0;
  box-shadow: -1px 0 0 #dee0e3;
}

.preview-table th:last-child {
  z-index: 2;
}

.preview-table td:last-child {
  z-index: 1;
  background: #fff;
}

.empty-state {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #8f959e;
}

.sheet-map {
  display: flex;
  align-items: center;
  gap: 16px;
  min-height: 40px;
  margin-bottom: 12px;
  flex-shrink: 0;
  font-size: 14px;
}

.sheet-select {
  width: 200px;
}

.sheet-select.is-error :deep(.ed-select__wrapper),
.sheet-select.is-error :deep(.ed-input__wrapper) {
  box-shadow: 0 0 0 1px #f54a45 inset;
}

.append-drawer-footer {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: flex-start;
  gap: 12px;
}

.footer-note {
  font-size: 12px;
  color: #8f959e;
}

.flex {
  flex: 1;
}

.muted {
  color: #8f959e;
  font-size: 12px;
}

// 弹窗挂载到 body，不继承当前组件的 scoped 属性，通过唯一类名限定全局样式
:global(.append-confirm-dialog .ed-dialog__header) {
  padding: 18px 24px;
  border-bottom: 1px solid #dee0e3;
}
:global(.append-confirm-dialog .ed-dialog__body) {
  padding: 24px;
}
:global(.append-confirm-dialog .ed-dialog__footer) {
  padding: 14px 24px;
  border-top: 1px solid #dee0e3;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
}
:global(.append-confirm-dialog .ed-dialog__footer .ed-button) {
  min-width: 80px;
  border-radius: 6px;
}
:global(.append-confirm-dialog .ed-dialog__footer .ed-button + .ed-button) {
  margin-left: 0;
}

.confirm-body {
  font-size: 14px;
}

.confirm-notice {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  border-radius: 4px;
  padding: 12px 14px;
  line-height: 22px;
  font-size: 13px;
  margin-bottom: 16px;
}

.confirm-notice > span {
  min-width: 0;
  flex: 1;
}

.confirm-notice .notice-icon {
  display: block;
  width: 18px;
  height: 18px;
  margin-top: 2px;
  flex-shrink: 0;
}

.confirm-notice.info {
  background: #f0f5ff;
  color: #526681;
}

.confirm-notice.warning {
  background: #fff8e9;
  color: #976115;
}

.confirm-table {
  border-collapse: separate;
  border-spacing: 0;
  width: 100%;
  font-size: 13px;
  text-align: left;
  margin-bottom: 16px;
}

.confirm-table th {
  background: #f5f6f7;
  color: #646a73;
  font-weight: 400;
  padding: 10px 12px;
  border-bottom: 1px solid #dee0e3;
}

.confirm-table td {
  padding: 10px 12px;
  border-bottom: 1px solid #dee0e3;
  white-space: normal;
}

.error-text {
  color: #d83931;
}

.check-line {
  display: flex;
  align-items: center;
  font-size: 13px;
  margin-bottom: 8px;
}
</style>
