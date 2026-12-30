import {
  Chart as G2Chart,
  extend,
  Runtime,
  stdlib,
  register,
  type G2Spec,
  type LinearScale
} from '@antv/g2'
import { defaultsDeep } from 'lodash-es'
import { valueFormatter, wholeCountAxis } from '@/views/chart/components/js/formatter'
import { parseJson } from '@/views/chart/components/js/util'
import { DEFAULT_BASIC_STYLE } from '@/views/chart/components/editor/util/chart'
import { setGradientColor } from '../../../common/common_antv'
import { getColumnSeriesPaddingTransform } from '../bar/barUtil'
import type { MixAxisScaleOptions, MixAxisState } from './axis-alignment'
import type { TransformComponent } from '@antv/g2/esm/runtime/types/transform'
import { createOrderedMixPathMark } from './path-order'
import {
  getCategoryLegendStyle,
  getHorizontalLegendLabelMaxWidth,
  getHorizontalLegendTextStyle
} from '@/views/chart/components/js/panel/types/impl/g2'
import {
  getSideLegendMaxWidth,
  getSideLegendRowsPerPage,
  SIDE_LEGEND_DEFAULT_COL_PADDING,
  SIDE_LEGEND_MIN_LABEL_WIDTH,
  SIDE_HORIZONTAL_LEGEND_MAX_COLS,
  SIDE_LEGEND_NAVIGATOR_WIDTH
} from '@/views/chart/components/js/panel/types/impl/g2-legend'

type MixLegendRelation = [string, string]

/**
 * 组合图新增值轴字段时，保持左右轴一边为柱、一边为线
 * 例如另一轴首字段是 line，就将本轴字段的 chartType 设为 bar
 * 仅由 onAxisChange 在添加字段后调用；新建和切换仍由 setupDefaultOptions 处理
 */
export function syncMixAxisType(chart: ChartObj, axis: AxisType): void {
  if (axis !== 'yAxis' && axis !== 'yAxisExt') return
  const otherAxis = axis === 'yAxis' ? 'yAxisExt' : 'yAxis'
  const otherChartType = chart[otherAxis]?.[0]?.chartType
  if (otherChartType !== 'bar' && otherChartType !== 'line') return

  for (const field of chart[axis] || []) {
    field.chartType = otherChartType === 'bar' ? 'line' : 'bar'
  }
}

export const setupMixAxisDefaults = (chart: ChartObj): void => {
  for (const axis of [chart.customStyle.yAxis, chart.customStyle.yAxisExt]) {
    if (!axis.axisLine.show) {
      axis.axisLabel.showTick = false
    }
  }
}

export const getMixColumnWidthOptions = (
  columnWidthRatio: number | null | undefined,
  transforms = []
) => {
  // 缺失或非有限值使用默认柱宽，历史越界值限制到样式面板的 1-100% 范围
  const value = Number(columnWidthRatio ?? DEFAULT_BASIC_STYLE.columnWidthRatio)
  const ratio = Number.isFinite(value)
    ? Math.min(100, Math.max(1, value))
    : DEFAULT_BASIC_STYLE.columnWidthRatio
  // 与基础柱状图保持一致，满宽时仍保留 1% 间距并同步分组子带宽
  const padding = Math.max(1 - ratio / 100, 0.01)
  return {
    scale: {
      x: { padding, paddingInner: padding }
    },
    transform: [...transforms, getColumnSeriesPaddingTransform(padding)],
    style: { columnWidthRatio: 1 - padding }
  }
}

interface MixLegendOptions {
  supportOrient?: boolean
  alignBottom?: boolean
  sideLegendGap?: number
  compactPagedSideLegend?: boolean
}

interface MixSideLegendLayout {
  compactPaged?: boolean
  legendFirst: boolean
  itemCount: number
  columns: number
  itemHeight: number
  rowPadding: number
  contentWidth: number
  minItemWidth?: number
  maxWidthRatio?: number
  // 组合图外层分栏无法读取 Navigator，保存逐项宽度和页码供翻页后重新分配 Plot
  itemWidths?: number[]
  currentPage?: number
  crossPadding: number
}

interface MixVerticalLegendLayout {
  itemCount: number
  itemHeight: number
  rowPadding: number
  contentWidth: number
}

interface MixTopBottomLegendLayout {
  legendFirst: boolean
  legendSize: number
  crossPadding: number
  vertical?: MixVerticalLegendLayout
}

const MIX_LEGEND_LAYOUT_SAFETY = 4

const getPositiveNumber = (value: unknown, defaultValue: number) => {
  const numberValue = Number(value)
  return Number.isFinite(numberValue) && numberValue > 0 ? numberValue : defaultValue
}

const getNonNegativeNumber = (value: unknown, defaultValue: number) => {
  const numberValue = Number(value)
  return Number.isFinite(numberValue) && numberValue >= 0 ? numberValue : defaultValue
}

const getLegendTextWidth = (text: unknown, fontSize: number) =>
  Array.from(`${text ?? ''}`).reduce(
    (width, char) => width + (char.charCodeAt(0) > 255 ? fontSize : fontSize * 0.6),
    0
  )

const getLegendDomain = context => {
  const scale = context?.scales?.find(item => item?.getOptions?.().domain?.length)
  return scale?.getOptions?.().domain ?? []
}

