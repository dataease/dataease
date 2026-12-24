import type { AuthoringControl } from '@/api/visualization/authoringTypes'

export interface AuthoringDemoFilter {
  fieldId: string
  fieldName: string
  deType: number
  control: AuthoringControl
  values: string[]
}

// Fabricated categorical values shared by the sample selector and the preview data provider.
export function sampleOptions(fieldName: string, deType: number): string[] {
  if (deType === 1)
    return Array.from({ length: 6 }, (_, i) => '2026-' + String(i + 1).padStart(2, '0') + '-15')
  if (/区域|地区|region|area/i.test(fieldName)) return ['华东', '华南', '华北', '华西']
  if (/渠道|channel/i.test(fieldName)) return ['线上', '门店', '经销']
  if (/客户|customer|client/i.test(fieldName)) return ['客户 A', '客户 B', '客户 C', '客户 D']
  if (/状态|status/i.test(fieldName)) return ['已支付', '已取消', '待支付']
  if (deType === 2 || deType === 3) return ['10', '20', '30', '40']
  return ['A', 'B', 'C', 'D']
}

const seed = (value: string) =>
  Array.from(String(value)).reduce((n, c) => (n * 31 + c.charCodeAt(0)) >>> 0, 7)
const indexOf = (id: string, row: number) => {
  const n = seed(id)
  return Math.floor(row / (1 + (n % 5))) + Math.floor(row / 11) + (n % 7)
}

function dimensionValue(name: string, type: number, id: string, row: number) {
  const options = sampleOptions(name, type)
  return options[indexOf(id, row) % options.length]
}

const normalizedDate = (v: string) =>
  /^\d{11,13}$/.test(v)
    ? new Date(Number(v)).toISOString().slice(0, 10)
    : v.slice(0, 10).replaceAll('/', '-')

function matches(filter: AuthoringDemoFilter, row: number) {
  if (!filter.values.length) return true
  const value = dimensionValue(filter.fieldName, filter.deType, filter.fieldId, row)
  if (filter.control === 'date-range') {
    if (filter.values.length !== 2) return true
    return value >= normalizedDate(filter.values[0]) && value <= normalizedDate(filter.values[1])
  }
  if (filter.control === 'text') return value.toLowerCase().includes(filter.values[0].toLowerCase())
  return filter.values.includes(value)
}

function metricValue(axis: Axis, rows: number[]) {
  const code = (seed(axis.id) % 23) + 1
  const values = rows.map(row => 8 + ((row * 23 + code * 13) % 113))
  if (axis.formatterCfg?.type === 'percent' || axis.formatterCfg?.suffix === '%') {
    const base = values.reduce((n, v) => n + v * 2 + code, 0)
    return base
      ? (values.reduce((n, v) => n + v, 0) / base) * (axis.formatterCfg.suffix === '%' ? 100 : 1)
      : null
  }
  switch (axis.summary) {
    case 'count':
      return rows.length
    case 'count_distinct':
      return new Set(rows.map(r => (r + code) % 21)).size
    case 'min':
      return Math.min(...values)
    case 'max':
      return Math.max(...values)
    case 'avg':
      return values.reduce((n, v) => n + v, 0) / values.length
    default:
      return values.reduce((n, v) => n + v, 0)
  }
}

function dimensionLabel(field: Axis, row: number) {
  const value = dimensionValue(field.name, field.deType, field.id, row)
  if (field.deType !== 1) return value
  switch ((field as Axis & { dateStyle?: string }).dateStyle) {
    case 'y':
      return value.slice(0, 4)
    case 'y_M':
      return value.slice(0, 7)
    case 'y_Q':
      return value.slice(0, 4) + ' Q' + Math.ceil(Number(value.slice(5, 7)) / 3)
    default:
      return value
  }
}

export function demoChartResponse(view: ChartObj, filters: AuthoringDemoFilter[] = []) {
  const dims: Axis[] = [...(view.xAxis || []), ...(view.xAxisExt || [])]
  const left: Axis[] = view.yAxis || []
  const right: Axis[] = view.yAxisExt || []
  const fields = [...dims, ...left, ...right]
  const groups = new Map<string, { labels: string[]; rows: number[] }>()
  for (let row = 0; row < 72; row++) {
    if (!filters.every(f => matches(f, row))) continue
    const labels = dims.map(d => dimensionLabel(d, row))
    const key = JSON.stringify(labels)
    const group = groups.get(key)
    if (group) group.rows.push(row)
    else groups.set(key, { labels, rows: [row] })
  }
  const tableRow: Record<string, string | number | null>[] = []
  const points = (axes: Axis[], group: { labels: string[]; rows: number[] }) =>
    axes.map(axis => {
      const { labels, rows } = group
      const label = view.xAxisExt?.length ? labels[0] : labels.join('\n')
      return {
        field: label,
        name: label,
        category: view.xAxisExt?.length ? labels[labels.length - 1] : axis.name,
        value: metricValue(axis, rows),
        dimensionList: dims.map((d, i) => ({ id: d.id, value: labels[i] })),
        quotaList: [{ id: axis.id }]
      }
    })
  const entries = [...groups.values()].sort((a, b) =>
    (a.labels[0] || '').localeCompare(b.labels[0] || '')
  )
  for (const group of entries) {
    tableRow.push(
      Object.fromEntries([
        ...dims.map((f, i) => [f.dataeaseName, group.labels[i]]),
        ...[...left, ...right].map(f => [f.dataeaseName, metricValue(f, group.rows)])
      ])
    )
  }
  const leftPoints = entries.flatMap(g => points(left, g))
  const rightPoints = entries.flatMap(g => points(right, g))
  const data = {
    fields,
    sourceFields: fields,
    tableRow,
    data: leftPoints,
    series: left.map((field, i) => ({
      name: field.name,
      data: entries.length
        ? [
            metricValue(
              left[i],
              entries.flatMap(g => g.rows)
            )
          ]
        : []
    })),
    left: { fields, tableRow, data: [{ data: leftPoints }] },
    right: { fields, tableRow, data: [{ data: rightPoints }] }
  }
  return { ...view, data, drillFilters: [], totalItems: tableRow.length, totalPage: 1 }
}
