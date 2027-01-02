import type {
  AuthoringCanvasType,
  DesignProfile,
  ReferenceBox,
  ReferenceDesign,
  ReferenceFeature,
  ReferenceMode,
  ReferencePart,
  ReferenceSource,
  ReferenceSection,
  TemplateScene
} from '@/api/visualization/authoringTypes'
import { cloneDeep } from 'lodash-es'
import { recoverVisualizationRequest } from '@/views/common/ai-visualization/visualizationRecovery'
import { getAuthoringTemplate, getVisualizationFields } from '@/api/aiVisualization'
import { sampleTemplate } from './templateContrast'
import { readNativeTemplate, templateInventory, type TemplateComposition } from './templateDesign'
import { searchMarket } from '@/api/templateMarket'
import type {
  useVisualizationConversation,
  VisualizationContext
} from '@/views/common/ai-visualization/useVisualizationConversation'
import { advance, type AuthoringProgress } from './authoringProgress'
import { cleanStyle } from './designCollection'
import { contentZones, metricSlots } from './referenceZones'
import { colorHex } from './referenceImage'
import { analyseReference } from './referenceAnalysis'
import type { Blueprint } from './referenceBlueprint'
import type { ReferencePaint } from './referencePaint'

export interface TemplateChoice {
  id: string
  source: 'market' | 'manage'
  name: string
  category: string
  preview?: string
}
interface DirectoryEntry {
  id: string
  source: TemplateChoice['source']
  title: string
  categoryNames?: string[]
  thumbnail?: string
  templateType: string
  showFlag?: boolean
}

function previewUrl(path: string | undefined, base: string, local: boolean) {
  if (!path) return
  if (local) {
    if (
      /^\/static-resource\/[\w-]{1,150}\.(png|jpe?g|webp)$/i.test(path) ||
      /^data:image\/(png|jpe?g|webp);base64,/i.test(path)
    )
      return path
    return
  }
  try {
    const root = new URL(base)
    const url = new URL(path, root)
    if (url.origin === root.origin && ['https:', 'http:'].includes(url.protocol)) return url.href
  } catch {
    return
  }
}

export async function templateCatalog(
  canvas: AuthoringCanvasType,
  localOnly = false,
  signal?: AbortSignal
) {
  const response = await searchMarket(localOnly, signal)
  const data = response.data
  const items: TemplateChoice[] = []
  const kind = canvas === 'dashboard' ? 'PANEL' : 'SCREEN'
  if (!Array.isArray(data?.contents)) return items
  for (const item of data.contents as DirectoryEntry[]) {
    if (
      !item.id ||
      !item.title ||
      item.templateType !== kind ||
      item.showFlag === false ||
      !['market', 'manage'].includes(item.source)
    )
      continue
    items.push({
      source: item.source,
      id: String(item.id),
      name: item.title.trim(),
      category: item.categoryNames?.filter(Boolean).slice(0, 2).join(' · ') || '',
      preview: previewUrl(item.thumbnail, data.baseUrl, item.source === 'manage')
    })
  }
  return items
}

export const allFeatures: ReferenceFeature[] = ['layout', 'charts', 'art', 'colors']
export interface ImageDesign {
  source: 'file' | 'material'
  scene: TemplateScene
  picture: HTMLCanvasElement
  profile: DesignProfile
  blueprint?: Blueprint
  supplemental?: number
  corrected?: import('./referenceCoverage').EmptySide[]
  recognized: boolean
  processed: ReferenceMode
  palette: string[]
}
export type ReferenceChoice = 'match' | 'off' | TemplateChoice | ImageDesign
export interface ReferenceSelection {
  choice: ReferenceChoice
  matched?: 'match'
  mode: ReferenceMode
  features: ReferenceFeature[]
}
// Retry retains the resolved template identity. A new message follows the live
// picker, even on a blank canvas with a pending page or a failed attempt.
export function pinTemplate(
  selection: ReferenceSelection,
  template: TemplateChoice
): ReferenceSelection {
  const source = selection.choice
  return {
    ...selection,
    choice: template,
    matched: source === 'match' ? source : selection.matched
  }
}

export function sameReference(prior?: ReferenceSelection, current?: ReferenceSelection) {
  if (
    !prior ||
    !current ||
    prior.mode !== current.mode ||
    prior.features.length !== current.features.length ||
    prior.features.some(f => !current.features.includes(f))
  )
    return false
  const last = prior.choice
  const next = current.choice
  if (last === next || prior.matched === next) return true
  if (typeof last === 'string' || typeof next === 'string') return false
  if ('picture' in last || 'picture' in next)
    return 'picture' in last && 'picture' in next && last.picture === next.picture
  return last.id === next.id && last.source === next.source
}

export function effectiveReferenceMode({ mode, features }: ReferenceSelection): ReferenceMode {
  if (mode === 'palette') return 'palette'
  return mode === 'layout' && features.includes('layout') ? 'layout' : 'style'
}

