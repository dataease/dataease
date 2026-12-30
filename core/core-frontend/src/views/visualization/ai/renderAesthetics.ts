import type { AuthoringRenderBox as Box } from '@/api/visualization/authoringTypes'
import { isArtworkReference } from './artworkReference'
import { colorContrast } from './renderContrast'
import { waitForResourceImages } from '@/utils/resourceImageCache'
import type { NativePreviewScene } from './nativePreviewScene'

type Page = NativePreviewScene['canvas']
type Tile = Page['componentData'][number]
type Metrics = Box['metrics']
const materialOf = (c: Tile) => {
  const bg = c.commonBackground
  if (c.component === 'Picture') return c.propValue?.url
  if (bg?.backgroundImageEnable && bg.backgroundType === 'outerImage') return bg.outerImage
}

function measureHeading(el: Element, box: Box, median: number) {
  const heading = el.querySelector<HTMLElement>('.page-header-art .headline')
  if (!heading?.offsetWidth) return
  const style = getComputedStyle(heading)
  const size = Math.round(parseFloat(style.fontSize))
  if (!size || size > 1000) return
  // The title starts on the native header's ground color. Keep this estimate for
  // gradient-only headings if the renderer cannot sample the background pixels.
  // A measured sample below takes precedence. Never estimate a photo this way.
  const art = heading.closest('.page-header-art')
  if (art && !art.classList.contains('photo')) {
    const ratio = colorContrast(style.color, style.getPropertyValue('--ground').trim())
    if (ratio) box.metrics.artContrast = Math.round(100 * ratio)
  }
  box.metrics.headingPx = size
  if (median) box.metrics.headingRatio = Math.min(10000, Math.round((100 * size) / median))
  const copy = heading.parentElement!
  box.metrics.headingOverflow = Math.max(
    0,
    heading.scrollWidth - heading.clientWidth,
    copy.offsetHeight - box.height
  )
}

async function imageLoss(wrapper: Element, tile: Tile) {
  // A banner is intentionally anchored to the right, leaving room for its heading.
  // An ordinary photo set to cover can lose almost the entire subject in a wide header.
  if (tile.innerType === 'DePageHeader') {
    const layer = wrapper.querySelector<HTMLElement>('.wrapper-inner')
    if (!layer?.offsetWidth || !layer.offsetHeight) return
    const style = getComputedStyle(layer)
    if (style.backgroundSize === 'auto 100%') return 0
    const fit = /(?:^|, )([0-9.]+)% auto$/.exec(style.backgroundSize)
    if (!fit && style.backgroundSize !== 'cover') return
    const src = /url\("([^"]+)"\)$/.exec(style.backgroundImage)?.[1]
    if (!src || !localImage.test(src)) return
    const image = new Image()
    image.src = src
    await image.decode()
    const ratio =
      (layer.offsetWidth * image.naturalHeight) / (layer.offsetHeight * image.naturalWidth)
    if (ratio > 1 && Number.isFinite(ratio))
      return Math.round(100 * (1 - Math.min(1, (fit ? 100 / Number(fit[1]) : 1) / ratio)))
  }
  if (tile.component === 'Picture') {
    const img = wrapper.querySelector<HTMLImageElement>('.pic-main img')
    if (!img?.naturalWidth || !img.offsetWidth || !img.offsetHeight) return
    if (getComputedStyle(img).objectFit === 'contain') return 0
    const frame = img.parentElement!
    if (!frame.offsetWidth || !frame.offsetHeight) return
    const ratio = (img.offsetWidth * img.naturalHeight) / (img.offsetHeight * img.naturalWidth)
    const visible =
      Math.min(1, frame.offsetWidth / img.offsetWidth) *
      Math.min(1, frame.offsetHeight / img.offsetHeight)
    return Math.round(100 * (1 - Math.min(visible, ratio, 1 / ratio)))
  }
}

