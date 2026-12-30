import { useI18n } from '@/hooks/web/useI18n'
import { getSpreadsheetJumpParam } from '../../DataEaseLinkJumpPlugin/utils/jump-params'
import type { SpreadsheetJumpParams } from '../../../types/link-jump'
import type {
  SpreadsheetOuterParamsConfig,
  SpreadsheetOuterParamsRuntime
} from '../../../types/outer-params'

// shortcut: 当前查询后端不支持空值及前后缀操作符，后端支持后再扩展白名单。
const FIELD_OPERATORS = new Set([
  'eq',
  'not_eq',
  'lt',
  'le',
  'gt',
  'ge',
  'in',
  'not in',
  'like',
  'not like',
  'between'
])

const invalidParam = (name: string): Error => {
  const { t } = useI18n()
  return new Error(`${t('visualization.outer_param_decode_error')} [${name}]`)
}

const normalizeValues = (
  value: unknown,
  name: string,
  preserveNumbers = false
): (string | number)[] => {
  const values = Array.isArray(value) ? value : [value]
  return values.flatMap<string | number>(item => {
    if (item === undefined || item === null || item === '') return []
    if (!['string', 'number', 'boolean'].includes(typeof item)) throw invalidParam(name)
    if (typeof item === 'number') {
      if (!Number.isFinite(item)) throw invalidParam(name)
      // 超出安全范围的数字不能先转成字符串，否则 LONG 校验无法识别已丢失的精度。
      if (preserveNumbers || Math.abs(item) > Number.MAX_SAFE_INTEGER) return [item]
    }
    return [String(item)]
  })
}

export const resolveSpreadsheetOuterParams = (
  config: SpreadsheetOuterParamsConfig,
  attachParams: Record<string, unknown> = {},
  jumpParams?: SpreadsheetJumpParams['queryParams'],
  useDefaults = false
): SpreadsheetOuterParamsRuntime => {
  const runtime: SpreadsheetOuterParamsRuntime = {
    queryValues: Object.create(null),
    fieldFilters: Object.create(null)
  }
  if (!config.checked) return runtime
  const version = attachParams.outerParamsVersion ?? 'v1'
  if (version !== 'v1' && version !== 'v2') throw invalidParam('outerParamsVersion')

  config.outerParamsInfoArray
    .filter(param => param.checked)
    .forEach(param => {
      const name = param.paramName
      const hasOuterValue = Object.prototype.hasOwnProperty.call(attachParams, name)
      // 仅解析发布版中启用的参数，跳过历史绑定；同名的 URL、嵌入与令牌参数优先。
      const jump =
        !hasOuterValue && param.paramsInfoId
          ? getSpreadsheetJumpParam(jumpParams, param.paramsInfoId)
          : undefined
      let rawValue = hasOuterValue ? attachParams[name] : jump
      let operator = 'in'
      const treePaths = jump?.treePaths
      if ((jump || version === 'v2') && rawValue != null) {
        if (typeof rawValue !== 'object' || Array.isArray(rawValue)) throw invalidParam(name)
        const item = rawValue as { operator?: unknown; value?: unknown }
        if (item.operator !== undefined) {
          if (typeof item.operator !== 'string') throw invalidParam(name)
          operator = item.operator
        }
        rawValue = item.value
      }
      let values = normalizeValues(rawValue, name, !!jump)
      // 必填检查先于参数默认值；数值 0 和布尔 false 都属于已传值。
      const hasInput = values.length > 0 || !!treePaths?.length
      if (!hasInput && param.required) {
        const { t } = useI18n()
        throw new Error(`${t('visualization.no_params_tips')} [${name}]`)
      }
      // 仅独立预览页使用外参默认值，资源列表和嵌入页仍接收显式传参。
      if (useDefaults && !hasInput && param.enabledDefault && param.defaultValue) {
        try {
          const defaults = JSON.parse(param.defaultValue)
          if (!Array.isArray(defaults)) throw invalidParam(name)
          values = normalizeValues(defaults, name)
          operator = 'in'
        } catch {
          throw invalidParam(name)
        }
      }
      if (!values.length && !treePaths?.length) return
      const clear = values.length === 1 && values[0] === 'DE_EMPTY'
      const stringValues = values.map(String)
      param.targetList.forEach(target => {
        if (target.targetType === 'query') {
          const entry = runtime.queryValues[target.targetRefId] || {}
          const mode = target.matchMode === 'filter' ? 'filter' : 'self'
          // 与仪表板一致，仅赋值绑定将 DE_EMPTY 作为清空标记；候选过滤仍按传入值筛选。
          if (values.length) {
            if (mode === 'self') entry.self = clear ? [] : values
            else {
              entry.filter = stringValues
              entry.filterByQueryKey = !!jump && hasInput
            }
          }
          // 同一外参可绑定树和普通查询条件，各自保留原始路径与关联字段值。
          if (treePaths?.length) {
            if (mode === 'self') entry.selfTreePaths = treePaths
            else entry.filterTreePaths = treePaths
          }
          runtime.queryValues[target.targetRefId] = entry
          return
        }
        if (!values.length || clear || !target.targetFieldId) return
        const compound = /^(eq|like)-(and|or)-(eq|like)$/.test(operator)
        if (!FIELD_OPERATORS.has(operator) && !compound) throw invalidParam(name)
        const count = operator === 'between' || compound ? 2 : 1
        if (!['in', 'not in'].includes(operator) && values.length !== count)
          throw invalidParam(name)
        // 单值等值用 IN 保持相同语义，并兼容后端布尔字段的字面量处理。
        let fieldOperator = operator
        if (operator === 'eq') fieldOperator = 'in'
        if (operator === 'not_eq') fieldOperator = 'not in'
        const filters = runtime.fieldFilters[target.targetRefId] || []
        filters.push({
          fieldId: target.targetFieldId,
          operator: fieldOperator,
          value: stringValues,
          parameters: [],
          isTree: false
        })
        runtime.fieldFilters[target.targetRefId] = filters
      })
    })
  return runtime
}