export interface PageReference {
  scene: TemplateScene
  profile: DesignProfile
  design: ReferenceDesign
  name?: string
  automatic?: boolean
  template?: TemplateChoice
  native?: TemplateComposition
  fallback?: boolean
  // The bitmap never crosses the conversation or native canvas boundary.
  picture?: HTMLCanvasElement
  placed?: Map<string, ReferenceBox>
  sourceRegions?: Map<string, ReferenceBox>
  underlays?: Set<string>
  // Ephemeral geometry, never copied into a saved resource.
  limits?: Map<string, import('./referenceZones').Bounds>
  ornaments?: Map<string, { owner: string; kind: 'badge' | 'rule' }>
  supplemental?: number
  focalImage?: string
  anchoredTitles?: Set<string>
  assemblies?: Map<string, string[]>
  frames?: Map<string, import('./referenceZones').Bounds>
  blueprint?: Blueprint
  sections?: ReferenceSection[]
  requestedPlacement?: boolean
  paint?: ReferencePaint
  adapted?: boolean
}

function regions(scene: TemplateScene, screen: boolean) {
  const { zones, header, query } = contentZones(scene.parts, screen)
  const slots: Pick<ReferencePart, 'box'>[] = [...metricSlots(zones)]
  if (header) slots.unshift(header)
  if (query) slots.unshift(query)
  return slots
    .flatMap(({ box }) => {
      const { role, type, x, y, w, h, size } = box
      if (role === 'picture' || role === 'label') return []
      if ((role === 'metric' && (w < 65 || h < 56)) || w < 20 || h < 20) return []
      const mark = type && /^[a-z][a-z0-9-]{0,31}$/.test(type) ? type : undefined
      return [
        {
          role,
          type: mark,
          x,
          y,
          w,
          h,
          color: colorHex(box.color),
          size: size && size >= 8 && size <= 99 ? size : undefined
        } as ReferenceBox
      ]
    })
    .sort((a, b) => (Math.abs(a.y - b.y) < 12 ? a.x - b.x : a.y - b.y))
    .slice(0, 40)
}

function prepare(
  selection: ReferenceSelection,
  source: ReferenceSource,
  canvas: AuthoringCanvasType,
  scene: TemplateScene,
  profile: DesignProfile,
  picture?: HTMLCanvasElement,
  blueprint?: Blueprint
): PageReference {
  const features =
    selection.mode === 'palette'
      ? ['colors' as const]
      : selection.features.filter(key => key !== 'layout' || selection.mode === 'layout')
  const mode = effectiveReferenceMode(selection)
  const layout = mode === 'layout'
  const design: ReferenceDesign = {
    source,
    mode,
    features,
    regions: layout
      ? blueprint
        ? [
            ...(blueprint.header ? [blueprint.header] : []),
            ...(blueprint.query ? [blueprint.query] : []),
            ...blueprint.targets
          ]
        : regions(scene, canvas === 'dataV')
      : []
  }
  const style = cleanStyle(profile)
  if (!layout) {
    delete style.bands
    delete style.widths
    delete style.focus
  }
  if (!features.includes('colors')) {
    delete style.palette
    delete style.theme
  }
  if (!features.includes('art')) {
    delete style.decoration
    delete style.surface
  }
  return {
    design,
    scene,
    blueprint: layout ? cloneDeep(blueprint) : undefined,
    profile: mode === 'palette' ? { palette: style.palette } : style,
    picture: mode === 'palette' ? undefined : picture
  }
}

type Conversation = ReturnType<typeof useVisualizationConversation>

async function rank(
  context: VisualizationContext,
  input: string,
  conversation: Conversation,
  signal: AbortSignal,
  templates: string[]
) {
  signal.throwIfAborted()
  const response = await conversation.generate(
    {
      action: 'guide',
      purpose: 'match',
      components: [],
      creative: { templates },
      datasetIds: context.datasetIds || [],
      draftRevision: context.draftRevision,
      resourceId: context.resourceId,
      canvasType: context.canvasType
    },
    input
  )
  void conversation.release(response.proof.sessionId)
  signal.throwIfAborted()
  return (response.plan.guidance?.choices || []).map(i => i - 1).filter(i => !!templates[i])
}

async function shortlist(
  ctx: VisualizationContext,
  input: string,
  conversation: Conversation,
  signal: AbortSignal
) {
  const catalog = await templateCatalog(ctx.canvasType, false, signal).catch(() => [])
  signal.throwIfAborted()
  const items = (
    catalog.length ? catalog : await templateCatalog(ctx.canvasType, true, signal)
  ).slice(0, 160)
  if (!items.length) return []
  const titles = items.map(item =>
    [item.name, item.category]
      .filter(Boolean)
      .join(' ')
      .replace(/[\r\n\t]+/g, ' ')
      .slice(0, 124)
      .trim()
  )
  const choices = await rank(ctx, input, conversation, signal, titles)
  return choices.map(i => items[i])
}

