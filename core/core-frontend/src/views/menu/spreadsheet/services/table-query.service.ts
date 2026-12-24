import {
  type Injector,
  IUniverInstanceService,
  UniverInstanceType,
  type Workbook
} from '@univerjs/core'
import { presentError } from '@/config/axios/errorPresenter'
import { isDatasetPermissionError, queryData } from '../api/data'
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

    // 绑定取数时的目标工作表，切换页签后仍使用该表的最新名称。
    const workbook = this.injector
      .get(IUniverInstanceService)
      .getCurrentUnitOfType<Workbook>(UniverInstanceType.UNIVER_SHEET)
    const { placement } = request
    const worksheet = workbook?.getSheetBySheetId(placement.sheetId)
    try {
      const response = await queryData(request)
      return response.data
    } catch (error) {
      if (!isDatasetPermissionError(error)) throw error
      if (worksheet && workbook?.getSheetBySheetId(placement.sheetId) !== worksheet) throw error

      const base = request.style?.base
      const blockName = base?.customBlockName ? base.blockName?.trim() : ''
      const sheetName = worksheet?.getName() || placement.sheetName
      const name = blockName || `${sheetName}!${placement.startCell}`
      // 仅提示加区块名，原始错误仍交给单元格悬浮提示展示。
      presentError(error, `【${name}】${error.message}`)
      throw error
    }
  }
}
