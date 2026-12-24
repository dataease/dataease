import type { AuthoringCanvasType } from '@/api/visualization/authoringTypes'
import { useI18n } from '@/hooks/web/useI18n'
import {
  DEFAULT_YAXIS_EXT_STYLE,
  DEFAULT_YAXIS_STYLE
} from '@/views/chart/components/editor/util/chart'
import { valueFormatter } from '@/views/chart/components/js/formatter'
import { getAxisSummaries } from '@/views/chart/components/js/panel/common/axis'
import { fillChartDefaults } from '@/views/chart/components/js/panel/common/config'
import type { InspectionLocation, PeerFinding } from './inspectionPeers'
import type { NativeCanvasSnapshot } from './nativeCanvas'

type Slot = 'yAxis' | 'yAxisExt'
type BoundMeasure = Axis & {
  chartId?: string | number
  datasetGroupId?: string | number
  extField?: number
  originName?: string
  compareCalc?: { type?: string }
  filter?: unknown[]
  isAgg?: boolean
}
type Translation = ReturnType<typeof useI18n>['t']
interface BoundAxis {
  location: InspectionLocation
  slot: Slot
  view: ChartObj
  field: Axis
}

const singleAxis = new Set([
  'line',
  'area',
  'area-stack',
  'bar',
  'bar-group',
  'bar-stack',
  'bar-group-stack'
])
const dualAxis = new Set(['chart-mix', 'chart-mix-group', 'chart-mix-stack', 'chart-mix-dual-line'])
const nativeId = (value: unknown) =>
  (typeof value === 'string' || Number.isSafeInteger(value)) && /^[1-9]\d*$/.test(String(value))

function directMeasure(field: BoundMeasure, datasetId: ChartObj['tableId']) {
  return (
    field &&
    !field.hide &&
    field.groupType === 'q' &&
    [2, 3].includes(field.deType) &&
    nativeId(field.id) &&
    (!field.chartId || String(field.chartId) === '0') &&
    (!field.datasetGroupId || String(field.datasetGroupId) === String(datasetId)) &&
    (field.extField !== 2 ||
      (String(field.datasetGroupId) === String(datasetId) &&
        typeof field.originName === 'string' &&
        field.originName.trim())) &&
    !field.filter?.length &&
    (!field.compareCalc?.type || field.compareCalc.type === 'none') &&
    getAxisSummaries(field).includes(field.summary)
  )
}

/** Match the native measure, never chart titles, tick suffixes or grouping dimension names. */
function byMeasure(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  locations: InspectionLocation[]
) {
  const groups = new Map<string, BoundAxis[]>()
  const transparent = new Set<InspectionLocation['item']>()
  for (const location of locations) {
    const { item } = location
    if (
      (item.style?.opacity != null && Number(item.style.opacity) === 0) ||
      transparent.has(location.parent)
    ) {
      transparent.add(item)
      continue
    }
    const view = canvas.canvasViewInfo[item.id]
    if (
      item.component !== 'UserView' ||
      item.isShow === false ||
      item.category === 'hidden' ||
      (type === 'dashboard' && item.dashboardHidden) ||
      item.isPlugin ||
      !view ||
      view.isPlugin ||
      view.configError ||
      view.render !== 'antv' ||
      !nativeId(view.tableId) ||
      String(view['dataFrom']).toLowerCase() === 'template'
    )
      continue
    const dual = dualAxis.has(view.type)
    if (!singleAxis.has(view.type) && !dual) continue
    // A stale secondary binding on a single-axis chart has ambiguous provenance.
    if (!dual && view.yAxisExt?.length) continue
    // The same field assigned to both axes in a single chart can intentionally use different units.
    if (
      dual &&
      view.yAxis?.some(field => view.yAxisExt?.some(other => String(other.id) === String(field.id)))
    )
      continue
    const slots: Slot[] = dual ? ['yAxis', 'yAxisExt'] : ['yAxis']
    for (const slot of slots) {
      const fields = view[slot]
      if (fields?.length !== 1 || !directMeasure(fields[0], view.tableId)) continue
      const field: BoundMeasure = fields[0]
      const key = JSON.stringify([
        location.canvasId,
        String(view.tableId),
        String(field.id),
        field.deType,
        field.summary,
        !!field.isAgg,
        field.extField === 2 ? field.originName : undefined
      ])
      const members = groups.get(key) || []
      if (members.some(member => String(member.location.item.id) === String(item.id))) continue
      members.push({ location, slot, field, view })
      groups.set(key, members)
    }
  }
  return [...groups.values()].filter(entries => entries.length >= 2)
}

function effectiveUnit(axis: BoundAxis, t: Translation) {
  const { view, slot } = axis
  const defaults = slot === 'yAxis' ? DEFAULT_YAXIS_STYLE : DEFAULT_YAXIS_EXT_STYLE
  const saved = view.customStyle?.[slot]
  // Use the renderer's missing-property inheritance. A field formatter governs data labels or a
  // tooltip; the G2 vertical tick formatter reads customStyle on its own axis even for one field.
  const style = saved === undefined ? defaults : fillChartDefaults(saved, defaults)
  const formatter = style?.axisLabelFormatter
  if (
    !style?.show ||
    !style.axisLabel?.show ||
    !formatter ||
    !['auto', 'value', 'percent'].includes(formatter.type) ||
    (formatter.type !== 'auto' &&
      (!Number.isInteger(formatter.decimalCount) ||
        formatter.decimalCount < 0 ||
        formatter.decimalCount > 10)) ||
    typeof formatter.suffix !== 'string'
  )
    return
  const side = dualAxis.has(view.type) ? (slot === 'yAxisExt' ? 'right' : 'left') : style.position
  const axisName = t(
    side === 'left' ? 'chart.left_axis' : side === 'right' ? 'chart.right_axis' : 'chart.y_axis'
  )
  return { axisName, formatter, ...describeUnit(formatter, t) }
}

