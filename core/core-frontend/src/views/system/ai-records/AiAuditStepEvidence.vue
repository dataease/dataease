<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import {
  getAiAuditEntryEvidence,
  type AiAuditEntry,
  type AiAuditEntryEvidence
} from '@/api/aiAudit'
import { useI18n } from '@/hooks/web/useI18n'
import { useAuditLabels } from './auditLabels'

const props = defineProps<{ executionId: string; entry: AiAuditEntry }>()
const { t } = useI18n()
const tr = (key: string) => t(`ai_records.${key}`)
const { formatTime, formatDuration, formatTokenUsage, missing } = useAuditLabels()

const fields = computed(() => {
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
    { key: 'model', value: step.kind === 'MODEL' ? step.modelIdentifier ?? step.modelId : null },
    { key: 'tokens', value: step.kind === 'MODEL' ? formatTokenUsage(step.tokenUsage) : null }
  ].filter(field => field.value != null)
})

const evidence = shallowRef<AiAuditEntryEvidence>()
const failed = ref(false)
const activeTab = ref<'request' | 'response' | 'technical'>('request')
const view = ref<'readable' | 'raw'>('readable')
let request: AbortController | undefined

const technicalFields = computed(() => [
  { key: 'entry_id', value: props.entry.id },
  { key: 'model_revision', value: props.entry.modelRevision },
  { key: 'credential_revision', value: props.entry.credentialRevision },
  { key: 'setting_revision', value: props.entry.settingRevision }
])

const prettyJson = (raw: string) =>
  JSON.stringify(
    JSON.parse(raw, (_, value) => {
      if (typeof value === 'number' && Number.isInteger(value) && !Number.isSafeInteger(value)) {
        throw new RangeError()
      }
      return value
    }),
    null,
    2
  )

const readableBody = (raw: string) => {
  try {
    if (!/^data:/m.test(raw)) return prettyJson(raw)
    const frames = raw.replace(/\r\n?/g, '\n').split(/\n\n+/)
    return frames
      .map(frame => {
        const data = frame
          .split('\n')
          .filter(line => line.startsWith('data:'))
          .map(line => line.slice(5).trimStart())
          .join('\n')
        return data && data !== '[DONE]' ? prettyJson(data) : data
      })
      .filter(Boolean)
      .join('\n\n')
  } catch {
    return raw
  }
}

const body = computed(() => {
  const stored = evidence.value
  if (!stored) return ''
  const raw = {
    request: stored.requestBody,
    response: stored.responseBody,
    technical: stored.usageJson
  }[activeTab.value]
  return raw && view.value === 'readable' ? readableBody(raw) : raw
})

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
  <div class="ai-audit-step-evidence">
    <h3>{{ t('ai_records.step_number', { value: entry.sequence }) }}</h3>
    <dl class="ai-audit-step-fields">
      <div v-for="field in fields" :key="field.key">
        <dt>{{ tr(field.key) }}</dt>
        <dd>{{ field.value }}</dd>
      </div>
    </dl>
    <p v-if="entry.validationFailed" class="ai-audit-warning">{{ tr('validation_failed') }}</p>
    <p v-if="entry.captureTruncated" class="ai-audit-warning">{{ tr('capture_truncated') }}</p>
    <p v-if="entry.errorCode === 'response_truncated'" class="ai-audit-warning">
      {{ tr('provider_truncated') }}
    </p>
    <p v-if="entry.incomplete && !entry.captureTruncated">{{ tr('entry_incomplete') }}</p>

    <div v-if="failed" role="alert">
      <p>{{ tr('evidence_failed') }}</p>
      <el-button @click="load">{{ tr('try_again') }}</el-button>
    </div>
    <div v-else-if="!evidence" role="status" :aria-label="tr('loading')">
      <el-skeleton :rows="4" animated />
    </div>
    <template v-else>
      <el-tabs v-model="activeTab">
        <el-tab-pane :label="tr('step_request')" name="request" />
        <el-tab-pane :label="tr('step_response')" name="response" />
        <el-tab-pane :label="tr('step_technical')" name="technical" />
      </el-tabs>
      <dl v-if="activeTab === 'technical'" class="ai-audit-step-fields">
        <div v-for="field in technicalFields" :key="field.key">
          <dt>{{ tr(field.key) }}</dt>
          <dd>{{ field.value ?? missing }}</dd>
        </div>
      </dl>
      <template v-if="body">
        <el-radio-group v-model="view" size="small" :aria-label="tr('evidence_view')">
          <el-radio-button label="readable">{{ tr('evidence_readable') }}</el-radio-button>
          <el-radio-button label="raw">{{ tr('evidence_raw') }}</el-radio-button>
        </el-radio-group>
        <pre class="ai-audit-body" tabindex="0">{{ body }}</pre>
      </template>
      <p v-else>{{ tr(activeTab === 'technical' ? 'usage_unknown' : 'evidence_empty') }}</p>
    </template>
  </div>
</template>

<style scoped lang="less">
.ai-audit-step-evidence {
  min-width: 0;
  padding: 16px;
  border: 1px solid var(--ed-border-color-light);
  border-radius: 8px;

  h3 {
    margin: 0 0 12px;
  }
}

.ai-audit-step-fields {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 160px), 1fr));
  gap: 12px 16px;
  margin: 0 0 12px;

  dt {
    color: var(--ed-text-color-secondary);
    margin-bottom: 4px;
  }

  dd {
    color: var(--ed-text-color-primary);
    margin: 0;
    overflow-wrap: anywhere;
  }
}

.ai-audit-warning {
  color: var(--ed-color-warning);
}

.ai-audit-body {
  max-height: 380px;
  margin: 12px 0 0;
  padding: 12px;
  overflow: auto;
  overflow-wrap: anywhere;
  border-radius: 6px;
  background: var(--ed-fill-color-light);
  color: var(--ed-text-color-primary);
  white-space: pre-wrap;
  font-family: monospace;
}
</style>