const getMixSideLegendWidth = (
  containerWidth: number,
  containerHeight: number,
  layout: MixSideLegendLayout
) => {
  const rowsPerPage = getSideLegendRowsPerPage(
    containerHeight,
    layout.itemHeight,
    layout.rowPadding
  )
  const navigatorExtra =
    layout.itemCount > rowsPerPage * layout.columns
      ? layout.columns > 1
        ? SIDE_LEGEND_NAVIGATOR_WIDTH
        : SIDE_LEGEND_NAVIGATOR_WIDTH - SIDE_LEGEND_DEFAULT_COL_PADDING
      : 0
  const pageSize = Math.max(1, rowsPerPage * layout.columns)
  const totalPages = Math.max(1, Math.ceil(layout.itemCount / pageSize))
  const currentPage = Math.max(0, Math.min(Number(layout.currentPage) || 0, totalPages - 1))
  const currentPageItemWidths =
    layout.columns === 1 && Array.isArray(layout.itemWidths)
      ? layout.itemWidths.slice(currentPage * pageSize, (currentPage + 1) * pageSize)
      : []
  // 单列侧边图例按当前页最长项收紧外层图例层，多列布局保持原网格宽度
  const pageContentWidth = currentPageItemWidths.length
    ? Math.max(...currentPageItemWidths)
    : layout.contentWidth
  // 水平侧栏的内层网格会为每列保留最少的文字宽度；外层也需按同一最小宽度
  // 分栏，避免短名称反而令图例子 View 窄到只能降级为单列。
  const itemWidth =
    layout.columns > 1 ? Math.max(pageContentWidth, layout.minItemWidth ?? 0) : pageContentWidth
  // 内层 maxWidthRatio=1 仍会为绘图区保留 1px，因此多列外层再预留 1px，
  // 使分配后的子 View 宽度恰好满足内层 requiredWidth。
  const contentWidth =
    itemWidth * layout.columns + layout.crossPadding + navigatorExtra + (layout.columns > 1 ? 1 : 0)
  return Math.max(
    1,
    Math.min(contentWidth, getSideLegendMaxWidth(containerWidth, layout.maxWidthRatio))
  )
}

const getMixSideLegendRatio = (options, layout: MixSideLegendLayout) => {
  const width = Number(options.width)
  const height = Number(options.height)
  if (!Number.isFinite(width) || width <= 0 || !Number.isFinite(height) || height <= 0) {
    return options.ratio
  }
  const padding = getNonNegativeNumber(options.padding, 0)
  const childCount = Array.isArray(options.children) ? options.children.length : 2
  const availableWidth = Math.max(1, width - padding * Math.max(0, childCount - 1))
  const legendWidth = Math.max(
    1,
    Math.min(getMixSideLegendWidth(width, height, layout), Math.max(1, availableWidth - 1))
  )
  const chartWidth = Math.max(1, availableWidth - legendWidth)
  return layout.legendFirst ? [legendWidth, chartWidth] : [chartWidth, legendWidth]
}

const getMixVerticalLegendStyle = (size: number, layout: MixVerticalLegendLayout) => {
  const { itemCount, itemHeight, rowPadding, contentWidth } = layout
  const rowsWithoutNavigator = Math.max(
    1,
    Math.floor((size + rowPadding) / (itemHeight + rowPadding))
  )
  const showNavigator = rowsWithoutNavigator < itemCount
  const itemsSize = Math.max(1, size - (showNavigator ? itemHeight + 12 : 0))
  return {
    size,
    cols: 1,
    gridRow: Math.max(
      1,
      Math.min(itemCount, Math.floor((itemsSize + rowPadding) / (itemHeight + rowPadding)))
    ),
    rowPadding,
    dataeaseNavBelow: showNavigator,
    length: contentWidth + (showNavigator ? SIDE_LEGEND_NAVIGATOR_WIDTH : 0)
  }
}

const applyMixTopBottomLegendLayout = (options, layout: MixTopBottomLegendLayout) => {
  const height = Number(options.height)
  if (!Number.isFinite(height) || height <= 0) {
    return options
  }
  const gap = getNonNegativeNumber(options.padding, 0) * Math.max(0, options.children.length - 1)
  const availableHeight = Math.max(1, height - gap)
  const legendSize = Math.max(
    1,
    Math.min(layout.legendSize, availableHeight - 1, layout.vertical ? height / 2 - gap : Infinity)
  )
  const chartSize = Math.max(1, availableHeight - legendSize)
  return {
    ...options,
    ratio: layout.legendFirst ? [legendSize, chartSize] : [chartSize, legendSize],
    children: layout.vertical
      ? options.children.map(child =>
          child.key === 'legend'
            ? {
                ...child,
                ...getMixVerticalLegendStyle(
                  Math.max(1, legendSize - layout.crossPadding),
                  layout.vertical
                )
              }
            : child
        )
      : options.children
  }
}

export const createResponsiveMixSpaceFlex = baseSpaceFlex => {
  const responsiveSpaceFlex = (...args) => {
    const layout = baseSpaceFlex(...args)
    return options => {
      // 平铺图例使用独立的内容测量结果，禁止分页布局覆盖其占位和换行规则
      if (options.children?.some(child => child.dataeaseLegendTile)) {
        return layout(options)
      }
      const topBottomLegendLayout =
        options.dataeaseTopBottomLegendLayout as MixTopBottomLegendLayout
      if (topBottomLegendLayout) {
        // 每轮使用 G2 的逻辑高度分配图例空间，不受外层画布缩放或旧 ratio 影响
        return layout(applyMixTopBottomLegendLayout(options, topBottomLegendLayout))
      }
      const sideLegendLayout = options.dataeaseSideLegendLayout as MixSideLegendLayout
      if (!sideLegendLayout) {
        return layout(options)
      }
      // 只收紧目标组合图分页时的水平外边距，保留分页器占位和轴侧 crossPadding
      // 上下仍沿用 G2 默认各 16px 外边距，按剩余高度估算分页；每次布局重新判断以支持还原。
      const compactPaged =
        sideLegendLayout.compactPaged &&
        sideLegendLayout.itemCount >
          getSideLegendRowsPerPage(
            Math.max(1, Number(options.height) - 32),
            sideLegendLayout.itemHeight,
            sideLegendLayout.rowPadding
          ) *
            sideLegendLayout.columns
      return layout({
        ...options,
        ...(compactPaged
          ? {
              children: options.children.map(child =>
                child.key === 'legend' ? { ...child, marginLeft: 4, marginRight: 4 } : child
              )
            }
          : {}),
        ratio: getMixSideLegendRatio(options, sideLegendLayout)
      })
    }
  }
  responsiveSpaceFlex.props = baseSpaceFlex.props
  return responsiveSpaceFlex
}

