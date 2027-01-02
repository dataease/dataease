import { parseRichTextHtml } from '@/custom-component/rich-text/richTextHtml'

interface BoundValue {
  label: string
  token: string
  unit: string
  sample?: string
}

interface Line {
  text: string
  parts: { node: Text; start: number; end: number }[]
  values: Slot[]
}

interface Slot {
  label: number
  start: number
  end: number
  unit: number
  stop: number
  index: number
}

// Date captions, rankings (TOP10) and 4G/5G headings have digits but no business reading.
function readings(text: string) {
  const masked = text.replace(
    /(?:19|20|21)\d{2}\s*(?:年\s*\d{1,2}\s*月(?:\s*\d{1,2}\s*日)?|[-/.]\d{1,2}[-/.]\d{1,2})/g,
    date => ' '.repeat(date.length)
  )
  return Array.from(masked.matchAll(/\[[^\]\n[]+\]|[+\-−]?\d+(?:,\d{3})*(?:\.\d+)?/g)).filter(m => {
    if (m[0].startsWith('[')) return true
    const before = text.slice(0, m.index)
    const after = text.slice(m.index + m[0].length)
    return (
      !/(?:[a-z]|top\s+)$/i.test(before) &&
      !/^[Gg](?:\/|$)/.test(after) &&
      !(/^(?:19|20|21)\d\d$/.test(m[0]) && /^\s*年/.test(after))
    )
  })
}

// A number can span several coloured runs, e.g. "1", ",", "700". Read positions
// in logical lines, never by serializing and replacing parts of the HTML string.
function layout(html: string) {
  const root = parseRichTextHtml(html)
  root.content.querySelectorAll('img').forEach(el => el.remove())
  root.content.querySelectorAll('a').forEach(el => el.removeAttribute('href'))
  root.content.querySelectorAll('[title]').forEach(el => el.removeAttribute('title'))
  const lines: Line[] = []
  let line: Line | undefined
  function visit(node: Node) {
    if (node.nodeType === Node.TEXT_NODE) {
      if (!line) {
        line = { text: '', parts: [], values: [] }
        lines.push(line)
      }
      const start = line.text.length
      line.text += node.textContent
      line.parts.push({ node: node as Text, start, end: line.text.length })
      return
    }
    const block = /^(P|DIV|BR|LI|H[1-6]|TD|TH|BLOCKQUOTE)$/.test(node.nodeName)
    if (block) line = undefined
    node.childNodes.forEach(visit)
    if (block) line = undefined
  }
  visit(root.content)
  let values = 0
  const labels: string[] = []
  const rows = lines.filter(l => l.text.trim())
  for (const row of rows) {
    const text = row.text
    const matches = readings(text)
    let cursor = 0
    for (const [i, m] of matches.entries()) {
      const start = m.index
      const end = start + m[0].length
      const next = matches[i + 1]?.index
      const tail = text.slice(end, next)
      const unit = end + tail.length - tail.trimStart().length
      let stop = unit + tail.trim().split(/[\s，,；;、|]/)[0].length
      if (next === stop && unit < stop) {
        // Adjacent fields may have no separator. A distinct unit run belongs
        // to this field, the remaining text introduces the next field.
        const part = row.parts.find(p => p.end > unit)
        if (part.end < stop) stop = part.end
        else if (text.slice(cursor, start).trim() && /\p{L}/u.test(tail)) stop = unit
      }
      row.values.push({ start, end, unit, stop, label: cursor, index: values++ })
      const label = text.slice(cursor, start).trim()
      if (label) labels.push(label)
      cursor = stop
    }
    if (!matches.length) labels.push(text.trim())
  }
  return { root, rows, text: rows.map(l => l.text.trim()).join(' '), labels, values }
}

export function templateTextParts(html: string) {
  const { text, labels, values, rows } = layout(html)
  const digitWidths = rows.flatMap(line =>
    line.values.map(slot => measure(at(line, slot.start), true)('8'))
  )
  return { text, labels, values, digitWidths }
}

