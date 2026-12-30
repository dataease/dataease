<script setup lang="ts">
import { emptyStateIcons } from '@/utils/emptyStateIcons'
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { uuid } from 'vue-uuid'
import icon_searchOutline_outlined from '@/assets/svg/icon_search-outline_outlined.svg'
import useClipboard from 'vue-clipboard3'
import { isMetadataRunning, useMetadataAiTasks } from './metadataAiTasks'
import { useMetadataAiResult } from './metadataAiResult'
import { errorBody, isRequestError } from '@/config/axios/error'
import { aiFailureKey, rejectedAdmission } from '@/api/aiService'
import { ElMessage } from 'element-plus-secondary'
import { listDatasourceTables } from '@/api/datasource'
import {
  getMetadataAiTask,
  type MetadataAiKind,
  type MetadataAiTask
} from '@/api/datasourceMetadataAi'
import { useI18n } from '@/hooks/web/useI18n'

const props = defineProps<{
  datasourceId: string
  datasourceName: string
  kind: MetadataAiKind
  semanticTables?: { tableName: string; name?: string | null }[]
}>()
const emit = defineEmits<{ refresh: [] }>()
const { t: tr } = useI18n('datasourceMetadata')
const { t } = useI18n()
const { toClipboard } = useClipboard()
const tasks = useMetadataAiTasks()
const open = ref(false)
const checking = ref(false)
const submissionError = ref<{ reason: string; rejected: boolean; diagnosticId?: string }>()
// Keep a refused selection only until the same scope can reopen and validate it.
let pendingSelection: string[] | undefined
const copyNumber = async (id: string) => {
  try {
    await toClipboard(id)
    ElMessage.success(t('data_set.copied_successfully'))
  } catch {
    ElMessage.warning(t('ai_conversation.copy_failed'))
  }
}
const taskLoading = ref(false)
const tablesLoading = ref(false)
const submitting = ref(false)
const busy = computed(() => taskLoading.value || tablesLoading.value || submitting.value)
const loadError = ref('')
const task = ref<MetadataAiTask | null>(null)
const selected = ref<string[]>([])
const options = ref<{ tableName: string; name?: string | null }[]>([])
const title = computed(() => tr(props.kind === 'RELATION' ? 'discover' : 'complete'))
const statusLabel = (status?: MetadataAiTask['status']) =>
  tr(status === 'FAILED' && props.kind !== 'RELATION' ? 'aiSemanticFailed' : 'aiStatus' + status)
const tableComment = (table: { tableName: string; name?: string | null }) =>
  table.name?.trim() && table.name !== table.tableName ? table.name : '-'
const selectionLimit = 30
const search = ref('')
const filteredOptions = computed(() => {
  const keyword = search.value.trim().toLowerCase()
  return options.value.filter(table => table.tableName.toLowerCase().includes(keyword))
})
const selectionTarget = computed(() => Math.min(selectionLimit, options.value.length))
const allFilteredSelected = computed(
  () =>
    filteredOptions.value.length > 0 &&
    filteredOptions.value.every(table => selected.value.includes(table.tableName))
)
const selectionFull = computed(
  () =>
    allFilteredSelected.value ||
    (selected.value.length >= selectionLimit &&
      filteredOptions.value.some(table => selected.value.includes(table.tableName)))
)
const toggleAll = () => {
  if (selectionFull.value) {
    const visible = new Set(filteredOptions.value.map(table => table.tableName))
    selected.value = selected.value.filter(name => !visible.has(name))
    return
  }
  selected.value = Array.from(
    new Set([...selected.value, ...filteredOptions.value.map(table => table.tableName)])
  ).slice(0, selectionLimit)
}
const min = computed(() => (props.kind === 'RELATION' ? 2 : 1))
const running = computed(() => isMetadataRunning(task.value))
const reviewing = ref(false)
const selectAllVisible = computed(
  () =>
    options.value.length > 0 &&
    !busy.value &&
    !loadError.value &&
    !running.value &&
    !reviewing.value &&
    !checking.value
)
const result = useMetadataAiResult()
const refreshKey = ref(0)
let generation = 0
let timer: ReturnType<typeof setTimeout> | undefined