export const createResponsiveMixLegendCategory = baseLegendCategory => {
  const responsiveLegendCategory = options => context => {
    const position = options.position
    const bboxWidth = Number(context?.value?.bbox?.width)
    if (!['top', 'bottom'].includes(position) || !Number.isFinite(bboxWidth) || bboxWidth <= 0) {
      return baseLegendCategory(options)(context)
    }
    const domain = getLegendDomain(context)
    const itemFontSize = getPositiveNumber(
      options.itemLabelFontSize ?? context?.theme?.legendCategory?.itemLabelFontSize,
      12
    )
    const markerSize = getPositiveNumber(
      options.itemMarkerSize ?? context?.theme?.legendCategory?.itemMarkerSize,
      8
    )
    const itemSpacing = Array.isArray(options.itemSpacing)
      ? getNonNegativeNumber(options.itemSpacing[0], 8)
      : getNonNegativeNumber(options.itemSpacing, 8)
    const itemGap = getNonNegativeNumber(options.colPadding, 8)
    const labelFormatter = options.labelFormatter
    const estimatedItemsWidth = domain.reduce((width, value, index) => {
      const label = typeof labelFormatter === 'function' ? labelFormatter(value, index) : value
      // G2 布局阶段已缓存标签尺寸，优先复用该结果；无缓存时才使用字符宽度估算
      const cachedLabelWidth = Number(options.indexBBox?.get?.(index)?.[1]?.width)
      const labelWidth =
        Number.isFinite(cachedLabelWidth) && cachedLabelWidth >= 0
          ? cachedLabelWidth
          : getLegendTextWidth(label, itemFontSize)
      return width + markerSize + itemSpacing + labelWidth + itemGap
    }, 0)
    const configuredLength = getPositiveNumber(options.length, bboxWidth)
    const availableLength = Math.min(configuredLength, bboxWidth)
    if (domain.length < 2 || estimatedItemsWidth <= availableLength) {
      return baseLegendCategory(options)(context)
    }
    const buttonSize = getPositiveNumber(options.navButtonSize, 12)
    const pageFontSize = getPositiveNumber(options.navPageNumFontSize, 12)
    const controllerPadding = getNonNegativeNumber(options.navControllerPadding, 5)
    const controllerSpacing = getNonNegativeNumber(options.navControllerSpacing, 5)
    const maxPageTextWidth = getLegendTextWidth(`${domain.length}/${domain.length}`, pageFontSize)
    const navigatorOverflow = Math.max(
      0,
      Math.ceil(
        controllerSpacing +
          buttonSize * 1.5 +
          maxPageTextWidth +
          controllerPadding * 2 -
          SIDE_LEGEND_NAVIGATOR_WIDTH +
          MIX_LEGEND_LAYOUT_SAFETY
      )
    )
    const length = Math.max(1, availableLength - navigatorOverflow)
    // 在当前帧创建图例前一次性收紧内容区，避免右对齐分页器溢出后反向裁剪首项
    return baseLegendCategory({ ...options, length })(context)
  }
  responsiveLegendCategory.props = baseLegendCategory.props
  return responsiveLegendCategory
}

/**
 * 组合图按完整类别高亮，避免折线的 series 比例尺被用于柱形区域的分组偏移
 */
export const createMixElementHighlight = baseElementHighlight => {
  const mixElementHighlight = options => {
    const highlight = baseElementHighlight(options)
    return (context, ...args) => {
      if (!options.region) {
        return highlight(context, ...args)
      }
      const { view } = context
      return highlight(
        { ...context, view: { ...view, scale: { ...view.scale, series: undefined } } },
        ...args
      )
    }
  }
  mixElementHighlight.props = baseElementHighlight.props
  return mixElementHighlight
}

/**
 * 图例过滤后柱形仍可能保留零基线，只关闭空系列的轴显示，不影响辅助线保域
 */
const hideEmptyMixAxis: TransformComponent = () => (indices, mark) =>
  [
    indices,
    indices.length
      ? mark
      : {
          ...mark,
          scale: {
            ...mark.scale,
            y: { ...mark.scale.y, guide: null }
          }
        }
  ]

register('transform.deMixHideEmptyAxis', hideEmptyMixAxis)

const mixLegendLibrary = stdlib() as Record<string, any>
mixLegendLibrary['mark.line'] = createOrderedMixPathMark(mixLegendLibrary['mark.line'])
mixLegendLibrary['mark.area'] = createOrderedMixPathMark(mixLegendLibrary['mark.area'])
mixLegendLibrary['interaction.elementHighlight'] = createMixElementHighlight(
  mixLegendLibrary['interaction.elementHighlight']
)
mixLegendLibrary['component.legendCategory'] = createResponsiveMixLegendCategory(
  mixLegendLibrary['component.legendCategory']
)
mixLegendLibrary['composition.spaceFlex'] = createResponsiveMixSpaceFlex(
  mixLegendLibrary['composition.spaceFlex']
)
export const MixG2Chart = extend(Runtime, mixLegendLibrary) as typeof G2Chart

export const filterValidMixTooltipItems = <T extends { value?: any }>(items: T[] = []): T[] => {
  // 组合图 shared tooltip 会补齐同一维度下的空系列，渲染前只保留真实有值的项
  return items.filter(item => {
    const value = item?.value
    if (value === null || value === undefined || Number.isNaN(value)) {
      return false
    }
    if (typeof value === 'string') {
      const text = value.trim().toLowerCase()
      return text !== '' && text !== 'nan' && text !== 'null' && text !== 'undefined'
    }
    return true
  })
}

export const getAssistLineAxisIndex = (yAxisType?: string): number => {
  // 历史动态辅助线可能缺少 yAxisType，默认跟随左侧主数值轴
  return yAxisType === 'right' ? 1 : 0
}

type MixAssistScaleOptions = MixAxisScaleOptions & {
  dataeaseAssistAxis?: number
  dataeaseAssistSource?: boolean
  dataeaseAssistSetDomain?: (domain: number[]) => number[]
  dataeaseAreaSource?: string
  dataeaseAreaTarget?: string
}

type MixAssistNumericScale = {
  update: (options: Partial<LinearScale>) => void
}

