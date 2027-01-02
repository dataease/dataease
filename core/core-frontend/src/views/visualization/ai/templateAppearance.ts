import { cloneDeep, isEqual } from 'lodash-es'
import type { ChartReading } from './creationReading'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { TemplateComposition, TemplateLayer } from './templateDesign'
import { renderTemplateText } from './templateRichText'
import { readingLabel } from './templateHeadings'
import { authoringUnit } from './authoringChartOptions'

type Component = NativeCanvasSnapshot['componentData'][number]

// Only presentation information leaves the native renderer. Never copy a
// sampled value into a caption. A refresh must resolve the field again.
export function readingWidths(view: ChartObj, row: Record<string, unknown>) {
  return view.yAxis.map(field => {
    const value = row?.[field.dataeaseName]
    if (value == null || !Number.isFinite(Number(value))) return ''
    const cfg = field.formatterCfg
    const scaled =
      ((Number(value) * (cfg.sourceUnit || 1)) / (cfg.unit || 1)) *
      (cfg.type === 'percent' ? 100 : 1)
    return String(Number(scaled.toPrecision(12))).replace(/\d/g, '8')
  })
}

export function templateValue(axis: Axis, label: string) {
  const cfg = axis.formatterCfg
  const unit = authoringUnit(cfg)
  if (cfg.type === 'percent') return { label, unit: '' }
  if (cfg.unit > 1) {
    cfg.sourceUnit = (cfg.sourceUnit || 1) / cfg.unit
    cfg.unit = 1
  }
  cfg.suffix = ''
  cfg.thousandSeparator = false
  if (cfg.type === 'value' && !cfg.sourceUnit) {
    cfg.type = 'auto'
    cfg.decimalCount = 0
  }
  return { label, unit }
}

function display(axis: Axis, width: number, digitWidth: number, sample: string, unit: string) {
  const cfg = axis.formatterCfg
  const token = '[' + axis.name + ']'
  if (!sample || !/^-?8+(\.8+)?$/.test(sample)) return { token, unit, sample }
  const [integer, fraction = ''] = sample.split('.')
  let whole = integer
  let precision = fraction.length
  const capacity = Math.max(3, Math.floor((width - 1) / digitWidth))
  if (
    integer.replace('-', '').length >= 5 &&
    (unit === '亿元' ? integer.length : sample.length) > capacity &&
    /^(?:亿元|万?(?:元|人|户|吨|件|次|笔|个|座|标箱|人次))$/.test(unit)
  ) {
    cfg.sourceUnit = (cfg.sourceUnit || 1) / 10000
    unit = unit.startsWith('万') ? '亿' + unit.slice(1) : '万' + unit
    whole = integer.slice(0, -4)
    precision += 4
  }
  const count = Math.min(precision, Math.max(0, capacity - whole.length - 1), 2)
  if (precision > count || cfg.type === 'percent' || cfg.sourceUnit) {
    if (cfg.type !== 'percent') cfg.type = 'value'
    cfg.decimalCount = count
  }
  const digits = whole + (count ? '.' + '8'.repeat(count) : '')
  return { token, unit, sample: digits + (cfg.type === 'percent' ? '%' : '') }
}

export function templateText(
  layer: TemplateLayer,
  native: TemplateComposition,
  view: ChartObj,
  width: number,
  estimates?: string[]
) {
  const values = view.yAxis.map((axis, i) => {
    const { unit, label } = templateValue(
      axis,
      readingLabel(native, layer, view.yAxis.length === 1 ? view.title : axis.name)
    )
    const digitWidth = layer.text?.digitWidths?.[i] || (layer.font || 16) * 0.6
    const shown = display(axis, width, digitWidth, estimates?.[i], unit)
    return { label, ...shown }
  })
  return renderTemplateText(layer.source.propValue?.textValue || '', view.title, values, width)
}

// A template review may change a binding's display or its wording. Geometry,
// typography, chart settings and the approved filters are outside its remit.
export function fitTemplateReadings<T extends NativeCanvasSnapshot>(
  page: T,
  native: TemplateComposition,
  readings: ChartReading[]
) {
  const digits = new Map(
    readings.filter(r => r.templateWidths?.length).map(r => [r.id, r.templateWidths])
  )
  if (!digits.size) return
  const draft = cloneDeep(page)
  let changed = false
  const visit = (c: Component) => {
    if (c.component === 'Group') return c.propValue.forEach(visit)
    if (c.component === 'DeTabs')
      return c.propValue.forEach(tab => tab.componentData.forEach(visit))
    const entry = native.readouts?.get(c.id)
    const estimates = digits.get(c.id)
    if (!entry || !estimates) return
    const layer = native.layers.find(l => l.index === entry.index)
    const view = draft.canvasViewInfo[c.id]
    if (!layer || view?.type !== 'rich-text') return
    view.yAxis.forEach((field, i) => {
      field.formatterCfg = cloneDeep(entry.formats[i])
    })
    const text = templateText(layer, native, view, entry.width, estimates)
    changed ||=
      text !== c.propValue.textValue || !isEqual(view.yAxis, page.canvasViewInfo[c.id].yAxis)
    c.propValue.textValue = text
  }
  draft.componentData.forEach(visit)
  if (changed) return draft
}
