<script setup lang="ts">
import { emptyStateIcons } from '@/utils/emptyStateIcons'
import { computed, onBeforeUnmount, onMounted, ref, shallowRef, useId } from 'vue'
import {
  getAiAuditSummary,
  listAiAuditEntries,
  type AiAuditEntry,
  type AiAuditEntryPage,
  type AiAuditFailureDetails,
  type AiAuditSummary
} from '@/api/aiAudit'
import { useI18n } from '@/hooks/web/useI18n'
import { useAuditLabels } from './auditLabels'
import { useMetadataAiResult } from '@/views/visualized/data/datasource/metadataAiResult'
import AiAuditResource from './AiAuditResource.vue'
import AiAuditStepEvidence from './AiAuditStepEvidence.vue'

const props = defineProps<{ executionId: string }>()
const emit = defineEmits<{ close: [] }>()
const { t } = useI18n()
const tr = (key: string) => t(`ai_records.${key}`)
const {
  formatTime,
  formatDuration,
  formatTokenUsage,
  modelDescription,
  statusLabel,
  statusType,
  stageLabel,
  failureLabel,
  executionReason,
  stepStatus,
  featureLabel
} = useAuditLabels()
const visible = ref(true)
const summary = shallowRef<AiAuditSummary>()
const summaryId = useId()
const evidenceId = useId()
const summaryExpanded = ref(false)
const failed = ref(false)
const reason = computed(() => (summary.value ? executionReason(summary.value) : ''))
const result = useMetadataAiResult()
const metadata = computed(() => summary.value?.taskDiagnostics?.metadata)
const failedItems = computed(() => summary.value?.taskDiagnostics?.failedItems ?? [])
const alertReason = computed(() => {
  const row = summary.value
  if (row?.status !== 'PARTIAL' || !failedItems.value.length) return reason.value
  return row.failureCode
    ? failureLabel(row.feature, row.failureCode, row.taskDiagnostics?.stage)
    : ''
})
const diagnosticFields = (code?: string | null, details?: AiAuditFailureDetails | null) =>
  [
    { key: 'failure_stage', value: stageLabel(details?.stage) },
    { key: 'safe_error', value: code },
    { key: 'http_status', value: details?.httpStatus },
    { key: 'provider_code', value: details?.providerCode },
    { key: 'response_type', value: details?.responseType },
    { key: 'field_path', value: details?.fieldPath },
    { key: 'expected_type', value: details?.expectedType },
    { key: 'actual_type', value: details?.actualType },
    { key: 'diagnostic_reason', value: details?.reason }
  ].filter(field => field.value != null)
const overviewMetrics = computed(() => {
  const row = summary.value
  if (!row) return []
  if (row.status === 'REJECTED') return [{ key: 'status', value: tr('no_execution') }]
  return [
    { key: 'model', value: modelDescription(row) },
    { key: 'duration', value: row.durationMillis != null ? formatDuration(row) : null },
    {
      key: 'tokens',
      value: t('ai_records.list_tokens', { value: formatTokenUsage(row.tokenUsage) })
    }
  ].filter(field => field.value != null)
})
const overviewContext = computed(() => {
  const row = summary.value
  if (!row) return []
  return [
    {
      key: 'actor',
      value: [
        row.actorName ?? row.actorAccount ?? row.actorId,
        row.organizationName ??
          row.organizationId ??
          (row.status === 'REJECTED' ? tr('global_workspace') : '')
      ]
        .filter(Boolean)
        .join(' · ')
    },
    { key: 'called_at', value: row.startedAt != null ? formatTime(row.startedAt) : null },
    {
      key: 'resource',
      value:
        row.dataset || row.datasource
          ? null
          : row.resourceName ?? row.resourceId ?? row.resourceReference
    }
  ].filter(field => field.value)
})
const executionDetails = computed(() => {
  const row = summary.value
  if (!row) return []
  return [
    { key: 'execution_id', value: reason.value ? null : row.executionId, isId: true },
    { key: 'task_id', value: row.taskId, isId: true },
    { key: 'attempt_number', value: row.attemptNumber },
    { key: 'workspace', value: row.organizationName ?? row.organizationId },
    {
      key:
        row.runStartedAt != null ||
        row.status === 'QUEUED' ||
        row.failureCode === 'interactive_queue_timeout'
          ? 'accepted_at'
          : 'started_at',
      value: row.startedAt != null ? formatTime(row.startedAt) : null
    },
    {
      key: 'run_started_at',
      value: row.runStartedAt != null ? formatTime(row.runStartedAt) : null
    },
    {
      key: 'queue_duration',
      value:
        row.runStartedAt != null && row.startedAt != null
          ? formatDuration({ durationMillis: row.runStartedAt - row.startedAt })
          : null
    },
    {
      key: 'run_duration',
      value:
        row.runStartedAt != null && row.finishedAt != null
          ? formatDuration({ durationMillis: row.finishedAt - row.runStartedAt })
          : null
    },
    { key: 'finished_at', value: row.finishedAt != null ? formatTime(row.finishedAt) : null }
  ].filter(field => field.value != null)
})

