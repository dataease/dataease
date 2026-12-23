import { configureMixSeries, formatMixSeriesLegend, createMixSeriesTooltip } from './mix-series'
import { resolveMixTooltipCategory, updateMixTooltipCrosshair } from './tooltip-category'
import { createOrderedMixPathMark } from './path-order'
import { G2ChartView, G2DrawOptions } from '../../../types/impl/g2'
import {
  flow,
  handleBreakLineMultiDimension,
  handleSetZeroMultiDimension,
  handleSetZeroSingleDimension,
  hexColorToRGBA,
  parseJson
} from '@/views/chart/components/js/util'
import { cloneDeep, defaultsDeep, isEmpty, merge } from 'lodash-es'
import { valueFormatter } from '@/views/chart/components/js/formatter'
import { useI18n } from '@/hooks/web/useI18n'
import { Chart as G2Chart, extend, G2Spec, Runtime, stdlib } from '@antv/g2'
import {
  DEFAULT_BASIC_STYLE,
  DEFAULT_YAXIS_STYLE
} from '@/views/chart/components/editor/util/chart'
import {
  ASSIST_LINE_STYLE,
  getG2Renderer,
  getTooltipCrosshairsStyle,
  handleChartDashboardHidden,
  setGradientColor,
  toLinearGradient,
  TOOLTIP_ITEM_TPL,
  TOOLTIP_TITLE_TPL
} from '../../../common/common_antv'
import {
  CHART_MIX_EDITOR_PROPERTY,
  syncMixAxisType,
  setupMixAxisDefaults,
  CHART_MIX_EDITOR_PROPERTY_INNER,
  configMixCustomLegend,
  createResponsiveMixLegendCategory,
  createResponsiveMixSpaceFlex,
  createMixElementHighlight,
  filterValidMixTooltipItems,
  getAssistLineAxisIndex,
  getMixAssistLineOptions,
  configMixLabel,
  configMixAxisAlignment,
  configMixLineArea,
  getMixColumnWidthOptions
} from './common'
import G2TooltipCarousel from '@/views/chart/components/js/G2TooltipCarousel'
import {
  bindPlotBackgroundClick,
  createTooltipWrapper,
  getBackgroundInteractionState,
  getMixTooltipGroupIndex,
  getMixTooltipGroupName,
  renderGroupedTooltipItems,
  tooltipCss,
  tooltipMaxHeight
} from '@/views/chart/components/js/panel/charts/g2/bar/barUtil'

const { t } = useI18n()

const stackMixLibrary = stdlib() as Record<string, any>
stackMixLibrary['mark.line'] = createOrderedMixPathMark(stackMixLibrary['mark.line'])
stackMixLibrary['mark.area'] = createOrderedMixPathMark(stackMixLibrary['mark.area'])
stackMixLibrary['interaction.elementHighlight'] = createMixElementHighlight(
  stackMixLibrary['interaction.elementHighlight']
)
const stackMixLegendCategory = stackMixLibrary['component.legendCategory']
const responsiveStackMixLegendCategory = createResponsiveMixLegendCategory(stackMixLegendCategory)
const findLegendNavigator = node => {
  if (
    typeof node?.getContainer === 'function' &&
    typeof node?.goTo === 'function' &&
    typeof node?.totalPages === 'number'
  ) {
    return node
  }
  for (const child of node?.children || []) {
    const navigator = findLegendNavigator(child)
    if (navigator) {
      return navigator
    }
  }
}

const placeLegendNavigatorBelow = (layout, controllerSpacing: number) => {
  const navigator = findLegendNavigator(layout)
  if (!navigator || navigator.totalPages < 2) {
    return
  }
  const playWindow = navigator.getContainer()
  const contentGroup = playWindow?.parentNode
  const controller = navigator.querySelector?.('.navigator-controller')
  const page = playWindow?.children?.[0]
  if (!contentGroup || !controller || !page) {
    return
  }
  const pageBBox = page.getBBox()
  const controllerBBox = controller.getBBox()
  const contentOffset = 55 / 2
  // G2 默认把分页器放在右侧，这里将图例项和分页器作为一个整体居中并上下排列
  contentGroup.setLocalPosition(contentOffset, 0)
  controller.setLocalPosition(
    contentOffset + Math.max(0, (pageBBox.width - controllerBBox.width) / 2),
    pageBBox.height + controllerSpacing + controllerBBox.height / 2
  )
}

