import {
  CellValueType,
  DateSystem,
  getPlainText,
  InterceptorEffectEnum,
  MAX_COLUMN_COUNT,
  MAX_ROW_COUNT,
  ObjectMatrix
} from '@univerjs/core'
import type {
  ICellData,
  ICellInterceptor,
  IDocumentBody,
  IStyleData,
  Workbook,
  Worksheet
} from '@univerjs/core'
import { extractFormulaError } from '@univerjs/engine-formula'
import type { IArrayFormulaUnitCellType } from '@univerjs/engine-formula'
import { InterceptCellContentPriority } from '@univerjs/sheets'
import ExcelJS from 'exceljs'
import { saveAs } from 'file-saver'
import { excelFont, excelStyle } from './format'

const excelErrors: ReadonlySet<string> = new Set(Object.values(ExcelJS.ErrorValue))

function keepBeforeNumberFormatting(interceptor: ICellInterceptor<ICellData, unknown>) {
  // 条件格式与数字格式的优先级均为 10，前者只参与样式，仍需保留。
  const valueAndStyle = InterceptorEffectEnum.Style | InterceptorEffectEnum.Value
  return (
    interceptor.priority !== InterceptCellContentPriority.NUMFMT ||
    interceptor.effect !== valueAndStyle
  )
}

function richText(body: IDocumentBody, baseStyle?: IStyleData): ExcelJS.CellValue {
  const text = body.dataStream
  if (!baseStyle || !body.textRuns?.length) return getPlainText(text).replace(/\r\n?/g, '\n')
  // Univer 的段落使用 CR，尾部 CRLF 是文档结束标记；先按原文下标切分再移除标记。
  const end = text.endsWith('\r\n') ? text.length - 2 : text.length
  const runs: ExcelJS.RichText[] = []
  let offset = 0
  const append = (to: number, style = baseStyle) => {
    if (to <= offset) return
    const part = getPlainText(text.slice(offset, to).replace(/\r\n?/g, '\n'))
    if (part) runs.push({ text: part, font: excelFont(style) })
    offset = to
  }
  for (const run of body.textRuns) {
    append(Math.min(run.st, end))
    append(Math.min(run.ed, end), { ...baseStyle, ...run.ts })
  }
  append(end)
  return runs.length ? { richText: runs } : ''
}

function cellValue(cell: ICellData, style?: IStyleData): ExcelJS.CellValue {
  if (cell.p?.body && !cell.f && !cell.si) return richText(cell.p.body, style)
  const value = cell.v
  if (value == null) return null
  if (cell.t === CellValueType.BOOLEAN) {
    return value === true || value === 1 || String(value).toUpperCase() === 'TRUE' || value === '1'
  }
  if (cell.t === CellValueType.NUMBER && typeof value === 'string' && value.trim()) {
    const number = Number(value)
    if (Number.isFinite(number)) return number
  }
  if (cell.t === CellValueType.STRING && typeof value === 'string' && excelErrors.has(value)) {
    return { error: value as ExcelJS.CellErrorValue['error'] }
  }
  if (cell.t === CellValueType.STRING || cell.t === CellValueType.FORCE_STRING) return String(value)
  return value
}

function checkPosition(sheet: Worksheet, row: number, col: number) {
  if (
    !Number.isInteger(row) ||
    row < 0 ||
    row >= MAX_ROW_COUNT ||
    !Number.isInteger(col) ||
    col < 0 ||
    col >= MAX_COLUMN_COUNT
  ) {
    throw new Error(`${sheet.getName()}：第 ${row + 1} 行、第 ${col + 1} 列超出 Excel 支持范围`)
  }
}

function setDimensions(sheet: Worksheet, output: ExcelJS.Worksheet) {
  const config = sheet.getConfig()
  // 与导入相同的换算，Univer 行高列宽是像素，Excel 分别使用磅和字符宽。
  if (config.defaultRowHeight > 0)
    output.properties.defaultRowHeight = (config.defaultRowHeight * 72) / 96
  if (config.defaultColumnWidth > 0)
    output.properties.defaultColWidth = config.defaultColumnWidth / 7
  for (const [key, data] of Object.entries(config.columnData || {})) {
    const index = Number(key)
    checkPosition(sheet, 0, index)
    const column = output.getColumn(index + 1)
    if (data.w > 0) column.width = data.w / 7
    if (data.hd) column.hidden = true
    const style = sheet.getColumnStyle(index)
    if (style) column.style = excelStyle(style)
  }
  for (const [key, data] of Object.entries(config.rowData || {})) {
    const index = Number(key)
    checkPosition(sheet, index, 0)
    const row = output.getRow(index + 1)
    const height = data.ia && data.ah > 0 ? data.ah : data.h
    if (height > 0) row.height = (height * 72) / 96
    if (data.hd) row.hidden = true
    const style = sheet.getRowStyle(index)
    if (style) Object.assign(row, excelStyle(style))
  }
}

