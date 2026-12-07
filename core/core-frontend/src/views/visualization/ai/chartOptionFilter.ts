import chartViewManager from '@/views/chart/components/js/panel'

// These selectors are the container panels used by ChartStyle and Senior.
// Several selectors can expose the same persisted group (e.g. the two Y-axis controls).
const panels: Record<string, EditorProperty[]> = {
  'customStyle/text': ['title-selector', 'text-selector'],
  'customStyle/legend': ['legend-selector'],
  'customStyle/xAxis': ['x-axis-selector'],
  'customStyle/yAxis': ['y-axis-selector', 'dual-y-axis-selector'],
  'customStyle/yAxisExt': ['dual-y-axis-selector'],
  'customStyle/misc': ['misc-style-selector'],
  'customAttr/tableCell': ['table-cell-selector'],
  'customAttr/tableHeader': ['table-header-selector'],
  'customAttr/tableTotal': ['table-total-selector'],
  'customAttr/indicator': ['indicator-value-selector'],
  'customAttr/indicatorName': ['indicator-name-selector'],
  'customAttr/label': ['label-selector'],
  'customAttr/tooltip': ['tooltip-selector'],
  'customAttr/centerContent': ['center-content-selector'],
  'customAttr/quadrant': ['quadrant-selector'],
  'customAttr/misc': ['misc-selector', 'flow-map-line-selector', 'flow-map-point-selector'],
  'senior/functionCfg': ['function-cfg'],
  'senior/threshold': ['threshold'],
  'senior/scrollCfg': ['scroll-cfg'],
  'senior/bubbleCfg': ['bubble-animate'],
  'senior/areaMapping': ['map-mapping'],
  'senior/useGlobalAreaMapping': ['map-mapping'],
  'senior/assistLineCfg': ['assist-line']
}

export function makeChartOptionFilter(chart: ChartObj) {
  const renderer = chartViewManager.getChartView(chart.render, chart.type)
  return (path: string) => {
    if (!renderer) return true
    const [, group, section, property] = path.split('/')
    if (group === 'customAttr' && section === 'map')
      return property !== 'level' && renderer.axis.includes('area')
    const selectors = panels[group + '/' + section]
    if (selectors && !selectors.some(name => renderer.properties.includes(name))) return false
    if (group === 'senior' && section === 'threshold' && property?.endsWith('Threshold')) {
      const options = renderer.propertyInner?.threshold
      if (options?.length) return options.includes(property)
    }
    return true
  }
}
