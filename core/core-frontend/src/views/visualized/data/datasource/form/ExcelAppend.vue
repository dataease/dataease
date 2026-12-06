<script lang="tsx" setup>
import { ref, reactive, computed, watch } from 'vue'
import { ElMessage } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import { previewAppend, validateAppend, confirmAppend, exportAppendErrors } from '@/api/datasource'
import { Icon } from '@/components/icon-custom'
import icon_excel from '@/assets/svg/icon_excel.svg'
import icon_delete_trash_outlined from '@/assets/svg/icon_delete-trash_outlined.svg'
import icon_warning_colorful_red from '@/assets/svg/icon_warning_colorful_red.svg'
import icon_info_outlined from '@/assets/svg/icon_info_outlined.svg'
import icon_download_outlined from '@/assets/svg/icon_download_outlined.svg'
import field_text from '@/assets/svg/field_text.svg'
import FieldMappingTable from './FieldMappingTable.vue'

const emit = defineEmits(['refresh', 'reupload'])
const { t } = useI18n()

const visible = ref(false)
const loading = ref(false)
const saving = ref(false)

const datasourceId = ref<string | number>('')
const fileName = ref('')
const fileSize = ref('')
const fileKey = ref('')
const fileFingerprint = ref('')

const sheets = ref<any[]>([])
const currentSheet = ref('')
const activeTab = ref<'preview' | 'mapping' | 'validation'>('preview')

// 每个 sheet：targetField -> sourceColumn
const mappingState = reactive<Record<string, Record<string, string>>>({})

const validateResult = ref<any>(null)
const initialValidateResult = ref<any>(null)
const validationFailed = ref(false)
const confirmVisible = ref(false)
const confirmSubmitting = ref(false)
const confirmValidating = ref(false)
const forceAppend = ref(false)
const selectedSheets = ref<string[]>([])
const uploadedFileData = ref<any>(null)

const currentSheetData = computed(
  () => sheets.value.find(s => s.sheetName === currentSheet.value) || null
)

const currentMapping = computed(() =>
  currentSheetData.value ? mappingState[currentSheetData.value.sheetName] || {} : {}
)

