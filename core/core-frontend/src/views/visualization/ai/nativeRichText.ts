import { parseRichTextHtml, sanitizeRichTextHtml } from '@/custom-component/rich-text/richTextHtml'

export const richTextSelection = '/richTextSelection'
const blocks = 'p,div,h1,h2,h3,h4,h5,h6,li,td,th,blockquote,pre,dt,dd,figcaption,caption'
const barriers = 'br,hr,img,.mceNonEditable,[contenteditable="false"]'

interface TextRun {
  block: HTMLElement | null
  nodes: Text[]
  text: string
}

// Search continuous paragraph text across inline formatting and links. Variables, images and
// explicit line breaks remain indivisible and cannot become part of a text match.
function textRuns(fragment: DocumentFragment) {
  const runs: TextRun[] = []
  const walker = document.createTreeWalker(fragment, NodeFilter.SHOW_ELEMENT | NodeFilter.SHOW_TEXT)
  let run: TextRun | undefined
  while (walker.nextNode()) {
    const node = walker.currentNode
    if (node instanceof Element) {
      if (node.matches(blocks) || node.matches(barriers)) run = undefined
      continue
    }
    if (!(node instanceof Text) || !node.data || node.parentElement?.closest(barriers)) continue
    const block = node.parentElement?.closest<HTMLElement>(blocks) || null
    if (!run || block !== run.block) {
      run = { block, nodes: [], text: '' }
      runs.push(run)
    }
    run.nodes.push(node)
    run.text += node.data
  }
  return runs
}

export function projectRichTextSelection(html: string) {
  const runs = textRuns(parseRichTextHtml(html).content).map(run => run.text)
  return runs.length <= 256 && runs.reduce((total, text) => total + text.length, 0) <= 16384
    ? runs
    : null
}

const properties = {
  color: 'color',
  backgroundColor: 'background-color',
  fontSize: 'font-size',
  fontFamily: 'font-family',
  fontWeight: 'font-weight',
  fontStyle: 'font-style',
  textDecoration: 'text-decoration-line',
  verticalAlign: 'vertical-align',
  letterSpacing: 'letter-spacing',
  textAlign: 'text-align',
  lineHeight: 'line-height'
}

function locate(runs: TextRun[], needle: string, occurrence?: number) {
  if (typeof needle !== 'string' || !needle.trim()) return
  let match: { run: TextRun; start: number } | undefined
  let count = 0
  for (const run of runs) {
    for (
      let offset = run.text.indexOf(needle);
      offset >= 0;
      offset = run.text.indexOf(needle, offset + needle.length)
    ) {
      count++
      if (count === (occurrence ?? 1)) match = { run, start: offset }
    }
  }
  return occurrence === undefined && count !== 1 ? undefined : match
}

function inheritedStyle(node: Text, property: string) {
  for (let parent = node.parentElement; parent; parent = parent.parentElement) {
    const css = parent.style.getPropertyValue(property)
    if (css) return css
    if (property === 'font-weight' && parent.matches('b,strong')) return 'bold'
    if (property === 'font-style' && parent.matches('em,i')) return 'italic'
    if (property === 'text-decoration-line' && parent.matches('u,s,del,strike'))
      return parent.matches('u') ? 'underline' : 'line-through'
    if (property === 'text-align' && parent.hasAttribute('align'))
      return parent.getAttribute('align')
    if (property === 'color' && parent.matches('font[color]')) return parent.getAttribute('color')
  }
  return null
}

