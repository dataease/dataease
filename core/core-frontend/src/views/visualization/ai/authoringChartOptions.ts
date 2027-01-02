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

export function applyAuthoringLimit(
  view: ChartObj,
  limit: number | undefined,
  title: string,
  newView = false
) {
  if (limit == null) {
    // A native detail pager queries one page at a time. The generic 1,000
    // row preset would silently truncate both the page count and the data
    // available for reconciliation. Keep existing views and scroll lists capped.
    if (
      newView &&
      view.type === 'table-info' &&
      view.customAttr?.basicStyle?.tablePageMode === 'page'
    )
      view.resultMode = 'all'
    return
  }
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

// Keep the same scale contract as AuthoringDisplayUnit and NativeAuthoringChart.
export function storedUnit(name: string) {
  const text = (name || '')
    .trimEnd()
    .replaceAll('（', '(')
    .replaceAll('）', ')')
    .replaceAll('％', '%')
  const match = /(?:\(([^()]{1,32})\)|\[([^[\]]{1,32})\])$/.exec(text)
  return (match?.[1] || match?.[2] || '').trim()
}

// Mirrors AuthoringDisplayUnit.annotated. A chart title or free-form
// instruction is never evidence of a measurement's stored scale.
export function sourceUnit(field: { name: string; description?: string }) {
  const named = storedUnit(field.name)
  if (named || !field.description) return named
  const text = field.description.trim().replaceAll('％', '%')
  const parts = text.replaceAll('，', ',').split(',', 3)
  if (field.name === parts[0]?.trim() && ['百分数', '百分数值', '%'].includes(parts[1]?.trim()))
    return '%'
  const comma = Math.max(text.lastIndexOf('，'), text.lastIndexOf(','))
  let token = text.slice(comma + 1).trim()
  if (token.startsWith('单位'))
    token = token
      .slice(2)
      .trim()
      .replace(/^[为:：]\s*/, '')
  else if (comma >= 0 && field.name !== text.slice(0, comma).trim()) return ''
  return token.length <= 32 && physicalUnits.has(canonicalUnit(splitUnit(token).suffix))
    ? token
    : ''
}

const physicalUnits = new Set(
  '元 美元 日元 欧元 港元 人民币 人 人次 吨 吨次 件 单 户 家 个 米 千米 千克 千瓦时 平方米 公顷 公里 次 座 TEU 标箱 % 个百分点 CNY USD EUR JPY HKD 份 元/人 笔 套 项 人天 元/平方米 公尺 秒 小时 天 车次 个点 度 艘 家次 条 张 微克/立方米 平方公里 ℃ ppm'.split(
    ' '
  )
)

// Same unit under a different label, never a foreign-exchange conversion.
const unitNames = new Map([
  ['美元', 'USD'],
  ['欧元', 'EUR'],
  ['人民币', 'CNY'],
  ['人民币元', 'CNY'],
  ['元', 'CNY'],
  ['日元', 'JPY'],
  ['港元', 'HKD'],
  ['千米', '公里'],
  ['摄氏度', '℃'],
  ['°C', '℃'],
  ['微克每立方米', '微克/立方米'],
  ['μg/m³', '微克/立方米'],
  ['µg/m³', '微克/立方米'],
  ['μg/m3', '微克/立方米'],
  ['µg/m3', '微克/立方米']
])

function canonicalUnit(value: string) {
  return unitNames.get(value) ?? value
}

// Reuse an unambiguous spelling from the same source field. A count, a
// scaled total or a different currency must never change another binding.
export function reportUnitHints(charts: AuthoringChart[]) {
  const hints = new Map<string, string>()
  for (const chart of charts) {
    for (const metric of chart.metrics) {
      if (isCountMetric(metric) || !metric.unit) continue
      const key = chart.datasetId + ':' + metric.fieldId
      const previous = hints.get(key)
      hints.set(key, previous == null || previous === metric.unit ? metric.unit : '')
    }
  }
  return hints
}

export function compactReportUnit(value: string, hint?: string) {
  switch (canonicalUnit(value)) {
    case '℃':
      return '℃'
    case '微克/立方米':
      return 'μg/m³'
    default:
      return hint && canonicalUnit(hint) === canonicalUnit(value) ? hint : value
  }
}

function baseRatio(from: string, to: string) {
  if (!to || canonicalUnit(from) === canonicalUnit(to)) return 1
  if ((from === '千克' && to === '吨') || (from === '米' && ['公里', '千米'].includes(to)))
    return 0.001
  if ((from === '吨' && to === '千克') || (['公里', '千米'].includes(from) && to === '米'))
    return 1000
  return undefined
}

// The native editor rejoins K/M/B and the unit without a space (e.g. KUSD, but MB has no magnitude).
function splitUnit(unit: string) {
  const match =
    /^(万亿|百万|亿|万|千(?!瓦|克|米|焦|伏|安|赫|欧(?!元)|卡|牛|升|帕|分)|[KMB](?=$|[^a-zA-Z]|(?:CNY|USD|EUR|JPY|HKD|TEU)$))(.*)$/.exec(
      unit
    )
  const prefix = match?.[1] || ''
  const factor =
    {
      千: 1000,
      万: 10000,
      百万: 1000000,
      亿: 100000000,
      万亿: 1000000000000,
      K: 1000,
      M: 1000000,
      B: 1000000000
    }[prefix] || 1
  return { factor, suffix: match ? match[2].trimStart() : unit, english: /[KMB]/.test(prefix) }
}

// Low-level AI edits target the same native slots as full chart generation.
// Derive the numerator once after all scale, suffix and language edits.
export function syncStoredScale(field: Axis, format: Axis['formatterCfg']) {
  if (!field || !format) return
  const display = authoringUnit(format)
  const source = splitUnit(sourceUnit(field))
  const target = splitUnit(display)
  const ratio = baseRatio(source.suffix, target.suffix)
  // A magnitude may already be part of the suffix (unit=1). Only apply
  // the portion of the conversion not covered by the native divisor.
  const multiplier = (source.factor * (ratio ?? 1) * (format.unit || 1)) / target.factor
  if (
    display &&
    format.type !== 'percent' &&
    !isCountAggregation(field.summary) &&
    ratio !== undefined &&
    multiplier !== 1
  ) {
    format.sourceUnit = multiplier
  } else {
    delete format.sourceUnit
  }
}

export function unitConversion(source: string, display: string) {
  const target = splitUnit(display)
  const raw = splitUnit(source)
  const exact = display === source
  const native = target.factor <= 1000000000
  const ratio = baseRatio(raw.suffix, target.suffix)
  const multiplier = ratio === undefined ? 1 : raw.factor * ratio
  const scale = native ? multiplier : multiplier / target.factor
  return {
    suffix: exact || !native ? display : target.suffix,
    ...(!exact && scale !== 1 && { sourceUnit: scale }),
    ...(!exact &&
      native &&
      target.factor > 1 && {
        unit: target.factor,
        unitLanguage: target.english ? 'en' : 'ch',
        explicitUnitLanguage: true
      })
  }
}

export function axisFor(field: AuthoringField, dateStyle?: string, metric?: AuthoringMetric) {
  const valueFormat = {
    ...formatterItem,
    ...(metric?.unit && { type: 'value', suffix: metric.unit })
  }
  const stored = !isCountMetric(metric) ? sourceUnit(field) : ''
  const display = metric?.unit || ''
  if (display && display !== '%') {
    const conversion = unitConversion(stored, display)
    Object.assign(valueFormat, conversion)
    const whole = field.deType === 2 && ['sum', 'min', 'max'].includes(metric?.aggregation ?? '')
    if ((isCountMetric(metric) || whole) && !conversion.unit && !conversion.sourceUnit) {
      valueFormat.decimalCount = 0
    }
  }
  const points = field.percentPoints ?? metric?.percentPoints ?? (stored === '%' ? true : undefined)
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
  if (filter.operator === 'latest') return t('latest')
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
    if (op === 'latest') {
      const date = filter.values[0]
      if (field.deType !== 1 || filter.values.length !== 1 || !/^\d{4}-\d{2}-\d{2}$/.test(date))
        return invalidChart(field.name)
      return [{ ...item, term: 'eq', value: date, latestSnapshotDate: { field: field.id, date } }]
    }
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
    if (filter.latestCompleteYear?.length) {
      if (op !== 'eq' || filter.values.length !== 1) invalidChart(field.name)
      const fields = filter.latestCompleteYear.map(id => fieldFor(dataset, id).id)
      return [
        {
          ...item,
          term: op,
          value: filter.values[0],
          latestCompleteYear: { year: filter.values[0], field: field.id, fields }
        }
      ]
    }
    if (['eq', 'not_eq'].includes(op) && filter.values.length === 1)
      return [{ ...item, term: op, value: filter.values[0] }]
    return invalidChart(field.name)
  })
  return items.length ? { logic: 'and', items } : {}
}

