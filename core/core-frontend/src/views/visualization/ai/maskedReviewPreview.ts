import type { Chart as G2Chart } from '@antv/g2'
import type { ReviewPixels } from '@/api/aiVisualization'
import html2canvas from 'html2canvas'
import type { NativePreviewScene } from './nativePreviewScene'

interface Mask {
  x: number
  y: number
  width: number
  height: number
  color: string
}

function drawMask(ctx: CanvasRenderingContext2D, mask: Mask) {
  ctx.fillStyle = mask.color
  // The replacement bar keeps the measured ink, even for a single narrow digit.
  ctx.globalAlpha = 1
  ctx.fillRect(mask.x, mask.y + mask.height * 0.26, mask.width, Math.max(1, mask.height * 0.48))
}

function textMasks(root: HTMLElement, origin: DOMRect) {
  const masks: Mask[] = []
  const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT)
  const range = document.createRange()
  for (let node = walker.nextNode(); node; node = walker.nextNode()) {
    if (!node.textContent?.trim() || !node.parentElement || node.parentElement.closest('svg'))
      continue
    const style = getComputedStyle(node.parentElement)
    if (style.visibility === 'hidden' || style.opacity === '0') continue
    range.selectNodeContents(node)
    for (const rect of Array.from(range.getClientRects())) {
      if (!rect.width || !rect.height) continue
      masks.push({
        x: rect.left - origin.left,
        y: rect.top - origin.top,
        width: rect.width,
        height: rect.height,
        color: style.color
      })
      if (masks.length > 512) return
    }
  }
  return masks
}

// Only accept the actual native G2 surface observed by this review. Never copy a
// plugin, bitmap layer or unrelated canvas into the thumbnail.
function maskedPlot(source: HTMLCanvasElement, plot: G2Chart | undefined) {
  const canvas = plot?.getContext().canvas
  if (!canvas || canvas.getContextService().getDomElement() !== source) return
  const doc = canvas.document
  if (doc.getElementsByTagName('image').length || doc.getElementsByTagName('html').length) return
  const labels = doc.getElementsByTagName('text')
  const { width, height } = canvas.getConfig()
  if (!width || !height || !labels.length || labels.length > 512 || !source.width || !source.height)
    return
  if (source.width * source.height > 16_777_216) return
  const copy = document.createElement('canvas')
  copy.width = source.width
  copy.height = source.height
  const ctx = copy.getContext('2d')
  if (!ctx) return
  ctx.drawImage(source, 0, 0)
  ctx.scale(copy.width / width, copy.height / height)
  for (const label of labels) {
    const { min, max } = label.getBounds()
    if (![min[0], min[1], max[0], max[1]].every(Number.isFinite)) return
    if (label.style.visibility === 'hidden' || Number(label.style.opacity) === 0) continue
    const w = max[0] - min[0]
    const h = max[1] - min[1]
    if (w <= 0 || h <= 0) return
    const pad = Math.max(4, Math.ceil(h * 0.25))
    ctx.clearRect(min[0] - pad, min[1] - pad, w + pad * 2, h + pad * 2)
    drawMask(ctx, {
      x: min[0],
      y: min[1],
      width: w,
      height: h,
      color: typeof label.style.fill === 'string' ? label.style.fill : '#888'
    })
  }
  return copy
}

function encode(
  canvas: HTMLCanvasElement,
  masks: Mask[],
  source: DOMRect
): ReviewPixels | undefined {
  const { width, height } = canvas
  if (width < 32 || height < 32 || width > 384 || height > 384 || width * height > 65536) return
  const ctx = canvas.getContext('2d')
  if (!ctx) return
  // html2canvas leaves its own scale on the drawing context. Use measured CSS pixels once.
  ctx.setTransform(width / source.width, 0, 0, height / source.height, 0, 0)
  for (const mask of masks) drawMask(ctx, mask)
  const { data } = ctx.getImageData(0, 0, width, height)
  const bytes: string[] = []
  const colors = new Set<number>()
  for (let i = 0; i < data.length; i += 4) {
    const rgb = ((data[i] & 248) << 8) | ((data[i + 1] & 252) << 3) | (data[i + 2] >> 3)
    if (colors.size < 4) colors.add(rgb)
    bytes.push(String.fromCharCode(rgb >> 8, rgb & 255))
  }
  if (colors.size < 4) return
  return { width, height, pixels: btoa(bytes.join('')) }
}