let request: AbortController | undefined
let stepsRequest: AbortController | undefined
const steps = shallowRef<AiAuditEntryPage>()
const selectedStepId = ref('')
const activeStep = computed(() =>
  steps.value?.items.find(entry => entry.id === selectedStepId.value)
)
const stepModel = computed(() => {
  const step = activeStep.value
  return step && (step.modelName || step.modelIdentifier || step.modelId)
    ? modelDescription(step)
    : ''
})
const stepCounts = computed(() => {
  const requests = summary.value?.tokenUsage?.modelRequests
  const count = t('ai_records.step_count', { value: steps.value?.total ?? 0 })
  return requests == null
    ? count
    : [count, t('ai_records.model_request_count', { value: requests })].join(' · ')
})
const stepsFailed = ref(false)
const page = ref(1)
const stepPageSize = 20

const getStepName = (entry: AiAuditEntry) => {
  const kind = tr(entry.kind === 'TOOL' ? 'step_tool' : 'step_model')
  return entry.toolName ? `${kind} · ${entry.toolName}` : kind
}

const statusColor = (status: string | null) => `var(--ed-color-${statusType(status)})`

const loadSteps = async (next = page.value) => {
  stepsRequest?.abort()
  const current = new AbortController()
  stepsRequest = current
  stepsFailed.value = false
  steps.value = undefined
  page.value = next
  try {
    const result = await listAiAuditEntries(
      props.executionId,
      { page: next, pageSize: stepPageSize },
      current.signal
    )
    if (!current.signal.aborted) {
      selectedStepId.value = result.items[0]?.id ?? ''
      steps.value = result
    }
  } catch {
    if (!current.signal.aborted) stepsFailed.value = true
  }
}

const load = async () => {
  request?.abort()
  const current = new AbortController()
  request = current
  failed.value = false
  try {
    const result = await getAiAuditSummary(props.executionId, current.signal)
    if (!current.signal.aborted) {
      summary.value = result
      if (result.status !== 'REJECTED') void loadSteps()
    }
  } catch {
    if (!current.signal.aborted) failed.value = true
  }
}

onMounted(load)
onBeforeUnmount(() => {
  request?.abort()
  stepsRequest?.abort()
})
</script>

