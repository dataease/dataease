import { cloneDeep, mergeWith } from 'lodash-es'
import type { AuthoringCanvasType, AuthoringChart } from '@/api/visualization/authoringTypes'
import styles from '../../../../../../sdk/api/api-base/src/main/resources/ai/visualization-creation-styles.json?raw'
import { dashboardNumberLimit, dashboardReading, numberRatio } from './creationGeometry'

// The editor renders dashboard text at 1.2 times the canvas scale. Set a readable
// starting size before the first paint. Actual clipping is checked after rendering.
export function sizeDashboardChart(
  view: ChartObj,
  height: number,
  scale: number,
  sizeY: number,
  columns: number
) {
  const style = view.customStyle
  const factor = (scale || 100) * 0.012
  const title = Math.min(24, Math.round(dashboardReading.titleSize / factor))
  const label = Math.min(20, Math.round(dashboardReading.labelSize / factor))
  if (style.text?.fontSize) style.text.fontSize = Math.max(style.text.fontSize, title)
  for (const target of [
    style.xAxis?.axisLabel,
    style.yAxis?.axisLabel,
    style.yAxisExt?.axisLabel,
    style.legend,
    view.customAttr?.label
  ]) {
    if (target?.show && target.fontSize) target.fontSize = Math.max(target.fontSize, label)
  }
  const metric = view.customAttr?.indicator
  if (view.type === 'indicator' && metric?.fontSize) {
    const desired = Math.min(54, Math.round((height * numberRatio) / factor))
    metric.fontSize = Math.min(
      dashboardNumberLimit(sizeY, columns),
      Math.max(metric.fontSize, desired)
    )
  }
}

// Only bundled native style fragments are expanded. Neither model output nor field values are templates.
const { palettes, style } = JSON.parse(styles)
const template = JSON.stringify(style)
export function creationAppearance(target: AuthoringCanvasType, theme: string) {
  const dark = theme === 'dark' || (target === 'dataV' && theme === 'keep')
  const palette = dark ? palettes.dark : theme === 'teal' ? palettes.teal : palettes.business
  const sheet = JSON.parse(template, (_, value) =>
    typeof value === 'string' && value.startsWith('$') ? palette[value.slice(1)] : value
  )
  // Match the draft binder: merge objects, replace arrays (especially palettes and buttons).
  const apply = (destination: object, ...parts: object[]) =>
    mergeWith(destination, ...parts, (_: unknown, value: unknown) =>
      Array.isArray(value) ? cloneDeep(value) : undefined
    )
  return {
    dark,
    canvas(destination: object) {
      apply(destination, sheet.canvas)
    },
    query(controls: object) {
      apply(controls, sheet.canvas.component.filterStyle, sheet.query)
    },
    // Short KPI rows share a size budget, independent of the digit count.
    // Leave room for the title and the native number line before measuring overflow.
    sizeScreenIndicator(view: ChartObj, background: object, height: number) {
      const metric = view.customAttr?.indicator
      const maxSize = Math.round(height / 3)
      if (!metric?.fontSize || metric.fontSize <= maxSize) return
      metric.fontSize = maxSize
      apply(background, { innerPadding: { mode: 'uniform', top: 8 } })
    },
    inset(card: object, host: object, corner: string) {
      apply(card, sheet.insetCard)
      const edge = corner.startsWith('top') ? 'top' : 'bottom'
      apply(host, {
        innerPadding: { mode: 'per_edge', top: 12, bottom: 12, left: 12, right: 12, [edge]: 100 }
      })
    },
    chart(view: ChartObj, spec: AuthoringChart, background: object) {
      const style = spec.type === 'detail' ? 'table' : spec.type
      apply(view, sheet.chart, sheet[style] ?? {})
      if (target === 'dataV') {
        apply(view, sheet.screenChart)
        if (spec.type === 'indicator') apply(view, sheet.screenIndicator)
        else if (spec.slot?.focus) {
          apply(background, sheet.primaryCard)
          apply(view, sheet.primaryChart)
          if (spec.type === 'line') apply(view, sheet.primaryLine)
        }
      }
      if (spec.slot?.overlay) apply(view, sheet.insetChart)
      for (const axis of [
        view.customStyle.xAxis,
        view.customStyle.yAxis,
        view.customStyle.yAxisExt
      ]) {
        if (axis) apply(axis, sheet.axis, target === 'dataV' ? sheet.screenAxis : {})
      }
      if (
        ['line', 'bar'].includes(spec.type) &&
        spec.dimensions.length === 1 &&
        spec.metrics.length === 1
      )
        apply(view, sheet.singleSeries)
    }
  }
}
