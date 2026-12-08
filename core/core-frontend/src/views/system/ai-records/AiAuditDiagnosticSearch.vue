<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import { lookupAiAudit, type AiAuditSummary } from '@/api/aiAudit'
import { useI18n } from '@/hooks/web/useI18n'
import { useAuditLabels } from './auditLabels'

const emit = defineEmits<{ open: [executionId: string] }>()
const { t } = useI18n()
const { formatTime, statusLabel } = useAuditLabels()
const tr = (key: string) => t(`ai_audit_diagnostic.${key}`)

const number = ref('')
const input = ref<{ focus: () => void }>()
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

onMounted(() => input.value?.focus())
onBeforeUnmount(() => request?.abort())
</script>

<template>
  <form class="ai-audit-diagnostic" :aria-busy="loading" @submit.stop.prevent="search">
    <label for="ai-audit-diagnostic-number">{{ tr('number') }}</label>
    <div class="ai-audit-diagnostic-field">
      <el-input
        id="ai-audit-diagnostic-number"
        ref="input"
        v-model="number"
        maxlength="100"
        clearable
        :placeholder="tr('placeholder')"
      />
      <el-button type="primary" native-type="submit" :loading="loading" :disabled="!number.trim()">
        {{ tr('submit') }}
      </el-button>
    </div>
    <p class="ai-audit-diagnostic-hint">{{ tr('scope_hint') }}</p>
    <p v-if="failed" role="alert">{{ tr('failed') }}</p>
    <p v-else-if="results?.length === 0" role="status">
      {{ tr('unavailable') }}<br />{{ tr('unavailable_hint') }}
    </p>
    <ul v-else-if="results && results.length > 1">
      <li v-for="row in results" :key="row.executionId">
        <button
          type="button"
          class="ai-audit-diagnostic-result"
          @click="emit('open', row.executionId)"
        >
          <span>
            <template v-if="row.attemptNumber != null">
              {{ t('ai_audit_diagnostic.attempt', { value: row.attemptNumber }) }} ·
            </template>
            {{ statusLabel(row.status) }} · {{ formatTime(row.startedAt ?? row.finishedAt) }}
          </span>
          <code>{{ row.executionId }}</code>
        </button>
      </li>
    </ul>
  </form>
</template>

<style lang="less" scoped>
.ai-audit-diagnostic {
  display: grid;
  gap: 8px;
  color: var(--ed-text-color-primary);
  font-size: 13px;

  label {
    font-size: 14px;
    font-weight: 500;
  }

  .ai-audit-diagnostic-hint {
    font-size: 12px;
    line-height: 18px;
  }

  > p,
  > ul {
    margin: 0;
    color: var(--ed-text-color-secondary);
  }

  > ul {
    max-height: 36vh;
    padding: 0;
    overflow: auto;
    list-style: none;
  }
}

.ai-audit-diagnostic-field {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 8px;
}

.ai-audit-diagnostic-result {
  display: grid;
  width: 100%;
  gap: 4px;
  padding: 8px;
  border: 0;
  border-bottom: 1px solid var(--ed-border-color-lighter);
  background: transparent;
  color: var(--ed-text-color-primary);
  text-align: start;
  overflow-wrap: anywhere;
  cursor: pointer;

  &:hover,
  &:focus-visible {
    background: var(--ed-fill-color-light);
  }

  code {
    color: var(--ed-text-color-secondary);
    font-size: 12px;
  }
}
</style>