// Work only with native header gradients and local artwork. No image request, document clone or
// screenshot is sent to the model by this measurement pass.
const localImage = /^data:image\/(?:svg\+xml|png|jpe?g|webp);base64,/i
async function backgroundLayers(root: HTMLElement, wrappers: Element[]) {
  const layers = new Set<Element>([root])
  for (const wrapper of wrappers) {
    const inner = wrapper.querySelector<HTMLElement>('.wrapper-inner')
    if (!inner) return
    const heading = inner.querySelector('.page-header-art .heading')
    for (
      let node: Element | null = heading || inner;
      node && node !== root;
      node = node.parentElement
    ) {
      const css = getComputedStyle(node)
      if (css.filter !== 'none' || css.mixBlendMode !== 'normal' || css.opacity !== '1') return
      layers.add(node)
    }
  }
  for (const node of layers) {
    const images = getComputedStyle(node).backgroundImage
    for (const url of images.matchAll(/url\("([^"]+)"\)/g)) {
      if (!localImage.test(url[1])) return
    }
  }
  const bounds = root.getBoundingClientRect()
  if (!bounds.width || !bounds.height || !root.isConnected) return
  const { default: html2canvas } = await import('html2canvas')
  const pixels = await html2canvas(root, {
    scale: Math.min(1, 1280 / bounds.width, 900 / bounds.height),
    backgroundColor: null,
    logging: false,
    useCORS: false,
    allowTaint: false,
    imageTimeout: 600,
    ignoreElements: element => root.contains(element) && !layers.has(element)
  })
  const ctx = pixels.getContext('2d', { willReadFrequently: true })
  if (!ctx || !root.isConnected) return
  return {
    bounds,
    width: pixels.width,
    height: pixels.height,
    pixels: ctx.getImageData(0, 0, pixels.width, pixels.height).data
  }
}

type Background = NonNullable<Awaited<ReturnType<typeof backgroundLayers>>>
const linear = Array.from({ length: 256 }, (_, v) => {
  const n = v / 255
  return n <= 0.04045 ? n / 12.92 : ((n + 0.055) / 1.055) ** 2.4
})
function light(r: number, g: number, b: number) {
  return linear[r] * 0.2126 + linear[g] * 0.7152 + linear[b] * 0.0722
}

// Sample the text range, not its potentially full-width block. Ignore isolated
// speckles. Count strong local edges and materially represented saturated hue bands.
function reading(label: HTMLElement, image: Background) {
  const color = /^rgb\((\d+), (\d+), (\d+)\)$/.exec(getComputedStyle(label).color)
  if (!color || !label.offsetWidth || !label.textContent?.trim()) return
  for (
    let node: HTMLElement | null = label;
    node && !node.classList.contains('wrapper-inner');
    node = node.parentElement
  ) {
    const style = getComputedStyle(node)
    if (style.opacity !== '1' || style.mixBlendMode !== 'normal' || style.filter !== 'none') return
    if (
      !node.classList.contains('heading') &&
      !node.classList.contains('page-header-art') &&
      (style.backgroundColor !== 'rgba(0, 0, 0, 0)' || style.backgroundImage !== 'none')
    )
      return
  }
  const fg = light(Number(color[1]), Number(color[2]), Number(color[3]))
  const range = document.createRange()
  range.selectNodeContents(label)
  const rect = range.getBoundingClientRect()
  const bounds = label.getBoundingClientRect()
  const { width, height, pixels, bounds: page } = image
  const x0 = Math.max(
    0,
    Math.floor(((Math.max(rect.left, bounds.left) - page.left) * width) / page.width)
  )
  const x1 = Math.min(
    width,
    Math.ceil(((Math.min(rect.right, bounds.right) - page.left) * width) / page.width)
  )
  const y0 = Math.max(
    0,
    Math.floor(((Math.max(rect.top, bounds.top) - page.top) * height) / page.height)
  )
  const y1 = Math.min(
    height,
    Math.ceil(((Math.min(rect.bottom, bounds.bottom) - page.top) * height) / page.height)
  )
  if (x1 - x0 < 4 || y1 - y0 < 4) return
  const ratios: number[] = []
  const bands = [0, 0, 0, 0, 0, 0, 0, 0]
  const above = new Float32Array(x1 - x0)
  let edges = 0,
    pairs = 0
  for (let y = y0; y < y1; y += 2) {
    let left = 0
    for (let x = x0; x < x1; x += 2) {
      const i = (y * width + x) * 4
      if (pixels[i + 3] < 250) return
      const r = pixels[i],
        g = pixels[i + 1],
        b = pixels[i + 2]
      const lum = light(r, g, b)
      ratios.push((Math.max(fg, lum) + 0.05) / (Math.min(fg, lum) + 0.05))
      if (x > x0) {
        pairs++
        if (Math.abs(left - lum) > 0.12) edges++
      }
      if (y > y0) {
        pairs++
        if (Math.abs(above[x - x0] - lum) > 0.12) edges++
      }
      above[x - x0] = left = lum
      if (Math.max(r, g, b) - Math.min(r, g, b) > 52) {
        const hue = Math.atan2(Math.sqrt(3) * (g - b), 2 * r - g - b)
        bands[(Math.round((hue * 4) / Math.PI) + 8) % 8]++
      }
    }
  }
  ratios.sort((a, b) => a - b)
  return {
    artContrast: Math.round(100 * ratios[Math.floor(ratios.length / 10)]),
    artEdges: Math.round((100 * edges) / pairs),
    artHues: bands.filter(n => n >= ratios.length * 0.08).length
  }
}

