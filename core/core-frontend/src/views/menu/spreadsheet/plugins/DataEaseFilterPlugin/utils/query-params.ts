import { cloneDeep } from 'lodash-es'
import dayjs from 'dayjs'
import { useI18n } from '@/hooks/web/useI18n'
import type { SpreadsheetOuterParamsRuntime } from '../../../types/outer-params'
import type {
  SpreadsheetFilterCondition,
  SpreadsheetFilterConfig,
  SpreadsheetFilterTreePath
} from '../../../types/plugin'
import { enumSpreadsheetFilterValueObj } from '../../../api/filter-option'
import { getSpreadsheetFilterEmptyValue } from './filter-values'
import { hasInvalidParameterNumber, isNumberRangeReversed } from './sql-parameters'
import { getTimeValueFormat } from './time-filter'
import { normalizeSpreadsheetFilterTextSearchClauses } from './filter-condition-rules'
import {
  isSpreadsheetOuterParamTreePathAllowed,
  matchesSpreadsheetOuterParamOption
} from './outer-param-options'

const invalidQueryValue = (name: string): Error =>
  new Error(`${useI18n().t('spreadsheet.invalid_query_value')} [${name}]`)

const toTreeValue = (condition: SpreadsheetFilterCondition, treePaths: string[][]) => {
  const paths: SpreadsheetFilterTreePath[] = treePaths.map(levels => {
    if (!condition.treeFields.length || levels.length > condition.treeFields.length) {
      throw invalidQueryValue(condition.name)
    }
    return levels.map((level, index) => ({
      treeFieldId: condition.treeFields[index].fieldId,
      value: level
    }))
  })
  return condition.multiple ? paths : paths[0] || []
}

const toQueryValue = (
  condition: SpreadsheetFilterCondition,
  rawValues: (string | number)[]
): unknown => {
  if (!rawValues.length) return getSpreadsheetFilterEmptyValue(condition)
  // 首次取数不经过查询按钮。展示值映射到查询键后，先校验原值再转字符串。
  if (hasInvalidParameterNumber(condition, rawValues)) throw invalidQueryValue(condition.name)
  const values = rawValues.map(String)
  if (condition.displayType === 'treeSelect') {
    const paths = values.map(value => value.split(value.includes('-de-') ? '-de-' : ','))
    return toTreeValue(condition, paths)
  }
  if (condition.displayType === 'textSearch') {
    const clauses = normalizeSpreadsheetFilterTextSearchClauses(
      condition.textSearchDefaultClauses,
      condition.textSearchConditionType
    )
    if (clauses.length > 1 && values.length !== clauses.length)
      throw invalidQueryValue(condition.name)
    condition.textSearchDefaultClauses = clauses.map((clause, index) => ({
      ...clause,
      value: clauses.length === 1 ? values.join(',') : values[index]
    }))
    return {
      conditionType: condition.textSearchConditionType,
      clauses: cloneDeep(condition.textSearchDefaultClauses)
    }
  }
  if (condition.displayType === 'numberRange') {
    if (
      values.length !== 2 ||
      values.some(value => !value.trim() || !Number.isFinite(Number(value))) ||
      isNumberRangeReversed(values)
    ) {
      throw invalidQueryValue(condition.name)
    }
    return values
  }
  if (condition.displayType === 'time' || condition.displayType === 'timeRange') {
    const range = condition.displayType === 'timeRange'
    if (range && values.length !== 2) throw invalidQueryValue(condition.name)
    const format = getTimeValueFormat(
      range ? condition.timeRangeGranularity : condition.timeGranularity
    )
    const dates = rawValues.slice(0, range ? 2 : 1).map(value => {
      // 数字是毫秒时间戳，历史日期可能不足 13 位或为负；字符串沿用既有日期格式。
      const date = dayjs(
        typeof value === 'string' && /^\d{13}$/.test(value) ? Number(value) : value
      )
      if (!date.isValid()) throw invalidQueryValue(condition.name)
      return date.format(format)
    })
    if (range && dayjs(dates[0]).isAfter(dayjs(dates[1]))) throw invalidQueryValue(condition.name)
    return range ? dates : dates[0]
  }
  return condition.multiple ? values : values[0]
}

