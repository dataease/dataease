import type { MetadataAiResult } from '@/api/datasourceMetadataAi'
import { aiFailureKey } from '@/api/aiService'
import { useI18n } from '@/hooks/web/useI18n'

const reasons = new Set([
  'confirmed',
  'unchanged',
  'omitted',
  'duplicate',
  'changed',
  'invalid_content',
  'invalid_field',
  'invalid_table',
  'invalid_condition',
  'invalid_relation'
])

export function useMetadataAiResult() {
  const { t } = useI18n()
  const summary = (result: MetadataAiResult, success = true) => {
    const { kind, written, completed, partial, skipped, changed, failed, unprocessed } = result
    if (kind === 'RELATION' && !written && !skipped && !changed && !failed)
      return success ? t('datasourceMetadata.aiNoneFound') : ''
    const counts =
      kind === 'RELATION'
        ? t('datasourceMetadata.aiRelationCounts', { written, skipped, changed, failed })
        : t('datasourceMetadata.aiSemanticCounts', {
            written,
            completed,
            partial,
            skipped,
            changed,
            failed,
            pending: unprocessed.length
          })
    return changed ? counts + ' ' + t('datasourceMetadata.aiRefresh') : counts
  }
  const details = (result: MetadataAiResult) => {
    const rows = result.details.map(item => {
      const target = [
        item.index && t('datasourceMetadata.aiSuggestion', { index: item.index }),
        [item.table, item.relatedTable].filter(Boolean).join(' ↔ '),
        item.field
      ].filter(Boolean)
      const key = aiFailureKey(item.reason)
      const message = reasons.has(item.reason)
        ? t('datasourceMetadata.aiReason_' + item.reason)
        : key !== 'test_failed'
        ? t('ai_service.' + key)
        : t('ai_conversation.unknown_failure')
      return [...target, message].join(' · ')
    })
    for (const table of result.unprocessed)
      rows.push(t('datasourceMetadata.aiNotProcessed', { table }))
    return rows
  }
  return { summary, details }
}