<template>
  <el-drawer
    v-model="visible"
    :title="tr('detail_title')"
    size="min(960px, 100vw)"
    class="ai-audit-drawer"
    @closed="emit('close')"
  >
    <template #header="{ titleId }">
      <h2 :id="titleId" class="ai-audit-title">{{ tr('detail_title') }}</h2>
    </template>
    <div v-if="failed" class="ai-audit-load-state" role="alert">
      <p>{{ tr('summary_failed') }}</p>
      <el-button @click="load">{{ tr('try_again') }}</el-button>
    </div>
    <div v-else-if="!summary" class="ai-audit-load-state" role="status" :aria-label="tr('loading')">
      <el-skeleton :rows="5" animated />
    </div>
    <template v-else>
      <section
        class="ai-audit-overview"
        :class="{ 'ai-audit-metadata': metadata }"
        :aria-label="tr('summary')"
      >
        <div class="ai-audit-overview-facts">
          <div class="ai-audit-overview-row">
            <strong>{{ featureLabel(summary) }}</strong>
            <span
              v-if="summary.status"
              class="ai-audit-state"
              :style="{ color: statusColor(summary.status) }"
              >{{ statusLabel(summary.status) }}</span
            >
            <span v-for="field in overviewMetrics" :key="field.key" :title="tr(field.key)">{{
              field.value
            }}</span>
          </div>
          <div
            v-if="overviewContext.length || summary.dataset || summary.datasource"
            class="ai-audit-overview-row ai-audit-overview-context"
          >
            <span v-for="field in overviewContext" :key="field.key" :title="tr(field.key)">{{
              field.value
            }}</span>
            <AiAuditResource v-if="summary.dataset" type="dataset" :resource="summary.dataset" />
            <AiAuditResource
              v-if="summary.datasource"
              type="datasource"
              :resource="summary.datasource"
            />
          </div>
          <div v-if="summary.status === 'CANCELLED'" class="ai-audit-overview-row">
            <span class="ai-audit-overview-context">{{ tr('cancellation_reason') }}</span>
            <span>{{ reason }}</span>
          </div>
        </div>
        <el-button
          v-if="summary.status !== 'REJECTED'"
          link
          type="primary"
          :aria-controls="summaryId"
          :aria-expanded="summaryExpanded"
          class="ai-audit-overview-toggle"
          @click="summaryExpanded = !summaryExpanded"
        >
          {{ tr('summary') }}
        </el-button>
        <el-alert
          v-if="alertReason && summary.status !== 'CANCELLED'"
          :title="
            summary.status === 'FAILED' ? tr('execution_failed') : statusLabel(summary.status)
          "
          :description="alertReason"
          :type="summary.status === 'FAILED' ? 'error' : 'warning'"
          :closable="false"
          show-icon
          class="ai-audit-execution-failure"
        />
        <dl v-if="reason" class="ai-audit-execution-details">
          <div
            v-for="field in diagnosticFields(summary.failureCode, summary.taskDiagnostics)"
            :key="field.key"
          >
            <dt>{{ tr(field.key) }}</dt>
            <dd>{{ field.value }}</dd>
          </div>
          <div>
            <dt>{{ tr(summary.status === 'REJECTED' ? 'request_id' : 'execution_id') }}</dt>
            <dd>
              <code>{{ summary.executionId }}</code>
            </dd>
          </div>
        </dl>
        <section v-if="metadata" class="ai-audit-failed-tables">
          <h3>{{ result.summary(metadata, summary.status === 'COMPLETED') }}</h3>
          <ul v-if="metadata.details.length || metadata.unprocessed.length">
            <li v-for="(line, index) in result.details(metadata)" :key="index">{{ line }}</li>
          </ul>
        </section>
        <section v-if="reason && failedItems.length" class="ai-audit-failed-tables">
          <h3>
            {{
              metadata
                ? tr('metadata_diagnostics')
                : t('ai_records.failed_table_count', { count: failedItems.length })
            }}
          </h3>
          <ul>
            <li v-for="item in failedItems" :key="item.item">
              <strong>{{ item.item }}</strong> ·
              {{ failureLabel(summary.feature, item.errorCode, item.stage) }}
              <div class="ai-audit-overview-row ai-audit-overview-context">
                <span v-for="field in diagnosticFields(item.errorCode, item)" :key="field.key">
                  {{ tr(field.key) }} {{ field.value }}
                </span>
              </div>
            </li>
          </ul>
        </section>
        <dl v-show="summaryExpanded" :id="summaryId" class="ai-audit-execution-details">
          <div v-for="field in executionDetails" :key="field.key">
            <dt>{{ tr(field.key) }}</dt>
            <dd>
              <code v-if="field.isId">{{ field.value }}</code>
              <template v-else>{{ field.value }}</template>
            </dd>
          </div>
        </dl>
      </section>

      <section
        v-if="summary.status !== 'REJECTED'"
        class="ai-audit-steps"
        :aria-label="tr('steps')"
      >
        <div v-if="summary.gapCount || steps?.missingEntries" class="ai-audit-step-alerts">
          <el-alert
            v-if="summary.gapCount"
            :title="t('ai_records.audit_gaps', { value: summary.gapCount })"
            type="warning"
            :closable="false"
            show-icon
          />
          <el-alert
            v-if="steps?.missingEntries"
            :title="t('ai_records.missing_steps', { value: steps.missingEntries })"
            type="warning"
            :closable="false"
            show-icon
          />
        </div>
        <div v-if="stepsFailed" class="ai-audit-load-state" role="alert">
          <p>{{ tr('steps_failed') }}</p>
          <el-button @click="loadSteps()">{{ tr('try_again') }}</el-button>
        </div>
        <div
          v-else-if="!steps"
          class="ai-audit-load-state"
          role="status"
          :aria-label="tr('loading')"
        >
          <el-skeleton :rows="4" animated />
        </div>
        <div v-else-if="activeStep" class="ai-audit-step-layout">
          <aside class="ai-audit-step-rail">
            <nav class="ai-audit-step-list" :aria-label="tr('steps')">
              <div class="ai-audit-step-head">
                <h3>{{ tr('steps') }}</h3>
              </div>
              <p class="ai-audit-step-count ai-audit-step-secondary">{{ stepCounts }}</p>
              <ol role="list">
                <li v-for="entry in steps.items" :key="entry.id">
                  <button
                    type="button"
                    class="ai-audit-step-button"
                    :aria-pressed="entry.id === selectedStepId"
                    :aria-controls="evidenceId"
                    @click="selectedStepId = entry.id"
                  >
                    <span class="ai-audit-step-row">
                      <span class="ai-audit-step-secondary">{{ entry.sequence }}</span>
                      <span class="ai-audit-step-name">
                        {{ tr(entry.kind === 'TOOL' ? 'step_tool' : 'step_model') }}
                      </span>
                      <span
                        v-if="entry.status"
                        class="ai-audit-state"
                        :style="{ color: statusColor(stepStatus(entry)) }"
                        >{{ statusLabel(stepStatus(entry)) }}</span
                      >
                    </span>
                    <span v-if="entry.toolName" class="ai-audit-step-meta ai-audit-tool-name">
                      {{ entry.toolName }}
                    </span>
                    <span
                      v-if="entry.durationMillis != null || entry.previousEntryId"
                      class="ai-audit-step-meta ai-audit-step-secondary"
                    >
                      <span v-if="entry.durationMillis != null">{{ formatDuration(entry) }}</span>
                      <span v-if="entry.previousEntryId">{{ tr('step_retry') }}</span>
                    </span>
                  </button>
                </li>
              </ol>
              <el-pagination
                v-if="steps.total > stepPageSize"
                small
                :current-page="page"
                :page-size="stepPageSize"
                :total="steps.total"
                :pager-count="5"
                layout="prev, pager, next"
                @current-change="loadSteps"
              />
            </nav>
          </aside>
          <div :id="evidenceId" class="ai-audit-step-evidence">
            <div class="ai-audit-evidence-head">
              <div class="ai-audit-step-head">
                <h3>{{ getStepName(activeStep) }}</h3>
                <span
                  v-if="activeStep.status"
                  class="ai-audit-state"
                  :style="{ color: statusColor(stepStatus(activeStep)) }"
                  >{{ statusLabel(stepStatus(activeStep)) }}</span
                >
              </div>
              <div
                v-if="activeStep.previousEntryId || activeStep.durationMillis != null || stepModel"
                class="ai-audit-evidence-context ai-audit-step-secondary"
              >
                <span v-if="stepModel">{{ stepModel }}</span>
                <span v-if="activeStep.previousEntryId">{{ tr('step_retry') }}</span>
                <span v-if="activeStep.durationMillis != null">{{
                  formatDuration(activeStep)
                }}</span>
              </div>
            </div>
            <AiAuditStepEvidence
              :key="activeStep.id"
              :entry="activeStep"
              :execution-id="executionId"
            />
          </div>
        </div>
        <template v-else>
          <p v-if="summary.tokenUsage?.modelRequests != null" class="ai-audit-step-count">
            {{ t('ai_records.model_request_count', { value: summary.tokenUsage.modelRequests }) }}
          </p>
          <el-empty
            :image="emptyStateIcons['no-data']"
            :image-size="64"
            :description="tr('steps_empty')"
          />
        </template>
      </section>
    </template>
    <template #footer>
      <el-button @click="visible = false">{{ t('commons.close') }}</el-button>
    </template>
  </el-drawer>