const current = (key: number) => key === generation && tasks.sameIdentity()

const explainFailure = (error: unknown) => {
  const response = isRequestError(error) ? error.response : undefined
  const { messageKey } = errorBody(response?.data)
  const code =
    typeof messageKey === 'string' && messageKey.startsWith('i18n_ai_')
      ? messageKey.slice('i18n_ai_'.length)
      : ''
  const restricted =
    response?.status === 401 ||
    response?.status === 403 ||
    ['forbidden', 'permission_unconfirmed', 'disabled', 'organization_disabled'].includes(code)
  const key = aiFailureKey(code)
  const reason =
    code === 'forbidden'
      ? t('ai_conversation.operation_forbidden')
      : key !== 'test_failed'
      ? t('ai_service.' + key)
      : restricted
      ? t('ai_conversation.access_denied')
      : ''
  return { code, restricted, reason }
}

const clearProtected = () => {
  clearTimeout(timer)
  selected.value = []
  options.value = []
  search.value = ''
  task.value = null
}

const readFailed = (error: unknown) => {
  const { code, restricted, reason } = explainFailure(error)
  if (restricted) {
    clearProtected()
    if (code !== 'permission_unconfirmed') pendingSelection = undefined
    submissionError.value = undefined
  }
  loadError.value = reason || tr('loadFailed')
}

const display = (data: MetadataAiTask | null, refresh = false) => {
  clearTimeout(timer)
  if (submitting.value) open.value = false
  submitting.value = false
  checking.value = false
  reviewing.value = Boolean(
    open.value &&
      running.value &&
      data?.owned &&
      data.id === task.value?.id &&
      !isMetadataRunning(data) &&
      (props.kind === 'RELATION' || data.tables?.length)
  )
  if (reviewing.value && data && props.kind === 'RELATION') {
    data.summary ??= task.value?.summary
    data.preview ??= task.value?.preview
  } else if (reviewing.value && data?.tables) {
    const previous = task.value?.tables
    data.tables = data.tables.map(table => {
      const live = previous?.find(item => item.tableName === table.tableName)
      return { ...table, summary: live?.summary, preview: live?.preview }
    })
  }
  task.value = data
  if (refresh) emit('refresh')
  if (data?.refreshAt && !running.value) {
    const key = generation
    const delay = Math.min(2147483647, Math.max(1000, data.refreshAt - Date.now()))
    timer = setTimeout(() => {
      if (!current(key)) return
      // Expiry must not race a table permission check or reset its failure.
      if (tablesLoading.value || loadError.value) task.value = null
      else void loadTask()
    }, delay)
  }
}

const drawer = {
  display,
  pending(confirming: boolean) {
    submitting.value = true
    checking.value = confirming
  },
  failed(error: unknown, submission: boolean) {
    if (!submission) {
      task.value = null
      readFailed(error)
      return
    }
    submitting.value = false
    checking.value = false
    const receipt = rejectedAdmission(error)
    const { code, restricted, reason } = explainFailure(error)
    if (code === 'permission_unconfirmed' || (receipt && !open.value)) {
      pendingSelection = code === 'forbidden' ? [] : selected.value
    }
    if (restricted) {
      clearProtected()
      loadError.value = reason
    }
    submissionError.value = {
      rejected: !!receipt,
      reason: reason || (receipt ? t('ai_conversation.unknown_failure') : tr('aiUnconfirmed')),
      diagnosticId: receipt?.diagnosticId
    }
    if (!open.value) ElMessage.error(submissionError.value.reason)
    else if (!restricted && !options.value.length) {
      // A reattached drawer may have opened while the original receipt was still pending.
      pendingSelection = selected.value
      refreshKey.value++
    }
  }
}

