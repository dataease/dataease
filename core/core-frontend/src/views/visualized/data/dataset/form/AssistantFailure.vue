<script setup lang="ts">
import { computed } from 'vue'
import useClipboard from 'vue-clipboard3'
import { ElMessage } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import type { AnswerFailure } from './assistantFailure'

const props = defineProps<{
  assistant: string
  issue: AnswerFailure
  canRetry?: boolean
  hasFailedProposal?: boolean
  disabled: boolean
  noFormula: boolean
}>()
defineEmits<{ (event: 'retry'): void }>()
const { t } = useI18n()
const tr = (key: string) => t('ai_conversation.' + key)
const title = computed(() =>
  [tr(props.issue.step), props.issue.tool, props.issue.incomplete && tr('incomplete')]
    .filter(Boolean)
    .join(' · ')
)
const action = computed(() => (props.hasFailedProposal ? tr('check_proposal') : ''))
const diagnosticId = computed(() => props.issue.requestId ?? props.issue.executionId)
const diagnosticNumber = computed(() => {
  if (!diagnosticId.value) return ''
  return t(
    props.issue.requestId
      ? 'ai_conversation.diagnostic_request'
      : 'ai_conversation.diagnostic_execution',
    { id: diagnosticId.value }
  )
})
const retryReason = computed(() =>
  props.issue.retryMessage
    ? t('ai_conversation.retry_submission', { reason: props.issue.retryMessage })
    : ''
)
const { toClipboard } = useClipboard()
const copy = async (numberOnly = false) => {
  try {
    await toClipboard(
      numberOnly && diagnosticId.value
        ? diagnosticId.value
        : [
            props.assistant,
            title.value,
            props.issue.reason,
            props.noFormula && tr('no_formula'),
            action.value,
            retryReason.value,
            diagnosticNumber.value
          ]
            .filter(Boolean)
            .join('\n')
    )
    ElMessage.success(t('data_set.copied_successfully'))
  } catch {
    ElMessage.warning(tr('copy_failed'))
  }
}
</script>

<template>
  <div class="assistant-failure" role="alert">
    <strong>{{ title }}</strong>
    <p>{{ issue.reason }}</p>
    <p v-if="noFormula">{{ tr('no_formula') }}</p>
    <p v-if="action">{{ action }}</p>
    <p v-if="retryReason">{{ retryReason }}</p>
    <details v-if="diagnosticNumber">
      <summary>{{ tr('diagnostic_details') }}</summary>
      <small>{{ diagnosticNumber }}</small>
      <el-button text @click="copy(true)">{{ tr('copy_number') }}</el-button>
      <el-button text @click="copy()">{{ tr('copy_diagnostic') }}</el-button>
    </details>
    <el-button v-if="canRetry" :disabled="disabled" @click="$emit('retry')">{{
      tr(issue.step === 'progress_step' ? 'answer_again' : 'retry_answer')
    }}</el-button>
  </div>
</template>

<style scoped>
.assistant-failure {
  padding: 8px 12px;
  margin: 8px 0;
  border-inline-start: 3px solid var(--ed-color-danger);
  background: var(--ed-color-danger-light-9);
  overflow-wrap: anywhere;
}

.assistant-failure small {
  display: block;
}

.assistant-failure p {
  margin: 4px 0;
}
</style>
