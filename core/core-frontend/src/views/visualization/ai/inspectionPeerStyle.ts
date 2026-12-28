import { get, set } from 'lodash-es'
import { useI18n } from '@/hooks/web/useI18n'
import {
  inspectionColorKey as colorKey,
  type StyleChoices as Choices,
  type InspectionStyleField as Field,
  type StyleKind as Kind
} from './inspectionStyleValue'
import { COLOR_CASES } from '@/views/chart/components/editor/util/chart'
import { inspectionChartStyles } from './inspectionChartStyle'
import chartViewManager from '@/views/chart/components/js/panel'
import { isAlphaColor, resolveAxisLineColor } from '@/views/chart/components/js/util'
import { inspectionComponentStyles } from './inspectionComponentStyle'
import type {
  AuthoringCanvasType,
  AuthoringStylePeerGroup
} from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import {
  inspectableComponents,
  inspectionWrites,
  type InspectionLocation,
  type PeerDifference,
  type PeerFinding
} from './inspectionPeers'

function comparable(raw: unknown, kind: Kind, choices?: Choices) {
  if (kind === 'palette') {
    if (!Array.isArray(raw) || !raw.length) return
    const colors = raw.map(colorKey)
    if (colors.every(Boolean)) return colors.join(', ')
    return
  }
  if (kind === 'switch') return typeof raw === 'boolean' ? String(raw) : undefined
  if (typeof raw !== 'number' && typeof raw !== 'string') return
  if (kind === 'choice')
    return choices && Object.hasOwn(choices, String(raw)) ? choices[String(raw)] : undefined
  const text = String(raw).trim()
  if (!text) return
  switch (kind) {
    case 'opacity': {
      const opacity = Number(text)
      return opacity > 0 && opacity <= 1 ? String(opacity) : undefined
    }
    case 'angle': {
      const angle = Number(text)
      return Number.isFinite(angle) && Math.abs(angle) <= 180 ? String(angle) : undefined
    }
    case 'fontSize':
    case 'size':
    case 'spacing':
    case 'percent': {
      const n = Number(text)
      const min = kind === 'size' || kind === 'fontSize' ? 1 : 0
      const max = kind === 'percent' ? 100 : 200
      return Number.isFinite(n) && n >= min && n <= max ? String(n) : undefined
    }
    case 'color':
      return colorKey(text)
    case 'align':
      return ['left', 'center', 'right'].includes(text) ? text : undefined
    case 'line':
      return ['solid', 'dashed', 'dotted'].includes(text) ? text : undefined
    case 'font':
      return text.length <= 120 && !/[<>\n\r]/.test(text) ? text : undefined
  }
}

type TableColor = { alpha: number; allowsExplicitAlpha: boolean }

// The native S2 theme uses the table opacity for text and plain fills.
// Background and border controls can also supply their own opacity.
function tableColorKey(raw: unknown, style: TableColor) {
  const color = colorKey(raw)
  if (!color || typeof raw !== 'string') return
  if (isAlphaColor(raw)) return style.allowsExplicitAlpha ? color : undefined
  const alpha = Math.round((style.alpha / 100) * 255)
  return alpha > 0 && alpha <= 255
    ? color.slice(0, 7) + alpha.toString(16).padStart(2, '0')
    : undefined
}

function displayValue(value: string, kind: Kind, t: ReturnType<typeof useI18n>['t']): string {
  switch (kind) {
    case 'palette':
      return value
        .split(', ')
        .map(color => displayValue(color, 'color', t))
        .join(' · ')
    case 'angle':
      return value + '°'
    case 'switch':
      return t(value === 'true' ? 'chart.open' : 'chart.close')
    case 'align':
      return t('chart.text_pos_' + value)
    case 'line':
      return t('visualization.border_style_' + value)
    case 'fontSize':
    case 'size':
    case 'spacing':
      return value + ' px'
    case 'percent':
      return value + '%'
    case 'opacity':
      return Number((Number(value) * 100).toFixed(2)) + '%'
    case 'color':
      return value.endsWith('ff') ? value.slice(0, 7) : value
    default:
      return value
  }
}

