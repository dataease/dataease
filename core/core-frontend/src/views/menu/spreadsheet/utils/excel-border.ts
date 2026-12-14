import { BorderStyleTypes } from '@univerjs/core'
import type { BorderStyle } from 'exceljs'

// 导入和导出共用四边及线型的对应关系，粗细由线型决定。
export const borderSides = [
  ['t', 'top'],
  ['r', 'right'],
  ['b', 'bottom'],
  ['l', 'left']
] as const

const borderStyles: [BorderStyle, BorderStyleTypes][] = [
  ['thin', BorderStyleTypes.THIN],
  ['hair', BorderStyleTypes.HAIR],
  ['dotted', BorderStyleTypes.DOTTED],
  ['dashed', BorderStyleTypes.DASHED],
  ['dashDot', BorderStyleTypes.DASH_DOT],
  ['dashDotDot', BorderStyleTypes.DASH_DOT_DOT],
  ['double', BorderStyleTypes.DOUBLE],
  ['medium', BorderStyleTypes.MEDIUM],
  ['mediumDashed', BorderStyleTypes.MEDIUM_DASHED],
  ['mediumDashDot', BorderStyleTypes.MEDIUM_DASH_DOT],
  ['mediumDashDotDot', BorderStyleTypes.MEDIUM_DASH_DOT_DOT],
  ['slantDashDot', BorderStyleTypes.SLANT_DASH_DOT],
  ['thick', BorderStyleTypes.THICK]
]

export const univerBorderStyles = new Map(borderStyles)
export const excelBorderStyles = new Map<BorderStyleTypes, BorderStyle>(
  borderStyles.map(([excel, univer]) => [univer, excel])
)
