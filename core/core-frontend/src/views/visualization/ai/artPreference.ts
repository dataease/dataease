import { computed, ref, watch, type Ref } from 'vue'
import { useUserStoreWithOut } from '@/store/modules/user'
import type {
  ArtPreference,
  AuthoringCanvasType,
  AuthoringPlan
} from '@/api/visualization/authoringTypes'
import type { VisualizationOpen } from '@/api/aiVisualization'
import { fetchMaterial, type MaterialContext } from '@/api/material'
import { isMaterialReference } from '@/components/material/useMaterialLibrary'

// Keep only aesthetic values. Never persist the prompt, a resource id, an image or text read from a page.
function preference(candidate: Partial<ArtPreference>): ArtPreference {
  const saved: ArtPreference = {}
  if (candidate.pattern && ['landscape', 'city', 'geometry', 'flow'].includes(candidate.pattern))
    saved.pattern = candidate.pattern
  if (candidate.composition && ['balanced', 'compare', 'feature'].includes(candidate.composition))
    saved.composition = candidate.composition
  if (candidate.block && ['standard', 'ribbon', 'centered', 'panorama'].includes(candidate.block))
    saved.block = candidate.block
  if (candidate.icon && ['bars', 'trend', 'compass', 'none'].includes(candidate.icon))
    saved.icon = candidate.icon
  if (candidate.metrics && ['standard', 'soft', 'clean'].includes(candidate.metrics))
    saved.metrics = candidate.metrics
  if (
    candidate.scene &&
    ['city', 'landscape', 'flow', 'geometry', 'energy', 'orbit', 'harbor', 'custom'].includes(
      candidate.scene
    )
  )
    saved.scene = candidate.scene
  if (
    Number.isInteger(candidate.intensity) &&
    candidate.intensity >= 0 &&
    candidate.intensity <= 100
  )
    saved.intensity = candidate.intensity
  if (Array.isArray(candidate.palette)) {
    const colors = candidate.palette
      .filter(value => typeof value === 'string' && /^#[0-9a-f]{6}$/i.test(value))
      .slice(0, 5)
    if (colors.length) saved.palette = colors
  }
  return saved
}

function stored(key: string) {
  try {
    const clean = preference(JSON.parse(localStorage.getItem(key) || '{}') || {})
    if (Object.keys(clean).length) return clean
  } catch {
    // Private browsing or an older local format. Keep the current request usable.
  }
}

export function useArtPreference(type: Ref<AuthoringCanvasType>) {
  const user = useUserStoreWithOut()
  const organization = computed(() => {
    const proxy = user.getProxyInfo
    return proxy?.proxy ? proxy.proxyOid : user.getOid
  })
  const key = computed(() =>
    user.getUid && (!user.getProxyInfo?.proxy || organization.value)
      ? JSON.stringify([
          'de.authoring.style.v1',
          String(user.getUid),
          String(organization.value || ''),
          type.value
        ])
      : ''
  )
  const saved = ref<ArtPreference>()
  const previous = ref<ArtPreference | null>()
  const reference = ref<string[]>()
  const failed = ref(false)
  watch(
    key,
    value => {
      saved.value = value ? stored(value) : undefined
      previous.value = undefined
      reference.value = undefined
      failed.value = false
    },
    { immediate: true, flush: 'sync' }
  )

  function set(value?: ArtPreference, undo = false) {
    if (!key.value) return
    failed.value = false
    try {
      if (value) localStorage.setItem(key.value, JSON.stringify(value))
      else localStorage.removeItem(key.value)
    } catch {
      failed.value = true
      return
    }
    previous.value = undo ? undefined : saved.value ?? null
    saved.value = value
  }

  function remember(
    plan: AuthoringPlan,
    index: number,
    referenceColors?: string[],
    backdrop = false
  ) {
    const { design } = plan
    const illustration = backdrop ? design?.effects?.backdropOffer : plan.illustration
    const asset = illustration?.choices[index]
    const palette = (asset && illustration?.details?.[asset.reference]?.palette) ?? referenceColors
    const value = preference({
      block: design?.effects?.block,
      icon: design?.effects?.icon,
      metrics: design?.effects?.metrics,
      scene: illustration?.scene,
      palette: palette || (design?.accent ? [design.accent] : undefined),
      composition: design?.composition,
      pattern: design?.pattern === 'plain' ? undefined : design?.pattern,
      intensity: design?.intensity
    })
    if (Object.keys(value).length) set(value)
  }

  function request(): VisualizationOpen['illustration'] {
    if (!saved.value && !reference.value) return
    return {
      regenerate: false,
      ...(saved.value && { preference: { ...saved.value } }),
      ...(reference.value && { referenceColors: [...reference.value] })
    }
  }

  return {
    scope: key,
    saved,
    reference,
    failed,
    remember,
    request,
    clear: () => set(),
    canUndo: computed(() => previous.value !== undefined),
    undo: () => {
      if (previous.value !== undefined) set(previous.value ?? undefined, true)
    }
  }
}

// Sample only a small local bitmap. Prefer colors covering real areas, not compression noise or white margins.
export function paletteOf(data: Uint8ClampedArray) {
  const buckets = new Map<number, number[]>()
  for (let i = 0; i < data.length; i += 4) {
    if (data[i + 3] < 170) continue
    const key = ((data[i] >> 5) << 6) + ((data[i + 1] >> 5) << 3) + (data[i + 2] >> 5)
    const sum = buckets.get(key) ?? [0, 0, 0, 0]
    for (let ch = 0; ch < 3; ch++) sum[ch] += data[i + ch]
    sum[3]++
    buckets.set(key, sum)
  }
  const candidates = Array.from(buckets.values())
    .map(sum => {
      const rgb = sum.slice(0, 3).map(v => Math.round(v / sum[3]))
      const spread = Math.max(...rgb) - Math.min(...rgb)
      return { rgb, score: Math.sqrt(sum[3]) * (16 + spread) }
    })
    .sort((a, b) => b.score - a.score)
  const selected: number[][] = []
  for (const { rgb } of candidates) {
    if (!selected.some(other => Math.hypot(...other.map((v, i) => v - rgb[i])) < 54))
      selected.push(rgb)
    if (selected.length === 5) break
  }
  return selected.map(rgb => '#' + rgb.map(n => n.toString(16).padStart(2, '0')).join(''))
}

export async function referenceFile(asset: string, context: MaterialContext, signal: AbortSignal) {
  if (!isMaterialReference(asset)) throw Error()
  const blob = await fetchMaterial(asset.slice('material://'.length), context, signal)
  if (!blob.size || blob.size > 8 * 1024 * 1024) throw Error()
  if (['image/png', 'image/jpeg', 'image/webp'].includes(blob.type)) return blob
  // Same library read grant for GIF/SVG and downloads served as octet-stream.
  // Decode a static frame inside an isolated image before sampling.
  const url = URL.createObjectURL(blob)
  try {
    const img = new Image()
    img.src = url
    await img.decode()
    signal.throwIfAborted()
    const scale = Math.min(1, 1280 / Math.max(img.naturalWidth, img.naturalHeight))
    const target = document.createElement('canvas')
    target.width = Math.floor(img.naturalWidth * scale)
    target.height = Math.floor(img.naturalHeight * scale)
    target.getContext('2d')!.drawImage(img, 0, 0, target.width, target.height)
    return await new Promise<Blob>((resolve, reject) =>
      target.toBlob(value => (value ? resolve(value) : reject(Error())), 'image/png')
    )
  } finally {
    URL.revokeObjectURL(url)
  }
}

export async function referencePalette(
  asset: string,
  context: MaterialContext,
  signal: AbortSignal
) {
  const blob = await referenceFile(asset, context, signal)
  const url = URL.createObjectURL(blob)
  try {
    const img = new Image()
    img.src = url
    await img.decode()
    signal.throwIfAborted()
    const canvas = document.createElement('canvas')
    canvas.width = 64
    canvas.height = 48
    const ctx = canvas.getContext('2d')
    if (!ctx || !img.naturalHeight || !img.naturalWidth) throw Error()
    ctx.drawImage(img, 0, 0, canvas.width, canvas.height)
    const colors = paletteOf(ctx.getImageData(0, 0, canvas.width, canvas.height).data)
    if (!colors.length) throw Error()
    return colors
  } finally {
    URL.revokeObjectURL(url)
  }
}
