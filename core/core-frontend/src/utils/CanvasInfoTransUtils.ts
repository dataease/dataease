import { deepCopy } from '@/utils/utils'

export default function defaultConditionTrans(canvasInfo) {
  const { reportFilterInfo, componentData } = canvasInfo
  const componentDataArray = JSON.parse(componentData)
  const allFilter = []
  const componentMap = {}
  // Tab 路径只用于区分同名条件，不写入报告的 filterInfo。
  const filterLabels: Record<string, string> = {}
  const collect = (items: unknown, tabPath = '') => {
    if (!Array.isArray(items)) return
    items.forEach(item => {
      // 未配置的查询组件初始 propValue 为空字符串。
      if (!Array.isArray(item?.propValue)) return
      if (item.component === 'VQuery') {
        item.propValue.forEach(filter => {
          if (filter?.id == null) return
          allFilter.push(filter)
          componentMap[filter.id] = item
          if (tabPath) filterLabels[filter.id] = `${tabPath} / ${filter.name}`
        })
      } else if (item.component === 'Group') {
        collect(item.propValue, tabPath)
      } else if (item.component === 'DeTabs') {
        item.propValue.forEach(tab => {
          collect(tab?.componentData, [tabPath, tab?.title].filter(Boolean).join(' / '))
        })
      }
    })
  }
  collect(componentDataArray)

  const allDefaultFilter = deepCopy(allFilter)
  if (reportFilterInfo) {
    allFilter.forEach((itemFilter, index) => {
      if (reportFilterInfo[itemFilter.id]) {
        allDefaultFilter.splice(index, 1, JSON.parse(reportFilterInfo[itemFilter.id].filterInfo))
      }
    })
  }

  return {
    filterLabels,
    sourceFilter: allFilter,
    defaultFilter: allDefaultFilter,
    sourceDefaultFilter: deepCopy(allDefaultFilter),
    componentMap: componentMap
  }
}
