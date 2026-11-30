import type { S2Options } from '@antv/s2'

export const TABLE_EDITOR_PROPERTY: EditorProperty[] = [
  'background-overall-component',
  'border-style',
  'basic-style-selector',
  'table-header-selector',
  'table-cell-selector',
  'title-selector',
  'tooltip-selector',
  'summary-selector',
  'function-cfg',
  'threshold',
  'scroll-cfg',
  'jump-set',
  'linkage'
]
export const TABLE_EDITOR_PROPERTY_INNER: EditorPropertyInner = {
  'border-style': ['all'],
  'background-overall-component': ['all'],
  'basic-style-selector': ['tableColumnMode', 'tableBorderColor', 'tableScrollBarColor', 'alpha'],
  'table-header-selector': [
    'tableHeaderBgColor',
    'tableTitleFontSize',
    'tableHeaderFontColor',
    'tableTitleHeight',
    'tableHeaderAlign',
    'showIndex',
    'indexLabel',
    'showColTooltip',
    'showHorizonBorder',
    'showVerticalBorder'
  ],
  'table-cell-selector': [
    'tableItemBgColor',
    'tableItemFontSize',
    'tableFontColor',
    'tableItemAlign',
    'tableItemHeight',
    'enableTableCrossBG',
    'tableItemSubBgColor',
    'showTooltip',
    'showHorizonBorder',
    'showVerticalBorder'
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
  'tooltip-selector': ['fontSize', 'color', 'backgroundColor', 'show'],
  'function-cfg': ['emptyDataStrategy'],
  threshold: ['tableThreshold']
}

export function limitTableFrozenRows(
  frozen: NonNullable<S2Options['frozen']>,
  dataRowCount: number,
  hasSummaryRow: boolean
) {
  // S2 排序按原始冻结数量切分数据，需先去除首尾重叠，再给总计行留一个位置。
  frozen.rowCount = Math.min(frozen.rowCount ?? 0, dataRowCount)
  const remainingRows = dataRowCount - frozen.rowCount
  const trailingDataRows = Math.min(frozen.trailingRowCount ?? 0, remainingRows)
  frozen.trailingRowCount = trailingDataRows + Number(hasSummaryRow)
}

export function getTableTooltipFields(type: string, xAxis: Axis[] = [], yAxis: Axis[] = []) {
  if (type === 'table-info') {
    // 明细表的列配置同时包含维度和指标。
    return xAxis
  }
  if (type === 'table-normal') {
    // 列隐藏只控制表格展示，提示仍可读取当前行的字段值。
    return [...xAxis, ...yAxis]
  }
  return []
}
