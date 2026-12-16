import type { AiConversationEvents, AiConversationTool } from '@/api/aiConversation'

export type ProcessEntry =
  | { kind: 'text'; sequence: number; text: string; tool?: never }
  | {
      kind: 'tool'
      sequence: number
      tool: AiConversationTool
      displayedResult?: string
      error?: string
      open?: boolean
    }

export interface AnswerProcess {
  entries: ProcessEntry[]
  open?: boolean
}

export function parseToolResult(value?: string): unknown {
  if (!value) return value
  try {
    return JSON.parse(value)
  } catch {
    return value
  }
}

export function isTableOutsideTask(result: unknown): boolean {
  return (
    result !== null &&
    typeof result === 'object' &&
    'code' in result &&
    result.code === 'table_outside_task'
  )
}

export function toolOutcome(
  tool: AiConversationTool,
  result = parseToolResult(tool.result)
): string | undefined {
  if (tool.outcome != null) return tool.outcome
  if (
    result &&
    typeof result === 'object' &&
    'status' in result &&
    typeof result.status === 'string'
  )
    return result.status
}

export function sqlValidationKey(validation?: string | null, reason?: unknown) {
  switch (validation) {
    case 'PREVIEW_PASS':
      return 'sql_preview_pass'
    case 'NO_PREVIEW_ROWS':
      return 'sql_preview_empty'
    case 'MANUAL_VALIDATION_REQUIRED':
      if (reason === 'parameters_required') return 'sql_preview_parameters_required'
      if (reason === 'TIMEOUT') return 'sql_preview_timeout'
      if (reason === 'CONNECTION') return 'sql_preview_connection_failed'
      if (reason === 'FAILED') return 'sql_preview_failed'
      return 'sql_manual_validation_required'
  }
}

export function hasFormulaProposal(process: AnswerProcess): boolean {
  const proposal = process.entries
    .filter(entry => entry.tool?.name === 'propose_calc_field' && entry.tool.status === 'SUCCEEDED')
    .at(-1)?.tool
  return (
    !!proposal &&
    [
      'DETAIL_PASS',
      'NO_PREVIEW_ROWS',
      'AGGREGATE_PLACEHOLDER',
      'MANUAL_VALIDATION_REQUIRED',
      'INVALID',
      'PREVIEW_FAILED'
    ].includes(toolOutcome(proposal) ?? '')
  )
}

export function applyProcessEvent(
  turn: { process: AnswerProcess; answer: string },
  event: AiConversationEvents['events'][number]
) {
  if (event.type === 'TEXT') {
    turn.answer += event.text ?? ''
    return
  }
  const tool = event.tool
  if (event.type !== 'TOOL' || !tool) return
  const entries = turn.process.entries
  const entry = entries.find(item => item.tool?.callId === tool.callId)
  if (entry?.kind === 'tool') {
    entry.tool = { ...tool, stepNumber: tool.stepNumber ?? entry.tool.stepNumber }
    entry.error = event.error
    return
  }
  if (turn.answer) {
    entries.push({ kind: 'text', sequence: event.sequence, text: turn.answer })
    turn.answer = ''
  }
  const stepNumber = tool.stepNumber ?? entries.filter(item => item.kind === 'tool').length + 1
  entries.push({
    kind: 'tool',
    sequence: event.sequence,
    tool: { ...tool, stepNumber },
    error: event.error
  })
}
