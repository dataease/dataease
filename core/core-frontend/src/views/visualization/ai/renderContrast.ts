import type { AuthoringRenderBox } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'

// Computed, opaque sRGB only. A translucent card, image, effect or gradient
// cannot be evaluated reliably using the element's CSS color alone.
function luminance(color: string) {
  const rgb = /^#[\da-f]{6}$/i.test(color)
    ? [1, 3, 5].map(i => parseInt(color.slice(i, i + 2), 16))
    : /^rgb\((\d+), (\d+), (\d+)\)$/.exec(color)?.slice(1).map(Number)
  if (!rgb) return
  const [r, g, b] = rgb.map(value => {
    const n = value / 255
    return n <= 0.04045 ? n / 12.92 : ((n + 0.055) / 1.055) ** 2.4
  })
  return r * 0.2126 + g * 0.7152 + b * 0.0722
}

export function colorContrast(ink: string, paper: string) {
  const a = luminance(ink)
  const b = luminance(paper)
  if (a == null || b == null) return
  return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05)
}

// Integer hundredths of the measured ratio. No rendered strings or RGB values leave the frame.
export function measuredContrast(label: HTMLElement, wrapper: HTMLElement) {
  const foreground = luminance(getComputedStyle(label).color)
  if (foreground == null) return
  let background: number | undefined
  for (let node: HTMLElement | null = label; node; node = node.parentElement) {
    const style = getComputedStyle(node)
    if (style.opacity !== '1' || style.filter !== 'none' || style.mixBlendMode !== 'normal') return
    if (background == null) {
      if (style.backgroundImage !== 'none') return
      if (style.backgroundColor !== 'rgba(0, 0, 0, 0)') {
        background = luminance(style.backgroundColor)
        if (background == null) return
      }
    }
    if (node === wrapper) break
  }
  if (background == null) return
  const hi = Math.max(foreground, background)
  const lo = Math.min(foreground, background)
  return Math.round((100 * (hi + 0.05)) / (lo + 0.05))
}

type Ink = 'titleContrast' | 'numberContrast'
type Item = NativeCanvasSnapshot['componentData'][number]

// Single-series fills only. For a gradient this is the opaque endpoint,
// not a claim that its translucent end has the same contrast.
export function seriesContrast(page: NativeCanvasSnapshot, id: string) {
  const view = page.canvasViewInfo[id]
  const style = view?.customAttr?.basicStyle
  if (
    !['bar', 'bar-horizontal', 'line'].includes(view?.type) ||
    view.yAxis?.length !== 1 ||
    view.yAxisExt?.length ||
    view.xAxisExt?.length ||
    view.extStack?.length ||
    view.extBubble?.length ||
    view.senior?.threshold?.enable ||
    style?.alpha !== 100 ||
    style.seriesColor?.length ||
    !style.colors?.[0]
  )
    return
  const item = page.componentData.find(c => String(c.id) === id)
  const fill = item?.commonBackground
  if (!fill?.backgroundColorSelect || fill.backgroundImageEnable || !fill.backgroundColor) return
  return colorContrast(style.colors[0], fill.backgroundColor)
}

function ink(view: ChartObj, key: Ink) {
  return key === 'titleContrast' ? view?.customStyle?.text : view?.customAttr?.indicator
}

// Require a strict majority in this group and at least two readable references.
// An intentional exception can still be kept by the model. Never invent a palette.
export function contrastRepair(
  page: NativeCanvasSnapshot,
  boxes: Map<string, AuthoringRenderBox>,
  item: Item,
  key: Ink
) {
  const current = boxes.get(String(item.id))?.metrics[key]
  const background = item.commonBackground
  const from = ink(page.canvasViewInfo[item.id], key)?.color
  if (
    !current ||
    current >= 300 ||
    !from ||
    !background?.backgroundColorSelect ||
    background.backgroundImageEnable
  )
    return
  const votes = new Map<string, number>()
  let total = 0
  for (const peer of page.componentData) {
    const style = peer.commonBackground
    const metrics = boxes.get(String(peer.id))?.metrics
    if (
      peer.component !== 'UserView' ||
      !style?.backgroundColorSelect ||
      style.backgroundImageEnable ||
      style.backgroundColor !== background.backgroundColor ||
      metrics?.empty ||
      !metrics?.[key]
    )
      continue
    const color = ink(page.canvasViewInfo[peer.id], key)?.color
    if (!color) continue
    total++
    if (metrics[key] >= 450 && /^#[a-f0-9]{6}$/i.test(color))
      votes.set(color, (votes.get(color) || 0) + 1)
  }
  const choice = Array.from(votes).find(([, count]) => count >= 2 && count > total / 2)?.[0]
  if (!choice || choice === from) return
  return (view: ChartObj) => {
    ink(view, key).color = choice
    const indicator = view.customAttr?.indicator
    if (key === 'numberContrast' && indicator?.suffixColor === from) indicator.suffixColor = choice
  }
}
