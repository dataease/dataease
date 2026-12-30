import type { AuthoringDataset } from '@/api/visualization/authoringTypes'
import { useI18n } from '@/hooks/web/useI18n'
import { COLOR_CASES, getViewConfig } from '@/views/chart/components/editor/util/chart'
import chartViewManager from '@/views/chart/components/js/panel'
import { getLineConditions, isTransparent } from '@/views/chart/components/js/util'
import { hasConfiguredThreshold } from '@/views/chart/components/js/panel/types/impl/g2-data-refresh'
import type { AbstractChartView } from '@/views/chart/components/js/panel/types'
import type { InspectionLocation } from './inspectionPeers'
import { inspectionColorKey } from './inspectionStyleValue'

export function genericInspectionTitle(title?: string) {
  return (
    !title?.trim() || /^(未命名(圖表|图表)?|圖表|图表|chart|untitled( chart)?)$/i.test(title.trim())
  )
}

export function hasInspectionTitle(view: ChartObj, item: InspectionLocation['item']): boolean {
  if (item.component !== 'UserView') return false
  const definition = chartViewManager.getChartView(view.render, view.type)
  return !(
    item.isPlugin ||
    view.isPlugin ||
    !definition?.properties.includes('title-selector') ||
    view.customStyle?.text?.show === false ||
    item.dashboardHidden ||
    [view.type, item.innerType].includes('picture-group') ||
    ([view.type, item.innerType].includes('rich-text') &&
      !view.customStyle?.text?.richTextTitleEnabled)
  )
}

/** Suggest wording backed by native bindings; use the same title on the chart and its layer. */
export function inferInspectionTitle(
  view: ChartObj,
  item: InspectionLocation['item'],
  catalog?: AuthoringDataset[]
) {
  if (!hasInspectionTitle(view, item)) return
  const { t } = useI18n()
  const ds = catalog?.find(d => d.id === String(view.tableId))
  const names = { metric: new Set<string>(), dimension: new Set<string>() }
  const axes = [
    'yAxis',
    'yAxisExt',
    'xAxis',
    'xAxisExt',
    'extStack',
    'extBubble',
    'extColor',
    'flowMapStartName',
    'flowMapEndName'
  ] as const
  for (const axis of axes) {
    for (const field of (view[axis] || []) as Axis[]) {
      if (field.hide) continue
      const metadata = ds?.fields.find(f => String(f.id) === String(field.id))
      const fieldName = (
        field.chartShowName ||
        metadata?.name ||
        field.name ||
        (String(field.id) === '-1' && t('chart.custom_count')) ||
        ''
      ).trim()
      if (!fieldName) continue
      const metric = axis.startsWith('yAxis') || field.groupType === 'q'
      const describeAggregation =
        metric &&
        !field.chartShowName &&
        String(field.id) !== '-1' &&
        ['count', 'count_distinct', 'avg', 'max', 'min', 'stddev_pop', 'var_pop'].includes(
          field.summary
        )
      names[metric ? 'metric' : 'dimension'].add(
        describeAggregation ? fieldName + ' (' + t('chart.' + field.summary) + ')' : fieldName
      )
    }
  }
  const metric = [...names.metric].slice(0, 2).join(' / ')
  const dimension = [...names.dimension].slice(0, 2).join(' / ')
  const knownLayerName =
    !genericInspectionTitle(item.name) && item.name !== item.component ? item.name.trim() : ''
  const title = (
    metric && dimension
      ? t('ai_authoring.review.title_by_dimension', { metric, dimension })
      : metric || dimension || knownLayerName || ds?.name || getViewConfig(view.type)?.title || ''
  ).trim()
  // The editor title input has a UTF-16 maxlength of 100.
  const value = title
    .slice(0, 100)
    .replace(/[\uD800-\uDBFF]$/, '')
    .trim()
  return value && value !== view.title?.trim() ? value : undefined
}

function usesConditionalPalette(view: ChartObj) {
  const threshold = view.senior?.threshold
  if (!threshold?.enable) return false
  switch (view.type) {
    case 'bar':
      return hasConfiguredThreshold(threshold)
    case 'line':
    case 'area':
      return getLineConditions(view).length > 0
    case 't-heatmap':
      return threshold.tableThreshold?.some(
        item => item.field && item.conditions?.some(rule => !isTransparent(rule.backgroundColor))
      )
    case 'area-stack':
    case 'pie':
    case 'pie-donut':
      // These renderers always use their ordinary category scale.
      return false
    default:
      return true
  }
}

export function hasInspectionCategoryPalette(view: ChartObj, definition: AbstractChartView) {
  const basic = view.customAttr?.basicStyle
  const options = definition?.propertyInner['basic-style-selector']
  return (
    !view.isPlugin &&
    definition?.library === 'g2' &&
    !definition.properties.includes('dual-basic-style-selector') &&
    definition.properties.includes('basic-style-selector') &&
    options?.includes('colors') &&
    (options.includes('seriesColor') ||
      ['word-cloud', 'sankey', 'circle-packing'].includes(view.type) ||
      (view.type === 't-heatmap' && view.extColor?.[0]?.groupType === 'd')) &&
    !usesConditionalPalette(view) &&
    basic?.alpha > 0 &&
    Array.isArray(basic.colors) &&
    basic.colors.length > 1
  )
}

export function inspectionPaletteSwatches(view: ChartObj) {
  const basic = view.customAttr.basicStyle
  return (basic.seriesColor?.length ? basic.seriesColor.map(s => s.color) : basic.colors).map(
    inspectionColorKey
  )
}

/** Explicit series assignments are the rendered palette when present. Never recolor a distinct mapping. */
export function inspectionPaletteRepair(view: ChartObj) {
  if (!hasInspectionCategoryPalette(view, chartViewManager.getChartView(view.render, view.type)))
    return
  const basic = view.customAttr.basicStyle
  const colors = inspectionPaletteSwatches(view)
  if (colors.length < 2 || colors.some(c => !c) || new Set(colors).size !== 1) return
  const preset = COLOR_CASES.find(p => p.value === basic.colorScheme) || COLOR_CASES[0]
  return {
    colors,
    suggestedPalette: { scheme: preset.value, colors: [...preset.colors] },
    suggestedColors: (basic.seriesColor?.length
      ? basic.seriesColor.map((_, index) => preset.colors[index % preset.colors.length])
      : preset.colors
    ).map(inspectionColorKey)
  }
}

export function applyInspectionPalette(
  view: ChartObj,
  palette: { scheme: string; colors: string[] }
) {
  const basic = view.customAttr.basicStyle
  basic.colorScheme = palette.scheme
  basic.colors = [...palette.colors]
  // This is how the native scheme selector updates existing series while preserving their binding.
  basic.seriesColor?.forEach((series, index) => {
    series.color = palette.colors[index % palette.colors.length]
  })
}