const fixedOrientLegendCategory = options => {
  const { dataeaseOrientation, dataeaseNavBelow, ...rest } = options
  if (!['horizontal', 'vertical'].includes(dataeaseOrientation)) {
    return responsiveStackMixLegendCategory(rest)
  }
  const positionVertical = rest.position === 'left' || rest.position === 'right'
  const directionMismatch = positionVertical !== (dataeaseOrientation === 'vertical')
  const legendOptions = directionMismatch
    ? { ...rest, length: rest.length ?? stackMixLegendCategory.props.defaultSize }
    : rest
  const legendCategory = dataeaseNavBelow
    ? stackMixLegendCategory
    : responsiveStackMixLegendCategory
  const renderLegend = legendCategory({
    ...legendOptions,
    style: {
      ...rest.style,
      orientation: dataeaseOrientation
    }
  })
  if (!dataeaseNavBelow) {
    return renderLegend
  }
  return context => {
    const layout = renderLegend(context)
    placeLegendNavigatorBelow(layout, Number(rest.navControllerSpacing) || 12)
    return layout
  }
}
fixedOrientLegendCategory.props = stackMixLegendCategory.props
stackMixLibrary['component.legendCategory'] = fixedOrientLegendCategory
stackMixLibrary['composition.spaceFlex'] = createResponsiveMixSpaceFlex(
  stackMixLibrary['composition.spaceFlex']
)
const StackMixG2Chart = extend(Runtime, stackMixLibrary) as typeof G2Chart

/**
 * 柱线混合图
 */
export class StackLineMix extends G2ChartView {
  // 用户添加值轴字段时复用原左右轴联动，初始化仍由本图表默认值处理
  onAxisChange = syncMixAxisType

  legendCapabilities: LegendCapabilities = {
    orient: true,
    type: 'category',
    source: 'custom'
  }
  properties: EditorProperty[] = CHART_MIX_EDITOR_PROPERTY
  propertyInner: EditorPropertyInner = {
    ...CHART_MIX_EDITOR_PROPERTY_INNER,
    'legend-selector': ['icon', 'orient', 'fontSize', 'color', 'hPosition', 'vPosition'],
    'label-selector': ['seriesLabelVPosition', 'seriesLabelFormatter'],
    'tooltip-selector': [
      'fontSize',
      'color',
      'backgroundColor',
      'show',
      'seriesTooltipFormatter',
      'carousel'
    ]
  }

  axis: AxisType[] = [
    'xAxis',
    'yAxis',
    'drill',
    'filter',
    'extLabel',
    'extTooltip',
    'xAxisExtRight',
    'yAxisExt',
    'extStack'
  ]

  axisConfig: AxisConfig = {
    xAxis: {
      name: `${t('chart.drag_block_type_axis')} / ${t('chart.dimension')}`,
      type: 'd'
    },
    extStack: {
      name: `${t('chart.stack_item')} / ${t('chart.dimension')}`,
      type: 'd',
      limit: 1,
      allowEmpty: true
    },
    yAxis: {
      name: `${t('chart.drag_block_value_axis_left')} / ${t('chart.column_quota')}`,
      limit: 1,
      type: 'q'
    },
    extBubble: {
      //用这个字段存放右轴分类
      name: `${t('chart.drag_block_type_axis_right')} / ${t('chart.dimension')}`,
      limit: 1,
      type: 'd',
      allowEmpty: true
    },
    yAxisExt: {
      name: `${t('chart.drag_block_value_axis_right')} / ${t('chart.line_quota')}`,
      limit: 1,
      type: 'q',
      allowEmpty: true
    }
  }

  protected getLeftType(): string {
    return 'column'
  }
  protected getRightType(): string {
    return 'line'
  }

