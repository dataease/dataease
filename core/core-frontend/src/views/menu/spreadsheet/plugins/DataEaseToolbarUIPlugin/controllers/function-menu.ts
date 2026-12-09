import type { IAccessor } from '@univerjs/core'
import { ICommandService, LocaleService, UniverInstanceType } from '@univerjs/core'
import { FunctionType, IDescriptionService } from '@univerjs/engine-formula'
import {
  RangeProtectionPermissionEditPoint,
  WorkbookEditablePermission,
  WorksheetEditPermission,
  WorksheetSetCellValuePermission
} from '@univerjs/sheets'
import {
  InsertFunctionOperation,
  MORE_FUNCTIONS_COMPONENT,
  MoreFunctionsOperation
} from '@univerjs/sheets-formula-ui'
import { getCurrentRangeDisable$ } from '@univerjs/sheets-ui'
import type { IMenuSelectorItem } from '@univerjs/ui'
import {
  getMenuHiddenObservable,
  IContextMenuHostService,
  ISidebarService,
  MenuItemType
} from '@univerjs/ui'
import {
  DATAEASE_FUNCTION_DROPDOWN_COMPONENT,
  DATAEASE_FUNCTION_DROPDOWN_MENU_ID
} from '../config/ribbon-config'

const COMMON_FUNCTIONS = ['SUMIF', 'SUM', 'AVERAGE', 'IF', 'COUNT', 'SIN']

type DataEaseFunctionItem = {
  name: string
  desc: string
}

type DataEaseFunctionCategory = {
  key: string
  label: string
  functions: DataEaseFunctionItem[]
}

export type DataEaseFunctionDropdownProps = {
  commonFunctions: string[]
  categories: DataEaseFunctionCategory[]
  allFunctionsLabel: string
  onToggleAllFunctions: () => void
  onChange?: (name: string) => void
}

type FunctionCategoryConfig = {
  key: string
  localeKey: string
  type: FunctionType
}

const FUNCTION_CATEGORY_CONFIGS: FunctionCategoryConfig[] = [
  {
    key: 'financial',
    localeKey: 'sheets-formula-ui.functionType.financial',
    type: FunctionType.Financial
  },
  {
    key: 'logical',
    localeKey: 'sheets-formula-ui.functionType.logical',
    type: FunctionType.Logical
  },
  {
    key: 'text',
    localeKey: 'sheets-formula-ui.functionType.text',
    type: FunctionType.Text
  },
  {
    key: 'date',
    localeKey: 'sheets-formula-ui.functionType.date',
    type: FunctionType.Date
  },
  {
    key: 'lookup',
    localeKey: 'sheets-formula-ui.functionType.lookup',
    type: FunctionType.Lookup
  },
  {
    key: 'math',
    localeKey: 'sheets-formula-ui.functionType.math',
    type: FunctionType.Math
  },
  {
    key: 'statistical',
    localeKey: 'sheets-formula-ui.functionType.statistical',
    type: FunctionType.Statistical
  },
  {
    key: 'engineering',
    localeKey: 'sheets-formula-ui.functionType.engineering',
    type: FunctionType.Engineering
  },
  {
    key: 'information',
    localeKey: 'sheets-formula-ui.functionType.information',
    type: FunctionType.Information
  },
  {
    key: 'database',
    localeKey: 'sheets-formula-ui.functionType.database',
    type: FunctionType.Database
  }
]

const getFunctionCategories = (
  accessor: IAccessor,
  localeService: LocaleService
): DataEaseFunctionCategory[] => {
  const descriptionService = accessor.get(IDescriptionService)

  return FUNCTION_CATEGORY_CONFIGS.map(({ key, localeKey, type }) => ({
    key,
    label: localeService.t(localeKey),
    functions: descriptionService.getSearchListByType(type).map(item => ({
      name: item.name,
      desc: localeService.t(item.desc || '')
    }))
  })).filter(category => category.functions.length > 0)
}

export function DataEaseFunctionDropdownMenuFactory(
  accessor: IAccessor
): IMenuSelectorItem<string> {
  const localeService = accessor.get(LocaleService)
  let categories: DataEaseFunctionCategory[] = []

  try {
    categories = getFunctionCategories(accessor, localeService)
  } catch {
    // 函数说明服务不可用时，一级菜单仍可直接插入常用函数。
  }

  const onToggleAllFunctions = () => {
    const sidebar = accessor.get(ISidebarService)
    // 侧栏由多个功能共用，只在当前显示函数侧栏时执行关闭。
    if (sidebar.visible && sidebar.options.children?.label === MORE_FUNCTIONS_COMPONENT) {
      sidebar.close()
      accessor.get(IContextMenuHostService).closeAll()
      return
    }
    void accessor.get(ICommandService).executeCommand(MoreFunctionsOperation.id)
  }

  return {
    id: DATAEASE_FUNCTION_DROPDOWN_MENU_ID,
    commandId: InsertFunctionOperation.id,
    type: MenuItemType.SELECTOR,
    icon: 'FunctionIcon',
    tooltip: 'dataease-spreadsheet.menu.function',
    slot: true,
    selections: [
      {
        label: {
          name: DATAEASE_FUNCTION_DROPDOWN_COMPONENT,
          hoverable: false,
          selectable: false,
          props: {
            commonFunctions: COMMON_FUNCTIONS,
            categories,
            allFunctionsLabel: localeService.t('sheets-formula-ui.moreFunctions.allFunctions'),
            onToggleAllFunctions
          } satisfies DataEaseFunctionDropdownProps
        },
        value: ''
      }
    ],
    // 两级菜单都可以插入公式，沿用 Univer 原生函数菜单的编辑权限。
    disabled$: getCurrentRangeDisable$(accessor, {
      workbookTypes: [WorkbookEditablePermission],
      worksheetTypes: [WorksheetEditPermission, WorksheetSetCellValuePermission],
      rangeTypes: [RangeProtectionPermissionEditPoint]
    }),
    hidden$: getMenuHiddenObservable(accessor, UniverInstanceType.UNIVER_SHEET)
  }
}
