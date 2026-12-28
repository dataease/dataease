import { cloneDeep, isEqual, pick } from 'lodash-es'
import type { ChartQueryResult } from '@/api/chart'
import { authoringAxisNames, type AuthoringRenderBox } from '@/api/visualization/authoringTypes'
import { valueFormatter } from '@/views/chart/components/js/formatter'
import { colorContrast } from './renderContrast'
import type { NativeCanvasSnapshot } from './nativeCanvas'

// The inspector can change bindings before it records an undo entry. Compare
// the query, not the cached rows, positioning or renderer-generated formatters.
function analysisBinding(view?: ChartObj) {
  if (!view?.tableId) return
  return {
    ...pick(view, ['tableId', 'aggregate', 'resultMode', 'resultCount', 'customFilter']),
    parameters: view.calParams?.length ? view.calParams : null,
    drill: view.drillFilters?.length ? view.drillFilters : null,
    axes: authoringAxisNames.map(axis =>
      (view[axis] ?? []).map(field =>
        pick(field, [
          'id',
          'summary',
          'dateStyle',
          'datePattern',
          'filter',
          'compareCalc',
          'sort',
          'customSort'
        ])
      )
    )
  }
}

export function sameAnalysisBindings(
  ids: string[],
  saved: NativeCanvasSnapshot['canvasViewInfo'],
  current: NativeCanvasSnapshot['canvasViewInfo']
) {
  return ids.every(id => isEqual(analysisBinding(saved[id]), analysisBinding(current[id])))
}

export interface ChartReading {
  id: string
  palette?: number[]
  label?: 'extrema' | 'light' | 'dark'
  compactValues?: boolean
}

interface Point {
  category?: unknown
  field?: unknown
  value?: unknown
}

function labelStyle(
  view: ChartObj,
  points: Point[],
  box: AuthoringRenderBox,
  members: number
): Pick<ChartReading, 'label' | 'compactValues'> | undefined {
  const { label, basicStyle } = view.customAttr
  const metric = view.yAxis[0]
  if (
    !label ||
    label.show ||
    label.seriesLabelFormatter?.length ||
    view.xAxis[0].deType !== 1 ||
    !metric?.formatterCfg ||
    points.length < 2 ||
    points.length > 8 ||
    basicStyle.gradient ||
    basicStyle.alpha !== 100 ||
    (box.metrics.plotHeight || 0) < 110
  )
    return
  const values = points.map(p => p.value)
  if (!values.every((n): n is number => typeof n === 'number' && Number.isFinite(n))) return
  const width = box.metrics.plotWidth || 0
  const font = box.metrics.labelPx || label.fontSize || 12
  const format = metric.formatterCfg
  // Native auto keeps future fractional values. Avoid losing precision by rounding to whole units.
  const compactValues =
    view.type === 'bar-group' &&
    format.type === 'value' &&
    format.unit === 1 &&
    values.every(Number.isSafeInteger)
  const longest = Math.max(
    ...values.map(n => {
      const text = String(
        valueFormatter(n, { ...format, type: compactValues ? 'auto' : format.type })
      )
      return [...text].reduce((size, ch) => size + (/^[0-9.,-]$/.test(ch) ? 0.6 : 1), 0)
    })
  )
  if (
    view.type === 'line' &&
    !view.xAxisExt?.length &&
    values.length === 2 &&
    values[0] !== values[1] &&
    width > Math.max(240, (longest + 2) * font * 2)
  )
    return { label: 'extrema' }
  if (
    view.type !== 'bar-group' ||
    !members ||
    Math.min(...values) <= 0 ||
    (Math.min(...values) / Math.max(...values)) * box.metrics.plotHeight < font * 2.5
  )
    return
  const columns = new Set(points.map(p => p.field)).size * members
  // Group padding and rounded bar ends leave less than half the category slot for ink.
  if ((width * 0.44) / columns < font * (longest + 0.9)) return
  const colors = basicStyle.colors.slice(0, members)
  // A group has a single native ink setting. Skip labels if no ink works on every fill.
  const contrast = (ink: string) => Math.min(...colors.map(fill => colorContrast(ink, fill) || 0))
  const dark = contrast('#071324')
  const light = contrast('#FFFFFF')
  if (Math.max(dark, light) >= 3) return { label: dark > light ? 'dark' : 'light', compactValues }
}

