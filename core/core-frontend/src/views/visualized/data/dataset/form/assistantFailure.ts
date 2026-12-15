import type { AiConversationEvents, AiConversationTool } from '@/api/aiConversation'
import { aiFailureKey } from '@/api/aiService'
import { useI18n } from '@/hooks/web/useI18n'

export interface AnswerFailure {
  step:
    | 'progress_step'
    | 'model_step'
    | 'model_refusal'
    | 'content_filter'
    | 'model_interrupted'
    | 'input_step'
    | 'output_step'
    | 'tool_protocol_step'
    | 'tool_result_step'
    | 'tool_step'
    | 'execution_step'
    | 'incomplete'
    | 'validation_step'
    | 'sql_validation_step'
    | 'submission_step'
    | 'retry_submission_step'
    | 'stopped_step'
  reason: string
  executionId?: string
  requestId?: string
  tool?: string
  retryMessage?: string
  incomplete?: boolean
}

const failureSteps: Partial<Record<string, AnswerFailure['step']>> = {
  step_limit: 'incomplete',
  interactive_queue_timeout: 'execution_step',
  execution_timeout: 'execution_step',
  model_idle_timeout: 'model_step',
  connection_interrupted: 'progress_step',
  tool_call_invalid: 'tool_protocol_step',
  tool_order_invalid: 'tool_protocol_step',
  tool_arguments_incomplete: 'tool_protocol_step',
  tool_unavailable: 'tool_protocol_step',
  tool_combination_invalid: 'tool_protocol_step',
  tool_arguments_invalid: 'tool_protocol_step',
  tool_execution_failed: 'tool_step',
  tool_result_invalid: 'tool_result_step',
  tool_configuration_invalid: 'tool_step',
  tool_datasource_required: 'tool_step',
  outcome_unknown: 'tool_step',
  tool_batch_limit: 'tool_protocol_step',
  duplicate_tool_call: 'tool_protocol_step',
  tool_result_limit: 'tool_result_step',
  input_limit: 'input_step',
  output_limit: 'output_step',
  response_truncated: 'output_step',
  model_refusal: 'model_refusal',
  content_filter: 'content_filter',
  legacy_function_call: 'model_step',
  mixed_tool_protocols: 'model_step',
  table_outside_task: 'validation_step',
  invalid_formula: 'validation_step',
  formula_execution_failed: 'validation_step',
  sql_validation_failed: 'sql_validation_step',
  sql_read_query_required: 'sql_validation_step',
  sql_references_unverified: 'sql_validation_step',
  sql_unsupported_shape: 'sql_validation_step',
  provider_authentication: 'model_step'
}

export function conversationFailureReason(code?: string) {
  const { t } = useI18n()
  switch (code) {
    case 'connection_interrupted':
    case 'provider_authentication':
    case 'dns_failed':
    case 'connection_failed':
    case 'tls_failed':
    case 'provider_balance':
    case 'provider_rejected':
    case 'max_tokens_unsupported':
    case 'address_invalid':
    case 'forbidden':
    case 'samples_denied':
    case 'scope_changed':
    case 'invalid_formula':
    case 'formula_execution_failed':
    case 'input_limit':
    case 'output_limit':
    case 'timeout':
      return t('ai_conversation.' + code)
    default: {
      const key = aiFailureKey(code ?? null)
      return key === 'test_failed' ? t('ai_conversation.unknown_failure') : t('ai_service.' + key)
    }
  }
}

export function terminalFailure(
  event: AiConversationEvents['events'][number],
  stepKind?: string | null,
  lastTool?: AiConversationTool,
  partialAnswer = false
): AnswerFailure {
  const { t } = useI18n()
  const code = event.error
  const stage = code && Object.hasOwn(failureSteps, code) ? failureSteps[code] : undefined
  const unknown = aiFailureKey(code ?? null) === 'test_failed'
  let step: AnswerFailure['step'] = stage || 'execution_step'
  if (!stage && stepKind === 'MODEL') step = unknown ? 'model_interrupted' : 'model_step'
  else if (!stage && stepKind === 'TOOL') step = 'tool_step'
  let reason = conversationFailureReason(code)
  if (code === 'step_limit' && event.modelRequests != null && event.maxModelRequests != null) {
    reason = t('ai_conversation.model_request_limit', {
      used: event.modelRequests,
      limit: event.maxModelRequests
    })
  } else if (unknown && step === 'model_interrupted') {
    reason = t('ai_conversation.model_failure_unconfirmed')
  } else if (unknown && step === 'tool_step') {
    reason = t('ai_conversation.tool_failure_unconfirmed')
  }
  return {
    step,
    reason,
    incomplete: partialAnswer && step !== 'incomplete' && step !== 'output_step',
    tool:
      lastTool?.status === 'FAILED' && (step === 'tool_step' || step === 'tool_result_step')
        ? lastTool.name
        : undefined
  }
}
