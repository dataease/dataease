import { parseRichTextHtml, sanitizeRichTextHtml } from '@/custom-component/rich-text/richTextHtml'
import type { DesignStyle } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { colorContrast } from './renderContrast'

type Item = NativeCanvasSnapshot['componentData'][number]
type Shape = { left: number; top: number; width: number; height: number }
type Group = { frame: Item; children: Item[]; root: HTMLElement; pinned: boolean }

const kinds = ['head', 'foot', 'card', 'plot', 'mix', 'matrix', 'ledger', 'feature']
const id = (tile: Item) => String(tile.id)
const has = (root: HTMLElement, name: string) => root.classList.contains('dr-' + name)

export function reportRoot(item: Item) {
  const html = item.innerType === 'rich-text' && item.propValue?.textValue
  if (
    typeof html !== 'string' ||
    !html.startsWith('<div class="dr-') ||
    !html.includes(' de-report')
  )
    return
  const { content } = parseRichTextHtml(html)
  const root = content.firstElementChild as HTMLElement
  if (
    content.childElementCount === 1 &&
    root?.classList.contains('de-report') &&
    kinds.some(kind => has(root, kind))
  )
    return root
}

// The layout specialist only needs the frame role. Keep panel HTML,
// bound values and artwork in the editor.
export function reportRole(item: Item) {
  const root = reportRoot(item)
  return root && kinds.find(kind => has(root, kind))
}

function ink(root: HTMLElement) {
  const rgb = root.style.color.match(/\d+/g)
  return rgb?.length === 3
    ? '#' + rgb.map(v => Number(v).toString(16).padStart(2, '0')).join('')
    : '#32ddff'
}

function digits(root: HTMLElement) {
  const value = root.querySelector<HTMLElement>('.dr-metric .dr-number')?.style.fontSize
  return value?.endsWith('%') ? Number.parseInt(value) : 100
}

// Only edit known presentation properties in the isolated, sanitized document.
// Field tokens, units, reading order, captions and chart bindings stay intact.
export function paintReport(item: Item, patch: DesignStyle) {
  const root = reportRoot(item)
  if (!root) return false
  if (typeof patch.panelFont === 'number') root.style.fontSize = patch.panelFont / 10 + 'px'
  if (typeof patch.panelDigits === 'number') {
    root.querySelectorAll<HTMLElement>('.dr-metric .dr-number').forEach(el => {
      el.style.fontSize = patch.panelDigits === 100 ? '' : patch.panelDigits + '%'
    })
  }
  if (patch.panelDensity) {
    root.classList.toggle('dr-compact', patch.panelDensity === 'compact')
    root.classList.toggle('dr-open', patch.panelDensity === 'open')
  }
  if (patch.panelLabels) {
    root.classList.toggle('dr-readable', patch.panelLabels === 'clear')
    root.classList.toggle('dr-large', patch.panelLabels === 'large')
  }
  if (typeof patch.panelInk === 'string') {
    if ((colorContrast(patch.panelInk, '#0c1b31') || 0) < 4.5) return false
    root.style.color = patch.panelInk
  }
  item.propValue.textValue = sanitizeRichTextHtml(root.outerHTML)
  return true
}

function contains(a: Shape, b: Shape) {
  return (
    a.left <= b.left &&
    a.top <= b.top &&
    a.left + a.width >= b.left + b.width &&
    a.top + a.height >= b.top + b.height
  )
}

function groupRows(items: Item[], fixed?: ReadonlySet<string>) {
  const rows = new Map<number, Group[]>()
  for (const frame of items) {
    const root = reportRoot(frame)
    if (!root) continue
    const children = items.filter(c => c !== frame && contains(frame.style, c.style))
    const pinned = [frame, ...children].some(
      c => c.isLock || c.freeze || c.style.rotate || fixed?.has(id(c))
    )
    const row = rows.get(frame.style.top) || []
    row.push({ frame, root, children, pinned })
    rows.set(frame.style.top, row)
  }
  return Array.from(rows.values(), row =>
    row.sort((a, b) => a.frame.style.left - b.frame.style.left)
  ).sort((a, b) => a[0].frame.style.top - b[0].frame.style.top)
}

// Redistribute only the usable span. Integer remainder stays in the final
// section and all original gutters and outer edges are preserved.
function partition(sizes: number[], factors: number[]) {
  const total = sizes.reduce((a, b) => a + b, 0)
  let remaining = total
  const weights = sizes.map((size, i) => size * factors[i])
  let weight = weights.reduce((a, b) => a + b, 0)
  return weights.map((w, i) => {
    const size = i === weights.length - 1 ? remaining : Math.round((remaining * w) / weight)
    weight -= w
    remaining -= size
    return size
  })
}

