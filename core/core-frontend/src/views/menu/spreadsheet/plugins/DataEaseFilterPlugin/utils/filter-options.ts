import type { SpreadsheetFilterCondition, SpreadsheetFilterTreePath } from '../../../types/plugin'
import {
  enumSpreadsheetFilterValueObj,
  getSpreadsheetFilterEnumValue,
  getSpreadsheetFilterFieldTree,
  type SpreadsheetFilterTreeNode
} from '../../../api/filter-option'
import { hasSpreadsheetSqlParameter } from './filter-condition-rules'
import { resolveSpreadsheetFilterTreeLevelValue } from './filter-tree-values'
import {
  filterSpreadsheetOuterParamTree,
  matchesSpreadsheetSelectOption
} from './outer-param-options'

export interface SpreadsheetSelectOption {
  label: string
  value: string
}

export type SpreadsheetFilterOptions =
  | { type: 'select'; items: SpreadsheetSelectOption[] }
  | { type: 'tree'; items: SpreadsheetFilterTreeNode[] }

const getCustomSortValueKey = (value: unknown) =>
  `${typeof value}:${String(value ?? '').toLowerCase()}`

const sortSpreadsheetFilterDatasetRows = (
  rows: Record<string, unknown>[],
  condition: SpreadsheetFilterCondition
) => {
  const sortFieldId = condition.sortFieldId
  if (condition.sortType !== 'customSort' || !sortFieldId || !condition.sortList?.length) {
    return rows
  }

  const sortRanks = new Map(
    condition.sortList.map((value, index) => [getCustomSortValueKey(value), index])
  )
  // 未加入自定义列表的值放在已配置值之后，并维持接口返回的相对顺序。
  return rows
    .map((row, index) => ({ row, index }))
    .sort((left, right) => {
      const leftRank = sortRanks.get(getCustomSortValueKey(left.row[sortFieldId]))
      const rightRank = sortRanks.get(getCustomSortValueKey(right.row[sortFieldId]))
      if (leftRank === undefined && rightRank === undefined) return left.index - right.index
      if (leftRank === undefined) return 1
      if (rightRank === undefined) return -1
      return leftRank - rightRank || left.index - right.index
    })
    .map(item => item.row)
}

const getAutoFieldIds = (condition: SpreadsheetFilterCondition) => {
  if (hasSpreadsheetSqlParameter(condition)) return []
  return condition.linkedFields
    .map(field => field.fieldId)
    .filter(id => id !== undefined && id !== null && id !== '')
}

const getTreeFieldIds = (condition: SpreadsheetFilterCondition) =>
  condition.treeFields.map(field => field.fieldId).filter(Boolean)

const getSort = (condition: SpreadsheetFilterCondition) =>
  condition.sortType === 'customSort' ? 'asc' : condition.sortType || 'asc'

// 控件刷新与初始化等待使用相同的候选来源判定，删除其他条件不会让已就绪的下拉重新等待。
export function getFilterOptionKey(condition: SpreadsheetFilterCondition): string {
  const { optionFilter, optionCountMode } = condition
  if (condition.displayType === 'treeSelect') {
    return JSON.stringify(['tree', getTreeFieldIds(condition), optionCountMode, optionFilter])
  }
  if (!['textSelect', 'numberSelect'].includes(condition.displayType)) return ''
  if (condition.optionSource === 'manual') {
    return JSON.stringify(['manual', condition.manualOptions, optionFilter])
  }
  if (condition.optionSource === 'dataset') {
    return JSON.stringify([
      'dataset',
      condition.optionDatasetId,
      condition.queryFieldId,
      condition.displayFieldId,
      condition.sortFieldId,
      condition.sortType,
      condition.sortList,
      optionCountMode,
      optionFilter,
      condition.optionFilterKeys
    ])
  }
  return JSON.stringify(['auto', getAutoFieldIds(condition), optionCountMode, optionFilter])
}

const loadSelectOptions = async (
  condition: SpreadsheetFilterCondition,
  resultMode: number
): Promise<SpreadsheetSelectOption[]> => {
  if (condition.optionSource === 'dataset') {
    const { queryFieldId: queryId, displayFieldId: displayId } = condition
    if (!queryId || !displayId) return []
    const rows = await enumSpreadsheetFilterValueObj({
      queryId,
      displayId,
      sortId: condition.sortFieldId,
      sort: getSort(condition),
      resultMode,
      searchText: ''
    })
    const options = new Map<string, SpreadsheetSelectOption>()
    for (const row of sortSpreadsheetFilterDatasetRows(rows, condition)) {
      const raw = row[queryId]
      if (raw == null) continue
      const value = String(raw)
      if (!options.has(value)) {
        options.set(value, { value, label: String(row[displayId] ?? raw) })
      }
    }
    return Array.from(options.values())
  }
  let values: unknown[] = condition.manualOptions
  if (condition.optionSource !== 'manual') {
    const fieldIds = getAutoFieldIds(condition)
    if (!fieldIds.length) return []
    values = await getSpreadsheetFilterEnumValue({ fieldIds, resultMode })
  }
  return values
    .filter(value => value != null)
    .map(value => ({ label: String(value), value: String(value) }))
}

// 首次展示、保存和重置从同一份排序及外参过滤后的候选中取首项。
export async function loadFilterOptions(
  condition: SpreadsheetFilterCondition
): Promise<SpreadsheetFilterOptions> {
  const resultMode = condition.optionCountMode === 'all' ? 1 : 0
  if (condition.displayType === 'treeSelect') {
    const fieldIds = getTreeFieldIds(condition)
    if (!fieldIds.length) return { type: 'tree', items: [] }
    const nodes = await getSpreadsheetFilterFieldTree({ fieldIds, resultMode })
    const items = filterSpreadsheetOuterParamTree(nodes, condition.optionFilter)
    return { type: 'tree', items }
  }
  const options = await loadSelectOptions(condition, resultMode)
  const items = options.filter(option =>
    matchesSpreadsheetSelectOption(option.value, option.label, condition)
  )
  return { type: 'select', items }
}

export function getFirstFilterOption(
  condition: SpreadsheetFilterCondition,
  options?: SpreadsheetFilterOptions
): unknown {
  if (condition.displayType === 'treeSelect') {
    const first = options?.type === 'tree' ? options.items[0] : undefined
    const root = condition.treeFields[0]
    if (!root || first?.id == null || first.id === '') return []
    const path: SpreadsheetFilterTreePath = [
      {
        treeFieldId: root.fieldId,
        value: resolveSpreadsheetFilterTreeLevelValue(first.id, 0)
      }
    ]
    return condition.multiple ? [path] : path
  }
  const value = options?.type === 'select' ? options.items[0]?.value : undefined
  if (value == null) return condition.multiple ? [] : ''
  return condition.multiple ? [value] : value
}
