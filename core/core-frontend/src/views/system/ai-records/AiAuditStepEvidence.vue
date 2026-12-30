<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import {
  getAiAuditEntryEvidence,
  type AiAuditEntry,
  type AiAuditEntryEvidence
} from '@/api/aiAudit'
import { useI18n } from '@/hooks/web/useI18n'
import AiAuditReadableBody from './AiAuditReadableBody.vue'
import { formatAuditJson, parseAuditBody, readAuditBody } from './auditBody'
import { useAuditLabels } from './auditLabels'

const props = defineProps<{ executionId: string; entry: AiAuditEntry }>()
const { t } = useI18n()
const tr = (key: string) => t(`ai_records.${key}`)
const { formatTime, formatDuration, formatTokenUsage, stepStatus } = useAuditLabels()
const rejectedToolResult = computed(() => stepStatus(props.entry) === 'VALIDATION_FAILED')
const showValidationWarning = computed(
  () => props.entry.validationFailed && !rejectedToolResult.value
)

const technicalFields = computed(() => {
  const step = props.entry
  return [
    { key: 'started_at', value: formatTime(step.startedAt) },
    { key: 'finished_at', value: formatTime(step.finishedAt) },
    { key: 'duration', value: formatDuration(step) },
    {
      key: 'previous_step',
      value:
        step.previousSequence != null
          ? t('ai_records.step_number', { value: step.previousSequence })
          : step.previousEntryId
    },
    { key: 'recovery_reason', value: step.recoveryReason },
    { key: 'technical_retries', value: step.technicalRetries },
    { key: 'corrections', value: step.corrections },
    { key: 'safe_error', value: step.errorCode },
    { key: 'step_id', value: step.stepId },
    {
      key: 'model_name',
      label: t('ai_service.model_name'),
      value: step.kind === 'MODEL' ? step.modelName : null
    },
    {
      key: 'identifier',
      label: t('ai_service.identifier'),
      value: step.kind === 'MODEL' ? step.modelIdentifier : null
    },
    {
      key: 'model',
      value: step.kind === 'MODEL' && !step.modelName && !step.modelIdentifier ? step.modelId : null
    },
    { key: 'tokens', value: step.kind === 'MODEL' ? formatTokenUsage(step.tokenUsage) : null },
    { key: 'entry_id', value: step.id },
    { key: 'model_revision', value: step.modelRevision },
    { key: 'credential_revision', value: step.credentialRevision },
    { key: 'setting_revision', value: step.settingRevision }
  ].filter(field => field.value != null)
})

const evidence = shallowRef<AiAuditEntryEvidence>()
const failed = ref(false)
const activeTab = ref<'request' | 'response' | 'technical'>(
  rejectedToolResult.value ? 'response' : 'request'
)
const view = ref<'readable' | 'json'>('readable')
let request: AbortController | undefined

const rawBody = computed(() => {
  const stored = evidence.value
  if (!stored) return ''
  return {
    request: stored.requestBody,
    response: stored.responseBody,
    technical: stored.usageJson
  }[activeTab.value]
})
const parsedBody = computed(() => parseAuditBody(rawBody.value ?? ''))
const readableBody = computed(() => readAuditBody(parsedBody.value, activeTab.value))
const jsonBody = computed(() => formatAuditJson(parsedBody.value))
const load = async () => {
  request?.abort()
  const current = new AbortController()
  request = current
  failed.value = false
  evidence.value = undefined
  try {
    const result = await getAiAuditEntryEvidence(props.executionId, props.entry.id, current.signal)
    if (!current.signal.aborted) evidence.value = result
  } catch {
    if (!current.signal.aborted) failed.value = true
  }
}

onMounted(load)
onBeforeUnmount(() => request?.abort())
</script>

