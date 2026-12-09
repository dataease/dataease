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

// Pick a shared foreground against the known solid surfaces when copying either
// existing color would make it disappear. Use relative sRGB luminance for the comparison.
export function inspectionContrastColor(backgrounds: string[]) {
  const linear = (value: number) => {
    const s = value / 255
    return s <= 0.04045 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4
  }
  const surfaces = [...new Set(backgrounds)].filter(key => /^#[\da-f]{8}$/.test(key))
  const luminances = surfaces.map(key =>
    [0.2126, 0.7152, 0.0722].reduce(
      (sum, weight, i) => sum + weight * linear(parseInt(key.slice(1 + i * 2, 3 + i * 2), 16)),
      0
    )
  )
  let best = 0
  let bestRatio = 0
  for (let grey = 0; grey <= 255; grey++) {
    const light = linear(grey)
    const ratio = Math.min(
      ...luminances.map(l => (Math.max(l, light) + 0.05) / (Math.min(l, light) + 0.05))
    )
    if (ratio > bestRatio) {
      best = grey
      bestRatio = ratio
    }
  }
  return '#' + best.toString(16).padStart(2, '0').repeat(3) + 'ff'
}

export type StyleKind =
  | 'color'
  | 'palette'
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
