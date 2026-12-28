import type { MaterialContext, MaterialItem } from '@/api/material'
import type { CommonBackground } from '@/components/visualization/component-background/Types'
import { forEachCanvasComponent } from '@/utils/canvasComponentTree'
import bundled from '../../../../../sdk/api/api-base/src/main/resources/ai/visualization-card-pictures.json?raw'

interface Drawing {
  light: string
  dark: string
  path?: string
}

const { categoryId, pictures }: { categoryId: string; pictures: Record<string, Drawing> } =
  JSON.parse(bundled)

// These transparent presets should remain legible in either theme of the material picker.
const samples = new Map<string, string>()
for (const { light, dark } of Object.values(pictures)) {
  samples.set(light, '#ffffff')
  samples.set(dark, '#0c233e')
}

export function cardPictureSample(item?: MaterialItem, enlarged = false) {
  if (!item?.preset || item.categoryId !== categoryId) return
  const backgroundColor = samples.get(item.id)
  if (!backgroundColor) return
  return enlarged
    ? {
        backgroundColor,
        width: '100%',
        height: 'auto',
        aspectRatio: '4 / 1',
        objectFit: 'fill' as const
      }
    : { backgroundColor }
}

export const previousCardIcon = (name: string) =>
  Object.hasOwn(pictures, name) ? pictures[name].path : undefined

// The first page-design preview used synthetic border names. Resolve only those names,
// before the initial undo snapshot. Opening a draft never saves it or registers new files.
export function resolvePreviousCardPictures(
  components: Parameters<typeof forEachCanvasComponent>[0],
  dark: boolean,
  context: MaterialContext
) {
  const pending = new Map<CommonBackground, string>()
  forEachCanvasComponent(components, item => {
    if (item.component !== 'UserView') return
    const { commonBackground, mCommonBackground } = item as typeof item & {
      commonBackground?: CommonBackground
      mCommonBackground?: CommonBackground
    }
    for (const bg of [commonBackground, mCommonBackground]) {
      if (!bg || bg.backgroundType !== 'innerImage' || bg.outerImage) continue
      const key = /^board\/page_([a-z]+)\.svg$/.exec(bg.innerImage ?? '')?.[1]
      if (!key) continue
      if (key === 'frame' || key === 'line') {
        pending.set(bg, key === 'frame' ? pictures.accent.dark : pictures.accent.light)
      } else if (previousCardIcon(key)) {
        pending.set(bg, dark ? pictures[key].dark : pictures[key].light)
      }
    }
  })
  if (!pending.size) return
  return resolvePictures(pending, context)
}

async function selectablePictures(context: MaterialContext): Promise<MaterialItem[]> {
  const { materialCapabilities, materialList } = await import('@/api/material')
  if (!(await materialCapabilities()).data.available) return []
  const { data } = await materialList({ ...context, categoryId, preset: true }, 1, 100, false)
  return (data.records as MaterialItem[]).filter(
    item =>
      item.preset && item.categoryId === categoryId && item.reference === 'material://' + item.id
  )
}

// Only the shared heading accent can transfer between charts. Metric icons,
// user pictures and arbitrary URLs stay attached to their original component.
export async function chartAccentAvailable(reference: string, context: MaterialContext) {
  if (![pictures.accent.light, pictures.accent.dark].some(id => reference === 'material://' + id))
    return false
  try {
    const selectable = await selectablePictures(context)
    return selectable.some(item => item.format === 'svg' && item.reference === reference)
  } catch {
    return false
  }
}

async function resolvePictures(pending: Map<CommonBackground, string>, context: MaterialContext) {
  try {
    const selectable = new Set((await selectablePictures(context)).map(item => item.id))
    pending.forEach((id, bg) => {
      if (!selectable.has(id)) return
      bg.backgroundType = 'outerImage'
      bg.outerImage = 'material://' + id
      delete bg.innerImage
    })
  } catch {
    // Older or unavailable libraries keep the read-only drawing until the next editor load.
  }
}