</template>

<style scoped lang="less">
.ai-audit-title {
  margin: 0;
  color: var(--ed-text-color-primary);
  font-size: 16px;
  font-weight: 600;
  line-height: 24px;
}

.ai-audit-overview {
  display: flex;
  flex: none;
  flex-wrap: wrap;
  align-items: flex-start;
  gap: 6px 16px;
  padding: 16px 24px;
  border-bottom: 1px solid var(--ed-border-color-lighter);
}

.ai-audit-metadata {
  max-height: 55vh;
  overflow-y: auto;
}

.ai-audit-overview-facts {
  display: grid;
  flex: 1 1 500px;
  gap: 8px;
  min-width: 0;
}

.ai-audit-overview-row {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 4px 16px;
  color: var(--ed-text-color-regular);
  font-size: 13px;
  line-height: 20px;
  overflow-wrap: anywhere;

  strong {
    color: var(--ed-text-color-primary);
    font-size: 16px;
    font-weight: 600;
  }
}

.ai-audit-overview-context {
  color: var(--ed-text-color-secondary);
}

.ai-audit-execution-failure {
  flex: 0 0 100%;
  margin-top: 4px;
}

.ai-audit-failed-tables {
  flex: 0 0 100%;
  min-width: 0;

  h3 {
    margin: 8px 0 4px;
    font-size: 14px;
  }

  ul {
    max-height: min(240px, 30vh);
    margin: 0;
    padding-inline-start: 20px;
    overflow: auto;
  }

  li {
    padding: 4px 0;
    overflow-wrap: anywhere;
  }
}

