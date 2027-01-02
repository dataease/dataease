import html2canvas from 'html2canvas'
import type { ReviewPixels } from '@/api/aiVisualization'
import { waitForResourceImages } from '@/utils/resourceImageCache'
import type { NativePreviewScene } from './nativePreviewScene'

const maxEdge = 1280
const maxPixels = 960_000
const excluded = [
  'iframe',
  'object',
  'embed',
  'video',
  'input[type="file"]',
  'input[type="password"]',
  '[autocomplete*="password" i]',
  '[autocomplete*="one-time-code" i]',
  '[autocomplete*="cc-" i]'
].join(',')

// A generated page is measured in its own renderer. Never rasterize the parent
// editor, a nested browsing context or a page that has changed since measurement.
function matchesPage(root: HTMLElement, scene: NativePreviewScene) {
  const items = scene.canvas.componentData
  return (
    scene.reviewKey != null &&
    root.isConnected &&
    root.ownerDocument === document &&
    root.matches('.ai-native-renderer') &&
    items.length > 0 &&
    items.length === root.children.length &&
    items.every(
      (item, i) => root.children[i].getAttribute('data-component-id') === String(item.id)
    ) &&
    !root.querySelector(excluded)
  )
}

// html2canvas silently leaves a blank chart when the browser blocks a canvas
// read. Check origin cleanliness without copying the entire chart a second time.
function readableCharts(root: HTMLElement) {
  const sample = document.createElement('canvas')
  sample.width = sample.height = 1
  const context = sample.getContext('2d')
  if (!context) return false
  for (const canvas of Array.from(root.querySelectorAll('canvas'))) {
    if (!canvas.width || !canvas.height) continue
    if (canvas.width * canvas.height > 16_777_216) return false
    context.drawImage(canvas, 0, 0, 1, 1)
  }
  context.getImageData(0, 0, 1, 1)
  return true
}

// html2canvas fills part of the rounded corners' inset shadow across the
// entire field. Paint the native one-pixel ring only in the capture clone.
// Keep the control's layout, text positions and live DOM untouched.
function preserveQueryRings(doc: Document, clone: HTMLElement) {
  const view = doc.defaultView
  if (!view) return
  const controls = clone.querySelectorAll<HTMLElement>(
    '.query-select .ed-select__wrapper, .query-select .ed-select-v2__wrapper, .query-select .ed-input__wrapper'
  )
  for (const control of Array.from(controls)) {
    const style = view.getComputedStyle(control)
    const ring = /^(rgba?\([^)]+\)) 0px 0px 0px 1px inset$/.exec(style.boxShadow)
    if (!ring || style.borderWidth !== '0px') continue
    if (style.position === 'static') control.style.position = 'relative'
    control.style.setProperty('box-shadow', 'none', 'important')
    const outline = doc.createElement('span')
    Object.assign(outline.style, {
      position: 'absolute',
      inset: '0',
      boxSizing: 'border-box',
      border: '1px solid ' + ring[1],
      borderRadius: 'inherit',
      pointerEvents: 'none'
    })
    control.appendChild(outline)
  }
}

// Browsers resolve color-mix() on the generated rich text to color(srgb …).
// html2canvas cannot parse this even on a single border and aborts the whole
// capture. Resolve the computed paint of each element (including gradient
// stops) in the clone. Keep the live styles and their inherited colors intact.
function preserveReportColors(doc: Document, clone: HTMLElement) {
  const view = doc.defaultView
  if (!view) return
  const paints = [
    'color',
    'background-color',
    'background-image',
    'border-top-color',
    'border-bottom-color',
    'border-left-color',
    'border-right-color'
  ]
  const mix = /color\(srgb ([^()]+)\)/g
  const toRGBA = (token: string, channels: string) => {
    const [rgb, opacity = '1'] = channels.split(/\s*\/\s*/)
    const values = rgb.trim().split(/\s+/).map(Number)
    if (values.length !== 3 || !values.every(Number.isFinite) || !Number.isFinite(Number(opacity)))
      return token
    return 'rgba(' + values.map(c => Math.round(c * 255)).join(',') + ',' + opacity + ')'
  }
  const changes: [HTMLElement, string, string][] = []
  for (const el of Array.from(clone.querySelectorAll<HTMLElement>('.dr-toned, .dr-toned *'))) {
    const style = view.getComputedStyle(el)
    for (const property of paints) {
      const value = style.getPropertyValue(property)
      if (value.includes('color(srgb ') && !value.includes('url('))
        changes.push([el, property, value.replace(mix, toRGBA)])
    }
  }
  for (const [el, property, value] of changes) el.style.setProperty(property, value, 'important')
}

