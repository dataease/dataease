import { cloneDeep, isEqual } from 'lodash-es'
import type {
  AuthoringChart,
  AuthoringDataset,
  AuthoringField,
  AuthoringMetric
} from '@/api/visualization/authoringTypes'
import { formatterItem } from '@/views/chart/components/js/formatter'
import { bindEditedTooltipSeries } from '@/views/chart/components/editor/util/tooltipSeries'
import { useI18n } from '@/hooks/web/useI18n'

function invalidChart(title: string): never {
  throw new Error(title + ' – ' + useI18n().t('ai_authoring.invalid_chart'))
}

export function applyAuthoringLimit(view: ChartObj, limit: number | undefined, title: string) {
  if (limit == null) return
  if (
    !Number.isInteger(limit) ||
    limit < 1 ||
    limit > 1000000 ||
    view.type === 'indicator' ||
    (view.type === 'metric-board' && !view.xAxis?.length)
  )
    invalidChart(title)
  view.resultMode = 'custom'
  view.resultCount = limit
}

export const fieldFor = (dataset: AuthoringDataset, id: string) =>
  dataset.fields.find(field => field.id === id) ?? invalidChart(dataset.name)

export function authoringUnit(format?: {
  type?: string
  unit?: number
  unitLanguage?: string
  suffix?: string
}) {
  if (!format) return ''
  if (format.type === 'percent') return '%'
  const prefix =
    format.unitLanguage === 'ch'
      ? { 1000: '千', 10000: '万', 1000000: '百万', 100000000: '亿' }[format.unit] || ''
      : { 1000: 'K', 1000000: 'M', 1000000000: 'B' }[format.unit] || ''
  return prefix + (format.suffix || '')
}

const isCountAggregation = (aggregation?: string) =>
  aggregation === 'count' || aggregation === 'count_distinct'

export const isCountMetric = (metric?: AuthoringMetric) => isCountAggregation(metric?.aggregation)

export function axisFor(field: AuthoringField, dateStyle?: string, metric?: AuthoringMetric) {
  const valueFormat = {
    ...formatterItem,
    ...(metric?.unit && { type: 'value', suffix: metric.unit })
  }
  // Mirror AuthoringDisplayUnit. A source already expressed in the display unit
  // (e.g. 金额（万元）) must not be divided again. Counts use the scale of the result.
  const source = (field.name || '')
    .trimEnd()
    .replaceAll('（', '(')
    .replaceAll('）', ')')
    .replaceAll('％', '%')
  const stored =
    !!metric?.unit &&
    !isCountMetric(metric) &&
    (source.endsWith(`(${metric.unit})`) || source.endsWith(`[${metric.unit}]`))
  const scaledUnit =
    !stored && /^(百万|亿|万|千|[KMB](?=$|[^a-zA-Z]))(.*)$/.exec(metric?.unit || '')
  if (scaledUnit)
    Object.assign(valueFormat, {
      unit: {
        千: 1000,
        万: 10000,
        百万: 1000000,
        亿: 100000000,
        K: 1000,
        M: 1000000,
        B: 1000000000
      }[scaledUnit[1]],
      unitLanguage: /[KMB]/.test(scaledUnit[1]) ? 'en' : 'ch',
      explicitUnitLanguage: true,
      suffix: scaledUnit[2]
    })
  if (!scaledUnit && metric?.unit && metric.unit !== '%' && isCountMetric(metric))
    valueFormat.decimalCount = 0
  const points = field.percentPoints ?? metric?.percentPoints ?? (stored ? true : undefined)
  if (valueFormat.suffix === '%' && points !== true) {
    Object.assign(valueFormat, {
      type: points === false ? 'percent' : 'auto',
      suffix: ''
    })
  }
  return {
    ...cloneDeep(field),
    // An aggregate belongs to the measure axis. Do not change the source directory.
    ...(isCountMetric(metric) && { groupType: 'q' }),
    sort: field.deType === 1 && !metric ? 'asc' : 'none',
    dateStyle: dateStyle || 'y_M_d',
    datePattern: 'date_sub',
    summary: metric?.aggregation === 'none' ? '' : metric?.aggregation,
    formatterCfg: valueFormat,
    filter: [],
    customSort: [],
    hide: false
  }
}

const periods = {
  thisYear: 'year',
  lastYear: 'year',
  thisMonth: 'month',
  lastMonth: 'month',
  today: 'date',
  yesterday: 'date'
} as const

export function periodLabel(period?: string) {
  if (!period || !Object.hasOwn(periods, period)) return
  return useI18n('ai_authoring').t('datePeriod.' + period)
}

export function filterDescription(filter: NonNullable<AuthoringChart['filters']>[number]) {
  const { t } = useI18n('ai_authoring')
  if (filter.operator === 'period') return periodLabel(filter.values[0])
  return t(filter.operator ?? 'in') + ' · ' + filter.values.join(' / ')
}