const loadTask = async () => {
  const key = ++generation
  clearTimeout(timer)
  reviewing.value = false
  task.value = null
  loadError.value = ''
  if (tasks.resume(props, drawer)) {
    taskLoading.value = false
    return
  }
  taskLoading.value = true
  try {
    const { data } = await getMetadataAiTask(props.datasourceId, props.kind)
    if (!current(key)) return
    if (data && isMetadataRunning(data)) void tasks.track(props, drawer, data)
    else display(data)
  } catch (error) {
    if (current(key)) readFailed(error)
  } finally {
    if (current(key)) taskLoading.value = false
  }
}

const scopeChanged = () => {
  tasks.detach(drawer)
  open.value = false
  submitting.value = false
  checking.value = false
  submissionError.value = undefined
  pendingSelection = undefined
  clearProtected()
  void loadTask()
}
watch([() => props.datasourceId, () => props.kind, tasks.owner], scopeChanged, { flush: 'sync' })
onBeforeUnmount(() => {
  ++generation
  clearTimeout(timer)
  tasks.detach(drawer)
})
void loadTask()

watch([open, refreshKey, running], async ([visible, , active], [, , wasActive], onCleanup) => {
  let cancelled = false
  onCleanup(() => {
    cancelled = true
    tablesLoading.value = false
  })
  if (!visible || submitting.value || active || !tasks.sameIdentity()) return
  if (!pendingSelection) submissionError.value = undefined
  selected.value = []
  search.value = ''
  options.value = []
  // Opening during a run keeps its poll alive. Once it ends the poll already supplied the status.
  if (!wasActive) await loadTask()
  if (cancelled || running.value || loadError.value || !tasks.sameIdentity()) return
  tablesLoading.value = true
  try {
    const tables =
      props.kind === 'RELATION'
        ? (await listDatasourceTables({ datasourceId: props.datasourceId }, true)).data
        : props.semanticTables ?? []
    if (cancelled || loadError.value || !tasks.sameIdentity()) return
    options.value = tables
    if (pendingSelection) {
      const available = new Set(options.value.map(table => table.tableName))
      selected.value = pendingSelection.filter(name => available.has(name))
      pendingSelection = undefined
    }
  } catch (error) {
    if (!cancelled && !loadError.value && tasks.sameIdentity()) readFailed(error)
  } finally {
    if (!cancelled) tablesLoading.value = false
  }
})

const submit = async () => {
  if (
    busy.value ||
    loadError.value ||
    running.value ||
    !tasks.sameIdentity() ||
    selected.value.length < min.value ||
    selected.value.length > selectionLimit
  )
    return
  ++generation
  clearTimeout(timer)
  submissionError.value = undefined
  await tasks.track(props, drawer, { tables: selected.value, submissionKey: uuid.v4() })
}
</script>

