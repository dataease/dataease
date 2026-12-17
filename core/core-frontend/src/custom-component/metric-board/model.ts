import type { Field } from '@/api/chart'
import { cloneDeep } from 'lodash-es'
import type { CSSProperties } from 'vue'

export const periods = {
  y: ['year_mom'],
  y_M: ['month_mom', 'year_yoy'],
  y_M_d: ['day_mom', 'month_yoy', 'year_yoy']
}
export const trendGrains = { y: 'trendYear', y_M: 'trendMonth', y_M_d: 'trendDay' }
export interface ComparisonDetail {
  priorMembers?: (string | null)[]
  range: { current?: string[]; prior?: string[]; auto?: 'start' | 'end' | '' }
  values: ([prior: string, delta: string | null, rate: string | null] | null)[]
}
export interface Comparison {
  timeFieldId: string
  grain: keyof typeof periods
  items: { type: string; resultData: 'pre' | 'sub' | 'percent' }[]
}
/**
 * 兼容先添加月环比的配置，展示时保持年同比在前
 */
export function orderedComparisons(items: Comparison['items'] = []) {
  return items.length === 2 && items[0].type === 'month_mom' && items[1].type === 'year_yoy'
    ? [items[1], items[0]]
    : items
}
/**
 * 共用行列容量，横向逐行填充，纵向逐列填充
 */
export function metricTracks(
  length: number,
  column: boolean,
  count: number,
  capacity: number
): CSSProperties {
  const rows = Math.ceil(length / Math.max(1, capacity))
  const limit = count ? Math.min(count, length) : column ? rows : Math.ceil(length / rows)
  return column
    ? {
        gridAutoFlow: 'column',
        gridAutoColumns: 'minmax(0,1fr)',
        gridTemplateRows: 'repeat(' + limit + ',auto)'
      }
    : { gridTemplateColumns: 'repeat(' + limit + ',minmax(0,1fr))' }
}

export interface Metric {
  uid: string
  parentUid?: string
  prefix?: string
  note?: string
  comparison?: Comparison
}
export interface MetricRule {
  term?: string
  op?: string
  value?: string | number
  min?: string | number
  max?: string | number
  color?: string
  backgroundColor?: string
}
export interface BoardSenior {
  mode: 'grouped' | 'independent'
  trend: {
    enabled: boolean
    grain?: keyof typeof periods
    timeFieldId?: string
    scope: 'main' | 'sub' | 'all' | 'chosen'
    uids: string[]
  }
  rulesEnabled?: boolean
  thresholds?: Record<string, MetricRule & { enabled: boolean }>
  rules?: Record<string, MetricRule[]>
}

/**
 * 独立模式没有主副之分，保留原始范围供切回分组模式使用
 */
export const trendScope = (board: BoardSenior) =>
  board.mode === 'independent' && board.trend.scope !== 'chosen' ? 'all' : board.trend.scope

export const metricPositions: Record<string, string> = {
  left: 'metricLeft',
  right: 'metricRight',
  top: 'metricTop'
}
export interface TextStyle {
  visible?: boolean
  position?: string
  size?: number
  color?: string
  bold?: boolean
  font?: string
  gap?: number
  italic?: boolean
  labelColor?: string
  labelSize?: number
  labelBold?: boolean
  mark?: string
  arrow?: boolean
  up?: string
  down?: string
  other?: string
}
export interface Decoration {
  enabled?: boolean
  shape?: string
  spread?: boolean
  follow?: boolean
  colorMode?: 'theme' | 'series' | 'dimension' | 'custom'
  scheme?: string
  kind?: string
  position?: string
  align?: string
  size?: number
  gap?: number
  background?: string
  color?: string
  radius?: number
}
export interface Appearance {
  name?: TextStyle
  current?: TextStyle & { followUnit?: boolean; unitColor?: string; unitSize?: number }
  comparison?: Record<string, TextStyle & { direction?: 'row' | 'column' }>
  icon?: Decoration
}
export interface BoardAttr {
  icons?: boolean
  comparison?: TextStyle
  comparisonDirection?: 'row' | 'column'
  comparisonGap?: number
  dimension?: TextStyle & { align?: string; divider?: boolean }
  layout?: {
    direction?: string
    count?: number
    flow?: string
    gap?: number
    align?: string
    vertical?: string
    divider?: boolean
    background?: string
    savedBackground?: string
    radius?: number
    padding?: number
  }
  sub?: {
    position?: string
    direction?: string
    count?: number
    gap?: number
    mainGap?: number
    innerGap?: number
    align?: string
    divider?: boolean
    innerDivider?: boolean
    background?: string
    radius?: number
    padding?: number
  }
  trend?: { kind?: string; tooltip?: boolean; color?: string; height?: number }
  main?: Appearance
  secondary?: Appearance
  overrides?: Record<string, Appearance>
}

