import { SERIES_NUMBER_FIELD } from '@antv/s2'
import { cloneDeep, isEqual } from 'lodash-es'
import type { TemplateLayer } from './templateDesign'

const typography = 'color fontSize fontFamily fontShadow letterSpace isItalic isBolder'

// Template fields, formulae, titles and numeric ranges never become part of the new chart.
// Copy only visual properties into the native defaults, including explicit false and zero.
function visual(target: object, source: object, properties: string) {
  if (!target || !source) return
  for (const key of properties.split(/\s+/)) {
    const value: unknown = source[key]
    if (typeof value === 'string' || typeof value === 'boolean' || typeof value === 'number')
      target[key] = value
  }
}

function restoreAxes(view: ChartObj, style: ChartStyle) {
  const dest = view.customStyle
  visual(dest.text, style.text, typography + ' show hPosition vPosition remarkBackgroundColor')
  if (style.background) {
    dest.background ??= { color: '', alpha: '' }
    visual(dest.background, style.background, 'color alpha')
  }
  visual(
    dest.legend,
    style.legend,
    'show displayMode tileOverflow hPosition vPosition orient icon color fontSize size showRange'
  )
  const horizontal = view.type.endsWith('-horizontal') || view.type === 'progress-bar'
  for (const key of ['xAxis', 'yAxis', 'yAxisExt'] as const) {
    const axis = dest[key]
    const from = style[key]
    if (!axis || !from) continue
    visual(axis, from, 'show position nameShow color fontSize')
    if (axis.nameShow) {
      const fields =
        view[horizontal && key !== 'yAxisExt' ? (key === 'yAxis' ? 'xAxis' : 'yAxis') : key]
      if (fields?.length === 1) axis.name = fields[0].chartShowName || fields[0].name
    }
    visual(axis.axisLabel, from.axisLabel, 'show color fontSize rotate lengthLimit showTick')
  }
  visual(dest.misc, style.misc, 'showName color fontSize axisColor splitNumber')
  visual(dest.misc?.axisLabel, style.misc?.axisLabel, 'show rotate margin color fontSize')
  visual(dest.misc?.splitArea, style.misc?.splitArea, 'show')
  for (const key of ['xAxis', 'yAxis', 'yAxisExt', 'misc'] as const) {
    for (const part of ['axisLine', 'splitLine', 'axisTick'] as const) {
      const line: AxisLine = dest[key]?.[part]
      const source: AxisLine = style[key]?.[part]
      visual(line, source, 'show colorMode length')
      visual(line?.lineStyle, source?.lineStyle, 'color width style type')
      // A new G2 chart defaults to theme lines. Older templates predate colorMode
      // and the renderer would otherwise ignore their explicit axis colours.
      if (
        key !== 'misc' &&
        part === 'axisLine' &&
        line &&
        !source?.colorMode &&
        source?.lineStyle?.color
      )
        line.colorMode = 'custom'
    }
  }
}

type Slot = { axis: string; index: number }

function rowAt<T>(rows: (T & Partial<Slot>)[] | undefined, slot: Slot, order: number) {
  if (!Array.isArray(rows)) return
  return (
    rows.find(item => item?.axis === slot.axis && item.index === slot.index) ??
    (!rows[order]?.axis ? rows[order] : undefined)
  )
}

