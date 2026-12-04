import type { IWorkbookData } from '@univerjs/core'
import { LifecycleService, LifecycleStages } from '@univerjs/core'
import {
  deserializeRangeWithSheet,
  FormulaCalculationSessionService,
  FormulaDataModel,
  LexerTreeBuilder,
  sequenceNodeType
} from '@univerjs/engine-formula'
import '@univerjs/engine-formula/facade'
import { firstValueFrom, filter, startWith } from 'rxjs'
import { PluginRenderStatusService } from '../plugins/DataEaseRuntimePlugin/services/table/plugin-render-status.service'
import type { PluginConfig, TablePluginConfig } from '../types/plugin'
import {
  extractPluginInstancesFromWorkbook,
  withSpreadsheetPluginResource
} from '../utils/plugin-resource'
import { createUniverInstance } from '../utils/univerConfig'
import type { SpreadsheetExportRequest } from './api'
import type { SpreadsheetExportQuery } from './types'
import { writeWorkbook } from './write-workbook'

export type ExportTask = SpreadsheetExportRequest & { spreadsheetId: string }

declare global {
  interface Window {
    querySpreadsheetExportData?: SpreadsheetExportQuery
    renderSpreadsheetExport?: (task: ExportTask) => Promise<void>
  }
}

function dependencySheets(book: IWorkbookData, selected: Set<string>) {
  const lexer = new LexerTreeBuilder()
  const sheets = new Set(selected)
  const idsByName = new Map(book.sheetOrder.map(id => [book.sheets[id].name.toLowerCase(), id]))
  // 传递依赖可含隐藏页。命名区域、结构化引用和动态地址无法静态定位时，交给整个工作簿计算。
  for (const id of sheets) {
    if (sheets.size === book.sheetOrder.length) break
    for (const row of Object.values(book.sheets[id].cellData || {})) {
      if (!row) continue
      for (const cell of Object.values(row)) {
        if (!cell?.f) continue
        const nodes = lexer.sequenceNodesBuilder(cell.f)
        if (!nodes?.length) return new Set(book.sheetOrder)
        for (const [index, node] of nodes.entries()) {
          if (typeof node === 'string') continue
          if (node.nodeType === sequenceNodeType.REFERENCE && node.token.includes('!')) {
            const { sheetName } = deserializeRangeWithSheet(node.token)
            const dependency = idsByName.get(sheetName?.toLowerCase())
            if (!dependency) return new Set(book.sheetOrder)
            sheets.add(dependency)
          } else if (
            node.nodeType === sequenceNodeType.TABLE ||
            node.nodeType === sequenceNodeType.DEFINED_NAME ||
            (node.nodeType === sequenceNodeType.FUNCTION &&
              (nodes[index + 1] !== '(' || node.token.toUpperCase() === 'INDIRECT'))
          ) {
            return new Set(book.sheetOrder)
          }
        }
      }
    }
  }
  return sheets
}

function isTable(plugin: PluginConfig): plugin is TablePluginConfig {
  return plugin.type === 'detail' || plugin.type === 'pivot'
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
  let tables = extractPluginInstancesFromWorkbook(book).filter(isTable)
  if (tables.some(table => !selected.has(table.placement.sheetId))) {
    const dependencies = dependencySheets(book, selected)
    tables = tables.filter(table => dependencies.has(table.placement.sheetId))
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
          filter(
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