// 在每次 G2 比例尺推断之后同步，覆盖图例筛选、堆叠变换和自动 nice 后的实际轴域
const syncMixAssistScales: NonNullable<LinearScale['groupTransform']> = scales => {
  // 布局阶段已经确定主轴范围，独立的点和面积比例尺必须跟随同侧主轴
  scales.forEach(scale => {
    const options = scale.getOptions() as MixAssistScaleOptions
    const state = options.dataeaseMixAxisState?.()
    const index = options.dataeaseMixAxis
    if (!state || index === undefined) {
      return
    }
    const source = scales.find(candidate => {
      const sourceOptions = candidate.getOptions() as MixAssistScaleOptions
      return (
        sourceOptions.dataeaseMixAxisSource &&
        sourceOptions.dataeaseMixAxis === index &&
        sourceOptions.dataeaseMixAxisState?.() === state
      )
    })
    const sourceOptions = source?.getOptions()
    const domain = state.domains?.[index] ?? state.fixed?.[index]?.domain ?? sourceOptions?.domain
    if (domain?.length === 2 && domain.every(Number.isFinite)) {
      const numericScale = scale as MixAssistNumericScale
      numericScale.update({ domain, range: sourceOptions?.range, nice: false })
    }
  })
  scales.forEach(scale => {
    const options = scale.getOptions() as MixAssistScaleOptions
    if (!options.dataeaseAssistSetDomain) {
      return
    }
    const source = scales.find(candidate => {
      const sourceOptions = candidate.getOptions() as MixAssistScaleOptions
      return (
        sourceOptions.dataeaseAssistSource &&
        sourceOptions.dataeaseAssistAxis === options.dataeaseAssistAxis
      )
    })
    const sourceOptions = source?.getOptions() as MixAssistScaleOptions
    const sourceDomain = sourceOptions?.domain || []
    const domain = options.dataeaseAssistSetDomain(sourceDomain)
    if (domain.length === 2 && domain.every(Number.isFinite)) {
      // 不跟随的辅助线保留初次轴域，主图及同轴散点也必须使用相同范围
      if (domain !== sourceDomain && sourceOptions) {
        scales.forEach(candidate => {
          const candidateOptions = candidate.getOptions() as MixAssistScaleOptions
          const state = sourceOptions.dataeaseMixAxisState?.()
          if (
            state
              ? candidateOptions.dataeaseMixAxisState?.() === state &&
                candidateOptions.dataeaseMixAxis === sourceOptions.dataeaseMixAxis
              : candidateOptions.key === sourceOptions.key
          ) {
            const numericScale = candidate as MixAssistNumericScale
            numericScale.update({ domain, nice: false })
          }
        })
      }
      const numericScale = scale as MixAssistNumericScale
      numericScale.update({ domain, range: sourceOptions?.range, nice: false })
    }
  })
  // 面积的零基线不参与折线轴域推断，辅助线冻结轴域后再同步面积范围
  scales.forEach(scale => {
    const options = scale.getOptions() as MixAssistScaleOptions
    if (!options.dataeaseAreaTarget) {
      return
    }
    const source = scales.find(candidate => {
      const sourceOptions = candidate.getOptions() as MixAssistScaleOptions
      return sourceOptions.dataeaseAreaSource === options.dataeaseAreaTarget
    })
    const sourceOptions = source?.getOptions() as MixAssistScaleOptions
    const domain = sourceOptions?.domain || []
    if (domain.length === 2 && domain.every(Number.isFinite)) {
      const numericScale = scale as MixAssistNumericScale
      numericScale.update({ domain, range: sourceOptions.range, nice: false })
    }
  })
}

/**
 * 仅为四类组合图登记轴角色，布局前对齐刻度，绘图前同步同轴图元
 */
export const configMixAxisAlignment = (
  chart: Chart,
  leftMarks: G2Spec[],
  rightMarks: G2Spec[]
): void => {
  const { yAxis, yAxisExt } = parseJson(chart.customStyle)
  const state: MixAxisState = {
    auto: [yAxis.axisValue.auto !== false, yAxisExt.axisValue.auto !== false],
    column: leftMarks[0].type === 'interval',
    wholeCount: [wholeCountAxis(yAxis, chart.yAxis), wholeCountAxis(yAxisExt, chart.yAxisExt)],
    preserve: [false, false]
  }
  const getState = () => state
  ;[leftMarks, rightMarks].forEach((marks, index) => {
    marks.forEach((mark, markIndex) => {
      mark.scale.y = {
        ...mark.scale.y,
        dataeaseMixAxis: index,
        dataeaseMixAxisSource: markIndex === 0,
        dataeaseMixAxisState: getState,
        groupTransform: syncMixAssistScales
      }
    })
  })
}

/**
 * 在原图元配置完成后追加面积，沿用最终数据、系列颜色和轴域
 */