<template>
  <div class="ai-audit-evidence-panel">
    <div
      v-if="
        showValidationWarning ||
        entry.captureTruncated ||
        entry.errorCode === 'response_truncated' ||
        entry.incomplete
      "
      class="ai-audit-step-warnings"
    >
      <p v-if="showValidationWarning">{{ tr('validation_failed') }}</p>
      <p v-if="entry.captureTruncated">{{ tr('capture_truncated') }}</p>
      <p v-if="entry.errorCode === 'response_truncated'">{{ tr('provider_truncated') }}</p>
      <p v-if="entry.incomplete && !entry.captureTruncated">{{ tr('entry_incomplete') }}</p>
    </div>

    <div class="ai-audit-step-toolbar">
      <el-tabs v-model="activeTab">
        <el-tab-pane :label="tr('step_request')" name="request" />
        <el-tab-pane :label="tr('step_response')" name="response" />
        <el-tab-pane :label="tr('step_technical')" name="technical" />
      </el-tabs>
      <el-radio-group v-if="rawBody" v-model="view" size="small" :aria-label="tr('evidence_view')">
        <el-radio-button label="readable">{{ tr('evidence_readable') }}</el-radio-button>
        <el-radio-button label="json">JSON</el-radio-button>
      </el-radio-group>
    </div>
    <div :key="activeTab + view" class="ai-audit-evidence-content">
      <dl v-if="activeTab === 'technical'" class="ai-audit-step-fields">
        <div v-for="field in technicalFields" :key="field.key">
          <dt>{{ field.label ?? tr(field.key) }}</dt>
          <dd>{{ field.value }}</dd>
        </div>
      </dl>
      <div v-if="failed" role="alert" class="ai-audit-body-feedback">
        <p>{{ tr('evidence_failed') }}</p>
        <el-button @click="load">{{ tr('try_again') }}</el-button>
      </div>
      <div v-else-if="!evidence" role="status" :aria-label="tr('loading')">
        <el-skeleton :rows="4" animated />
      </div>
      <div v-else-if="rawBody && view === 'readable'" class="ai-audit-reading-area">
        <p v-if="activeTab !== 'technical'" class="ai-audit-body-caption">
          {{ tr(activeTab === 'request' ? 'request_body' : 'response_body') }}
        </p>
        <AiAuditReadableBody
          v-if="readableBody.conversation.length"
          :sections="readableBody.conversation"
          conversation
        />
        <AiAuditReadableBody
          v-if="readableBody.sections.length"
          :sections="readableBody.sections"
        />
      </div>
      <pre v-else-if="rawBody" class="ai-audit-body" tabindex="0">{{ jsonBody }}</pre>
      <p v-else-if="activeTab !== 'technical'" class="ai-audit-empty-body">
        {{ tr('evidence_empty') }}
      </p>
    </div>
  </div>
</template>

<style scoped lang="less">
.ai-audit-evidence-panel {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 160px;
  min-width: 0;
}

.ai-audit-evidence-content {
  flex: 1;
  min-height: 100px;
  padding: 16px var(--audit-inset) 24px;
  overflow: auto;
}

.ai-audit-body-caption {
  margin: 0;
  color: var(--ed-text-color-regular);
  font-size: 12px;
  line-height: 18px;
}

.ai-audit-reading-area {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 16px;
}

.ai-audit-step-fields {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 144px), 1fr));
  gap: 12px 16px;
  margin: 0 0 16px;
  padding: 12px;
  border: 1px solid var(--ed-border-color-lighter);
  border-radius: 6px;
  font-size: 13px;

  dt {
    margin-bottom: 4px;
    color: var(--ed-text-color-secondary);
    font-size: 12px;
  }

  dd {
    color: var(--ed-text-color-primary);
    margin: 0;
    overflow-wrap: anywhere;
  }
}

.ai-audit-step-warnings {
  display: grid;
  gap: 4px;
  margin: 0 var(--audit-inset) 12px;
  padding: 8px 12px;
  border-radius: 6px;
  background: var(--ed-color-warning-light-9);
  color: var(--ed-color-warning);

  p {
    margin: 0;
  }
}

.ai-audit-step-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  column-gap: 16px;
  row-gap: 8px;
  padding: 0 var(--audit-inset);
  border-bottom: 1px solid var(--ed-border-color-light);

  :deep(.ed-tabs) {
    flex: 1 1 240px;
    min-width: 0;
  }

  :deep(.ed-tabs__header) {
    margin: 0;
  }

  :deep(.ed-tabs__nav-wrap::after) {
    height: 0;
  }

  :deep(.ed-tabs__item) {
    padding-inline: 12px;
    font-size: 13px;
  }

  :deep(.ed-tabs__active-bar + .ed-tabs__item) {
    padding-left: 0;
  }

  :deep(.ed-radio-group) {
    padding: 4px 0;
  }

  :deep(.ed-radio-button) {
    --ed-radio-button-checked-bg-color: var(--ed-color-primary-light-9);
    --ed-radio-button-checked-text-color: var(--ed-color-primary);
    --ed-radio-button-checked-border-color: var(--ed-border-color);
  }
}

@container (max-width: 650px) {
  .ai-audit-evidence-panel,
  .ai-audit-evidence-content {
    flex: none;
    overflow: visible;
  }
}

.ai-audit-empty-body {
  margin: 0;
  padding: 20px 12px;
  color: var(--ed-text-color-secondary);
  text-align: center;
}

.ai-audit-body-feedback {
  padding: 12px;
  border: 1px solid var(--ed-border-color-lighter);
  border-radius: 6px;

  p {
    margin: 0 0 8px;
    color: var(--ed-text-color-secondary);
  }
}

.ai-audit-body {
  margin: 0;
  padding: 12px;
  overflow: auto;
  overflow-wrap: anywhere;
  border-radius: 6px;
  background: var(--ed-fill-color-light);
  color: var(--ed-text-color-primary);
  white-space: pre-wrap;
  font-family: monospace;
  font-size: 13px;
  line-height: 1.6;
}
</style>
