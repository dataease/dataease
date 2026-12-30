<script setup lang="ts">
import { computed, ref, useId, watch } from 'vue'
import dayjs from 'dayjs'
import { ElMessage, messageDefaults } from 'element-plus-secondary/es'
import { useI18n } from '@/hooks/web/useI18n'
import { presentError } from '@/config/axios/errorPresenter'
import { useLocaleStoreWithOut } from '@/store/modules/locale'
import sheetIcon from '@/assets/svg/icon_spreadsheet_outlined.svg'
import searchIcon from '@/assets/svg/icon_search-outline_outlined.svg'
import filterIcon from '@/assets/svg/icon-filter.svg'
import infoIcon from '@/assets/svg/icon_info_outlined.svg'
import downloadIcon from '@/assets/svg/icon_download_outlined.svg'
import type UniverSheet from './UniverSheet.vue'
import {
  hasSpreadsheetExportPermission,
  submitSpreadsheetExport,
  type ExportSource
} from '../excel-export/api'
import { captureExportFilters, getExportFilterValuesBySheet } from '../excel-export/runtime'
import { SpreadsheetFilterValidationError } from '../plugins/DataEaseFilterPlugin/services/filter-runtime.service'

defineOptions({ inheritAttrs: false })
const props = defineProps<{
  resourceId?: string | number | null
  source: ExportSource
  name: string
  sheet?: InstanceType<typeof UniverSheet> | null
  getEditData?: () => Promise<string>
  publishedData?: string
  publishedVersion?: string
  disabled?: boolean
  dirty?: boolean
  hideTrigger?: boolean
}>()
const { t } = useI18n()
const { t: tr } = useI18n('spreadsheet.excel_export')
const localeStore = useLocaleStoreWithOut()
const fileNameId = useId()
const SEARCH_THRESHOLD = 10
const MAX_NAME_LENGTH = 120
const invalidName = /[\\/:*?"<>|]/
const allowed = ref(false)
const visible = ref(false)
const submitting = ref(false)
const fileName = ref('')
const search = ref('')
const keepFormat = ref(true)
const sheets = ref<{ id: string; name: string }[]>([])
const selected = ref<string[]>([])
const filterValues = ref(new Map<string, Set<string>>())
const selectedIds = computed(() => new Set(selected.value))
const hasInvalidChars = computed(() => invalidName.test(fileName.value))
const validName = computed(() => !!fileName.value.trim() && !hasInvalidChars.value)
const canExport = computed(() => allowed.value || (props.source === 'edit' && !props.resourceId))
const sourceLabel = computed(() => {
  if (props.source === 'preview') return tr('published')
  return props.dirty ? tr('unsaved') : tr('editing')
})
const filterSummary = computed(() =>
  sheets.value
    .flatMap(({ id, name }) => {
      const values = filterValues.value.get(id)
      if (!selectedIds.value.has(id) || !values?.size) return []
      return tr('sheetFilter', { name, values: [...values].join(' / ') })
    })
    .join(' · ')
)
const matching = computed(() => {
  const keyword = search.value.trim().toLocaleLowerCase()
  return sheets.value.filter(sheet => sheet.name.toLocaleLowerCase().includes(keyword))
})
const matchingSelected = computed(
  () => matching.value.filter(sheet => selectedIds.value.has(sheet.id)).length
)
const allMatching = computed(
  () => !!matching.value.length && matchingSelected.value === matching.value.length
)

watch(
  () => props.resourceId,
  async (id, _, onCleanup) => {
    visible.value = false
    allowed.value = false
    if (!id) return
    const controller = new AbortController()
    onCleanup(() => controller.abort())
    try {
      const permitted = await hasSpreadsheetExportPermission(id, controller.signal)
      if (!controller.signal.aborted) allowed.value = permitted
    } catch (error) {
      if (!controller.signal.aborted) presentError(error, tr('permissionFailed'))
    }
  },
  { immediate: true }
)

function open() {
  if (props.disabled || !canExport.value) return
  if (!props.resourceId) {
    ElMessage.warning(tr('saveFirst'))
    return
  }
  const workbook = props.sheet?.getUniverInstance()?.univerApi.getActiveWorkbook()
  if (!workbook) {
    ElMessage.warning(t('spreadsheet.load_error'))
    return
  }
  sheets.value = workbook
    .getSheets()
    .filter(sheet => !sheet.isSheetHidden())
    .map(sheet => ({
      id: sheet.getSheetId(),
      name: sheet.getSheetName()
    }))
  selected.value = sheets.value.map(sheet => sheet.id)
  const base = props.name
    .trim()
    .replace(/[\\/:*?"<>|]/g, '_')
    .slice(0, MAX_NAME_LENGTH - 9)
  fileName.value = base + '_' + dayjs().format('YYYYMMDD')
  search.value = ''
  keepFormat.value = true
  visible.value = true
}

function toggleMatching(check: unknown) {
  const selection = new Set(selected.value)
  for (const sheet of matching.value) {
    if (check) selection.add(sheet.id)
    else selection.delete(sheet.id)
  }
  selected.value = [...selection]
}

let lastFilterError: { message: string; shownAt: number } | undefined
function presentExportError(error: unknown, fallback: string) {
  if (!(error instanceof SpreadsheetFilterValidationError)) {
    presentError(error, fallback)
    return
  }
  // 摘要和提交均需校验，同一条提示显示期间不再重复弹出。
  const now = Date.now()
  if (
    lastFilterError?.message === error.message &&
    now - lastFilterError.shownAt < messageDefaults.duration
  ) {
    return
  }
  lastFilterError = { message: error.message, shownAt: now }
  presentError(error, error.message)
}

watch(visible, async (opened, _, onCleanup) => {
  lastFilterError = undefined
  filterValues.value = new Map()
  const instance = props.sheet?.getUniverInstance()
  if (!opened || !instance) return
  // 默认筛选可能还在初始化，弹窗关闭后忽略这次读取结果。
  let active = true
  onCleanup(() => (active = false))
  try {
    const values = await getExportFilterValuesBySheet(instance)
    if (active) filterValues.value = values
  } catch (error) {
    if (active) presentExportError(error, t('spreadsheet.load_error'))
  }
})

async function submit() {
  const { resourceId, source, publishedData, publishedVersion, getEditData } = props
  const instance = props.sheet?.getUniverInstance()
  if (
    submitting.value ||
    !allowed.value ||
    !resourceId ||
    !instance ||
    !validName.value ||
    !selected.value.length
  )
    return
  submitting.value = true
  try {
    // 预览原文仍用于收集动态表格的筛选条件，只有缺少发布时间的旧数据才需要上传原文。
    const sheetData = source === 'edit' ? await getEditData?.() : publishedData
    if (!sheetData) throw new Error(t('spreadsheet.load_error'))
    const snapshot = JSON.parse(sheetData)
    const conditions = await captureExportFilters(instance, snapshot)
    if (
      !visible.value ||
      props.sheet?.getUniverInstance() !== instance ||
      props.resourceId !== resourceId ||
      props.publishedVersion !== publishedVersion
    )
      return
    // 勾选顺序和搜索条件都不影响导出文件中的页签顺序。
    const sheetIds = sheets.value
      .filter(sheet => selectedIds.value.has(sheet.id))
      .map(sheet => sheet.id)
    const options = {
      sheetIds,
      fileName: fileName.value.trim(),
      keepFormat: keepFormat.value,
      conditions,
      locale: localeStore.getCurrentLocale.lang,
      timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone
    }
    if (source === 'preview' && publishedVersion != null) {
      await submitSpreadsheetExport(resourceId, { ...options, source, publishedVersion })
    } else {
      await submitSpreadsheetExport(resourceId, { ...options, source, sheetData })
    }
    visible.value = false
    ElMessage.success(tr('submitted'))
  } catch (error) {
    presentExportError(error, tr('failed'))
  } finally {
    submitting.value = false
  }
}

defineExpose({ open, canExport })
</script>

<template>
  <el-button v-if="!hideTrigger && canExport" v-bind="$attrs" :disabled="disabled" @click="open">
    {{ tr('title') }}
  </el-button>
  <el-dialog
    v-model="visible"
    :title="tr('title')"
    class="spreadsheet-excel-export-dialog"
    width="680px"
    append-to-body
    align-center
    destroy-on-close
    :close-on-click-modal="!submitting"
    :close-on-press-escape="!submitting"
    :show-close="!submitting"
  >
    <div class="export-source">
      <sheetIcon class="sheet-icon" aria-hidden="true" />
      <div>
        <strong>{{ name }}</strong>
        <small>{{ sourceLabel }}</small>
      </div>
    </div>
    <div class="export-field">
      <label class="field-label" :for="fileNameId">{{ tr('fileName') }}</label>
      <el-input
        v-model="fileName"
        :id="fileNameId"
        :maxlength="MAX_NAME_LENGTH"
        :disabled="submitting"
        :aria-invalid="hasInvalidChars"
        :aria-describedby="hasInvalidChars ? fileNameId + '-error' : undefined"
      >
        <template #append>.xlsx</template>
      </el-input>
      <small v-if="hasInvalidChars" :id="fileNameId + '-error'" class="invalid-name" role="alert">{{
        tr('nameHint')
      }}</small>
    </div>
    <div class="export-field">
      <span class="field-label">{{ tr('sheets') }}</span>
      <div class="sheet-list">
        <div v-if="sheets.length > SEARCH_THRESHOLD" class="sheet-search">
          <el-input
            v-model="search"
            clearable
            :prefix-icon="searchIcon"
            :disabled="submitting"
            :placeholder="tr('search')"
            :aria-label="tr('search')"
          />
        </div>
        <div class="selection-head">
          <el-checkbox
            :model-value="allMatching"
            :indeterminate="!!matchingSelected && !allMatching"
            :disabled="!matching.length || submitting"
            @change="toggleMatching"
            >{{ search.trim() ? tr('selectMatches') : tr('selectAll') }}</el-checkbox
          >
          <small>{{ tr('selected', { count: selected.length, total: sheets.length }) }}</small>
        </div>
        <el-checkbox-group
          v-model="selected"
          class="sheet-options"
          :class="{ 'long-list': sheets.length > SEARCH_THRESHOLD }"
          :disabled="submitting"
          :aria-label="tr('sheets')"
        >
          <el-checkbox v-for="sheet in matching" :key="sheet.id" :value="sheet.id">
            <sheetIcon class="sheet-icon" aria-hidden="true" />
            <span class="sheet-name" :title="sheet.name">{{ sheet.name }}</span>
          </el-checkbox>
          <small v-if="!matching.length" class="empty-list">{{
            sheets.length ? tr('empty') : tr('noSheets')
          }}</small>
        </el-checkbox-group>
      </div>
      <div v-if="filterSummary" class="filter-summary">
        <el-icon aria-hidden="true"><filterIcon /></el-icon>
        <span>{{ tr('appliedFilters', { summary: filterSummary }) }}</span>
      </div>
    </div>
    <div class="format-row">
      <div>
        <strong>{{ tr('format') }}</strong>
        <small>{{ tr('formatHint') }}</small>
      </div>
      <el-switch
        v-model="keepFormat"
        :width="32"
        :aria-label="tr('format')"
        :disabled="submitting"
      />
    </div>
    <div class="static-hint">
      <el-icon :size="16" aria-hidden="true"><infoIcon /></el-icon>
      <span>{{ tr('staticHint') }}</span>
    </div>
    <template #footer>
      <small class="export-summary" aria-live="polite">{{
        selected.length ? tr('summary', { count: selected.length }) : tr('selectOne')
      }}</small>
      <el-button :disabled="submitting" @click="visible = false">{{
        t('commons.cancel')
      }}</el-button>
      <el-button
        type="primary"
        :icon="downloadIcon"
        :disabled="!selected.length || !validName"
        :loading="submitting"
        @click="submit"
        >{{ tr('start') }}</el-button
      >
    </template>
  </el-dialog>
</template>

<style lang="less">
.spreadsheet-excel-export-dialog.ed-dialog {
  --export-padding: 24px;
  display: flex;
  flex-direction: column;
  max-width: calc(100vw - 40px);
  max-height: calc(100dvh - 48px);
  padding: 0;
  border-radius: 8px;

  .ed-dialog__header {
    flex: none;
    display: flex;
    align-items: center;
    min-height: 62px;
    padding: 18px 52px 14px var(--export-padding);
  }
  .ed-dialog__title {
    font-size: 16px;
    font-weight: 600;
  }
  .ed-dialog__body {
    min-height: 0;
    overflow: auto;
    padding: 0 var(--export-padding) var(--export-padding);
    color: var(--ed-text-color-primary);
  }
  small {
    display: block;
    color: var(--ed-text-color-secondary);
    font-size: 12px;
    line-height: 18px;
  }
  .export-source,
  .selection-head,
  .format-row,
  .ed-dialog__footer {
    display: flex;
    align-items: center;
    gap: 12px;
  }
  .export-source {
    margin-bottom: 22px;
    padding: 14px;
    background: var(--ed-fill-color-lighter);
    border: 1px solid var(--ed-border-color-lighter);
    border-radius: 4px;
    overflow-wrap: anywhere;
    small {
      margin-top: 4px;
    }
  }
  strong {
    font-weight: 600;
    line-height: 20px;
  }
  .sheet-icon {
    color: var(--ed-color-success);
    width: 15px;
    height: 15px;
    flex: none;
  }
  .export-source .sheet-icon {
    width: 25px;
    height: 25px;
  }
  .export-field {
    display: block;
    margin-bottom: 20px;
  }
  .field-label {
    display: block;
    margin-bottom: 10px;
    line-height: 20px;
  }
  .ed-input-group {
    height: 34px;
  }
  .ed-input-group__append {
    padding: 0 12px;
  }
  .invalid-name {
    margin-top: 6px;
    color: var(--ed-color-danger);
  }
  .sheet-list {
    border: 1px solid var(--ed-border-color);
    border-radius: 4px;
    overflow: hidden;
  }
  .sheet-search {
    padding: 8px 12px;
    border-bottom: 1px solid var(--ed-border-color);
  }
  .selection-head {
    justify-content: space-between;
    min-height: 38px;
    padding: 0 12px;
    background: var(--ed-fill-color-light);
    border-bottom: 1px solid var(--ed-border-color);
    .ed-checkbox:not(.is-disabled) .ed-checkbox__label {
      color: var(--ed-text-color-primary);
    }
  }
  .sheet-options {
    max-height: 152px;
    overflow: auto;
    overscroll-behavior: contain;
    scrollbar-width: thin;
    &.long-list {
      height: 190px;
      max-height: none;
      scrollbar-gutter: stable;
    }
    .ed-checkbox {
      display: flex;
      height: 38px;
      margin: 0;
      padding: 0 12px;
      & + .ed-checkbox {
        border-top: 1px solid var(--ed-border-color-lighter);
      }
      &:hover {
        background: var(--ed-color-primary-light-9);
      }
      .ed-checkbox__label {
        display: flex;
        align-items: center;
        gap: 8px;
        min-width: 0;
        color: var(--ed-text-color-primary);
      }
    }
  }
  .sheet-name {
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  .empty-list {
    padding: 12px;
  }
  .filter-summary,
  .static-hint {
    display: flex;
    align-items: flex-start;
    gap: 8px;
    overflow-wrap: anywhere;
    .ed-icon {
      flex: none;
      margin-top: 3px;
    }
  }
  .filter-summary {
    gap: 6px;
    margin-top: 10px;
    color: var(--ed-color-primary);
    font-size: 12px;
    line-height: 18px;
  }
  .format-row {
    justify-content: space-between;
    margin-bottom: 20px;
    small {
      margin-top: 6px;
    }
    .ed-switch__core {
      min-width: 32px;
      height: 18px;
    }
    .ed-switch__action {
      width: 14px;
      height: 14px;
    }
    .is-checked .ed-switch__action {
      left: calc(100% - 15px);
    }
  }
  .static-hint {
    padding: 10px 12px;
    border-radius: 4px;
    background: var(--ed-color-primary-light-9);
    color: var(--ed-text-color-regular);
    font-size: 13px;
    line-height: 22px;
    .ed-icon {
      color: var(--ed-color-primary);
    }
  }
  .ed-dialog__footer {
    flex: none;
    justify-content: flex-end;
    border-top: 1px solid var(--ed-border-color-lighter);
    padding: 16px var(--export-padding);
    .ed-button {
      margin: 0;
    }
  }
  .export-summary {
    margin-right: auto;
    text-align: left;
  }
  @media (max-width: 760px) {
    --export-padding: 16px;
    max-width: calc(100vw - 20px);
    max-height: calc(100dvh - 20px);
    .ed-dialog__header {
      min-height: 52px;
    }
    .sheet-options.long-list {
      height: 152px;
    }
    .ed-dialog__footer {
      flex-wrap: wrap;
      padding-block: 12px;
    }
    .export-summary {
      width: 100%;
    }
  }
}
</style>
