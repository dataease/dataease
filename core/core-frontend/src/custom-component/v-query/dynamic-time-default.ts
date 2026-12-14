import type { ManipulateType } from 'dayjs'
import { getCustomTime, getDynamicRange } from './time-format'
import { getCustomRange } from './time-format-dayjs'

export interface DynamicTimeConfig {
  displayType: string
  timeType: string
  defaultValueCheck: boolean
  defaultValue: Date | Date[]
  selectValue: Date | Date[]
  relativeToCurrent: string
  relativeToCurrentRange: string
  timeNum: number
  relativeToCurrentType: ManipulateType
  around: string
  arbitraryTime: Date
  timeGranularity: string
  timeNumRange: number
  relativeToCurrentTypeRange: ManipulateType
  aroundRange: string
  arbitraryTimeRange: Date
  timeGranularityMultiple: string
}

export function getDynamicTimeDefault(config: DynamicTimeConfig): Date | [Date, Date] {
  if (+config.displayType === 1) {
    const range = getDynamicRange(config)
    if (!range) throw new Error(`Invalid dynamic time: ${config.relativeToCurrent}`)
    return new Date(range[0])
  }
  if (config.relativeToCurrentRange && config.relativeToCurrentRange !== 'custom') {
    return getCustomRange(config.relativeToCurrentRange)
  }
  const start = getCustomTime(
    config.timeNum,
    config.relativeToCurrentType,
    config.timeGranularity,
    config.around,
    config.arbitraryTime,
    config.timeGranularityMultiple,
    'start-panel'
  )
  const end = getCustomTime(
    config.timeNumRange,
    config.relativeToCurrentTypeRange,
    config.timeGranularity,
    config.aroundRange,
    config.arbitraryTimeRange,
    config.timeGranularityMultiple,
    'end-panel'
  )
  if (!start || !end) throw new Error('Invalid dynamic time range')
  return [start, end]
}

interface QueryCanvasComponent {
  component: string
  // 未配置的查询组件落库为字符串 ''
  propValue?: any
}

export function initializeDynamicTimeDefaults(components: QueryCanvasComponent[]) {
  if (!Array.isArray(components)) return
  components.forEach(component => {
    if (component.component === 'VQuery') {
      if (!Array.isArray(component.propValue)) return
      component.propValue.forEach((config: DynamicTimeConfig) => {
        if (
          config.defaultValueCheck &&
          config.timeType === 'dynamic' &&
          [1, 7].includes(+config.displayType)
        ) {
          const value = getDynamicTimeDefault(config)
          config.defaultValue = value
          config.selectValue = Array.isArray(value) ? [...value] : value
        }
      })
    } else if (component.component === 'Group') {
      if (!Array.isArray(component.propValue)) return
      initializeDynamicTimeDefaults(component.propValue)
    } else if (component.component === 'DeTabs') {
      if (!Array.isArray(component.propValue)) return
      component.propValue.forEach(tab => initializeDynamicTimeDefaults(tab?.componentData))
    }
  })
}
