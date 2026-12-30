import type { Field } from '@/api/chart'
import { cloneDeep } from 'lodash-es'
import type { CSSProperties } from 'vue'

type MetricDateField = { deType: number; type?: string; desensitized?: boolean }

export const isYearField = (field?: MetricDateField) => field?.type?.toLowerCase() === 'year'

export function metricDateField(field: MetricDateField, annual = false) {
  return (
    field.deType === 1 &&
    !field.desensitized &&
    field.type?.toLowerCase() !== 'time' &&
    (annual || !isYearField(field))
  )
}

export const periods = {
  y: ['year_mom'],
  y_M: ['month_mom', 'year_yoy'],
  y_M_d: ['day_mom', 'month_yoy', 'year_yoy']
}
export const defaultTrendCount = 90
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
interface MetricRule {
  term?: string
  op?: string
  value?: string | number
  min?: string | number
  max?: string | number
  color?: string
}
export type MetricScope = 'all' | 'main' | 'secondary'
export interface TrendSelection {
  enabled: boolean
  chosen: boolean
  uids: string[]
}
export interface TrendTime {
  grain?: keyof typeof periods
  resultMode?: 'all' | 'recent'
  resultCount?: number
  timeFieldId?: string
}
export interface BoardSenior {
  mode: 'grouped' | 'independent'
  secondaryTrend?: TrendTime & { followMain: boolean }
  trend: TrendTime & {
    enabled: boolean
    scope: 'main' | 'sub' | 'all' | 'chosen'
    uids: string[]
  }
  rulesEnabled?: boolean
  thresholds?: Record<string, MetricRule & { enabled: boolean }>
  rules?: Record<string, MetricRule[]>
  trendSelections?: Record<MetricScope, TrendSelection>
}

/**
 * 旧看板按指标 uid 保存规则，公共条件样式按字段 id 分组并共用一个开关
 */
export function legacyMetricThreshold(chart: ChartObj): ChartThreshold | undefined {
  const { metricBoard: board, threshold } = chart.senior
  // 公共规则保存后以它为准，清空后的空数组也不能重新启用旧规则
  if (threshold?.lineThreshold || (!board?.thresholds && !board?.rules)) return
  const active: TableThreshold[] = []
  const disabled: TableThreshold[] = []
  for (const field of chart.yAxis) {
    const id = uid(field)
    const current = board.thresholds?.[id]
    const rules = current ? [current] : board.rules?.[id]
    if (!rules?.length) continue
    const conditions = rules.flatMap(rule => {
      const term = rule.term || rule.op
      const value = Number(rule.value ?? 0)
      const base = {
        type: 'fixed',
        color: rule.color,
        term,
        value,
        min: Number(rule.min ?? 0),
        max: Number(rule.max ?? 1)
      }
      // 等于和不等于转换成公共编辑器能显示和编辑的等价条件
      if (term === 'eq') return [{ ...base, term: 'between', min: value, max: value }]
      if (term === 'not_eq')
        return [
          { ...base, term: 'lt' },
          { ...base, term: 'gt' }
        ]
      return [base]
    }) as Threshold[]
    const target = (current?.enabled ?? board.rulesEnabled) === false ? disabled : active
    target.push({ fieldId: field.id, field, conditions })
  }
  // 混合启停时只带入生效规则，避免旧看板中关闭的规则意外生效
  return { ...threshold, enable: !!active.length, lineThreshold: active.length ? active : disabled }
}

/**
 * 独立模式没有主副之分，保留原始范围供切回分组模式使用
 */
export const trendScope = (board: BoardSenior) =>
  board.mode === 'independent' && board.trend.scope !== 'chosen' ? 'all' : board.trend.scope

/**
 * 旧看板只保存一个趋势范围，编辑前按各页签的实际命中情况读取
 */
