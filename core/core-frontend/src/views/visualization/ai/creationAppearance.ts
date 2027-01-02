import { cloneDeep, mergeWith } from 'lodash-es'
import { useI18n } from '@/hooks/web/useI18n'
import type {
  AuthoringCanvasType,
  AuthoringChart,
  PageDesign
} from '@/api/visualization/authoringTypes'
import styles from '../../../../../../sdk/api/api-base/src/main/resources/ai/visualization-creation-styles.json?raw'
import { dashboardNumberLimit, dashboardReading, numberRatio } from './creationGeometry'
import { adaptAuthoringLabelPosition } from './chartOptionFilter'
import { colorContrast } from './renderContrast'
import { mixColor } from '@/utils/color'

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

// Keep chart, report and material colours sourced from the shared creation
// sheet. Only a generated page can opt into these tones. Reference artwork
// and existing editor themes retain their own colours.
export interface ReportPalette {
  page: string
  surface: string
  secondary: string
  ink: string
  metric: string
  colors: string[]
  subColors: string[]
  grid: string
}

export function reportPalette(
  design: PageDesign | undefined,
  dark: boolean
): ReportPalette | undefined {
  const key = design?.palettePattern
  if (!key || !Object.hasOwn(patterns, key)) return
  return palettes[patterns[key][dark ? 'dark' : 'light']]
}
export const materialBackground = (reference: string) => ({
  ...style.cardArt,
  outerImage: reference
})

// New controls on an existing page should offer the same actions as a generated
// page, without replacing the page's own filter theme or an existing bar's settings.
export function initializeQueryActions(controls: object) {
  Object.assign(controls, {
    btnList: [...style.query.btnList],
    alignActions: style.query.alignActions
  })
}

