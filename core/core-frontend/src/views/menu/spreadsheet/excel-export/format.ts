import {
  BaselineOffset,
  BorderStyleTypes,
  ColorKit,
  HorizontalAlign,
  TextDecoration,
  VerticalAlign,
  WrapStrategy
} from '@univerjs/core'
import type { IColorStyle, IStyleBase, IStyleData } from '@univerjs/core'
import type { Alignment, BorderStyle, Borders, Color, Font, Style } from 'exceljs'

function excelColor(source?: IColorStyle): Partial<Color> | undefined {
  if (source?.rgb) {
    const color = new ColorKit(source.rgb)
    if (color.isValid) {
      const hex = color.toHexString().slice(1)
      return { argb: ((hex.slice(6) || 'ff') + hex.slice(0, 6)).toUpperCase() }
    }
  }
  if (source?.th != null) {
    // OOXML 的前四个主题色按浅、深交替排列，Univer 按深、浅交替排列。
    return { theme: [1, 0, 3, 2][source.th] ?? source.th }
  }
}

export function excelFont(source: IStyleBase): Partial<Font> {
  const font: Partial<Font> = {}
  if (source.ff) font.name = source.ff
  if (source.fs > 0) font.size = source.fs
  if (source.bl != null) font.bold = !!source.bl
  if (source.it != null) font.italic = !!source.it
  if (source.st) font.strike = !!source.st.s
  if (source.ul?.s) {
    const underlines = {
      [TextDecoration.DOUBLE]: 'double',
      [TextDecoration.SINGLE_ACCOUNTING]: 'singleAccounting',
      [TextDecoration.DOUBLE_ACCOUNTING]: 'doubleAccounting'
    } as const
    font.underline = underlines[source.ul.t] ?? 'single'
  }
  if (source.va === BaselineOffset.SUBSCRIPT) font.vertAlign = 'subscript'
  if (source.va === BaselineOffset.SUPERSCRIPT) font.vertAlign = 'superscript'
  const color = excelColor(source.cl)
  if (color) font.color = color
  return font
}

const borderStyles: Partial<Record<BorderStyleTypes, BorderStyle>> = {
  [BorderStyleTypes.THIN]: 'thin',
  [BorderStyleTypes.HAIR]: 'hair',
  [BorderStyleTypes.DOTTED]: 'dotted',
  [BorderStyleTypes.DASHED]: 'dashed',
  [BorderStyleTypes.DASH_DOT]: 'dashDot',
  [BorderStyleTypes.DASH_DOT_DOT]: 'dashDotDot',
  [BorderStyleTypes.DOUBLE]: 'double',
  [BorderStyleTypes.MEDIUM]: 'medium',
  [BorderStyleTypes.MEDIUM_DASHED]: 'mediumDashed',
  [BorderStyleTypes.MEDIUM_DASH_DOT]: 'mediumDashDot',
  [BorderStyleTypes.MEDIUM_DASH_DOT_DOT]: 'mediumDashDotDot',
  [BorderStyleTypes.SLANT_DASH_DOT]: 'slantDashDot',
  [BorderStyleTypes.THICK]: 'thick'
}

const horizontal = {
  [HorizontalAlign.LEFT]: 'left',
  [HorizontalAlign.CENTER]: 'center',
  [HorizontalAlign.RIGHT]: 'right',
  [HorizontalAlign.JUSTIFIED]: 'justify',
  [HorizontalAlign.BOTH]: 'justify',
  [HorizontalAlign.DISTRIBUTED]: 'distributed'
} as const
const vertical = {
  [VerticalAlign.TOP]: 'top',
  [VerticalAlign.MIDDLE]: 'middle',
  [VerticalAlign.BOTTOM]: 'bottom'
} as const

export function excelStyle(source: IStyleData): Partial<Style> {
  const style: Partial<Style> = {}
  const font = excelFont(source)
  if (Object.keys(font).length) style.font = font
  const background = excelColor(source.bg)
  if (background) style.fill = { type: 'pattern', pattern: 'solid', fgColor: background }
  if (source.n?.pattern) style.numFmt = source.n.pattern
  const alignment: Partial<Alignment> = {}
  if (horizontal[source.ht]) alignment.horizontal = horizontal[source.ht]
  if (vertical[source.vt]) alignment.vertical = vertical[source.vt]
  if (source.tb != null) alignment.wrapText = source.tb === WrapStrategy.WRAP
  if (source.stf != null) alignment.shrinkToFit = !!source.stf
  if (source.tr) alignment.textRotation = source.tr.v ? 'vertical' : source.tr.a
  if (Object.keys(alignment).length) style.alignment = alignment
  if (source.bd) {
    const border: Partial<Borders> = {}
    const sides = { t: 'top', r: 'right', b: 'bottom', l: 'left' } as const
    for (const side of Object.keys(sides) as Array<keyof typeof sides>) {
      const line = source.bd[side]
      if (line && borderStyles[line.s]) {
        border[sides[side]] = { style: borderStyles[line.s], color: excelColor(line.cl) }
      }
    }
    if (Object.keys(border).length) style.border = border
  }
  return style
}