function describeUnit(formatter: BaseFormatter, t: Translation) {
  // Native valueFormatter normalizes unsupported divisors and the effective language in place.
  // A zero tick with no decimal places isolates its exact unit prefix and suffix without copying that logic.
  const format = { ...formatter, decimalCount: 0, thousandSeparator: false }
  const tick = String(valueFormatter(0, format))
  const mark = tick.slice(1)
  const percent = format.type === 'percent'
  const description = percent
    ? t('ai_authoring.peer_axis_percent')
    : mark || format.unit !== 1
    ? t('ai_authoring.peer_axis_scaled', { unit: mark, scale: format.unit })
    : t('ai_authoring.peer_axis_unscaled')
  const label = t('ai_authoring.peer_axis_example', {
    unit: description,
    value: valueFormatter(10000, { ...formatter })
  })
  return { label, key: JSON.stringify([percent ? 0.01 : format.unit, mark]), divisor: format.unit }
}

type AxisUnit = NonNullable<ReturnType<typeof effectiveUnit>>

function copyDisplayUnit(axis: BoundAxis, current: AxisUnit, reference: AxisUnit, t: Translation) {
  const source = reference.formatter
  const target = current.formatter
  const patch: Partial<BaseFormatter> = {}
  // Percent applies its own multiplier. Between numeric formats preserve the target's precision mode.
  if ((source.type === 'percent') !== (target.type === 'percent')) patch.type = source.type
  if (source.type !== 'percent') {
    if (target.unit !== reference.divisor) patch.unit = reference.divisor
    if (target.suffix.trim() !== source.suffix.trim()) patch.suffix = source.suffix
    // An unscaled unit has no language-dependent multiplier label.
    if (reference.divisor !== 1) {
      if (target.unitLanguage !== source.unitLanguage) patch.unitLanguage = source.unitLanguage
      if (!!target.explicitUnitLanguage !== !!source.explicitUnitLanguage)
        patch.explicitUnitLanguage = !!source.explicitUnitLanguage
    }
  }
  let applied = { ...target, ...patch }
  if (
    applied.type !== 'auto' &&
    (!Number.isInteger(applied.decimalCount) ||
      applied.decimalCount < 0 ||
      applied.decimalCount > 10)
  ) {
    // Auto format can carry dormant, invalid precision from an older editor. Activating a
    // numeric mode needs a valid precision; prefer the reference's native setting.
    patch.decimalCount = source.decimalCount
    applied = { ...target, ...patch }
  }
  if (describeUnit(applied, t).key !== reference.key) {
    // Inherited unit language and an explicit unit language can render different symbols.
    // Adopt just the reference's display controls and keep unrelated native properties.
    Object.assign(patch, {
      type: source.type,
      unit: source.unit,
      suffix: source.suffix,
      unitLanguage: source.unitLanguage,
      explicitUnitLanguage: !!source.explicitUnitLanguage
    })
    applied = { ...target, ...patch }
  }
  const result = describeUnit(applied, t)
  // Keep the saved precision, grouping and extension properties even for partially initialized legacy axes.
  return {
    value: { ...axis.view.customStyle?.[axis.slot]?.axisLabelFormatter, ...patch },
    previewAfter: current.axisName + ' · ' + result.label
  }
}

export function inspectAxisUnits(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  locations: InspectionLocation[]
): PeerFinding[] {
  const { t } = useI18n()
  const result: PeerFinding[] = []
  for (const group of byMeasure(canvas, type, locations)) {
    const entries = group.flatMap(axis => {
      const unit = effectiveUnit(axis, t)
      return unit ? [{ axis, unit }] : []
    })
    const buckets = new Map<string, typeof entries>()
    for (const entry of entries) {
      const members = buckets.get(entry.unit.key) || []
      members.push(entry)
      buckets.set(entry.unit.key, members)
    }
    if (buckets.size < 2) continue
    // Prefer the most common existing display. With a tie the checkbox names its direction explicitly.
    const [baseline, ...others] = [...buckets.values()].sort((a, b) => b.length - a.length)
    // References sharing a unit can still format decimal places differently. Only name the
    // references that really display the example shown on this card.
    const reference = baseline.filter(entry => entry.unit.label === baseline[0].unit.label)
    const sides = [...new Set(reference.map(entry => entry.unit.axisName))].join(' / ')
    for (const { axis, unit } of others.flat()) {
      const field = axis.field
      const name = field.chartShowName || field.name || field.dataeaseName
      const label = t('ai_authoring.peer_axis_unit', {
        axis: t('chart.y_axis'),
        field: (name || field.id) + ' (' + t('chart.' + field.summary) + ')'
      })
      const repair = copyDisplayUnit(axis, unit, reference[0].unit, t)
      result.push({
        target: axis.location,
        differences: [
          {
            property: 'axisUnit.' + axis.slot,
            label,
            before: unit.axisName + ' · ' + unit.label,
            after: sides + ' · ' + reference[0].unit.label,
            referenceIds: reference.map(entry => String(entry.axis.location.item.id)),
            scope: 'view',
            path: ['customStyle', axis.slot, 'axisLabelFormatter'],
            ...repair,
            comparisonOnly: true,
            unit: true
          }
        ]
      })
    }
  }
  return result
}