export const newMetric = (field: Axis): Axis =>
  ({
    ...cloneDeep(field),
    hide: false,
    compareCalc: { type: 'none' },
    metricBoard: {
      uid: Array.from(crypto.getRandomValues(new Uint32Array(3)), v => v.toString(36)).join('-')
    }
  } as Axis)
export const label = (field: Axis) => field.chartShowName || field.name
export const uid = (field: Axis) => field.metricBoard.uid
export function styleFields(fields: Axis[], target: string) {
  if (target === 'all') return fields
  if (target === 'main' || target === 'secondary')
    return fields.filter(f => !!f.metricBoard.parentUid === (target === 'secondary'))
  return fields.filter(f => uid(f) === target)
}
export const keyOf = (field: Axis, part = 'current') =>
  'mb_' + uid(field) + (part === 'current' ? '' : '_' + part)
export const groupsOf = (fields: Axis[], independent = false) => {
  if (independent) return fields.map(f => [f])
  const groups = new Map(fields.filter(f => !f.metricBoard?.parentUid).map(f => [uid(f), [f]]))
  for (const field of fields) {
    if (field.metricBoard?.parentUid) groups.get(field.metricBoard.parentUid)?.push(field)
  }
  return [...groups.values()]
}

/**
 * 只在拖拽完成时将组还原为真实轴字段，主指标移除时自动提升首个副指标
 */
export function flatten(groups: Axis[][]) {
  return groups.flatMap(group =>
    group.map((field, index) => {
      if (index) field.metricBoard.parentUid = uid(group[0])
      else delete field.metricBoard.parentUid
      return field
    })
  )
}

/**
 * 单个主指标落到另一主指标或新增区时整组排序，移入其他组的副指标区时由原组首个副指标补位
 */
export function moveMetric(
  groups: Axis[][],
  source: Axis,
  target: Axis[],
  index: number,
  groupSlot = false
) {
  const origin = groups.find(group => group.includes(source))
  const from = origin.indexOf(source)
  if (groupSlot || index === 0) {
    if (from === 0) {
      const to = groups.indexOf(target)
      groups.splice(groups.indexOf(origin), 1)
      groups.splice(to, 0, origin)
      return
    }
    if (groupSlot) {
      origin.splice(from, 1)
      groups.splice(groups.indexOf(target), 0, [source])
      return
    }
  }
  if (origin === target && (index === 0 || from === 0)) {
    // 同组主副互换，主指标拖到自己的副指标空白区时保持原样
    if (index < target.length) {
      ;[target[index], target[from]] = [target[from], target[index]]
    }
    return
  }
  origin.splice(from, 1)
  target.splice(index, 0, source)
}

export const mobileAttr = (pc: ChartAttr, mobile?: ChartAttr) => {
  const overrides = mobile?.metricBoard?.layout
  const layout = {
    direction: 'row',
    count: overrides?.count > 0 && overrides.count <= 3 ? overrides.count : 0,
    flow: overrides?.flow || 'wrap'
  }
  return {
    ...(mobile || pc),
    metricBoard: { ...pc.metricBoard, layout: { ...pc.metricBoard?.layout, ...layout } }
  }
}
export const saveMobileAttr = (attr: ChartAttr) => {
  const { count, flow } = attr.metricBoard?.layout || {}
  return { ...attr, metricBoard: { layout: { count, flow } } }
}

/**
 * 仅在编辑者切换数据集时迁移日期引用。未匹配或匹配不唯一时保留对比项，等待重新选择
 */
