import { areaFill, lightness } from './referenceImage'
import type { PageReference } from './referenceSelection'

// A canvas may have a light picture over a dark fallback colour, or vice versa.
// Sample only embedded, validated package bytes. No URL fetching, no thumbnail
// inference and no mutation of the editor or its current material previews.
export async function sampleTemplate(ref: PageReference, signal: AbortSignal) {
  const { native } = ref
  const { style, assets } = native
  const files = new Map(assets.materialBundle?.files.map(file => [file.reference, file]))
  const samples = new Map<string, HTMLCanvasElement>()
  const paint = async (reference: string) => {
    const file = files.get(reference)
    if (!file || signal.aborted) return
    if (samples.has(reference)) return samples.get(reference)
    const img = new Image()
    const format = file.format === 'svg' ? 'svg+xml' : file.format === 'jpg' ? 'jpeg' : file.format
    img.src = 'data:image/' + format + ';base64,' + file.content
    try {
      await img.decode()
      signal.throwIfAborted()
      const surface = document.createElement('canvas')
      surface.width = 160
      surface.height = 90
      const ctx = surface.getContext('2d')
      if (!ctx) return
      ctx.drawImage(img, 0, 0, 160, 90)
      ctx.getImageData(0, 0, 1, 1)
      samples.set(reference, surface)
      return surface
    } catch {
      signal.throwIfAborted()
      return
    }
  }
  const background =
    typeof style.background === 'string' && style.backgroundImageEnable
      ? await paint(style.background)
      : undefined
  const base = ref.scene.canvas.fill
  const paper = background && areaFill(background, undefined, base)
  if (paper) {
    native.theme = lightness(paper) < 135 ? 'dark' : 'light'
    native.paper = paper
    ref.profile.theme = ref.scene.canvas.theme = native.theme
    ref.scene.canvas.fill = paper
  }
  signal.throwIfAborted()
  return ref
}