function measure(node: Text, estimateDigit = false) {
  let size = 0,
    family = '',
    spacing = 0
  for (let el = node?.parentElement; el; el = el.parentElement) {
    size ||= parseFloat(el.style.fontSize)
    family ||= el.style.fontFamily
    spacing ||= parseFloat(el.style.letterSpacing)
  }
  size ||= 16
  const ctx = document.createElement('canvas').getContext('2d')
  if (ctx) ctx.font = size + 'px ' + (family || 'sans-serif')
  return (s: string) => {
    const count = Array.from(s).length
    const actual = ctx ? ctx.measureText(s).width : count * size
    // The display font may still be loading. Include its per-digit spacing
    // and leave room for a wider fallback numeral.
    const advance = estimateDigit ? Math.max(actual, count * size * 0.59) : actual
    return advance + count * (spacing || 0)
  }
}

// Only the validated field name may produce a native [field] reference.
function literal(text: string) {
  return (text || '').replaceAll('[', '［').replaceAll(']', '］').replace(/\s+/g, ' ').trim()
}

function shorten(s: string, size: (s: string) => number, width: number) {
  if (size(s) <= width) return s
  // A page title needs its identifying subject even on a short masthead.
  const subject = s.replace(/(?:数据)?(?:可视化)?(?:大屏|看板|仪表板)$/, '')
  if (subject.length >= 2 && subject !== s) {
    if (size(subject) <= width) return subject
    s = subject
  }
  // Remove redundant roll-up words before sacrificing the subject. Keep
  // per-capita and rate qualifiers attached to their metric.
  s = s.replace(/^全市(?=.{2})/, '').replace(/(.{2,})(?:总额|总量|合计|总计|数量)$/, '$1')
  if (size(s) <= width) return s
  const average = s.match(/([人户年月日]均).{2,}(.{2})$/)
  if (average && size(average[0]) <= width) return average[0]
  if (average && size(average[1] + average[2]) <= width && !/增速|增量|同比|环比/.test(s)) {
    return average[1] + average[2]
  }
  const compact = s
    .replace(/^(?:地区|国内)?生产总值/, 'GDP')
    .replace(/^第(.)产业/, '$1产')
    .replace(/^(?:货物)?进出口/, '外贸')
  if (compact !== s) {
    if (size(compact) <= width) return compact
    const subject = compact.match(/^(GDP|.产)/)?.[0]
    if (subject && size(subject) <= width) return subject
  }
  const words =
    typeof Intl.Segmenter === 'function'
      ? Array.from(
          new Intl.Segmenter(undefined, { granularity: 'word' }).segment(s),
          t => t.segment
        )
      : s.split(/(?=\s)/)
  while (words.length > 1) {
    words.shift()
    const candidate = words.join('').trim()
    if (candidate && !/^均/.test(candidate) && size(candidate) <= width) return candidate
  }
  const chars = Array.from(words[0] || s)
  while (chars.length > 1 && size(chars.join('')) > width) chars.pop()
  return chars.join('')
}

function at(line: Line, pos: number) {
  return line.parts.find(p => p.end > pos).node
}

