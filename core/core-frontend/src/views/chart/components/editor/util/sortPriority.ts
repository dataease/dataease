import chartViewManager from '@/views/chart/components/js/panel'

type PriorityItem = { id: string; name: string }

// One entry per field ID, including fields used on more than one axis.
export function chartSortPriority(chart: ChartObj): PriorityItem[] {
  const renderer = chartViewManager.getChartView(chart.render, chart.type)
  const existing: PriorityItem[] = chart.sortPriority || []
  if (!renderer) return [...existing]
  const bound = new Map<string, string>()
  for (const axis of renderer.axis) {
    if (['filter', 'area', 'extLabel', 'extTooltip', 'xAxisExtRight'].includes(axis)) continue
    const fields: Axis[] = chart[axis === 'drill' ? 'drillFields' : axis] || []
    for (const field of fields) {
      const id = String(field.id)
      if (!bound.has(id)) bound.set(id, field.chartShowName ?? field.name)
    }
  }
  const result: PriorityItem[] = []
  for (const item of existing) {
    const id = String(item.id)
    if (!bound.has(id)) continue
    result.push({ ...item, id, name: bound.get(id) })
    bound.delete(id)
  }
  for (const [id, name] of bound) result.push({ id, name })
  return result
}