type NativeFilterItem = {
  type: 'item'
  fieldId: string
  subTree: null
} & (
  | { filterTypeTime: 'dateValue'; filterType: 'enum'; enumValue: string[] }
  | { filterTypeTime: 'dateValue'; filterType: 'logic'; term: string; value: string }
  | {
      filterTypeTime: 'dynamicDate'
      filterType: 'logic'
      term: 'eq'
      timeType: string
      dynamicTimeSetting: { relativeToCurrent: string; timeGranularity: string }
    }
)

export function buildFilters(filters: AuthoringChart['filters'], dataset: AuthoringDataset) {
  const items = (filters || []).flatMap<NativeFilterItem>(filter => {
    const field = fieldFor(dataset, filter.fieldId)
    if (!filter.values.length) invalidChart(field.name)
    const op = filter.operator ?? 'in'
    const item = {
      type: 'item',
      fieldId: field.id,
      subTree: null,
      filterType: 'logic',
      filterTypeTime: 'dateValue'
    } as const
    if (op === 'period') {
      const period = filter.values[0]
      if (field.deType !== 1 || filter.values.length !== 1 || !Object.hasOwn(periods, period))
        return invalidChart(field.name)
      const timeType = periods[period as keyof typeof periods]
      return [
        {
          ...item,
          filterTypeTime: 'dynamicDate',
          term: 'eq',
          timeType,
          dynamicTimeSetting: { relativeToCurrent: period, timeGranularity: timeType }
        }
      ]
    }
    if (op === 'in') return [{ ...item, filterType: 'enum', enumValue: [...filter.values] }]
    if (op === 'not_in') return filter.values.map(value => ({ ...item, term: 'not_eq', value }))
    if (op === 'between' && filter.values.length === 2) {
      return [
        { ...item, term: 'ge', value: filter.values[0] },
        { ...item, term: 'le', value: filter.values[1] }
      ]
    }
    if (['eq', 'not_eq'].includes(op) && filter.values.length === 1)
      return [{ ...item, term: op, value: filter.values[0] }]
    return invalidChart(field.name)
  })
  return items.length ? { logic: 'and', items } : {}
}

export function applyMetricFormats(view: ChartObj, changedFields?: ReadonlySet<Axis>) {
  const metrics = [...(view.yAxis || []), ...(view.yAxisExt || [])]
  if (!metrics.some(field => authoringUnit(field.formatterCfg))) return
  // Gauge and liquid render their value with independent label formatters.
  // Keep the percentage formatter separate from a physical unit such as 元.
  const primary = view.yAxis?.[0]
  const label = view.customAttr?.label
  if (primary?.formatterCfg && label && (!changedFields || changedFields.has(primary))) {
    if (view.type === 'gauge') label.labelFormatter = cloneDeep(primary.formatterCfg)
    if (view.type === 'liquid') label.quotaLabelFormatter = cloneDeep(primary.formatterCfg)
  }
  for (const [axis, fields] of [
    [view.type === 'bar-horizontal' ? view.customStyle.xAxis : view.customStyle.yAxis, view.yAxis],
    [view.customStyle.yAxisExt, view.yAxisExt]
  ] as const) {
    if (
      !axis ||
      !fields?.length ||
      (changedFields && !fields.some(field => changedFields.has(field))) ||
      !fields.every(f => isEqual(f.formatterCfg, fields[0].formatterCfg))
    )
      continue
    const format = cloneDeep(fields[0].formatterCfg)
    // Count values are integers, but an automatic axis can have half-step ticks.
    // Keep precision for ticks only. Labels and tooltips still format the actual count.
    if (
      axis.axisValue?.auto !== false &&
      format?.type === 'value' &&
      format.unit === 1 &&
      format.decimalCount === 0 &&
      fields.every(field => isCountAggregation(field.summary))
    ) {
      format.type = 'auto'
    }
    axis.axisLabelFormatter = format
  }
  const tooltip = view.customAttr.tooltip
  if (!tooltip) return
  const rows = tooltip.seriesTooltipFormatter || []
  const initial = !rows.length
  for (const axisType of ['yAxis', 'yAxisExt'] as const) {
    for (const field of view[axisType] || []) {
      if (!initial && changedFields && !changedFields.has(field)) continue
      const seriesId = field.id + '-' + axisType
      let row = rows.find(item => item.seriesId === seriesId)
      if (!row) {
        const legacy = rows.find(
          item =>
            String(item.id) === String(field.id) &&
            (!item.seriesId || String(item.seriesId) === String(item.id))
        )
        if (legacy && bindEditedTooltipSeries(view, rows, legacy)) row = legacy
      }
      if (row) {
        row.formatterCfg = cloneDeep(field.formatterCfg)
      } else {
        rows.push({
          ...cloneDeep(field),
          summary: field.summary ?? '',
          axisType,
          seriesId,
          show: true
        })
      }
    }
  }
  tooltip.seriesTooltipFormatter = rows
}
