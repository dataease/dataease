type TooltipRow = DeepPartial<SeriesFormatter>

function legacyTooltipSlot(view: ChartObj, rows: TooltipRow[], row: TooltipRow) {
  if (!row?.id) return
  const id = String(row.id)
  if (row.seriesId && String(row.seriesId) !== id) return
  if (rows.filter(other => String(other.id) === id).length !== 1) return
  if (view.extTooltip?.some(field => String(field.id) === id)) return

  const axes: AxisType[] = ['yAxis', 'yAxisExt', 'extBubble']
  if (view.type === 'multi-scatter') axes.push('xAxis')
  if (view.type === 'quadrant') axes.push('extColor')
  const slots = axes.flatMap(axis =>
    (view[axis] || [])
      .filter(field => String(field.id) === id && (axis !== 'xAxis' || field.groupType === 'q'))
      .map(field => ({ axis, field }))
  )
  return slots.length === 1 ? slots[0] : undefined
}

// These native tooltips look up the plotted metric by its axis slot before falling
// back to the bound metric, then the general tooltip. An id-only row is ignored.
const slotBasedCharts = new Set(['bar', 'bar-horizontal', 'waterfall', 'bidirectional-bar', 'area'])

function renderedLegacyFormat(
  view: ChartObj,
  field: TooltipRow,
  tooltip: DeepPartial<ChartTooltipAttr>
) {
  if (
    view.render === 'antv' &&
    slotBasedCharts.has(view.type) &&
    String(field.seriesId) !== String(field.id)
  )
    return field.formatterCfg ?? tooltip.tooltipFormatter
}

// Read-only projection of what is currently drawn. Other series and the stored
// chart are kept intact even when a saved tooltip carries an older field-only ID.
export function projectedTooltipRows(view: ChartObj, tooltip: DeepPartial<ChartTooltipAttr>) {
  const rows = tooltip?.seriesTooltipFormatter
  if (!rows?.length || view.render !== 'antv' || !slotBasedCharts.has(view.type)) return tooltip
  return {
    ...tooltip,
    seriesTooltipFormatter: rows.map(row => {
      const slot = row.show !== false && legacyTooltipSlot(view, rows, row)
      const format = slot && renderedLegacyFormat(view, slot.field, tooltip)
      return format ? { ...row, formatterCfg: format } : row
    })
  }
}

// Only an edit to this unique plotted metric upgrades the legacy row. Native
// extra tooltip fields and ambiguous cases such as the same field on two axes
// retain their own identifiers and settings.
export function bindEditedTooltipSeries(
  view: ChartObj,
  rows: TooltipRow[],
  row: TooltipRow,
  tooltip?: DeepPartial<ChartTooltipAttr>
) {
  const slot = legacyTooltipSlot(view, rows, row)
  if (!slot || (tooltip && row.show === false)) return false
  const { axis, field } = slot
  const format = tooltip && renderedLegacyFormat(view, field, tooltip)
  if (format) row.formatterCfg = { ...format }
  row.seriesId = field.id + '-' + axis
  row.axisType = axis
  row.name ??= field.name
  row.chartShowName ??= field.chartShowName
  row.deType ??= field.deType
  row.summary ??= field.summary ?? ''
  return true
}
