<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import {
  getAiAuditSummary,
  listAiAuditEntries,
  type AiAuditEntry,
  type AiAuditEntryPage,
  type AiAuditSummary
} from '@/api/aiAudit'
import { useI18n } from '@/hooks/web/useI18n'
import { useAuditLabels } from './auditLabels'
import AiAuditStepEvidence from './AiAuditStepEvidence.vue'

const props = defineProps<{ executionId: string }>()
const emit = defineEmits<{ close: [] }>()
const { t } = useI18n()
const tr = (key: string) => t(`ai_records.${key}`)
const {
  formatTime,
  formatDuration,
  formatTokenUsage,
  statusLabel,
  statusType,
  featureLabel,
  missing
} = useAuditLabels()
const visible = ref(true)
const summary = shallowRef<AiAuditSummary>()
const failed = ref(false)
const fields = computed(() => {
  const row = summary.value
  if (!row) return []
  return [
    { key: 'execution_id', value: row.executionId },
    { key: 'started_at', value: formatTime(row.startedAt) },
    { key: 'finished_at', value: formatTime(row.finishedAt) },
    { key: 'duration', value: formatDuration(row) },
    { key: 'tokens', value: formatTokenUsage(row.tokenUsage) },
    { key: 'actor', value: row.actorName ?? row.actorAccount ?? row.actorId },
    { key: 'workspace', value: row.organizationName ?? row.organizationId },
    { key: 'feature', value: featureLabel(row) },
    { key: 'resource', value: row.resourceName ?? row.resourceId ?? row.resourceReference },
    { key: 'model', value: row.modelIdentifier ?? row.modelId },
    { key: 'task_id', value: row.taskId },
    { key: 'attempt_number', value: row.attemptNumber }
  ]
})
let request: AbortController | undefined
let stepsRequest: AbortController | undefined
const steps = shallowRef<AiAuditEntryPage>()
const activeStep = shallowRef<AiAuditEntry>()
const stepsFailed = ref(false)
const page = ref(1)
const stepPageSize = 20

const loadSteps = async (next = page.value) => {
  stepsRequest?.abort()
  const current = new AbortController()
  stepsRequest = current
  stepsFailed.value = false
  activeStep.value = undefined
  steps.value = undefined
  page.value = next
  try {
    const result = await listAiAuditEntries(
      props.executionId,
      { page: next, pageSize: stepPageSize },
      current.signal
    )
    if (!current.signal.aborted) steps.value = result
  } catch {
    if (!current.signal.aborted) stepsFailed.value = true
  }
}

