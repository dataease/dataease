import {
  Wallet,
  ShoppingCart,
  User,
  Coin,
  TrendCharts,
  PieChart,
  Goods,
  Tickets,
  DataAnalysis,
  ShoppingBag,
  Histogram,
  Medal,
  OfficeBuilding,
  Star,
  Shop,
  Discount,
  Box,
  Aim
} from '@element-plus/icons-vue'
import { defaults, uid, type Decoration } from './model'
import { COLOR_CASES, DEFAULT_COLOR_CASE } from '@/views/chart/components/editor/util/chart'

export const symbols = {
  Wallet,
  ShoppingCart,
  User,
  coin: Coin,
  rise: TrendCharts,
  PieChart,
  Goods,
  Tickets,
  DataAnalysis,
  ShoppingBag,
  columns: Histogram,
  Medal,
  OfficeBuilding,
  Star,
  Shop,
  Discount,
  Box,
  Aim
}
/**
 * 无维度时临时按指标显示，保留原配色供重新添加维度后使用
 */
export function iconColorMode(chart: ChartObj, icon: Decoration) {
  return icon.colorMode === 'dimension' && !chart.xAxis?.length ? 'series' : icon.colorMode
}

export function iconPalette(chart: ChartObj) {
  const colors = chart.customAttr.basicStyle?.colors
  return colors?.length ? colors : DEFAULT_COLOR_CASE.basicStyle.colors
}

export function iconColorFor(chart: ChartObj, icon: Decoration, field?: Axis, rowIndex = 0) {
  const mode = iconColorMode(chart, icon)
  if (mode === 'custom') return icon.color || defaults.icon.color
  if (mode !== 'series' && mode !== 'dimension')
    return chart.customAttr.basicStyle?.colors?.[0] || defaults.icon.color
  const colors = COLOR_CASES.find(c => c.value === icon.scheme)?.colors || iconPalette(chart)
  // 按维度使用结果行序号，分区内主副指标和整组图标共用同一色序
  const index =
    mode === 'dimension' ? rowIndex : field ? chart.yAxis.findIndex(f => uid(f) === uid(field)) : 0
  return colors?.[index % colors.length] || defaults.icon.color
}