export function trendSelection(
  board: BoardSenior,
  axes: Axis[],
  scope: MetricScope
): TrendSelection {
  if (board.trendSelections) return board.trendSelections[scope]
  const trend = board.trend
  const chosen = trend.scope === 'chosen'
  const uids = chosen
    ? styleFields(axes, scope)
        .map(uid)
        .filter(id => trend.uids?.includes(id))
    : []
  const matches =
    scope === 'all' ||
    (chosen
      ? uids.length > 0
      : trend.scope === 'all' || trend.scope === (scope === 'main' ? 'main' : 'sub'))
  // 旧版指定范围只包含另一组时，本组首次开启默认展示本组全部指标
  return { enabled: trend.enabled && matches, chosen: chosen && matches, uids }
}

export function trendTime(board: BoardSenior, secondary: boolean): TrendTime {
  return secondary && board.mode === 'grouped' && board.secondaryTrend?.followMain === false
    ? board.secondaryTrend
    : board.trend
}

export function ensureTrendSelections(board: BoardSenior, axes: Axis[]) {
  return (board.trendSelections ??= {
    all: trendSelection(board, axes, 'all'),
    main: trendSelection(board, axes, 'main'),
    secondary: trendSelection(board, axes, 'secondary')
  })
}

/**
 * 复用既有取数协议，只有混合选择才需要展开为字段清单
 */