<template>
  <el-tooltip
    :content="
      task?.status === 'QUEUED' ? tr('aiStatusQUEUED') : tr('aiTaskRunning', { name: title })
    "
    :disabled="!running"
  >
    <span class="metadata-ai-trigger"
      ><el-button type="primary" :disabled="busy && !checking" @click="open = true">{{
        title
      }}</el-button></span
    >
  </el-tooltip>
  <el-drawer
    v-model="open"
    :title="title"
    size="min(600px, 100vw)"
    class="metadata-ai-drawer"
    header-class="metadata-ai-drawer-header"
    body-class="metadata-ai-drawer-body"
    footer-class="metadata-ai-drawer-footer"
    append-to-body
  >
    <template #header="{ titleId, titleClass }">
      <div class="metadata-ai-title">
        <div :id="titleId" :class="titleClass">{{ title }}</div>
        <div v-if="datasourceName" class="metadata-ai-subtitle">
          {{ tr('aiDatasource', { name: datasourceName }) }}
        </div>
      </div>
    </template>
    <div v-loading="busy && !checking" class="metadata-ai-content">
      <el-alert v-if="checking" :title="tr('aiChecking')" type="info" :closable="false" show-icon />
      <div v-else-if="submissionError" role="alert" class="metadata-ai-result">
        <strong v-if="submissionError.rejected">{{ tr('aiRejected') }}</strong>
        <p>{{ submissionError.reason }}</p>
        <template v-if="submissionError.diagnosticId">
          <span>{{ tr('aiDiagnosticRequest') }} {{ submissionError.diagnosticId }}</span>
          <el-button text @click="copyNumber(submissionError.diagnosticId)">{{
            t('ai_conversation.copy_number')
          }}</el-button>
        </template>
      </div>
      <div
        v-else-if="task && (running || reviewing)"
        class="metadata-ai-result metadata-ai-progress"
      >
        <strong>{{ statusLabel(task.status) }}</strong>
        <template v-if="kind === 'SEMANTIC' && task.tables?.length">
          <details
            v-for="table in task.tables"
            :key="table.tableName"
            :open="table.status === 'RUNNING'"
          >
            <summary>
              <span>{{ table.tableName }}</span>
              <span>{{ tr('aiStatus' + table.status) }}</span>
            </summary>
            <p v-if="table.summary">{{ table.summary }}</p>
            <p v-if="table.preview" class="metadata-ai-output">{{ table.preview }}</p>
          </details>
        </template>
        <template v-else>
          <p v-if="reviewing">{{ result.message(kind, task) }}</p>
          <details v-if="running || task.summary">
            <summary>{{ tr('aiAnalysis') }}</summary>
            <p>
              {{ task.summary || tr(kind === 'RELATION' ? 'aiRelationBasis' : 'aiSemanticBasis') }}
            </p>
          </details>
          <p v-if="task.preview">
            {{ task.preview }}
          </p>
        </template>
      </div>
      <template v-if="loadError">
        <p v-if="submissionError?.reason !== loadError">{{ loadError }}</p>
        <el-button @click="refreshKey++">{{ tr('retry') }}</el-button>
      </template>
      <section v-else-if="!busy && !running && !reviewing" class="metadata-ai-selection">
        <div class="metadata-ai-selection-header">
          <h3 class="metadata-ai-heading">{{ tr('aiTables') }}</h3>
          <p class="metadata-ai-description">
            {{
              tr(kind === 'RELATION' ? 'aiRelationScope' : 'aiSemanticScope', {
                limit: selectionLimit
              })
            }}
          </p>
        </div>
        <el-input
          v-model="search"
          :placeholder="tr('aiSearchPhysicalTableName')"
          :aria-label="tr('aiSearchPhysicalTableName')"
          clearable
          class="metadata-ai-search"
        >
          <template #prefix>
            <el-icon class="metadata-ai-search-icon"
              ><icon_searchOutline_outlined class="svg-icon"
            /></el-icon>
          </template>
        </el-input>
        <div v-if="filteredOptions.length" class="metadata-ai-table-list">
          <el-checkbox-group v-model="selected" class="metadata-ai-table-grid">
            <el-checkbox
              v-for="table in filteredOptions"
              :key="table.tableName"
              class="metadata-ai-table"
              :value="table.tableName"
              :disabled="selected.length >= selectionLimit && !selected.includes(table.tableName)"
            >
              <span class="metadata-ai-table-copy">
                <span class="metadata-ai-table-name" :title="table.tableName">
                  {{ table.tableName }}
                </span>
                <span class="metadata-ai-table-comment" :title="tableComment(table)">
                  {{ tableComment(table) }}
                </span>
              </span>
            </el-checkbox>
          </el-checkbox-group>
        </div>
        <el-empty
          v-else
          class="metadata-ai-empty"
          :image="emptyStateIcons[options.length ? 'no-search-results' : 'no-data']"
          :image-size="125"
          :description="tr(options.length ? 'aiNoSearchResults' : 'aiNoTables')"
        />
      </section>
    </div>
    <template #footer>
      <el-checkbox
        v-if="selectAllVisible"
        class="metadata-ai-select-all"
        :model-value="allFilteredSelected"
        :indeterminate="!allFilteredSelected && selected.length > 0"
        :disabled="!filteredOptions.length || busy"
        @change="toggleAll"
      >
        <span aria-live="polite" class="metadata-ai-count">
          {{ tr('aiSelectedCount', { count: selected.length, limit: selectionTarget }) }}
        </span>
      </el-checkbox>
      <div class="metadata-ai-footer-actions">
        <el-button @click="open = false">{{ t('common.cancel') }}</el-button>
        <el-button v-if="reviewing" type="primary" @click="reviewing = false">
          {{ tr('aiSelectTables') }}
        </el-button>
        <el-button
          v-else-if="!loadError && !running"
          type="primary"
          class="metadata-ai-submit"
          :loading="busy"
          :disabled="selected.length < min"
          @click="submit"
        >
          {{ tr(kind === 'RELATION' ? 'aiDiscoverRelations' : 'aiStart') }}
        </el-button>
      </div>
    </template>
  </el-drawer>
