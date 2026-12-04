<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import { getAiAuditSummary, type AiAuditSummary } from '@/api/aiAudit'
import { useI18n } from '@/hooks/web/useI18n'
import { useAuditLabels } from './auditLabels'

const props = defineProps<{ executionId: string }>()
const emit = defineEmits<{ close: [] }>()
const { t } = useI18n()
const tr = (key: string) => t(`ai_records.${key}`)
const { formatTime, formatDuration, statusLabel, statusType, featureLabel, missing } =
  useAuditLabels()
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
    { key: 'actor', value: row.actorId },
    { key: 'workspace', value: row.organizationId },
    { key: 'feature', value: featureLabel(row) },
    { key: 'resource', value: row.resourceReference },
    { key: 'model', value: row.modelIdentifier ?? row.modelId },
    { key: 'task_id', value: row.taskId },
    { key: 'attempt_number', value: row.attemptNumber }
  ]
})
let request: AbortController | undefined

const load = async () => {
  request?.abort()
  const current = new AbortController()
  request = current
  failed.value = false
  try {
    const result = await getAiAuditSummary(props.executionId, current.signal)
    if (!current.signal.aborted) summary.value = result
  } catch {
    if (!current.signal.aborted) failed.value = true
  }
}

onMounted(load)
onBeforeUnmount(() => request?.abort())
</script>

<template>
  <el-drawer
    v-model="visible"
    :title="tr('summary')"
    size="min(640px, 100vw)"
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
    </template>
  </el-drawer>
</template>

<style scoped lang="less">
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
