<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { uuid } from 'vue-uuid'
import useClipboard from 'vue-clipboard3'
import { useCache } from '@/hooks/web/useCache'
import { useUserStoreWithOut } from '@/store/modules/user'
import { errorBody, isRequestError } from '@/config/axios/error'
import { aiFailureKey, rejectedAdmission } from '@/api/aiService'
import { ElMessage } from 'element-plus-secondary'
import { listDatasourceTables } from '@/api/datasource'
import {
  getMetadataAiTask,
  metadataReadInterrupted,
  submitMetadataAiTask,
  type MetadataAiKind,
  type MetadataAiTask
} from '@/api/datasourceMetadataAi'
import { useI18n } from '@/hooks/web/useI18n'
import { useMetadataAiResult } from './metadataAiResult'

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
const { wsCache } = useCache()
const user = useUserStoreWithOut()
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
const selectionFull = computed(
  () =>
    filteredOptions.value.length > 0 &&
    (filteredOptions.value.every(table => selected.value.includes(table.tableName)) ||
      (selected.value.length >= selectionLimit &&
        filteredOptions.value.some(table => selected.value.includes(table.tableName))))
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
const running = computed(() => task.value?.status === 'QUEUED' || task.value?.status === 'RUNNING')
const refreshKey = ref(0)
let generation = 0
let timer: ReturnType<typeof setTimeout> | undefined

const result = useMetadataAiResult()
const resultMessage = (data: MetadataAiTask) => {
  const error = result.failure(data.errorCode)
  if (data.metadata) {
    return [result.summary(data.metadata, data.status === 'SUCCESS'), error]
      .filter(Boolean)
      .join(' ')
  }
  const counts =
    props.kind === 'RELATION' &&
    data.status === 'SUCCESS' &&
    data.written === 0 &&
    data.skipped === 0
      ? tr('aiNoResults')
      : tr(props.kind === 'RELATION' ? 'aiRelationResult' : 'aiSemanticResult', { ...data })
  return [counts, error].filter(Boolean).join(' ')
}

const finish = (data: MetadataAiTask) => {
  emit('refresh')
  ElMessage({
    message: [statusLabel(data.status), resultMessage(data)].join(' · '),
    type:
      data.status === 'FAILED'
        ? 'error'
        : ['PARTIAL', 'CANCELLED'].includes(data.status)
        ? 'warning'
        : 'success',
    showClose: true,
    duration: 6000
  })
}

// Changing the authenticated scope in another tab can precede the store update.
const scope = () => {
  const proxy = wsCache.get('user.proxyInfo')
  return JSON.stringify([
    props.datasourceId,
    props.kind,
    user.uid,
    user.oid,
    user.proxyInfo?.proxy,
    user.proxyInfo?.proxyOid,
    wsCache.get('user.uid'),
    wsCache.get('user.oid'),
    proxy?.proxy,
    proxy?.proxyOid
  ])
}
let owner = scope()
const current = (key: number) => key === generation && owner === scope()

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

const display = (data: MetadataAiTask | null, key: number, notify = false) => {
  clearTimeout(timer)
  task.value = data
  if (!data) return
  if (running.value) {
    timer = setTimeout(async () => {
      if (!current(key)) return
      try {
        const response = await getMetadataAiTask(
          props.datasourceId,
          props.kind,
          data.owned ? data.id : undefined
        )
        if (!current(key)) return
        // Managers share occupancy, but only the initiator receives completion details.
        display(response.data, key, data.owned && response.data?.id === data.id)
        if (!data.owned && !running.value) emit('refresh')
      } catch (error) {
        if (!current(key)) return
        if (metadataReadInterrupted(error)) display(data, key)
        else {
          task.value = null
          readFailed(error)
        }
      }
    }, 1800)
  } else {
    if (notify && data.owned) finish(data)
    if (data.refreshAt) {
      const delay = Math.min(2147483647, Math.max(1000, data.refreshAt - Date.now()))
      timer = setTimeout(() => {
        if (!current(key)) return
        // Expiry must not race a table permission check or reset its failure.
        if (tablesLoading.value || loadError.value) task.value = null
        else void loadTask()
      }, delay)
    }
  }
}

const loadTask = async () => {
  const key = ++generation
  clearTimeout(timer)
  taskLoading.value = true
  task.value = null
  loadError.value = ''
  try {
    const { data } = await getMetadataAiTask(props.datasourceId, props.kind)
    if (current(key)) display(data, key)
  } catch (error) {
    if (current(key)) readFailed(error)
  } finally {
    if (current(key)) taskLoading.value = false
  }
}

const scopeChanged = () => {
  if (owner === scope()) return
  owner = scope()
  open.value = false
  submitting.value = false
  checking.value = false
  submissionError.value = undefined
  pendingSelection = undefined
  clearProtected()
  void loadTask()
}
watch(scope, scopeChanged, { flush: 'sync' })
window.addEventListener('storage', scopeChanged)
onBeforeUnmount(() => {
  ++generation
  clearTimeout(timer)
  window.removeEventListener('storage', scopeChanged)
})
void loadTask()

watch([open, refreshKey, running], async ([visible, , active], [, , wasActive], onCleanup) => {
  let cancelled = false
  onCleanup(() => {
    cancelled = true
    tablesLoading.value = false
  })
  if (!visible || submitting.value || active) return
  if (owner !== scope()) return scopeChanged()
  if (!pendingSelection) submissionError.value = undefined
  selected.value = []
  search.value = ''
  options.value = []
  // Opening during a run keeps its poll alive. Once it ends the poll already supplied the status.
  if (!wasActive) await loadTask()
  if (cancelled || running.value || loadError.value || owner !== scope()) return
  tablesLoading.value = true
  try {
    const tables =
      props.kind === 'RELATION'
        ? (await listDatasourceTables({ datasourceId: props.datasourceId }, true)).data
        : props.semanticTables ?? []
    if (cancelled || loadError.value || owner !== scope()) return
    options.value = tables
    if (pendingSelection) {
      const available = new Set(options.value.map(table => table.tableName))
      selected.value = pendingSelection.filter(name => available.has(name))
      pendingSelection = undefined
    }
  } catch (error) {
    if (!cancelled && !loadError.value && owner === scope()) readFailed(error)
  } finally {
    if (!cancelled) tablesLoading.value = false
  }
})

const submit = async () => {
  if (
    busy.value ||
    loadError.value ||
    running.value ||
    selected.value.length < min.value ||
    selected.value.length > selectionLimit
  )
    return
  if (scope() !== owner) {
    scopeChanged()
    return
  }
  const key = ++generation
  clearTimeout(timer)
  submitting.value = true
  submissionError.value = undefined
  try {
    const data = await submitMetadataAiTask(
      props.datasourceId,
      props.kind,
      selected.value,
      uuid.v4(),
      () => current(key),
      () => {
        checking.value = true
      }
    )
    if (!current(key) || !data) return
    open.value = false
    display(data, key, true)
  } catch (error) {
    if (!current(key)) return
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
  } finally {
    if (current(key)) {
      submitting.value = false
      checking.value = false
    }
  }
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
    size="min(780px, 100vw)"
    header-class="metadata-ai-drawer-header"
    body-class="metadata-ai-drawer-body"
    footer-class="metadata-ai-drawer-footer"
    append-to-body
  >
    <template #header="{ titleId, titleClass }">
      <div>
        <div :id="titleId" :class="titleClass">{{ title }}</div>
        <div v-if="datasourceName" class="metadata-ai-subtitle">{{ datasourceName }}</div>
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
      <div v-else-if="task" class="metadata-ai-result">
        <strong>{{
          running ? statusLabel(task.status) : tr('aiLatest') + ' · ' + statusLabel(task.status)
        }}</strong>
        <p v-if="!running">{{ resultMessage(task) }}</p>
        <ul
          v-if="task.metadata && (task.metadata.details.length || task.metadata.unprocessed.length)"
        >
          <li v-for="(line, index) in result.details(task.metadata)" :key="index">{{ line }}</li>
        </ul>
        <template v-if="task.diagnosticId">
          <span>{{ tr('aiDiagnosticExecution') }} {{ task.diagnosticId }}</span>
          <el-button text @click="copyNumber(task.diagnosticId)">{{
            t('ai_conversation.copy_number')
          }}</el-button>
        </template>
      </div>
      <template v-if="loadError">
        <p v-if="submissionError?.reason !== loadError">{{ loadError }}</p>
        <el-button @click="refreshKey++">{{ tr('retry') }}</el-button>
      </template>
      <section v-else-if="!busy && !running" class="metadata-ai-selection">
        <h3 class="metadata-ai-heading">{{ tr('aiSelectTables') }}</h3>
        <div class="metadata-ai-selection-bar">
          <p>
            {{
              tr(kind === 'RELATION' ? 'aiRelationScope' : 'aiSemanticScope', {
                limit: selectionLimit
              })
            }}
          </p>
          <div v-if="options.length" class="metadata-ai-selection-actions">
            <span aria-live="polite">
              {{ tr('aiSelectedCount', { count: selected.length, limit: selectionTarget }) }}
            </span>
            <el-button link type="primary" :disabled="!filteredOptions.length" @click="toggleAll">
              {{
                tr(
                  selectionFull
                    ? 'aiClearSelection'
                    : filteredOptions.length > selectionLimit
                    ? 'aiSelectUpToLimit'
                    : 'aiSelectAll',
                  { limit: selectionLimit }
                )
              }}
            </el-button>
          </div>
        </div>
        <el-input
          v-model="search"
          :placeholder="tr('searchPhysicalTableName')"
          :aria-label="tr('searchPhysicalTableName')"
          clearable
          class="metadata-ai-search"
        />
        <div v-if="filteredOptions.length" class="metadata-ai-table-list">
          <div class="metadata-ai-table-grid">
            <label
              v-for="table in filteredOptions"
              :key="table.tableName"
              class="metadata-ai-table"
            >
              <input
                v-model="selected"
                type="checkbox"
                :value="table.tableName"
                :disabled="selected.length >= selectionLimit && !selected.includes(table.tableName)"
              />
              <span class="metadata-ai-table-copy">
                <span class="metadata-ai-table-name" :title="table.tableName">
                  {{ table.tableName }}
                </span>
                <span class="metadata-ai-table-comment" :title="tableComment(table)">
                  {{ tableComment(table) }}
                </span>
              </span>
            </label>
          </div>
        </div>
        <el-empty
          v-else
          :description="tr(options.length ? 'noMatchingPhysicalTables' : 'aiNoTables')"
        />
      </section>
    </div>
    <template #footer>
      <el-button @click="open = false">{{ tr('aiClose') }}</el-button>
      <el-button
        v-if="!loadError && !running"
        type="primary"
        :loading="busy"
        :disabled="selected.length < min"
        @click="submit"
      >
        {{ tr(kind === 'RELATION' ? 'aiDiscoverRelations' : 'aiStart') }}
      </el-button>
    </template>
  </el-drawer>
</template>

<style scoped>
.metadata-ai-search {
  flex-shrink: 0;
  margin-bottom: 12px;
}

.metadata-ai-result {
  flex-shrink: 0;
  max-height: 40%;
  margin-bottom: 12px;
  overflow-y: auto;
  overflow-wrap: anywhere;

  ul {
    margin: 6px 0;
    padding-inline-start: 20px;
  }

  li {
    margin: 4px 0;
  }

  p {
    margin: 6px 0;
  }
}

.metadata-ai-trigger {
  display: inline-flex;
}

.metadata-ai-content {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.metadata-ai-selection {
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.metadata-ai-heading,
.metadata-ai-selection-bar {
  flex-shrink: 0;
}

.metadata-ai-table-list {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior-y: contain;
}

.metadata-ai-subtitle,
.metadata-ai-table-comment,
.metadata-ai-selection-bar {
  font-size: 12px;
  color: var(--ed-text-color-secondary);
}

.metadata-ai-subtitle {
  margin-top: 8px;
}

.metadata-ai-heading {
  margin: 0 0 8px;
  font-size: 14px;
}

.metadata-ai-selection-bar,
.metadata-ai-selection-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 16px;
}

.metadata-ai-selection-bar {
  justify-content: space-between;
  margin-bottom: 12px;

  p {
    margin: 0;
  }
}

.metadata-ai-table-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 280px), 1fr));
  gap: 8px;
}

.metadata-ai-table {
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 52px;
  padding: 8px 10px;
  cursor: pointer;
  border: 1px solid var(--ed-border-color);
  border-radius: 4px;

  &:has(input:checked) {
    border-color: var(--ed-color-primary);
  }

  &:has(input:disabled) {
    cursor: not-allowed;
  }

  input {
    flex: none;
    margin: 0;
    accent-color: var(--ed-color-primary);
  }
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
  font-family: var(--ed-font-family-monospace, monospace);
  font-size: 13px;
}

:global(.metadata-ai-drawer-header) {
  padding-bottom: 16px;
  margin-bottom: 0;
  border-bottom: 1px solid var(--ed-border-color);
}

:global(.metadata-ai-drawer-body) {
  min-height: 0;
  overflow: hidden;
}

:global(.metadata-ai-drawer-footer) {
  border-top: 1px solid var(--ed-border-color);
}
</style>