async function inspect(root: HTMLElement, targets: { tile: Tile; wrapper: Element; id: string }[]) {
  await waitForResourceImages(root)
  const results = new Map<string, Metrics>()
  const labels = new Map<Element, NodeListOf<HTMLElement>>()
  for (const { tile, wrapper, id } of targets) {
    const loss = await imageLoss(wrapper, tile)
    if (loss != null) results.set(id, { imageLoss: loss })
    if (!['UserView', 'DeDecoration'].includes(tile.component)) continue
    const text = wrapper.querySelectorAll<HTMLElement>(
      '.page-header-art .headline,.indicator-value,.title-content p.ellipsis'
    )
    if (
      text.length &&
      wrapper.querySelector('.wrapper-inner') &&
      !tile.commonBackground?.backdropFilterEnable
    )
      labels.set(wrapper, text)
  }
  if (!labels.size) return results
  const image = await backgroundLayers(root, Array.from(labels.keys()))
  if (!image) return results
  for (const { wrapper, id } of targets) {
    const elements = labels.get(wrapper)
    if (!elements?.length) continue
    for (const el of elements) {
      const sample = reading(el, image)
      if (!sample) continue
      const m = results.get(id) || {}
      m.artContrast = Math.min(m.artContrast ?? 2100, sample.artContrast)
      m.artEdges = Math.max(m.artEdges ?? 0, sample.artEdges)
      m.artHues = Math.max(m.artHues ?? 0, sample.artHues)
      results.set(id, m)
    }
  }
  return results
}

export async function measureAesthetics(root: HTMLElement, page: Page, boxes: Box[]) {
  const titles = boxes
    .flatMap(b => (b.metrics.titlePx ? [b.metrics.titlePx] : []))
    .sort((a, b) => a - b)
  const typical = titles[Math.floor(titles.length / 2)]
  const tiles = new Map(page.componentData.map(c => [String(c.id), c]))
  const targets = boxes.flatMap((box, index) => {
    const tile = tiles.get(box.id)
    const wrapper = root.children[index]
    if (!tile || !wrapper || tile.style?.rotate) return []
    if (tile.innerType === 'DePageHeader') measureHeading(wrapper, box, typical)
    // Native header gradients can obscure the title even without an image.
    const gradient =
      tile.innerType === 'DePageHeader' && !tile.commonBackground?.backgroundImageEnable
    if (!gradient && !isArtworkReference(materialOf(tile))) return []
    return [{ tile, wrapper, id: box.id }]
  })
  if (!targets.length) return
  let timer: number | undefined
  try {
    const samples = await Promise.race([
      inspect(root, targets),
      new Promise<undefined>(resolve => {
        timer = window.setTimeout(() => resolve(undefined), 1450)
      })
    ])
    if (samples && root.isConnected)
      for (const box of boxes) Object.assign(box.metrics, samples.get(box.id))
  } catch {
    // Unsupported backgrounds remain unmeasured. Geometry and plot evidence still stand.
  } finally {
    window.clearTimeout(timer)
  }
}