export const configMixLineArea = (chart: Chart, options: G2Spec): G2Spec => {
  const { basicStyle } = parseJson(chart.customAttr)
  const view = options.type === 'view' ? options : options.children.find(c => c.key === 'chart')
  const lineMarks = view.children.filter(mark => mark.type === 'line')
  const zIndex = Math.min(0, ...view.children.map(mark => mark.zIndex ?? 0)) - 1
  lineMarks.forEach(lineMark => {
    const axis = lineMark.scale.y.key
    const show = axis === 'left' ? basicStyle.leftLineArea : basicStyle.lineArea
    if (!show) {
      return
    }
    const gradient = axis === 'left' ? basicStyle.leftLineAreaGradient : basicStyle.lineAreaGradient
    const colors = new Map<string, string>(lineMark.scale.color.relations)
    const colorOf = lineMark.encode.color as (datum: Record<string, any>) => string
    lineMark.scale.y = {
      ...lineMark.scale.y,
      dataeaseAreaSource: axis,
      groupTransform: syncMixAssistScales
    }
    // G2 从首个 Y 比例尺读取同步函数，右轴单独启用面积时也需保留该入口
    const firstMark = view.children[0]
    firstMark.scale.y = { ...firstMark.scale.y, groupTransform: syncMixAssistScales }
    view.children.push({
      type: 'area',
      data: lineMark.data,
      encode: {
        ...lineMark.encode,
        shape: lineMark.encode.shape === 'smooth' ? 'smooth' : 'area'
      },
      scale: {
        ...lineMark.scale,
        // 保留点比例尺默认间距及柱形当前间距，避免面积默认零间距改变共有 X 比例尺
        x: { padding: 0.5, ...view.scale?.x, ...firstMark.scale.x, ...lineMark.scale.x },
        y: {
          ...lineMark.scale.y,
          independent: true,
          // 自动轴仅钳住域外零基线，手动轴沿用折线既有裁剪，避免切掉自动轴边界圆点
          clamp: lineMark.scale.y.clamp ?? true,
          dataeaseAssistSource: false,
          dataeaseMixAxisSource: false,
          dataeaseAreaSource: undefined,
          dataeaseAreaTarget: axis
        }
      },
      axis: { y: false },
      tooltip: false,
      zIndex,
      style: {
        connect: lineMark.style?.connect ?? false,
        fillOpacity: 1,
        lineWidth: 0,
        pointerEvents: 'none',
        ...(gradient && {
          fill: (data: Record<string, any>[]) =>
            setGradientColor(colors.get(colorOf(data[0])), true, 270)
        })
      }
    })
  })
  return options
}

export const getMixAssistLineOptions = <T extends { value: number }>(
  axisMark: G2Spec,
  lineData: T[],
  axisIndex: number,
  assistLines: AssistLine[]
) => {
  axisMark.transform = [...(axisMark.transform ?? []), { type: 'deMixHideEmptyAxis' }]
  axisMark.scale.y = {
    ...axisMark.scale.y,
    dataeaseAssistAxis: axisIndex,
    dataeaseAssistSource: true,
    groupTransform: syncMixAssistScales
  }
  let visibleDomain: number[] = []
  let initialDomain: number[] | undefined
  const preserveDomain = assistLines.some(
    line =>
      getAssistLineAxisIndex(line.yAxisType) === axisIndex &&
      (!line.followField || !(line.field === '1' ? line.fieldId : line.boundFieldId))
  )
  const alignment = (axisMark.scale.y as MixAxisScaleOptions).dataeaseMixAxisState?.()
  const visibleLineData = lineData.filter(item => Number.isFinite(item.value))
  if (alignment) {
    alignment.preserve[axisIndex] = preserveDomain && visibleLineData.length > 0
  }
  const scaleY: MixAssistScaleOptions = {
    ...axisMark.scale.y,
    // 辅助线保持独立，不能把自身数值合并到主图轴域中
    independent: true,
    dataeaseAssistSource: false,
    dataeaseMixAxisSource: false,
    dataeaseAssistSetDomain: domain => {
      const alignedDomain = alignment?.domains?.[axisIndex] ?? alignment?.fixed?.[axisIndex]?.domain
      if (alignedDomain) {
        visibleDomain = alignedDomain
        return visibleDomain
      }
      if (preserveDomain && domain.length === 2 && domain.every(Number.isFinite)) {
        initialDomain ??= [...domain]
      }
      visibleDomain = initialDomain ?? domain
      return visibleDomain
    },
    groupTransform: syncMixAssistScales
  }
  const visibility = (item: T): 'visible' | 'hidden' => {
    return visibleDomain.length === 2 &&
      visibleDomain.every(Number.isFinite) &&
      item.value >= Math.min(...visibleDomain) &&
      item.value <= Math.max(...visibleDomain)
      ? 'visible'
      : 'hidden'
  }
  // 保留越界值以便后续轴域变化时恢复显示；G2 会跳过隐藏元素的标签
  return {
    scaleY,
    visibleLineData,
    visibility
  }
}

export const getMixLabelTransform = (fullDisplay: boolean) => {
  const transform = [{ type: 'exceedAdjust', bounds: 'main' }]
  if (!fullDisplay) {
    transform.push({ type: 'overlapHide' })
  }
  return transform
}

// 组合图使用纵向标签位置，兼容从横向图或饼图切换时保留的位置值
export const normalizeMixLabelPosition = (position?: string): 'top' | 'middle' | 'bottom' => {
  switch (position) {
    case 'bottom':
    case 'left':
      return 'bottom'
    case 'middle':
    case 'inner':
    case 'outer':
      return 'middle'
    default:
      return 'top'
  }
}

// 四类组合图共用标签配置，图形节点由各图表按自身结构传入
export const configMixLabel = (chart: Chart, leftMark: G2Spec, rightMark: G2Spec): void => {
  const { label } = parseJson(chart.customAttr)
  if (!label.show) {
    return
  }
  // 按指标和轴区分标签，兼容未保存 seriesId 的旧图表
  const seriesMap = (label.seriesLabelFormatter ?? []).reduce((acc, cur) => {
    acc[cur.seriesId ?? cur.id] = cur
    return acc
  }, {} as Record<string, DeepPartial<SeriesFormatter>>)
  const getLabelOpt = (axis: 'yAxis' | 'yAxisExt') => {
    const getFormatter = d =>
      seriesMap[`${d.quotaList[0].id}-${axis}`] ?? seriesMap[d.quotaList[0].id]
    // 未迁移的旧图表仍使用全局位置，忽略历史指标默认写入的 top
    const getPosition = d =>
      normalizeMixLabelPosition(
        (label.seriesLabelPositionEnabled ? getFormatter(d)?.position : undefined) ?? label.position
      )
    return {
      labels: [
        {
          text: d => {
            if (!label.seriesLabelFormatter?.length) {
              return d.value
            }
            const labelCfg = getFormatter(d)
            if (!labelCfg) {
              return d.value
            }
            if (!labelCfg.show) {
              return ''
            }
            return valueFormatter(d.value, labelCfg.formatterCfg)
          },
          style: {
            fillOpacity: 1,
            fontSize: d => {
              if (!label.seriesLabelFormatter?.length) {
                return 12
              }
              const labelCfg = getFormatter(d)
              if (!labelCfg) {
                return 12
              }
              if (!labelCfg.show) {
                return 0
              }
              return labelCfg.fontSize
            },
            fill: d => {
              if (!label.seriesLabelFormatter?.length) {
                return 'black'
              }
              const labelCfg = getFormatter(d)
              if (!labelCfg?.show) {
                return 'black'
              }
              return labelCfg.color
            },
            position: d => (getPosition(d) === 'middle' ? 'inside' : getPosition(d))
          },
          textBaseline: d =>
            ({
              top: 'bottom',
              middle: 'middle',
              bottom: 'top'
            }[getPosition(d)]),
          transform: getMixLabelTransform(label.fullDisplay),
          fontFamily: chart.fontFamily
        }
      ]
    }
  }
  defaultsDeep(leftMark, getLabelOpt('yAxis'))
  defaultsDeep(rightMark, getLabelOpt('yAxisExt'))
}

