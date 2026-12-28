import { cloneDeep, mergeWith } from 'lodash-es'
import type {
  AuthoringCanvasType,
  AuthoringChart,
  PageDesign
} from '@/api/visualization/authoringTypes'
import styles from '../../../../../../sdk/api/api-base/src/main/resources/ai/visualization-creation-styles.json?raw'
import { dashboardNumberLimit, dashboardReading, numberRatio } from './creationGeometry'
import { adaptAuthoringLabelPosition } from './chartOptionFilter'

// The editor renders dashboard text at 1.2 times the canvas scale. Set a readable
// starting size before the first paint. Actual clipping is checked after rendering.
export function sizeDashboardChart(
  view: ChartObj,
  width: number,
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
    if (width < 168) {
      // Allow space for a short amount with a unit. Actual longer values go through render review.
      const available = Math.max(0, width - 22) / factor
      metric.fontSize = Math.min(metric.fontSize, Math.max(14, Math.floor(available / 5)))
      if (style.text?.fontSize)
        style.text.fontSize = Math.min(style.text.fontSize, Math.max(12, Math.floor(available / 7)))
    }
  }
}

// Only bundled native style fragments are expanded. Neither model output nor field values are templates.
const { palettes, patterns, style } = JSON.parse(styles)
const template = JSON.stringify(style)
export const materialBackground = (reference: string) => ({
  ...style.cardArt,
  outerImage: reference
})

// The native inspector normalizes labels on mount. Do it in the isolated preview
// so selecting the new chart cannot trigger a second, delayed history entry.
export function initializeChartPresentation(view: ChartObj) {
  adaptAuthoringLabelPosition(view)
  // The title already identifies a single series. Preserve grouping and comparison legends.
  const legend = view.customStyle?.legend
  if (
    legend &&
    ['line', 'bar', 'bar-horizontal'].includes(view.type) &&
    view.xAxis?.length === 1 &&
    view.yAxis?.length === 1 &&
    !view.xAxisExt?.length &&
    !view.yAxisExt?.length &&
    !view.extStack?.length
  )
    view.customStyle.legend = { ...legend, ...style.singleSeries.customStyle.legend }
}

export function bannerTreatment(asset: { materialName: string; reference: string }) {
  // Only generated wide banners have a right-aligned subject and an open title area.
  if (/ · AI-[a-z]+-B[DL]-[a-f0-9]{8}$/.test(asset.materialName))
    return { reference: asset.reference, treatment: 'banner' as const }
}

// Keep a portrait or standard photo visible inside a very wide page header.
// The proportional photo blends into its existing ground instead of stretching edge to edge.
export function framedArtwork(reference: string, visiblePercent: number) {
  return {
    reference,
    treatment: 'framed' as const,
    frameWidth: Math.round(Math.min(72, visiblePercent * 1.4))
  }
}

export function creationAppearance(target: AuthoringCanvasType, theme: string, plan?: PageDesign) {
  const dark = theme === 'dark' || (target === 'dataV' && theme === 'keep')
  const design = plan?.version === 1 && Object.hasOwn(patterns, plan.pattern) ? plan : undefined
  const paletteKey = plan?.version === 1 ? plan.palettePattern ?? plan.pattern : undefined
  const base = dark ? 'dark' : theme === 'teal' ? 'teal' : 'business'
  const variant =
    paletteKey &&
    Object.hasOwn(patterns, paletteKey) &&
    (theme !== 'teal' || paletteKey === 'landscape')
      ? patterns[paletteKey][dark ? 'dark' : 'light']
      : base
  const palette = palettes[variant]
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
    header(component: object, name: string) {
      if (!design) return
      const background = design.asset
        ? {
            ...materialBackground(design.asset.reference),
            illustration: bannerTreatment(design.asset)
          }
        : {}
      apply(component, sheet.header, {
        name,
        label: name,
        style: { color0: design.accent ?? palette.metric },
        propValue: {
          pattern: design.pattern,
          title: name,
          caption: design.caption ?? '',
          intensity: design.intensity,
          night: dark,
          titleSize: 100,
          ...(design.effects && {
            block: design.effects.block ?? 'standard',
            icon: design.effects.icon ?? 'bars',
            motion: design.effects.motion ?? 'off'
          })
        },
        commonBackground: background
      })
    },
    canvas(destination: object) {
      apply(destination, sheet.canvas)
      if (design?.effects?.backdrop) {
        apply(destination, {
          backgroundImageEnable: true,
          background: design.effects.backdrop.reference
        })
      }
    },
    query(controls: object) {
      apply(controls, sheet.canvas.component.filterStyle, sheet.query)
    },
    narrowChart(view: ChartObj, width: number) {
      apply(view, sheet.narrowChart)
      // Keep the percent sign on the same line as the original two-decimal value.
      if (view.type === 'pie-donut' && width < 260) apply(view, sheet.narrowDonut)
      for (const axis of [
        view.customStyle.xAxis,
        view.customStyle.yAxis,
        view.customStyle.yAxisExt
      ])
        if (axis) apply(axis, sheet.narrowAxis)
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
      if (view.type === 'pie-donut') apply(view, sheet.donut)
      if (view.type === 'bar-horizontal') apply(view, sheet.horizontal)
      const picture = plan?.version === 1 ? plan.cardImages?.[spec.key] : undefined
      const metrics = spec.type === 'indicator' ? design?.effects?.metrics : undefined
      if (metrics === 'soft' && !spec.slot?.overlay) apply(background, sheet.softMetric)
      if (picture && metrics !== 'clean' && !spec.slot?.overlay) {
        apply(background, materialBackground(picture.reference))
      }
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
      if (design && spec.type === 'line' && view.customStyle.xAxis)
        apply(view.customStyle.xAxis, sheet.trendAxis)
      initializeChartPresentation(view)
    }
  }
}