const toggleStep = (entry: AiAuditEntry) => {
  activeStep.value = activeStep.value?.id === entry.id ? undefined : entry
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
      void loadSteps()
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
    :title="tr('detail')"
    size="min(1100px, 100vw)"
    @closed="emit('close')"
  >
    <div v-if="failed" role="alert">
      <p>{{ tr('summary_failed') }}</p>
      <el-button @click="load">{{ tr('try_again') }}</el-button>
    </div>
    <div v-else-if="!summary" role="status" :aria-label="tr('loading')">
      <el-skeleton :rows="7" animated />
    </div>
    <template v-else>
      <h2 class="ai-audit-heading">{{ tr('summary') }}</h2>
      <dl class="ai-audit-summary">
        <div>
          <dt>{{ tr('status') }}</dt>
          <dd>
            <el-tag :type="statusType(summary.status)" effect="light">{{
              statusLabel(summary.status)
            }}</el-tag>
          </dd>
        </div>
        <div v-for="field in fields" :key="field.key">
          <dt>{{ tr(field.key) }}</dt>
          <dd>{{ field.value ?? missing }}</dd>
        </div>
      </dl>
      <section class="ai-audit-steps">
        <h2 class="ai-audit-heading">{{ tr('steps') }}</h2>
        <p v-if="summary.gapCount">{{ t('ai_records.audit_gaps', { value: summary.gapCount }) }}</p>
        <p v-if="steps?.missingEntries">
          {{ t('ai_records.missing_steps', { value: steps.missingEntries }) }}
        </p>
        <div v-if="stepsFailed" role="alert">
          <p>{{ tr('steps_failed') }}</p>
          <el-button @click="loadSteps()">{{ tr('try_again') }}</el-button>
        </div>
        <div v-else-if="!steps" role="status" :aria-label="tr('loading')">
          <el-skeleton :rows="5" animated />
        </div>
        <el-empty v-else-if="!steps.items.length" :description="tr('steps_empty')" />
        <div v-else class="ai-audit-step-layout">
          <div class="ai-audit-step-list">
            <ol>
              <li v-for="entry in steps.items" :key="entry.id">
                <button
                  type="button"
                  class="ai-audit-step-button"
                  :aria-expanded="activeStep?.id === entry.id"
                  @click="toggleStep(entry)"
                >
                  <span>
                    <strong>{{ t('ai_records.step_number', { value: entry.sequence }) }}</strong>
                    {{ entry.kind === 'TOOL' ? tr('step_tool') : tr('step_model') }}
                    <span v-if="entry.toolName"> · {{ entry.toolName }}</span>
                  </span>
                  <el-tag :type="statusType(entry.status)" effect="light" size="small">
                    {{ statusLabel(entry.status) }}
                  </el-tag>
                  <span v-if="entry.previousEntryId" class="ai-audit-step-retry">
                    {{ tr('step_retry') }}
                  </span>
                </button>
              </li>
            </ol>
            <el-pagination
              v-if="steps.total > stepPageSize"
              :current-page="page"
              :page-size="stepPageSize"
              :total="steps.total"
              :pager-count="5"
              layout="prev, pager, next"
              @current-change="loadSteps"
            />
          </div>
          <AiAuditStepEvidence
            v-if="activeStep"
            :key="activeStep.id"
            :entry="activeStep"
            :execution-id="executionId"
          />
          <div v-else class="ai-audit-step-placeholder">{{ tr('select_step') }}</div>
        </div>
      </section>
    </template>
  </el-drawer>
</template>

<style scoped lang="less">
.ai-audit-heading {
  margin: 0 0 12px;
  font-size: 16px;
}

.ai-audit-steps {
  margin-top: 24px;
}

.ai-audit-step-layout {
  display: grid;
  grid-template-columns: minmax(250px, 1fr) minmax(0, 2fr);
  align-items: start;
  gap: 16px;
}

.ai-audit-step-list {
  min-width: 0;

  ol {
    display: grid;
    gap: 6px;
    max-height: 480px;
    overflow: auto;
    margin: 0 0 12px;
    padding: 0;
    list-style: none;
  }
}

.ai-audit-step-button {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 6px;
  width: 100%;
  min-height: 40px;
  padding: 8px;
  border: 1px solid var(--ed-border-color-light);
  border-radius: 6px;
  background: var(--ed-bg-color);
  color: var(--ed-text-color-primary);
  overflow-wrap: anywhere;
  text-align: start;
  cursor: pointer;

  &:hover,
  &[aria-expanded='true'] {
    border-color: var(--ed-color-primary);
    background: var(--ed-color-primary-light-9);
  }
}

.ai-audit-step-retry {
  width: 100%;
  color: var(--ed-text-color-secondary);
  font-size: 12px;
}

.ai-audit-step-placeholder {
  display: grid;
  place-items: center;
  min-height: 160px;
  padding: 16px;
  border: 1px solid var(--ed-border-color-light);
  border-radius: 8px;
  color: var(--ed-text-color-secondary);
}

@media (max-width: 760px) {
  .ai-audit-step-layout {
    grid-template-columns: minmax(0, 1fr);
  }

  .ai-audit-step-list ol {
    max-height: 260px;
  }
}

.ai-audit-summary {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 225px), 1fr));
  gap: 16px 20px;
  margin: 0;
  padding: 16px;
  border-radius: 8px;
  background: var(--ed-fill-color-light);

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
</style>