interface Sample {
  location: InspectionLocation
  scope: PeerDifference['scope']
  path: string[]
  property: string
  compareIn: string
  labels: string[]
  kind: Kind
  key: string
  raw: string | number | boolean
  choices?: Choices
  backdrop?: string
  backdropSharesAlpha?: boolean
  tooltipPartner?: { field: string; label: string; raw: string }
  tableColor?: TableColor
  palette?: { colors: string[]; scheme: string }
  legend?: { hPosition: string; vPosition: string }
  axisColor?: {
    mode: 'theme' | 'custom'
    storedKey?: string
    themeKey?: string
  }
}

function displaySample(sample: Sample, t: ReturnType<typeof useI18n>['t']) {
  if (sample.legend)
    return [sample.legend.hPosition, sample.legend.vPosition]
      .map(position => t('chart.text_pos_' + position))
      .join(' · ')
  return sample.choices ? t(sample.key) : displayValue(sample.key, sample.kind, t)
}

function matchesBackdrop(sample: Sample, key: string) {
  // Applying an S2 text color may also change table opacity. A plain background
  // inherits that new alpha too, even when it looked different before the repair.
  return sample.backdropSharesAlpha
    ? sample.backdrop?.slice(0, 7) === key.slice(0, 7)
    : sample.backdrop === key
}

function peerStyleRepair(
  current: Sample,
  reference: Sample,
  expected: string,
  t: ReturnType<typeof useI18n>['t']
): Pick<PeerDifference, 'path' | 'value' | 'alsoSet' | 'details'> {
  const path = current.path
  const base = path.slice(0, -1)
  if (current.palette && reference.palette) {
    const patch = { path, value: [...reference.palette.colors] }
    if (current.palette.scheme === reference.palette.scheme) return patch
    const schemeName = (scheme: string) => COLOR_CASES.find(v => v.value === scheme)?.name || scheme
    return {
      ...patch,
      alsoSet: { path: [...base, 'colorScheme'], value: reference.palette.scheme },
      details: [
        {
          label: t('chart.color_case'),
          before: schemeName(current.palette.scheme),
          after: schemeName(reference.palette.scheme)
        }
      ]
    }
  }
  if (current.legend && reference.legend) {
    return {
      path,
      value: reference.legend.hPosition,
      ...(current.legend.vPosition !== reference.legend.vPosition && {
        alsoSet: { path: [...base, 'vPosition'], value: reference.legend.vPosition }
      })
    }
  }
  let raw = reference.raw
  if (
    current.tooltipPartner &&
    reference.tooltipPartner &&
    current.backdrop === expected &&
    reference.backdrop &&
    reference.backdrop !== expected
  ) {
    return {
      path,
      value: raw,
      alsoSet: {
        path: [...base, current.tooltipPartner.field],
        value: reference.tooltipPartner.raw
      },
      details: [
        {
          label: t(current.tooltipPartner.label),
          before: displayValue(current.backdrop, 'color', t),
          after: displayValue(reference.backdrop, 'color', t),
          swatches: { before: [current.backdrop], after: [reference.backdrop] }
        }
      ]
    }
  }
  if (current.choices && current.choices[String(raw)] !== expected) {
    const match = Object.keys(current.choices).find(value => current.choices[value] === expected)
    if (match !== undefined) raw = match
  }
  if (current.tableColor && tableColorKey(raw, current.tableColor) !== expected) {
    if (current.tableColor.allowsExplicitAlpha) return { path, value: expected }
    // S2 text always gets its alpha from the shared table opacity. Make that
    // wider change explicit so the author can see it before choosing this fix.
    const alpha = reference.tableColor.alpha
    return {
      path,
      value: expected.slice(0, 7),
      alsoSet: { path: ['customAttr', 'basicStyle', 'alpha'], value: alpha },
      details: [
        { label: t('chart.not_alpha'), before: current.tableColor.alpha + '%', after: alpha + '%' }
      ]
    }
  }
  // The same visual setting can have different native encodings, including numeric strings.
  const value =
    typeof current.raw === 'number' && raw !== '' && Number.isFinite(Number(raw))
      ? Number(raw)
      : typeof current.raw === 'string'
      ? String(raw)
      : raw
  const patch = { path, value }
  if (!current.axisColor || !reference.axisColor) return patch
  const modePath = [...current.path.slice(0, -2), 'colorMode']
  if (reference.axisColor.mode === 'theme' && current.axisColor.themeKey === expected)
    return { path: modePath, value: 'theme' }
  if (current.axisColor.mode === 'theme') {
    if (current.axisColor.storedKey === expected) return { path: modePath, value: 'custom' }
    return { ...patch, alsoSet: { path: modePath, value: 'custom' } }
  }
  return patch
}

