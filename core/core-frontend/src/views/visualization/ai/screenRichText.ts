import { useI18n } from '@/hooks/web/useI18n'
import { compactReportUnit, sourceUnit } from './authoringChartOptions'
import { sanitizeRichTextHtml } from '@/custom-component/rich-text/richTextHtml'
import type { ScreenPanel, ScreenReport, ScreenValue } from '@/api/visualization/authoringTypes'

import type { ReportPalette } from './creationAppearance'

interface Ink {
  dark: boolean
  tones?: ReportPalette
  accent?: string
  scale: number
  width?: number
  summary?: boolean
  spacious?: boolean
  sharedSnapshot?: boolean
  unitHints?: ReadonlyMap<string, string>
  centered?: boolean
  focal?: boolean
}

// Only the renderer controls elements and classes. Model text can never introduce
// markup, CSS or another field reference, including via the resource name.
function node(cls: string, text?: string, tag: 'div' | 'span' = 'div') {
  const element = document.createElement(tag)
  element.className = 'dr-' + cls
  if (text) element.textContent = text.replaceAll('[', '［').replaceAll(']', '］')
  return element
}

function line(cls: string, ...children: (HTMLElement | undefined)[]) {
  const element = node(cls)
  for (const child of children) if (child) element.append(child)
  return element
}