function inset(frame: Shape, child: Shape, dest: Shape, group: Group, scale: number) {
  const left = child.left - frame.left,
    top = child.top - frame.top
  const right = frame.width - left - child.width,
    bottom = frame.height - top - child.height
  const x = Math.round(left * scale)
  const y = Math.round(top * scale)
  // The mix frame reserves a fixed percentage of its inner area for the ring.
  const width = has(group.root, 'mix')
    ? Math.round((child.width - 0.44 * frame.width) * scale + 0.44 * dest.width)
    : dest.width - x - Math.round(right * scale)
  return {
    left: dest.left + x,
    top: dest.top + y,
    width,
    height: dest.height - y - Math.round(bottom * scale)
  }
}

export function reportDesign(items: Item[], fixedFont: boolean, fixed?: ReadonlySet<string>) {
  const groups = groupRows(items, fixed)
  const styles = new Map<string, DesignStyle>()
  const body = groups.filter(row => !has(row[0].root, 'head') && !has(row[0].root, 'foot'))
  const flexible = (row: Group[]) =>
    row.every(g => !g.pinned && g.frame.style.height === row[0].frame.style.height)
  const bands = body.length > 1 && body.every(flexible)
  for (const row of groups)
    for (const g of row) {
      const { frame, root } = g
      const style: DesignStyle = {}
      styles.set(id(frame), style)
      if (frame.isLock || frame.freeze || frame.style.rotate) continue
      if (!fixedFont) {
        const font = Math.round(parseFloat(root.style.fontSize) * 10)
        if (font >= 90 && font <= 240 && !g.pinned) style.panelFont = font
        if (root.querySelector('.dr-metric .dr-number')) style.panelDigits = digits(root)
        if (root.querySelector('.dr-label,.dr-caption')) {
          const standard = has(root, 'readable') ? 'clear' : 'native'
          style.panelLabels = has(root, 'large') ? 'large' : standard
        }
      }
      if (!has(root, 'light')) style.panelInk = ink(root)
      if (!body.includes(row)) continue
      style.panelDensity = has(root, 'compact') ? 'compact' : has(root, 'open') ? 'open' : 'normal'
      if (row.length > 1 && flexible(row) && !row.some(c => has(c.root, 'card')))
        style.panelRatio = 100
      if (bands) style.bandRatio = 100
    }

  function apply(draft: Item[], patches: Map<string, DesignStyle>) {
    const targets = new Map(draft.map(c => [id(c), c]))
    const moved = new Set<string>()
    const ratio = (g: Group, key: string) => Number(patches.get(id(g.frame))?.[key] ?? 100)
    const vertical = body.map(row => {
      const changes = new Set(row.map(g => ratio(g, 'bandRatio')).filter(v => v !== 100))
      if (changes.size > 1) return 0
      return [...changes][0] ?? 100
    })
    if (vertical.includes(0)) return
    const heights = partition(
      body.map(row => row[0].frame.style.height),
      vertical
    )
    let dy = 0
    for (const row of groups) {
      const index = body.indexOf(row)
      const widths = partition(
        row.map(g => g.frame.style.width),
        row.map(g => ratio(g, 'panelRatio'))
      )
      let dx = 0
      for (const [i, g] of row.entries()) {
        const original = g.frame.style
        const target = targets.get(id(g.frame))!
        const patch = patches.get(id(g.frame))
        if (patch && !paintReport(target, patch)) return
        const dest = {
          left: original.left + dx,
          top: original.top + (index < 0 ? 0 : dy),
          width: widths[i],
          height: index < 0 ? original.height : heights[index]
        }
        if (dx || dy || dest.width !== original.width || dest.height !== original.height) {
          if (
            g.pinned ||
            dest.width < original.width * 0.75 ||
            dest.height < original.height * 0.75
          )
            return
          Object.assign(target.style, dest)
          moved.add(id(target))
        }
        dx += dest.width - original.width
        if (!moved.has(id(target)) && !patch?.panelFont) continue
        const scale = patch?.panelFont
          ? Number(patch.panelFont) / (parseFloat(g.root.style.fontSize) * 10)
          : 1
        for (const child of g.children) {
          const box = inset(original, child.style, dest, g, scale)
          if (!contains(dest, box) || box.height < 40 || box.width < 60) return
          Object.assign(targets.get(id(child))!.style, box)
          moved.add(id(child))
        }
      }
      if (index >= 0) dy += heights[index] - row[0].frame.style.height
    }
    return moved
  }
  return { styles, apply }
}