function styleSamples(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  location: InspectionLocation
) {
  const { item } = location
  const view = canvas.canvasViewInfo[item.id]
  const samples: Sample[] = []
  if (
    item.isShow === false ||
    item.category === 'hidden' ||
    item.style?.opacity === 0 ||
    (type === 'dashboard' && item.dashboardHidden) ||
    item.isPlugin ||
    view?.configError ||
    view?.isPlugin ||
    view?.plugin?.isPlugin
  )
    return samples
  const chart = item.component === 'UserView' && item.innerType !== 'VQuery'
  const definition =
    chart && view ? chartViewManager.getChartView(view.render, view.type) : undefined
  if (chart && !definition) return samples
  const background = item.commonBackground
  const surface = background?.backgroundImageEnable
    ? 'image-' + item.id
    : (background?.backgroundColorSelect && colorKey(String(background.backgroundColor))) ||
      'canvas'
  const tableColorOptions = (name: string): TableColor => ({
    alpha: Number(view?.customAttr?.basicStyle?.alpha ?? 100),
    allowsExplicitAlpha: !name.endsWith('FontColor')
  })

  function add(
    scope: Sample['scope'],
    path: string,
    label: string,
    fields: Field[],
    selector?: EditorProperty,
    sameType = false,
    axisColor?: { axis: ChartAxisStyle; value: string }
  ) {
    if (selector && !definition?.properties.includes(selector)) return
    const root = scope === 'view' ? view : item
    const parts = path.split('.')
    const object = parts.reduce((node, part) => node?.[part], root)
    if (!object) return
    for (const [field, fieldLabel, kind, registeredKey, comparisonKey, choices] of fields) {
      // These two editor panels expose all wrapper controls directly from the parent selector.
      if (
        selector &&
        selector !== 'background-overall-component' &&
        selector !== 'border-style' &&
        !definition.propertyInner[selector]?.includes(registeredKey || field)
      )
        continue
      const raw = axisColor ? axisColor.value : object[field]
      const tableColor =
        kind === 'color' &&
        (path === 'customAttr.tableHeader' ||
          path === 'customAttr.tableCell' ||
          field === 'tableBorderColor')
          ? tableColorOptions(field)
          : undefined
      const legend = kind === 'legendPosition' ? view?.customStyle?.legend : undefined
      const key = legend
        ? legend.hPosition + '/' + legend.vPosition
        : tableColor
        ? tableColorKey(raw, tableColor)
        : comparable(raw, kind, choices)
      if (key === undefined) continue
      const property = [scope, ...parts, field].join('.')
      let compareIn = comparisonKey || property
      if (sameType) compareIn += '|' + (view?.type || item.innerType || item.component)
      // Foregrounds on different surfaces can legitimately differ. Still show the comparison,
      // and identify safe reference colors on the target's own surface if available.
      let backdrop: string | undefined
      let backdropSharesAlpha = false
      let tooltipPartner: Sample['tooltipPartner']
      if (kind === 'color' && path !== 'commonBackground') {
        backdrop = surface
        if (path === 'customStyle.text' && Number(view.customStyle.background?.alpha) > 0)
          backdrop = colorKey(view.customStyle.background.color) || surface
        else if (path === 'customAttr.tooltip') {
          const partner = field === 'backgroundColor' ? 'color' : 'backgroundColor'
          backdrop = colorKey(object[partner])
          if (backdrop && definition.propertyInner['tooltip-selector']?.includes(partner)) {
            tooltipPartner = {
              field: partner,
              raw: object[partner],
              label: partner === 'color' ? 'chart.text_color' : 'visualization.background_color'
            }
          }
        } else if (path === 'customAttr.tableHeader') {
          const paired = field.endsWith('BgColor')
            ? field.replace('BgColor', 'FontColor')
            : field.replace('FontColor', 'BgColor')
          backdrop = tableColorKey(object[paired], tableColorOptions(paired))
          backdropSharesAlpha = field.endsWith('FontColor') && !isAlphaColor(object[paired])
        } else if (path === 'customAttr.tableCell') {
          const paired = field === 'tableFontColor' ? 'tableItemBgColor' : 'tableFontColor'
          backdrop = tableColorKey(object[paired], tableColorOptions(paired))
          backdropSharesAlpha = field === 'tableFontColor' && !isAlphaColor(object[paired])
        } else if (field === 'labelColorBtn') backdrop = colorKey(object.btnColor)
      }
      samples.push({
        location,
        scope,
        path: [...parts, field],
        property,
        compareIn,
        labels: [label, fieldLabel],
        kind,
        key,
        raw: kind === 'palette' ? key : raw,
        ...(kind === 'palette' && {
          palette: { colors: raw as string[], scheme: object.colorScheme || 'default' }
        }),
        ...(legend && { legend: { hPosition: legend.hPosition, vPosition: legend.vPosition } }),
        choices,
        backdrop,
        backdropSharesAlpha,
        tooltipPartner,
        tableColor,
        ...(axisColor && {
          axisColor: {
            mode:
              axisColor.axis.axisLine.colorMode === 'theme'
                ? ('theme' as const)
                : ('custom' as const),
            storedKey: colorKey(String(axisColor.axis.axisLine.lineStyle.color)),
            themeKey: colorKey(
              resolveAxisLineColor(view.customAttr, {
                axisLine: { colorMode: 'theme' }
              })
            )
          }
        })
      })
    }
  }

  inspectionComponentStyles(canvas, type, location, chart, add)
  if (definition) inspectionChartStyles(item, view, definition, add)
  return samples
}

