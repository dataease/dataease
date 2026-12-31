import {
  DataValidationRenderMode,
  type IDataValidationRule,
  type IWorkbookData
} from '@univerjs/core'
import {
  deserializeRangeWithSheet,
  ERROR_TYPE_SET,
  LexerTreeBuilder,
  sequenceNodeType
} from '@univerjs/engine-formula'
import {
  type IConditionFormattingRule,
  SHEET_CONDITIONAL_FORMATTING_PLUGIN
} from '@univerjs/sheets-conditional-formatting'
import { DATA_VALIDATION_PLUGIN_NAME } from '@univerjs/sheets-data-validation'
import type { TablePluginConfig } from '../types/plugin'
import { extractPluginInstancesFromWorkbook } from '../utils/plugin-resource'

const formulaLiterals = new Set<string>(['TRUE', 'FALSE', ...ERROR_TYPE_SET])

function* selectedRules<T>(book: IWorkbookData, selected: ReadonlySet<string>, name: string) {
  for (const { name: plugin, data } of book.resources || []) {
    if (plugin !== name || !data) continue
    const bySheet: Record<string, T[]> = typeof data === 'string' ? JSON.parse(data) : data
    for (const id of selected) {
      const rules = bySheet?.[id]
      if (Array.isArray(rules)) yield* rules
    }
  }
}

// 只有输出页需要保留格式，条件格式和彩色下拉的公式也可能引用未勾选的工作表。
function* formatFormulas(book: IWorkbookData, selected: ReadonlySet<string>) {
  const formats = selectedRules<IConditionFormattingRule>(
    book,
    selected,
    SHEET_CONDITIONAL_FORMATTING_PLUGIN
  )
  for (const { rule } of formats) {
    if (rule.type === 'highlightCell') {
      if (rule.subType === 'formula') yield rule.value
      continue
    }
    const { config } = rule
    if (!config) continue
    const thresholds = Array.isArray(config)
      ? config.map(item => item.value)
      : [config.min, config.max]
    for (const threshold of thresholds) {
      if (threshold?.type === 'formula' && typeof threshold.value === 'string') {
        yield threshold.value
      }
    }
  }
  const validations = selectedRules<IDataValidationRule>(
    book,
    selected,
    DATA_VALIDATION_PLUGIN_NAME
  )
  for (const { type, renderMode, formula1, formula2 } of validations) {
    if (type !== 'list' || !formula2?.trim() || !formula1?.startsWith('=')) continue
    if (
      renderMode === DataValidationRenderMode.TEXT ||
      renderMode === DataValidationRenderMode.ARROW
    ) {
      yield formula1
    }
  }
}

/** 提交和浏览器渲染共用取数范围，输出页仍由用户勾选决定。 */
export function getExportTables(
  book: IWorkbookData,
  selected: ReadonlySet<string>,
  keepFormat: boolean
) {
  const tables = extractPluginInstancesFromWorkbook(book).filter(
    (plugin): plugin is TablePluginConfig => plugin.type === 'detail' || plugin.type === 'pivot'
  )
  if (tables.every(table => selected.has(table.placement.sheetId))) return tables

  const lexer = new LexerTreeBuilder()
  const sheets = new Set(selected)
  const idsByName = new Map<string, string>()
  for (const id of book.sheetOrder) {
    const name = book.sheets[id]?.name?.toLowerCase()
    if (name) idsByName.set(name, idsByName.has(name) ? '' : id)
  }

  // 命名区域、结构化引用和动态地址无法静态定位时，保留整簿动态表。
  function addReferences(formula: string) {
    const nodes = lexer.sequenceNodesBuilder(formula)
    if (!nodes?.length) return false
    for (const [index, node] of nodes.entries()) {
      if (typeof node === 'string') continue
      if (node.nodeType === sequenceNodeType.TABLE) return false
      if (node.nodeType === sequenceNodeType.REFERENCE && node.token.includes('!')) {
        const { sheetName } = deserializeRangeWithSheet(node.token.trim())
        const dependency = idsByName.get(sheetName?.toLowerCase())
        if (!dependency) return false
        sheets.add(dependency)
      } else if (
        node.nodeType === sequenceNodeType.FUNCTION ||
        node.nodeType === sequenceNodeType.DEFINED_NAME
      ) {
        // Univer 也会将不带括号的布尔值、错误常量和名称标为函数。
        const name = node.token
          .trim()
          .replace(/^[-+@\s]+/, '')
          .toUpperCase()
        if (node.nodeType === sequenceNodeType.FUNCTION && nodes[index + 1] === '(') {
          if (/^(?:_(?:XLFN|XLWS|XLETA)\.)*INDIRECT$/.test(name)) return false
        } else if (!formulaLiterals.has(name)) {
          return false
        }
      }
    }
    return true
  }

  if (keepFormat) {
    for (const formula of formatFormulas(book, selected)) {
      if (!addReferences(formula)) return tables
    }
  }
  // Set 迭代会继续访问新加入的依赖页，包含隐藏页，循环引用只处理一次。
  for (const id of sheets) {
    if (sheets.size === book.sheetOrder.length) break
    const cells = book.sheets[id]?.cellData
    if (!cells) continue
    for (const rowIndex in cells) {
      const row = cells[rowIndex]
      if (!row) continue
      for (const columnIndex in row) {
        const formula = row[columnIndex]?.f
        if (formula && !addReferences(formula)) return tables
      }
    }
  }
  return tables.filter(table => sheets.has(table.placement.sheetId))
}
