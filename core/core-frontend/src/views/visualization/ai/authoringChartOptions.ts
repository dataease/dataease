import { cloneDeep, isEqual } from 'lodash-es'
import type {
  AuthoringChart,
  AuthoringDataset,
  AuthoringField,
  AuthoringMetric
} from '@/api/visualization/authoringTypes'
import { formatterItem } from '@/views/chart/components/js/formatter'
import { useI18n } from '@/hooks/web/useI18n'

function invalidChart(title: string): never {
  throw new Error(title + ' – ' + useI18n().t('ai_authoring.invalid_chart'))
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

export function axisFor(field: AuthoringField, dateStyle?: string, metric?: AuthoringMetric) {
  const valueFormat = {
    ...formatterItem,
    ...(metric?.unit && { type: 'value', suffix: metric.unit })
  }
  const scaledUnit = /^(百万|亿|万|千|[KMB](?=$|[^a-zA-Z]))(.*)$/.exec(metric?.unit || '')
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
  const points = field.percentPoints ?? metric?.percentPoints
  if (valueFormat.suffix === '%' && points !== true) {
    Object.assign(valueFormat, {
      type: points === false ? 'percent' : 'auto',
      suffix: ''
    })
  }
  return {
    ...cloneDeep(field),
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

type NativeFilterItem = {
  type: 'item'
  fieldId: string
  subTree: null
  filterTypeTime: 'dateValue'
} & (
  | { filterType: 'enum'; enumValue: string[] }
  | { filterType: 'logic'; term: string; value: string }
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

export function applyMetricFormats(view: ChartObj) {
  const metrics = [...(view.yAxis || []), ...(view.yAxisExt || [])]
  if (!metrics.some(field => authoringUnit(field.formatterCfg))) return
  for (const [axis, fields] of [
    [view.customStyle.yAxis, view.yAxis],
    [view.customStyle.yAxisExt, view.yAxisExt]
  ] as const) {
    if (
      !axis ||
      !fields?.length ||
      !fields.every(f => isEqual(f.formatterCfg, fields[0].formatterCfg))
    )
      continue
    axis.axisLabelFormatter = cloneDeep(fields[0].formatterCfg)
  }
  if (view.customAttr.tooltip) {
    const existing = view.customAttr.tooltip.seriesTooltipFormatter || []
    view.customAttr.tooltip.seriesTooltipFormatter = metrics.map(({ id, formatterCfg }) => ({
      ...existing.find(f => String(f.id) === String(id)),
      id,
      formatterCfg,
      show: existing.find(f => String(f.id) === String(id))?.show ?? true
    })) as typeof existing
  }
}
