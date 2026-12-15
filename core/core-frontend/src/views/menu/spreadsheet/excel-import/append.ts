import {
  BooleanNumber,
  generateRandomId,
  type ICommandInfo,
  ICommandService,
  IPermissionService,
  IUndoRedoService,
  IUniverInstanceService,
  mergeWorksheetSnapshotWithDefault,
  UniverInstanceType,
  type Workbook
} from '@univerjs/core'
import {
  type IDefinedNameMapItem,
  IDefinedNamesService,
  ISuperTableService,
  LexerTreeBuilder,
  RemoveDefinedNameMutation,
  sequenceNodeType,
  SetDefinedNameMutation
} from '@univerjs/engine-formula'
import {
  InsertSheetMutation,
  RemoveSheetMutation,
  SCOPE_WORKBOOK_VALUE_DEFINED_NAME,
  SetWorksheetActiveOperation,
  WorkbookCreateSheetPermission,
  WorkbookEditablePermission
} from '@univerjs/sheets'
import { SpreadsheetModeService } from '../services/spreadsheet-mode.service'
import type { UniverInstance } from '../utils/univerConfig'
import { validateSheetNames, type ImportedDefinedName, type ImportedWorkbook } from './protocol'

function currentWorkbook(instance: UniverInstance) {
  return instance.univer
    .__getInjector()
    .get(IUniverInstanceService)
    .getCurrentUnitOfType<Workbook>(UniverInstanceType.UNIVER_SHEET)
}

export function getCurrentSheetNames(instance: UniverInstance): string[] {
  return (
    currentWorkbook(instance)
      ?.getSheets()
      .map(sheet => sheet.getName()) ?? []
  )
}

export function getCurrentDefinedNames(instance: UniverInstance): string[] {
  const workbook = currentWorkbook(instance)
  if (!workbook) return []
  const injector = instance.univer.__getInjector()
  const unitId = workbook.getUnitId()
  // 原生名称管理器还会拒绝与局部名称、表格或工作表同名的定义。
  const definitions: IDefinedNameMapItem =
    injector.get(IDefinedNamesService).getDefinedNameMap(unitId) || {}
  const tables = injector.get(ISuperTableService).getTableMap(unitId)
  return [
    ...Object.values(definitions).map(item => item.name),
    ...(tables?.keys() ?? []),
    ...workbook.getSheets().map(sheet => sheet.getName())
  ]
}

export function buildDefinedNames(definedNames: ImportedDefinedName[]) {
  return definedNames.map(({ name, formulaOrRefString }) => ({
    id: generateRandomId(),
    name,
    formulaOrRefString,
    localSheetId: SCOPE_WORKBOOK_VALUE_DEFINED_NAME
  }))
}

// 新增工作簿名称可能改变旧公式中未解析的标识符。只对命中的候选公式分词，排除字符串和页名。
function wouldBindExistingFormula(
  workbook: Workbook,
  names: Set<string>,
  definitions: ImportedDefinedName[]
) {
  const lexer = new LexerTreeBuilder()
  const referencesName = (formula: string) => {
    const words = formula.toLowerCase().split(/[^\p{L}\p{M}\p{N}_.]+/u)
    if (!words.some(word => names.has(word))) return false
    const nodes = lexer.sequenceNodesBuilder(formula)
    if (!nodes?.length) return true
    return nodes.some((node, index) => {
      if (typeof node === 'string') return false
      // INDIRECT 的直接文本参数也能绑定工作簿名称，普通字符串不参与名称查找。
      if (node.nodeType === sequenceNodeType.STRING && nodes[index - 1] === '(') {
        const fn = nodes[index - 2]
        if (fn && typeof fn !== 'string' && fn.token.trim().toUpperCase() === 'INDIRECT') {
          return names.has(node.token.trim().slice(1, -1).toLowerCase())
        }
      }
      if (
        node.nodeType !== sequenceNodeType.FUNCTION &&
        node.nodeType !== sequenceNodeType.DEFINED_NAME
      )
        return false
      const token = node.token.slice(node.token.lastIndexOf('!') + 1).trim()
      return names.has(token.replace(/^-/, '').toLowerCase())
    })
  }
  if (definitions.some(item => referencesName(item.formulaOrRefString))) return true
  return workbook.getSheets().some(sheet => {
    let matched = false
    sheet.getCellMatrix().forValue((_row, _col, cell) => {
      if (!cell || !cell.f || !referencesName(cell.f)) return
      matched = true
      return false
    })
    return matched
  })
}

