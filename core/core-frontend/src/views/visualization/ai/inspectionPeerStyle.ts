import { useI18n } from '@/hooks/web/useI18n'
import {
  inspectionColorKey as colorKey,
  inspectionContrastColor,
  type StyleChoices as Choices,
  type InspectionStyleField as Field,
  type StyleKind as Kind
} from './inspectionStyleValue'
import { COLOR_CASES } from '@/views/chart/components/editor/util/chart'
import { inspectionChartStyles } from './inspectionChartStyle'
import chartViewManager from '@/views/chart/components/js/panel'
import { isAlphaColor, resolveAxisLineColor } from '@/views/chart/components/js/util'
import { inspectionComponentStyles } from './inspectionComponentStyle'
import type { AuthoringCanvasType } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import {
  inspectableComponents,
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
  let raw = expected === reference.key ? reference.raw : expected
  if (current.kind === 'color' && expected !== reference.key && expected.endsWith('ff')) {
    // Native renderers which apply their own opacity expect an opaque six-digit color.
    raw = expected.slice(0, 7)
  }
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
    else if (current.legend && reference.legend) {
      // A native legend may be centred along one axis only. Move its other axis
      // to the reference edge in the same preview, as the native selector does.
      const horizontal = path.at(-1) === 'hPosition'
      const other = horizontal ? 'vPosition' : 'hPosition'
      return {
        path,
        value: raw,
        alsoSet: { path: [...base, other], value: reference.legend[other] },
        details: [
          {
            label: t(horizontal ? 'chart.text_v_position' : 'chart.text_h_position'),
            before: t('chart.text_pos_' + current.legend[other]),
            after: t('chart.text_pos_' + reference.legend[other])
          }
        ]
      }
    }
  }
  if (current.tableColor && tableColorKey(raw, current.tableColor) !== expected) {
    if (current.tableColor.allowsExplicitAlpha) return { path, value: expected }
    // S2 text always gets its alpha from the shared table opacity. Make that
    // wider change explicit so the author can see it before choosing this fix.
    const alpha = expected === reference.key ? reference.tableColor.alpha : 100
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
      const key = tableColor ? tableColorKey(raw, tableColor) : comparable(raw, kind, choices)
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
        ...(path === 'customStyle.legend' &&
          (field === 'vPosition' || field === 'hPosition') && {
            legend: { hPosition: object.hPosition, vPosition: object.vPosition }
          }),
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

/** Only properties with the same native visual role vote together within one container. */
export function inspectPeerStyle(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  locations = inspectableComponents(canvas, type)
): PeerFinding[] {
  const { t } = useI18n()
  const properties = new Map<string, Sample[]>()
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
    for (const sample of styleSamples(canvas, type, location)) {
      const key = JSON.stringify([location.canvasId, sample.kind, sample.compareIn])
      const peers = properties.get(key)
      if (peers) peers.push(sample)
      else properties.set(key, [sample])
    }
  }

  const findings = new Map<InspectionLocation, PeerDifference[]>()
  for (const peers of properties.values()) {
    if (peers.length < 2) continue
    const values = new Map<string, Sample[]>()
    for (const peer of peers) {
      const matching = values.get(peer.key)
      if (matching) matching.push(peer)
      else values.set(peer.key, [peer])
    }
    if (values.size < 2) continue
    const ranked = [...values.values()].sort((a, b) => b.length - a.length)
    let reference = ranked[0]
    let expected = reference[0].key
    if (peers[0].kind === 'fontSize') {
      reference = ranked.find(group => Number(group[0].key) >= 12) || reference
      expected = String(Math.max(12, Number(reference[0].key)))
    } else if (peers[0].kind === 'color') {
      const surfaces = new Set(peers.map(peer => peer.backdrop).filter(Boolean))
      const visible = ranked.find(group =>
        peers.every(peer => !matchesBackdrop(peer, group[0].key))
      )
      if (visible) {
        reference = visible
        expected = reference[0].key
      } else {
        // Tooltip foreground and fill have a pair of editable native controls. Prefer
        // an actual readable pair, so selecting both corrections yields the same pair.
        const pairs = new Map<string, Sample[]>()
        if (peers.every(peer => peer.tooltipPartner))
          for (const peer of peers) {
            if (peer.key === peer.backdrop) continue
            const pair = peer.key + '|' + peer.backdrop
            if (!pairs.has(pair)) pairs.set(pair, [])
            pairs.get(pair)!.push(peer)
          }
        const pair = [...pairs.values()].sort((a, b) => b.length - a.length)[0]
        if (pair) {
          reference = pair
          expected = pair[0].key
        } else expected = inspectionContrastColor([...surfaces])
      }
    }
    const hasMajority = expected === reference[0].key && reference.length > peers.length / 2
    for (const group of ranked) {
      if (group[0].key === expected) continue
      const other = group === reference ? ranked[1] : reference
      for (const current of group) {
        const sameSurface = other.filter(sample => sample.backdrop === current.backdrop)
        const refs = sameSurface.length ? sameSurface : other
        const source = refs[0]
        const newStandard = expected !== source.key
        const difference: PeerDifference = {
          property: current.property,
          scope: current.scope,
          style: {
            role: current.compareIn,
            expected,
            ...(newStandard && { reference: source.key })
          },
          ...(current.kind === 'fontSize' && { fontSize: true }),
          label: current.labels.map(k => t(k)).join(' · '),
          before: displaySample(current, t),
          after: displaySample(source, t),
          ...(newStandard && {
            previewAfter: displayValue(expected, current.kind, t),
            ...(current.kind === 'color' && { previewColors: [expected] })
          }),
          ...((current.kind === 'color' || current.kind === 'palette') && {
            swatches: { before: current.key.split(', '), after: source.key.split(', ') }
          }),
          referenceIds: refs.map(sample => String(sample.location.item.id)),
          ...peerStyleRepair(current, source, expected, t),
          ...((!hasMajority || refs.length < 2 || !sameSurface.length) && { comparisonOnly: true })
        }
        const differences = findings.get(current.location)
        if (differences) differences.push(difference)
        else findings.set(current.location, [difference])
      }
    }
  }
  return [...findings].map(([target, differences]) => ({ target, differences }))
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
    const { role, expected, reference } = peer.style
    return (
      samples(id).some(
        s =>
          s.property === peer.property &&
          s.compareIn === role &&
          s.key === expected &&
          (s.kind !== 'color' || !matchesBackdrop(s, s.key))
      ) &&
      peer.referenceIds.every(ref =>
        samples(ref).some(s => s.compareIn === role && (s.key === expected || s.key === reference))
      )
    )
  })
}