const setSource = (name: string, val: string) => {
  if (currentSheetData.value) {
    mappingState[currentSheetData.value.sheetName][name] = val || ''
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
  if (!fileData || !currentSheet.value) return []
  const uploadedSheet = (fileData.sheets || []).find(
    (s: any) => s.excelLabel === currentSheet.value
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
  const width = Math.max(count * 150, 800)
  return { width: `${width}px`, minWidth: `${width}px` }
})

const errorRows = computed(() => {
  const result = validateResult.value
  if (!result) return []
  return (result.sheets || []).flatMap((s: any) =>
    (s.errors || []).map((e: any) => ({
      sheet: e.sheet || s.sheetName,
      rowNumber: e.rowNumber,
      field: e.field,
      message: e.message
    }))
  )
})

const validationDetail = computed(() => {
  const first = errorRows.value[0]
  if (first?.message) return first.message
  return t('data_source.append_validation_failed')
})

const hasUnmatched = computed(() => {
  for (const sheet of sheets.value) {
    const mapping = mappingState[sheet.sheetName] || {}
    if ((sheet.targetFields || []).some(f => !mapping[f])) return true
  }
  return false
})

const hasDuplicateSource = computed(() => {
  for (const sheet of sheets.value) {
    const mapping = mappingState[sheet.sheetName] || {}
    const sources = (sheet.targetFields || []).map(f => mapping[f]).filter(Boolean)
    if (new Set(sources).size !== sources.length) return true
  }
  return false
})

const hasBlockingSheetIssue = computed(() =>
  sheets.value.some(s => ['MISSING_SHEET', 'DUPLICATE_COLUMN'].includes(s.status))
)

const diffNotice = computed(() => {
  let missing = 0
  let news = 0
  for (const sheet of sheets.value) {
    const mapping = mappingState[sheet.sheetName] || {}
    missing += (sheet.targetFields || []).filter(f => !mapping[f]).length
    const mappedSources = new Set(Object.values(mapping).filter(Boolean))
    news += (sheet.newColumns || []).filter(col => !mappedSources.has(col)).length
  }
  return t('data_source.append_missing_hint', { missing, news })
})

const currentSheetNewColumns = computed(() => {
  const sheet = currentSheetData.value
  if (!sheet) return []
  const mapping = currentMapping.value || {}
  const mappedSources = new Set(Object.values(mapping).filter(Boolean))
  return (sheet.newColumns || []).filter(col => !mappedSources.has(col))
})

const footerNote = computed(() => {
  if (hasBlockingSheetIssue.value || hasUnmatched.value || hasDuplicateSource.value) {
    return t('data_source.append_unmatched_tip')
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
  if (result.status === 'EMPTY') return t('data_source.append_empty_hint')
  return t('data_source.append_validate_pass')
})

const sourceSheetOptions = computed(() => sheets.value.map(s => s.sheetName))

const reupload = () => {
  emit('reupload')
}

const open = async (node: any, fileData: any) => {
  datasourceId.value = node?.id || ''
  fileName.value = fileData?.excelLabel || fileData?.fileName || ''
  fileSize.value = fileData?.sheets?.[0]?.size || ''
  fileKey.value = fileData?.path || ''
  uploadedFileData.value = fileData
  visible.value = true
  forceAppend.value = false
  selectedSheets.value = []
  validateResult.value = null
  initialValidateResult.value = null
  validationFailed.value = false
  confirmVisible.value = false
  confirmValidating.value = false
  await loadPreview()
}

const loadPreview = async () => {
  loading.value = true
  try {
    const res: any = await previewAppend({
      datasourceId: datasourceId.value,
      fileKey: fileKey.value
    })
    if (res?.code !== 0) return
    sheets.value = res.data?.sheets || []
    fileFingerprint.value = res.data?.fileFingerprint || ''
    for (const sheet of sheets.value) {
      mappingState[sheet.sheetName] = {}
      for (const m of sheet.mappings || []) {
        mappingState[sheet.sheetName][m.targetField] = m.sourceColumn
      }
    }
    currentSheet.value = sheets.value[0]?.sheetName || ''
    activeTab.value = 'preview'
    validationFailed.value = false
  } finally {
    loading.value = false
  }
}

const buildSheets = () => {
  return sheets.value.map(sheet => ({
    sheetName: sheet.sheetName,
    mappings: (sheet.targetFields || [])
      .map(target => ({
        targetField: target,
        sourceColumn: mappingState[sheet.sheetName]?.[target] || null
      }))
      .filter(m => m.sourceColumn)
  }))
}

const checkMapping = (): boolean => {
  if (hasBlockingSheetIssue.value) {
    ElMessage.warning(t('data_source.append_unmatched_tip'))
    return false
  }
  for (const sheet of sheets.value) {
    const mapping = mappingState[sheet.sheetName] || {}
    const missing = (sheet.targetFields || []).filter(f => !mapping[f])
    if (missing.length) {
      ElMessage.warning(t('data_source.append_unmatched_sheet', { sheet: sheet.sheetName }))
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
  fileFingerprint: fileFingerprint.value,
  force,
  sheets: buildSheets().filter(s => !sheetNames || sheetNames.includes(s.sheetName))
})

const onSave = async () => {
  if (!checkMapping()) return
  saving.value = true
  try {
    const res: any = await validateAppend(buildPayload(false))
    if (res?.code !== 0) return
    validateResult.value = res.data
    initialValidateResult.value = res.data
    const failed = (res.data?.sheets || []).some(
      (s: any) => s.status === 'FAILED' || (s.errorRows || 0) > 0
    )
    if (failed) {
      validationFailed.value = true
      confirmVisible.value = false
      activeTab.value = 'validation'
    } else {
      validationFailed.value = false
      forceAppend.value = false
      selectedSheets.value = (res.data?.sheets || [])
        .filter((s: any) => s.status !== 'FAILED')
        .map((s: any) => s.sheetName)
      confirmVisible.value = true
    }
  } finally {
    saving.value = false
  }
}

const refreshValidation = async (force: boolean) => {
  if (!confirmVisible.value) return
  confirmValidating.value = true
  try {
    const res: any = await validateAppend(buildPayload(force))
    if (res?.code !== 0) return
    validateResult.value = res.data
  } finally {
    confirmValidating.value = false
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
  return t('data_source.append_check_pass')
}

const downloadValidationErrors = async () => {
  const batchId = validateResult.value?.batchId
  if (!batchId) return
  try {
    const res: any = await exportAppendErrors(batchId)
    const blob = res?.data instanceof Blob ? res.data : res
    if (!blob) return
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `excel_append_errors_${batchId}.csv`
    document.body.appendChild(a)
    a.click()
    a.remove()
    URL.revokeObjectURL(url)
  } catch (e) {
    // 下载失败时请求层已提示，这里不再重复处理
  }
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
          <button
            v-for="sheet in sheets"
            :key="sheet.sheetName"
            :class="currentSheet === sheet.sheetName ? 'active' : ''"
            @click="currentSheet = sheet.sheetName"
          >
            {{ sheet.sheetName }}
          </button>
          <span class="spacer" />
        </div>
        <div class="preview-actions">
          <div class="inline-tabs">
            <button :class="activeTab === 'preview' ? 'active' : ''" @click="activeTab = 'preview'">
              {{ t('data_source.append_data_preview') }}
            </button>
            <button :class="activeTab === 'mapping' ? 'active' : ''" @click="activeTab = 'mapping'">
              {{ t('data_source.append_field_mapping') }}
              <span v-if="hasUnmatched || hasDuplicateSource" class="small-error">1</span>
            </button>
            <button
              v-if="validationFailed"
              :class="activeTab === 'validation' ? 'active' : ''"
              @click="activeTab = 'validation'"
            >
              {{ t('data_source.append_validation_result') }}
            </button>
          </div>
          <span class="spacer" />
          <span class="muted field-count">
            {{
              t('data_source.append_field_count', {
                count: currentSheetData.targetFields?.length || 0
              })
            }}
            ·
            {{ t('data_source.append_row_count', { rows: currentSheetData.estimatedRows || 0 }) }}
          </span>
        </div>

        <div v-if="hasUnmatched || hasDuplicateSource" class="append-notice error">
          <component :is="icon_warning_colorful_red" class="notice-icon" />
          <span>{{ hasUnmatched ? diffNotice : t('data_source.append_duplicate_source') }}</span>
          <el-button link class="handle-diff" @click="activeTab = 'mapping'">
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
        <div v-else-if="activeTab === 'mapping'" class="append-hint muted">
          {{ t('data_source.append_mapping_only') }}
        </div>

        <div v-if="activeTab === 'preview'" class="editor-preview">
          <div class="table-scroll preview-scroll">
            <table class="data-table preview-table" :style="previewTableStyle">
              <thead>
                <tr>
                  <th v-for="col in currentSheetData.sourceColumns" :key="col">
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
            <div v-if="!previewRows.length" class="empty-state">
              {{ t('data_source.append_no_data') }}
            </div>
          </div>
        </div>
        <div v-else-if="activeTab === 'mapping'" class="mapping-area">
          <div class="sheet-map">
            <span>{{ t('data_source.append_target_table') }}{{ currentSheetData.sheetName }}</span>
            <span class="muted">{{ t('data_source.append_source_sheet') }}</span>
            <el-select v-model="currentSheet" size="small" class="sheet-select">
              <el-option v-for="s in sourceSheetOptions" :key="s" :label="s" :value="s" />
            </el-select>
          </div>
          <FieldMappingTable
            :target-fields="currentSheetData.targetFields"
            :source-columns="currentSheetData.sourceColumns"
            :mapping="currentMapping"
            :field-types="currentSheetData.targetFieldTypes"
            @change="setSource"
          />
        </div>
        <div v-else class="data-errors">
          <div class="append-notice error">
            <component :is="icon_warning_colorful_red" class="notice-icon" />
            <span>{{
              t('data_source.append_validation_failed_detail', { detail: validationDetail })
            }}</span>
          </div>
          <table class="data-table error-table">
            <thead>
              <tr>
                <th>Sheet</th>
                <th>行号</th>
                <th>字段</th>
                <th>失败原因</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(error, index) in errorRows" :key="index">
                <td>{{ error.sheet }}</td>
                <td>{{ error.rowNumber }}</td>
                <td>{{ error.field }}</td>
                <td>{{ error.message }}</td>
              </tr>
            </tbody>
          </table>
          <el-button link class="download-errors" @click="downloadValidationErrors">
            <Icon name="icon_download_outlined" class="download-icon"
              ><icon_download_outlined class="svg-icon"
            /></Icon>
            {{ t('data_source.append_download_errors') }}
          </el-button>
        </div>
      </template>
      <el-empty v-else-if="!loading" :description="t('data_source.append_nothing')" />
    </div>

    <template #footer>
      <div class="append-drawer-footer">
        <span class="footer-note">{{ footerNote }}</span>
        <span class="flex" />
        <el-button @click="close">取消</el-button>
        <el-button
          type="primary"
          :loading="saving"
          :disabled="
            hasUnmatched || hasDuplicateSource || hasBlockingSheetIssue || validationFailed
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
          <tr v-for="sheet in validateResult.sheets" :key="sheet.sheetName">
            <td>
              <el-checkbox
                :model-value="selectedSheets.includes(sheet.sheetName)"
                :disabled="sheet.status === 'FAILED'"
                @change="val => toggleSheet(sheet.sheetName, val)"
              />
            </td>
            <td>{{ sheet.sheetName }}</td>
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
      <span class="spacer" />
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
  :deep(.ed-drawer__body) {
    padding: 0;
    display: flex;
    flex-direction: column;
    overflow: hidden;
  }
  :deep(.ed-drawer__footer) {
    height: 64px;
    padding: 0 24px;
    border-top: 1px solid #dee0e3;
    display: flex;
    align-items: center;
    justify-content: flex-start;
    gap: 12px;
  }
  :deep(.ed-drawer__footer .ed-button) {
    min-width: 80px;
    border-radius: 6px;
  }
}

.excel-append {
  width: 800px;
  max-width: calc(100% - 48px);
  margin: 0 auto;
  padding: 25px 0 88px;
  height: 100%;
  overflow: auto;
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
  flex-shrink: 0;
  min-height: 36px;
  border-bottom: 1px solid #dee0e3;
}

.sheet-tabs button {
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

.sheet-tabs button.active {
  color: #3370ff;
  border-color: #dee0e3;
  border-top: 2px solid #3370ff;
  background: #fff;
  border-bottom: 1px solid #fff;
  margin-bottom: -1px;
  border-radius: 3px 3px 0 0;
}

.preview-actions {
  display: flex;
  align-items: center;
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
  background: #fff0ef;
  color: #d83931;
  font-size: 11px;
  margin-left: 4px;
}

.spacer {
  flex: 1;
}

.field-count {
  font-size: 12px;
  color: #8f959e;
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
  flex: 1;
  min-height: 160px;
  border: 1px solid #dee0e3;
  border-radius: 4px;
  overflow: hidden;
}

.preview-scroll {
  position: relative;
  overflow: auto;
  min-height: 0;
  flex: 1;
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

.data-errors {
  margin-top: 4px;
}

.data-errors .append-notice {
  margin-bottom: 16px;
}

.error-table {
  border-collapse: separate;
  border-spacing: 0;
  width: 100%;
  font-size: 13px;
  text-align: left;
  white-space: nowrap;
}

.error-table th {
  background: #f5f6f7;
  color: #646a73;
  font-weight: 400;
  padding: 10px 12px;
  border-bottom: 1px solid #dee0e3;
}

.error-table td {
  padding: 9px 12px;
  height: 40px;
  border-bottom: 1px solid #dee0e3;
}

.download-errors {
  margin-top: 16px;
  padding: 0;
  color: #3370ff;
}

.download-icon {
  width: 16px;
  height: 16px;
  margin-right: 4px;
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

.append-confirm-dialog {
  :deep(.ed-dialog__header) {
    padding: 18px 24px;
    border-bottom: 1px solid #dee0e3;
  }
  :deep(.ed-dialog__body) {
    padding: 24px;
  }
  :deep(.ed-dialog__footer) {
    padding: 14px 24px;
    border-top: 1px solid #dee0e3;
    display: flex;
    align-items: center;
    gap: 10px;
  }
  :deep(.ed-dialog__footer .ed-button) {
    min-width: 80px;
    border-radius: 6px;
  }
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
