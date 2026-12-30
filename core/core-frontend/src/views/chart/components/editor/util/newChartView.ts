import { normalizeChartConfig } from '@/views/chart/components/js/panel/common/config'
import { BASE_VIEW_CONFIG } from '@/views/chart/components/editor/util/chart'
import chartViewManager from '@/views/chart/components/js/panel'
import { ChartLibraryType } from '@/views/chart/components/js/panel/types'

/** Shared by manual insertion and the isolated authoring preview. */
export function createUserView(component, currentFont?: { name: string }) {
  // 新建时先归一化公共默认配置；传入图表类型会触发历史配置的兼容规则。
  const defaultConfig = normalizeChartConfig({})
  let newView = {
    ...defaultConfig,
    id: component.id,
    type: component.innerType,
    render: component.render,
    isPlugin: component.isPlugin,
    plugin: {
      isPlugin: component.isPlugin,
      staticMap: component.staticMap
    }
  } as unknown as ChartObj
  // 处理配置项默认值，不同图表的同一配置项默认值不同
  const chartViewInstance = chartViewManager.getChartView(newView.render, newView.type)
  if (chartViewInstance) {
    newView = chartViewInstance.setupDefaultOptions(newView, 'create')
    if (!component.isPlugin && chartViewInstance.library === ChartLibraryType.G2) {
      // 原有图表默认项装配完成后，仅让新建 G2 图表的轴线颜色跟随主题
      const axisStyles = [
        newView.customStyle?.xAxis,
        newView.customStyle?.yAxis,
        newView.customStyle?.yAxisExt
      ]
      axisStyles.forEach(axisStyle => {
        if (axisStyle?.axisLine) {
          axisStyle.axisLine.colorMode = 'theme'
        }
      })
    }
  }
  newView['title'] = component.name
  currentFont && (newView.customStyle.text.fontFamily = currentFont.name)
  return newView
}

export function createQueryView(component, filterStyle, title: string) {
  const { color, titleColor, labelColor, borderColor, bgColor, text, titleLayout, layout } =
    filterStyle || {}
  const newView = {
    ...JSON.parse(JSON.stringify(BASE_VIEW_CONFIG)),
    id: component.id,
    title: title,
    type: component.innerType,
    customStyle: {
      component: {
        show: true,
        color,
        titleShow: false,
        text,
        textColorShow: false,
        labelColor,
        borderColor,
        title: '',
        borderWidth: 1,
        bgColor,
        titleColor,
        titleLayout,
        layout,
        btnList: ['sure'],
        fontSize: '14',
        labelShow: true,
        fontWeight: '',
        fontStyle: '',
        fontSizeBtn: '14',
        fontWeightBtn: '',
        fontStyleBtn: '',
        queryConditionWidth: 227,
        nameboxSpacing: 8,
        placeholderShow: true,
        placeholderSize: 14,
        queryConditionSpacing: 16,
        queryConditionHeight: 32,
        labelColorBtn: '#ffffff',
        btnColor: '#3370ff'
      }
    }
  }
  return newView
}