export function richTextStyles(html: string, edits: unknown, applied = false) {
  if (!Array.isArray(edits)) return []
  const runs = textRuns(parseRichTextHtml(html).content)
  return edits.flatMap(selection => {
    const replacement = typeof selection.replacement === 'string'
    const text = applied && replacement ? selection.replacement : selection.text
    const match = locate(runs, text, applied && replacement ? undefined : selection.occurrence)
    const changes = replacement ? [{ path: selection.text, value: text }] : []
    if (!match) return changes
    let pos = 0
    const nodes = match.run.nodes.filter(node => {
      const from = pos
      pos += node.length
      return from < match.start + text.length && pos > match.start
    })
    return changes.concat(
      Object.keys(selection.styles || {}).map(key => {
        const styles = [...new Set(nodes.map(node => inheritedStyle(node, properties[key])))]
        return {
          path:
            selection.text +
            (selection.occurrence == null ? '' : ' [' + selection.occurrence + ']') +
            ' · ' +
            key,
          value: styles.length === 1 ? styles[0] : styles
        }
      })
    )
  })
}

export function applyRichTextSelection(html: string, value: unknown, invalid: () => never) {
  if (!Array.isArray(value) || !value.length || value.length > 32) return invalid()
  const template = parseRichTextHtml(html)
  for (const selection of value) {
    const replace = selection?.replacement
    if (
      replace !== undefined &&
      (value.length !== 1 ||
        typeof replace !== 'string' ||
        !replace.trim() ||
        replace.length > 2048 ||
        Array.from(replace as string).some(char => {
          const n = char.charCodeAt(0)
          return n < 32 || (n >= 127 && n <= 159)
        }))
    )
      return invalid()
    const specified =
      replace !== undefined && selection.styles === undefined ? {} : selection?.styles
    if (
      !selection ||
      typeof selection.text !== 'string' ||
      !selection.text.trim() ||
      !specified ||
      typeof specified !== 'object' ||
      Array.isArray(specified)
    )
      return invalid()
    const styles = Object.entries(specified)
    if (!styles.length && replace === undefined) return invalid()
    const match = locate(textRuns(template.content), selection.text, selection.occurrence)
    if (!match) return invalid()
    const { run, start } = match
    const needle = selection.text
    const inline: [string, string][] = []
    for (const [key, raw] of styles) {
      if (!Object.hasOwn(properties, key) || !['number', 'string'].includes(typeof raw))
        return invalid()
      const property: string = properties[key]
      const css = ['fontSize', 'letterSpacing'].includes(key) ? raw + 'px' : String(raw)
      if (
        !CSS.supports(property, css) ||
        (/[();{}]/.test(css) && !/^rgba?\([\d.,\s]+\)$/.test(css))
      )
        return invalid()
      if (key === 'textAlign' || key === 'lineHeight') {
        let block = run.block
        if (!block) {
          // Legacy documents can contain unwrapped top-level inline nodes.
          const top = (node: Node) => {
            while (node.parentNode && node.parentNode !== template.content) node = node.parentNode
            return node
          }
          block = document.createElement('p')
          const first = top(run.nodes[0])
          const last = top(run.nodes[run.nodes.length - 1])
          const range = document.createRange()
          range.setStartBefore(first)
          range.setEndAfter(last)
          range.surroundContents(block)
          run.block = block
        }
        block.style.setProperty(property, css)
      } else inline.push([property, css])
    }
    if (!inline.length && replace === undefined) continue
    let offset = 0
    let inserted = false
    for (const node of run.nodes) {
      const end = offset + node.length
      const from = Math.max(start - offset, 0)
      const to = Math.min(start + needle.length, end) - offset
      offset = end
      if (from >= to) continue
      const marked = from ? node.splitText(from) : node
      if (to - from < marked.length) marked.splitText(to - from)
      if (replace !== undefined) {
        // Keep the first fragment's parent formatting. Never parse replacement text as markup.
        if (inserted) {
          marked.remove()
          continue
        }
        marked.data = replace
        inserted = true
        if (!inline.length) continue
      }
      const span = document.createElement('span')
      for (const [property, css] of inline) span.style.setProperty(property, css)
      marked.replaceWith(span)
      span.append(marked)
    }
  }
  return sanitizeRichTextHtml(template.innerHTML)
}
