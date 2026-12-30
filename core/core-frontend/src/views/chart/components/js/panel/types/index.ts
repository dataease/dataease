import { useI18n } from '@/hooks/web/useI18n'

const { t } = useI18n()

export enum ChartRenderType {
  ANT_V = 'antv',
  ECHARTS = 'echarts',
  CUSTOM = 'custom'
}

export enum ChartLibraryType {
  G2_PLOT = 'g2plot',
  G2 = 'g2',
  L7_PLOT = 'l7plot',
  L7 = 'l7',
  ECHARTS = 'echarts',
  S2 = 's2',
  RICH_TEXT = 'rich-text',
  PICTURE_GROUP = 'picture-group',
  METRIC_BOARD = 'metric-board',
  INDICATOR = 'indicator'
}
export abstract class ChartWrapper<O> {
  chartInstance: O
  abstract render: () => any
  abstract destroy: () => any
}
/**
 * 原图表定义基类：每种图表在子类声明支持的轴、编辑项及特殊联动
 * ChartViewManager 继续负责注册，原编辑器读取这些能力；它不是某张图表的配置实例
 * 新增可选能力保留默认行为，普通图表和旧插件无需为接入规则共用另建注册入口
 */
export abstract class AbstractChartView {
  render: ChartRenderType
  library: ChartLibraryType
  name: string
  title: string
  // 能力默认关闭，避免新图例布局透传到未显式接入的图表
  legendCapabilities: LegendCapabilities = {
    orient: false,
    type: 'category',
    source: 'native'
  }
  /**
   * 整张图表的指标候选条件，由编辑器的候选列表与搜索结果消费
   * 未声明时保留原候选范围；不要把仅适用于某个轴的限制放到这里
   * 例如箱线图候选均须为原始数值，可与 yAxis.fieldFilter 共用一个对象
   */
  quotaFilter?: AxisFieldFilter
  /**
   * 是否开放字段汇总，由 QuotaItem 菜单和已选字段检查消费，默认 true
   * 箱线图、明细表、多维散点图使用原始数据，声明 false
   * 此属性只声明编辑能力，不直接改写字段已保存的 summary，也不修改后端聚合逻辑
   */
  summary = true
  /**
   * QuotaItem 是否在字段名称旁显示汇总名称，默认 true
   * 与是否允许修改汇总分开控制，明细表关闭汇总菜单但保留既有标签显示
   */
  showSummary = true
  /**
   * QuotaItem 是否显示快速计算入口，默认 true，字段或轴的既有额外限制仍生效
   * 原始数据图表及子弹图声明 false；不会清空历史配置中的 compareCalc
   */
  quickCalc = true
  /**
   * addAxis 事件是否附带当前完整指标列表 quotaData，默认 false
   * 仪表盘、水波图声明 true，供原事件处理器推导范围，不代表发起一次新查询
   */
  needsQuotaData = false
  /**
   * 新字段通过角色、重复和数量检查后，由编辑器在 addAxis 事件之前调用
   * 可原地修改 chart 实现必要联动，例如组合图左右轴绘制类型、区间日期升序
   * 未声明时不执行；普通读取及类型切换不调用，避免重写历史配置
   */
  onAxisChange?(chart: ChartObj, axis: AxisType): void
  /**
   * DimensionItem 修改字段格式并记录原有快照后，由编辑器调用
   * 可原地同步另一轴的日期格式；未声明时保持原字段事件流程
   */
  onFieldChange?(chart: ChartObj, field: AxisFieldChange): void
  /**
   * 用户切换到不同 type 前调用，可将当前图表专用设置还原为公共形式
   * 例如离开箱线图时恢复系列颜色键；同类型操作和普通读取不调用
   */
  onTypeLeave?(chart: ChartObj): void
  /**
   * 是否参与区间日期聚合开关的显示判断，默认 false
   * 区间条形图声明 true 后，任一值轴含维度时显示开关，日期类型另由轴规则保证
   * 与 summary 的指标汇总菜单不同，不直接更改图表的 aggregate 配置
   */
  supportsDateAggregate = false

  /** 编辑器开放的样式、高级等配置区域，沿用原能力声明，不保存具体配置值 */
  abstract properties: EditorProperty[]
  /** 各配置区域允许展示的内部选项，与 properties 配合控制原编辑面板 */
  abstract propertyInner: EditorPropertyInner
  /** 原数据面板可见的轴或操作区域，例如 xAxis、yAxis、drill、filter */
  abstract axis: AxisType[]
  /** 轴的名称及字段约束，公共规则函数从这里读取，实际已选字段保存在 ChartObj 中 */
  abstract axisConfig: AxisConfig
  abstract selectorSpec: EditorSelectorSpec
  /**
   * 新建及用户主动切换类型时装配该类图表的特殊默认值，不用于普通历史读取
   * 子类可能覆盖已有值或调整字段，不能用此方法代替历史配置的缺失值补齐
   * 公共缺省值由 normalizeChartConfig 补齐；子类按既有方式修改并返回原生 ChartObj
   * @param chart 当前图表配置，字段、样式及高级配置均沿用 DataEase 原结构
   * @param _operation 原入口传 create 或 type-change，供区分仅新建时的设置；旧插件的一参数实现继续可用
   */
  setupDefaultOptions(chart: ChartObj, _operation?: 'create' | 'type-change'): ChartObj {
    return chart
  }

  protected defaultData: any[]

  protected constructor(
    render: ChartRenderType,
    library: ChartLibraryType,
    name: string,
    defaultData?: any[]
  ) {
    this.render = render
    this.library = library
    this.name = name
    this.defaultData = defaultData
  }
}

export interface AntVDrawOptions<O> {
  /**
   * 生成的图表对象
   */
  chartObj: O
  /**
   * dom容器id
   */
  container: string
  /**
   * 数据库中的图表配置对象
   */
  chart: Chart
  /**
   * 事件回调函数
   * @param args 事件参数
   */
  action?: (...args: any[]) => any
}

export abstract class AntVAbstractChartView extends AbstractChartView {
  axisConfig: AxisConfig = {
    xAxis: {
      name: `${t('chart.drag_block_type_axis')} / ${t('chart.dimension')}`,
      type: 'd',
      allowEmpty: true
    },
    xAxisExt: {
      name: `${t('chart.chart_group')} / ${t('chart.dimension')}`,
      type: 'd',
      limit: 1,
      allowEmpty: true
    },
    extStack: {
      name: `${t('chart.stack_item')} / ${t('chart.dimension')}`,
      type: 'd',
      limit: 1,
      allowEmpty: true
    },
    yAxis: {
      name: `${t('chart.drag_block_value_axis')} / ${t('chart.quota')}`,
      type: 'q',
      limit: 1,
      allowEmpty: true
    }
  }
  selectorSpec: EditorSelectorSpec = {
    'misc-style-selector': {
      title: `${t('chart.size')}`
    },
    'dual-y-axis-selector': {
      title: `${t('chart.yAxis')}`
    },
    'x-axis-selector': {
      title: `${t('chart.xAxis')}`
    }
  }
  protected constructor(library: ChartLibraryType, name: string, defaultData?: any[]) {
    super(ChartRenderType.ANT_V, library, name, defaultData)
  }
}

/**
 * Echarts 图表的抽象类
 */
export abstract class EchartsChartView extends AbstractChartView {
  protected constructor(name: string, defaultData: any[]) {
    super(ChartRenderType.ECHARTS, ChartLibraryType.ECHARTS, name, defaultData)
  }
}