export function syncTrend(board: BoardSenior, axes: Axis[]) {
  const picks = board.trendSelections
  if (!picks) return
  const { trend } = board
  const scopes: MetricScope[] = board.mode === 'independent' ? ['all'] : ['main', 'secondary']
  const on = scopes.filter(k => picks[k].enabled)
  trend.enabled = on.length > 0
  if (on.some(k => picks[k].chosen)) {
    trend.scope = 'chosen'
    trend.uids = on.flatMap(k =>
      styleFields(axes, k)
        .map(uid)
        .filter(id => !picks[k].chosen || picks[k].uids.includes(id))
    )
  } else {
    trend.scope = on.length === 1 && on[0] !== 'all' ? (on[0] === 'main' ? 'main' : 'sub') : 'all'
    trend.uids = []
  }
}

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
export interface MetricFrame {
  align?: string
  backgroundEnabled?: boolean
  background?: string
  radius?: number
  padding?: number
}
export interface BoardAttr {
  icons?: boolean
  comparison?: TextStyle
  comparisonDirection?: 'row' | 'column'
  comparisonGap?: number
  dimension?: TextStyle & { align?: string; divider?: boolean; memberDivider?: boolean }
  layout?: {
    direction?: string
    count?: number
    flow?: string
    gap?: number
    align?: string
    vertical?: string
    divider?: boolean
    metricDivider?: boolean
    backgroundEnabled?: boolean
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
    backgroundEnabled?: boolean
    background?: string
    radius?: number
    padding?: number
  }
  trend?: { kind?: string; tooltip?: boolean; color?: string; height?: number }
  main?: Appearance
  secondary?: Appearance
  overrides?: Record<string, Appearance>
  primary?: MetricFrame
  roleStyle?: Partial<
    Record<
      MetricScope,
      {
        icons?: boolean
        comparisons?: boolean
        trend?: BoardAttr['trend']
      }
    >
  >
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
  const calendarDates = next.filter(f => metricDateField(f))
  let missing = false
  function remap(id: string, annual = false) {
    const dates = annual ? next.filter(f => metricDateField(f, true)) : calendarDates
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
  const board = chart.senior.metricBoard
  const { trend, secondaryTrend } = board
  function lostDate(time?: TrendTime) {
    if (!time?.timeFieldId) return false
    time.timeFieldId = remap(time.timeFieldId, time.grain === 'y')
    return !time.timeFieldId
  }
  const lostMain = lostDate(trend)
  const lostSecondary = lostDate(secondaryTrend)
  if (lostMain || lostSecondary) {
    const picks = ensureTrendSelections(board, chart.yAxis)
    if (lostMain) {
      picks.all.enabled = false
      picks.main.enabled = false
    }
    if (secondaryTrend?.followMain === false ? lostSecondary : lostMain)
      picks.secondary.enabled = false
    syncTrend(board, chart.yAxis)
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
  trend: { kind: 'area', tooltip: true, color: '', height: 42 },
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
  const filled = sub?.backgroundEnabled ?? !!sub?.background
  return {
    ...defaults.sub,
    ...sub,
    // 没有配置内边距的旧副指标，仅在原先有填充时使用默认留白
    padding: sub?.padding ?? (filled ? defaults.sub.padding : 0),
    mainGap: sub?.mainGap ?? gap,
    innerGap: sub?.innerGap ?? gap
  }
}

/**
 * 只在展示层解析主题默认色，避免保存或切换主题时把默认色变成用户配置
 */
export function boardStyle(attr: ChartAttr, dark: boolean, primary: string, hasDimension: boolean) {
  const style = attr.metricBoard
  const textColor = attr.label?.color || (dark ? '#e7ebf3' : '#1d2939')
  const muted = dark ? '#bfc5cf' : defaults.comparison.labelColor
  const layout = { ...defaults.layout, ...style.layout }
  // 旧版分隔线只作用于外层网格，有维度时分隔维度成员，无维度时分隔指标
  layout.metricDivider ??= !hasDimension && layout.divider
  const sub = subLayout(style.sub)
  // 卡片使用浅色 4%、深色 8% 的主色，内层指标使用 8%、16%，保持层次
  const cardFill = primary + (dark ? '14' : '0a')
  const fill = primary + (dark ? '29' : '14')
  // 旧看板用非空背景色表示开启填充
  if (layout.backgroundEnabled === false) layout.background = ''
  if (layout.backgroundEnabled) layout.background ||= cardFill
  if (sub.backgroundEnabled === false) sub.background = ''
  if (sub.backgroundEnabled) sub.background ||= fill
  return {
    ...style,
    textColor,
    divider: dark ? '#ffffff38' : '#8997ac42',
    layout,
    sub,
    primary: primaryFrame(style, fill),
    dimension: {
      ...defaults.dimension,
      ...style.dimension,
      memberDivider: style.dimension?.memberDivider ?? layout.divider,
      color: style.dimension?.color || textColor
    },
    themeColor: primary,
    trend: { ...defaults.trend, ...style.trend },
    comparison: {
      ...style.comparison,
      labelColor: style.comparison?.labelColor || muted,
      other: style.comparison?.other || style.comparison?.color || muted,
      up: style.comparison?.up || (dark ? '#54d69a' : defaults.comparison.up),
      down: style.comparison?.down || (dark ? '#ff8580' : defaults.comparison.down)
    }
  }
}

export type BoardStyle = ReturnType<typeof boardStyle>

/**
 * 主指标和独立指标过去没有额外的背景层，缺少配置时保留原有尺寸
 */
function primaryFrame(style: BoardAttr, fill: string) {
  const frame = style.primary
  return {
    align: frame?.align || 'inherit',
    padding: frame?.padding ?? 0,
    radius: frame?.radius ?? defaults.layout.radius,
    background: frame?.backgroundEnabled ? frame.background || fill : ''
  }
}
export function metricTrendStyle(style: BoardStyle, scope: MetricScope) {
  const trend = { ...style.trend, ...style.roleStyle?.[scope]?.trend }
  trend.color ||= style.themeColor
  return trend
}
export function iconsVisible(style: BoardAttr, scope: MetricScope) {
  return style.roleStyle?.[scope]?.icons ?? style.icons !== false
}

export function appearance(
  style: BoardAttr & { textColor?: string },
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
  const all = base?.comparison?.all
  const byType = base?.comparison?.[part]
  const individual = local?.comparison?.[part]
  const comparison = {
    ...defaults.comparison,
    ...style.comparison,
    ...all,
    ...byType,
    ...individual
  }
  // 旧配置清空颜色时存了空字符串，不能让它遮住上一层的颜色
  for (const key of ['labelColor', 'up', 'down', 'other'] as const) {
    comparison[key] =
      individual?.[key] ||
      byType?.[key] ||
      all?.[key] ||
      style.comparison?.[key] ||
      defaults.comparison[key]
  }
  return {
    name: {
      ...defaults.name,
      ...base?.name,
      ...local?.name,
      color: local?.name?.color || base?.name?.color || style.textColor
    },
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
      ...local?.current,
      color: local?.current?.color || base?.current?.color || style.textColor,
      unitColor: local?.current?.unitColor || base?.current?.unitColor
    },
    comparison
  }
}