export const CHART_MIX_EDITOR_PROPERTY: EditorProperty[] = [
  'background-overall-component',
  'border-style',
  'dual-basic-style-selector',
  'x-axis-selector',
  'dual-y-axis-selector',
  'title-selector',
  'legend-selector',
  'label-selector',
  'tooltip-selector',
  'assist-line',
  'function-cfg',
  'jump-set',
  'linkage'
]
export const CHART_MIX_EDITOR_PROPERTY_INNER: EditorPropertyInner = {
  'background-overall-component': ['all'],
  'border-style': ['all'],
  'label-selector': ['fontSize', 'color'],
  'tooltip-selector': ['fontSize', 'color', 'backgroundColor', 'show'],
  'dual-basic-style-selector': [
    'colors',
    'alpha',
    'gradient',
    'lineWidth',
    'lineSymbol',
    'lineSymbolSize',
    'lineSmooth',
    'lineArea',
    'lineAreaGradient',
    'radiusColumnBar',
    'subSeriesColor',
    'seriesColor',
    'columnWidthRatio'
  ],
  'x-axis-selector': [
    'name',
    'color',
    'fontSize',
    'position',
    'axisLabel',
    'axisLine',
    'splitLine'
  ],
  'dual-y-axis-selector': [
    'name',
    'color',
    'fontSize',
    'axisLabel',
    'axisLine',
    'splitLine',
    'axisValue',
    'axisLabelFormatter'
  ],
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
  'legend-selector': ['icon', 'orient', 'fontSize', 'color', 'hPosition', 'vPosition'],
  'function-cfg': ['emptyDataStrategy']
}

export const CHART_MIX_AXIS_TYPE: AxisType[] = [
  'xAxis',
  'yAxis',
  'drill',
  'filter',
  'extLabel',
  'extTooltip'
]