const filterQueryValue = (
  condition: SpreadsheetFilterCondition,
  value: unknown,
  allowedValues: unknown[]
): unknown => {
  if (!condition.optionFilter?.length) return value
  if (condition.displayType === 'treeSelect') {
    let paths: SpreadsheetFilterTreePath[] = []
    if (Array.isArray(value)) {
      paths = condition.multiple ? value : [value]
    }
    const filtered = paths.filter(
      path =>
        Array.isArray(path) && isSpreadsheetOuterParamTreePathAllowed(path, condition.optionFilter)
    )
    return condition.multiple ? filtered : filtered[0] || []
  }
  const values = Array.isArray(value) ? value : [value]
  // 映射查询裁剪后，选中项始终使用查询字段的值。
  const filtered = values.filter(
    item => allowedValues.length > 0 && matchesSpreadsheetOuterParamOption(item, allowedValues)
  )
  return condition.multiple ? filtered : filtered[0] ?? ''
}

export const applySpreadsheetQueryParamsToFilterConfig = async (
  config: SpreadsheetFilterConfig,
  queryValues: SpreadsheetOuterParamsRuntime['queryValues']
): Promise<SpreadsheetFilterConfig> => {
  const conditions = await Promise.all(
    config.conditions.map(async original => {
      const params = queryValues[original.id]
      if (!params) return original
      const condition = cloneDeep(original)
      const isTree = condition.displayType === 'treeSelect'
      const selfTreePaths = isTree ? params.selfTreePaths : undefined
      if (isTree && params.filterTreePaths) {
        condition.optionFilter = params.filterTreePaths.map(path => path.join('-de-'))
      } else if (params.filter) {
        condition.optionFilter = params.filter.map(value =>
          isTree ? value.replace(/,/g, '-de-') : value
        )
      }
      const queryId = condition.queryFieldId
      const displayId = condition.displayFieldId
      const mapped =
        ['textSelect', 'numberSelect'].includes(condition.displayType) &&
        condition.optionSource === 'dataset' &&
        queryId !== undefined &&
        displayId !== undefined &&
        String(queryId) !== String(displayId)
      let rows: Record<string, unknown>[] = []
      if (
        mapped &&
        (params.self?.length || params.filter?.length) &&
        queryId !== undefined &&
        displayId !== undefined
      ) {
        rows = await enumSpreadsheetFilterValueObj({
          queryId,
          displayId,
          resultMode: 1,
          searchText: ''
        })
      }
      if (params.self || selfTreePaths) {
        let values = params.self || []
        if (mapped && values.length && queryId !== undefined && displayId !== undefined) {
          values = values.map(rawValue => {
            const value = String(rawValue)
            if (rows.some(row => matchesSpreadsheetOuterParamOption(row[queryId], [value]))) {
              return rawValue
            }
            const row = rows.find(item =>
              matchesSpreadsheetOuterParamOption(item[displayId], [value])
            )
            if (!row) return rawValue
            const key = row[queryId]
            return typeof key === 'number' ? key : String(key)
          })
        }
        condition.defaultValueEnabled = true
        condition.defaultValueFirstItem = false
        condition.timeDefaultType = 'fixed'
        // 树跳转使用原始层级，节点文本中的逗号不会被当作路径分隔符。
        if (selfTreePaths) {
          condition.defaultValue = toTreeValue(condition, selfTreePaths)
        } else {
          condition.defaultValue = toQueryValue(condition, values)
        }
        if (condition.displayType === 'textSearch' && !values.length) {
          condition.textSearchDefaultClauses = normalizeSpreadsheetFilterTextSearchClauses(
            [],
            condition.textSearchConditionType
          )
        }
        condition.selectValue = cloneDeep(condition.defaultValue)
      }
      if (condition.optionFilter?.length) {
        let allowed: unknown[] = condition.optionFilter
        if (mapped && queryId !== undefined && displayId !== undefined) {
          let labels = condition.optionFilter
          const keys = params.filterByQueryKey ? params.filter : undefined
          if (keys?.length) {
            // 跳转优先匹配查询键，只有无法匹配的值才按标签查找；同名候选不会串入。
            labels = keys.filter(
              value => !rows.some(row => matchesSpreadsheetOuterParamOption(row[queryId], [value]))
            )
          }
          allowed = rows
            .filter(
              row =>
                (keys?.length && matchesSpreadsheetOuterParamOption(row[queryId], keys)) ||
                (labels.length && matchesSpreadsheetOuterParamOption(row[displayId], labels))
            )
            .map(row => row[queryId])
          if (keys?.length) condition.optionFilterKeys = allowed.map(String)
        }
        condition.defaultValue = filterQueryValue(condition, condition.defaultValue, allowed)
        condition.selectValue = filterQueryValue(condition, condition.selectValue, allowed)
      }
      return condition
    })
  )
  return { ...config, conditions }
}
