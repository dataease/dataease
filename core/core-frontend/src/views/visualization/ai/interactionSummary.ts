import type { VisualizationOpen } from '@/api/aiVisualization'
import type { AuthoringFilterCondition, NativeEditChange } from '@/api/visualization/authoringTypes'
import { useI18n } from '@/hooks/web/useI18n'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { NativeFieldSources } from './nativeEdit'
import { findQueryField } from './authoringQueryEdits'

export interface InteractionRow {
  title: string
  description: string
  mappings: string[]
  note?: string
}

// Native dynamic-range picker labels, in the author's editor language.
const dynamicLabels: Record<string, string> = {
  today: 'dynamic_time.today',
  yesterday: 'dynamic_time.yesterday',
  thisYear: 'dynamic_year.current',
  lastYear: 'dynamic_year.last',
  thisMonth: 'cron.this_month',
  lastMonth: 'dynamic_month.last',
  thisQuarter: 'dynamic_time.tquarter',
  lastQuarter: 'dynamic_time.last_quarter',
  LastThreeDays: 'v_query.last_3_days',
  LastThreeMonths: 'v_query.last_3_months',
  LastSixMonths: 'v_query.last_6_months',
  LastTwelveMonths: 'v_query.last_12_months',
  YearToThisMonth: 'common.to_this_month',
  YearToLastMonthEnd: 'v_query.year_to_last_month_end',
  monthToYesterday: 'common.month_to_yesterday',
  LastMonthFull: 'v_query.last_month_full',
  monthBeginning: 'v_query.month_to_date',
  yearBeginning: 'v_query.year_to_date'
}

export function interactionSummary(
  changes: NativeEditChange[],
  context: VisualizationOpen,
  preview: NativeCanvasSnapshot,
  sources: NativeFieldSources,
  pages?: Map<string, string>
): InteractionRow[] {
  const { t } = useI18n('ai_authoring')
  const { t: native } = useI18n()
  const components = context.components ?? []
  const label = (id: string) =>
    preview.canvasViewInfo[id]?.title ||
    components.find(c => c.id === id)?.title ||
    t('editor.chart_preview')
  const list = (values: string[]) => values.filter(Boolean).join(t('editor.list_separator'))
  const state = (enabled: boolean) =>
    t(enabled ? 'editor.interaction_enabled' : 'editor.interaction_disabled')
  const field = (id: string, key: string) => {
    const source = sources.charts[id]
    const result = source?.fields.find(f => String(f.id) === key)
    if (
      !result ||
      result.desensitized ||
      String(preview.canvasViewInfo[id]?.tableId) !== source.datasetId
    )
      throw Error(t('outdated'))
    return result
  }
  const result: InteractionRow[] = []
  const filterRow = (row: AuthoringFilterCondition) => {
    const source = findQueryField(sources.queries.get(row.datasetId + '/0'), row.fieldId)
    if (!source) throw Error(t('outdated'))
    const defaults = row.relativeRange
      ? native(dynamicLabels[row.relativeRange])
      : row.defaults?.join(
          ['7', '22'].includes(row.displayType) ? ' – ' : t('editor.list_separator')
        )
    const detail = [
      row.name !== source.name ? source.name : '',
      row.multiple ? t('editor.filter_multiple') : '',
      defaults ? t('editor.filter_default', { value: defaults }) : ''
    ]
    const outside = components
      .filter(c => c.filterTarget === true && !(c.id in row.targets))
      .map(c => label(c.id))
    result.push({
      title: t('editor.filter_bindings') + ' · ' + row.name,
      description: list(detail),
      mappings: Object.entries(row.targets).map(([id, key]) => {
        const target = findQueryField(
          sources.queries.get(String(preview.canvasViewInfo[id]?.tableId) + '/' + id),
          key
        )
        if (!target) throw Error(t('outdated'))
        return source.name + ' → ' + label(id) + ' · ' + target.name
      }),
      note: outside.length ? t('editor.filter_excluded', { names: list(outside) }) : undefined
    })
  }
  for (const change of changes) {
    if (change.op !== 'set' && change.op !== 'addQuery') continue
    const values = change.values
    const conditions = values['/conditions']
    if (Array.isArray(conditions)) {
      for (const row of conditions) {
        if (row && typeof row === 'object' && !('index' in row))
          filterRow(row as AuthoringFilterCondition)
      }
    }
    if (change.op !== 'set' || !change.id) continue
    const id = change.id
    const title = label(id)
    const edges = change.values['/linkages']
    const jumps = change.values['/jumps']
    for (const [path, kind] of [
      ['/linkageActive', 'interaction_link'],
      ['/jumpActive', 'interaction_jump']
    ]) {
      if (typeof values[path] === 'boolean')
        result.push({
          title,
          description: t('editor.' + kind) + ' · ' + state(values[path] === true),
          mappings: []
        })
    }
    if (Array.isArray(edges))
      for (const edge of edges) {
        const mappings = edge.fields.map((pair: { sourceField: string; targetField: string }) => {
          const from = field(id, pair.sourceField)
          const to = field(edge.targetId, pair.targetField)
          if (
            from.deType !== to.deType &&
            ![from.deType, to.deType].every(type => [2, 3, 4].includes(type))
          )
            throw Error(t('outdated'))
          return from.name + ' → ' + to.name
        })
        result.push({
          title: title + ' → ' + label(edge.targetId),
          description: t('editor.interaction_link') + ' · ' + state(edge.active),
          mappings
        })
      }
    if ('/drillFields' in values) {
      const levels = preview.canvasViewInfo[id]?.drillFields || []
      result.push({
        title,
        description: t('editor.interaction_drill'),
        mappings: [
          levels.map(f => f.chartShowName || f.name).join(' → ') || t('editor.interaction_clear')
        ]
      })
    }
    if (Array.isArray(jumps)) {
      if (!jumps.length)
        result.push({
          title,
          description: t('editor.interaction_jump') + ' · ' + t('editor.interaction_clear'),
          mappings: []
        })
      for (const jump of jumps) {
        const destination = pages?.get(jump.targetCanvas) || jump.targetSpreadsheet || jump.url
        const open = jump.open ? t('editor.interaction_open' + jump.open) : ''
        const description = [
          t('editor.interaction_jump'),
          destination,
          open,
          typeof jump.enabled === 'boolean' ? state(jump.enabled) : ''
        ]
        result.push({
          title: title + ' · ' + jump.source,
          description: description.filter(Boolean).join(' · '),
          mappings: (jump.mappings || []).map(
            (m: { source?: string; sourceFilter?: string; target: string; field?: string }) =>
              (m.source || m.sourceFilter) + ' → ' + m.target + (m.field ? ' · ' + m.field : '')
          )
        })
      }
    }
  }
  return result
}
