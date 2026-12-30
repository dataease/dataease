import Decimal from 'decimal.js'
import { getSqlParams } from '@/api/dataset'
import type {
  SpreadsheetFilterCondition,
  SpreadsheetFilterLinkedField
} from '../../../types/plugin'
import type { SpreadsheetFilterAvailableField, SpreadsheetFilterAvailablePlugin } from './events'
import { getSpreadsheetFilterDisplayTypeOptions } from './filter-condition-rules'

export async function loadSpreadsheetSqlParameters(datasetIds: (string | number)[]) {
  const byDataset = new Map<string, SpreadsheetFilterAvailableField[]>()
  const ids = [...new Set(datasetIds.map(String))]
  if (!ids.length) return byDataset

  const parameters = await getSqlParams(ids)
  for (const parameter of parameters) {
    const key = String(parameter.datasetGroupId)
    const fields = byDataset.get(key) || []
    // 仅保存绑定和类型信息，数据集预览默认值不属于工作簿配置。
    fields.push({
      fieldId: parameter.id,
      fieldName: parameter.variableName,
      groupType: 'p',
      deType: parameter.deType,
      parameterType: parameter.type.map(String)
    })
    byDataset.set(key, fields)
  }
  return byDataset
}

export function matchesSpreadsheetSqlParameter(
  field: SpreadsheetFilterLinkedField,
  candidate: SpreadsheetFilterAvailableField
) {
  return field.fieldId === candidate.fieldId && matchesSpreadsheetSqlParameterType(field, candidate)
}

type ParameterType = Pick<SpreadsheetFilterLinkedField, 'groupType' | 'deType' | 'parameterType'>

export function matchesSpreadsheetSqlParameterType(field: ParameterType, candidate: ParameterType) {
  const types = field.parameterType
  const currentTypes = candidate.parameterType
  return (
    field.groupType === 'p' &&
    candidate.groupType === 'p' &&
    field.deType === candidate.deType &&
    !!types?.length &&
    types.length === currentTypes?.length &&
    types.every((type, index) => type === currentTypes[index])
  )
}

export function isSqlParameterRange(condition: SpreadsheetFilterCondition) {
  return condition.displayType === 'numberRange' || condition.displayType === 'timeRange'
}

// SQL 解析按表和变量名匹配，只有去重时忽略大小写，绑定和请求保留原标识。
export function sqlParameterKey(pluginId: string, fieldId: string | number) {
  return `${pluginId}:${String(fieldId).toLowerCase()}`
}

const INTEGER_PATTERN = /^[+-]?\d+$/
const DECIMAL_PATTERN = /^[+-]?(?:\d+(?:\.\d*)?|\.\d+)(?:[eE][+-]?\d+)?$/
const MAX_PARAMETER_VALUE_LENGTH = 4096
// 步进运算也要保留原始小数的有效位，局部设置精度，避免改变其他组件的计算规则。
const ParameterDecimal = Decimal.clone({ precision: MAX_PARAMETER_VALUE_LENGTH + 2 })

export function parseSqlDecimal(value: unknown): Decimal | undefined {
  const text = String(value)
  if (text.length > MAX_PARAMETER_VALUE_LENGTH || !DECIMAL_PATTERN.test(text)) return
  if (!Number.isFinite(Number(text))) return
  return new ParameterDecimal(text)
}

// 直接比较十进制原文，整数、小数混绑和科学计数法也与后端 BigDecimal 的顺序一致。
export function isNumberRangeReversed([start, end]: unknown[]) {
  const lower = parseSqlDecimal(start)
  const upper = parseSqlDecimal(end)
  return !!lower && !!upper && lower.gt(upper)
}

export function parseSqlInteger(value: unknown): bigint | undefined {
  // 已经以数字传入的值可能丢失精度，超出安全范围时只接受整数字符串。
  if (typeof value === 'number') return Number.isSafeInteger(value) ? BigInt(value) : undefined
  if (typeof value !== 'string' || value.length > MAX_PARAMETER_VALUE_LENGTH) return
  if (!INTEGER_PATTERN.test(value)) return
  const number = BigInt(value)
  if (BigInt.asIntN(64, number) === number) return number
}

function validNumber(value: unknown, integer: boolean) {
  if (integer) return parseSqlInteger(value) !== undefined
  return parseSqlDecimal(value) !== undefined
}

export function hasInvalidParameterNumber(condition: SpreadsheetFilterCondition, value: unknown) {
  const range = condition.displayType === 'numberRange'
  if (!range && condition.displayType !== 'numberSelect') return false
  const values = Array.isArray(value) ? value : [value]
  return condition.linkedFields.some(field => {
    if (field.groupType !== 'p') return false
    const items = range ? [values[field.rangeEnd ? 1 : 0]] : values
    return items.some(item => item != null && item !== '' && !validNumber(item, field.deType === 2))
  })
}

export function getSqlParameterErrors(
  conditions: SpreadsheetFilterCondition[],
  plugins: Pick<SpreadsheetFilterAvailablePlugin, 'pluginId' | 'datasetId' | 'fields'>[]
) {
  const errors = new Map<string, string>()
  const targets = new Map(plugins.map(plugin => [plugin.pluginId, plugin]))
  const used = new Set<string>()
  for (const condition of conditions) {
    const parameters = condition.linkedFields?.filter(field => field.groupType === 'p')
    if (!parameters?.length) continue
    const compatible = getSpreadsheetFilterDisplayTypeOptions(condition).some(
      option => option.value === condition.displayType && !option.disabled
    )
    if (!compatible) {
      errors.set(condition.id, 'v_query.cannot_be_performed')
      continue
    }
    const range = isSqlParameterRange(condition)
    const starts = new Set<string>()
    const ends = new Set<string>()
    for (const field of parameters) {
      const plugin = targets.get(field.pluginId)
      const valid =
        plugin &&
        field.datasetId != null &&
        String(plugin.datasetId) === String(field.datasetId) &&
        plugin.fields.some(candidate => matchesSpreadsheetSqlParameter(field, candidate))
      if (!valid) {
        errors.set(condition.id, 'spreadsheet.sql_parameter_invalid')
        break
      }
      // 同数据集可在不同实例分别赋值，同一实例不能让多个控件覆盖同一参数。
      const key = sqlParameterKey(field.pluginId, field.fieldId)
      if (used.has(key)) {
        errors.set(condition.id, 'spreadsheet.sql_parameter_duplicate')
        break
      }
      used.add(key)
      // 每个区域至多有一个起点和一个终点，不能把不同区域的绑定凑成一对。
      const side = field.rangeEnd ? ends : starts
      if ((field.rangeEnd && !range) || side.has(field.pluginId)) {
        errors.set(condition.id, 'spreadsheet.sql_parameter_invalid')
        break
      }
      side.add(field.pluginId)
    }
    if (!range || errors.has(condition.id)) continue
    if (starts.size !== ends.size || [...starts].some(id => !ends.has(id))) {
      const message =
        condition.displayType === 'numberRange'
          ? 'v_query.numerical_parameter_configuration'
          : 'v_query.and_end_time'
      errors.set(condition.id, message)
    }
  }
  return errors
}
