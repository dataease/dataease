import { cloneDeep } from 'lodash-es'
import {
  DARK_THEME_DASHBOARD_BACKGROUND,
  LIGHT_THEME_DASHBOARD_BACKGROUND
} from '@/utils/canvasStyle'
import {
  DEFAULT_TAB_COLOR_CASE_DARK,
  DEFAULT_TAB_COLOR_CASE_LIGHT
} from '@/views/chart/components/editor/util/chart'
import {
  PANEL_CHART_INFO_DARK,
  PANEL_CHART_INFO_LIGHT
} from '@/views/chart/components/editor/util/dataVisualization'
import type { NativeCanvasSnapshot } from './nativeCanvas'

// Apply page-level defaults before explicit page and instance changes in the same proposal.
// Keep the existing number-format policy when switching themes, as in OverallSetting.
export function applyAuthoringPageTheme(snapshot: NativeCanvasSnapshot, theme: unknown) {
  if (theme !== 'light' && theme !== 'dark') return
  const canvas = snapshot.canvasStyleData
  if (canvas.dashboard.themeColor === theme) return
  const light = theme === 'light'
  const { chartTitle, chartCommonStyle, chartColor, filterStyle, seniorStyleSetting } = light
    ? PANEL_CHART_INFO_LIGHT
    : PANEL_CHART_INFO_DARK
  canvas.dashboard.themeColor = theme
  canvas.backgroundColorSelect = true
  canvas.backgroundColor = light
    ? LIGHT_THEME_DASHBOARD_BACKGROUND
    : DARK_THEME_DASHBOARD_BACKGROUND
  Object.assign(
    canvas.component,
    cloneDeep({
      chartCommonStyle,
      chartTitle,
      chartColor,
      filterStyle,
      seniorStyleSetting,
      tabStyle: light ? DEFAULT_TAB_COLOR_CASE_LIGHT : DEFAULT_TAB_COLOR_CASE_DARK
    })
  )
}