// html2canvas serializes SVG roots with their computed CSS. A positioned SVG
// would then apply its offset twice, once on the page and once inside the image.
// Keep layout on the replacement element and paint its contents at the origin.
function preserveArtwork(doc: Document, clone: HTMLElement) {
  preserveQueryRings(doc, clone)
  preserveReportColors(doc, clone)
  for (const svg of Array.from(clone.querySelectorAll('svg'))) {
    if (svg.ownerSVGElement || svg.style.position === 'static') continue
    const image = doc.createElement('img')
    image.style.cssText = svg.style.cssText
    Object.assign(svg.style, {
      position: 'static',
      inset: 'auto',
      transform: 'none',
      margin: '0',
      opacity: '1'
    })
    const source = new XMLSerializer().serializeToString(svg)
    image.src = 'data:image/svg+xml,' + encodeURIComponent(source)
    svg.replaceWith(image)
  }
}

// Same big-endian RGB565 wire format as masked previews. Encode independently
// aligned chunks to bound temporary allocations and avoid a large argument list.
export function encodeReviewPixels(bitmap: HTMLCanvasElement): ReviewPixels | undefined {
  const { width, height } = bitmap
  if (
    Math.min(width, height) < 32 ||
    Math.max(width, height) > maxEdge ||
    width * height > maxPixels
  )
    return
  const ctx = bitmap.getContext('2d')
  if (!ctx) return
  const { data } = ctx.getImageData(0, 0, width, height)
  const chunk = new Uint8Array(3 * 8192)
  let position = 0
  const parts: string[] = []
  let first: number | undefined
  let blank = true
  for (let i = 0; i < data.length; i += 4) {
    const rgb = ((data[i] & 248) << 8) | ((data[i + 1] & 252) << 3) | (data[i + 2] >> 3)
    first ??= rgb
    if (rgb !== first) blank = false
    chunk[position++] = rgb >> 8
    chunk[position++] = rgb
    if (position === chunk.length) {
      parts.push(btoa(String.fromCharCode(...chunk)))
      position = 0
    }
  }
  if (blank) return
  if (position) parts.push(btoa(String.fromCharCode(...chunk.subarray(0, position))))
  return { width, height, pixels: parts.join('') }
}

// This entry is reserved for an original-image grant. Preserve native HTML,
// G2 canvases, table cells, query values, visible artwork and page backgrounds.
export async function originalReviewPreview(
  root: HTMLElement,
  scene: NativePreviewScene,
  _plots?: unknown,
  detailId?: string
): Promise<ReviewPixels | undefined> {
  if (!matchesPage(root, scene)) return
  await waitForResourceImages(root)
  const { width, height } = root.getBoundingClientRect()
  if (!width || !height || !matchesPage(root, scene) || !readableCharts(root)) return
  const scale = Math.min(
    1,
    maxEdge / Math.max(width, height),
    Math.sqrt(maxPixels / (width * height))
  )
  if (Math.min(width, height) * scale < 32) return
  const target =
    detailId && scale < 0.9
      ? Array.from(root.children).find(el => el.getAttribute('data-component-id') === detailId)
      : undefined
  const renderScale = target
    ? Math.min(1, 2560 / Math.max(width, height), Math.sqrt(4000000 / (width * height)))
    : scale
  const bitmap = await html2canvas(root, {
    width,
    height,
    scale: renderScale,
    backgroundColor: scene.type === 'dashboard' ? '#f5f6f7' : '#1a1a1a',
    allowTaint: false,
    useCORS: true,
    logging: false,
    imageTimeout: 1500,
    onclone: preserveArtwork,
    ignoreElements: node =>
      node.matches(excluded) ||
      (document.body.contains(node) && !node.contains(root) && !root.contains(node))
  })
  if (
    !matchesPage(root, scene) ||
    root.offsetWidth !== Math.round(width) ||
    root.offsetHeight !== Math.round(height)
  )
    return
  if (!target || !target.isConnected || !root.contains(target) || renderScale <= scale)
    return encodeReviewPixels(bitmap)
  const pixels = sample(bitmap, 0, 0, bitmap.width, bitmap.height, scale / renderScale)
  if (!pixels) return
  // The inset is sampled from the very same render as the full frame.
  // Never capture the outer document, and never accept coordinates from a caller.
  const box = target.getBoundingClientRect()
  const origin = root.getBoundingClientRect()
  const x = Math.max(0, Math.floor((box.left - origin.left) * renderScale))
  const y = Math.max(0, Math.floor((box.top - origin.top) * renderScale))
  const w = Math.min(bitmap.width - x, Math.round(box.width * renderScale))
  const h = Math.min(bitmap.height - y, Math.round(box.height * renderScale))
  if (w >= 32 && h >= 32) {
    const zoom = Math.min(1, 1024 / Math.max(w, h), Math.sqrt(393216 / (w * h)))
    if (zoom * renderScale > scale * 1.1) pixels.detail = sample(bitmap, x, y, w, h, zoom)
  }
  return pixels
}

function sample(
  bitmap: HTMLCanvasElement,
  x: number,
  y: number,
  w: number,
  h: number,
  scale: number
) {
  const target = document.createElement('canvas')
  target.width = Math.floor(w * scale)
  target.height = Math.floor(h * scale)
  const ctx = target.getContext('2d')
  if (!ctx) return
  ctx.imageSmoothingQuality = 'high'
  ctx.drawImage(bitmap, x, y, w, h, 0, 0, target.width, target.height)
  return encodeReviewPixels(target)
}