function majority<T>(samples: T[], key: (sample: T) => string, total = samples.length) {
  const buckets = new Map<string, T[]>()
  for (const sample of samples) {
    const value = key(sample)
    const group = buckets.get(value)
    if (group) group.push(sample)
    else buckets.set(value, [sample])
  }
  return [...buckets.values()].find(group => group.length > total / 2)
}

// A picture belongs to one metric. Only the surrounding typography is shared with its peers.
export function matchCardTypography(view: ChartObj, siblings: ChartObj[]) {
  if (view.type !== 'indicator') return
  const peers = siblings.filter(
    item => item?.type === 'indicator' && !item.senior?.threshold?.enable
  )
  if (peers.length < 2) return
  const typography = ['color', 'fontSize', 'isBolder', 'isItalic', 'fontFamily']
  const groups = {
    'customStyle.text': [...typography, 'hPosition'],
    'customAttr.indicator': [...typography, 'hPosition', 'suffixColor', 'suffixFontSize'],
    'customAttr.indicatorName': [...typography, 'show']
  }
  for (const [group, fields] of Object.entries(groups)) {
    for (const field of fields) {
      const path = group + '.' + field
      const current: unknown = get(view, path)
      if (!['boolean', 'string', 'number'].includes(typeof current)) continue
      const values = peers
        .map(source => get(source, path))
        .filter(value => typeof value === typeof current)
      const [common] = majority(values, String, peers.length) ?? []
      if (common === undefined || (field === 'show' && !common && !view.customStyle.text?.show))
        continue
      set(view, path, common)
    }
  }
}

