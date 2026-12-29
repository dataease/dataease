import { useI18n } from '@/hooks/web/useI18n'
import { sanitizeRichTextHtml } from '@/custom-component/rich-text/richTextHtml'
import type { ScreenPanel, ScreenReport, ScreenValue } from '@/api/visualization/authoringTypes'

interface Ink {
  dark: boolean
  accent?: string
  scale: number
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
  if (/^#[0-9a-f]{6}$/i.test(ink.accent || '')) root.style.color = ink.accent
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
  } else {
    if (badge) {
      const mark = node('badge', badge)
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
    if (period) root.append(node('stamp', period))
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
    unit:
      axis.summary !== 'count' && axis.summary !== 'count_distinct' && match
        ? match[1].replaceAll('％', '%')
        : ''
  }
}

export function hasMiniDetails(values: ScreenValue[]) {
  return values.slice(3, 5).some(item => item.detail != null)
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
  const fields = view.yAxis
  const captions = (v: ScreenValue) => v.label || source(fields[v.index]).title
  const quantity = (index: number, cls: string, digits?: number) => {
    const field = fields[index]
    const { unit } = source(field)
    const format = field.formatterCfg
    Object.assign(format, {
      type: 'auto',
      decimalCount: digits ?? 0,
      thousandSeparator: true
    })
    const variable = node('number', undefined, 'span')
    variable.classList.add('mceNonEditable')
    variable.contentEditable = 'false'
    variable.textContent = '[' + field.name + ']'
    const group = line(cls, variable)
    if (unit) group.append(node('unit', unit, 'span'))
    return group
  }
  const metric = (v: ScreenValue) => quantity(v.index, 'metric', v.digits)
  const change = (v: ScreenValue) => (v.change == null ? undefined : quantity(v.change, 'delta'))
  const detail = (v: ScreenValue) => (v.detail == null ? undefined : quantity(v.detail, 'detail'))
  const noteFor = (index: number, cls: string) => node(cls, source(fields[index]).title)
  const supplement = (v: ScreenValue) =>
    v.detail == null ? undefined : line('supplement', noteFor(v.detail, 'caption'), detail(v))
  const tile = (v: ScreenValue) =>
    line('tile', line('pair', metric(v), change(v)), node('label', captions(v)), supplement(v))
  if (kind === 'card') {
    const v = values[0]
    const code = [String(ordinal + 1).padStart(2, '0'), v.code || tag].filter(Boolean).join(' / ')
    const extra = line('extra', change(v))
    if (v.change != null) {
      const subtitle =
        note && note !== source(fields[v.index]).unit && note !== title ? note : undefined
      extra.append(subtitle ? node('caption', subtitle) : noteFor(v.change, 'caption'))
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
    root.append(line('key', node('label', v.label || title), node('code', code)), metric(v), extra)
  } else {
    // Preserve the heading when redundant long subtitles would compete for space.
    const caption = note && note !== title && note.length <= 12 ? node('note', note) : undefined
    const kicker = tag && tag !== title && tag.length <= 26 ? node('tag', tag) : undefined
    root.append(line('bar', node('title', title), kicker, caption))
    if (kind === 'feature' && values.length) {
      const main = values
        .slice(0, 3)
        .map(v =>
          line(
            'lead',
            line('pair', metric(v), change(v)),
            line(
              'meta',
              node('label', captions(v)),
              v.detail == null ? undefined : noteFor(v.detail, 'caption'),
              detail(v)
            )
          )
        )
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
    if (kind === 'ledger') {
      const count = values.length >= 6 ? values.length - 3 : values.length
      root.append(
        line(
          'entries',
          ...values
            .slice(0, count)
            .map(v =>
              line('entry', node('label', captions(v)), metric(v), supplement(v), change(v))
            )
        )
      )
      if (count < values.length) root.append(line('tail', ...values.slice(count).map(tile)))
    }
    if (kind === 'matrix') {
      const grid = line('grid', ...values.map(tile))
      grid.classList.add(
        'dr-cols-' + (values.length > 6 ? 4 : Math.min(3, Math.ceil(values.length / 2)))
      )
      root.append(grid)
    }
    if (kind === 'mix') {
      const lead = values[0]
      const list = values
        .slice(0, 3)
        .map(v =>
          line(
            'share',
            line('key', node('label', captions(v)), metric(v)),
            line('pair', detail(v), change(v))
          )
        )
      const ring = line(
        'ring',
        line('center', metric(lead), node('label', captions(lead))),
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
