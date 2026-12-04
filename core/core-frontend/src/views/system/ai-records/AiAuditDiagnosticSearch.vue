<script setup lang="ts">
import { onBeforeUnmount, ref, shallowRef, watch } from 'vue'
import { lookupAiAudit, type AiAuditSummary } from '@/api/aiAudit'
import { useI18n } from '@/hooks/web/useI18n'
import { useAuditLabels } from './auditLabels'

const emit = defineEmits<{ open: [executionId: string] }>()
const { t } = useI18n()
const { formatTime, statusLabel } = useAuditLabels()
const tr = (key: string) => t(`ai_audit_diagnostic.${key}`)

const number = ref('')
const results = shallowRef<AiAuditSummary[]>()
const failed = ref(false)
const loading = ref(false)
let request: AbortController | undefined

watch(number, () => {
  request?.abort()
  loading.value = false
  failed.value = false
  results.value = undefined
})

const search = async () => {
  const submitted = number.value.trim()
  if (!submitted) return
  request?.abort()
  const current = new AbortController()
  request = current
  results.value = undefined
  failed.value = false
  loading.value = true
  try {
    const found = await lookupAiAudit(submitted, current.signal)
    if (current.signal.aborted) return
    results.value = found
    if (found.length === 1) emit('open', found[0].executionId)
  } catch {
    if (!current.signal.aborted) failed.value = true
  } finally {
    if (!current.signal.aborted) loading.value = false
  }
}

onBeforeUnmount(() => request?.abort())
</script>

<template>
  <form class="ai-audit-diagnostic" :aria-busy="loading" @submit.prevent="search">
    <label for="ai-audit-diagnostic-number">{{ tr('number') }}</label>
    <el-input
      id="ai-audit-diagnostic-number"
      v-model="number"
      maxlength="100"
      clearable
      :placeholder="tr('placeholder')"
    />
    <el-button native-type="submit" :loading="loading" :disabled="!number.trim()">
      {{ tr('lookup') }}
    </el-button>
    <p v-if="failed" role="alert">{{ tr('failed') }}</p>
    <p v-else-if="results?.length === 0" role="status">{{ tr('unavailable') }}</p>
    <ul v-else-if="results && results.length > 1">
      <li v-for="row in results" :key="row.executionId">
        <el-button link type="primary" @click="emit('open', row.executionId)">
          <template v-if="row.attemptNumber != null">
            {{ t('ai_audit_diagnostic.attempt', { value: row.attemptNumber }) }} ·
          </template>
          {{ statusLabel(row.status) }} · {{ formatTime(row.startedAt ?? row.finishedAt) }} ·
          {{ row.executionId }}
        </el-button>
      </li>
    </ul>
  </form>
</template>

<style lang="less" scoped>
.ai-audit-diagnostic {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-size: 14px;

  :deep(.ed-input) {
    width: 288px;
    max-width: 100%;
  }

  > p,
  > ul {
    flex-basis: 100%;
    margin: 0;
    color: var(--ed-text-color-secondary);
  }

  > ul {
    padding-left: 20px;
  }
}
</style>
