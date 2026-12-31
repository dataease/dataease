import type { IWorkbookData } from '@univerjs/core'
import { DetailTableInstanceService } from '../plugins/DataEaseDetailTablePlugin/services/detail-table-instance.service'
import {
  SpreadsheetFilterRuntimeService,
  SpreadsheetFilterValidationError
} from '../plugins/DataEaseFilterPlugin/services/filter-runtime.service'
import { PivotTableInstanceService } from '../plugins/DataEasePivotTablePlugin/services/pivot-table-instance.service'
import { SpreadsheetTableQueryService } from '../services/table-query.service'
import type { SpreadsheetQueryFilterItem } from '../types/plugin'
import type { UniverInstance } from '../utils/univerConfig'
import { getExportTables } from './tables'
import type { SpreadsheetExportFilters } from './types'

function getFilterLabels(filter: SpreadsheetQueryFilterItem, appliedValue: unknown): string[] {
  const tree = filter.customFilter
  if (tree) {
    const items = tree.items || []
    if (!filter.isTree)
      return items.flatMap(item => (item.value == null ? [] : [String(item.value)]))

    // 树筛选只展示当前数据区域实际绑定的层级；多选路径各自保留层级关系。
    const paths = items[0]?.subTree ? items.flatMap(item => item.subTree || []) : [tree]
    return paths.map(path => (path.items || []).flatMap(item => item.enumValue || []).join(' / '))
  }
  const parameter = filter.parameters?.[0]
  const parameterRange = parameter && filter.operator === 'eq' && Array.isArray(appliedValue)
  if (filter.operator === 'between' || parameter?.deType === 1 || parameterRange) {
    // 起止参数拆开取数，摘要仍按查询栏粒度展示一个完整区间，避免显示时间戳。
    const values = Array.isArray(appliedValue) ? appliedValue : [appliedValue]
    return [values.join(' – ')]
  }
  return filter.value
}

export async function getExportFilterValuesBySheet(
  instance: UniverInstance
): Promise<Map<string, Set<string>>> {
  const bySheet = new Map<string, Set<string>>()
  const unitId = instance.univerApi.getActiveWorkbook()?.getId()
  if (!unitId) return bySheet
  const injector = instance.univer.__getInjector()
  const runtime = injector.get(SpreadsheetFilterRuntimeService)
  await runtime.waitForValues(unitId)
  if (instance.univerApi.getActiveWorkbook()?.getId() !== unitId) return bySheet

  const tables = [
    ...injector.get(DetailTableInstanceService).get(unitId),
    ...injector.get(PivotTableInstanceService).get(unitId)
  ]
  const appliedValues = runtime.getValues(unitId)
  for (const table of tables) {
    const sheetId = table.placement?.sheetId
    if (!sheetId) continue
    // 弹窗打开时还未确定导出范围。跳过条件无效的区域，提交时再严格校验实际取数的表。
    let filters: SpreadsheetQueryFilterItem[]
    try {
      filters = runtime.buildQueryFilter(unitId, table.id)
    } catch (error) {
      if (error instanceof SpreadsheetFilterValidationError) continue
      throw error
    }
    for (const filter of filters) {
      if (!filter.filterId) continue
      const labels = bySheet.get(sheetId) || new Set<string>()
      getFilterLabels(filter, appliedValues[filter.filterId]).forEach(label => labels.add(label))
      bySheet.set(sheetId, labels)
    }
  }
  return bySheet
}

export async function captureExportFilters(
  instance: UniverInstance,
  snapshot: IWorkbookData,
  selected: ReadonlySet<string>,
  keepFormat: boolean
): Promise<SpreadsheetExportFilters> {
  const workbook = instance.univerApi.getActiveWorkbook()
  if (!workbook || (snapshot.id && workbook.getId() !== snapshot.id)) {
    throw new Error('The spreadsheet is no longer active')
  }
  const tables = getExportTables(snapshot, selected, keepFormat)
  const service = instance.univer.__getInjector().get(SpreadsheetTableQueryService)
  const entries = await Promise.all(
    tables.map(
      async table => [table.id, await service.getFilters(workbook.getId(), table.id)] as const
    )
  )
  return Object.fromEntries(entries)
}
