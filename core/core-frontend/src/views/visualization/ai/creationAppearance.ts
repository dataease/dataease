import { cloneDeep, mergeWith } from 'lodash-es'
import type { AuthoringCanvasType, AuthoringChart } from '@/api/visualization/authoringTypes'
import styles from '../../../../../../sdk/api/api-base/src/main/resources/ai/visualization-creation-styles.json?raw'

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
    inset(card: object, host: object, corner: string) {
      apply(card, sheet.insetCard)
      const edge = corner.startsWith('top') ? 'top' : 'bottom'
      apply(host, {
        innerPadding: { mode: 'per_edge', top: 12, bottom: 12, left: 12, right: 12, [edge]: 100 }
      })
    },
    chart(view: ChartObj, spec: AuthoringChart) {
      const style = spec.type === 'detail' ? 'table' : spec.type
      apply(view, sheet.chart, sheet[style] ?? {})
      if (spec.slot?.overlay) apply(view, sheet.insetChart)
      for (const axis of [
        view.customStyle.xAxis,
        view.customStyle.yAxis,
        view.customStyle.yAxisExt
      ]) {
        if (axis) apply(axis, sheet.axis)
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
