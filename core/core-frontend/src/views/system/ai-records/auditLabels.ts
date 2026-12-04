import type { AiAuditSummary } from '@/api/aiAudit'
import { useI18n } from '@/hooks/web/useI18n'

const statusTypes = {
  RUNNING: 'primary',
  COMPLETED: 'success',
  FAILED: 'danger',
  CANCELLED: 'info',
  INTERRUPTED: 'warning'
} as const

export function useAuditLabels() {
  const { t } = useI18n()
  const missing = '—'
  const formatTime = (value: number | null) =>
    value == null ? missing : new Date(value).toLocaleString()
  const formatDuration = ({ startedAt, finishedAt }: AiAuditSummary) => {
    if (startedAt == null || finishedAt == null || startedAt > finishedAt) return missing
    const elapsed = finishedAt - startedAt
    return elapsed < 1000
      ? t('ai_records.milliseconds', { value: elapsed })
      : t('ai_records.seconds', {
          value: (elapsed / 1000).toLocaleString(undefined, { maximumFractionDigits: 2 })
        })
  }
  const statusType = (status: string | null) =>
    statusTypes[status as keyof typeof statusTypes] ?? 'info'
  const statusLabel = (status: string | null) =>
    status && Object.hasOwn(statusTypes, status)
      ? t(`ai_records.status_${status}`)
      : status ?? missing
  const featureLabel = ({ resourceReference, feature }: AiAuditSummary) => {
    const scene = resourceReference?.split(':', 1)[0]
    switch (scene) {
      case 'dataset-sql':
        return t('ai_records.feature_sql')
      case 'dataset-calc-field':
        return t('ai_records.feature_calc')
      case 'sql':
        return t('ai_records.feature_sql_demo')
    }
    return feature ?? missing
  }
  return { formatTime, formatDuration, statusType, statusLabel, featureLabel, missing }
}
