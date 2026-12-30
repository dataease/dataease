import { CHART_TYPE_CONFIGS, getViewConfig } from './chart'
import chartViewManager from '@/views/chart/components/js/panel'
import { getAxisFieldError, getAxisLimit } from '@/views/chart/components/js/panel/common/axis'

interface ChartTypeEvents {
  typeChanged(): void
  axisRemoved(axis: AxisType, fields: ChartViewField[]): void
  drillReset(): void
  fieldsRemoved(count: number): void
}

// The palette can include charts registered by installed extensions.
export function editableChartTypes() {
  return CHART_TYPE_CONFIGS.filter(group => group.display !== 'hidden').flatMap(group =>
    group.details.map(chart => chart.value)
  )
}

export function changeEditorChartType(
  component: { innerType?: string; metricBoardImages?: Record<string, string> },
  chart: ChartObj,
  type: string,
  render: string,
  events?: ChartTypeEvents
) {
  const config = getViewConfig(type)
  if (!config) return false
  if (chart.type !== type) {
    chartViewManager.getChartView(chart.render, chart.type)?.onTypeLeave?.(chart)
    if (chart.type === 'metric-board') delete component.metricBoardImages
  }
  if (config.isPlugin) {
    chart.isPlugin = true
    chart.plugin = { isPlugin: true, staticMap: config.staticMap }
  } else {
    chart.isPlugin = false
    delete chart.plugin
  }
  chart.render = render
  chart.type = type
  events?.typeChanged()
  const renderer = chartViewManager.getChartView(render, type)
  if (renderer) {
    const updated = renderer.setupDefaultOptions(chart, 'type-change')
    if (updated !== chart) Object.assign(chart, updated)
    let removedCount = 0
    for (const [axisName, spec] of Object.entries(renderer.axisConfig)) {
      const axis = axisName as AxisType
      const fields = chart[axis] as Axis[]
      if (!fields?.length) continue
      const removed: Axis[] = []
      const ids = new Set()
      for (let i = 0; i < fields.length; ) {
        const field = fields[i]
        if (getAxisFieldError(field, spec, chart) || (!spec.duplicate && ids.has(field.id))) {
          removed.push(...fields.splice(i, 1))
        } else {
          ids.add(field.id)
          i++
        }
      }
      const limit = getAxisLimit(spec, chart)
      if (limit && fields.length > limit) removed.push(...fields.splice(limit))
      removedCount += removed.length
      if (removed.length) events?.axisRemoved(axis, removed)
    }
    if (!renderer.axis.includes('drill') && chart.drillFields?.length) {
      events?.drillReset()
      const removed = chart.drillFields.splice(0)
      removedCount += removed.length
      events?.axisRemoved('drillFields', removed)
    }
    if (removedCount) events?.fieldsRemoved(removedCount)
  }
  component.innerType = type
  return true
}

export function applyAuthoringChartType(
  component: { innerType?: string; metricBoardImages?: Record<string, string> },
  chart: ChartObj,
  type: string
) {
  if (!editableChartTypes().includes(type)) return false
  return changeEditorChartType(component, chart, type, getViewConfig(type).render)
}
