import {
  ColorKit,
  CustomCommandExecutionError,
  Disposable,
  ICommandService,
  Inject,
  LocaleService,
  type ICommandInfo,
  type IMutationInfo,
  ObjectMatrix
} from '@univerjs/core'
import type { IColorPickerProps } from '@univerjs/design'
import { EditorColorPicker } from '@univerjs/docs-ui'
import {
  type ISetRangeValuesMutationParams,
  SetRangeValuesMutation,
  SetStyleCommand
} from '@univerjs/sheets'
import {
  FormatPainterStatus,
  IFormatPainterService,
  SetFormatPainterOperation
} from '@univerjs/sheets-ui'
import {
  BuiltInUIPart,
  ComponentManager,
  IconManager,
  IMenuManagerService,
  IShortcutService,
  IUIPartsService,
  KeyCode,
  RibbonDataGroup,
  RibbonStartGroup
} from '@univerjs/ui'
import DataEaseFunctionDropdown from '../components/DataEaseFunctionDropdown.vue'
import DataEaseInsertDropdown from '../components/DataEaseInsertDropdown.vue'
import DataEaseInsertIcon from '../components/DataEaseInsertIcon.vue'
import { createDataEaseRibbonComponent } from '../components/dataease-ribbon'
import {
  DataEaseCancelFrozenMenuFactory,
  DataEaseFreezeDropdownMenuFactory,
  DataEaseFreezeToCurrentColumnMenuFactory,
  DataEaseFreezeToCurrentRowColumnMenuFactory,
  DataEaseFreezeToCurrentRowMenuFactory
} from './freeze-menu'
import { DataEaseFunctionDropdownMenuFactory } from './function-menu'
import { DataEaseFilterMenuFactory } from './filter-menu'
import { DataEaseInsertDropdownMenuFactory } from './insert-menu'
import { DataEaseInsertDropdownOperation } from './insert-operation'
import { DataEaseSortMenuFactory } from './sort-menu'
import {
  DATAEASE_CANCEL_FROZEN_COMMAND_ID,
  DATAEASE_FUNCTION_DROPDOWN_COMPONENT,
  DATAEASE_FUNCTION_DROPDOWN_MENU_ID,
  DATAEASE_FILTER_MENU_ID,
  DATAEASE_FREEZE_DROPDOWN_MENU_ID,
  DATAEASE_INSERT_DROPDOWN_COMPONENT,
  DATAEASE_INSERT_DROPDOWN_MENU_ID,
  DATAEASE_SET_COLUMN_FROZEN_COMMAND_ID,
  DATAEASE_SET_ROW_FROZEN_COMMAND_ID,
  DATAEASE_SET_SELECTION_FROZEN_COMMAND_ID,
  DATAEASE_SORT_MENU_ID
} from '../config/ribbon-config'
import { SpreadsheetModeService } from '../../../services/spreadsheet-mode.service'
import { TableUserStyleService } from '../../DataEaseRuntimePlugin/services/table'
import { DATAEASE_BLOCKED_PROTECTION_COMMAND_IDS } from '../config/protection-config'

function parsePickerColor(value?: string): ColorKit | undefined {
  if (!value) return

  try {
    const color = new ColorKit(value)
    if (!color.isValid) return

    // ColorKit 对部分异常色值仍会返回 isValid，需排除 NaN 和越界通道。
    const { r, g, b } = color.toRgb()
    const validRgb = [r, g, b].every(
      channel => Number.isInteger(channel) && channel >= 0 && channel <= 255
    )
    const alpha = color.getAlpha()
    if (validRgb && alpha >= 0 && alpha <= 1) return color
  } catch {
    // 残缺的颜色字符串可能触发解析异常，交给选择器使用默认色。
    return
  }
}

