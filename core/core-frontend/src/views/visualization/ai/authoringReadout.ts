import { cloneDeep } from 'lodash-es'
import { getVisualizationFields, type VisualizationScope } from '@/api/aiVisualization'
import type { AuthoringField } from '@/api/visualization/authoringTypes'
import { useI18n } from '@/hooks/web/useI18n'
import { valueFormatter } from '@/views/chart/components/js/formatter'
import type { NativeCanvasSnapshot } from './nativeCanvas'

type Translate = ReturnType<typeof useI18n>['t']
type FieldNames = Map<string, AuthoringField>
type CachedResults = Record<string, { tableRow?: Record<string, unknown>[] } | undefined>
interface Predicate {
  fieldId?: string
  term?: string
  value?: unknown
  latestSnapshotDate?: boolean
  dynamicTimeSetting?: unknown
  subTree?: unknown
}
interface Detail {
  title: string
  value?: string
  basis: string
}

function fixedScope(view: ChartObj, fields: FieldNames, t: Translate) {
  const tree = view.customFilter as { items?: Predicate[]; logic?: string } | undefined
  if (!tree?.items?.length) return ''
  const partial = t('editor.read_filter')
  if (tree.logic && tree.logic !== 'and') return partial
  const parts: string[] = []
  for (const f of tree.items) {
    const name = fields.get(String(f.fieldId))?.name
    if (!name || f.subTree || !['eq', 'not_eq'].includes(f.term || '') || f.dynamicTimeSetting)
      return partial
    const v = f.latestSnapshotDate ? t('latest') : f.value
    if (!['string', 'number', 'boolean'].includes(typeof v) || String(v).length > 96) return partial
    parts.push([name, t(f.term!), String(v)].join(' '))
  }
  return parts.join(t('editor.list_separator'))
}

function axisLabel(axis: Axis, fields: FieldNames, t: Translate) {
  const field = fields.get(String(axis.id))
  if (!field) return ''
  const agg = String(axis.summary || '')
  const grain = String((axis as Axis & { dateStyle?: string }).dateStyle || '').replace('H', 'h')
  const operation = ['sum', 'avg', 'min', 'max', 'count', 'count_distinct'].includes(agg)
    ? t(agg)
    : field.agg
    ? t('analysis.none')
    : field.deType === 1 &&
      ['y', 'y_M', 'y_Q', 'y_M_d', 'y_M_d_h', 'y_M_d_h_m', 'y_M_d_h_m_s'].includes(grain)
    ? t(grain)
    : field.deType === 1 && grain === 'y_W'
    ? t('editor.read_week')
    : ''
  return operation ? field.name + ' (' + operation + ')' : field.name
}

// Read a single native KPI only. Never add grouped rows or derive a
// rate from another chart. Respect the formatter used by DeIndicator.
function scalar(view: ChartObj, rows: CachedResults[string], fields: FieldNames) {
  if (
    view.type !== 'indicator' ||
    view.yAxis?.length !== 1 ||
    view.xAxis?.length ||
    rows?.tableRow?.length !== 1
  )
    return
  const metric = view.yAxis[0]
  const field = fields.get(String(metric.id))
  if (!field) return
  const key = (metric as Axis & { fieldShortName?: string }).fieldShortName || field.dataeaseName
  if (!key || !Object.hasOwn(rows.tableRow[0], key)) return
  const n = rows.tableRow[0][key]
  if (
    (typeof n !== 'number' && typeof n !== 'string') ||
    !String(n).trim() ||
    !Number.isFinite(Number(n))
  )
    return
  return String(metric.formatterCfg ? valueFormatter(n, cloneDeep(metric.formatterCfg)) : n)
}

export async function authoringReadout(
  context: VisualizationScope,
  draft: NativeCanvasSnapshot,
  ids: string[],
  cache: CachedResults
) {
  const { t } = useI18n('ai_authoring')
  const selected = ids.map(id => draft.canvasViewInfo[id]).filter(view => view?.tableId)
  const catalog = await getVisualizationFields(
    { ...context, action: 'check' },
    selected.map(view => String(view.tableId))
  )
  const result: Detail[] = []
  for (const view of selected) {
    const dataset = catalog.find(source => String(source.id) === String(view.tableId))
    if (!dataset) continue
    const fields = new Map(dataset.fields.map(f => [String(f.id), f]))
    const axes = [
      ...(view.xAxis || []),
      ...(view.xAxisExt || []),
      ...(view.yAxis || []),
      ...(view.yAxisExt || [])
    ]
    if (!axes.length || axes.some(a => !fields.has(String(a.id)))) continue
    const labels = axes.map(a => axisLabel(a, fields, t))
    const fixed = fixedScope(view, fields, t)
    const value = scalar(view, cache[String(view.id)], fields)
    if (view.type === 'indicator' && !value) labels.push(t('editor.read_missing'))
    result.push({
      title: view.title || view.name || dataset.name,
      value,
      basis: [...labels, fixed].filter(Boolean).join(' · ')
    })
  }
  return result
}