.ai-audit-execution-details {
  display: flex;
  flex-basis: 100%;
  flex-wrap: wrap;
  gap: 8px 20px;
  min-width: 0;
  padding-top: 12px;
  margin: 4px 0 0;
  border-top: 1px solid var(--ed-border-color-light);

  div {
    min-width: 0;
  }

  dt {
    margin: 0 0 3px;
    color: var(--ed-text-color-secondary);
    font-size: 12px;
    line-height: 16px;
  }

  dd {
    margin: 0;
    color: var(--ed-text-color-primary);
    font-size: 13px;
    line-height: 20px;
    overflow-wrap: anywhere;
  }

  code {
    font-size: 12px;
    user-select: all;
  }
}

.ai-audit-overview-toggle {
  min-height: 32px;
  margin-left: auto;
  white-space: nowrap;

  &::after {
    width: 6px;
    height: 6px;
    margin: -3px 2px 0 7px;
    border-right: 1px solid currentcolor;
    border-bottom: 1px solid currentcolor;
    content: '';
    transform: rotate(45deg);
  }

  &[aria-expanded='true']::after {
    margin-top: 3px;
    transform: rotate(225deg);
  }
}

.ai-audit-steps {
  display: flex;
  flex: 1 0 min(360px, 55vh);
  flex-direction: column;
  min-height: 0;
  container-type: inline-size;
}

.ai-audit-step-layout {
  display: grid;
  flex: 1;
  min-height: 0;
  grid-template-columns: minmax(184px, 24%) minmax(0, 1fr);
  grid-template-rows: minmax(0, 1fr);
}

.ai-audit-step-rail {
  min-width: 0;
  padding: 18px 12px;
  overflow-y: auto;
  border-inline-end: 1px solid var(--ed-border-color-lighter);
}

.ai-audit-step-list {
  min-width: 0;

  .ai-audit-step-head {
    margin: 0 8px;

    h3 {
      font-size: 13px;
    }
  }

  ol {
    display: grid;
    gap: 4px;
    grid-template-columns: minmax(0, 1fr);
    margin: 0;
    padding: 0;
    list-style: none;
  }

  :deep(.ed-pagination) {
    flex-wrap: wrap;
    justify-content: center;
    margin-top: 8px;
  }
}