function normalizeColorPickerProps(props: IColorPickerProps): IColorPickerProps {
  // 网页粘贴的字色和背景色可能是 RGB 字符串，仅在打开面板时适配原生选择器的格式。
  const color = parsePickerColor(props.value)
  const useRgba = props.format === 'rgba' || (color?.getAlpha() ?? 1) < 1
  return {
    ...props,
    format: useRgba ? 'rgba' : 'hex',
    value: useRgba ? color?.toRgbString() : color?.toHexString(),
    onChange: value => {
      if (parsePickerColor(value)) props.onChange?.(value)
    }
  }
}

export class DataEaseToolbarUIController extends Disposable {
  constructor(
    @ICommandService private readonly commandService: ICommandService,
    @IMenuManagerService private readonly menuManagerService: IMenuManagerService,
    @IShortcutService private readonly shortcutService: IShortcutService,
    @IUIPartsService private readonly uiPartsService: IUIPartsService,
    @IFormatPainterService private readonly formatPainterService: IFormatPainterService,
    @Inject(ComponentManager) private readonly componentManager: ComponentManager,
    @Inject(IconManager) private readonly iconManager: IconManager,
    @Inject(LocaleService) private readonly localeService: LocaleService,
    @Inject(TableUserStyleService)
    private readonly tableUserStyleService: TableUserStyleService,
    @Inject(SpreadsheetModeService)
    private readonly spreadsheetModeService: SpreadsheetModeService
  ) {
    super()
    this.initProtectionGuard()
    this.initFormatPainterHook()
    this.initFormatPainterShortcut()
    this.initComponents()
    this.initMenus()
    this.initUIParts()
  }

  private initFormatPainterShortcut(): void {
    this.disposeWithMe(
      this.shortcutService.registerShortcut({
        id: SetFormatPainterOperation.id,
        binding: KeyCode.ESC,
        priority: 1000,
        // 仅在格式刷生效时接管 Esc，避免影响编辑器、弹窗等原有退出行为。
        preconditions: () => this.formatPainterService.getStatus() !== FormatPainterStatus.OFF,
        staticParameters: {
          status: FormatPainterStatus.OFF
        }
      })
    )
  }

  private initFormatPainterHook(): void {
    this.formatPainterService.addHook({
      id: 'dataease-format-painter',
      onBeforeApply: ({ unitId, subUnitId, redoMutationsInfo, undoMutationsInfo }) => {
        this.tableUserStyleService.sanitizeFormatPainter(
          redoMutationsInfo,
          undoMutationsInfo,
          unitId,
          subUnitId
        )
        this.markFormatPainterStyleMutations(redoMutationsInfo)
        this.markFormatPainterStyleMutations(undoMutationsInfo)
        return true
      }
    })
  }

  private markFormatPainterStyleMutations(mutations: IMutationInfo[]): void {
    mutations.forEach(mutation => {
      if (mutation.id !== SetRangeValuesMutation.id) {
        return
      }

      const params = mutation.params as ISetRangeValuesMutationParams
      if (!this.isStyleOnlyMutation(params)) {
        return
      }

      // 将格式刷的纯样式写入标记为样式操作，避免公式插件误判为内容修改并清除公式。
      params.trigger = SetStyleCommand.id
    })
  }

  private isStyleOnlyMutation(params: ISetRangeValuesMutationParams): boolean {
    if (!params.cellValue) {
      return false
    }

    let hasCell = false
    let styleOnly = true
    new ObjectMatrix(params.cellValue).forValue((_row, _column, cell) => {
      hasCell = true
      if (!cell || Object.keys(cell).some(key => key !== 's')) {
        styleOnly = false
        return false
      }
    })

    return hasCell && styleOnly
  }

  private initProtectionGuard(): void {
    this.disposeWithMe(
      this.commandService.beforeCommandExecuted(command => this.assertProtectionCommandAllowed(command))
    )
  }