/** Only properties with the same native visual role vote together within one container. */
export function inspectPeerStyle(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  locations = inspectableComponents(canvas, type),
  styleGroups: AuthoringStylePeerGroup[] = [],
  inserted?: ReadonlySet<string>,
  beforeRemoval?: NativeCanvasSnapshot
): PeerFinding[] {
  const { t } = useI18n()
  const properties = new Map<string, Map<string, Sample | null>>()
  const transparent = new Set<InspectionLocation['item']>()
  for (const location of locations) {
    const { item } = location
    if (
      transparent.has(location.parent) ||
      (item.style?.opacity != null && Number(item.style.opacity) === 0)
    ) {
      transparent.add(item)
      continue
    }
    const source = beforeRemoval && !canvas.canvasViewInfo[item.id] ? beforeRemoval : canvas
    for (const sample of styleSamples(source, type, location)) {
      const key = JSON.stringify([location.canvasId, sample.kind, sample.compareIn])
      if (!properties.has(key)) properties.set(key, new Map())
      const voters = properties.get(key)!
      const id = String(item.id)
      const previous = voters.get(id)
      if (previous === undefined) voters.set(id, sample)
      // A component with multiple independently editable controls for this role cannot
      // establish a single value. Repeated registrations of the same control still vote once.
      else if (previous && (previous.property !== sample.property || previous.key !== sample.key))
        voters.set(id, null)
    }
  }

  const findings = new Map<InspectionLocation, PeerDifference[]>()
  const cohorts = new Map(
    styleGroups.flatMap(group => group.members.map(id => [id, group] as const))
  )
  for (const voters of properties.values()) {
    const layer = [...voters.values()].filter((entry): entry is Sample => entry !== null)
    // Split only when the proposed cohort actually shares this property across at least three
    // distinct components. A partial grouping cannot suppress a check on the rest of the layer.
    const local = new Map<AuthoringStylePeerGroup, Sample[]>()
    for (const sample of layer) {
      const group = cohorts.get(String(sample.location.item.id))
      if (group) {
        if (!local.has(group)) local.set(group, [])
        local.get(group)!.push(sample)
      }
    }
    const grouped = new Set<Sample>()
    for (const [group, peers] of local) {
      if (peers.length < 3) continue
      peers.forEach(peer => grouped.add(peer))
      compare(peers, group.reason)
    }
    const ungrouped = layer.filter(peer => !grouped.has(peer))
    compare(ungrouped)
  }
  return [...findings].map(([target, differences]) => ({ target, differences }))

  function compare(peers: Sample[], groupReason?: string) {
    if (peers.length < 3) return
    // New defaults must not outvote the author's existing style in a multi-chart insertion.
    let voters = inserted
      ? peers.filter(peer => !inserted.has(String(peer.location.item.id)))
      : peers
    if (beforeRemoval) {
      // When replacing one of two matching charts, the surviving reference still
      // needs corroboration. Removed charts must never override the remaining set.
      const retained = voters.filter(peer => canvas.canvasViewInfo[peer.location.item.id])
      if (retained.length !== 1) voters = retained
      else if (majority(voters, sample => sample.key)?.[0].key !== retained[0].key) return
    }
    if (voters.length < 2) return
    const reference = majority(voters, sample => sample.key)
    if (!reference || reference.length === peers.length) return
    const expected = reference[0].key
    if (reference[0].kind === 'fontSize' && Number(expected) < 12) return
    const referenceIds = reference.map(sample => String(sample.location.item.id))
    for (const current of peers) {
      if (inserted && !inserted.has(String(current.location.item.id))) continue
      if (current.key === expected) continue
      let source = reference.find(sample => sample.backdrop === current.backdrop) || reference[0]
      if (current.kind === 'color' && matchesBackdrop(current, expected)) {
        if (!current.tooltipPartner) continue
        // Copy a second tooltip control only when the full readable pair also has a majority.
        const pair = majority(reference, sample => sample.backdrop || '', voters.length)
        if (!pair?.[0].backdrop || pair[0].backdrop === expected || !pair[0].tooltipPartner)
          continue
        source = pair[0]
      }
      if (current.choices && !Object.values(current.choices).includes(expected)) continue
      const difference: PeerDifference = {
        property: current.property,
        scope: current.scope,
        style: {
          role: current.compareIn,
          expected,
          sampleCount: voters.length,
          ...(groupReason && { groupReason })
        },
        ...(current.kind === 'fontSize' && { fontSize: true }),
        label: current.labels.map(k => t(k)).join(' · '),
        before: displaySample(current, t),
        after: displaySample(source, t),
        ...((current.kind === 'color' || current.kind === 'palette') && {
          swatches: { before: current.key.split(', '), after: expected.split(', ') }
        }),
        referenceIds,
        ...peerStyleRepair(current, source, expected, t)
      }
      const differences = findings.get(current.location)
      if (differences) differences.push(difference)
      else findings.set(current.location, [difference])
    }
  }
}