.ai-audit-step-button {
  display: grid;
  gap: 4px;
  width: 100%;
  min-width: 0;
  padding: 9px 8px;
  border: 0;
  border-radius: 4px;
  background: transparent;
  color: var(--ed-text-color-primary);
  font: inherit;
  overflow-wrap: anywhere;
  text-align: start;
  cursor: pointer;

  &:hover {
    background: var(--ed-fill-color-light);
  }

  &[aria-pressed='true'] {
    background: var(--ed-color-primary-light-9);
  }

  &:focus-visible {
    outline: 2px solid var(--ed-color-primary);
    outline-offset: -2px;
  }
}

.ai-audit-step-row {
  display: grid;
  grid-template-columns: 16px minmax(0, 1fr) auto;
  align-items: baseline;
  line-height: 20px;
}

.ai-audit-step-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 8px;
  padding-inline-start: 16px;
  line-height: 18px;
}

.ai-audit-step-name {
  font-size: 13px;
  font-weight: 500;
}

.ai-audit-tool-name {
  color: var(--ed-text-color-regular);
  font-size: 12px;
}

.ai-audit-step-evidence {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  --audit-inset: 24px;
  overflow-y: auto;
}

.ai-audit-step-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 6px 12px;
  margin-bottom: 8px;

  h3 {
    display: flex;
    align-items: center;
    gap: 7px;
    margin: 0 4px 0 0;
    color: var(--ed-text-color-primary);
    font-size: 14px;
    font-weight: 600;
    line-height: 20px;
    overflow-wrap: anywhere;
  }
}

.ai-audit-state {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  white-space: nowrap;

  &::before {
    width: 6px;
    height: 6px;
    border-radius: 50%;
    background: currentcolor;
    content: '';
  }
}

.ai-audit-step-count {
  margin: 6px 8px 12px;
  line-height: 18px;
}

.ai-audit-step-secondary {
  color: var(--ed-text-color-secondary);
  font-size: 12px;
}

.ai-audit-evidence-head {
  padding: 18px var(--audit-inset) 12px;
}

.ai-audit-evidence-context {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  line-height: 18px;
  overflow-wrap: anywhere;
}

.ai-audit-step-alerts {
  display: grid;
  gap: 8px;
  padding: 12px 24px 0;
}

.ai-audit-load-state {
  padding: 16px 24px;
}

@container (max-width: 650px) {
  .ai-audit-step-layout {
    grid-template-columns: minmax(0, 1fr);
    grid-template-rows: auto auto;
    align-content: start;
  }

  .ai-audit-step-rail {
    border-inline-end: 0;
    border-bottom: 1px solid var(--ed-border-color-lighter);
  }

  .ai-audit-step-list ol {
    max-height: min(26vh, 200px);
    overflow: auto;
  }

  .ai-audit-step-evidence {
    --audit-inset: 16px;
    overflow: visible;
  }
}

@media (max-width: 600px) {
  .ai-audit-overview,
  .ai-audit-step-alerts,
  .ai-audit-load-state {
    padding-right: 16px;
    padding-left: 16px;
  }

  .ai-audit-overview-toggle {
    margin-top: 4px;
  }
}
</style>

<style lang="less">
.ai-audit-drawer {
  .ed-drawer__header {
    padding: 14px 24px;
    margin-bottom: 0;
    border-bottom: 1px solid var(--ed-border-color-lighter);
  }

  .ed-drawer__body {
    display: flex;
    flex-direction: column;
    padding: 0;
    background: var(--ContentBG, #fff);
  }

  .ed-drawer__footer {
    position: static;
    flex: none;
    height: auto;
    padding: 16px 24px;
    border-top: 1px solid var(--ed-border-color-lighter);
  }
}

@media (max-width: 600px) {
  .ai-audit-drawer {
    .ed-drawer__header,
    .ed-drawer__footer {
      padding-right: 16px;
      padding-left: 16px;
    }
  }
}
</style>