export function appendImportedSheets(
  instance: UniverInstance,
  { sheets, definedNames }: ImportedWorkbook
): boolean {
  const workbook = currentWorkbook(instance)
  const previous = workbook?.getActiveSheet(true)
  if (!workbook || !previous || !sheets.length) return false

  const injector = instance.univer.__getInjector()
  if (injector.get(SpreadsheetModeService).isPreview()) return false
  const unitId = workbook.getUnitId()
  const permissions = injector.get(IPermissionService)
  const required = [
    new WorkbookEditablePermission(unitId),
    new WorkbookCreateSheetPermission(unitId)
  ]
  if (required.some(point => permissions.getPermissionPoint(point.id)?.value === false))
    return false

  // 对话框打开后工作簿可能发生变化，按写入时的页名和 ID 复核整批数据。
  const existing = workbook.getSheets()
  const names = sheets.map(sheet => sheet.name)
  if (
    validateSheetNames(
      names,
      existing.map(sheet => sheet.getName())
    ).some(Boolean)
  )
    return false
  const ids = new Set(existing.map(sheet => sheet.getSheetId()))
  for (const sheet of sheets) {
    if (!sheet.id || ids.has(sheet.id)) return false
    ids.add(sheet.id)
  }
  const nameService = injector.get(IDefinedNamesService)
  const definitions = buildDefinedNames(definedNames)
  if (definitions.length) {
    const occupied = new Set(
      [...getCurrentDefinedNames(instance), ...names].map(name => name.toLowerCase())
    )
    const current: IDefinedNameMapItem = nameService.getDefinedNameMap(unitId) || {}
    const nameIds = new Set(Object.keys(current))
    const incoming = new Set<string>()
    for (const { id, name } of definitions) {
      const key = name.toLowerCase()
      if (nameIds.has(id) || occupied.has(key) || incoming.has(key)) return false
      nameIds.add(id)
      incoming.add(key)
    }
    if (wouldBindExistingFormula(workbook, incoming, Object.values(current))) return false
  }
  const insert = sheets.map((sheet, index) => ({
    id: InsertSheetMutation.id,
    params: {
      unitId,
      index: existing.length + index,
      sheet: mergeWorksheetSnapshotWithDefault({ ...sheet, hidden: BooleanNumber.FALSE })
    }
  }))
  const remove = sheets
    .map(sheet => ({
      id: RemoveSheetMutation.id,
      params: { unitId, subUnitId: sheet.id, subUnitName: sheet.name }
    }))
    .reverse()
  const addNames = definitions.map(item => ({
    id: SetDefinedNameMutation.id,
    params: { unitId, ...item }
  }))
  const removeNames = addNames
    .map(({ params }) => ({ id: RemoveDefinedNameMutation.id, params }))
    .reverse()
  const activate = (subUnitId: string) => ({
    id: SetWorksheetActiveOperation.id,
    params: { unitId, subUnitId }
  })
  const restoreActive = activate(previous.getSheetId())
  const redo = [...insert, ...addNames, activate(sheets[0].id)]
  const commands = injector.get(ICommandService)
  let committed = false
  try {
    for (const command of redo) {
      if (!commands.syncExecuteCommand(command.id, command.params)) return false
    }
    // 名称与目标页共用一次历史，撤销时先移除名称，再移除其引用的工作表。
    injector.get(IUndoRedoService).pushUndoRedo({
      unitID: unitId,
      undoMutations: [restoreActive, ...removeNames, ...remove],
      redoMutations: redo
    })
    committed = true
    return true
  } catch {
    return false
  } finally {
    if (!committed) {
      // 命令监听器可能在写入之后抛错，以模型中实际出现的 ID 为准回滚。
      const rollback = (command: ICommandInfo) => {
        try {
          commands.syncExecuteCommand(command.id, command.params)
        } catch {
          // 单个监听器异常不能中断其余名称和工作表的清理。
          console.warn('Failed to roll back Excel import command', command.id)
        }
      }
      if (workbook.getActiveSheet(true)?.getSheetId() !== previous.getSheetId()) {
        rollback(restoreActive)
      }
      for (const command of removeNames) {
        if (nameService.getValueById(unitId, command.params.id)) rollback(command)
      }
      for (const command of remove) {
        if (workbook.getSheetBySheetId(command.params.subUnitId)) rollback(command)
      }
    }
  }
}
