import type { IWorkbookData } from '@univerjs/core'
import { LifecycleService, LifecycleStages } from '@univerjs/core'
import {
  FormulaCalculationSessionService,
  FormulaDataModel,
  type IFormulaCalculationSessionState
} from '@univerjs/engine-formula'
import '@univerjs/engine-formula/facade'
import { firstValueFrom, filter, startWith } from 'rxjs'
import { PluginRenderStatusService } from '../plugins/DataEaseRuntimePlugin/services/table/plugin-render-status.service'
import type { TablePluginConfig } from '../types/plugin'
import { withSpreadsheetPluginResource } from '../utils/plugin-resource'
import { createUniverInstance } from '../utils/univerConfig'
import type { SpreadsheetExportRequest } from './api'
import { getExportTables } from './tables'
import type { SpreadsheetExportQuery } from './types'
import { writeWorkbook } from './write-workbook'

export type ExportTask = SpreadsheetExportRequest & { spreadsheetId: string }

declare global {
  interface Window {
    querySpreadsheetExportData?: SpreadsheetExportQuery
    renderSpreadsheetExport?: (task: ExportTask) => Promise<void>
  }
}

function waitForTables(tables: TablePluginConfig[], service: PluginRenderStatusService) {
  return firstValueFrom(
    service.changed$.pipe(
      startWith(undefined),
      filter(() => {
        let ready = true
        for (const table of tables) {
          const state = service.get(table.id)
          if (state?.status === 'error' || state?.status === 'draft') {
            throw new Error(
              `${table.placement.sheetName}!${table.placement.startCell}: ${
                state.reason || '动态表未完成取数'
              }`
            )
          }
          if (state?.status !== 'rendered' && state?.status !== 'empty') ready = false
        }
        return ready
      })
    )
  )
}

export async function renderSpreadsheetExport(container: HTMLElement, task: ExportTask) {
  const book: IWorkbookData = JSON.parse(task.sheetData)
  const selected = new Set(task.sheetIds)
  const ids = book.sheetOrder.filter(
    id => selected.has(id) && book.sheets[id] && !book.sheets[id].hidden
  )
  if (!ids.length || ids.length !== task.sheetIds.length) throw new Error('导出的工作表无效')
  const tables = getExportTables(book, selected, task.keepFormat)
  for (const table of tables) {
    if (!Object.prototype.hasOwnProperty.call(task.conditions, table.id)) {
      throw new Error(`Missing export filters for table ${table.id}`)
    }
  }
  // 工作表全部保留，只有依赖范围内的动态表需要重新取数；条件已按实例固化。
  const snapshot = withSpreadsheetPluginResource(book, tables)
  const instance = createUniverInstance(container, task.locale, snapshot, {
    mode: 'preview',
    exportContext: { filters: task.conditions, queryData: window.querySpreadsheetExportData }
  })
  try {
    const injector = instance.univer.__getInjector()
    await injector.get(LifecycleService).onStage(LifecycleStages.Rendered)
    await waitForTables(tables, injector.get(PluginRenderStatusService))
    const workbook = instance.univerApi.getActiveWorkbook().getWorkbook()
    const hasFormulas = ids.some(id => {
      const cells = workbook.getSheetBySheetId(id).getCellMatrix().getMatrix()
      return Object.values(cells).some(
        row => row && Object.values(row).some(cell => cell?.f || cell?.si)
      )
    })
    if (hasFormulas) {
      // 动态表写入可能仍有上一轮计算在途，只接受本次强制重算且已写回工作表的结果。
      const sessions = injector.get(FormulaCalculationSessionService)
      const previous = sessions.state.id
      instance.univerApi.getFormula().executeCalculation()
      await firstValueFrom(
        sessions.state$.pipe(
          filter<IFormulaCalculationSessionState>(
            state => state.id > previous && !state.stopped && state.completed && state.resultApplied
          )
        )
      )
    }
    const spills = injector.get(FormulaDataModel).getArrayFormulaCellData()[workbook.getUnitId()]
    await writeWorkbook(workbook, ids, spills, task.keepFormat, task.fileName)
  } finally {
    instance.dispose()
  }
}