// Compare only fully observed categorical series within the same dataset and dimension.
// Member names and measured numbers stay in this frame, never in the page or review request.
export function chartReadings(
  views: NativeCanvasSnapshot['canvasViewInfo'],
  samples: ReadonlyMap<string, { result: ChartQueryResult }>,
  boxes: AuthoringRenderBox[]
) {
  const references = new Map<string, string[]>()
  const output: ChartReading[] = []
  const ordered = [...boxes].sort(
    (a, b) => Number(views[b.id]?.type === 'bar-group') - Number(views[a.id]?.type === 'bar-group')
  )
  for (const box of ordered) {
    const { id } = box
    const view = views[id]
    const points: Point[] = samples.get(id)?.result.data?.data
    const style = view?.customAttr?.basicStyle
    if (
      !view ||
      !['line', 'bar-group', 'pie', 'pie-donut'].includes(view.type) ||
      !view.tableId ||
      view.xAxis?.length !== 1 ||
      view.yAxis?.length !== 1 ||
      view.yAxisExt?.length ||
      !view.xAxis[0] ||
      !view.yAxis[0] ||
      !Array.isArray(style?.colors) ||
      !style.colors.length ||
      style.seriesColor?.length ||
      view.senior?.threshold?.enable ||
      !Array.isArray(points) ||
      points.length < 2 ||
      points.length > 128 ||
      points.some(p => p?.value == null)
    )
      continue
    const pie = view.type === 'pie' || view.type === 'pie-donut'
    const group = pie ? view.xAxis[0] : view.xAxisExt?.[0]
    const hint: ChartReading = { id }
    let members = 0
    if (group?.id && group.deType === 0) {
      const names = points.map(p => (pie ? p.field : p.category))
      if (!names.every((n): n is string => typeof n === 'string' && !!n && n.length <= 100))
        continue
      const labels = [...new Set(names)]
      members = labels.length
      if (members > style.colors.length || (pie && members !== points.length)) continue
      const key = JSON.stringify([view.tableId, group.id, style.colors.slice(0, members)])
      const reference = references.get(key)
      if (!reference) references.set(key, labels)
      else {
        const order = labels.map(name => reference.indexOf(name))
        if (order.every(i => i >= 0) && order.some((n, i) => n !== i)) hint.palette = order
      }
    }
    if (!pie) {
      try {
        Object.assign(hint, labelStyle(view, points, box, members))
      } catch {
        // A custom native formatter can reject an unsupported sample. Keep the original labels.
      }
    }
    if (hint.palette || hint.label) output.push(hint)
  }
  return output
}

export function applyChartReadings<T extends NativeCanvasSnapshot>(
  page: T,
  hints?: ChartReading[]
) {
  if (!Array.isArray(hints) || !hints.length || hints.length > page.componentData.length) return
  const next = cloneDeep(page)
  for (const hint of hints) {
    if (!hint || typeof hint.id !== 'string') return
    const { id, palette, label, compactValues } = hint
    if (!Object.hasOwn(next.canvasViewInfo, id)) return
    const view = next.canvasViewInfo[id]
    if (!view?.customAttr || view.yAxis?.length !== 1) return
    const { basicStyle: basic, label: style } = view.customAttr
    if (palette) {
      const colors = basic?.colors
      if (!Array.isArray(colors) || !['pie', 'pie-donut', 'bar-group', 'line'].includes(view.type))
        return
      if (
        !Array.isArray(palette) ||
        !palette.length ||
        palette.length > colors.length ||
        new Set(palette).size !== palette.length ||
        !palette.every(i => Number.isInteger(i) && i >= 0 && i < palette.length)
      )
        return
      basic.colors = [...palette.map(i => colors[i]), ...colors.slice(palette.length)]
    }
    if (!label || !style || style.show) continue
    const axis = view.yAxis[0]
    if (label === 'extrema' && view.type === 'line') {
      style.show = true
      style.seriesLabelFormatter = [
        {
          ...cloneDeep(axis),
          seriesId: axis.id,
          axisType: 'yAxis',
          show: true,
          color: style.color,
          fontSize: style.fontSize,
          position: 'top',
          showExtremum: true
        }
      ]
    } else if (view.type === 'bar-group' && (label === 'light' || label === 'dark')) {
      style.show = true
      style.position = 'middle'
      style.color = label === 'dark' ? '#071324' : '#FFFFFF'
      style.labelFormatter = cloneDeep(axis.formatterCfg)
      if (
        compactValues &&
        style.labelFormatter?.type === 'value' &&
        style.labelFormatter.unit === 1
      )
        style.labelFormatter.type = 'auto'
    }
  }
  return next
}

export function readableAfter(before: AuthoringRenderBox[], after: AuthoringRenderBox[]) {
  if (before.length !== after.length) return false
  const check = new Map(after.map(box => [box.id, box.metrics]))
  const defects = [
    'empty',
    'clipped',
    'titleOverflow',
    'brokenLabels',
    'labelCollisions',
    'tickCollisions'
  ] as const
  return before.every(({ id, metrics }) => {
    const next = check.get(id)
    return next && defects.every(key => (next[key] ?? 0) <= (metrics[key] ?? 0))
  })
}
