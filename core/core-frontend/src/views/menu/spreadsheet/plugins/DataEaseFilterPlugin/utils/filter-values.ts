import { cloneDeep } from 'lodash-es'
import { useI18n } from '@/hooks/web/useI18n'
import type {
  SpreadsheetFilterCondition,
  SpreadsheetFilterConfig,
  SpreadsheetFilterTextSearchValue
} from '../../../types/plugin'
import { normalizeSpreadsheetFilterTextSearchClauses } from './filter-condition-rules'
import { isInvalidTimeRange, resolveDynamicTimeDefault } from './time-filter'
import { hasInvalidParameterNumber, isNumberRangeReversed } from './sql-parameters'
import {
  getFirstFilterOption,
  loadFilterOptions,
  type SpreadsheetFilterOptions
} from './filter-options'

export type SpreadsheetFilterValueMap = Record<string, unknown>

export interface SpreadsheetFilterValidationIssue {
  condition: SpreadsheetFilterCondition
  type:
    | 'required'
    | 'incomplete-range'
    | 'invalid-number-range'
    | 'invalid-time-range'
    | 'incomplete-text'
    | 'invalid-parameter-number'
}

export const getSpreadsheetFilterValidationMessage = (issue: SpreadsheetFilterValidationIssue) => {
  const { t } = useI18n()
  const keys = {
    required: 'spreadsheet.filter_value_required',
    'incomplete-range': 'spreadsheet.filter_value_incomplete',
    'incomplete-text': 'spreadsheet.filter_value_incomplete',
    'invalid-time-range': 'spreadsheet.filter_time_range_invalid',
    'invalid-number-range': 'v_query.the_minimum_value',
    'invalid-parameter-number': 'spreadsheet.sql_parameter_number_invalid'
  }
  return `${t(keys[issue.type])} [${issue.condition.name}]`
}

const hasOwnValue = (values: SpreadsheetFilterValueMap, conditionId: string) =>
  Object.prototype.hasOwnProperty.call(values, conditionId)

export const isSpreadsheetFilterEmptyValue = (value: unknown): boolean => {
  if (Array.isArray(value)) {
    return value.length === 0 || value.every(item => isSpreadsheetFilterEmptyValue(item))
  }
  return value === undefined || value === null || value === ''
}

export const getSpreadsheetFilterTextSearchValue = (
  condition: SpreadsheetFilterCondition,
  useDefault: boolean
): SpreadsheetFilterTextSearchValue => ({
  conditionType: condition.textSearchConditionType,
  clauses: normalizeSpreadsheetFilterTextSearchClauses(
    useDefault ? condition.textSearchDefaultClauses : [],
    condition.textSearchConditionType
  )
})

export const getSpreadsheetFilterEmptyValue = (condition: SpreadsheetFilterCondition): unknown => {
  if (condition.displayType === 'textSearch') {
    return getSpreadsheetFilterTextSearchValue(condition, false)
  }
  if (condition.displayType === 'treeSelect') {
    return []
  }
  if (condition.multiple || ['numberRange', 'timeRange'].includes(condition.displayType)) {
    return []
  }
  return ''
}

export const getSpreadsheetFilterDefaultValue = (
  condition: SpreadsheetFilterCondition
): unknown => {
  if (condition.displayType === 'textSearch') {
    return getSpreadsheetFilterTextSearchValue(condition, true)
  }
  if (!condition.defaultValueEnabled) {
    return getSpreadsheetFilterEmptyValue(condition)
  }
  if (
    ['time', 'timeRange'].includes(condition.displayType) &&
    condition.timeDefaultType === 'dynamic'
  ) {
    return resolveDynamicTimeDefault(condition)
  }
  return cloneDeep(condition.defaultValue ?? getSpreadsheetFilterEmptyValue(condition))
}

export const usesSpreadsheetFilterFirstItem = (condition: SpreadsheetFilterCondition) =>
  condition.defaultValueEnabled &&
  condition.defaultValueFirstItem &&
  ['textSelect', 'numberSelect', 'treeSelect'].includes(condition.displayType)

export const getSpreadsheetFilterInitialValues = (
  config?: SpreadsheetFilterConfig
): SpreadsheetFilterValueMap => {
  const values: SpreadsheetFilterValueMap = {}
  config?.conditions.forEach(condition => {
    if (config.visible && usesSpreadsheetFilterFirstItem(condition)) {
      // 首项取决于当前用户和候选过滤规则，不能沿用保存工作簿时的选择。
      values[condition.id] = getSpreadsheetFilterEmptyValue(condition)
      return
    }
    if (condition.displayType === 'textSearch' || condition.defaultValueEnabled) {
      values[condition.id] = getSpreadsheetFilterDefaultValue(condition)
      return
    }
    values[condition.id] = !isSpreadsheetFilterEmptyValue(condition.selectValue)
      ? cloneDeep(condition.selectValue)
      : getSpreadsheetFilterEmptyValue(condition)
  })
  return values
}