</template>

<style scoped>
.metadata-ai-search {
  flex-shrink: 0;
  margin-bottom: 16px;
}

/* stylelint-disable-next-line selector-class-pattern -- Element Plus input wrapper */
.metadata-ai-search :deep(.ed-input__wrapper) {
  padding: 1px 12px;
}

.metadata-ai-search-icon {
  font-size: 16px;
}

.metadata-ai-empty {
  width: 248px;
  padding: 0;
  margin: 24px auto 0;
}

/* stylelint-disable-next-line selector-class-pattern -- Element Plus empty image */
.metadata-ai-empty :deep(.ed-empty__image) {
  width: 125px;
  height: 125px;
}

/* stylelint-disable-next-line selector-class-pattern -- Element Plus empty description */
.metadata-ai-empty :deep(.ed-empty__description) {
  margin-top: 8px;
}

/* stylelint-disable-next-line selector-class-pattern -- Element Plus empty description */
.metadata-ai-empty :deep(.ed-empty__description p) {
  font-size: 14px;
  font-weight: 400;
  line-height: 22px;
  color: #646a73;
}

.metadata-ai-result {
  flex-shrink: 0;
  max-height: 40%;
  margin-bottom: 12px;
  overflow-y: auto;
  overflow-wrap: anywhere;
  font-size: 14px;
  line-height: 22px;

  p {
    margin: 8px 0 0;
  }
}

.metadata-ai-progress {
  max-height: none;
  min-height: 0;
  margin-bottom: 0;
  flex: 1;

  strong {
    display: block;
    font-weight: 600;
  }

  details {
    padding: 10px 14px;
    margin: 12px 0 16px;
    font-size: 13px;
    line-height: 20px;
    color: var(--ed-text-color-secondary);
    background: var(--ed-fill-color-light);
    border-radius: 6px;
  }

  .metadata-ai-output {
    margin-top: 12px;
    font-size: 14px;
    line-height: 22px;
    color: var(--ed-text-color-primary);
  }

  summary {
    font-weight: 500;
    cursor: pointer;

    span:first-child {
      margin-right: 12px;
      font-weight: 600;
      color: var(--ed-text-color-primary);
    }
  }

  p {
    white-space: pre-wrap;
  }
}

.metadata-ai-trigger {
  display: inline-flex;
}

.metadata-ai-content {
  display: flex;
  flex-direction: column;
  height: 100%;
  font-size: 14px;
  line-height: 22px;
}

.metadata-ai-selection {
  display: flex;
  flex-direction: column;
  min-height: 0;
  flex: 1;
}

.metadata-ai-selection-header {
  flex-shrink: 0;
  margin-bottom: 16px;
}

.metadata-ai-table-list {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior-y: contain;
}

.metadata-ai-title {
  min-width: 0;
}

