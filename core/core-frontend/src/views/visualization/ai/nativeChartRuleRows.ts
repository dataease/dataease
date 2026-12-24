import { cloneDeep } from 'lodash-es'

// These are the field selectors used by the native threshold and assist line dialogs.
function thresholdFields(chart: ChartObj, line: boolean): ChartViewField[] {
  const {
    xAxis = [],
    xAxisExt = [],
    yAxis = [],
    yAxisExt = [],
    extColor = [],
    extBubble = []
  } = chart
  if (line) {
    if (chart.type === 'symbolic-map') return extBubble
    if (chart.type === 'progress-bar') return yAxisExt
    if (['bar-range', 'bidirectional-bar'].includes(chart.type)) return [...yAxis, ...yAxisExt]
    return yAxis
  }
  if (chart.type === 'table-info') return xAxis
  if (chart.type === 'table-pivot') return [...xAxis, ...xAxisExt, ...yAxis]
  if (chart.type === 't-heatmap') return [...xAxis, ...xAxisExt, ...extColor]
  return [...xAxis, ...yAxis]
}

export function nativeChartRuleRow(
  chart: ChartObj,
  path: string,
  row: Record<string, unknown>,
  invalid: () => never
): Record<string, unknown> {
  const result = cloneDeep(row)
  if (path === '/senior/assistLineCfg/assistLine') {
    const right = row.yAxisType === 'right'
    if (right && !chart.type.includes('chart-mix')) return invalid()
    const fields = (right ? chart.yAxisExt : chart.yAxis) || []
    const resolve = (id: unknown) =>
      fields.find(f => f.id !== '-1' && f.summary !== '' && String(f.id) === id) || invalid()
    if (row.field === '1') {
      if (
        chart.type.includes('percentage-bar') ||
        (chart.type === 'box-plot' && row.summary === 'last_item')
      )
        return invalid()
      result.curField = cloneDeep(resolve(row.fieldId))
    }
    if (row.boundFieldId) resolve(row.boundFieldId)
    return result
  }
  const match =
    /^\/senior\/threshold\/(tableThreshold|lineThreshold)(?:\/(\d+)\/conditions)?$/.exec(path)
  if (!match) return result
  const line = match[1] === 'lineThreshold'
  const fields = thresholdFields(chart, line)
  const resolve = (id: unknown) => fields.find(f => String(f.id) === id) || invalid()
  const group =
    match[2] === undefined
      ? undefined
      : chart.senior?.threshold?.[line ? 'lineThreshold' : 'tableThreshold']?.[Number(match[2])]
  const source = resolve(group ? group.fieldId : row.fieldId)
  function condition(item: Record<string, unknown>) {
    const configured = cloneDeep(item)
    if (!line && chart.type !== 'picture-group') {
      configured.target ??= 'self'
      for (const key of ['dynamicField', 'dynamicMinField', 'dynamicMaxField']) {
        configured[key] ??= { summary: 'value' }
      }
      if (chart.type === 'table-pivot') configured.applyTo ??= ['detail', 'subtotal', 'total']
    }
    if (item.target === 'custom') {
      if (chart.type === 't-heatmap') return invalid()
      resolve(item.targetFieldId)
    }
    if (chart.type === 'picture-group' && !item.url) return invalid()
    const term = String(item.term)
    if (['like', 'not like'].includes(term) && ![0, 5].includes(source.deType)) return invalid()
    if (
      item.type !== 'dynamic' &&
      [2, 3, 4].includes(source.deType) &&
      !['null', 'not_null', 'default', 'between'].includes(term) &&
      (String(item.value).trim() === '' || !Number.isFinite(Number(item.value)))
    )
      return invalid()
    if (item.type === 'dynamic') {
      if (line || chart.type === 'picture-group') return invalid()
      const keys =
        item.term === 'between' ? ['dynamicMinField', 'dynamicMaxField'] : ['dynamicField']
      const numeric = (type: number) => type === 2 || type === 3
      for (const key of keys) {
        const ref = item[key] as { fieldId?: string; summary?: string }
        const actual = resolve(ref?.fieldId)
        const type = actual.deType
        if (type !== source.deType && !(numeric(type) && numeric(source.deType))) return invalid()
        if (
          ([0, 5].includes(type) && ref.summary !== 'value') ||
          (type === 1 && ref.summary === 'avg')
        )
          return invalid()
        configured[key] = { ...ref, field: cloneDeep(actual) }
      }
    }
    return configured
  }
  if (group) return condition(row)
  if (!Array.isArray(row.conditions)) return invalid()
  return { ...result, field: cloneDeep(source), conditions: row.conditions.map(condition) }
}