export const getSpreadsheetFilterSelectedValues = (
  config?: SpreadsheetFilterConfig
): SpreadsheetFilterValueMap => {
  const values: SpreadsheetFilterValueMap = {}
  config?.conditions.forEach(condition => {
    values[condition.id] =
      condition.selectValue !== undefined && condition.selectValue !== null
        ? cloneDeep(condition.selectValue)
        : getSpreadsheetFilterDefaultValue(condition)
  })
  return values
}

export const resolveConditionDefaultValue = async (
  condition: SpreadsheetFilterCondition,
  resolvedOptions?: Map<string, SpreadsheetFilterOptions>
): Promise<unknown> => {
  if (!usesSpreadsheetFilterFirstItem(condition)) {
    return getSpreadsheetFilterDefaultValue(condition)
  }
  const options = await loadFilterOptions(condition)
  if (condition.visible) resolvedOptions?.set(condition.id, options)
  return getFirstFilterOption(condition, options)
}

export const resolveSpreadsheetFilterValues = async (
  config: SpreadsheetFilterConfig,
  currentValues: SpreadsheetFilterValueMap = {},
  useStoredSelection = true,
  resolvedOptions?: Map<string, SpreadsheetFilterOptions>
): Promise<SpreadsheetFilterValueMap> => {
  const entries = await Promise.all(
    config.conditions.map(async condition => {
      if (condition.displayType === 'textSearch' || condition.defaultValueEnabled) {
        // 首项读取失败时保留调用方的当前状态，不能回退到上次保存时的候选值。
        const value = await resolveConditionDefaultValue(condition, resolvedOptions)
        return [condition.id, value] as const
      }
      if (hasOwnValue(currentValues, condition.id)) {
        return [condition.id, cloneDeep(currentValues[condition.id])] as const
      }
      if (useStoredSelection && !isSpreadsheetFilterEmptyValue(condition.selectValue)) {
        return [condition.id, cloneDeep(condition.selectValue)] as const
      }
      return [condition.id, getSpreadsheetFilterEmptyValue(condition)] as const
    })
  )
  return Object.fromEntries(entries)
}

export const getSpreadsheetFilterValidationIssue = (
  config: SpreadsheetFilterConfig | undefined,
  values: SpreadsheetFilterValueMap,
  pluginId?: string
): SpreadsheetFilterValidationIssue | undefined => {
  return config?.conditions.reduce<SpreadsheetFilterValidationIssue | undefined>(
    (issue, condition) => {
      if (issue) return issue
      if (pluginId) {
        const linked = condition.linkedFields.some(field => field.pluginId === pluginId)
        const treeLinked =
          condition.displayType === 'treeSelect' &&
          condition.treeLevelMappings.some(mapping =>
            mapping.linkedFields.some(field => field.pluginId === pluginId)
          )
        if (!linked && !treeLinked) return
      }
      const value = values[condition.id]
      if (hasInvalidParameterNumber(condition, value)) {
        return { condition, type: 'invalid-parameter-number' }
      }
      if (condition.displayType === 'textSearch') {
        const textValue = value as Partial<SpreadsheetFilterTextSearchValue> | undefined
        const clauses = normalizeSpreadsheetFilterTextSearchClauses(
          textValue?.clauses,
          condition.textSearchConditionType
        )
        const filledCount = clauses.filter(clause => !!clause.value.trim()).length
        if (filledCount > 0 && filledCount < clauses.length) {
          return { condition, type: 'incomplete-text' }
        }
        if (condition.required && filledCount !== clauses.length) {
          return { condition, type: 'required' }
        }
        return undefined
      }
      if (['numberRange', 'timeRange'].includes(condition.displayType)) {
        const range = Array.isArray(value) ? value.slice(0, 2) : []
        const filledCount = range.filter(item => !isSpreadsheetFilterEmptyValue(item)).length
        if (filledCount === 1) {
          return { condition, type: 'incomplete-range' }
        }
        if (condition.required && filledCount !== 2) {
          return { condition, type: 'required' }
        }
        if (
          condition.displayType === 'timeRange' &&
          filledCount === 2 &&
          isInvalidTimeRange(condition, range)
        ) {
          return { condition, type: 'invalid-time-range' }
        }
        if (
          condition.displayType === 'numberRange' &&
          filledCount === 2 &&
          isNumberRangeReversed(range)
        ) {
          return { condition, type: 'invalid-number-range' }
        }
        return undefined
      }
      if (condition.required && isSpreadsheetFilterEmptyValue(value)) {
        return { condition, type: 'required' }
      }
      return undefined
    },
    undefined
  )
}
