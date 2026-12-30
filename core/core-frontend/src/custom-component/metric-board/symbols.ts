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
import { ref } from 'vue'
import { createSharedComposable, useMutationObserver } from '@vueuse/core'
import { colorStringToHex, getCSSVariable } from '@/utils/color'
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

/**
 * 取色器需要实际色值，画布与面板共用一次系统主题监听
 */
export const useMetricPrimaryColor = createSharedComposable(() => {
  const root = document.documentElement
  const readColor = () => {
    const color = getCSSVariable(root).trim()
    return colorStringToHex(color) || color
  }
  const primary = ref(readColor())
  useMutationObserver(
    root,
    () => {
      primary.value = readColor()
    },
    { attributes: true, attributeFilter: ['style', 'class'] }
  )
  return primary
})

export function iconPalette(chart: ChartObj) {
  const colors = chart.customAttr.basicStyle?.colors
  return colors?.length ? colors : DEFAULT_COLOR_CASE.basicStyle.colors
}

export function iconColorFor(chart: ChartObj, icon: Decoration, field?: Axis, rowIndex = 0) {
  const mode = iconColorMode(chart, icon)
  if (mode === 'custom') return icon.color || defaults.icon.color
  if (mode !== 'series' && mode !== 'dimension') return 'var(--ed-color-primary, #3370ff)'
  const colors = COLOR_CASES.find(c => c.value === icon.scheme)?.colors || iconPalette(chart)
  // 按维度使用结果行序号，分区内主副指标和整组图标共用同一色序
  const index =
    mode === 'dimension' ? rowIndex : field ? chart.yAxis.findIndex(f => uid(f) === uid(field)) : 0
  return colors?.[index % colors.length] || defaults.icon.color
}