  async drawChart(drawOptions: G2DrawOptions<G2Chart>): Promise<G2Chart> {
    const { chart, action, container } = drawOptions
    chart.container = container
    if (!chart.data?.left?.data?.length && !chart.data?.right?.data?.length) {
      return
    }
    const [left] = cloneDeep(chart.data?.left?.data)
    const [right] = cloneDeep(chart.data?.right?.data)
    const leftData = left?.data || []
    const rightData = right?.data || []
    // options
    const initOptions: G2Spec = {
      type: 'spaceFlex',
      ratio: [1],
      direction: 'col',
      autoFit: true,
      children: [
        {
          type: 'view',
          key: 'chart',
          legend: false,
          children: [
            {
              type: 'interval',
              state: getBackgroundInteractionState(chart),
              data: {
                type: 'inline',
                value: leftData,
                transform: [
                  {
                    type: 'map',
                    callback: d => ({ ...d, left: true })
                  }
                ]
              },
              encode: {
                x: 'field',
                y: 'value',
                color: 'category'
              },
              axis: {
                y: {
                  position: 'left'
                }
              },
              scale: {
                y: {
                  key: 'left',
                  nice: true
                }
              },
              // 堆叠柱与普通堆叠保持同向层级，避免 tooltip 顺序和视觉层级相反
              transform: [{ type: 'stackY', reverse: true }]
            },
            {
              type: 'line',
              state: getBackgroundInteractionState(),
              data: rightData,
              encode: {
                x: 'field',
                y: 'value',
                series: 'category',
                color: 'category'
              },
              scale: {
                y: {
                  key: 'right',
                  nice: true,
                  independent: true
                }
              },
              axis: {
                y: {
                  position: 'right'
                }
              },
              style: {
                connect: false
              }
            },
            {
              type: 'point',
              state: getBackgroundInteractionState(),
              data: rightData,
              encode: {
                x: 'field',
                y: 'value',
                color: 'category'
              },
              scale: {
                y: {
                  key: 'right',
                  nice: true,
                  independent: true
                }
              },
              axis: {
                y: false
              },
              style: {
                stroke: 'white'
              },
              tooltip: false
            }
          ]
        }
      ],
      interaction: {
        elementHighlight: {
          background: true,
          region: true
        },
        // 鼠标点击按 X 维度选中整组堆叠柱，并自动取消上一维度
        elementSelectByX: {
          background: true,
          single: true
        }
      }
    }
    // 注入公共渲染器配置以响应 SVG 渲染开关
    const newChart = new StackMixG2Chart({ container, ...getG2Renderer() })
    const options = this.setupOptions(chart, initOptions, {
      chartObj: newChart,
      leftData,
      rightData
    })

    newChart.on('point:click', action)
    newChart.on('interval:click', action)
    bindPlotBackgroundClick(newChart, { markTypes: ['interval', 'point'] })
    handleChartDashboardHidden(chart, options)
    newChart.options(options)
    new G2TooltipCarousel(newChart, chart, [...leftData, ...rightData]).start()
    return newChart
  }

