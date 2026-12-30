import type {
  SpreadsheetFilterConfig,
  SpreadsheetFilterCondition,
  SpreadsheetFilterLinkedField,
  SpreadsheetFilterTextSearchValue,
  SpreadsheetQueryFilterItem
} from '../../../types/plugin'
import { FilterInstanceService } from './filter-instance.service'
import { Inject } from '@univerjs/core'
import {
  buildSpreadsheetTextSearchFilter,
  buildSpreadsheetTreeFilter
} from '../utils/filter-tree-builder'
import { normalizeTimeQueryValue } from '../utils/time-filter'
import { isSpreadsheetFilterSelectType } from '../utils/filter-condition-rules'
import {
  getSpreadsheetFilterValidationIssue,
  getSpreadsheetFilterValidationMessage
} from '../utils/filter-values'

type QueryValueMap = Record<string, unknown>

export class SpreadsheetFilterValidationError extends Error {}

const buildSqlParameterFilter = (
  condition: SpreadsheetFilterCondition,
  field: SpreadsheetFilterLinkedField,
  values: string[]
): SpreadsheetQueryFilterItem => {
  const id = String(field.fieldId)
  const deType = Number(field.deType)
  const multiple = isSpreadsheetFilterSelectType(condition.displayType) && condition.multiple
  // 时间控件和普通字段共用起止时间，SQL 参数每个变量只取绑定的那一端。
  const valueIndex = field.rangeEnd ? 1 : 0
  const value = multiple ? values : [values[valueIndex]]
  return {
    filterId: condition.id,
    fieldId: id,
    operator: multiple ? 'in' : 'eq',
    value,
    parameters: [{ id, deType, type: field.parameterType || [] }],
    timeZone: deType === 1 ? Intl.DateTimeFormat().resolvedOptions().timeZone : undefined,
    isTree: false
  }
}

export class SpreadsheetFilterRuntimeService {
  private readonly _valuesByUnitId = new Map<string, QueryValueMap>()
  private readonly _valuesReadyByUnitId = new Map<string, Promise<void>>()

  constructor(
    @Inject(FilterInstanceService)
    private readonly _filterInstanceService: FilterInstanceService
  ) {}

  setValues(unitId: string, values: QueryValueMap): void {
    this._valuesByUnitId.set(unitId, { ...values })
  }

  getValues(unitId: string): QueryValueMap {
    return { ...(this._valuesByUnitId.get(unitId) || {}) }
  }

  setValuesReady(unitId: string, ready: Promise<unknown>): void {
    const valuesReady = ready.then(() => undefined)
    // 参数转换失败必须阻止取数，同时为未产生数据区域请求的工作簿处理拒绝。
    void valuesReady.catch(() => undefined)
    this._valuesReadyByUnitId.set(unitId, valuesReady)
  }

  waitForValues(unitId: string): Promise<void> {
    return this._valuesReadyByUnitId.get(unitId) || Promise.resolve()
  }

  clearValues(unitId: string): void {
    this._valuesByUnitId.delete(unitId)
    this._valuesReadyByUnitId.delete(unitId)
  }

  clearValuesForConditions(unitId: string, conditionIds: string[]): void {
    const conditionIdSet = new Set(conditionIds)
    const currentValues = this._valuesByUnitId.get(unitId)
    if (!currentValues || !conditionIdSet.size) return

    const nextValues = Object.fromEntries(
      Object.entries(currentValues).filter(([conditionId]) => !conditionIdSet.has(conditionId))
    )
    this._valuesByUnitId.set(unitId, nextValues)
  }

  pruneValuesForConfig(unitId: string, config: SpreadsheetFilterConfig): QueryValueMap {
    const currentValues = this._valuesByUnitId.get(unitId) || {}
    const availableIds = new Set(
      config.visible ? config.conditions.map(condition => condition.id) : []
    )
    const nextValues = Object.fromEntries(
      Object.entries(currentValues).filter(([conditionId]) => availableIds.has(conditionId))
    )
    this._valuesByUnitId.set(unitId, nextValues)
    return { ...nextValues }
  }

