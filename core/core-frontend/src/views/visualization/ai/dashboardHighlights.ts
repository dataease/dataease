interface Point {
  field?: string | number
  value?: number
  dimensionList?: { id: string }[]
  quotaList?: { id: string }[]
}

// Only describe a unique high point in the visible series. Missing values, duplicate
// labels and mixed series cannot establish a comparison. No result rows leave this view.
export function leadingPoint(view: ChartObj, points?: Point[]) {
  if (
    !['line', 'bar', 'bar-horizontal', 'pie', 'pie-donut'].includes(view.type) ||
    view.xAxis?.length !== 1 ||
    view.yAxis?.length !== 1 ||
    view.xAxisExt?.length ||
    view.yAxisExt?.length ||
    !Array.isArray(points) ||
    points.length < 2
  )
    return
  const dimension = String(view.xAxis[0].id)
  const metric = view.yAxis[0]
  const measure = String(metric.id)
  const labels = new Set<string>()
  let high = -Infinity
  let label = ''
  let total = 0
  let tied = false
  const share = view.type === 'pie' || view.type === 'pie-donut'
  if (share && !['count', 'sum'].includes(metric.summary)) return
  for (const point of points) {
    if (
      point?.dimensionList?.length !== 1 ||
      point.quotaList?.length !== 1 ||
      String(point.dimensionList[0]?.id) !== dimension ||
      String(point.quotaList[0]?.id) !== measure ||
      (typeof point.field !== 'string' && typeof point.field !== 'number') ||
      typeof point.value !== 'number' ||
      !Number.isFinite(point.value) ||
      (share && point.value < 0)
    )
      return
    const name = String(point.field).trim()
    if (!name || name.length > 60 || labels.has(name)) return
    labels.add(name)
    total += point.value
    if (point.value > high) {
      high = point.value
      label = name
      tied = false
    } else if (point.value === high) tied = true
  }
  if (tied) return
  if (!share) return { label, value: high }
  if (total > 0 && Number.isFinite(total)) return { label, value: high, share: high / total }
}