const sharedValueLabels = new Set([
  'bar-group',
  'bar-stack',
  'bar-group-stack',
  'bar-stack-horizontal',
  'waterfall'
])

// Labels can have their own rounding and thousands separator. Replace the
// entire scale together so a previous sourceUnit cannot survive a unit reset.
function labelScale(current: Partial<BaseFormatter> | undefined, format: BaseFormatter) {
  const next = cloneDeep(format)
  if (current?.decimalCount != null) next.decimalCount = current.decimalCount
  if (current?.thousandSeparator != null) next.thousandSeparator = current.thousandSeparator
  if (current?.showTotalPercent != null) next.showTotalPercent = current.showTotalPercent
  return next
}

function syncMetricLabels(view: ChartObj, metrics: Axis[], changedFields: ReadonlySet<Axis>) {
  const label = view.customAttr?.label
  if (!label || view.type.startsWith('percentage-')) return
  if (
    metrics.length === 1 &&
    sharedValueLabels.has(view.type) &&
    changedFields.has(metrics[0]) &&
    metrics[0].formatterCfg
  ) {
    label.labelFormatter = labelScale(label.labelFormatter, metrics[0].formatterCfg)
  }
  for (const row of label.seriesLabelFormatter || []) {
    if (!row.id) continue
    const id = String(row.id)
    const seriesId = String(row.seriesId || id)
    // Mix charts can use the same field on both axes. An old unqualified
    // label is safe to update only when its binding is unambiguous.
    const axes = (['yAxis', 'yAxisExt'] as const).filter(axis =>
      seriesId !== id ? seriesId === id + '-' + axis : !row.axisType || row.axisType === axis
    )
    const matches = axes.flatMap(axis =>
      (view[axis] || []).filter(field => String(field.id) === id)
    )
    const field = matches[0]
    if (matches.length === 1 && changedFields.has(field) && field.formatterCfg) {
      row.formatterCfg = labelScale(row.formatterCfg, field.formatterCfg)
    }
  }
}