// Only rank candidates in the automatic flow. Compare real template slots
// to authorized field roles. A geographic slot cannot be inferred from an
// arbitrary string, and repeating the same KPI cannot fill a metric wall.
async function compatibleTemplates(
  ctx: VisualizationContext,
  designs: PageReference[],
  signal: AbortSignal
) {
  if (designs.length < 2) return designs
  const ids = ctx.datasetIds || []
  const catalog = ids.length
    ? await getVisualizationFields({ ...ctx, action: 'add' }, ids).catch(() => [])
    : []
  signal.throwIfAborted()
  const fields = catalog.flatMap(d => d.fields.filter(f => f.id !== '-1'))
  const known = fields.length > 0 && catalog.length === ids.length
  const geo = fields.some(f => f.deType === 5)
  // Leave room for counts, distinct counts and derived indicators. This is
  // a density preference, not a hard limit on the charts the user can add.
  const capacity = known ? fields.filter(f => f.agg || f.groupType === 'q').length + 3 : 8
  const costs = designs.map(ref => {
    const layers = ref.native?.slots
    if (!layers?.length) return Number.POSITIVE_INFINITY
    const unsupported = known && !geo ? layers.filter(l => l.box.role === 'map') : []
    // Before automatic dataset choice there is no field inventory.
    // Prefer broadly useful plots to a wall of empty numeric placeholders.
    // An explicitly named or selected template bypasses this preference.
    const over = Math.max(0, layers.filter(l => l.box.role === 'metric').length - capacity)
    const missingArea = unsupported.reduce((n, v) => n + v.box.w * v.box.h, 0)
    return (
      (unsupported.length + over) / layers.length +
      missingArea / 1e6 +
      (ref.native?.omittedImages ? 0.08 : 0)
    )
  })
  const best = Math.min(...costs)
  return designs.filter((_, index) => costs[index] <= best + 0.06)
}

export async function resolveReference(
  ctx: VisualizationContext,
  selection: ReferenceSelection,
  input: string,
  progress: AuthoringProgress,
  conversation: Conversation,
  signal: AbortSignal
): Promise<PageReference | undefined> {
  signal.throwIfAborted()
  const { choice } = selection
  if (choice === 'off') return
  const mode = effectiveReferenceMode(selection)
  const resolve = async (source: ReferenceSource, file: Blob | ImageDesign) => {
    // Reuse a completed inspection when the user narrows the requested
    // features. A wider scope requires the same bitmap and fresh grants.
    const image =
      !(file instanceof Blob) &&
      (file.processed === mode || file.processed === 'layout' || mode === 'palette')
        ? file
        : await analyseReference(file, ctx, conversation, signal, mode)
    signal.throwIfAborted()
    const style = mode === 'palette' ? { palette: image.palette } : image.profile
    if (mode === 'layout' && image.corrected?.length) progress.calibratedReference = true
    return {
      ...prepare(
        selection,
        source,
        ctx.canvasType,
        image.scene,
        style,
        image.picture,
        image.blueprint
      ),
      supplemental: mode === 'layout' ? image.supplemental : undefined,
      fallback: !image.recognized && mode !== 'palette'
    }
  }
  if (typeof choice === 'object' && 'picture' in choice) return resolve(choice.source, choice)
  const automatic = typeof choice === 'string'
  if (automatic) advance(progress, 'matchTemplate')
  const candidates = automatic
    ? await shortlist(ctx, input, conversation, signal).catch(() => [])
    : [choice]
  signal.throwIfAborted()
  if (candidates.length) advance(progress, 'readTemplate')
  const read = async (item: TemplateChoice) => {
    const data = await recoverVisualizationRequest(
      () => getAuthoringTemplate(ctx, item, signal),
      signal,
      () => advance(progress, 'readTemplate')
    )
    signal.throwIfAborted()
    if (data.type !== ctx.canvasType) throw Error()
    return sampleTemplate(readNativeTemplate(data, item, automatic || !!selection.matched), signal)
  }
  // The first pass uses the directory. The second sees real slot counts, chart kinds
  // and field requirements, without disclosing template text or example records.
  const designs: PageReference[] = []
  for (const item of candidates) {
    const design = await read(item).catch(() => undefined)
    signal.throwIfAborted()
    if (design) designs.push(design)
  }
  if (!designs.length) {
    progress.referenceUnavailable = true
    return
  }
  const named = designs.find(ref => ref.template?.name && input.includes(ref.template.name))
  if (named) return named
  const compatible = await compatibleTemplates(ctx, designs, signal)
  if (compatible.length === 1) return compatible[0]
  const indices = await rank(
    ctx,
    input,
    conversation,
    signal,
    compatible.map(templateInventory)
  ).catch(() => [])
  signal.throwIfAborted()
  return compatible[indices[0] ?? 0]
}