.metadata-ai-subtitle {
  margin-top: 4px;
  overflow: hidden;
  font-size: 14px;
  font-weight: 400;
  line-height: 22px;
  color: #646a73;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.metadata-ai-heading {
  margin: 0 0 4px;
  font-size: 16px;
  font-weight: 500;
  line-height: 24px;
  color: var(--ed-text-color-primary, #1f2329);
}

.metadata-ai-description {
  margin: 0;
  font-size: 14px;
  line-height: 22px;
  color: #646a73;
}

.metadata-ai-table-grid {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.metadata-ai-table,
.metadata-ai-select-all {
  --ed-checkbox-input-width: 16px;
  --ed-checkbox-input-height: 16px;
  --ed-checkbox-border-radius: 2px;
  --ed-checkbox-input-border: 1px solid #8f959e;
  --ed-checkbox-bg-color: #fff;
}

.metadata-ai-table {
  display: flex;
  height: auto;
  min-height: 62px;
  padding: 8px 16px;
  margin: 0;
  cursor: pointer;
  border: 1px solid var(--ed-border-color-light, #dee0e3);
  border-radius: 6px;
  box-sizing: border-box;
  align-items: center;

  &:has(input:checked) {
    border-color: var(--ed-color-primary, #3370ff);
  }

  &:has(input:disabled) {
    cursor: not-allowed;
  }
}

/* stylelint-disable-next-line selector-class-pattern -- Element Plus checkbox label */
.metadata-ai-table :deep(.ed-checkbox__label) {
  min-width: 0;
  padding-left: 12px;
  color: var(--ed-text-color-primary, #1f2329);
}

.metadata-ai-table-copy {
  display: grid;
  gap: 2px;
  min-width: 0;
}

.metadata-ai-table-name,
.metadata-ai-table-comment {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.metadata-ai-table-name {
  font-size: 14px;
  font-weight: 400;
  line-height: 22px;
  color: var(--ed-text-color-primary, #1f2329);
}

.metadata-ai-table-comment {
  font-size: 12px;
  font-weight: 400;
  line-height: 20px;
  color: #646a73;
}

.metadata-ai-select-all {
  height: auto;
  min-width: 0;
  margin-right: 0;
}

/* stylelint-disable-next-line selector-class-pattern -- Element Plus checkbox label */
.metadata-ai-select-all :deep(.ed-checkbox__label) {
  padding-left: 8px;
}

.metadata-ai-count {
  font-size: 14px;
  font-weight: 400;
  line-height: 22px;
  color: var(--ed-text-color-primary, #1f2329);
}

.metadata-ai-footer-actions {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-left: auto;
}

/* stylelint-disable-next-line selector-class-pattern -- Element Plus button */
.metadata-ai-footer-actions :deep(.ed-button) {
  width: 80px;
  padding: 8px 12px;
}

/* stylelint-disable-next-line selector-class-pattern -- Element Plus button sibling margin */
.metadata-ai-footer-actions :deep(.ed-button + .ed-button) {
  margin-left: 0;
}

.metadata-ai-submit.is-disabled {
  color: #fff;
  background-color: #bbbfc4;
  border-color: #bbbfc4;
}

:global(.ed-drawer.metadata-ai-drawer) {
  box-shadow: -6px 0 24px rgb(31 35 41 / 8%);
}

:global(.metadata-ai-drawer-header) {
  position: relative;
  height: auto;
  padding: 16px 24px;
  margin-bottom: 0;
  flex: none;
  border-bottom: 1px solid rgb(31 35 41 / 15%);
}

/* stylelint-disable-next-line selector-class-pattern -- Element Plus drawer close button */
:global(.metadata-ai-drawer-header .ed-drawer__close-btn) {
  top: 50%;
  transform: translateY(-50%);
}

:global(.metadata-ai-drawer-body) {
  display: flex;
  flex-direction: column;
  min-height: 0;
  padding: 24px;
  overflow: hidden;
}

:global(.metadata-ai-drawer-footer) {
  position: static;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  height: auto;
  flex: none;
  padding: 16px 24px;
  text-align: left;
  border-top: 1px solid rgb(31 35 41 / 15%);
  box-shadow: none;
}
</style>
