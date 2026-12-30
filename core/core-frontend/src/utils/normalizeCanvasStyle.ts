import { merge } from 'lodash-es'
import { deepCopy } from '@/utils/utils'
import {
  DEFAULT_COLOR_CASE_DARK,
  DEFAULT_COLOR_CASE_LIGHT,
  SENIOR_STYLE_SETTING_LIGHT
} from '@/views/chart/components/editor/util/chart'
import { formatterItem } from '@/views/chart/components/js/formatter'

export function normalizeCanvasStyle(style, resourceType: string) {
  const dvType = style.dvType || resourceType
  const setDefaultTransformScale = (
    key: 'tScale' | 'tScaleWidth' | 'tScaleHeight',
    fallback: number
  ) => {
    const currentScale = Number(style[key])
    if (Number.isFinite(currentScale) && currentScale > 0) {
      return
    }
    style[key] = Number.isFinite(fallback) && fallback > 0 ? fallback : 1
  }
  // 仪表板风格和旧模板整对象替换 canvasStyleData 时，可能缺少 transform 缩放字段
  // 仅补齐缺失或非法值，避免拖拽及缩放坐标变为 NaN，并保留已有合法配置
  setDefaultTransformScale('tScale', dvType === 'dataV' ? Number(style.scale) / 100 : 1)
  setDefaultTransformScale('tScaleWidth', dvType === 'dataV' ? Number(style.scaleWidth) / 100 : 1)
  setDefaultTransformScale('tScaleHeight', dvType === 'dataV' ? Number(style.scaleHeight) / 100 : 1)
  style.component = style.component || {}
  const isLightTheme = style.dashboard?.themeColor === 'light'
  const defaultColorCase = isLightTheme ? DEFAULT_COLOR_CASE_LIGHT : DEFAULT_COLOR_CASE_DARK
  style.component['chartColor'] = merge(
    deepCopy(defaultColorCase),
    style.component['chartColor'] || {}
  )
  const useLegacyDefaultLabelColor =
    style.component.chartColor.label?.color === DEFAULT_COLOR_CASE_LIGHT.label.color
  // 如果当前是深色主题 且使用了旧的默认label颜色 则将label颜色设置为深色主题的默认label颜色
  if (!isLightTheme && useLegacyDefaultLabelColor) {
    style.component.chartColor.label.color = DEFAULT_COLOR_CASE_DARK.label.color
  }
  style.component['seniorStyleSetting'] =
    style.component['seniorStyleSetting'] || deepCopy(SENIOR_STYLE_SETTING_LIGHT)
  style['component']['formatterItem'] =
    style['component']['formatterItem'] || deepCopy(formatterItem)
  return style
}
