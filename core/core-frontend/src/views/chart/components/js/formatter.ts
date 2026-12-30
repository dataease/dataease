import { find, merge } from 'lodash-es'
import { useI18n } from '@/hooks/web/useI18n'
import { getLocale } from '@/utils/utils'

const { t } = useI18n()

// 保持格式化模块独立，避免图表默认配置初始化时形成循环依赖
const parseChartConfig = <T>(value: T | JSONString<T>): T => {
  if (typeof value !== 'string') {
    return value as T
  }
  return JSON.parse(value) as T
}

export const isEnLocal = !['zh', 'zh-cn', 'zh-CN', 'tw'].includes(getLocale())

export const formatterItem = {
  type: 'auto', // auto,value,percent
  unitLanguage: isEnLocal ? 'en' : 'ch',
  unit: 1, // 换算单位
  suffix: '', // 单位后缀
  decimalCount: 2, // 小数位数
  thousandSeparator: true // 千分符
}

// 单位list
export const unitType = [
  { name: t('chart.unit_none'), value: 1 },
  { name: t('chart.unit_thousand'), value: 1000 },
  { name: t('chart.unit_ten_thousand'), value: 10000 },
  { name: t('chart.unit_million'), value: 1000000 },
  { name: t('chart.unit_hundred_million'), value: 100000000 }
]
export const unitEnType = [
  { name: 'None', value: 1 },
  { name: 'Thousand (K)', value: 1000 },
  { name: 'Million (M)', value: 1000000 },
  { name: 'Billion (B)', value: 1000000000 }
]

export function getUnitTypeList(
  language: string | Partial<Pick<BaseFormatter, 'unitLanguage' | 'explicitUnitLanguage'>>
) {
  // Style forms normally pass their initialized language. Series selectors can also receive a raw format.
  const lang =
    typeof language === 'object' && language
      ? isEnLocal && !language.explicitUnitLanguage
        ? 'en'
        : language.unitLanguage
      : language
  if (lang === 'ch') {
    return unitType
  }
  return unitEnType
}

export function getUnitTypeValue(lang, value) {
  const list = getUnitTypeList(lang)
  const item = find(list, l => l.value === value)
  if (item) {
    return value
  }
  return 1
}

export function initFormatCfgUnit(cfg) {
  if (!cfg) return
  if (cfg.unitLanguage === undefined) cfg.unitLanguage = 'ch'
  if (isEnLocal && !cfg.explicitUnitLanguage) cfg.unitLanguage = 'en'
  onChangeFormatCfgUnitLanguage(cfg, cfg.unitLanguage)
}

export function onChangeFormatCfgUnitLanguage(cfg, lang) {
  const unitLanguage = isEnLocal && !cfg.explicitUnitLanguage ? 'en' : lang
  cfg.unit = getUnitTypeValue(unitLanguage, cfg.unit)
}

// 格式化方式
export const formatterType = [
  { name: 'value_formatter_auto', value: 'auto' },
  { name: 'value_formatter_value', value: 'value' },
  { name: 'value_formatter_percent', value: 'percent' }
]

// Only the generated automatic count axis opts in. A subsequent change of
// aggregation, quick calculation, unit or manual scale restores ordinary ticks.
export function wholeCountAxis(
  axis: DeepPartial<ChartAxisStyle>,
  fields?: (Axis & { compareCalc?: { type?: string } })[]
) {
  const format = axis.axisLabelFormatter
  return (
    format?.wholeCountTicks === true &&
    format.type === 'auto' &&
    format.unit === 1 &&
    axis.axisValue?.auto !== false &&
    !!fields?.length &&
    fields.every(
      f =>
        (f.summary === 'count' || f.summary === 'count_distinct') &&
        (!f.compareCalc?.type || f.compareCalc.type === 'none')
    )
  )
}

// Filter impossible values before the layout measures and samples ticks.
// Hiding only their text can leave a short chart with one visible number.
export function countAxisTicks(axis: DeepPartial<ChartAxisStyle>, chart: Chart) {
  return wholeCountAxis(axis, chart.yAxis)
    ? { tickFilter: (tick: number | string) => Number.isInteger(Number(tick)) }
    : {}
}

export function valueAxisTick(
  value: number | string,
  axis: DeepPartial<ChartAxisStyle>,
  chart: Chart
) {
  if (
    wholeCountAxis(axis, chart.yAxis) &&
    Number.isFinite(Number(value)) &&
    !Number.isInteger(Number(value))
  )
    return ''
  return valueFormatter(value, axis.axisLabelFormatter)
}

