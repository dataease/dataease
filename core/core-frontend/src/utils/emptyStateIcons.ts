import { reactive, ref } from 'vue'
import notFoundRaw from '@/assets/svg/empty-state/404.svg?raw'
import addComponentRaw from '@/assets/svg/empty-state/add-component.svg?raw'
import componentRaw from '@/assets/svg/empty-state/component.svg?raw'
import distributedTracingRaw from '@/assets/svg/empty-state/distributed-tracing.svg?raw'
import errorRaw from '@/assets/svg/empty-state/error.svg?raw'
import loadFailedRaw from '@/assets/svg/empty-state/load-failed.svg?raw'
import maintenanceRaw from '@/assets/svg/empty-state/maintenance.svg?raw'
import networkErrorRaw from '@/assets/svg/empty-state/network-error.svg?raw'
import noDataRaw from '@/assets/svg/empty-state/no-data.svg?raw'
import noPermissionRaw from '@/assets/svg/empty-state/no-permission.svg?raw'
import noResultsRaw from '@/assets/svg/empty-state/no-results.svg?raw'
import noSearchResultsRaw from '@/assets/svg/empty-state/no-search-results.svg?raw'
import relateTableRaw from '@/assets/svg/empty-state/relate-table.svg?raw'
import selectLeftDashboardRaw from '@/assets/svg/empty-state/select-left-dashboard.svg?raw'
import selectLeftResourceRaw from '@/assets/svg/empty-state/select-left-resource.svg?raw'
import selectTableRaw from '@/assets/svg/empty-state/select-table.svg?raw'
import successRaw from '@/assets/svg/empty-state/success.svg?raw'

const DEFAULT_THEME_COLOR = '#3370FF'

const rawIcons = {
  404: notFoundRaw,
  'add-component': addComponentRaw,
  component: componentRaw,
  'distributed-tracing': distributedTracingRaw,
  error: errorRaw,
  'load-failed': loadFailedRaw,
  maintenance: maintenanceRaw,
  'network-error': networkErrorRaw,
  'no-data': noDataRaw,
  'no-permission': noPermissionRaw,
  'no-results': noResultsRaw,
  'no-search-results': noSearchResultsRaw,
  'relate-table': relateTableRaw,
  'select-left-dashboard': selectLeftDashboardRaw,
  'select-left-resource': selectLeftResourceRaw,
  'select-table': selectTableRaw,
  success: successRaw
} as const

export type EmptyStateIconName = keyof typeof rawIcons

// 主题色（Oklab）与白色混合时主题色所占百分比
const lightColorPercentages: Record<string, number> = {
  '#F4F8FF': 5,
  '#EAF2FF': 10,
  '#E8F1FF': 11,
  '#E1EDFF': 14,
  '#DFEBFF': 15,
  '#D9E7FF': 18,
  '#D1E2FF': 22,
  '#CFE1FF': 23,
  '#CDDFFF': 24,
  '#CBDEFF': 25,
  '#C8DDFF': 26,
  '#C4DAFF': 28,
  '#B8D2FF': 34,
  '#B0CCFF': 38,
  '#AAC8FF': 41,
  '#A6C5FF': 43,
  '#A3C4FF': 44,
  '#97BCFF': 50,
  '#8FB6FF': 54,
  '#8BB3FF': 56,
  '#7FABFF': 62,
  '#7BA8FF': 64,
  '#578DFF': 82,
  '#4F87FF': 86,
  '#3370FF': 100
}

const inkColorMixes: Record<string, { anchor: string; anchorWeight: number }> = {
  '#253B71': { anchor: '#1C2233', anchorWeight: 0.67 },
  '#14244D': { anchor: '#0E1730', anchorWeight: 0.84 }
}

const parseHex = (hex: string): [number, number, number] => {
  const value = hex.replace('#', '')
  return [
    parseInt(value.slice(0, 2), 16),
    parseInt(value.slice(2, 4), 16),
    parseInt(value.slice(4, 6), 16)
  ]
}

