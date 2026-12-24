import { AbstractChartView, ChartLibraryType, ChartRenderType } from '../../types'
import { useI18n } from '@/hooks/web/useI18n'
import { defaults, defaultTrendCount, newMetric } from '@/custom-component/metric-board/model'

const { t } = useI18n()

export class MetricBoardChartView extends AbstractChartView {
  selectorSpec: EditorSelectorSpec
  properties: EditorProperty[] = [
    'background-overall-component',
    'border-style',
    'title-selector',
    'function-cfg',
    'threshold',
    'linkage',
    'jump-set'
  ]
  propertyInner: EditorPropertyInner = {
    'background-overall-component': ['all'],
    'border-style': ['all'],
    'title-selector': [
      'title',
      'fontSize',
      'color',
      'hPosition',
      'isItalic',
      'isBolder',
      'remarkShow',
      'fontFamily',
      'letterSpace',
      'fontShadow'
    ],
    'function-cfg': ['emptyDataStrategy'],
    threshold: ['lineThreshold']
  }
  axis: AxisType[] = ['xAxis', 'yAxis', 'filter']
  axisConfig: AxisConfig = {
    xAxis: { name: t('chart.dimension'), type: 'd', limit: 1, allowEmpty: true },
    yAxis: { name: t('chart.quota'), type: 'q' }
  }

  constructor() {
    super(ChartRenderType.CUSTOM, ChartLibraryType.METRIC_BOARD, 'metric-board')
  }

  setupDefaultOptions(chart: ChartObj) {
    chart.senior.metricBoard = {
      mode: 'independent',
      trend: {
        enabled: false,
        scope: 'main',
        uids: [],
        resultMode: 'recent',
        resultCount: defaultTrendCount
      }
    }
    // 仅新建时明确未选图，保留历史看板的默认图标
    chart.customAttr.metricBoard = {
      icons: false,
      layout: { metricDivider: true, padding: defaults.layout.padding },
      primary: { padding: 4 },
      sub: { padding: 4 },
      main: { icon: { kind: 'none' } },
      secondary: { icon: { kind: 'none' } }
    }
    chart.yAxis = (chart.yAxis || []).map(newMetric)
    return chart
  }

  onTypeLeave(chart: ChartObj) {
    chart.yAxis.forEach(field => delete field.metricBoard)
    delete chart.senior.metricBoard
    delete chart.customAttr.metricBoard
  }
}