// The chart editor initializes a series row on selection, while a conversation
// can turn labels on without ever opening the inspector. Initializing the row
// on the proposed draft keeps its scale, precision and colour in the preview.
export function bindMissingSeriesLabels(view: ChartObj) {
  const label = view.customAttr?.label
  const metrics = view.yAxis
  if (
    !label?.show ||
    label.seriesLabelFormatter?.length ||
    !metrics?.length ||
    view.yAxisExt?.length ||
    !['line', 'area', 'bar', 'bar-horizontal'].includes(view.type) ||
    metrics.some(field => !field.id || !field.formatterCfg) ||
    new Set(metrics.map(field => String(field.id))).size !== metrics.length
  )
    return
  label.seriesLabelFormatter = metrics.map(field => ({
    ...cloneDeep(field),
    seriesId: String(field.id),
    axisType: 'yAxis',
    position: label.position,
    color: label.color,
    fontSize: label.fontSize,
    show: true,
    showExtremum: false
  }))
}

export function applyMetricFormats(view: ChartObj, changedFields?: ReadonlySet<Axis>) {
  const metrics = [...(view.yAxis || []), ...(view.yAxisExt || [])]
  if (!metrics.some(field => authoringUnit(field.formatterCfg))) return
  if (changedFields) syncMetricLabels(view, metrics, changedFields)
  bindMissingSeriesLabels(view)
  // Gauge and liquid render their value with independent label formatters.
  // Keep the percentage formatter separate from a physical unit such as 元.
  const primary = view.yAxis?.[0]
  const label = view.customAttr?.label
  if (primary?.formatterCfg && label && (!changedFields || changedFields.has(primary))) {
    if (view.type === 'gauge') label.labelFormatter = cloneDeep(primary.formatterCfg)
    if (view.type === 'liquid') label.quotaLabelFormatter = cloneDeep(primary.formatterCfg)
  }
  for (const [axis, fields] of [
    [
      ['bar-horizontal', 'bar-stack-horizontal'].includes(view.type)
        ? view.customStyle.xAxis
        : view.customStyle.yAxis,
      view.yAxis
    ],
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
    // The automatic scale must adapt after filtering. Keep its domain and
    // allow native count axes to skip ticks between two possible counts.
    if (
      axis.axisValue?.auto !== false &&
      format?.type === 'value' &&
      format.unit === 1 &&
      format.decimalCount === 0 &&
      fields.every(field => isCountAggregation(field.summary))
    ) {
      format.type = 'auto'
      format.wholeCountTicks = true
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
