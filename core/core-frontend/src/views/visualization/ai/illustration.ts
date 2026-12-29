import { isArtworkReference, isCanvasArtwork } from './artworkReference'
import type {
  AuthoringCanvasType,
  AuthoringPlan,
  DesignAsset,
  Illustration,
  NativeEditChange
} from '@/api/visualization/authoringTypes'
import type { VisualizationContext } from '@/views/common/ai-visualization/useVisualizationConversation'
import { useI18n } from '@/hooks/web/useI18n'
import { imgUrlTrans } from '@/utils/imgUtils'
import { readyResourceImage } from '@/utils/resourceImageCache'
import { colorStringToHex } from '@/utils/color'
import { headerInk } from '@/custom-component/de-decoration/page-header/headerInk'
import { colorContrast } from './renderContrast'
import { bannerTreatment, framedArtwork } from './creationAppearance'
import { pageHeaderKey, reportPictureKey } from './creationGeometry'
import { describeComponents } from './editorAuthoring'
import { nativeEditContext, nativeEditable } from './nativeEdit'
import {
  hydrateNativeInsertions,
  loadNativeInsertionCatalog,
  validateMaterialAsset
} from './nativeInsertions'
import {
  canvasDesignBounds,
  canvasItems,
  dashboardLayerItems,
  describeDashboardGrid,
  prepareEditorChange,
  type NativeCanvasSnapshot
} from './nativeCanvas'

type Item = NativeCanvasSnapshot['componentData'][number]
type Change = ReturnType<typeof prepareEditorChange>
export type IllustrationUse = { targetId?: string; placement: Illustration['placement'] }
export interface ArtCard extends IllustrationUse {
  index: number
  label: string
}

function stale(): never {
  throw Error(useI18n('ai_authoring').t('outdated'))
}

export function offeredArt(plan?: AuthoringPlan, backdrop = false) {
  return backdrop ? plan?.design?.effects?.backdropOffer : plan?.illustration
}

export function illustrationItems(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  layer: string
) {
  return (canvasItems(canvas.componentData, layer) || []).filter(
    item =>
      nativeEditable(item) &&
      item.category !== 'hidden' &&
      !(type === 'dashboard' && item.dashboardHidden) &&
      (item.component === 'Picture' || !!item.commonBackground)
  )
}

export function canvasArt(canvas: Pick<NativeCanvasSnapshot, 'canvasStyleData'>) {
  const style = canvas.canvasStyleData
  return style.backgroundImageEnable ? style.background : undefined
}

export function imageReference(item: Item, placement: Illustration['placement']) {
  const bg = item.commonBackground
  if (placement === 'background')
    return bg?.backgroundImageEnable && bg.backgroundType === 'outerImage'
      ? bg.outerImage
      : undefined
  return item.component === 'Picture' ? item.propValue?.url : undefined
}

