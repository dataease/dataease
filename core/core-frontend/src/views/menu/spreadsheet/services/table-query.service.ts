import type { Injector } from '@univerjs/core'
import { queryData } from '../api/data'
import type {
  DetailTableQueryRequest,
  SpreadsheetExportContext,
  SpreadsheetTableFilters
} from '../excel-export/types'
import type { TableDataResult } from '../plugins/DataEaseDetailTablePlugin/types'
import type {
  PivotTableConfig,
  PivotTableQueryResult
} from '../plugins/DataEasePivotTablePlugin/types'
import { SpreadsheetFilterRuntimeService } from '../plugins/DataEaseFilterPlugin/services/filter-runtime.service'
import { SpreadsheetLinkJumpService } from '../plugins/DataEaseLinkJumpPlugin/services/link-jump.service'
import { SpreadsheetOuterParamsService } from '../plugins/DataEaseOuterParamsPlugin/services/outer-params.service'

export class SpreadsheetTableQueryService {
  constructor(
    private readonly injector: Injector,
    private readonly exportContext?: SpreadsheetExportContext
  ) {}

  async getFilters(
    unitId: string | undefined,
    pluginId: string,
    queryFilter: SpreadsheetTableFilters['queryFilter'] = []
  ): Promise<SpreadsheetTableFilters> {
    if (this.exportContext) {
      const { filters } = this.exportContext
      if (!Object.prototype.hasOwnProperty.call(filters, pluginId)) {
        throw new Error(`Missing export filters for table ${pluginId}`)
      }
      return filters[pluginId]
    }
    if (!unitId) return { queryFilter, outerParamsFilter: [], linkageFilters: [] }
    const filterRuntime = this.injector.get(SpreadsheetFilterRuntimeService)
    await filterRuntime.waitForValues(unitId)
    const [outerParamsFilter, linkageFilters] = await Promise.all([
      this.injector.get(SpreadsheetOuterParamsService).getFieldFilters(unitId, pluginId),
      this.injector.get(SpreadsheetLinkJumpService).getFieldFilters(unitId, pluginId)
    ])
    // 初始外参和联动都已就绪，此时只读取已执行查询的条件。
    return {
      queryFilter: filterRuntime.buildQueryFilter(unitId, pluginId),
      outerParamsFilter,
      linkageFilters
    }
  }

  query(request: DetailTableQueryRequest): Promise<TableDataResult>
  query(request: PivotTableConfig): Promise<PivotTableQueryResult>
  async query(
    request: DetailTableQueryRequest | PivotTableConfig
  ): Promise<TableDataResult | PivotTableQueryResult> {
    if (this.exportContext) return this.exportContext.queryData(request)
    const response = await queryData(request)
    return response.data
  }
}