  getAffectedPluginIds(unitId: string): string[] {
    const config = this._filterInstanceService.get(unitId)
    const pluginIds = config.conditions.flatMap(condition => [
      ...condition.linkedFields.map(field => field.pluginId),
      ...(condition.treeLevelMappings || []).flatMap(mapping =>
        mapping.linkedFields.map(field => field.pluginId)
      )
    ])

    return [...new Set(pluginIds.filter(Boolean))]
  }

  buildQueryFilter(unitId: string, pluginId: string): SpreadsheetQueryFilterItem[] {
    const config = this._filterInstanceService.get(unitId)
    if (!config.visible) {
      return []
    }
    const values = this._valuesByUnitId.get(unitId) || {}
    // 首次取数和导出也经过这里。先校验当前区域，避免必填空值被当作可省略的条件。
    const issue = getSpreadsheetFilterValidationIssue(config, values, pluginId)
    if (issue)
      throw new SpreadsheetFilterValidationError(getSpreadsheetFilterValidationMessage(issue))
    return config.conditions.flatMap(condition =>
      this._buildConditionItems(condition, pluginId, values[condition.id])
    )
  }

  private _buildConditionItems(
    condition: SpreadsheetFilterCondition,
    pluginId: string,
    rawValue: unknown
  ): SpreadsheetQueryFilterItem[] {
    if (this._isEmptyValue(rawValue)) {
      return []
    }

    if (condition.displayType === 'treeSelect') {
      const customFilter = buildSpreadsheetTreeFilter(condition, pluginId, rawValue)
      if (!customFilter) return []
      return [
        {
          filterId: condition.id,
          fieldId: '',
          operator: '',
          value: [],
          parameters: [],
          isTree: true,
          customFilter
        }
      ]
    }

    const linkedFields = condition.linkedFields.filter(
      field =>
        field.pluginId === pluginId &&
        field.fieldId !== undefined &&
        field.fieldId !== null &&
        field.fieldId !== ''
    )
    if (!linkedFields.length) {
      return []
    }

    if (condition.displayType === 'textSearch') {
      return linkedFields.flatMap<SpreadsheetQueryFilterItem>(field => {
        if (field.groupType === 'p') {
          // 参数只接收输入值，匹配方式由数据集 SQL 指定；普通字段继续构建条件树。
          const text = rawValue as Partial<SpreadsheetFilterTextSearchValue>
          const value = String(text.clauses?.[0]?.value ?? '')
          if (!value.trim()) return []
          return [buildSqlParameterFilter(condition, field, [value])]
        }
        const customFilter = buildSpreadsheetTextSearchFilter(condition, field, rawValue)
        if (!customFilter) return []
        return [
          {
            filterId: condition.id,
            fieldId: String(field.fieldId),
            operator: '',
            value: [],
            parameters: [],
            isTree: false,
            customFilter
          }
        ]
      })
    }

    const normalizedValue = normalizeTimeQueryValue(condition, rawValue)
    const values = (Array.isArray(normalizedValue) ? normalizedValue : [normalizedValue])
      .filter(value => !this._isEmptyValue(value))
      .map(value => String(value))
    if (!values.length) {
      return []
    }
    const between = ['numberRange', 'time', 'timeRange'].includes(condition.displayType)
    return linkedFields.map(field => {
      if (field.groupType === 'p') {
        return buildSqlParameterFilter(condition, field, values)
      }
      return {
        filterId: condition.id,
        fieldId: String(field.fieldId),
        operator: between ? 'between' : 'in',
        value: values,
        parameters: [],
        isTree: false
      }
    })
  }

  private _isEmptyValue(value: unknown): boolean {
    if (Array.isArray(value)) {
      return value.length === 0 || value.every(item => this._isEmptyValue(item))
    }

    return value === undefined || value === null || value === ''
  }
}