  protected configBasicStyle(chart: Chart, options: G2Spec, context: Record<string, any>): G2Spec {
    const { basicStyle } = parseJson(chart.customAttr)
    const leftCat = []
    const { extStack, extBubble, yAxis, yAxisExt } = chart
    const [intervalMark, lineMark, pointMark] = options.children[0].children
    if (!extStack?.length) {
      leftCat.push(yAxis[0]?.chartShowName ?? yAxis[0]?.name)
    } else {
      const { leftData } = context
      leftData.forEach(d => d.category && !leftCat.includes(d.category) && leftCat.push(d.category))
    }
    const leftColorMap = leftCat.reduce((acc, cur, index) => {
      acc[cur] = hexColorToRGBA(
        basicStyle.colors[index % basicStyle.colors.length],
        basicStyle.alpha
      )
      return acc
    }, {})
    if (basicStyle.seriesColor?.length) {
      if (!extStack?.length) {
        const ySeries = basicStyle.seriesColor.find(s => s.id === yAxis[0]?.id)
        if (ySeries) {
          leftColorMap[yAxis[0]?.chartShowName ?? yAxis[0]?.name] = hexColorToRGBA(
            ySeries.color,
            basicStyle.alpha
          )
        }
      } else {
        basicStyle.seriesColor.forEach(s => {
          if (leftColorMap[s.id]) {
            leftColorMap[s.id] = hexColorToRGBA(s.color, basicStyle.alpha)
          }
        })
      }
    }
    const leftRelations = []
    Object.entries(leftColorMap).forEach(([key, value]) => {
      if (basicStyle.gradient) {
        value = setGradientColor(value as string, true, 270)
      }
      leftRelations.push([key, value])
    })
    const leftRange = basicStyle.colors.map(c => {
      const color = hexColorToRGBA(c, basicStyle.alpha)
      if (basicStyle.gradient) {
        return setGradientColor(color, true, 270)
      }
      return color
    })
    const leftColorScale = {
      scale: {
        color: {
          key: 'color',
          type: 'ordinal',
          independent: true,
          // 固定左轴堆叠柱 color domain，保证图例、颜色和堆叠层级使用同一顺序
          domain: leftCat,
          range: leftRange,
          relations: leftRelations
        }
      }
    }
    merge(intervalMark, leftColorScale)
    const rightCat = []
    if (!extBubble?.length) {
      yAxisExt.length && rightCat.push(yAxisExt[0]?.chartShowName ?? yAxisExt[0]?.name)
    } else {
      const { rightData } = context
      rightData.forEach(
        d => d.category && !rightCat.includes(d.category) && rightCat.push(d.category)
      )
    }
    const rightColorMap = rightCat.reduce((acc, cur, index) => {
      acc[cur] = hexColorToRGBA(
        basicStyle.subColors[index % basicStyle.subColors.length],
        basicStyle.subAlpha
      )
      return acc
    }, {})
    if (basicStyle.subSeriesColor?.length) {
      if (!extBubble?.length) {
        const yExtSeries = basicStyle.subSeriesColor.find(s => s.id === yAxisExt[0]?.id)
        if (yExtSeries) {
          rightColorMap[yAxisExt[0]?.chartShowName ?? yAxisExt[0]?.name] = hexColorToRGBA(
            yExtSeries.color,
            basicStyle.subAlpha
          )
        }
      } else {
        basicStyle.subSeriesColor.forEach(s => {
          if (rightColorMap[s.id]) {
            rightColorMap[s.id] = hexColorToRGBA(s.color, basicStyle.subAlpha)
          }
        })
      }
    }
    const rightRelations = []
    Object.entries(rightColorMap).forEach(entry => {
      rightRelations.push(entry)
    })
    const rightRange = basicStyle.subColors.map(c => hexColorToRGBA(c, basicStyle.subAlpha))
    const rightColorScale = {
      scale: {
        color: {
          type: 'ordinal',
          independent: true,
          domain: rightCat,
          range: rightRange,
          relations: rightRelations
        }
      }
    }
    merge(lineMark, rightColorScale)
    merge(pointMark, rightColorScale)
    merge(
      intervalMark,
      getMixColumnWidthOptions(basicStyle.columnWidthRatio, intervalMark.transform)
    )
    if (basicStyle.radiusColumnBar === 'roundAngle') {
      merge(intervalMark, {
        style: {
          radius: 20
        }
      })
    }
    if (basicStyle.radiusColumnBar === 'topRoundAngle') {
      merge(intervalMark, {
        style: {
          radiusTopLeft: 20,
          radiusTopRight: 20
        }
      })
    }
    merge(lineMark, {
      style: {
        lineWidth: basicStyle.lineWidth
      },
      encode: {
        shape: basicStyle.lineSmooth ? 'smooth' : 'line'
      }
    })
    merge(pointMark, {
      encode: {
        shape: basicStyle.lineSymbol,
        size: basicStyle.lineSymbolSize ? basicStyle.lineSymbolSize : 0.01
      },
      style: {
        opacity: basicStyle.lineSymbolSize === 0 ? 0 : 1,
        fillOpacity: basicStyle.lineSymbolSize === 0 ? 0 : 1,
        strokeOpacity: basicStyle.lineSymbolSize === 0 ? 0 : 1,
        lineWidth: basicStyle.lineSymbolSize === 0 ? 0 : 1
      }
    })
    return options
  }

  protected configLegend(chart: Chart, options: G2Spec): G2Spec {
    const [intervalMark, lineMark, pointMark] = options.children[0].children
    const leftRelations = intervalMark.scale.color.relations
    const rightRelations = lineMark.scale.color.relations
    const result = configMixCustomLegend(chart, options, leftRelations, rightRelations, {
      supportOrient: true
    })
    const series = configureMixSeries([
      { axis: 'left', marks: [intervalMark], relations: leftRelations },
      { axis: 'right', marks: [lineMark, pointMark], relations: rightRelations }
    ])
    const legendMark = result.children.find(child => child.key === 'legend')
    if (legendMark) {
      legendMark.scale.color = { ...series.scale }
      formatMixSeriesLegend(legendMark, series.names)
    }
    return result
  }

