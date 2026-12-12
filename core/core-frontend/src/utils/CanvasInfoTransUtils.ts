import { deepCopy } from '@/utils/utils'

// 报告保存筛选值，图表/字段及 SQL 参数关联始终使用当前画布配置。
const LIVE_REPORT_RELATION_KEYS = [
  'auto',
  'checkedFields',
  'checkedFieldsMap',
  'checkedFieldsMapArr',
  'checkedFieldsMapStart',
  'checkedFieldsMapEnd',
  'checkedFieldsMapArrNum',
  'checkedFieldsMapStartNum',
  'checkedFieldsMapEndNum',
  'treeCheckedList',
  'parameters',
  'parametersArr'
] as const

export function mergeReportFilterWithLive(
  liveFilter: Record<string, unknown>,
  filterInfo: string
): Record<string, unknown> {
  const merged = JSON.parse(filterInfo)
  LIVE_REPORT_RELATION_KEYS.forEach(key => {
    if (Object.prototype.hasOwnProperty.call(liveFilter, key)) {
      merged[key] = deepCopy(liveFilter[key])
    } else {
      // 当前配置已移除的关联不能从旧报告快照中恢复。
      delete merged[key]
    }
  })
  return merged
}

export default function defaultConditionTrans(canvasInfo) {
  const { reportFilterInfo, componentData } = canvasInfo
  const componentDataArray = JSON.parse(componentData)
  const allFilter = []
  const componentMap = {}
  // Tab 路径仅用于区分同名条件，不写入报告保存的 filterInfo。
  const filterLabels: Record<string, string> = {}
  const collect = (items: unknown, tabPath = '') => {
    if (!Array.isArray(items)) return
    items.forEach(item => {
      // 未配置的查询组件初始 propValue 为空字符串。
      if (!Array.isArray(item?.propValue)) return
      if (item.component === 'VQuery') {
        item.propValue.forEach(filterItem => {
          allFilter.push(filterItem)
          componentMap[filterItem.id] = item
          if (tabPath) filterLabels[filterItem.id] = `${tabPath} / ${filterItem.name}`
        })
      } else if (item.component === 'Group') {
        collect(item.propValue, tabPath)
      } else if (item.component === 'DeTabs') {
        item.propValue.forEach(tab => {
          collect(tab.componentData, [tabPath, tab.title].filter(Boolean).join(' / '))
        })
      }
    })
  }
  collect(componentDataArray)

  const allDefaultFilter = deepCopy(allFilter)
  if (reportFilterInfo) {
    allFilter.forEach((itemFilter, index) => {
      if (reportFilterInfo[itemFilter.id]) {
        allDefaultFilter.splice(
          index,
          1,
          mergeReportFilterWithLive(itemFilter, reportFilterInfo[itemFilter.id].filterInfo)
        )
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
