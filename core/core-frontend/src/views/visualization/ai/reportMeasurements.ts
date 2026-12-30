import type { AuthoringRenderBox as Box } from '@/api/visualization/authoringTypes'
import type { NativePreviewScene } from './nativePreviewScene'

type Run = { rect: DOMRect; node: HTMLElement }
const label = '.dr-label,.dr-caption,.dr-report-year'
const number = '.dr-metric .dr-number'
const runningText =
  '.dr-title,.dr-label,.dr-caption,.dr-report-year,.dr-number,.dr-unit,.dr-name,.dr-period,.dr-code,.dr-note,.dr-tag,.dr-stamp,.dr-source'

// Read line boxes after native substitution, including wrapping and nested
// clipping. The contents of the runs never leave the frame.
function lines(root: HTMLElement) {
  const runs: Run[] = []
  const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT)
  const range = document.createRange()
  for (let node = walker.nextNode(); node && runs.length < 512; node = walker.nextNode()) {
    const el = node.parentElement
    if (!el || !node.textContent?.trim() || !el.closest(runningText)) continue
    const style = getComputedStyle(el)
    if (style.visibility === 'hidden' || style.opacity === '0') continue
    range.selectNodeContents(node)
    for (const rect of Array.from(range.getClientRects()))
      if (rect.width > 0 && rect.height > 0) runs.push({ node: el, rect })
  }
  return runs
}

function overflow(run: Run, frame: DOMRect) {
  const { rect, node } = run
  let excess = Math.max(
    0,
    frame.left - rect.left,
    frame.top - rect.top,
    rect.right - frame.right,
    rect.bottom - frame.bottom
  )
  for (let el = node; el && !el.classList.contains('de-report'); el = el.parentElement) {
    const style = getComputedStyle(el)
    if (style.overflowX === 'visible' && style.overflowY === 'visible') continue
    const clip = el.getBoundingClientRect()
    if (style.overflowX !== 'visible' && el.scrollWidth > el.clientWidth + 1)
      excess = Math.max(excess, clip.left - rect.left, rect.right - clip.right)
    if (style.overflowY !== 'visible' && el.scrollHeight > el.clientHeight + 1)
      excess = Math.max(excess, clip.top - rect.top, rect.bottom - clip.bottom)
  }
  return Math.max(0, Math.round(excess - 1))
}

function collision(a: DOMRect, b: DOMRect) {
  // A glyph's line box can slightly overlap the next baseline.
  const width = Math.min(a.right, b.right) - Math.max(a.left, b.left)
  const height = Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top)
  return width > 2 && height > Math.max(2, 0.22 * Math.min(a.height, b.height))
}

function report(
  root: HTMLElement,
  box: Box,
  ratio: number,
  children: { box: Box; el: Element }[],
  canvas?: NativePreviewScene['canvas']
) {
  const frame = root.getBoundingClientRect()
  const runs = lines(root)
  if (!runs.length) return
  let clipped = 0,
    overlaps = 0
  const labels: number[] = [],
    values: number[] = []
  for (const [index, run] of runs.entries()) {
    const { node, rect } = run
    if (node.matches(label)) labels.push(parseFloat(getComputedStyle(node).fontSize))
    if (node.matches(number)) values.push(parseFloat(getComputedStyle(node).fontSize))
    clipped = Math.max(clipped, overflow(run, frame))
    for (let j = 0; j < index; j++)
      if (runs[j].node !== node && collision(runs[j].rect, rect)) overlaps++
    for (const child of children) {
      const area = child.el.getBoundingClientRect()
      if (!collision(rect, area)) continue
      // A donut can intentionally surround a central number. Check its
      // actual aperture instead of reporting every layered label as hidden.
      if (root.classList.contains('dr-mix') && node.closest('.dr-center')) {
        const view = canvas?.canvasViewInfo[child.box.id]
        if (view?.type !== 'pie-donut') continue
        const hole = (view.customAttr?.basicStyle?.innerRadius ?? 0) / 100
        const { plotWidth, plotHeight } = child.box.metrics
        const radius = (Math.min(plotWidth || area.width, plotHeight || area.height) * hole) / 2
        const dx = Math.abs((rect.left + rect.right - area.left - area.right) / 2) + rect.width / 2
        const dy = Math.abs((rect.top + rect.bottom - area.top - area.bottom) / 2) + rect.height / 2
        if (Math.hypot(dx, dy) <= radius + 2) continue
      }
      overlaps++
    }
  }
  box.metrics.reportOverflow = clipped
  box.metrics.reportCollisions = overlaps
  if (labels.length) box.metrics.reportLabel = Math.round(Math.min(...labels))
  if (values.length) box.metrics.reportValue = Math.round(Math.min(...values))
  if (labels.length) box.metrics.fitLabel = Math.floor(Math.min(...labels) * ratio)
  if (values.length) box.metrics.fitValue = Math.floor(Math.min(...values) * ratio)
}

export function measureReading(
  root: HTMLElement,
  boxes: Box[],
  canvas?: NativePreviewScene['canvas']
) {
  const { width, height } = root.getBoundingClientRect()
  if (!(width && height)) return
  const tiles = Array.from(root.children, (el, i) => ({ el, box: boxes[i] }))
  const screen = tiles.some(({ el }) => el.querySelector('.de-report'))
  // Estimate only the fit-to-screen presentation. Dashboards can scroll,
  // so the height of a long dashboard must not shrink its type.
  const ratio = Math.min(1, 1366 / width, screen ? 768 / height : 1)
  for (const { box, el } of tiles) {
    const m = box.metrics
    if (m.labelPx) m.fitLabel = Math.floor(m.labelPx * ratio)
    if (m.numberPx) m.fitValue = Math.floor(m.numberPx * ratio)
    const frame = el.querySelector<HTMLElement>('.custom-text-content > .de-report')
    if (!frame) continue
    const children = tiles.filter(
      ({ box: b }) =>
        b.id !== box.id &&
        b.x >= box.x &&
        b.x + b.width <= box.x + box.width &&
        b.y >= box.y &&
        b.y + b.height <= box.y + box.height
    )
    report(frame, box, ratio, children, canvas)
  }
}

// Select one component that loses information in the whole-page thumbnail.
// Never take crops from an arbitrary coordinate or from the outer editor.
export function detailTarget(boxes: Box[]) {
  const score = ({ metrics: m }: Box) => {
    if (m.empty) return 0
    const clipped = Number(!!(m.reportOverflow || m.numberOverflow || m.titleOverflow || m.clipped))
    const collision = Number(!!(m.reportCollisions || m.labelCollisions || m.tickCollisions))
    return (
      40 * clipped +
      20 * collision +
      Math.max(0, 11 - (m.fitLabel ?? 11)) +
      Math.max(0, 14 - (m.fitValue ?? 14))
    )
  }
  return boxes
    .filter(b => b.width >= 80 && b.height >= 60 && score(b) > 0)
    .sort((a, b) => score(b) - score(a))[0]?.id
}