export function remapMetricDates(chart: ChartObj, previous: Field[], next: Field[]) {
  const dates = next.filter(f => f.deType === 1 && !f.desensitized)
  let missing = false
  function remap(id: string) {
    if (!id || dates.some(f => String(f.id) === String(id))) return id
    const from = previous.find(f => String(f.id) === String(id))
    const matches = from?.name
      ? dates.filter(f => f.name === from.name && f.originName === from.originName)
      : []
    if (matches.length === 1) return String(matches[0].id)
    missing = true
    return ''
  }
  for (const axis of chart.yAxis) {
    const comparison = axis.metricBoard?.comparison
    if (comparison) comparison.timeFieldId = remap(comparison.timeFieldId)
  }
  const trend = chart.senior.metricBoard.trend
  if (trend.timeFieldId) {
    trend.timeFieldId = remap(trend.timeFieldId)
    if (!trend.timeFieldId) trend.enabled = false
  }
  return missing
}

export const isGroupPosition = (position: string) =>
  position === 'groupLeft' || position === 'groupRight'

/**
 * 切换展示模式或拖动主副指标时，只转换显示位置，保留已保存的整组设置
 */
export function iconPosition(position: string, groupedMain: boolean) {
  if (groupedMain || !isGroupPosition(position)) return position
  return position === 'groupLeft' ? 'left' : 'right'
}

export const defaults = {
  dimension: {
    visible: true,
    size: 14,
    bold: true,
    color: '',
    align: 'start',
    gap: 8,
    divider: false
  },
  layout: {
    direction: 'row',
    count: 0,
    flow: 'wrap',
    gap: 16,
    align: 'center',
    vertical: 'center',
    divider: true,
    background: '',
    radius: 5,
    padding: 8
  },
  sub: {
    position: 'bottom',
    direction: 'row',
    count: 0,
    gap: 10,
    align: 'inherit',
    divider: false,
    innerDivider: false,
    background: '',
    radius: 5,
    padding: 8
  },
  trend: { kind: 'area', tooltip: true, color: '#337eff', height: 42 },
  icon: {
    kind: 'columns',
    shape: 'plain',
    spread: false,
    scheme: 'theme',
    position: 'nameLeft',
    size: 19,
    align: 'center',
    gap: 6,
    color: '#337eff',
    background: '',
    radius: 4
  },
  name: { visible: true, position: 'top', gap: 6, size: 15, color: '', bold: false },
  current: {
    followUnit: true,
    unitSize: 14,
    unitColor: '',
    size: 30,
    color: '',
    bold: true,
    italic: false
  },
  comparison: {
    size: 12,
    bold: false,
    visible: true,
    arrow: true,
    mark: 'triangle',
    labelSize: 12,
    labelBold: false,
    labelColor: '#646a73',
    up: '#16a05d',
    down: '#f54a45',
    other: '#646a73',
    color: ''
  }
}

export function subLayout(sub: BoardAttr['sub']) {
  // 旧看板共用一个间距，两项各自回退到旧值，修改其中一项时保留另一项
  const gap = sub?.gap ?? defaults.sub.gap
  return {
    ...defaults.sub,
    ...sub,
    mainGap: sub?.mainGap ?? gap,
    innerGap: sub?.innerGap ?? gap
  }
}

export function appearance(
  style: BoardAttr,
  role: 'main' | 'secondary',
  id?: string,
  part = 'current'
) {
  const base = style[role]
  const local = style.overrides?.[id]
  const selected = local?.icon?.kind ?? base?.icon?.kind
  const enabled = local?.icon?.enabled ?? base?.icon?.enabled ?? (role === 'main' || !!selected)
  // 仅为原先已显示且未指定图标的旧看板保留默认图形
  const kind = selected ?? (enabled && style.icons !== false ? defaults.icon.kind : 'none')
  return {
    name: { ...defaults.name, ...base?.name, ...local?.name },
    icon: {
      ...defaults.icon,
      colorMode:
        local?.icon?.colorMode ??
        base?.icon?.colorMode ??
        ((local?.icon?.follow ?? base?.icon?.follow) === false ? 'custom' : 'theme'),
      size: role === 'main' ? 19 : 15,
      ...base?.icon,
      ...local?.icon,
      kind,
      enabled: enabled && kind !== 'none'
    },
    current: {
      ...defaults.current,
      size: role === 'main' ? defaults.current.size : 18,
      bold: role === 'main',
      ...base?.current,
      ...local?.current
    },
    comparison: {
      ...defaults.comparison,
      ...style.comparison,
      ...base?.comparison?.all,
      ...base?.comparison?.[part],
      ...local?.comparison?.[part]
    }
  }
}
