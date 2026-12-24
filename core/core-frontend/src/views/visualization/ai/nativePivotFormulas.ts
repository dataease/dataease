import { cloneDeep, defaultsDeep } from 'lodash-es'
import { DEFAULT_TABLE_TOTAL } from '@/views/chart/components/editor/util/chart'
import type { AuthoringChartFields } from './authoringChartAxes'

export const pivotFormulaPath = '/pivotFormulas'
interface PivotFormula {
  device?: 'desktop' | 'mobile'
  axis: 'row' | 'col'
  total: 'total' | 'subtotal'
  metric: string
  formula: string
}

const totalKey = (total: PivotFormula['total']) =>
  total === 'total' ? 'calcTotals' : 'calcSubTotals'

export function projectPivotFormulas(chart: ChartObj, mobile = false): PivotFormula[] {
  const result: PivotFormula[] = []
  for (const device of mobile && chart.customAttrMobile
    ? (['desktop', 'mobile'] as const)
    : (['desktop'] as const)) {
    const config = (device === 'mobile' ? chart.customAttrMobile : chart.customAttr)?.tableTotal
    for (const axis of ['row', 'col'] as const)
      for (const total of ['total', 'subtotal'] as const) {
        const rows = config?.[axis]?.[totalKey(total)]?.cfg || []
        for (const row of rows) {
          if (row.aggregation !== 'CUSTOM' || !row.originName) continue
          const metric = chart.yAxis?.find(field => field.dataeaseName === row.dataeaseName)
          if (metric)
            result.push({
              ...(device === 'mobile' && { device }),
              axis,
              total,
              metric: String(metric.id),
              formula: row.originName
            })
        }
      }
  }
  return result
}

export function applyPivotFormulas(
  chart: ChartObj,
  raw: unknown,
  source: AuthoringChartFields[string] | undefined,
  mobile: boolean,
  invalid: () => never
) {
  if (
    chart.type !== 'table-pivot' ||
    !Array.isArray(raw) ||
    !raw.length ||
    !source ||
    String(chart.tableId) !== source.datasetId
  )
    return invalid()
  const lookup = new Set(
    source.fields.filter(f => f.groupType === 'q' && String(f.id) !== '-1').map(f => String(f.id))
  )
  if (raw.some(f => f?.device === 'mobile')) {
    if (!mobile) return invalid()
    chart.customAttrMobile ||= cloneDeep(chart.customAttr)
  }
  for (const formula of raw as PivotFormula[]) {
    if (
      !formula ||
      !['row', 'col'].includes(formula.axis) ||
      !['total', 'subtotal'].includes(formula.total) ||
      !lookup.has(formula.metric) ||
      typeof formula.formula !== 'string'
    )
      return invalid()
    if (formula.device && !['mobile', 'desktop'].includes(formula.device)) return invalid()
    const attrs = formula.device === 'mobile' ? chart.customAttrMobile : chart.customAttr
    const config = defaultsDeep(
      cloneDeep(attrs?.tableTotal || {}),
      cloneDeep(DEFAULT_TABLE_TOTAL)
    ) as ChartTableTotalAttr
    const refs = [...formula.formula.matchAll(/\[(-?\d+)\]/g)]
    if (refs.some(m => !lookup.has(m[1]))) return invalid()
    const metrics = chart.yAxis.filter(f => String(f.id) === formula.metric)
    if (metrics.length !== 1) return invalid()
    const selected = metrics[0]
    const group = config[formula.axis][totalKey(formula.total)]
    // The native table panel creates one total config per Y-axis metric, keyed by dataeaseName.
    // Preserve formatting and sorting on existing configs and initialize missing historical configs.
    const byName = new Map((group.cfg || []).map(row => [row.dataeaseName, row]))
    group.cfg = chart.yAxis.map(
      f =>
        byName.get(f.dataeaseName) ||
        ({
          dataeaseName: f.dataeaseName,
          aggregation: 'SUM',
          label: f.chartShowName ?? f.name
        } as CalcTotalCfg)
    )
    const row = group.cfg.find(r => r.dataeaseName === selected.dataeaseName)
    if (!row) return invalid()
    Object.assign(row, {
      aggregation: 'CUSTOM',
      originName: formula.formula,
      extField: 2,
      chartId: chart.id,
      datasetGroupId: chart.tableId,
      lastSyncTime: null,
      columnIndex: source.fields.length,
      deExtractType: row.deType
    })
    attrs.tableTotal = config
  }
}

export function pivotFormulaDifferences(chart: ChartObj, raw: unknown) {
  if (!Array.isArray(raw)) return []
  return (raw as PivotFormula[]).map(({ axis, total, metric, device }) => {
    const key = device === 'mobile' ? 'customAttrMobile' : 'customAttr'
    const attrs = chart[key] || chart.customAttr
    const field = chart.yAxis?.find(f => String(f.id) === metric)
    const row = attrs?.tableTotal?.[axis]?.[totalKey(total)]?.cfg?.find(
      r => r.dataeaseName === field?.dataeaseName
    )
    let formula = row?.aggregation === 'CUSTOM' ? row.originName : row?.aggregation || 'SUM'
    for (const f of chart.yAxis || [])
      formula = formula?.replaceAll('[' + f.id + ']', '[' + f.name + ']')
    return {
      path:
        '/' +
        key +
        '/tableTotal/' +
        axis +
        '/' +
        totalKey(total) +
        '/' +
        (field?.chartShowName || field?.name || metric),
      value: formula
    }
  })
}
