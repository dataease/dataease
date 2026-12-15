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
  // 获取所有查询条件
  const collect = items =>
    items.forEach(item => {
      if (item.component === 'VQuery' && Array.isArray(item.propValue)) {
        item.propValue.forEach(filterItem => {
          componentMap[filterItem.id] = item
        })
        Array.prototype.push.apply(allFilter, item.propValue)
      } else if (item.component === 'Group') {
        collect(item.propValue || [])
      } else if (item.component === 'DeTabs') {
        item.propValue?.forEach(tab => collect(tab.componentData || []))
      }
    })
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
    sourceFilter: allFilter,
    defaultFilter: allDefaultFilter,
    sourceDefaultFilter: deepCopy(allDefaultFilter),
    componentMap: componentMap
  }
}