function opaqueHex(value: unknown): string | undefined {
  if (typeof value !== 'string') return
  const hex = value.startsWith('#') ? value : colorStringToHex(value)
  if (hex && /^#[\da-f]{6}(ff)?$/i.test(hex)) return hex.slice(0, 7).toUpperCase()
}

// Send colors only, never asset URLs, CSS, chart data or free-form component properties.
function canvasPalette(canvas: NativeCanvasSnapshot, selected?: Item) {
  const page = canvas.canvasStyleData
  const local = selected && canvas.canvasViewInfo[selected.id]?.customAttr?.basicStyle?.colors
  const colors = [
    ...(Array.isArray(local) ? local : []),
    ...(page.component?.chartColor?.basicStyle?.colors || []),
    page.backgroundColor
  ]
  return [...new Set(colors.map(opaqueHex).filter((c): c is string => !!c))].slice(0, 5)
}

function keepHeadingReadable(item: Item, page: NativeCanvasSnapshot) {
  const ink = opaqueHex(item.style.color1)
  if (!ink) return
  const night = !!item.propValue.night
  // PageHeader paints its own fixed ground behind the heading, even with artwork.
  const paper = night ? '#0C2440' : '#F3FAF8'
  if ((colorContrast(ink, paper) ?? 3) >= 3) return
  item.style.color1 =
    canvasPalette(page).find(color => (colorContrast(color, paper) ?? 0) >= 4.5) ?? headerInk(night)
}

export function illustrationContext(
  draft: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  layer: string,
  selected: string,
  regenerate?: IllustrationUse & { scene: string; dark: boolean }
): Pick<VisualizationContext, 'targetId' | 'components' | 'theme' | 'illustration'> {
  const items = illustrationItems(draft, type, layer).slice(0, 128)
  const targetId = regenerate?.targetId ?? selected
  const target = items.find(item => String(item.id) === targetId)
  if (regenerate && regenerate.targetId && !target) return stale()
  const header =
    target?.innerType === 'DePageHeader'
      ? target
      : items.find(item => item.innerType === 'DePageHeader')
  const background = opaqueHex(draft.canvasStyleData.backgroundColor)
  const night =
    regenerate?.dark ??
    header?.propValue?.night ??
    (background
      ? (colorContrast('#FFFFFF', background) ?? 0) > 4.5
      : draft.canvasStyleData.dashboard?.themeColor === 'dark' || type === 'dataV')
  const palette = items.length ? canvasPalette(draft, target) : []
  return {
    theme: night ? 'dark' : 'light',
    targetId: target ? String(target.id) : undefined,
    components: describeComponents(items, draft.canvasViewInfo).map(
      ({ id, title, type, datasetId, fieldIds }) => ({
        id,
        title: title.slice(0, 100),
        type,
        datasetId,
        fieldIds
      })
    ),
    ...((regenerate || palette.length > 0) && {
      illustration: {
        regenerate: !!regenerate,
        ...(regenerate && { placement: regenerate.placement, scene: regenerate.scene }),
        ...(palette.length > 0 && { canvasColors: palette })
      }
    })
  }
}

export function illustrationCard(
  change: Change,
  layer: string,
  use: IllustrationUse,
  index = 0
): ArtCard {
  if (use.placement === 'canvas')
    return { placement: 'canvas', index, label: useI18n('ai_authoring').t('art.canvas') }
  const targetId =
    use.targetId ||
    change.componentIds[reportPictureKey] ||
    (use.placement === 'picture' ? change.affectedIds[0] : change.componentIds[pageHeaderKey])
  const target = canvasItems(change.componentData, layer)?.find(
    item => String(item.id) === targetId
  )
  if (!target) return stale()
  return {
    index,
    targetId,
    placement:
      use.placement === 'picture' || targetId === change.componentIds[reportPictureKey]
        ? 'replace'
        : use.placement,
    label: target.name || change.canvasViewInfo[targetId]?.title || target.component
  }
}

function nativeRequest(use: IllustrationUse, asset: DesignAsset): NativeEditChange {
  if (use.placement === 'canvas')
    return {
      op: 'set',
      scope: 'canvasStyleData',
      values: { '/background': asset, '/backgroundImageEnable': true }
    }
  if (use.placement === 'picture') {
    return {
      op: 'addComponent',
      scope: 'componentData',
      values: {
        '/component': 'Picture',
        '/innerType': 'Picture',
        '/material': asset,
        '/placement': 'auto',
        '/name': asset.materialName.split(' · AI-')[0]
      }
    }
  }
  return {
    op: 'set',
    scope: 'componentData',
    id: use.targetId,
    values:
      use.placement === 'background'
        ? {
            '/commonBackground/outerImage': asset,
            '/commonBackground/backgroundType': 'outerImage',
            '/commonBackground/backgroundImageEnable': true
          }
        : { '/propValue/url': asset }
  }
}

async function loadArtwork(reference: string) {
  // Resolve the authenticated entry before assigning src. A rapid redraw must
  // not cancel decode by replacing an in-flight placeholder on the same Image.
  const image = new Image()
  try {
    const ready = await readyResourceImage(reference, imgUrlTrans(reference))
    if (!ready) throw new Error()
    image.src = ready
    await image.decode()
    if (image.naturalWidth && image.naturalHeight) return image
  } catch {
    // Never pass an authenticated URL or a transport error to the conversation.
  }
  throw Error(useI18n('ai_authoring').t('art.loadFailed'))
}

// Two different resources can paint the exact same pixels if an earlier
// opaque layer covers the edit. Compare only locally issued canvas images.
// No canvas readback or image bytes are sent to the model.
export async function sameArtwork(before: unknown, after: unknown) {
  if (
    typeof before !== 'string' ||
    typeof after !== 'string' ||
    !isCanvasArtwork(before) ||
    !isCanvasArtwork(after)
  )
    return false
  if (before === after) return true
  const [oldImage, newImage] = await Promise.all([loadArtwork(before), loadArtwork(after)])
  const canvas = document.createElement('canvas')
  canvas.width = 512
  canvas.height = 256
  const context = canvas.getContext('2d', { willReadFrequently: true })
  if (!context) throw Error(useI18n('ai_authoring').t('art.loadFailed'))
  const pixels = (image: HTMLImageElement) => {
    context.clearRect(0, 0, canvas.width, canvas.height)
    context.drawImage(image, 0, 0, canvas.width, canvas.height)
    return context.getImageData(0, 0, canvas.width, canvas.height).data
  }
  const a = pixels(oldImage)
  const b = pixels(newImage)
  let changed = 0
  for (let i = 0; i < a.length; i += 4) {
    if (
      Math.max(
        Math.abs(a[i] - b[i]),
        Math.abs(a[i + 1] - b[i + 1]),
        Math.abs(a[i + 2] - b[i + 2]),
        Math.abs(a[i + 3] - b[i + 3])
      ) > 8 &&
      ++changed >= 4
    )
      return false
  }
  return true
}

// Limit a button operation to one authorized picture on a fresh, editable layer.
// Both the live editor and the explicit preview consume the exact same change.
export async function prepareIllustration(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  layer: string,
  columns: number,
  gridCell: { width: number; height: number } | undefined,
  plan: AuthoringPlan,
  use: IllustrationUse,
  index: number,
  backdrop = false
) {
  const asset = offeredArt(plan, backdrop)?.choices[index]
  if (!asset || !isArtworkReference(asset.reference)) return stale()
  const raw = canvasItems(canvas.componentData, layer) || []
  const items = type === 'dashboard' ? dashboardLayerItems(raw, layer) : raw
  const grid =
    type === 'dashboard'
      ? describeDashboardGrid(items, canvas.canvasViewInfo, columns, true)
      : undefined
  const changes = [nativeRequest(use, asset)]
  const insertions =
    use.placement === 'picture'
      ? await hydrateNativeInsertions(await loadNativeInsertionCatalog(type), changes)
      : undefined
  if (use.placement === 'canvas') {
    if (layer !== 'canvas-main') return stale()
    await validateMaterialAsset(asset)
  } else if (!insertions) {
    const target = illustrationItems(canvas, type, layer).find(
      item => String(item.id) === use.targetId
    )
    if (!target || (use.placement === 'replace' && target.component !== 'Picture')) return stale()
    await validateMaterialAsset(asset)
  }
  const image = await loadArtwork(asset.reference)
  const change = prepareEditorChange(
    {
      name: plan.name,
      layout: 'keep',
      theme: 'keep',
      charts: [],
      queries: [],
      advice: [],
      questions: [],
      changes
    },
    [],
    type,
    canvas,
    {
      action: 'layout',
      illustrationRatio:
        use.placement === 'picture'
          ? Math.min(24, Math.max(0.35, image.naturalWidth / image.naturalHeight))
          : undefined,
      canvasId: layer,
      dashboardGrid: grid,
      gridCell,
      nativeEdit: nativeEditContext(
        canvas,
        type,
        items,
        canvasDesignBounds(canvas, layer),
        layer === 'canvas-main'
      ),
      insertions
    }
  )
  const card = illustrationCard(change, layer, use, index)
  if (card.placement === 'canvas') {
    if (canvasArt(change) !== asset.reference) return stale()
    return { change, card, grid, insertions, changes }
  }
  const item = canvasItems(change.componentData, layer)?.find(
    item => String(item.id) === card.targetId
  )
  if (!item || imageReference(item, card.placement) !== asset.reference) return stale()
  if (card.placement === 'background') {
    // Contrast follows the destination page even when the artwork was created for another theme.
    const night =
      items.find(c => c.innerType === 'DePageHeader')?.propValue?.night ??
      (canvas.canvasStyleData.dashboard?.themeColor === 'dark' || type === 'dataV')
    if (item.innerType === 'DePageHeader') {
      keepHeadingReadable(item, canvas)
      const width =
        gridCell && type === 'dashboard' ? item.sizeX * gridCell.width : item.style.width
      const height =
        gridCell && type === 'dashboard' ? item.sizeY * gridCell.height : item.style.height
      const visible = (100 * image.naturalWidth * height) / (image.naturalHeight * width)
      item.commonBackground.illustration =
        bannerTreatment(asset) ??
        (visible <= 65 ? framedArtwork(asset.reference, visible) : undefined)
    } else
      item.commonBackground.illustration = {
        reference: asset.reference,
        treatment: night ? 'dark' : 'light'
      }
  }
  return { change, card, grid, insertions, changes }
}
