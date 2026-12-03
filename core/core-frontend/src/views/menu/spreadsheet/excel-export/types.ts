import type { PluginDataConfig } from '../types/plugin'
import type {
  DetailTableConfig,
  DetailTableQueryConfig,
  TableDataResult
} from '../plugins/DataEaseDetailTablePlugin/types'
import type {
  PivotTableConfig,
  PivotTableQueryResult
} from '../plugins/DataEasePivotTablePlugin/types'

export type SpreadsheetTableFilters = Required<
  Pick<PluginDataConfig, 'queryFilter' | 'outerParamsFilter' | 'linkageFilters'>
>
export type SpreadsheetExportFilters = Record<string, SpreadsheetTableFilters>
export type DetailTableQueryRequest = DetailTableConfig & { queryConfig: DetailTableQueryConfig }
export type SpreadsheetExportQuery = (
  request: DetailTableQueryRequest | PivotTableConfig
) => Promise<TableDataResult | PivotTableQueryResult>

export interface SpreadsheetExportContext {
  filters: SpreadsheetExportFilters
  queryData: SpreadsheetExportQuery
}
