import dayjs from 'dayjs'
import type { AiAuditEntry, AiAuditSummary, AiAuditTokenUsage } from '@/api/aiAudit'
import { admissionReasonKey, aiFailureKey } from '@/api/aiService'
import { useI18n } from '@/hooks/web/useI18n'

const statusTypes = {
  REJECTED: 'warning',
  QUEUED: 'warning',
  RUNNING: 'primary',
  COMPLETED: 'success',
  SUCCEEDED: 'success',
  VALIDATION_FAILED: 'warning',
  PARTIAL: 'warning',
  FAILED: 'danger',
  CANCELLED: 'info',
  INTERRUPTED: 'warning'
} as const

const taskStages = new Set([
  'OPEN',
  'START',
  'RETRY',
  'SUBMIT',
  'QUEUE',
  'PREPARE',
  'MODEL',
  'RESPONSE',
  'OUTPUT',
  'EXECUTION',
  'TOOL_VALIDATION',
  'AUTHORIZATION',
  'TOOL_RESULT',
  'TOOL',
  'VALIDATE',
  'WRITE',
  'DELIVER'
])

export function useAuditLabels() {
  const { t } = useI18n()
  const missing = '—'
  const modelLabel = (row: AiAuditSummary | AiAuditEntry) => {
    const model = row.modelName || row.modelIdentifier || row.modelId || missing
    return 'modelCount' in row && row.modelCount > 1
      ? t('ai_records.multiple_models', { model, count: row.modelCount })
      : model
  }
  const secondaryIdentifier = (row: AiAuditSummary | AiAuditEntry) =>
    row.modelName && row.modelName !== row.modelIdentifier ? row.modelIdentifier : null
  const modelDescription = (row: AiAuditSummary | AiAuditEntry) =>
    [modelLabel(row), secondaryIdentifier(row)].filter(Boolean).join(' · ')
  const formatTime = (value: number | null) =>
    value == null ? missing : dayjs(value).format('YYYY-MM-DD HH:mm:ss')
  const formatDuration = ({ durationMillis: elapsed }: Pick<AiAuditSummary, 'durationMillis'>) => {
    if (elapsed == null) return missing
    return elapsed < 1000
      ? t('ai_records.milliseconds', { value: elapsed })
      : t('ai_records.seconds', {
          value: (elapsed / 1000).toLocaleString(undefined, { maximumFractionDigits: 2 })
        })
  }
  const formatTokenUsage = (usage: AiAuditTokenUsage | null) => {
    if (!usage || usage.totalTokens == null) return t('ai_records.usage_unknown')
    const value = BigInt(usage.totalTokens).toLocaleString()
    return t(
      usage.coverage === 'PARTIAL' ? 'ai_records.usage_partial' : 'ai_records.usage_complete',
      { value }
    )
  }
  const statusType = (status: string | null) =>
    statusTypes[status as keyof typeof statusTypes] ?? 'info'
  const statusLabel = (status: string | null) =>
    status && Object.hasOwn(statusTypes, status)
      ? t(`ai_records.status_${status}`)
      : status ?? missing
  const stepStatus = ({ kind, status, validationFailed }: AiAuditEntry) =>
    kind === 'TOOL' && status === 'SUCCEEDED' && validationFailed ? 'VALIDATION_FAILED' : status
  const stageLabel = (stage?: string | null) =>
    stage && taskStages.has(stage) ? t(`ai_records.stage_${stage}`) : undefined
  const failureLabel = (feature: string | null, code?: string | null, stage?: string | null) => {
    if (!code || code === 'unsupported') return t('ai_records.failure_unrecorded')
    const background = feature === 'background-assistance'
    if (code === 'execution_timeout' && (background || feature === 'development-assistant')) {
      return t('ai_records.task_execution_timeout', {
        setting: t(
          background
            ? 'ai_service.call.backgroundTimeoutSeconds'
            : 'ai_service.call.interactiveTimeoutSeconds'
        )
      })
    }
    if (stage === 'AUTHORIZATION' && code === 'forbidden')
      return t('ai_conversation.operation_forbidden')
    if (background && code === 'forbidden') return t('ai_records.task_permission_denied')
    if (code === 'connection_interrupted') return t('ai_records.failure_connection_interrupted')
    if (code === 'interrupted') return t('ai_records.failure_node_interrupted')
    if (code === 'invalid_formula' || code === 'formula_execution_failed')
      return t(`ai_conversation.${code}`)
    if (code === 'invalid' && stage === 'VALIDATE') return t('ai_records.validation_failed')
    if (code === 'outcome_unknown' && stage === 'WRITE') return t('ai_records.write_unconfirmed')
    const key = aiFailureKey(code)
    return key === 'test_failed' ? t('ai_records.failure_unconfirmed') : t(`ai_service.${key}`)
  }
  const executionReason = (row: AiAuditSummary) => {
    if (
      row.failureCode === 'invalid' &&
      !row.taskDiagnostics?.stage &&
      /^datasource-(semantics|relations):/.test(row.resourceReference ?? '')
    )
      return t('ai_records.failure_unconfirmed')
    if (row.status === 'REJECTED') {
      const label = admissionReasonKey(row.failureCode)
      if (label) return t(`ai_conversation.${label}`)
      return failureLabel(row.feature, row.failureCode, row.taskDiagnostics?.stage)
    }
    if (row.status === 'CANCELLED') {
      if (row.cancellationReason === 'USER_CANCELLED') return t('ai_records.cancellation_user')
      if (
        row.cancellationReason === 'SESSION_INVALIDATED' &&
        row.taskDiagnostics?.stage !== 'AUTHORIZATION'
      )
        return t('ai_records.cancellation_session')
      if (row.feature === 'background-assistance' && row.failureCode === 'cancelled')
        return t('ai_records.cancellation_user')
      if (!row.failureCode || row.failureCode === 'cancelled')
        return t('ai_records.cancellation_unrecorded')
    } else if (row.status === 'PARTIAL') {
      if (row.taskDiagnostics?.metadata)
        return failureLabel(row.feature, row.failureCode, row.taskDiagnostics.stage)
      const items = row.taskDiagnostics?.failedItems
      if (items?.length) {
        const first = items[0]
        const firstReason = failureLabel(row.feature, first.errorCode, first.stage)
        const itemSummary = t('ai_records.partial_table_reason', {
          count: items.length,
          item: first.item,
          reason: firstReason
        })
        const recordedReason =
          row.failureCode && failureLabel(row.feature, row.failureCode, row.taskDiagnostics?.stage)
        return recordedReason && recordedReason !== firstReason
          ? `${recordedReason} · ${itemSummary}`
          : itemSummary
      }
    } else if (row.status !== 'FAILED' && row.status !== 'INTERRUPTED') {
      return ''
    }
    if (
      row.failureCode === 'provider_rejected' &&
      row.taskDiagnostics?.providerCode === 'unsupported_parameter'
    )
      return t('ai_service.failure_provider_unsupported')
    if (row.failureCode === 'upstream_failed' && (row.taskDiagnostics?.httpStatus ?? 0) >= 300)
      return t('ai_service.failure_provider_failed')
    return failureLabel(row.feature, row.failureCode, row.taskDiagnostics?.stage)
  }
  const featureName = (feature: string | null) => {
    switch (feature) {
      case 'dataset-sql':
        return t('ai_records.feature_sql')
      case 'dataset-calc-field':
        return t('ai_records.feature_calc')
      case 'visualization-design':
        return t('ai_records.feature_visualization_design')
      case 'visualization-read':
        return t('ai_records.feature_visualization_read')
      case 'sql':
        return t('ai_records.feature_sql_demo')
      case 'assistant-request':
        return t('ai_records.feature_assistant_request')
      case 'structure-mutex':
        return t('ai_records.feature_structure')
      case 'datasource-semantics':
        return t('ai_records.feature_semantics')
      case 'datasource-relations':
        return t('ai_records.feature_relations')
    }
    return feature ?? missing
  }
  const featureLabel = ({ resourceReference, feature, taskId, attemptId }: AiAuditSummary) => {
    const scene =
      feature === 'development-assistant' || feature === 'background-assistance'
        ? resourceReference?.split(':', 1)[0]
        : undefined
    const name = scene && featureName(scene) !== scene ? featureName(scene) : featureName(feature)
    return feature === 'background-assistance' && (!taskId || !attemptId)
      ? `${name} · ${t('ai_records.historical_call')}`
      : name
  }
  return {
    formatTime,
    modelLabel,
    secondaryIdentifier,
    modelDescription,
    formatDuration,
    formatTokenUsage,
    statusType,
    statusLabel,
    stageLabel,
    failureLabel,
    executionReason,
    stepStatus,
    featureLabel,
    featureName,
    missing
  }
}