function writeSheet(
  sheet: Worksheet,
  output: ExcelJS.Worksheet,
  spillData: NonNullable<IArrayFormulaUnitCellType[string]>[string],
  keepFormat: boolean
) {
  if (keepFormat) setDimensions(sheet, output)
  const styles = new Map<string, Partial<ExcelJS.Style>>()
  function writeCell(row: number, col: number, raw: ICellData, spill?: ICellData) {
    // 未落入工作表矩阵的数组结果也要输出，公式数组中的空元素与 Univer 一致按 0 处理。
    const data = spill || raw
    if (!keepFormat && data.v == null && !data.p && !data.f && !data.si && !spill) return
    checkPosition(sheet, row, col)
    const cell = output.getCell(row + 1, col + 1)
    // 公式可以合法返回文本 "#N/A"；引擎用 FORCE_STRING 将它和真正的错误区分。
    const error = data.t !== CellValueType.FORCE_STRING && extractFormulaError(data, !!spill)
    if (error) throw new Error(`${sheet.getName()}!${cell.address}：${error}`)
    let style: IStyleData | undefined
    let value = data
    if (keepFormat) {
      // 保留动态表的万、亿缩放，但在数字格式把数值转成显示字符串前读取。XLSX 自行展示数字格式。
      const display = sheet.getCellWithFilteredInterceptors(
        row,
        col,
        'dataease-excel-export',
        keepBeforeNumberFormatting
      )
      style = sheet.getComposedCellStyleByCellData(row, col, display)
      const key = JSON.stringify(style)
      if (!styles.has(key)) styles.set(key, excelStyle(style))
      cell.style = styles.get(key)
      if (
        display &&
        typeof data.v === 'number' &&
        typeof display.v === 'number' &&
        display.v !== data.v
      ) {
        value = { ...data, v: display.v }
      }
    }
    const result = spill && data.v == null && data.t == null ? 0 : cellValue(value, style)
    if (typeof result === 'number' && !Number.isFinite(result)) {
      throw new Error(`${sheet.getName()}!${cell.address}：Excel 不支持此数值`)
    }
    if (
      (typeof result === 'string' && result.length > 32767) ||
      (result &&
        typeof result === 'object' &&
        'richText' in result &&
        result.richText.reduce((length, run) => length + run.text.length, 0) > 32767)
    ) {
      throw new Error(`${sheet.getName()}!${cell.address}：文本超过 Excel 的 32767 字符限制`)
    }
    cell.value = result
  }
  const matrix = sheet.getCellMatrix()
  matrix.forValue((row, col, raw) => {
    if (raw) writeCell(row, col, raw, spillData?.[row]?.[col] || undefined)
    return true
  })
  if (spillData) {
    new ObjectMatrix(spillData).forValue((row, col, spill) => {
      if (spill && !matrix.getValue(row, col)) writeCell(row, col, spill, spill)
      return true
    })
  }
  if (keepFormat) {
    for (const range of sheet.getMergeData()) {
      checkPosition(sheet, range.startRow, range.startColumn)
      checkPosition(sheet, range.endRow, range.endColumn)
      output.mergeCellsWithoutStyle(
        range.startRow + 1,
        range.startColumn + 1,
        range.endRow + 1,
        range.endColumn + 1
      )
    }
  }
}

export async function writeWorkbook(
  source: Workbook,
  sheetIds: string[],
  spills: IArrayFormulaUnitCellType[string],
  keepFormat: boolean,
  fileName: string
) {
  const book = new ExcelJS.Workbook()
  book.properties.date1904 = source.getDateSystem() === DateSystem.Date1904
  for (const id of sheetIds) {
    const sheet = source.getSheetBySheetId(id)
    if (!sheet) throw new Error(`工作表不存在：${id}`)
    const name = sheet.getName()
    // ExcelJS 会静默截断超长页签名，任务应报告原页签名，避免产出内容与选择不一致。
    if (!name || name.length > 31) throw new Error(`工作表名称不符合 Excel 的长度限制：${name}`)
    writeSheet(sheet, book.addWorksheet(name), spills?.[id], keepFormat)
  }
  const buffer = await book.xlsx.writeBuffer()
  const blob = new Blob([buffer], {
    type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
  })
  saveAs(blob, fileName + '.xlsx')
}