  protected configLabel(chart: Chart, options: G2Spec): G2Spec {
    const [intervalMark, _, pointMark] = options.children.find(c => c.key === 'chart').children
    configMixLabel(chart, intervalMark, pointMark)
    return options
  }

  protected configTooltip(chart: Chart, options: G2Spec, context: Record<string, any>): G2Spec {
    const { tooltip } = parseJson(chart.customAttr)
    const [intervalMark, lineMark] = options.children.find(c => c.key === 'chart').children
    if (!tooltip.show) {
      defaultsDeep(intervalMark, { tooltip: false })
      defaultsDeep(lineMark, { tooltip: false })
      return options
    }
    const chartObj = context.chartObj as G2Chart
    const formatterMap = (tooltip.seriesTooltipFormatter || []).reduce((pre, next) => {
      pre[next.id] = next
      return pre
    }, {}) as Record<string, SeriesFormatter>
    const sourceTooltipItems = [
      ...(context.leftData || []).map(item => ({ ...item, left: true })),
      ...(context.rightData || [])
    ]
    const quotaIdOf = item => item?.quotaList?.[0]?.id
    const { yAxis } = chart
    const seriesTooltip = createMixSeriesTooltip(
      chart,
      chartObj,
      intervalMark.scale.color.relations
    )
    const tooltipOptions: G2Spec = {
      tooltip: d => d,
      interaction: {
        ...options.interaction,
        tooltip: {
          crosshairsLineDash: [4, 4],
          ...getTooltipCrosshairsStyle(chart),
          mount: createTooltipWrapper(chart),
          css: tooltipCss(tooltip),
          enterable: true,
          marker: false,
          render: (event, { title, items }) => {
            const view = chartObj.getContext().views.find(v => v.key === 'chart')
            const resolved = resolveMixTooltipCategory(
              event,
              view,
              title,
              items,
              sourceTooltipItems
            )
            const titleHtml = TOOLTIP_TITLE_TPL.replace('{title}', resolved.title)
            items = resolved.items
            if (tooltip.seriesTooltipFormatter?.length) {
              items = items.filter(item => formatterMap[quotaIdOf(item)]?.show !== false)
            }
            items = filterValidMixTooltipItems(items).filter(seriesTooltip.visible)
            updateMixTooltipCrosshair(chartObj, view, items)
            const result = []
            items.forEach(item => {
              const formatterCfg =
                formatterMap[quotaIdOf(item)]?.formatterCfg ??
                yAxis[0].formatterCfg ??
                tooltip.tooltipFormatter
              const value = valueFormatter(item.value, formatterCfg)
              const name = item.category
              const seriesKey = seriesTooltip.keyOf(item)
              const color = seriesTooltip.color(item)
              // 记录 tooltip 项所属维度分组，供后续分组标题和排序使用
              result.push({
                value,
                color,
                name,
                seriesKey,
                groupName: getMixTooltipGroupName(chart, item),
                groupIndex: getMixTooltipGroupIndex(chart, item)
              })
            })
            // 混合图 tooltip 先按维度分组，再按图例系列顺序排列
            result.sort(seriesTooltip.compare)
            const itemsHtml = renderGroupedTooltipItems(
              result,
              item => item.groupName,
              item => {
                const marker = toLinearGradient(item.color)
                const label = item.name
                const value = item.value
                return TOOLTIP_ITEM_TPL.replace('{marker}', marker)
                  .replace('{label}', label)
                  .replace('{value}', value)
              }
            )
            const listHtml = `<ul class="g2-tooltip-list" style="${tooltipMaxHeight(
              chart
            )}margin: 0px; list-style-type: none; padding: 0px;">${itemsHtml}</ul>`
            return `${titleHtml}${listHtml}`
          }
        }
      }
    }
    defaultsDeep(lineMark, tooltipOptions)
    defaultsDeep(intervalMark, { tooltip: d => d })
    return options
  }

