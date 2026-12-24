<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { getConversationToolDetail } from '@/api/aiConversation'
import { isTableOutsideTask, parseToolResult } from './assistantProcess'
import { useI18n } from '@/hooks/web/useI18n'

const props = defineProps<{
  result?: string
  sessionId?: string
  executionId?: string
  sequence?: number
}>()
const emit = defineEmits<{
  (event: 'loaded', result: string): void
  (event: 'detail-error', error: unknown): void
}>()
const { t } = useI18n()
const fetched = ref('')
const raw = computed(() => props.result ?? fetched.value)
const parsed = computed(() => parseToolResult(raw.value))
const rejectedFunction = computed(() => {
  const value = parsed.value
  if (
    value &&
    typeof value === 'object' &&
    'code' in value &&
    value.code === 'unsupported_formula_function' &&
    'function' in value &&
    typeof value.function === 'string'
  )
    return value.function
  return undefined
})
const failed = ref(false)
const read = new AbortController()
onMounted(async () => {
  if (!props.sequence || !props.sessionId || !props.executionId) return
  try {
    const tool = await getConversationToolDetail(
      props.sessionId,
      props.executionId,
      props.sequence,
      read.signal
    )
    if (read.signal.aborted) return
    fetched.value = tool.result ?? ''
    emit('loaded', fetched.value)
  } catch (error) {
    if (read.signal.aborted) return
    failed.value = true
    emit('detail-error', error)
  }
})
onBeforeUnmount(() => read.abort())
</script>

<template>
  <p v-if="isTableOutsideTask(parsed)">{{ t('ai_service.failure_table_outside_task') }}</p>
  <template v-else-if="raw">
    <p v-if="rejectedFunction">
      {{ t('ai_conversation.unsupported_formula_function', { name: rejectedFunction }) }}
    </p>
    <pre>{{ typeof parsed === 'string' ? parsed : JSON.stringify(parsed, null, 2) }}</pre>
  </template>
  <span v-else role="status">{{
    t(failed ? 'ai_conversation.failed' : 'ai_conversation.tool_running')
  }}</span>
</template>

<style scoped>
p {
  margin: 0 0 4px;
}

pre {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
</style>