function block(kind: string, ink: Ink) {
  const root = node(kind)
  root.classList.add('de-report')
  if (!ink.dark) root.classList.add('dr-light')
  if (ink.tones) {
    root.classList.add('dr-toned')
    if (kind !== 'head' && kind !== 'foot') {
      root.style.backgroundColor = ink.tones.surface
      root.style.borderColor = ink.tones.grid
    }
  }
  const accent = ink.tones?.metric ?? ink.accent
  if (accent && /^#[0-9a-f]{6}$/i.test(accent)) root.style.color = accent
  root.style.fontSize = Math.round(1400 * ink.scale) / 100 + 'px'
  return root
}

export function reportMasthead(name: string, report: ScreenReport, ink: Ink, foot = false) {
  const { badge, kicker, period, source } = report
  const root = block(foot ? 'foot' : 'head', ink)
  const heading =
    period && name.length > period.length && (name.startsWith(period) || name.endsWith(period))
      ? name.replace(period, '').trim()
      : name
  if (foot) {
    root.append(
      node('source', source),
      node(
        'folio',
        [heading, period && !heading.includes(period) ? period : undefined]
          .filter(Boolean)
          .join('  ·  ')
      )
    )
  } else if (ink.centered) {
    // The original period stays in the headline and the source in the footer.
    root.classList.add('dr-centered')
    root.append(
      line(
        'headline',
        node('name', heading),
        period && !heading.includes(period) ? node('period', period) : undefined
      )
    )
  } else {
    if (badge) {
      const mark = node('badge', badge)
      if (ink.tones) {
        mark.style.backgroundColor = ink.tones.metric
        mark.style.color = ink.tones.page
      }
      const length = Array.from(badge).length
      if (length > 1) mark.classList.add(length === 2 ? 'dr-double' : 'dr-triple')
      root.append(mark)
    }
    const caption = line('mast')
    if (kicker) caption.append(node('kicker', kicker))
    caption.append(
      line(
        'headline',
        node('name', heading),
        period && !heading.includes(period) ? node('period', period) : undefined
      )
    )
    root.append(caption)
    if (source) root.append(node('source', source))
    else if (ink.sharedSnapshot) root.append(node('source', useI18n('ai_authoring').t('latest')))
    if (source && period && /^\d{4}$/.test(period)) root.append(node('stamp', period))
  }
  return sanitizeRichTextHtml(root.outerHTML)
}

// Keep the unit separate from the numeric text run so it can be typeset
// independently. Parenthesized source units already describe the stored number.
function source(axis: Axis) {
  const name = axis.name || ''
  const match = /[（(]([^()（）]{1,12})[）)]\s*$/.exec(name)
  return {
    title: match ? name.slice(0, match.index).trimEnd() : name,
    unit: axis.summary !== 'count' && axis.summary !== 'count_distinct' ? sourceUnit(axis) : ''
  }
}

export function hasMiniDetails(values: ScreenValue[]) {
  return values.slice(3, 5).some(item => item.detail != null)
}

// Match the native report header's padding, cap and tracking in em. Measure
// the actual glyphs before committing the rich text, so both the isolated
// preview and the applied page keep the same fitting labels.
function panelHeading(
  title: string,
  tag: string | undefined,
  note: string | undefined,
  ink: Ink,
  reportYear = false
) {
  const context = document.createElement('canvas').getContext('2d')
  const label = node('title', title)
  const em = 14 * ink.scale
  const room = ink.width && em > 0 ? (ink.width - 2) / em - 2.86 : Infinity
  const width = (text: string, scale: number, tracking: number, upper = false) => {
    const content = upper ? text.toUpperCase() : text
    if (!context) return Array.from(content).length * scale
    context.font = upper
      ? '700 100px "DIN Alternate","Roboto Condensed","Helvetica Neue",Arial,sans-serif'
      : (scale > 1 ? '700' : '400') + ' 100px "PingFang SC","Microsoft YaHei",sans-serif'
    return (
      (context.measureText(content).width / 100 + Array.from(content).length * tracking) * scale
    )
  }
  const measured = width(title, 1.39, 0.035)
  const titleRoom = room * 0.71
  if (measured > titleRoom) {
    label.style.fontSize = Math.max(1, (1.39 * titleRoom) / measured).toFixed(2) + 'em'
  }
  // Leave room for the leading stripe, gaps and subpixel rounding. Keep
  // the contextual note ahead of optional decorative lettering.
  let free = room - Math.min(measured, titleRoom) - 1.5
  let caption: HTMLElement | undefined
  if (note && note !== title && (reportYear || note.length <= 12)) {
    // Reserve the resolved year even before the data query returns.
    const size = width(reportYear ? '2000 · ' + note : note, 0.81, 0) + 1.65
    if (size <= room * 0.39 && size + 0.78 <= free) {
      caption = node('note', note)
      if (reportYear) caption.classList.add('dr-report-year')
      free -= size + 0.78
    }
  }
  const kicker =
    tag && tag !== title && tag.length <= 26 && width(tag, 0.74, 0.16, true) + 0.78 <= free
      ? node('tag', tag)
      : undefined
  return line('bar', label, kicker, caption)
}

export function reportPanel(
  panel: ScreenPanel,
  title: string,
  view: ChartObj,
  ink: Ink,
  ordinal: number
) {
  const { kind, tag, note, values } = panel
  const root = block(kind, ink)
  if (kind !== 'plot') root.classList.add('dr-readable')
  if (kind === 'card' && ink.focal) root.classList.add('dr-focal')
  const fields = view.yAxis
  const filters = (
    view.customFilter as {
      items?: { latestCompleteYear?: unknown; latestSnapshotDate?: unknown }[]
    }
  )?.items
  const annual = filters?.some(item => item.latestCompleteYear)
  const snapshot = filters?.some(item => item.latestSnapshotDate)
  const captions = (v: ScreenValue, fallback?: string) => {
    const { title: name, unit } = source(fields[v.index])
    const label = v.label || fallback || name
    if (unit && label === fields[v.index].name) return name
    // An abbreviated rate can read as an amount. Keep the source qualifier
    // for a standalone percentage, without expanding a labelled donut slice.
    if (unit === '%' && v.change == null && v.detail == null && name.startsWith(label)) return name
    // Preserve a quantity qualifier when the only difference between the
    // short caption and the bound field is that qualifier.
    if (
      name.startsWith(label) &&
      ['约', '約', '以上', '以下', '左右', '以内', '以內', '余', '餘'].includes(
        name.slice(label.length)
      )
    )
      return name
    return label
  }
  const quantity = (index: number, cls: string, digits?: number) => {
    const field = fields[index]
    const { unit } = source(field)
    const hint = ink.unitHints?.get(view.tableId + ':' + field.id)
    const label = compactReportUnit(unit, hint)
    const format = field.formatterCfg
    // Use standard symbols on dense report cards. Keep the native scale
    // and the fallback unit next to an unformatted field in sync.
    if (format.suffix) format.suffix = compactReportUnit(format.suffix)
    // Keep the same native scale as an ordinary chart. Fractional rates
    // need the percent formatter. Values already in points only need a suffix.
    // Computed averages can have many more digits than their source.
    // Keep unrounded source values for the other automatic formats.
    const average = field.summary === 'avg'
    const formatted =
      format.type === 'percent' || (format.type === 'value' && (format.suffix || format.unit > 1))
    const displayDecimals = format.decimalCount ?? 2
    Object.assign(format, {
      type: formatted ? format.type : average ? 'value' : 'auto',
      decimalCount: digits ?? (formatted ? displayDecimals : average ? 2 : 0),
      thousandSeparator: true
    })
    if (format.type === 'value' && !format.suffix && format.unit === 1 && unit !== label) {
      format.suffix = label
    }
    const variable = node('number', undefined, 'span')
    variable.classList.add('mceNonEditable')
    variable.contentEditable = 'false'
    variable.textContent = '[' + field.name + ']'
    const group = line(cls, variable)
    if (label) group.append(node('unit', label, 'span'))
    return group
  }
  const metric = (v: ScreenValue) => quantity(v.index, 'metric', v.digits)
  const change = (v: ScreenValue) => (v.change == null ? undefined : quantity(v.change, 'delta'))
  const detail = (v: ScreenValue) => (v.detail == null ? undefined : quantity(v.detail, 'detail'))
  const noteFor = (index: number, cls: string) => node(cls, source(fields[index]).title)
  const supplement = (v: ScreenValue) =>
    v.detail == null ? undefined : line('supplement', noteFor(v.detail, 'caption'), detail(v))
  // Percentages of different subjects are peer values, never an
  // unlabelled signed delta of one another. Preserve every native token.
  const separateRates = (v: ScreenValue) => {
    const indices = [v.index, v.change, v.detail].filter((i): i is number => i != null)
    if (
      indices.length < 2 ||
      v.change == null ||
      !indices.every(i => source(fields[i]).unit === '%')
    )
      return
    return line(
      'rates',
      ...indices.map(i => line('pair', noteFor(i, 'label'), quantity(i, 'metric')))
    )
  }
  const tile = (v: ScreenValue) => {
    const rates = separateRates(v)
    return rates
      ? line('tile', rates)
      : line('tile', line('pair', metric(v), change(v)), node('label', captions(v)), supplement(v))
  }
  if (kind === 'card') {
    const v = values[0]
    const code = [String(ordinal + 1).padStart(2, '0'), v.code || tag].filter(Boolean).join(' / ')
    const extra = line('extra', change(v))
    if (v.change != null) {
      const subtitle =
        note && note !== source(fields[v.index]).unit && note !== title ? note : undefined
      extra.append(subtitle ? node('caption', subtitle) : noteFor(v.change, 'caption'))
    } else if (v.detail == null && annual) {
      extra.append(node('report-year', useI18n('ai_authoring').t('analysis.reportYear')))
    } else if (v.detail == null && snapshot) {
      if (!ink.sharedSnapshot) extra.append(node('caption', useI18n('ai_authoring').t('latest')))
    } else if (v.detail == null) {
      // Don't let a decorative note imply that an unfiltered total was filtered.
      const field = fields[v.index]
      const summary = ['sum', 'avg', 'min', 'max', 'count', 'count_distinct'].includes(
        field.summary
      )
        ? field.summary
        : 'calculated'
      extra.append(
        node('caption', [source(field).title, useI18n('ai_authoring').t(summary)].join(' · '))
      )
    }
    if (v.detail != null) extra.append(noteFor(v.detail, 'caption'), detail(v))
    root.append(line('key', node('label', captions(v, title)), node('code', code)), metric(v))
    if (extra.hasChildNodes()) root.append(extra)
  } else {
    if (ink.summary) root.classList.add('dr-summary')
    const heading = ink.summary ? { ...ink, width: (ink.width ?? 0) * 0.34 } : ink
    // A rolling snapshot describes this bound panel, not the rest of
    // the page. Do not display a static model-supplied period beside it.
    const caption = annual
      ? useI18n('ai_authoring').t('analysis.reportYear')
      : snapshot
      ? useI18n('ai_authoring').t('latest')
      : note
    root.append(panelHeading(title, tag, caption, heading, annual))
    if (kind === 'feature' && values.length) {
      const main = values.slice(0, 3).map(v => {
        const rates = separateRates(v)
        return rates
          ? line('lead', rates)
          : line(
              'lead',
              line('pair', metric(v), change(v)),
              line(
                'meta',
                node('label', captions(v)),
                v.detail == null ? undefined : noteFor(v.detail, 'caption'),
                detail(v)
              )
            )
      })
      root.append(line('leads', ...main))
      if (values.length > 3)
        root.append(
          line(
            'rail',
            ...values
              .slice(3)
              .map(v =>
                line('stat', node('label', captions(v)), metric(v), change(v), supplement(v))
              )
          )
        )
    }
    if (ink.spacious && (kind === 'ledger' || kind === 'matrix')) root.classList.add('dr-spacious')
    if (kind === 'ledger') {
      const count = values.length >= 6 ? values.length - 3 : values.length
      root.append(
        line(
          'entries',
          ...values
            .slice(0, count)
            .map(
              v =>
                separateRates(v) ??
                line('entry', node('label', captions(v)), metric(v), supplement(v), change(v))
            )
        )
      )
      if (count < values.length) root.append(line('tail', ...values.slice(count).map(tile)))
    }
    if (kind === 'matrix') {
      const grid = line('grid', ...values.map(tile))
      grid.classList.add(
        'dr-cols-' +
          (ink.spacious ? 1 : values.length > 6 ? 4 : Math.min(3, Math.ceil(values.length / 2)))
      )
      root.append(grid)
    }
    if (kind === 'mix') {
      const lead = values[0]
      const list = values
        .slice(0, 3)
        .map(v =>
          line(
            panel.linkedLegend ? 'share' : 'independent',
            line('key', node('label', panel.linkedLegend ? v.label : captions(v)), metric(v)),
            line('pair', detail(v), change(v))
          )
        )
      if (panel.linkedLegend && ink.tones)
        list.forEach((item, i) => (item.style.borderLeftColor = ink.tones.colors[i]))
      const ring = line(
        'ring',
        panel.linkedLegend
          ? line('center', metric(lead), node('label', lead.label))
          : line('center'),
        line('shares', ...list)
      )
      root.append(ring)
      if (values.length > 3) {
        const minis = line(
          'minis',
          ...values
            .slice(3, 5)
            .map(v =>
              line(
                'tile',
                line('key', node('label', captions(v)), change(v)),
                metric(v),
                supplement(v)
              )
            )
        )
        if (hasMiniDetails(values)) minis.classList.add('dr-expanded')
        root.append(minis)
      }
      if (values.length > 5)
        root.append(
          line(
            'facts',
            ...values
              .slice(5)
              .map(v =>
                line(
                  'fact',
                  node('label', captions(v)),
                  metric(v),
                  v.detail == null ? undefined : noteFor(v.detail, 'caption'),
                  detail(v),
                  change(v)
                )
              )
          )
        )
    }
  }
  return sanitizeRichTextHtml(root.outerHTML)
}