  protected configXAxis(chart: Chart, options: G2Spec, context: Record<string, any>): G2Spec {
    const { xAxis } = parseJson(chart.customStyle)
    const view = options.children.find(c => c.key === 'chart')
    // 固定 x 轴顺序
    const { leftData: xAxisData } = context
    const xAxisSort = xAxisData.map(d => d.field)
    defaultsDeep(view, {
      scale: {
        x: {
          compare: (a, b) => {
            return xAxisSort.indexOf(a) - xAxisSort.indexOf(b)
          }
        }
      }
    })
    if (!xAxis.show) {
      const axisHide = {
        axis: {
          x: false
        }
      }
      defaultsDeep(view, axisHide)
      return options
    }
    let lineLineDash = [0, 0]
    if (xAxis.axisLine.lineStyle.style === 'dashed') {
      lineLineDash = [10, 8]
    }
    if (xAxis.axisLine.lineStyle.style === 'dotted') {
      lineLineDash = [1, 2]
    }
    let gridLineDash = [0, 0]
    if (xAxis.splitLine.lineStyle.style === 'dashed') {
      gridLineDash = [10, 8]
    }
    if (xAxis.splitLine.lineStyle.style === 'dotted') {
      gridLineDash = [1, 2]
    }
    const axisStyle = {
      axis: {
        x: {
          position: xAxis.position,
          title: xAxis.nameShow === false || isEmpty(xAxis.name) ? false : xAxis.name,
          titleFontSize: xAxis.fontSize,
          titleFill: xAxis.color,
          ...this.getAxisLineStyle(chart, xAxis),
          lineLineDash,
          label: xAxis.axisLabel.show,
          labelOpacity: 1,
          labelFill: xAxis.axisLabel.color,
          labelFillOpacity: 1,
          labelFontSize: xAxis.axisLabel.fontSize,
          grid: xAxis.splitLine.show,
          gridStroke: xAxis.splitLine.lineStyle.color,
          gridStrokeOpacity: 1,
          gridLineWidth: xAxis.splitLine.lineStyle.width,
          gridLineDash,
          ...this.getAxisLabelStyle(xAxis)
        }
      }
    }
    defaultsDeep(view, axisStyle)
    return options
  }

  protected configYAxis(chart: Chart, options: G2Spec): G2Spec {
    const { xAxis, yAxis, yAxisExt } = parseJson(chart.customStyle)
    const view = options.children.find(c => c.key === 'chart')
    const [intervalMark, lineMark, pointMark] = view.children
    const overlapGridFilter = this.getOverlapGridFilter(xAxis)
    // 双 Y 轴保留各自 showTick，禁止再用 axisLine.show 二次覆盖
    const yAxisOption = {
      ...this.getAxis(chart, yAxis),
      ...overlapGridFilter
    }
    const yAxisExtOption = {
      ...this.getAxis(chart, yAxisExt),
      ...overlapGridFilter
    }
    merge(intervalMark, {
      axis: {
        y: {
          ...yAxisOption,
          position: 'left'
        }
      }
    })
    merge(lineMark, {
      axis: {
        y: {
          ...yAxisExtOption,
          position: 'right'
        }
      }
    })
    if (yAxis.axisValue.auto === false) {
      const n = Math.max(2, yAxis.axisValue.splitCount)
      intervalMark.scale.y = {
        key: 'left',
        nice: false,
        clamp: true,
        independent: true,
        domain: [yAxis.axisValue.min, yAxis.axisValue.max]
      }
      merge(intervalMark, {
        axis: {
          y: {
            tickCount: n,
            tickMethod: (min, max, count) => {
              const step = (max - min) / (count - 1)
              const ticks = []
              for (let i = 0; i < count; i++) {
                ticks.push(min + i * step)
              }
              return ticks
            }
          }
        }
      })
    }
    if (yAxisExt.axisValue.auto === false) {
      const n = Math.max(2, yAxisExt.axisValue.splitCount)
      const scaleY = {
        key: 'right',
        nice: false,
        independent: true,
        domain: [yAxisExt.axisValue.min, yAxisExt.axisValue.max]
      }
      lineMark.scale.y = scaleY
      pointMark.scale.y = scaleY
      this.configManualYAxisLineRange(yAxisExt, view, lineMark, pointMark)
      merge(lineMark, {
        axis: {
          y: {
            tickCount: n,
            tickMethod: (min, max, count) => {
              const step = (max - min) / (count - 1)
              const ticks = []
              for (let i = 0; i < count; i++) {
                ticks.push(min + i * step)
              }
              return ticks
            }
          }
        }
      })
    }
    configMixAxisAlignment(chart, [intervalMark], [lineMark, pointMark])
    // 隐藏数据轴只影响显示，仍需执行轴域同步和手动范围配置
    if (!yAxis.show) {
      intervalMark.axis.y = false
      lineMark.axis.y = false
    }

    return options
  }

