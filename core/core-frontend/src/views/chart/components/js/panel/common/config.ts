/**
 * 图表默认值入口：新建、加载、复制和渲染共用，返回补齐缺失项后的副本
 * 例如 label.show 已为 false 时保持关闭，缺少 label.fontSize 时才补默认字号
 * 不解析后端 JSON、不分配 ID、不删除字段；图表专用的新建和切换逻辑仍由图表类负责
 */
import { cloneDeep, isPlainObject } from 'lodash-es'
import { BASE_VIEW_CONFIG, initBoxPlotLabels } from '@/views/chart/components/editor/util/chart'

/**
 * dvMain 和图表渲染入口共用，先按图表类型准备默认值，再补齐缺失配置
 * 新建入口传 {} 时取得公共默认配置；已有图表带 type 时会应用对应的历史缺省规则
 * 顶层 customAttr/customStyle/senior 的 null 表示未配置，移动配置的 null 表示继承
 * 不调用 setupDefaultOptions，避免回读历史配置时覆盖用户设置
 */
export function normalizeChartConfig<T extends Partial<ChartObj>>(source: T): T {
  // 损坏配置由后端返回错误占位，不能补默认值伪装成可保存的新图表
  if (source.configError) return cloneDeep(source)
  // VQuery 的 customStyle 是查询组件自己的结构，不填充图表样式
  if (source.type === 'VQuery') return cloneDeep(source)

  const defaults = getChartDefaults(source)
  const result: Record<string, unknown> = fillChartDefaults(source, defaults)
  for (const key of ['customAttr', 'customStyle', 'senior']) {
    if (result[key] === null) {
      result[key] = cloneDeep(defaults[key])
    }
  }
  const chart = result as T
  if (chart.type === 'box-plot' && isPlainObject(chart.customAttr)) {
    initBoxPlotLabels(chart.customAttr, chart.customStyle?.yAxis)
  }
  return chart
}

/**
 * 准备缺失属性的回填值：以下图表类型分支用于历史兼容，不是新建初始化
 * 必须在公共补齐之前读取原配置，才能判断旧配置缺少哪些属性
 * 这里只修改默认值副本，已有值由 fillChartDefaults 优先保留，不修改 BASE_VIEW_CONFIG
 */
function getChartDefaults(source: Partial<ChartObj>) {
  const defaults = cloneDeep(BASE_VIEW_CONFIG)
  // 历史兼容：旧指标卡使用指标与名称各自的透明度，补入统一 alpha 会改变原效果
  // 仅移除候选默认值，原配置已保存的统一 alpha 仍保留
  if (source.type === 'indicator') {
    delete defaults.customAttr.basicStyle.alpha
    return defaults
  }
  if (!['table-info', 'table-normal', 'table-pivot'].includes(source.type)) return defaults

  // 历史兼容：旧表格缺少合并设置时保持不合并，已保存的 true/false 不受影响
  // 新建入口先用 {} 取得公共默认值 true，再设置图表类型，不走这里的旧配置缺省规则
  defaults.customAttr.tableCell.mergeCells = false
  if (source.type !== 'table-pivot') return defaults

  // 历史兼容：旧透视表没有此标记时，继续由渲染逻辑按行维度生成小计范围
  defaults.customAttr.tableTotal.row.subTotalsDimensionsNew = false
  const header = source.customAttr?.tableHeader
  if (!header || header.tableHeaderColBgColor !== undefined) return defaults

  // 历史兼容：旧透视表只有一套表头样式，列头和角头继承它
  // 用户已明确设置的列头、角头属性仍优先，不能用当前公共默认样式覆盖旧效果
  const align = header.tableHeaderAlign === 'custom' ? 'left' : header.tableHeaderAlign
  defaults.customAttr.tableHeader = fillChartDefaults(
    {
      ...defaults.customAttr.tableHeader,
      tableHeaderColBgColor: header.tableHeaderBgColor,
      tableHeaderColFontColor: header.tableHeaderFontColor,
      tableTitleColFontSize: header.tableTitleFontSize,
      tableHeaderColAlign: align,
      isColBolder: header.isBolder,
      isColItalic: header.isItalic,
      tableHeaderCornerBgColor: header.tableHeaderBgColor,
      tableHeaderCornerFontColor: header.tableHeaderFontColor,
      tableTitleCornerFontSize: header.tableTitleFontSize,
      tableHeaderCornerAlign: align,
      isCornerBolder: header.isBolder,
      isCornerItalic: header.isItalic
    },
    defaults.customAttr.tableHeader
  )
  return defaults
}

/**
 * 只补 undefined，保留 false、0、空字符串、空数组、显式 null 和未知键
 * 数组作为整体保留，避免按下标合并字段或颜色；返回副本，不修改输入和默认常量
 * @param source 当前配置或其子对象，不要求已经包含全部默认项
 * @param defaults 该层默认对象，仅在 source 对应键为 undefined 时补入
 */
export function fillChartDefaults<T>(source: T, defaults: unknown): T {
  const result = cloneDeep(source)
  if (!isPlainObject(result) || !isPlainObject(defaults)) return result
  for (const [key, value] of Object.entries(defaults)) {
    if (result[key] === undefined) {
      result[key] = cloneDeep(value)
    } else if (isPlainObject(result[key]) && isPlainObject(value)) {
      result[key] = fillChartDefaults(result[key], value)
    }
  }
  return result as T
}