export function valueFormatter(value, formatter) {
  if (value === null || value === undefined) {
    // 展示层统一用空文本表示空值，避免不同渲染器将 null 字符串化
    return ''
  }
  // 1.unit 2.decimal 3.thousand separator and suffix
  let result
  if (formatter.type === 'auto') {
    result = transSeparatorAndSuffix(transUnit(value, formatter), formatter)
  } else if (formatter.type === 'value') {
    result = transSeparatorAndSuffix(
      transDecimal(transUnit(value, formatter), formatter),
      formatter
    )
  } else if (formatter.type === 'percent') {
    value = value * 100
    result = transSeparatorAndSuffix(transDecimal(value, formatter), formatter)
  } else {
    result = value
  }
  return result
}

function transUnit(value, formatter) {
  initFormatCfgUnit(formatter)
  const source = formatter.sourceUnit || 1
  const result = value / (formatter.unit / source)
  if (formatter.type === 'auto' && formatter.unit !== source) {
    // 自动格式化做单位换算时去掉 JS 浮点运算尾差
    return Number(result.toPrecision(15))
  }
  return result
}

function transDecimal(value, formatter) {
  const resultV = retain(value, formatter.decimalCount) as string
  if (Object.is(parseFloat(resultV), -0)) {
    return resultV.slice(1)
  }
  return resultV
}

function retain(value, n) {
  if (!n) return Math.round(value)
  const tran = Math.round(value * Math.pow(10, n)) / Math.pow(10, n)
  let tranV = tran.toString()
  // 遇到科学计数法时用 toFixed(n) 转成普通小数字符串
  if (/e/i.test(tranV)) {
    tranV = tran.toFixed(n)
  }
  const newVal = tranV.indexOf('.')
  if (newVal < 0) {
    tranV += '.'
  }
  for (let i = tranV.length - tranV.indexOf('.'); i <= n; i++) {
    tranV += '0'
  }
  return tranV
}

function transSeparatorAndSuffix(value, formatter) {
  let str = value + ''
  if (str.match(/^(\d)(\.\d)?e-(\d)/)) {
    str = value.toFixed(18).replace(/\.?0+$/, '')
  }
  if (formatter.thousandSeparator) {
    const thousandsReg = /(\d)(?=(\d{3})+$)/g
    const numArr = str.split('.')
    numArr[0] = numArr[0].replace(thousandsReg, '$1,')
    str = numArr.join('.')
  }
  return str + formattedUnit(formatter)
}

/**
 * 使用换算后的配置生成单位，供分段设置数值样式时复用
 */
export function formattedUnit(formatter) {
  if (formatter.type === 'percent') return '%'
  let str = ''
  const unit = formatter.unit

  if (formatter.unitLanguage === 'ch') {
    if (formatter.explicitUnitLanguage && isEnLocal) {
      str += { 1000: '千', 10000: '万', 1000000: '百万', 100000000: '亿' }[unit] || ''
    } else if (unit === 1000) {
      str += t('chart.unit_thousand')
    } else if (unit === 10000) {
      str += t('chart.unit_ten_thousand')
    } else if (unit === 1000000) {
      str += t('chart.unit_million')
    } else if (unit === 100000000) {
      str += t('chart.unit_hundred_million')
    }
  } else {
    if (unit === 1000) {
      str += 'K'
    } else if (unit === 1000000) {
      str += 'M'
    } else if (unit === 1000000000) {
      str += 'B'
    }
  }
  return str + formatter.suffix.replace(/(^\s*)|(\s*$)/g, '')
}

/**
 * 根据最小值、最大值max和刻度数量tickCount
 * 计算一个nice最小刻度值
 * @param min
 * @param max
 * @param tickCount
 */
function niceMin(min, max, tickCount = 5) {
  // 数据的总跨度
  const range = max - min
  // 将范围均分为 tickCount-1 份， 得到每份的粗略步长
  const roughStep = range / (tickCount - 1)
  // 确定步长的数量级
  // 取步长的 10 为底的对数，向下取整，得到步长的数量级
  const exponent = Math.floor(Math.log10(roughStep))
  // 将步长取整到nice的倍数（如 1, 2, 5, 10, 20, 50...）
  const power = Math.pow(10, exponent)
  // 从中找出第一个大于等于粗略步长的nice步长
  const niceStep = [1, 2, 5, 10].map(mult => mult * power).find(step => step >= roughStep)
  // 将 min 向下取整到 niceStep 的整数倍，得到一个更整齐的起始值
  return Math.floor(min / niceStep) * niceStep
}

/**
 * 监听图例、缩略轴事件，计算y轴的nice最小刻度值
 * @param chart
 * @param newChart
 */