  protected configAssistLine(chart: Chart, options: G2Spec): G2Spec {
    const { assistLineCfg } = parseJson(chart.senior)
    if (!assistLineCfg.enable || !assistLineCfg.assistLine?.length) {
      return options
    }
    const splitLineData = [[], []]
    const splitDynamicFields = [[], []]
    assistLineCfg.assistLine?.forEach(item => {
      const axisIndex = getAssistLineAxisIndex(item.yAxisType)
      const lineData = splitLineData[axisIndex]
      const dynamicFields = splitDynamicFields[axisIndex]
      // 固定值
      if (item.field === '0') {
        lineData.push({ ...item, value: parseFloat(item.value) })
      }
      // 动态值
      if (item.field === '1') {
        dynamicFields.push(item.fieldId)
      }
    })
    const assistLineData = [
      ...(chart.data.left.dynamicAssistLines ?? []),
      ...(chart.data.right.dynamicAssistLines ?? [])
    ]
    assistLineData.forEach(d => {
      const axisIndex = getAssistLineAxisIndex(d.yAxisType)
      const fields = splitDynamicFields[axisIndex]
      if (fields.includes(d.fieldId)) {
        splitLineData[axisIndex].push({ ...d, value: parseFloat(d.value) })
      }
    })
    const { yAxis, yAxisExt } = parseJson(chart.customStyle)
    const yAxisFormatterCfg = yAxis.axisLabelFormatter ?? DEFAULT_YAXIS_STYLE.axisLabelFormatter
    const yAxisExtFormatterCfg =
      yAxisExt.axisLabelFormatter ?? DEFAULT_YAXIS_STYLE.axisLabelFormatter
    const view = options.children.find(c => c.key === 'chart')
    const [intervalMark, lineMark] = view.children
    splitLineData.forEach((lineData, index) => {
      const { scaleY, visibleLineData, visibility } = getMixAssistLineOptions(
        index === 0 ? intervalMark : lineMark,
        lineData,
        index,
        assistLineCfg.assistLine
      )
      if (visibleLineData.length) {
        const assistLineMark: G2Spec = {
          type: 'lineY',
          // 先更新辅助线可见性再布局标签，避免更新动画保留旧的隐藏状态
          animate: { update: { type: null } },
          encode: { y: 'value' },
          scale: {
            y: {
              ...scaleY,
              key: index === 0 ? 'left' : 'right'
            }
          },
          axis: { y: false },
          data: visibleLineData,
          style: {
            visibility,
            stroke: d => d.color,
            lineDash: d =>
              d.lineType === 'solid' ? [] : d.lineType === 'dashed' ? [10, 8] : [1, 2],
            ...ASSIST_LINE_STYLE
          },
          labels: [
            {
              text: d => {
                const value = valueFormatter(
                  parseFloat(d.value),
                  index === 0 ? yAxisFormatterCfg : yAxisExtFormatterCfg
                )
                return d.name ? `${d.name}: ${value}` : value
              },
              style: {
                fontSize: d => parseInt(d.fontSize),
                fill: d => d.color,
                fillOpacity: 1
              },
              textBaseline: 'bottom',
              position: index === 0 ? 'left' : 'right',
              transform: [{ type: 'overlapHide' }, { type: 'exceedAdjust' }],
              fontFamily: chart.fontFamily
            }
          ],
          tooltip: false,
          // 无 color 通道且关闭图例，图例筛选不会再触达辅助线
          legend: false
        }
        view.children.push(assistLineMark)
      }
    })
    return options
  }

