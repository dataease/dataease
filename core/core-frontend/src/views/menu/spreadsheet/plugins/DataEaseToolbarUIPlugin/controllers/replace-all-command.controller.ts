import { Disposable, ICommandService, Injector, LocaleService } from '@univerjs/core'
import { IFindReplaceService, ReplaceAllMatchesCommand } from '@univerjs/find-replace'
import { IMessageService } from '@univerjs/ui'
import { trackReplaceAll } from '../../../services/replace-all-context'
import type { TableType } from '../../DataEaseRuntimePlugin/services/table'

export class ReplaceAllCommandController extends Disposable {
  constructor(@ICommandService commands: ICommandService) {
    super()
    commands.unregisterCommand(ReplaceAllMatchesCommand.id)
    this.disposeWithMe(
      commands.registerCommand({
        ...ReplaceAllMatchesCommand,
        handler: async (accessor, params, options) => {
          const blockedTables = new Set<TableType>()
          const messages = accessor.get(IMessageService)
          const replaceAll = () =>
            trackReplaceAll(commands, accessor.get(IFindReplaceService), blockedTables)
          const show: IMessageService['show'] = message => {
            const [first] = blockedTables
            if (!first) return messages.show(message)
            const type = blockedTables.size > 1 ? 'both' : first
            const locale = accessor.get(LocaleService)
            const content = locale.t(`dataease-spreadsheet.replaceBlocked.${type}`, message.content)
            return messages.show({ ...message, content })
          }

          // 仅为本次命令合并提示，确认、替换、撤销及结果统计仍由 Univer 处理。
          const scope = accessor.get(Injector).createChild([
            [IFindReplaceService, { useValue: { replaceAll } }],
            [IMessageService, { useValue: { show } }]
          ])
          try {
            return await scope.invoke(ReplaceAllMatchesCommand.handler, params, options)
          } finally {
            scope.dispose()
          }
        }
      })
    )
  }
}
