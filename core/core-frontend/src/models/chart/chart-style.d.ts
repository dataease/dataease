/**
 * 图表样式设置
 */
declare interface ChartStyle {
  /**
   * 标题样式设置
   */
  text: ChartTextStyle
  /**
   * 图例设置
   */
  legend: ChartLegendStyle
  /**
   * 横轴设置
   */
  xAxis: ChartAxisStyle
  /**
   * 值轴设置
   */
  yAxis: ChartAxisStyle
  /**
   * 副值轴设置
   */
  yAxisExt: ChartAxisStyle
  /**
   * 其他样式设置
   */
  misc: ChartMiscStyle
  background: {
    color: string
    alpha: string
  }
}

/**
 * 标题样式设置
 */
declare interface ChartTextStyle {
  /**
   * 显隐
   */
  show: boolean
  /**
   * 富文本标题是否已显式启用；历史富文本无此字段时默认不显示标题
   */
  richTextTitleEnabled?: boolean
  /**
   * 字体大小
   */
  fontSize: number
  /**
   * 颜色
   */
  color: string
  /**
   * 水平位置
   */
  hPosition: string
  /**
   * 垂直位置
   */
  vPosition: string
  /**
   * 斜体
   */
  isItalic: boolean
  /**
   * 加粗
   */
  isBolder: boolean
  /**
   * 备注显隐
   */
  remarkShow: boolean
  /**
   * 备注内容
   */
  remark: string
  /**
   * 备注背景颜色
   */
  remarkBackgroundColor: string
  /**
   * 字体
   */
  fontFamily: string
  /**
   * 字间距
   */
  letterSpace: string
  /**
   * 阴影
   */
  fontShadow: boolean
}

/**
 * 图例设置
 */
declare interface HeatmapLegendOptions {
  rangeMode?: 'auto' | 'custom'
  min?: number
  max?: number
  formatMode?: 'inherit' | 'custom'
  formatterCfg?: BaseFormatter
  prefix?: string
}

declare interface MapLegendOptions {
  formatMode?: 'legacy' | 'inherit' | 'custom'
  formatterCfg?: BaseFormatter
  prefix?: string
  syncTooltip?: boolean
  rangeLabels?: Record<string, string>
}

declare interface ChartLegendStyle {
  map?: MapLegendOptions
  heatmap?: HeatmapLegendOptions
  displayMode?: 'pagination' | 'tile'
  tileOverflow?: 'scroll' | 'adaptive'

  /**
   * 显隐
   */
  show: boolean
  /**
   * 水平位置
   */
  hPosition: string
  /**
   * 垂直位置
   */
  vPosition: string
  /**
   * 排列方向
   */
  orient: string
  /**
   * 图例形状
   */
  icon: string
  /**
   * 字体颜色
   */
  color: string
  /**
   * 字体大小
   */
  fontSize: number
  /**
   * 图例大小
   */
  size: number
  /**
   * 子弹图显示区间背景
   */
  showRange: true
  /**
   * 排序方式
   */
  sort: 'none' | 'asc' | 'desc' | 'custom'
  /**
   * 自定义排序
   */
  customSort: string[]
}

/**
 * 图表轴设置
 */
declare interface ChartAxisStyle {
  /**
   * 是否显示轴线
   */
  show: boolean
  /**
   * 轴线位置
   */
  position: string
  /**
   * 是否显示轴线标题名称
   */
  nameShow: boolean
  /**
   * 轴线标题名称
   */
  name: string
  /**
   * 轴线标题字体颜色
   */
  color: string
  /**
   * 轴线标题字体大小
   */
  fontSize: number
  /**
   * 轴线标签设置
   */
  axisLabel: AxisLabel
  /**
   * 轴线设置
   */
  axisLine: AxisLine
  /**
   * 网格线设置
   */
  splitLine: AxisLine
  /**
   *  轴值设置
   */
  axisValue: AxisValue
  /**
   * (值)轴线格式化设置
   */
  axisLabelFormatter: BaseFormatter
}
/**
 * 轴线标签
 */
declare interface AxisLabel {
  /** 仅在制作助手实测存在遮挡时，为可辨别的分类短标签预留空间 */
  fitCategories?: boolean
  /**
   * 显隐
   */
  show: boolean
  /**
   * 标签颜色
   */
  color: string
  /**
   * 字体大小
   */
  fontSize: number
  /**
   * 旋转角度
   */
  rotate: number
  /**
   * 格式化设置
   */
  formatter: string
  /**
   * 长度限制
   */
  lengthLimit: number
  /**
   * 刻度显示
   */
  showTick: boolean
}
/**
 * 轴线条设置
 */
declare interface AxisLine {
  /**
   * 轴线显示
   */
  show: boolean
  /**
   * 轴线颜色来源，缺失时按历史自定义颜色处理
   */
  colorMode?: 'theme' | 'custom'
  /**
   * 轴线样式设置
   */
  lineStyle: LineStyle
}
/**
 * 轴线条样式
 */
declare interface LineStyle {
  /**
   * 轴线颜色
   */
  color: string
  /**
   * 轴线线条宽度
   */
  width: number
  style: string
}
/**
 * 轴值设置
 */
declare interface AxisValue {
  /**
   * 自动轴值
   */
  auto: boolean
  /**
   * 最小值
   */
  min: number
  /**
   * 最大值
   */
  max: number
  /**
   * 刻度数
   */
  split: number
  /**
   * 刻度数
   */
  splitCount: number
}
/**
 * 其他样式设置
 */
declare interface ChartMiscStyle {
  /**
   * 名称显示
   */
  showName: boolean
  /**
   * 颜色
   */
  color: string
  /**
   * 字体大小
   */
  fontSize: number
  /**
   * 轴颜色
   */
  axisColor: string
  splitNumber: number
  axisLine: SplitAxisLine
  axisTick: SplitAxisTick
  axisLabel: SplitAxisLabel
  splitLine: SplitAxisLine
  splitArea: SplitSplitArea
  /**
   *  轴值设置
   */
  axisValue: AxisValue
}
declare interface SplitLineStyle {
  color: string
  width: number
  type: string
}
declare interface SplitAxisLine {
  show: boolean
  lineStyle: SplitLineStyle
}
declare interface SplitAxisTick {
  show: boolean
  length: number
  lineStyle: SplitLineStyle
}
declare interface SplitAxisLabel {
  show: boolean
  rotate: number
  margin: number
  color: string
  fontSize: string
  formatter: string
}
declare interface SplitSplitArea {
  show: boolean
}