export const configMixCustomLegend = (
  chart: Chart,
  options: G2Spec,
  leftRelations: MixLegendRelation[] = [],
  rightRelations: MixLegendRelation[] = [],
  legendOptions: MixLegendOptions = {}
): G2Spec => {
  const { legend } = parseJson(chart.customStyle) || {}
  // 隐藏组件只展示图形缩略内容，不创建独立图例子层及其布局占位
  if (chart.dashboardHidden || !legend?.show || !options.children?.length) {
    return options
  }
  const unionRelations = [...leftRelations, ...rightRelations].filter(
    ([key, value]) => key !== undefined && key !== null && Boolean(value)
  )
  if (!unionRelations.length) {
    return options
  }
  const hPosition = ['left', 'center', 'right'].includes(legend.hPosition)
    ? legend.hPosition
    : 'center'
  const rawVPosition = ['top', 'center', 'bottom'].includes(legend.vPosition)
    ? legend.vPosition
    : 'bottom'
  const vPosition = hPosition === 'center' && rawVPosition === 'center' ? 'top' : rawVPosition
  const legendFontSize = getPositiveNumber(legend.fontSize, 12)
  const legendMarkerSize = getPositiveNumber(legend.size, 4) * 2
  const legendIcon = legend.icon || 'circle'
  const legendColor = legend.color || '#333333'
  const legendChartGap = 8
  const legendRowPadding = 8
  const legendItemSpacing = 8
  const horizontalSideLegendMaxWidthRatio = 0.4
  const legendItemHeight = Math.ceil(Math.max(legendFontSize * 1.3, legendMarkerSize))
  const getTextWidth = text => {
    return getLegendTextWidth(text, legendFontSize)
  }
  const legendItemWidths = unionRelations.map(
    ([name]) => getTextWidth(name) + legendMarkerSize + 40
  )
  const sideLegendItemWidths = unionRelations.map(
    ([name]) =>
      getTextWidth(name) + legendMarkerSize + legendItemSpacing + SIDE_LEGEND_DEFAULT_COL_PADDING
  )
  const verticalLegendLayout: MixVerticalLegendLayout = {
    itemCount: unionRelations.length,
    itemHeight: legendItemHeight,
    rowPadding: legendRowPadding,
    contentWidth: Math.min(
      Math.max(...legendItemWidths),
      getHorizontalLegendLabelMaxWidth(legendFontSize) + legendMarkerSize + 40
    )
  }
  const getLegendChartGap = (
    direction: 'col' | 'row',
    legendFirst = false,
    verticalLegend = direction === 'row'
  ) =>
    (legendOptions.supportOrient || legendOptions.alignBottom) &&
    direction === 'col' &&
    !legendFirst &&
    !verticalLegend
      ? 0
      : direction === 'col' && !legendFirst
      ? 4
      : direction === 'row' && legend.displayMode !== 'tile'
      ? getNonNegativeNumber(legendOptions.sideLegendGap, legendChartGap)
      : legendChartGap
  const getLegendRatio = (
    direction: 'col' | 'row',
    legendFirst = false,
    verticalLegend = direction === 'row',
    flexGap = 0
  ) => {
    const chartContainer = chart.container as unknown
    const containerDom =
      typeof document === 'undefined' || !chartContainer
        ? undefined
        : typeof chartContainer === 'string'
        ? document.getElementById(chartContainer)
        : typeof (chartContainer as HTMLElement).getBoundingClientRect === 'function'
        ? (chartContainer as HTMLElement)
        : undefined
    // 初始化也使用未缩放的逻辑尺寸，实际渲染时再以 G2 的内容区尺寸校准
    const mainSize = direction === 'col' ? containerDom?.clientHeight : containerDom?.clientWidth
    const crossSize = direction === 'col' ? containerDom?.clientWidth : containerDom?.clientHeight
    const crossGap = getLegendChartGap(direction, legendFirst, verticalLegend)
    // spaceFlex 按比例切分子层，这里把图例字号/图标尺寸换算成近似像素层高，避免图例放大后覆盖绘图区
    const legendLineSize = legendItemHeight + (verticalLegend ? legendRowPadding : crossGap)
    const legendMainSize =
      direction === 'col'
        ? Math.max(
            (legendOptions.supportOrient || legendOptions.alignBottom) &&
              !legendFirst &&
              !verticalLegend
              ? 16
              : 24,
            verticalLegend
              ? legendLineSize * unionRelations.length - legendRowPadding + crossGap
              : legendLineSize
          )
        : Math.max(
            1,
            mainSize && crossSize
              ? getMixSideLegendWidth(mainSize, crossSize, {
                  legendFirst,
                  itemCount: unionRelations.length,
                  columns:
                    legendOptions.supportOrient && !verticalLegend
                      ? Math.min(SIDE_HORIZONTAL_LEGEND_MAX_COLS, unionRelations.length)
                      : 1,
                  itemHeight: legendItemHeight,
                  rowPadding: legendRowPadding,
                  contentWidth: Math.max(...sideLegendItemWidths),
                  minItemWidth:
                    legendMarkerSize +
                    legendItemSpacing +
                    SIDE_LEGEND_MIN_LABEL_WIDTH +
                    SIDE_LEGEND_DEFAULT_COL_PADDING,
                  maxWidthRatio:
                    legendOptions.supportOrient && !verticalLegend
                      ? horizontalSideLegendMaxWidthRatio
                      : undefined,
                  itemWidths: sideLegendItemWidths,
                  currentPage: 0,
                  crossPadding: crossGap
                })
              : Math.max(...sideLegendItemWidths) + crossGap
          )
    if (direction === 'col' && legend.displayMode !== 'tile') {
      ;(options as any).dataeaseTopBottomLegendLayout = {
        legendFirst,
        legendSize: legendMainSize,
        crossPadding: crossGap,
        vertical: legendOptions.supportOrient && verticalLegend ? verticalLegendLayout : undefined
      } satisfies MixTopBottomLegendLayout
    }
    if (!mainSize || mainSize <= 0) {
      const fallbackLegendRatio = Math.max(2, Math.ceil(legendMainSize / 16))
      return legendFirst ? [fallbackLegendRatio, 20] : [20, fallbackLegendRatio]
    }
    // 垂直图例优先按内容完整展示；超过图表高度一半后固定占一半并启用分页
    const maxLegendMainSize =
      legendOptions.supportOrient && direction === 'col' && verticalLegend
        ? Math.max(1, mainSize / 2 - flexGap)
        : mainSize - 1
    // ratio 使用像素等价值，让图例层随内容增长，同时至少给绘图区保留 1px，避免极小容器下异常
    const safeLegendSize = Math.max(1, Math.min(legendMainSize, maxLegendMainSize, mainSize - 1))
    const chartMainSize = Math.max(mainSize - flexGap - safeLegendSize, 1)
    return legendFirst ? [safeLegendSize, chartMainSize] : [chartMainSize, safeLegendSize]
  }
  // 双轴组合图左右 mark 使用独立 color scale，G2 内置 legend 无法直接合并，因此手工生成 legends 子层
  const legendMark: any = {
    position: 'top',
    type: 'legends',
    key: 'legend',
    scale: {
      color: {
        type: 'ordinal',
        domain: [],
        range: [],
        relations: unionRelations
      }
    },
    layout: {
      justifyContent: 'center',
      alignItems: 'center'
    },
    crossPadding: 10,
    itemMarker: legendIcon,
    ...getCategoryLegendStyle(legendMarkerSize, legendFontSize, legendColor)
  }
  const enableSideLegendLayout = (legendFirst: boolean, horizontal = false) => {
    const columns = horizontal
      ? Math.min(SIDE_HORIZONTAL_LEGEND_MAX_COLS, unionRelations.length)
      : 1
    // 独立图例子层已在外层限制为画布宽度的 30%，内层只需使用完整可用宽度
    legendMark.dataeaseSideLegendAutoLayout = true
    legendMark.dataeaseSideLegendMaxWidthRatio = 1
    if (horizontal) {
      legendMark.dataeaseLegendOrientLayout = 'horizontal'
    }
    legendMark.dataeaseSideLegendMinColumns = horizontal ? columns : undefined
    ;(options as any).dataeaseSideLegendLayout = {
      ...(legendOptions.compactPagedSideLegend && legend.displayMode !== 'tile'
        ? { compactPaged: true }
        : {}),
      legendFirst,
      itemCount: unionRelations.length,
      columns,
      itemHeight: legendItemHeight,
      rowPadding: legendRowPadding,
      contentWidth: Math.max(...sideLegendItemWidths),
      minItemWidth: horizontal
        ? legendMarkerSize +
          legendItemSpacing +
          SIDE_LEGEND_MIN_LABEL_WIDTH +
          SIDE_LEGEND_DEFAULT_COL_PADDING
        : undefined,
      maxWidthRatio: horizontal ? horizontalSideLegendMaxWidthRatio : undefined,
      itemWidths: sideLegendItemWidths,
      currentPage: 0,
      crossPadding: Number(legendMark.crossPadding) || 0
    } satisfies MixSideLegendLayout
  }
  const enableHorizontalLegendText = () =>
    Object.assign(legendMark, getHorizontalLegendTextStyle(legendFontSize, legend.displayMode))
  unionRelations.forEach(([key, value]) => {
    legendMark.scale.color.domain.push(key)
    legendMark.scale.color.range.push(value)
  })
  const clearLegendMainAxisMargin = (direction: 'col' | 'row') => {
    // 只清除图例与绘图区排列方向的外边距，保留分页器首尾方向的默认安全边距
    if (direction === 'col') {
      legendMark.marginTop = 0
      legendMark.marginBottom = 0
      legendMark.size = legendItemHeight
    } else {
      legendMark.marginLeft = 0
      legendMark.marginRight = 0
    }
  }
  if (legendOptions.supportOrient) {
    // 按 V2 语义分离图例方向与停靠位置，仅由启用该能力的图表进入此分支
    const verticalLegend = legend.orient === 'vertical'
    const centerHorizontal = hPosition === 'center'
    const centerVertical = vPosition === 'center'
    const position = centerHorizontal
      ? centerVertical
        ? 'top'
        : vPosition
      : centerVertical || verticalLegend
      ? hPosition
      : vPosition
    const alignPosition = position === hPosition ? vPosition : hPosition
    const positionVertical = position === 'left' || position === 'right'
    const direction = positionVertical ? 'row' : 'col'
    const legendFirst = position === 'top' || position === 'left'
    // 独立图例子层与绘图区的间距统一交给 crossPadding 控制
    clearLegendMainAxisMargin(direction)
    const chartView = options.children.find(child => child.key === 'chart')
    if (chartView) {
      // 外层组合布局已负责整体留白，清除内层 view 的默认外边距以扩大绘图区
      chartView.margin = 0
    }
    legendMark.position = position
    legendMark.dataeaseOrientation = verticalLegend ? 'vertical' : 'horizontal'
    if (positionVertical) {
      // 显式写入两个方向，避免同一图表切换配置后复用旧的水平网格标记
      legendMark.dataeaseLegendOrientLayout = verticalLegend ? 'vertical' : 'horizontal'
    }
    legendMark.layout.justifyContent =
      alignPosition === 'left' || alignPosition === 'top'
        ? 'flex-start'
        : alignPosition === 'right' || alignPosition === 'bottom'
        ? 'flex-end'
        : 'center'
    if (positionVertical) {
      legendMark.navOrientation = 'vertical'
      legendMark.maxCols = verticalLegend ? 1 : SIDE_HORIZONTAL_LEGEND_MAX_COLS
    } else if (verticalLegend) {
      legendMark.navOrientation = 'horizontal'
      legendMark.maxCols = 1
    } else {
      legendMark.navOrientation = 'horizontal'
      legendMark.maxRows = 1
    }
    options.direction = direction
    const legendFlexGap = direction === 'col' && verticalLegend ? 4 : 0
    options.padding = legendFlexGap
    // 底部横向图例按单行实际高度占位，避免独立子层留下不可见空白
    legendMark.crossPadding = getLegendChartGap(direction, legendFirst, verticalLegend)
    if (positionVertical) {
      enableSideLegendLayout(legendFirst, !verticalLegend)
    } else {
      enableHorizontalLegendText()
    }
    options.ratio = getLegendRatio(direction, legendFirst, verticalLegend, legendFlexGap)
    if (positionVertical !== verticalLegend) {
      const legendLayerSize = legendFirst ? options.ratio[0] : options.ratio[1]
      legendMark.size = Math.max(1, legendLayerSize - legendMark.crossPadding)
      if (verticalLegend) {
        // 方向与停靠边交叉时按真实可用高度计算单列行数，仅在确实放不下时启用分页
        Object.assign(legendMark, getMixVerticalLegendStyle(legendMark.size, verticalLegendLayout))
      }
    }
    if (legendFirst) {
      options.children.unshift(legendMark)
    } else {
      options.children.push(legendMark)
    }
    return options
  }
  if (legendOptions.alignBottom && vPosition === 'bottom') {
    // 水平左、中、右只改变横向对齐，底部图例统一使用相同的纵向留白
    clearLegendMainAxisMargin('col')
    options.padding = 0
    const chartView = options.children.find(child => child.key === 'chart')
    if (chartView) {
      chartView.margin = 0
    }
  }
  if (hPosition === 'center') {
    options.direction = 'col'
    legendMark.maxRows = 1
    if (vPosition === 'top') {
      legendMark.position = 'top'
      legendMark.crossPadding = getLegendChartGap('col', true)
      enableHorizontalLegendText()
      options.ratio = getLegendRatio('col', true)
      options.children.unshift(legendMark)
    }
    if (vPosition === 'bottom') {
      legendMark.position = 'bottom'
      legendMark.crossPadding = getLegendChartGap('col')
      enableHorizontalLegendText()
      options.ratio = getLegendRatio('col')
      options.children.push(legendMark)
    }
    return options
  }
  if (vPosition === 'center') {
    options.direction = 'row'
    legendMark.navOrientation = 'vertical'
    legendMark.maxCols = 1
    if (hPosition === 'left') {
      legendMark.position = 'left'
      legendMark.crossPadding = getLegendChartGap('row', true)
      enableSideLegendLayout(true)
      options.ratio = getLegendRatio('row', true)
      options.children.unshift(legendMark)
    }
    if (hPosition === 'right') {
      legendMark.position = 'right'
      legendMark.crossPadding = getLegendChartGap('row')
      enableSideLegendLayout(false)
      options.ratio = getLegendRatio('row')
      options.children.push(legendMark)
    }
    return options
  }
  legendMark.maxRows = 1
  if (vPosition === 'top') {
    legendMark.position = 'top'
    legendMark.crossPadding = getLegendChartGap('col', true)
    enableHorizontalLegendText()
    options.ratio = getLegendRatio('col', true)
    options.children.unshift(legendMark)
  }
  if (vPosition === 'bottom') {
    legendMark.position = 'bottom'
    legendMark.crossPadding = getLegendChartGap('col')
    enableHorizontalLegendText()
    options.ratio = getLegendRatio('col')
    options.children.push(legendMark)
  }
  if (hPosition === 'left') {
    legendMark.layout.justifyContent = 'flex-start'
  }
  if (hPosition === 'right') {
    legendMark.layout.justifyContent = 'flex-end'
  }
  return options
}
