/**
 * 图表字段检查：读取各图表的 axisConfig，供候选、拖入、切换和取数入口复用
 * 例如某轴 limit 为 1，却选了两个指标，getChartAxisErrors 会返回数量超限提示
 * 本文件只返回检查结果，不删除字段、不修改配置；提示和字段操作由原调用方负责
 */

/**
 * 字段判断实际需要的 Axis 子集，复用原生字段 ID、物理类型 deType 和角色 groupType
 * 不另建字段模型，方便候选列表和已选字段使用同一检查
 */
type RuleField = Pick<Axis, 'deType' | 'id' | 'groupType'> & {
  /** 原字段名，* 表示记录数，供箱线图等排除原始记录数 */
  originName?: string
  /** 当前汇总方式，空字符串表示不应再次聚合的计算字段 */
  summary?: string
}

/**
 * 判断字段是否符合声明的附加条件，未提供 filter 时不增加限制
 * 候选列表与轴校验共用此函数；不检查轴数量、不修改字段、不提示或发送事件
 */
export function matchesAxisFieldFilter(field: RuleField, filter?: AxisFieldFilter): boolean {
  if (!filter) return true
  if (filter.deTypes && !filter.deTypes.includes(field.deType)) return false
  if (filter.excludeCount && field.originName === '*') return false
  if (filter.excludeIds?.includes(String(field.id))) return false

  // 混合角色轴满足任意一个分支即可，例如“指标或日期维度”
  if (filter.alternatives) {
    for (const rule of filter.alternatives) {
      if (rule.type !== field.groupType) continue
      if (rule.deTypes && !rule.deTypes.includes(field.deType)) continue
      return true
    }
    return false
  }
  return true
}

/**
 * 返回字段违反的首条规则的国际化键，通过时返回 undefined
 * 混合角色轴使用 alternatives 替代单一 type；sameTypeAs 需要传入当前 chart
 * 只读判断，不删除字段；编辑器根据普通读取、拖入或切换操作决定如何提示和处理
 */
export function getAxisFieldError(
  field: RuleField,
  spec: AxisSpec,
  chart?: ChartObj
): string | undefined {
  if (!spec.fieldFilter?.alternatives && spec.type && field.groupType !== spec.type) {
    return spec.type === 'd' ? 'chart.error_q_2_d' : 'chart.error_d_2_q'
  }
  if (!matchesAxisFieldFilter(field, spec.fieldFilter)) return spec.fieldFilter.errorMessage
  const otherAxisField = spec.sameTypeAs && chart?.[spec.sameTypeAs]?.[0]
  if (!otherAxisField) return
  const differentRole = field.groupType !== otherAxisField.groupType
  const differentDimensionType = field.groupType === 'd' && field.deType !== otherAxisField.deType
  if (differentRole || differentDimensionType) {
    return 'chart.error_bar_range_axis_type_not_equal'
  }
}

/**
 * 根据当前图表计算此轴的字段上限，供拖入、切换和历史检查共用
 * limitWhen 条件成立时替代常规 limit，0 与未声明都表示不限制
 */
export function getAxisLimit(spec: AxisSpec, chart: ChartObj): number {
  if (spec.limitWhen && chart[spec.limitWhen.axis]?.length) {
    return spec.limitWhen.limit
  }
  return spec.limit || 0
}

/**
 * 返回 QuotaItem 可显示、可选择的汇总方式，并供历史字段检查复用
 * 先按原字段类型和记录数计算，再与轴的 summary 白名单取交集
 * enabled 为整张图表的汇总开关；计算字段 summary 为空字符串时不再次聚合
 * 只返回菜单能力，不为原始数据图表清除已保存的汇总值
 */
export function getAxisSummaries(field: RuleField, spec?: AxisSpec, enabled = true): string[] {
  if (!enabled || spec?.summary === false || field.summary === '') return []
  let summaries: string[]
  if (String(field.id) === '-1') {
    summaries = ['count']
  } else if ([0, 1, 5, 7].includes(field.deType)) {
    summaries = ['count', 'count_distinct']
  } else {
    summaries = ['sum', 'avg', 'max', 'min', 'stddev_pop', 'var_pop', 'count', 'count_distinct']
  }

  const allowedSummaries = spec?.summary
  if (Array.isArray(allowedSummaries)) {
    return summaries.filter(value => allowedSummaries.includes(value))
  }
  return summaries
}

/**
 * 检查当前已选字段，返回轴名称和错误国际化键，供编辑器和画布执行入口共用
 * 覆盖角色、附加条件、跨轴一致性、数量、重复和已有汇总方式，不修改历史配置
 * 空轴、字段是否仍存在于数据集、查询权限继续由原调用链检查
 */
export function getChartAxisErrors(
  chart: ChartObj,
  definition: {
    axisConfig: AxisConfig
    summary?: boolean
  }
): { axis: AxisType; message: string }[] {
  // 尚未注册或没有轴声明的旧插件继续使用原流程，不凭空增加约束
  if (!definition?.axisConfig) return []
  const errors: { axis: AxisType; message: string }[] = []
  for (const axis of Object.keys(definition.axisConfig) as AxisType[]) {
    const spec = definition.axisConfig[axis]
    const fields: Axis[] = chart[axis] || []
    const limit = getAxisLimit(spec, chart)
    if (limit && fields.length > limit) {
      errors.push({ axis, message: 'chart.axis_limit_invalid' })
    }
    const ids = new Set()
    for (const field of fields) {
      const message = getAxisFieldError(field, spec, chart)
      if (message) errors.push({ axis, message })
      if (!spec.duplicate && ids.has(field.id)) {
        errors.push({ axis, message: 'chart.axis_duplicate_invalid' })
      }
      ids.add(field.id)
      const summaries = getAxisSummaries(field, spec, definition.summary !== false)
      if (
        field.groupType === 'q' &&
        summaries.length &&
        field.summary &&
        !summaries.includes(field.summary)
      ) {
        errors.push({ axis, message: 'chart.axis_summary_invalid' })
      }
    }
  }
  return errors
}