// The native funnel only paints values inside the segments. Its legend
// is the sole visible key for the stage names. Pick one ink for all segments
// and preserve the hue of each fill while meeting the contrast target.
function initializeFunnel(view: ChartObj) {
  const { label, basicStyle } = view.customAttr
  const { legend } = view.customStyle
  if (legend) legend.show = true
  if (!label || !basicStyle?.colors?.length) return
  const colors = basicStyle.colors
  const coverage = (ink: string) =>
    colors.filter(fill => (colorContrast(ink, fill) ?? 0) >= 4.5).length
  const dark = '#071324'
  const light = '#FFFFFF'
  const ink = coverage(dark) >= coverage(light) ? dark : light
  const tint = ink === dark ? light : dark
  basicStyle.colors = colors.map(fill => {
    if (!/^#[a-f0-9]{6}$/i.test(fill)) return fill
    for (let weight = 100; weight >= 0; weight -= 5) {
      const color = mixColor(fill, tint, weight)
      if ((colorContrast(ink, color) ?? 0) >= 4.5) return color
    }
    return fill
  })
  Object.assign(label, {
    show: true,
    showQuota: true,
    position: 'middle',
    color: ink,
    fontSize: Math.max(14, label.fontSize || 0),
    ...(view.yAxis[0]?.formatterCfg && {
      quotaLabelFormatter: cloneDeep(view.yAxis[0].formatterCfg)
    })
  })
}

// The native inspector normalizes labels on mount. Do it in the isolated preview
// so selecting the new chart cannot trigger a second, delayed history entry.
export function initializeChartPresentation(view: ChartObj) {
  adaptAuthoringLabelPosition(view)
  if (view.type === 'funnel') initializeFunnel(view)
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
  if (
    asset.reference.startsWith('/static-resource/ai-art-panorama-') ||
    asset.reference.startsWith('/static-resource/ai-art-banner-') ||
    / · AI-[a-z]+-B[DL]-[a-f0-9]{8}$/.test(asset.materialName)
  )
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

function compactLine(view: ChartObj) {
  const brush = view.customAttr.basicStyle
  if (brush?.lineSymbolSize > 2) brush.lineSymbolSize = 2
  if (brush?.lineWidth > 2) brush.lineWidth = 2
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
    header(component: object, name: string, shared = false) {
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
          ...(shared && { shared: true }),
          ...((design.palettePattern || (design.effects?.block === 'panorama' && design.asset)) && {
            blendGround: true
          }),
          night: dark,
          titleSize: 100,
          ...(design.effects && {
            block: design.effects.block ?? 'standard',
            icon: design.effects.icon ?? 'bars',
            motion: design.effects.motion ?? 'off'
          })
        },
        commonBackground:
          design.effects?.block === 'panorama'
            ? {
                ...background,
                backgroundColor: palette.page,
                ...(shared && { borderRadius: { mode: 'uniform', topLeft: 0 } })
              }
            : background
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
    narrowChart(view: ChartObj, width: number, short = false) {
      apply(view, sheet.narrowChart)
      if (short) {
        if (view.type === 'line') compactLine(view)
        for (const row of view.customAttr?.label?.seriesLabelFormatter ?? []) row.fontSize = 11
        if (
          view.type === 'line' &&
          view.xAxis?.[0]?.deType === 1 &&
          view.customStyle?.xAxis?.axisLabel
        )
          view.customStyle.xAxis.axisLabel.rotate = -14
      }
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
    headlineMetric(view: ChartObj, background: object, height: number, width: number) {
      // No decorative numbers. This is still the regular data-bound UserView.
      const size = Math.max(24, Math.min(84, Math.round(Math.min(height * 0.34, width / 8))))
      apply(view, {
        customStyle: {
          text: {
            fontSize: Math.max(15, Math.round(size * 0.3)),
            color: palette.metric,
            hPosition: 'left'
          }
        },
        customAttr: {
          indicator: {
            hPosition: 'left',
            vPosition: 'center',
            fontSize: size,
            color: palette.ink,
            suffixFontSize: Math.max(16, Math.round(size * 0.32)),
            suffixColor: palette.secondary
          }
        }
      })
      apply(background, {
        backgroundColorSelect: false,
        backgroundColor: 'rgba(0,0,0,0)',
        innerPadding: { mode: 'uniform', top: 10 }
      })
    },
    inset(card: object, host: object, corner: string) {
      apply(card, sheet.insetCard)
      const edge = corner.startsWith('top') ? 'top' : 'bottom'
      apply(host, {
        innerPadding: { mode: 'per_edge', top: 12, bottom: 12, left: 12, right: 12, [edge]: 100 }
      })
    },
    chart(view: ChartObj, spec: AuthoringChart, background: object, preserveStyle = false) {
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
      if (design?.effects?.block === 'panorama' && design.asset && !spec.slot?.overlay) {
        const screen = target === 'dataV'
        const line = view.type === 'line'
        const field = view.yAxis?.[0]
        if (
          (line || view.type === 'bar-horizontal') &&
          field &&
          spec.metrics.length === 1 &&
          spec.dimensions.length === 1
        ) {
          // G2 reads seriesLabelFormatter for both colour and numeric formatting.
          // Without a series row the native line uses small black labels, even in dark mode.
          const format = cloneDeep(field.formatterCfg)
          if (line && format?.unit === 1 && format.type === 'value' && format.suffix !== '%')
            format.suffix = ''
          const position = line ? 'top' : 'right'
          // Let integral ticks use compact native formatting. Keep all precision
          // in data labels and tooltips and preserve any explicit scale.
          const tick = (line ? view.customStyle.yAxis : view.customStyle.xAxis)?.axisLabelFormatter
          if (tick?.type === 'value' && tick.unit === 1) tick.type = 'auto'
          apply(view, {
            customAttr: {
              label: {
                position,
                outsideGap: line ? 14 : 7,
                ...(line && { labelShadow: true, labelShadowColor: palette.surface }),
                show: true,
                color: palette.ink,
                seriesLabelFormatter: [
                  {
                    ...cloneDeep(field),
                    seriesId: field.id,
                    axisType: 'yAxis',
                    show: true,
                    showExtremum: false,
                    position,
                    color: palette.ink,
                    fontSize: screen ? 15 : 13,
                    formatterCfg: format
                  }
                ]
              }
            }
          })
        }
        if (spec.type === 'indicator') {
          apply(background, { backgroundColor: palette.primarySurface })
          const emphasis = !screen && (design.marks?.[spec.key] === 'hero' || spec.slot?.focus)
          apply(view, {
            customStyle: {
              text: {
                color: emphasis ? palette.metric : palette.secondary,
                fontSize: screen || emphasis ? 18 : 16
              }
            },
            customAttr: {
              indicator: {
                color: palette.ink,
                fontSize: screen ? 38 : 32,
                formatUnitAsSuffix: true,
                suffixEnable: true,
                suffixColor: palette.secondary,
                suffixIsBolder: false,
                suffixFontSize: screen ? 17 : 14
              }
            }
          })
        } else {
          apply(background, {
            innerPadding: { mode: 'uniform', top: screen ? 20 : 14 },
            backgroundColor: palette.surface
          })
          apply(view, {
            customStyle: { text: { fontSize: screen ? 20 : 16, color: palette.ink } }
          })
          if (spec.type === 'line' && spec.metrics.length === 1 && spec.dimensions.length === 1)
            apply(view, {
              customAttr: {
                basicStyle: { colors: [palette.metric], lineWidth: 3, lineSymbolSize: 6 }
              }
            })
          if (view.type === 'bar-horizontal')
            apply(view, { customAttr: { basicStyle: { gradient: true } } })
          if (view.type === 'pie-donut') {
            apply(view, { customAttr: { basicStyle: { innerRadius: 66, radius: 82 } } })
            // A native, filter-aware total is meaningful only for an additive
            // series across all categories. Never add rates, averages or Top N.
            const metric = spec.metrics[0]
            if (
              spec.metrics.length === 1 &&
              spec.dimensions.length === 1 &&
              metric.aggregation === 'sum' &&
              !spec.limit &&
              field?.formatterCfg?.type !== 'percent' &&
              metric.unit &&
              !metric.unit.includes('%') &&
              !metric.unit.includes('％')
            ) {
              apply(view, {
                customAttr: {
                  centerContent: {
                    show: true,
                    title: useI18n().t('chart.waterfall_total'),
                    titleStyle: { color: palette.secondary, fontSize: screen ? 15 : 14 },
                    contentType: 'sum',
                    formatterMode: 'quota',
                    contentStyle: { color: palette.ink, fontSize: screen ? 18 : 16 }
                  }
                }
              })
            }
          }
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
      // Large markers hide nearby series, even when the panel itself is wide.
      if (
        !preserveStyle &&
        spec.type === 'line' &&
        (spec.dimensions.length > 1 || spec.metrics.length > 2)
      )
        compactLine(view)
      initializeChartPresentation(view)
    }
  }
}