  /**
   * 菜单隐藏负责常规用户入口，此处继续拦截快捷键、API 或后续新增入口
   * 对保护 Command 和 Mutation 的直接调用。
   */
  private assertProtectionCommandAllowed(command: Readonly<ICommandInfo>): void {
    if (!DATAEASE_BLOCKED_PROTECTION_COMMAND_IDS.has(command.id)) {
      return
    }

    throw new CustomCommandExecutionError('Spreadsheet protection is disabled')
  }

  private initComponents(): void {
    this.disposeWithMe(
      this.componentManager.register('DataEaseInsertIcon', DataEaseInsertIcon, {
        framework: 'vue3'
      })
    )
    const insertIcon = this.componentManager.get('DataEaseInsertIcon')
    const { createElement } = this.componentManager.reactUtils
    this.disposeWithMe(
      this.componentManager.register(
        EditorColorPicker.componentKey,
        (props: IColorPickerProps) =>
          createElement(EditorColorPicker, normalizeColorPickerProps(props)),
        { override: true }
      )
    )
    // 复用 Vue 适配器，并由当前 Univer 实例提供语言，避免与页面语言状态分离。
    this.disposeWithMe(
      this.iconManager.register('DataEaseInsertIcon', props =>
        createElement(insertIcon, {
          ...props,
          label: this.localeService.t('dataease-spreadsheet.menu.insert')
        })
      )
    )
    this.disposeWithMe(
      this.componentManager.register(DATAEASE_INSERT_DROPDOWN_COMPONENT, DataEaseInsertDropdown, {
        framework: 'vue3'
      })
    )
    this.disposeWithMe(
      this.componentManager.register(DATAEASE_FUNCTION_DROPDOWN_COMPONENT, DataEaseFunctionDropdown, {
        framework: 'vue3'
      })
    )
  }

  private initMenus(): void {
    this.disposeWithMe(this.commandService.registerCommand(DataEaseInsertDropdownOperation))
    this.menuManagerService.mergeMenu({
      [RibbonStartGroup.OTHERS]: {
        [DATAEASE_INSERT_DROPDOWN_MENU_ID]: {
          order: 10,
          menuItemFactory: DataEaseInsertDropdownMenuFactory
        }
      },
      [RibbonDataGroup.ORGANIZATION]: {
        [DATAEASE_FILTER_MENU_ID]: {
          order: 2,
          menuItemFactory: DataEaseFilterMenuFactory
        },
        [DATAEASE_SORT_MENU_ID]: {
          order: 3,
          menuItemFactory: DataEaseSortMenuFactory
        },
        [DATAEASE_FREEZE_DROPDOWN_MENU_ID]: {
          order: 0,
          menuItemFactory: DataEaseFreezeDropdownMenuFactory,
          [DATAEASE_SET_ROW_FROZEN_COMMAND_ID]: {
            order: 0,
            menuItemFactory: DataEaseFreezeToCurrentRowMenuFactory
          },
          [DATAEASE_SET_COLUMN_FROZEN_COMMAND_ID]: {
            order: 1,
            menuItemFactory: DataEaseFreezeToCurrentColumnMenuFactory
          },
          [DATAEASE_SET_SELECTION_FROZEN_COMMAND_ID]: {
            order: 2,
            menuItemFactory: DataEaseFreezeToCurrentRowColumnMenuFactory
          },
          [DATAEASE_CANCEL_FROZEN_COMMAND_ID]: {
            order: 3,
            menuItemFactory: DataEaseCancelFrozenMenuFactory
          }
        },
        [DATAEASE_FUNCTION_DROPDOWN_MENU_ID]: {
          order: 5,
          menuItemFactory: DataEaseFunctionDropdownMenuFactory
        }
      }
    })
  }

  private initUIParts(): void {
    if (this.spreadsheetModeService.isPreview()) {
      return
    }
    this.disposeWithMe(
      this.uiPartsService.registerComponent(
        BuiltInUIPart.CUSTOM_HEADER,
        () => createDataEaseRibbonComponent(this.componentManager, this.menuManagerService)
      )
    )
  }
}