// Only seed presentation defaults on newly bound charts in the isolated proposal. Never
// copy fields, units, conditional colors or another chart's visibility and data settings.
export function inheritAddedChartStyles(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  inserted: ReadonlySet<string>,
  beforeRemoval?: NativeCanvasSnapshot
) {
  if (!inserted.size) return
  const locations = inspectableComponents(canvas, type).filter(l => l.item.component === 'UserView')
  if (beforeRemoval) {
    locations.push(
      ...inspectableComponents(beforeRemoval, type).filter(
        l => l.item.component === 'UserView' && !canvas.canvasViewInfo[l.item.id]
      )
    )
  }
  for (const { target, differences } of inspectPeerStyle(
    canvas,
    type,
    locations,
    [],
    inserted,
    beforeRemoval
  )) {
    if (target.locked) continue
    const view = canvas.canvasViewInfo[target.item.id]
    for (const peer of differences) {
      const [scope, group, control] = peer.path
      if (peer.scope !== 'view' || peer.manual || peer.comparisonOnly) continue
      const palette = scope === 'customAttr' && group === 'basicStyle' && control === 'colors'
      if (!palette && scope !== 'customStyle') continue
      const typography =
        (group === 'text' || group === 'legend') &&
        (peer.fontSize || control === 'color' || control === 'fontWeight')
      const axis =
        ['xAxis', 'yAxis', 'yAxisExt'].includes(group) &&
        ['axisLine', 'axisLabel', 'splitLine'].includes(control)
      if (!typography && !axis && !palette) continue
      for (const { path, value } of inspectionWrites(peer)) {
        if (typeof get(view, path) === typeof value) set(view, path, value)
      }
    }
  }
}

/** Confirm the selected controls are still visible and display the reference after all writes. */
export function selectedStylesMatch(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  locations: Map<string, InspectionLocation>,
  selected: { id?: string; peer?: PeerDifference }[]
) {
  const cache = new Map<string, Sample[]>()
  function samples(id: string) {
    const location = locations.get(id)
    if (!location) return []
    if (!cache.has(id)) cache.set(id, styleSamples(canvas, type, location))
    return cache.get(id)!
  }
  return selected.every(({ id, peer }) => {
    if (!peer?.style) return true
    const { role, expected } = peer.style
    return (
      samples(id).some(
        s =>
          s.property === peer.property &&
          s.compareIn === role &&
          s.key === expected &&
          (s.kind !== 'color' || !matchesBackdrop(s, s.key))
      ) &&
      peer.referenceIds.every(ref =>
        samples(ref).some(s => s.compareIn === role && s.key === expected)
      )
    )
  })
}
