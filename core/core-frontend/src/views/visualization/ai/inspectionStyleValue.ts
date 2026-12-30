import type { PeerDifference } from './inspectionPeers'
import { colorStringToHex } from '@/utils/color'

export function inspectionColorKey(value: unknown) {
  if (typeof value !== 'string') return
  let hex = (colorStringToHex(value) || value).toLowerCase()
  if (/^#[\da-f]{3,4}$/.test(hex)) hex = '#' + [...hex.slice(1)].map(c => c + c).join('')
  if (/^#[\da-f]{6}$/.test(hex)) hex += 'ff'
  // Transparent, missing and inherited colors give no visible reference.
  return /^#[\da-f]{8}$/.test(hex) && !hex.endsWith('00') ? hex : undefined
}

export type StyleKind =
  | 'color'
  | 'palette'
  | 'legendPosition'
  | 'fontSize'
  | 'size'
  | 'spacing'
  | 'percent'
  | 'opacity'
  | 'switch'
  | 'font'
  | 'align'
  | 'line'
  | 'angle'
  | 'choice'
export type StyleChoices = Readonly<Record<string, string>>
export type InspectionStyleField = [
  key: string,
  label: string,
  kind: StyleKind,
  registeredKey?: string,
  comparisonKey?: string,
  choices?: StyleChoices
]
export type AddInspectionStyle = (
  scope: PeerDifference['scope'],
  path: string,
  label: string,
  fields: InspectionStyleField[],
  selector?: EditorProperty,
  sameType?: boolean,
  axisColor?: { axis: ChartAxisStyle; value: string }
) => void