  public setupDefaultOptions(chart: ChartObj): ChartObj {
    setupMixAxisDefaults(chart)
    const { senior } = chart
    if (
      senior.functionCfg.emptyDataStrategy == undefined ||
      senior.functionCfg.emptyDataStrategy === 'ignoreData'
    ) {
      senior.functionCfg.emptyDataStrategy = 'breakLine'
    }
    return chart
  }

  public setupSeriesColor(chart: ChartObj, data?: any[]): ChartBasicStyle['seriesColor'] {
    const result: ChartBasicStyle['seriesColor'] = []
    const seriesSet = new Set<string>()
    const colors = chart.customAttr.basicStyle.colors
    const { yAxis, extStack } = chart
    if (extStack?.length) {
      data?.forEach(d => {
        if (d.value === null || d.category === null || seriesSet.has(d.category)) {
          return
        }
        seriesSet.add(d.category)
        result.push({
          id: d.category,
          name: d.category,
          color: colors[(seriesSet.size - 1) % colors.length]
        })
      })
    } else {
      yAxis?.forEach(axis => {
        if (seriesSet.has(axis.id)) {
          return
        }
        seriesSet.add(axis.id)
        result.push({
          id: axis.id,
          name: axis.chartShowName ?? axis.name,
          color: colors[(seriesSet.size - 1) % colors.length]
        })
      })
    }
    return result
  }

  public setupSubSeriesColor(chart: ChartObj, data?: any[]): ChartBasicStyle['seriesColor'] {
    const result: ChartBasicStyle['seriesColor'] = []
    const seriesSet = new Set<string>()
    const colors = chart.customAttr.basicStyle.subColors ?? CHART_MIX_DEFAULT_BASIC_STYLE.subColors
    const { yAxisExt, extBubble } = chart
    if (extBubble?.length) {
      data?.forEach(d => {
        if (d.value === null || d.category === null || seriesSet.has(d.category)) {
          return
        }
        seriesSet.add(d.category)
        result.push({
          id: d.category,
          name: d.category,
          color: colors[(seriesSet.size - 1) % colors.length]
        })
      })
    } else {
      yAxisExt?.forEach(axis => {
        if (seriesSet.has(axis.id)) {
          return
        }
        seriesSet.add(axis.id)
        result.push({
          id: axis.id,
          name: axis.chartShowName ?? axis.name,
          color: colors[(seriesSet.size - 1) % colors.length]
        })
      })
    }
    return result
  }

  protected configEmptyDataStrategy(chart: Chart, options: G2Spec): G2Spec {
    const { functionCfg } = parseJson(chart.senior)
    const { emptyDataStrategy } = functionCfg
    const [intervalMark, lineMark] = options.children[0].children
    const leftData = intervalMark.data?.value || []
    const rightData = lineMark.data || []
    const multiDimension = chart.extBubble?.length > 0
    switch (emptyDataStrategy) {
      case 'breakLine': {
        if (multiDimension) {
          handleBreakLineMultiDimension(rightData)
        }
        merge(lineMark, { style: { connect: false } })
        break
      }
      case 'setZero': {
        if (multiDimension) {
          // 多维度置0
          handleSetZeroMultiDimension(rightData)
        } else {
          // 单维度置0
          handleSetZeroSingleDimension(rightData)
        }
        handleSetZeroSingleDimension(leftData)
        break
      }
    }
    return options
  }

  protected setupOptions(chart: Chart, options: G2Spec, context: Record<string, any>): G2Spec {
    return flow(
      this.configEmptyDataStrategy,
      this.configBasicStyle,
      this.configLegend,
      this.configLabel,
      this.configTooltip,
      this.configXAxis,
      this.configYAxis,
      this.configAssistLine,
      configMixLineArea
    )(chart, options, context, this)
  }

  constructor(name = 'chart-mix-stack') {
    super(name, [])
  }
}

export const CHART_MIX_DEFAULT_BASIC_STYLE = {
  ...DEFAULT_BASIC_STYLE,
  subAlpha: 100,
  subColorScheme: 'fast',
  subSeriesColor: [],
  subColors: [
    '#fae800',
    '#00c039',
    '#0482dc',
    '#bb9581',
    '#ff7701',
    '#9c5ec3',
    '#00ccdf',
    '#00c039',
    '#ff7701'
  ],
  leftLineWidth: 2,
  leftLineSymbol: 'circle',
  leftLineSymbolSize: 4,
  leftLineSmooth: true
}