export const listenYAxisNiceMinEvents = (chart: Chart, newChart) => {
  const yAxis = parseChartConfig(chart.customStyle).yAxis
  if (yAxis.axisValue?.auto) {
    newChart.on('legend-item-group:click', e => {
      if (e.view?.options?.scales) {
        const values = e.view.filteredData
          .map(d => d.value)
          ?.filter(v => v !== null && v !== undefined)
        const min = Math.min(...values)
        const max = Math.max(...values)
        e.view.options.scales.value.min = niceMin(min, max)
        e.view.render(true)
      }
    })
    newChart.on('slider:valuechanged', ev => {
      const values = ev.view.filteredData
        .map(d => d.value)
        ?.filter(v => v !== null && v !== undefined)
      const min = Math.min(...values)
      const max = Math.max(...values)
      if (max !== min) {
        ev.view.options.scales.value.min = niceMin(min, max)
      }
    })
  }
}

/**
 * 计算数据min值的nice值
 * @param chart
 * @param options
 * @param tmpOptions
 */
export const calcNiceMinValue = (chart, options, tmpOptions) => {
  let filteredData
  let cfg
  const senior = parseChartConfig(chart.senior)
  if (senior.functionCfg && senior.functionCfg.sliderShow) {
    cfg = {
      start: senior.functionCfg.sliderRange[0] / 100,
      end: senior.functionCfg.sliderRange[1] / 100
    }
  }
  const data = options.data || []
  filteredData = data
  // 如果有缩略轴，则取缩略轴范围
  if (cfg && cfg.start !== undefined && cfg.end !== undefined) {
    const startIndex = Math.floor(cfg.start * data.length)
    const endIndex = Math.ceil(cfg.end * data.length)
    filteredData = data.slice(startIndex, endIndex)
  }
  const values = filteredData.map(d => d.value)?.filter(v => v !== null && v !== undefined)
  const min = Math.min(...values)
  const max = Math.max(...values)
  const niceMinValue = niceMin(min, max)
  if (isNaN(niceMinValue)) {
    return tmpOptions
  }
  const axis = {
    yAxis: {
      ...tmpOptions.yAxis,
      min: niceMinValue
    }
  }
  return { ...tmpOptions, ...axis }
}

/**
 * 适配图表数字格式化属性
 * @param viewInfo
 * @param value
 */
export const formatterViewInfo = (viewInfo, value) => {
  viewInfo.xAxis.forEach(function (item) {
    item['formatterCfg'] = merge(item['formatterCfg'], value)
  })
  viewInfo.xAxisExt.forEach(function (item) {
    item['formatterCfg'] = merge(item['formatterCfg'], value)
  })
  viewInfo.yAxis.forEach(function (item) {
    item['formatterCfg'] = merge(item['formatterCfg'], value)
  })
  viewInfo.extStack.forEach(function (item) {
    item['formatterCfg'] = merge(item['formatterCfg'], value)
  })
  viewInfo.extBubble.forEach(function (item) {
    item['formatterCfg'] = merge(item['formatterCfg'], value)
  })
  viewInfo.extLabel.forEach(function (item) {
    item['formatterCfg'] = merge(item['formatterCfg'], value)
  })
  viewInfo.extTooltip.forEach(function (item) {
    item['formatterCfg'] = merge(item['formatterCfg'], value)
  })
  //customAttr
  viewInfo['customAttr']['label']['labelFormatter'] = merge(
    viewInfo['customAttr']['label']['labelFormatter'],
    value
  )
  viewInfo['customAttr']['label']['quotaLabelFormatter'] = merge(
    viewInfo['customAttr']['label']['quotaLabelFormatter'],
    value
  )
  viewInfo['customAttr']['label']['seriesLabelFormatter'].forEach(function (item) {
    item['formatterCfg'] = merge(item['formatterCfg'], value)
  })
  viewInfo['customAttr']['label']['totalFormatter'] = merge(
    viewInfo['customAttr']['label']['totalFormatter'],
    value
  )
  viewInfo['customAttr']['tooltip']['tooltipFormatter'] = merge(
    viewInfo['customAttr']['tooltip']['tooltipFormatter'],
    value
  )
  viewInfo['customAttr']['tooltip']['seriesTooltipFormatter'].forEach(function (item) {
    item['formatterCfg'] = merge(item['formatterCfg'], value)
  })
  //customStyle
  viewInfo['customStyle']['xAxis']['axisLabelFormatter'] = merge(
    viewInfo['customStyle']['xAxis']['axisLabelFormatter'],
    value
  )
  viewInfo['customStyle']['yAxis']['axisLabelFormatter'] = merge(
    viewInfo['customStyle']['yAxis']['axisLabelFormatter'],
    value
  )
  viewInfo['customStyle']['yAxisExt']['axisLabelFormatter'] = merge(
    viewInfo['customStyle']['yAxisExt']['axisLabelFormatter'],
    value
  )
}
