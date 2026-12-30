<script setup lang="ts">
import { computed } from 'vue'
import useClipboard from 'vue-clipboard3'
import { ElMessage } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import { Icon } from '@/components/icon-custom'
import iconErrorAvailable from '@/assets/svg/icon_error_available.svg'
import iconExpandRightFilled from '@/assets/svg/icon_expand_right_filled_failure.svg'
import type { AnswerFailure } from './assistantFailure'

const props = defineProps<{
  assistant: string
  issue: AnswerFailure
  canRetry?: boolean
  hasFailedProposal?: boolean
  disabled: boolean
  noFormula: boolean
}>()
const emit = defineEmits<{ (event: 'retry'): void }>()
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
    <el-icon class="failure-icon">
      <Icon name="icon_error_available"><iconErrorAvailable class="svg-icon" /></Icon>
    </el-icon>
    <strong>{{ title }}</strong>
    <p>{{ issue.reason }}</p>
    <p v-if="noFormula">{{ tr('no_formula') }}</p>
    <p v-if="action">{{ action }}</p>
    <p v-if="retryReason">{{ retryReason }}</p>
    <details v-if="diagnosticNumber">
      <summary>
        <el-icon class="details-expand-icon">
          <Icon name="icon_expand_right_filled_failure"
            ><iconExpandRightFilled class="svg-icon"
          /></Icon>
        </el-icon>
        {{ tr('diagnostic_details') }}
      </summary>
      <small>{{ diagnosticNumber }}</small>
      <el-button text @click="copy(true)">{{ tr('copy_number') }}</el-button>
    </details>
    <div v-if="diagnosticNumber || canRetry" class="failure-actions">
      <el-button v-if="diagnosticNumber" text @click="copy()">{{
        tr('copy_diagnostic')
      }}</el-button>
      <el-button v-if="canRetry" text :disabled="disabled" @click="emit('retry')">{{
        tr(issue.step === 'progress_step' ? 'answer_again' : 'retry_answer')
      }}</el-button>
    </div>
  </div>
</template>

<style scoped>
.assistant-failure {
  position: relative;
  display: flex;
  padding: 9px 16px 9px 40px;
  margin: 8px 0;
  font-size: 14px;
  font-weight: 400;
  line-height: 22px;
  background: #fddbda;
  border-radius: 6px;
  flex-direction: column;
  gap: 4px;
  overflow-wrap: anywhere;
}

.failure-icon {
  position: absolute;
  top: 12px;
  left: 16px;
  font-size: 16px;
}

.assistant-failure > strong {
  font-size: 14px;
  font-weight: 500;
  line-height: 22px;
  letter-spacing: 0;
}

.assistant-failure p {
  margin: 0;
  font-size: 14px;
  font-weight: 400;
  line-height: 22px;
}

.assistant-failure details {
  font-size: 14px;
  font-weight: 400;
  line-height: 22px;
  color: #646a73;
}

.assistant-failure details > summary {
  display: flex;
  list-style: none;
  cursor: pointer;
  align-items: center;
  gap: 4px;
}

.assistant-failure details > summary::-webkit-details-marker {
  display: none;
}

.details-expand-icon {
  flex: none;
  font-size: 16px;
  transition: transform 0.2s;
}

.assistant-failure details[open] > summary .details-expand-icon {
  transform: rotate(90deg);
}

.assistant-failure small {
  display: block;
}

.failure-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0;

  .ed-button + .ed-button {
    margin-left: 0;
  }
}
</style>