const normalizeThemeColor = (color?: string) => {
  if (!color) {
    return DEFAULT_THEME_COLOR
  }
  const match = /^#?([0-9a-f]{3}|[0-9a-f]{6})$/i.exec(color.trim())
  if (!match) {
    return DEFAULT_THEME_COLOR
  }
  const hex =
    match[1].length === 3
      ? match[1]
          .split('')
          .map(char => `${char}${char}`)
          .join('')
      : match[1]
  return `#${hex.toUpperCase()}`
}

const hexToRgbLinear = (hex: string) =>
  parseHex(hex).map(value => {
    const channel = value / 255
    return channel <= 0.04045 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4)
  })

const linearToSrgb = (value: number) =>
  value <= 0.0031308 ? 12.92 * value : 1.055 * Math.pow(value, 1 / 2.4) - 0.055

const rgbLinearToOklab = ([r, g, b]: number[]) => {
  const l = 0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b
  const m = 0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b
  const s = 0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b
  const l_ = Math.cbrt(l)
  const m_ = Math.cbrt(m)
  const s_ = Math.cbrt(s)
  return [
    0.2104542553 * l_ + 0.793617785 * m_ - 0.0040720468 * s_,
    1.9779984951 * l_ - 2.428592205 * m_ + 0.4505937099 * s_,
    0.0259040371 * l_ + 0.7827717662 * m_ - 0.808675766 * s_
  ]
}

const oklabToRgbLinear = ([L, a, b]: number[]) => {
  const l_ = L + 0.3963377774 * a + 0.2158037573 * b
  const m_ = L - 0.1055613458 * a - 0.0638541728 * b
  const s_ = L - 0.0894841775 * a - 1.291485548 * b
  const l = l_ ** 3
  const m = m_ ** 3
  const s = s_ ** 3
  return [
    4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
    -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
    -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s
  ]
}

const toOklab = (hex: string) => rgbLinearToOklab(hexToRgbLinear(hex))

const fromOklab = (oklab: number[]) => {
  const rgb = oklabToRgbLinear(oklab).map(value =>
    Math.round(Math.max(0, Math.min(1, linearToSrgb(value))) * 255)
  )
  return `#${rgb
    .map(value => value.toString(16).padStart(2, '0'))
    .join('')
    .toUpperCase()}`
}

const mixOklab = (colorA: string, colorB: string, weightA: number) => {
  const labA = toOklab(colorA)
  const labB = toOklab(colorB)
  return fromOklab(labA.map((value, index) => value * weightA + labB[index] * (1 - weightA)))
}

const buildPalette = (primaryColor: string) => {
  const palette: Record<string, string> = {}
  Object.entries(lightColorPercentages).forEach(([hex, percentage]) => {
    palette[hex] = mixOklab(primaryColor, '#FFFFFF', percentage / 100)
  })
  Object.entries(inkColorMixes).forEach(([hex, { anchor, anchorWeight }]) => {
    palette[hex] = mixOklab(anchor, primaryColor, anchorWeight)
  })
  return palette
}

const themeColor = ref(DEFAULT_THEME_COLOR)
let cachedThemeColor = ''
let cachedPalette: Record<string, string> = {}
let cachedIconUrls: Partial<Record<EmptyStateIconName, string>> = {}

const getIconUrl = (name: EmptyStateIconName) => {
  const currentColor = themeColor.value
  if (cachedThemeColor !== currentColor) {
    cachedThemeColor = currentColor
    cachedPalette = buildPalette(currentColor)
    cachedIconUrls = {}
  }
  const existing = cachedIconUrls[name]
  if (existing) {
    return existing
  }
  const svg = rawIcons[name].replace(
    /#[0-9a-f]{6}/gi,
    hex => cachedPalette[hex.toUpperCase()] ?? hex
  )
  const url = `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`
  cachedIconUrls[name] = url
  return url
}

const createReactiveIcons = () => {
  const icons = {} as Record<EmptyStateIconName, string>
  ;(Object.keys(rawIcons) as EmptyStateIconName[]).forEach(name => {
    Object.defineProperty(icons, name, {
      enumerable: true,
      get: () => getIconUrl(name)
    })
  })
  return reactive(icons)
}

export const emptyStateIcons = createReactiveIcons()

export const setEmptyStateThemeColor = (color?: string) => {
  themeColor.value = normalizeThemeColor(color)
}
