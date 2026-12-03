import type { Dependency } from '@univerjs/core'
import { Inject, Injector, Plugin, touchDependencies, UniverInstanceType } from '@univerjs/core'
import { DataEaseFilterController } from './controllers/filter.controller'
import { FilterInstanceService } from './services/filter-instance.service'
import { SpreadsheetFilterRuntimeService } from './services/filter-runtime.service'
import { FilterDatasetReplacementAdapter } from './services/filter-dataset-replacement.adapter'
import { FilterConfigContextService } from './services/filter-config-context.service'
import './adapter'
import './styles/query-control.less'
import type { SpreadsheetRuntimeOptions } from '../../types/mode'

export const DATAEASE_FILTER_PLUGIN = 'DATAEASE_FILTER_PLUGIN'

export class DataEaseFilterPlugin extends Plugin {
  static override type = UniverInstanceType.UNIVER_SHEET
  static override pluginName = DATAEASE_FILTER_PLUGIN

  constructor(
    private readonly options: SpreadsheetRuntimeOptions = {},
    @Inject(Injector) protected readonly _injector: Injector
  ) {
    super()
  }

  override onStarting(): void {
    const dependencies: Dependency[] = [
      [DataEaseFilterController],
      [FilterInstanceService],
      [SpreadsheetFilterRuntimeService],
      [FilterConfigContextService],
      [FilterDatasetReplacementAdapter]
    ]

    dependencies.forEach(d => this._injector.add(d))
  }

  override onRendered(): void {
    // 导出时保留插件依赖的服务，但不挂载查询栏或重新初始化控件默认值。
    if (this.options.exportContext) return
    touchDependencies(this._injector, [
      [DataEaseFilterController],
      [FilterInstanceService],
      [SpreadsheetFilterRuntimeService],
      [FilterDatasetReplacementAdapter]
    ])
  }
}
