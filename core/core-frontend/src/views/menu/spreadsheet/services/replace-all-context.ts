import type { ICommandInfo, ICommandService } from '@univerjs/core'
import type { IFindReplaceService } from '@univerjs/find-replace'
import { type ISetRangeValuesCommandParams, SetRangeValuesCommand } from '@univerjs/sheets'
import { SheetReplaceCommand } from '@univerjs/sheets-find-replace'
import type { TableType } from '../plugins/DataEaseRuntimePlugin/services/table'

type SheetReplaceParams = NonNullable<Parameters<typeof SheetReplaceCommand.handler>[1]>

// Univer 按工作表将同一份值矩阵传给写入命令，用它关联本次替换，避免误吞普通编辑提示。
const blockedTablesByValue = new WeakMap<object, Set<TableType>>()

export function trackReplaceAll(
  commands: ICommandService,
  find: IFindReplaceService,
  blockedTables: Set<TableType>
) {
  const listener = commands.beforeCommandExecuted(command => {
    if (command.id !== SheetReplaceCommand.id) return
    const { replacements } = command.params as SheetReplaceParams
    for (const { value } of replacements) blockedTablesByValue.set(value, blockedTables)
  })
  try {
    // replaceAll 在首次异步等待前派发工作表命令，只监听本次派发。
    return find.replaceAll()
  } finally {
    listener.dispose()
  }
}

export function recordReplaceAllBlock(command: Readonly<ICommandInfo>, type: TableType): boolean {
  if (command.id !== SetRangeValuesCommand.id) return false
  const value = (command.params as ISetRangeValuesCommandParams)?.value
  const blockedTables = blockedTablesByValue.get(value)
  if (!blockedTables) return false
  blockedTablesByValue.delete(value)
  blockedTables.add(type)
  return true
}
