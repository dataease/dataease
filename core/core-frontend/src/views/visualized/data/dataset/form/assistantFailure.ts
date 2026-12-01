import type { AiConversationEvents, AiConversationTool } from '@/api/aiConversation'
import { aiFailureKey } from '@/api/aiService'
import { useI18n } from '@/hooks/web/useI18n'

export interface AnswerFailure {
  step:
    | 'progress_step'
    | 'model_step'
    | 'model_interrupted'
    | 'input_step'
    | 'output_step'
    | 'tool_protocol_step'
    | 'tool_result_step'
    | 'tool_step'
    | 'execution_step'
    | 'incomplete'
    | 'validation_step'
    | 'submission_step'
    | 'retry_submission_step'
    | 'stopped_step'
  reason: string
  requestId?: string
  tool?: string
  retryMessage?: string
  retryRequestId?: string
}

const failureSteps: Partial<Record<string, AnswerFailure['step']>> = {
  step_limit: 'incomplete',
  connection_interrupted: 'progress_step',
  tool_batch_limit: 'tool_protocol_step',
  duplicate_tool_call: 'tool_protocol_step',
  tool_result_limit: 'tool_result_step',
  input_limit: 'input_step',
  output_limit: 'output_step',
  response_truncated: 'output_step',
  provider_authentication: 'model_step'
}

export function conversationFailureReason(code?: string) {
  const { t } = useI18n()
  switch (code) {
    case 'connection_interrupted':
    case 'provider_authentication':
    case 'input_limit':
    case 'output_limit':
    case 'timeout':
      return t('ai_conversation.' + code)
    default: {
      const key = aiFailureKey(code ?? null)
      return key === 'test_failed' || code === 'upstream_failed'
        ? t('ai_conversation.unknown_failure')
        : t('ai_service.' + key)
    }
  }
}

export function terminalFailure(
  event: AiConversationEvents['events'][number],
  stepKind?: string | null,
  lastTool?: AiConversationTool
): AnswerFailure {
  const { t } = useI18n()
  const code = event.error
  const stage = code && Object.hasOwn(failureSteps, code) ? failureSteps[code] : undefined
  let step: AnswerFailure['step'] = stage || 'execution_step'
  if (!stage && (stepKind === 'TOOL' || lastTool?.status === 'FAILED')) step = 'tool_step'
  else if (!stage && stepKind === 'MODEL')
    step =
      code === 'upstream_failed' || aiFailureKey(code ?? null) === 'test_failed'
        ? 'model_interrupted'
        : 'model_step'
  const reason =
    code === 'step_limit' && event.modelRequests != null && event.maxModelRequests != null
      ? t('ai_conversation.model_request_limit', {
          used: event.modelRequests,
          limit: event.maxModelRequests
        })
      : conversationFailureReason(code)
  return {
    step,
    reason,
    tool:
      lastTool?.status === 'FAILED' && (step === 'tool_step' || step === 'tool_result_step')
        ? lastTool.name
        : undefined
  }
}
