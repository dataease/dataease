import { paletteOf } from './artPreference'
import { waitForRecovery } from '@/views/common/ai-visualization/visualizationRecovery'
import { requestVisualizationReview } from '@/api/aiVisualization'
import type { AuthoringProof } from '@/api/visualization/authoringTypes'

// A chosen local raster, not a URL or a file uploaded to the material library.
// Retain only a bounded in-memory bitmap while the design is being used.
export async function sampleReference(file: Blob, signal: AbortSignal) {
  if (
    !['image/png', 'image/jpeg', 'image/webp', 'image/gif'].includes(file.type) ||
    !file.size ||
    file.size > 8 * 1024 * 1024
  )
    throw Error()
  const bitmap = await createImageBitmap(file)
  try {
    signal.throwIfAborted()
    const { width, height } = bitmap
    if (width * height > 32_000_000 || Math.min(width, height) < 32) throw Error()
    const scale = Math.min(1, 1280 / Math.max(width, height), Math.sqrt(960000 / (width * height)))
    const picture = document.createElement('canvas')
    picture.width = Math.floor(width * scale)
    picture.height = Math.floor(height * scale)
    const ctx = picture.getContext('2d')
    if (!ctx) throw Error()
    ctx.drawImage(bitmap, 0, 0, picture.width, picture.height)
    const sample = document.createElement('canvas')
    sample.width = 80
    sample.height = 56
    const colors = sample.getContext('2d')
    if (!colors) throw Error()
    colors.drawImage(picture, 0, 0, 80, 56)
    const palette = paletteOf(colors.getImageData(0, 0, 80, 56).data)
    if (!palette.length) throw Error()
    return { palette, picture }
  } finally {
    bitmap.close()
  }
}

// The first request for a model revision tests vision once. Other sessions
// request their own grant when the test finishes. A denial or an unconfirmed
// result always terminates here without sending any pixels.
export async function reviewAccess(proof: AuthoringProof, signal: AbortSignal) {
  const deadline = Date.now() + (proof.reviewTimeoutMs ?? 0)
  let delay = 350
  for (;;) {
    signal.throwIfAborted()
    const reply = await requestVisualizationReview(proof, signal)
    if (reply.status !== 'PROBING' || Date.now() + delay >= deadline) return reply
    await waitForRecovery(delay, signal)
    delay = Math.min(2500, delay * 2)
  }
}

export async function stageReference(
  proof: AuthoringProof,
  picture: HTMLCanvasElement,
  signal: AbortSignal,
  comparison = false
) {
  const access = await reviewAccess(proof, signal)
  signal.throwIfAborted()
  if (access.status !== 'VERIFIED' || !access.original || !access.ticket) return
  const { encodeReviewPixels } = await import('./originalReviewPreview')
  signal.throwIfAborted()
  const pixels = encodeReviewPixels(picture)
  if (!pixels) return
  const receipt = await requestVisualizationReview(proof, signal, {
    ...pixels,
    ticket: access.ticket,
    reference: comparison || undefined,
    original: true
  })
  return receipt.status === 'READY' ? receipt.previewId : undefined
}