function writeLabel(
  line: Line,
  from: number,
  to: number,
  caption: string,
  width: number,
  unit = ''
) {
  const region = line.text.slice(from, to)
  const prefix = region.match(/^[\s，,；;、|·•-]*/)[0]
  const start = from + prefix.length
  if (start >= to) return
  const size = measure(at(line, start))
  const value = literal(caption)
  // If a shared heading already names the subject, the unit alone is
  // clearer than a truncated two-character qualifier beside that unit.
  // Leading NBSPs in legacy templates are indentation. A new name and its
  // unit take precedence over indentation, never over the original font.
  const indent = !prefix.trim() && size(prefix + value + unit) > width ? '' : prefix
  const available = width - size(indent + unit)
  let label =
    unit && (value === '现值' || value === '增加值') && available < size(value)
      ? unit.trim()
      : shorten(value, size, available) + unit
  // Legacy two-character ribbons were authored with a narrower display
  // font. Preserve the two-character noun as one word on a fallback font.
  if (
    !unit &&
    /^\p{Script=Han}{2}$/u.test(region.trim()) &&
    label.length < 2 &&
    value.length >= 2
  ) {
    const noun =
      value.endsWith('进出口') || value.endsWith('进出口总额')
        ? '外贸'
        : value.replace(/(.{2,})(?:总数|数量|总额|合计)$/, '$1').slice(-2)
    if (/^\p{Script=Han}{2}$/u.test(noun) && size(noun) <= available * 1.14) {
      label = noun
      at(line, start).parentElement.style.whiteSpace = 'nowrap'
    }
  }
  const gap = region.slice(region.trimEnd().length)
  const spare = width - size(indent + label)
  if (indent) at(line, from).data += indent
  // Share a changed caption between its original coloured text runs.
  const end = to - gap.length
  const chars = Array.from(label)
  for (const part of line.parts) {
    if (part.end <= start || part.start >= end) continue
    const index = (offset: number) =>
      Math.round((chars.length * (Math.max(start, offset) - start)) / (end - start))
    part.node.data += chars.slice(index(part.start), index(part.end)).join('')
  }
  if (gap && spare > 0) at(line, end).data += size(gap) <= spare ? gap : ' '
}

export function renderTemplateText(
  html: string,
  title: string,
  values: BoundValue[],
  width: number
) {
  const { root, rows, values: count } = layout(html)
  const headings = rows.filter(l => !l.values.length)
  const headingUnits = new Map<number, string>()
  for (const line of rows) {
    for (const part of line.parts) part.node.data = ''
    const available = width / (line.values.length || 1)
    for (const slot of line.values) {
      const val = values[slot.index]
      const token = /^\[[^\]\n[]+\]$/.test(val?.token) ? val.token : '—'
      const unit = literal(val?.unit)
      const number = at(line, slot.start)
      const suffix = slot.unit < slot.stop ? at(line, slot.unit) : number
      const sample =
        val?.sample || line.text.slice(slot.start, slot.end).replace(/^\[.+\]$/, '1234')
      const numericWidth = measure(number)
      const reserved = numericWidth(sample) + measure(suffix)(unit)
      const heading = headings.length === count && headings[slot.index]
      // Some cards put units in the heading; also use this existing line when
      // a longer unit would force the number onto another line. Never shrink
      // fonts, change precision or store a sample value.
      const captionUnit = heading && /[（(][^()（）]{1,8}[）)]\s*$/.test(heading.text)
      const moveUnit = unit && heading && (captionUnit || reserved > available)
      if (moveUnit) {
        const headingWidth = measure(heading.parts[0].node)
        const gap =
          headingWidth((val?.label || title) + '\u2009' + unit) <= available ? '\u2009' : ''
        headingUnits.set(slot.index, captionUnit ? '（' + unit + '）' : gap + unit)
      }
      const gap = slot.unit < slot.stop ? line.text.slice(slot.end, slot.unit) : ''
      const inline = slot.label < slot.start
      const space = unit && !inline && reserved + numericWidth(gap) < available - 2 ? gap : ''
      if (inline) {
        const budget = available - reserved - 10
        writeLabel(line, slot.label, slot.start, val?.label || title, Math.max(budget, 1))
      }
      number.data += token
      if (unit && !moveUnit) {
        if (space) at(line, slot.end).data += space
        suffix.data += unit
      }
    }
  }
  headings.forEach((line, index) => {
    const paired = headings.length === count
    const caption = Array.from(literal(values[paired ? index : 0]?.label || title))
    const split = (i: number) => Math.round((caption.length * i) / headings.length)
    const text = paired ? caption : caption.slice(split(index), split(index + 1))
    writeLabel(line, 0, line.text.length, text.join(''), width, headingUnits.get(index))
  })
  return root.innerHTML
}
