declare type EditorProperty =
  | 'background-overall-component'
  | 'border-style'
  | 'basic-style-selector'
  | 'symbolic-style-selector'
  | 'dual-basic-style-selector'
  | 'label-selector'
  | 'center-content-selector'
  | 'tooltip-selector'
  | 'x-axis-selector'
  | 'y-axis-selector'
  | 'dual-y-axis-selector'
  | 'title-selector'
  | 'legend-selector'
  | 'table-header-selector'
  | 'table-cell-selector'
  | 'table-total-selector'
  | 'text-selector'
  | 'misc-selector'
  | 'misc-style-selector'
  | 'function-cfg'
  | 'assist-line'
  | 'scroll-cfg'
  | 'threshold'
  | 'map-mapping'
  | 'jump-set'
  | 'linkage'
  | 'indicator-value-selector'
  | 'indicator-name-selector'
  | 'quadrant-selector'
  | 'map-symbolic-selector'
  | 'flow-map-line-selector'
  | 'flow-map-point-selector'
  | 'bubble-animate'
  | 'summary-selector'
  | 'bullet-graph-selector'
declare type EditorPropertyInner = {
  [key in EditorProperty]?: string[]
}

declare type EditorSelectorSpec = {
  [key in EditorProperty]?: {
    title: string
  }
}

declare type LegendType = 'category' | 'continuous' | 'dynamic'
declare type LegendSource = 'native' | 'custom'
declare interface LegendCapabilities {
  orient: boolean
  type: LegendType
  source: LegendSource
}
/**
 * 轴类型
 */
declare type AxisType =
  | 'xAxis'
  | 'yAxis'
  | 'xAxisExt'
  | 'xAxisExtRight'
  | 'yAxisExt'
  | 'extBubble'
  | 'drill'
  | 'filter'
  | 'extStack'
  | 'extLabel'
  | 'extTooltip'
  | 'area'
  | 'flowMapStartName'
  | 'flowMapEndName'
  | 'extColor'
  | 'drillFields'
/**
 * 按 DataEase 轴名称声明该类图表的编辑规则，由原图表类的 axisConfig 提供
 * 这里描述“允许选什么”，实际选中的字段仍保存在 ChartObj.xAxis/yAxis 等数组中
 */
declare type AxisConfig = {
  [key in AxisType]?: AxisSpec
}
/**
 * 单个轴的编辑能力，供拖入、切换图表及历史字段检查共用
 * 不写入某张图表的持久化配置，也不代替后端字段权限与查询校验
 */
declare type AxisSpec = {
  /**
   * 轴名称
   */
  name: string
  /**
   * 字段角色限制：q 为指标、d 为维度，未声明时不按角色限制
   * fieldFilter.alternatives 存在时，由其中的角色组合替代此单一限制
   */
  type?: 'q' | 'd'
  /**
   * 该轴的数量上限，0 或未声明表示不限制；条件数量限制见 limitWhen
   * 原 checkFieldIsAllowEmpty 对必填轴还用此值判断所需数量，不是独立的 min/max 模型
   */
  limit?: number
  /**
   * 是否允许同一字段 ID 重复加入该轴，未声明时不允许
   */
  duplicate?: boolean
  /**
   * 轴提示
   */
  tooltip?: string
  /**
   * 是否允许轴为空，继续由原有空图表检查消费，不在公共历史规则检查中删改字段
   */
  allowEmpty?: boolean
  /**
   * 该轴的物理类型、记录数等附加条件，未声明时仅检查原有 type 等约束
   * 拖入、切换和历史检查使用此属性；整张图表的候选列表另由 quotaFilter 控制
   * 若二者条件相同，可像箱线图一样引用同一个 AxisFieldFilter 对象
   */
  fieldFilter?: AxisFieldFilter
  /**
   * 指定轴有字段时，使用这里的 limit 替代当前轴的常规 limit
   * 例如折线图 yAxis 设置 { axis: 'xAxisExt', limit: 1 }，有拆分维度时仅允许一个指标
   * 条件不成立时回到常规 limit；不要用它表达需要修改其他样式的联动
   */
  limitWhen?: {
    /** 用来判断“是否已选字段”的另一个轴 */
    axis: AxisType
    /** 条件成立时当前轴允许的字段数，0 表示不限制 */
    limit: number
  }
  /**
   * 当前字段须与指定轴的首字段保持 groupType 一致，维度还须 deType 相同
   * 指定轴为空或未传当前图表时不检查，不限制两边指标的具体物理类型相同
   * 用于区间条形图的起止轴，避免一端为日期维度、另一端为数值指标
   */
  sameTypeAs?: AxisType
  /**
   * 当前轴开放的汇总菜单：未声明使用公共规则，false 或空数组不提供汇总选项
   * 字符串数组会与字段本来支持的汇总方式取交集，例如 ['sum', 'avg']
   * 这是能力声明，不是字段选中的 summary 值；整张图表还可通过 summary=false 关闭汇总
   */
  summary?: false | string[]
}
/**
 * 可复用的字段筛选条件，供 AxisSpec.fieldFilter 或 AbstractChartView.quotaFilter 引用
 * 已声明的条件须同时满足，alternatives 内的候选规则满足任意一个即可
 * 可选属性未声明时不增加该项限制；错误只返回国际化键，由编辑器负责提示
 */
declare interface AxisFieldFilter {
  /** 允许的 deType，例如 [2, 3] 表示整数、小数；不是维度/指标角色 */
  deTypes?: number[]
  /** true 时排除 originName 为 * 的原始记录数，未声明或 false 时不排除 */
  excludeCount?: boolean
  /** 排除指定字段 ID，比较前统一转字符串；例如 ['-1'] 排除明细表不支持的内置记录数 */
  excludeIds?: string[]
  /** 替代轴 type 的角色选择，例如 [{ type: 'q' }, { type: 'd', deTypes: [1] }] 允许指标或日期维度 */
  alternatives?: {
    /** 本分支允许的字段角色，q 为指标、d 为维度 */
    type: 'q' | 'd'
    /** 本分支允许的物理类型，未声明表示不额外限制 */
    deTypes?: number[]
  }[]
  /** 附加条件不匹配时返回的国际化键，例如 chart.error_not_number；不填直接展示的中文 */
  errorMessage: string
}
/**
 * 图表编辑表单
 */
declare interface ChartEditorForm<T> {
  /**
   * 属性表单
   */
  data: T
  /**
   * 是否拉取数据
   */
  requestData: boolean
  /**
   * 是否渲染图表
   */
  render: boolean
  /**
   * 子属性
   */
  prop?: string
}
/**
 * 轴编辑表单
 */
declare interface AxisEditForm {
  /**
   * 轴类型
   */
  axisType: AxisType
  /**
   * 变更内容
   */
  axis: Axis[]
  /**
   * 变更类型
   */
  editType: 'add' | 'remove' | 'update'
}

/**
 * DimensionItem 发给编辑器的字段格式变更，由 onFieldChange 钩子接收
 * 只摘取区间日期联动需要的已有事件属性，不是新增的图表保存结构
 */
declare interface AxisFieldChange {
  /** 原事件名称 quota/quotaExt 分别对应 yAxis/yAxisExt；不是 AxisType 中的轴名称 */
  axisType?: string
  /** 沿用字段 dateStyle 的日期显示粒度，区间图将其同步给另一端 */
  dateStyle?: string
  /** 沿用字段 datePattern 的日期显示格式，区间图将其同步给另一端 */
  datePattern?: string
}