const validColor = (color: string) =>
  typeof color === 'string' && /^(?:#(?:[\da-f]{3}|[\da-f]{6})|rgba?\([\d.,\s%]+\))$/i.test(color)

function restoreColors(view: ChartObj, source: ChartBasicStyle) {
  const base = view.customAttr.basicStyle
  for (const axis of ['yAxis', 'yAxisExt'] as const) {
    const palette = axis === 'yAxis' ? 'colors' : 'subColors'
    const series = axis === 'yAxis' ? 'seriesColor' : 'subSeriesColor'
    const colors = Array.isArray(source[palette]) && source[palette].filter(validColor)
    if (colors && colors.length) base[palette] = colors
    const rows = source[series]
    if (!Array.isArray(rows)) continue
    base[series] = []
    if (!rows.length || view.type.startsWith('table')) continue
    // A category key such as the original region is not a field. Keep its colour
    // at the same position in the palette, without keeping the sample value.
    const categories =
      axis === 'yAxis'
        ? view.xAxisExt?.length ||
          view.extStack?.length ||
          /^(pie|rose|tree-map|treemap|funnel|word-cloud)/.test(view.type)
        : view.extBubble?.length
    // The new data may only have one series today. Preserve the original
    // palette for further categories after filtering or editing as well.
    if (categories || rows.length > (view[axis]?.length || 0)) {
      const ordered = rows.map(item => item?.color).filter(validColor)
      if (ordered.length)
        base[palette] = ordered.concat((base[palette] || []).slice(ordered.length))
      if (categories) continue
    }
    for (const [index, field] of (view[axis] || []).entries()) {
      const row = rowAt(rows, { axis, index }, index)
      if (row && validColor(row.color))
        base[series].push({
          id: field.id,
          name: field.chartShowName || field.name,
          color: row.color
        })
    }
  }
}

function restoreSeries(view: ChartObj, source: ChartAttr) {
  const { label, tooltip } = view.customAttr
  const slots = (['yAxis', 'yAxisExt'] as const).flatMap(axis =>
    (view[axis] || []).map((field, index) => ({ field, axis, index }))
  )
  const format = slots[0]?.field.formatterCfg
  // Stacks and progress bars have just one formatter for the entire plot.
  // Preserve the ratio formatter for percentages and format the quantity separately.
  if (format && slots.every(slot => isEqual(slot.field.formatterCfg, format))) {
    if (label) {
      label.quotaLabelFormatter = cloneDeep(format)
      if (!view.type.startsWith('percentage-') && !['progress-bar', 'liquid'].includes(view.type))
        label.labelFormatter = cloneDeep(format)
      if (label.showTotal) label.totalFormatter = cloneDeep(format)
    }
    if (tooltip) tooltip.tooltipFormatter = cloneDeep(format)
  }
  const labels = source.label?.seriesLabelFormatter
  const tips = source.tooltip?.seriesTooltipFormatter
  const series = ({ field, axis }: (typeof slots)[number]): SeriesFormatter => ({
    ...cloneDeep(field),
    axisType: axis,
    seriesId: field.id + '-' + axis,
    show: true
  })
  if (label && (labels?.length || label.seriesLabelFormatter?.length)) {
    label.seriesLabelFormatter = slots.map((slot, order) => {
      const row = series(slot)
      visual(row, label, 'color fontSize position showExtremum')
      visual(row, rowAt(labels, slot, order), 'show color fontSize position showExtremum')
      return row
    })
  }
  if (tooltip && tips?.length) {
    const rows = slots.map((slot, order) => {
      const row = series(slot)
      visual(row, rowAt(tips, slot, order), 'show color fontSize')
      return row
    })
    // Extra tooltip fields were bound by the data planner independently of the two value axes.
    const extra =
      tooltip.seriesTooltipFormatter?.filter(
        row => !['yAxis', 'yAxisExt'].includes(row.axisType)
      ) || []
    tooltip.seriesTooltipFormatter = rows.concat(extra)
  }
}

function restoreCenter(view: ChartObj, source: ChartCenterContentAttr) {
  const center = view.customAttr.centerContent
  if (!center || !source || !view.type.startsWith('pie')) return
  visual(center, source, 'show titlePosition')
  for (const part of ['titleStyle', 'contentStyle', 'suffixStyle'] as const)
    visual(center[part], source[part], typography)
  const metric = view.yAxis?.[0]
  if (!center.show || !metric) return
  center.formatterMode = 'quota'
  // Never sum ratios or other non-additive measures across categories. A custom
  // centre can still display the new field name without a static sample total.
  if (
    source.contentType === 'sum' &&
    metric.summary === 'sum' &&
    metric.formatterCfg?.type !== 'percent' &&
    metric.formatterCfg?.suffix !== '%'
  )
    center.contentType = 'sum'
  else {
    center.contentType = 'custom'
    center.content = metric.chartShowName || metric.name
  }
}

function restoreTable(view: ChartObj, source: ChartAttr) {
  const { basicStyle, tableHeader, tableCell, tableTotal } = view.customAttr
  visual(
    tableHeader,
    source.tableHeader,
    `tableHeaderBgColor tableHeaderCornerBgColor tableHeaderColBgColor
    tableTitleFontSize tableTitleCornerFontSize tableTitleColFontSize tableHeaderFontColor tableHeaderCornerFontColor
    tableHeaderColFontColor tableTitleHeight tableHeaderAlign tableHeaderCornerAlign tableHeaderColAlign showIndex
    tableHeaderSort showRowTooltip showColTooltip showTableHeader showHorizonBorder showVerticalBorder isItalic
    isCornerItalic isColItalic isBolder isCornerBolder isColBolder rowHeaderFreeze showSingleQuotaName`
  )
  visual(
    tableCell,
    source.tableCell,
    `tableItemBgColor tableItemFontSize tableFontColor tableItemAlign tableItemHeight
    enableTableCrossBG tableItemSubBgColor showTooltip showHorizonBorder showVerticalBorder isItalic isBolder
    tableFreeze tableColumnFreezeHead tableRowFreezeHead tableColumnFreezeTail tableRowFreezeTail mergeCells`
  )
  for (const key of ['row', 'col'] as const)
    visual(
      tableTotal?.[key]?.grandTotalStyle,
      source.tableTotal?.[key]?.grandTotalStyle,
      'customBackground backgroundColor customFont fontColor fontSize isBolder isItalic'
    )
  if (!['table-normal', 'table-info'].includes(view.type)) return
  const fields: (Slot & { id: string; name: string })[] = (['xAxis', 'yAxis'] as const).flatMap(
    axis =>
      (view[axis] || []).map((field, index) => ({
        axis,
        index,
        id: field.dataeaseName,
        name: field.chartShowName || field.name
      }))
  )
  if (tableHeader?.showIndex)
    fields.unshift({
      axis: 'index',
      index: 0,
      id: SERIES_NUMBER_FIELD,
      name: tableHeader.indexLabel
    })
  for (const part of ['tableHeader', 'tableCell'] as const) {
    const rows = source[part]?.alignConfig
    if (!rows?.length) continue
    view.customAttr[part].alignConfig = fields.map((field, order) => {
      const align = rowAt(rows, field, order)?.align
      return {
        id: field.id,
        align: align === 'right' || align === 'center' ? align : ('left' as const)
      }
    })
  }
  const widths = source.basicStyle?.tableFieldWidth
  if (widths?.length && fields.length) {
    const mapped = fields.map((field, order) => {
      const width = rowAt(widths, field, order)?.width
      return { fieldId: field.id, name: field.name, width: width > 0 ? width : 100 / fields.length }
    })
    const total = mapped.reduce((sum, col) => sum + col.width, 0)
    if (basicStyle.tableColumnMode === 'field' && Math.abs(total - 100) > 0.1)
      mapped.forEach(col => {
        col.width = Number(((col.width * 100) / total).toFixed(2))
      })
    basicStyle.tableFieldWidth = mapped
  }
}

export function restoreTemplateChartStyle(view: ChartObj, layer: TemplateLayer): void {
  if (!layer.plot) return
  const source: ChartAttr = JSON.parse(layer.plot.attributes || '{}')
  const style: ChartStyle = JSON.parse(layer.plot.style || '{}')
  const dest = view.customAttr
  restoreAxes(view, style)
  if (source.basicStyle && dest.basicStyle) {
    visual(
      dest.basicStyle,
      source.basicStyle,
      `alpha colorScheme gradient lineWidth lineSymbol lineSymbolSize
      lineSmooth lineArea lineAreaGradient barDefault barWidth radiusColumnBar columnBarRightAngleRadius
      columnWidthRatio barGap lineType scatterSymbol scatterSymbolSize showOutliers showMean meanSymbol
      showMeanLabel outlierColorMode outlierColor outlierSize radarShape radarShowPoint radarPointSize radarAreaColor
      heatMapType heatMapIntensity heatMapRadius areaBorderColor areaBaseColor mapSymbol mapSymbolSize
      mapSymbolOpacity mapSymbolStrokeWidth mapSymbolSizeMin mapSymbolSizeMax showZoom zoomButtonColor zoomBackground
      innerRadius radius layout showLabel autoFit showHoverStyle autoWrap maxLines circleBorderColor circleBorderWidth
      circlePadding subAlpha subColorScheme leftLineWidth leftLineSymbol leftLineSymbolSize leftLineSmooth leftLineArea
      leftLineAreaGradient themeContrastColor gaugeStyle gaugeAxisLine gaugePercentLabel tableBorderColor
      tableScrollBarColor tableColumnMode tableColumnWidth tablePageMode tablePageStyle tablePageSize tableLayoutMode
      defaultExpandLevel quotaPosition tableRowHeaderMode tableRowHeaderWidth tableRowHeaderWidthPercent tableEmptyFontColor`
    )
    restoreColors(view, source.basicStyle)
  }
  visual(
    dest.misc,
    source.misc,
    `pieInnerRadius pieOuterRadius radarShape radarSize gaugeStartAngle gaugeEndAngle
    treemapWidth treemapHeight liquidSize liquidShape liquidShowBorder liquidBorderWidth liquidBorderDistance
    valueFontFamily valueFontSize valueFontColor valueFontIsBolder valueFontIsItalic valueLetterSpace valueFontShadow
    showName nameFontFamily nameFontSize nameFontColor nameFontIsBolder nameFontIsItalic nameLetterSpace nameFontShadow
    nameValueSpace hPosition vPosition wordSpacing mapLegendNumber`
  )
  if (
    dest.misc &&
    Array.isArray(source.misc?.wordSizeRange) &&
    source.misc.wordSizeRange.length === 2 &&
    source.misc.wordSizeRange.every(Number.isFinite)
  )
    dest.misc.wordSizeRange = [...source.misc.wordSizeRange]
  visual(
    dest.indicator,
    source.indicator,
    typography +
      ` show backgroundColor hPosition vPosition suffixEnable suffixFontSize
    suffixColor suffixIsItalic suffixIsBolder suffixFontFamily suffixLetterSpace suffixFontShadow`
  )
  if (dest.indicator?.suffixEnable) dest.indicator.formatUnitAsSuffix = true
  visual(
    dest.indicatorName,
    source.indicatorName,
    typography + ' show nameValueSpacing namePosition'
  )
  restoreCenter(view, source.centerContent)
  visual(
    dest.label,
    source.label,
    `show outsideGap boxPlotShowMedian childrenShow position color fontSize isBolder isItalic
    reserveDecimalCount showDimension showQuota showProportion labelShadow labelBgColor labelShadowColor
    seriesLabelPositionEnabled showGap showExtremum showTotal totalFontSize totalColor showStackQuota fullDisplay`
  )
  visual(dest.label?.labelLine, source.label?.labelLine, 'show')
  visual(
    dest.tooltip,
    source.tooltip,
    'show trigger confine color fontSize showQuota showBoxPlotDetails backgroundColor showGap'
  )
  visual(dest.tooltip?.carousel, source.tooltip?.carousel, 'enable stayTime intervalTime')
  restoreSeries(view, source)
  if (view.type.startsWith('table')) restoreTable(view, source)
}
