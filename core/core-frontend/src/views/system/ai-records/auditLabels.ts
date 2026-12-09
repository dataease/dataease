import dayjs from 'dayjs'
import type { AiAuditEntry, AiAuditSummary, AiAuditTokenUsage } from '@/api/aiAudit'
import { useI18n } from '@/hooks/web/useI18n'

const statusTypes = {
  RUNNING: 'primary',
  COMPLETED: 'success',
  SUCCEEDED: 'success',
  VALIDATION_FAILED: 'warning',
  FAILED: 'danger',
  CANCELLED: 'info',
  INTERRUPTED: 'warning'
} as const

export function useAuditLabels() {
  const { t } = useI18n()
  const missing = '—'
  const modelLabel = (row: AiAuditSummary) => {
    const model = row.modelIdentifier ?? row.modelId ?? missing
    return row.modelCount > 1
      ? t('ai_records.multiple_models', { model, count: row.modelCount })
      : model
  }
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
    formatDuration,
    formatTokenUsage,
    statusType,
    statusLabel,
    stepStatus,
    featureLabel,
    featureName,
    missing
  }
}