// Called only after a positive, authorized model probe. Capture the renderer,
// never the editor, the assistant, the window or the user's screen.
export async function maskedReviewPreview(
  root: HTMLElement,
  scene: NativePreviewScene,
  plots: WeakMap<Element, G2Chart>
): Promise<ReviewPixels | undefined> {
  const rect = root.getBoundingClientRect()
  const components = scene.canvas.componentData
  if (
    !root.isConnected ||
    !rect.width ||
    !rect.height ||
    !components.length ||
    components.length !== root.children.length ||
    components.some(
      (item, i) =>
        // Header text follows the same mask as labels. Its SVG artwork and
        // material backgrounds are excluded by the capture rules below.
        (!['VQuery', 'UserView'].includes(item.component) &&
          !(
            item.component === 'DeDecoration' &&
            item.innerType === 'DePageHeader' &&
            root.children[i].querySelector('.page-header-art')
          )) ||
        root.children[i].getAttribute('data-component-id') !== String(item.id) ||
        (item.component === 'UserView' &&
          !root.children[i].querySelector('canvas,.indicator-value'))
    ) ||
    root.querySelector('iframe,object,embed,img,video,table,foreignObject,[contenteditable="true"]')
  )
    return
  const masks = textMasks(root, rect)
  if (!masks) return
  const surfaces: HTMLCanvasElement[] = []
  for (const node of Array.from(root.querySelectorAll('canvas'))) {
    const wrapper = node.closest('[data-component-id]')
    const safe = wrapper && maskedPlot(node, plots.get(wrapper))
    if (!safe) return
    surfaces.push(safe)
  }
  const scale = Math.min(
    1,
    384 / Math.max(rect.width, rect.height),
    Math.sqrt(65536 / (rect.width * rect.height))
  )
  let masked = false
  const bitmap = await html2canvas(root, {
    scale,
    width: rect.width,
    height: rect.height,
    backgroundColor: '#ffffff',
    allowTaint: false,
    useCORS: false,
    logging: false,
    imageTimeout: 500,
    ignoreElements: node =>
      ['svg', 'img', 'video', 'iframe', 'object', 'embed'].includes(node.localName),
    onclone(doc, clone) {
      const canvases = clone.querySelectorAll('canvas')
      if (canvases.length !== surfaces.length) throw Error('Stale preview')
      canvases.forEach((node, index) => {
        const ctx = node.getContext('2d')
        if (!ctx) throw Error('Unsupported surface')
        node.width = surfaces[index].width
        node.height = surfaces[index].height
        ctx.drawImage(surfaces[index], 0, 0)
      })
      const style = doc.createElement('style')
      style.textContent =
        '*::before,*::after{content:none!important}*{text-shadow:none!important;color:transparent!important}'
      doc.head.appendChild(style)
      const walker = doc.createTreeWalker(clone, NodeFilter.SHOW_TEXT)
      for (let node = walker.nextNode(); node; node = walker.nextNode()) {
        node.textContent = node.textContent?.replace(/\S/g, '\u00a0') || ''
      }
      for (const field of Array.from(clone.querySelectorAll<HTMLInputElement>('input,textarea'))) {
        field.value = ''
        field.removeAttribute('placeholder')
      }
      // Drop URL-backed backgrounds, masks and filters, including CSS variables.
      for (const el of [clone, ...Array.from(clone.querySelectorAll<HTMLElement>('*'))]) {
        const computed = doc.defaultView!.getComputedStyle(el)
        if (
          computed.backgroundImage !== 'none' &&
          !/^(?:linear|radial)-gradient\(/.test(computed.backgroundImage)
        )
          el.style.setProperty('background-image', 'none', 'important')
        if (computed.backgroundImage.includes('url('))
          el.style.setProperty('background-image', 'none', 'important')
        el.style.setProperty('filter', 'none', 'important')
        el.style.setProperty('mask-image', 'none', 'important')
      }
      masked = true
    }
  })
  if (
    !masked ||
    !root.isConnected ||
    root.offsetWidth !== Math.round(rect.width) ||
    root.offsetHeight !== Math.round(rect.height)
  )
    return
  return encode(bitmap, masks, rect)
}
