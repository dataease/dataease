import type { DesignProfile, ReferenceBox, ReferenceMode } from '@/api/visualization/authoringTypes'
import type {
  useVisualizationConversation,
  VisualizationContext
} from '@/views/common/ai-visualization/useVisualizationConversation'
import { useI18n } from '@/hooks/web/useI18n'
import { sampleReference, stageReference } from './designReference'
import { centerCandidate, recoverCenter, columnBlueprint } from './referenceScaffold'
import {
  mosaicBlueprint,
  outlinedBlueprint,
  pageGutters,
  partitionBlueprint
} from './referenceMosaic'
import { missedPanels, reconcileRegions, type EmptySide } from './referenceCoverage'
import { recoverPanels } from './referenceFallback'
import { measureStage } from './referenceStage'
import { imageScene, measureRegions } from './referenceImage'
import {
  completeOutline,
  fillRail,
  fragmentedSurface,
  recoverOutline,
  sparseRegions
} from './referencePartitions'
import { cleanStyle } from './designCollection'
import {
  type Blueprint,
  assembleBlueprint,
  cropRegion,
  frameCandidates,
  leafRegions,
  missedEdges,
  restoreEdge,
  projectRegions,
  readingBands
} from './referenceBlueprint'

type Scope = Pick<VisualizationContext, 'canvasType' | 'resourceId' | 'draftRevision'>
type Conversation = ReturnType<typeof useVisualizationConversation>

// All four inputs end here. The user-supplied image, including crops, is
// ephemeral. Do not send any pixels without a fresh original-image grant.
export async function analyseReference(
  file: Blob | Awaited<ReturnType<typeof sampleReference>>,
  target: Scope,
  service: Conversation,
  signal: AbortSignal,
  mode: ReferenceMode
) {
  const { t } = useI18n('ai_authoring')
  const { picture, palette } = file instanceof Blob ? await sampleReference(file, signal) : file
  const [local, traces] = await Promise.all([
    measureRegions(picture, signal),
    measureRegions(picture, signal, true)
  ])
  signal.throwIfAborted()
  const frames = traces.filter(b => b.type === 'section')
  const cells = traces.filter(b => b.type === 'outline')
  const circles = traces.filter(b => b.type === 'medallion')
  let profile: DesignProfile = { palette }
  let known: ReferenceBox[] = []
  let recognized = false
  let corrected: EmptySide[] = []
  const incomplete = mode === 'layout' && !frames.length && sparseRegions(local)
  const outline =
    incomplete || (mode === 'layout' && circles.length === 3)
      ? recoverOutline(picture, circles)
      : undefined
  const stage = mode === 'layout' ? measureStage(picture) : undefined
  let mosaic: Blueprint | undefined
  const tiled = () =>
    mosaicBlueprint(picture, local, known) ??
    (incomplete && !outline ? outlinedBlueprint(cells, known) : undefined)
  const crops: ReferenceBox[][] = []
  const ids = new Set<string>()
  const ask = async (purpose: 'palette' | 'reference', previewId?: string) => {
    signal.throwIfAborted()
    const reply = await service.generate(
      {
        action: 'guide',
        purpose,
        components: [],
        datasetIds: [],
        creative: { style: { palette }, previewId },
        canvasType: target.canvasType,
        resourceId: target.resourceId,
        draftRevision: target.draftRevision
      },
      t('planning.' + purpose)
    )
    ids.add(reply.proof.sessionId)
    signal.throwIfAborted()
    return reply
  }
  try {
    if (mode !== 'palette') {
      const { proof } = await ask('palette')
      let authorized = false
      const readOnce = async (tile: HTMLCanvasElement) => {
        const previewId = await stageReference(proof, tile, signal)
        if (!previewId) return
        authorized = true
        const response = await ask('reference', previewId)
        ids.delete(response.proof.sessionId)
        void service.release(response.proof.sessionId)
        return response.plan.guidance
      }
      const read = async (tile: HTMLCanvasElement) => {
        // A compact overview can recover the theme after a truncated answer.
        // If that fails too, measured frames still support independent readings.
        let input = tile
        for (let attempt = 0; attempt < 2; attempt++) {
          try {
            return await readOnce(input)
          } catch (error) {
            signal.throwIfAborted()
            const code =
              error instanceof Error && 'failureCode' in error ? error.failureCode : undefined
            if (
              code !== 'response_invalid' &&
              code !== 'response_limit' &&
              code !== 'output_limit' &&
              code !== 'response_truncated'
            )
              throw error
            if (attempt || tile.width < 320 || tile.height < 170) return
            if (code === 'response_invalid' && tile === picture && (outline || frames.length))
              return
            input = document.createElement('canvas')
            input.width = Math.round(tile.width * 0.72)
            input.height = Math.round(tile.height * 0.72)
            input.getContext('2d')!.drawImage(tile, 0, 0, input.width, input.height)
          }
        }
      }
      const result = await read(picture)
      if (result?.style) {
        profile = cleanStyle(result.style)
        if (!profile.palette?.length) profile.palette = palette
      }
      known = result?.regions ?? []
      // Rectify the full-image coordinates before taking crops. Once a
      // shortened parent has been cropped its missing rows cannot be observed.
      if (mode === 'layout' && known.length) {
        const checked = reconcileRegions(picture, known)
        known = checked.regions
        corrected = checked.adjusted
      }
      recognized = !!result?.style || known.length > 0
      if (mode === 'layout' && !stage) mosaic = tiled()
      if (authorized && mode === 'layout' && !stage && !mosaic) {
        const candidates = frameCandidates(picture, frames, known)
        // Isolate ambiguous nested panels. Their coordinates are local, never
        // combined with full-page coordinates without an explicit projection.
        // A many-panel page can still have one very large mixed area.
        // Resolve that area independently instead of losing every local
        // observation when the count exceeds the crop budget.
        const prominent =
          candidates.length > 6
            ? candidates.filter(f => f.w * f.h >= 165000).sort((a, b) => b.w * b.h - a.w * a.h)[0]
            : undefined
        if (candidates.length <= 6 || prominent) {
          for (const frame of candidates) {
            if (prominent && frame !== prominent) {
              crops.push([])
              continue
            }
            const tile = cropRegion(picture, frame)
            const detail = await read(tile).catch(() => undefined)
            signal.throwIfAborted()
            if (detail?.regions?.length) recognized = true
            crops.push(detail?.regions || [])
          }
          // With a rejected overview, independent panels can establish the
          // data roles but not the page mast. Read only its measured strip.
          const top = Math.min(...candidates.map(frame => frame.y))
          if (!result && recognized && top >= 45 && top <= 175) {
            const strip = { x: 0, y: 0, w: 1000, h: top }
            const heading = await read(cropRegion(picture, strip)).catch(() => undefined)
            signal.throwIfAborted()
            known = projectRegions(heading?.regions ?? [], strip).filter(b => b.role === 'header')
          }
          if (!candidates.length && outline && known.length < 4 && sparseRegions(known)) {
            const regions = [...outline.regions]
            for (const side of outline.sides) {
              const detail = await readOnce(cropRegion(picture, side)).catch(() => undefined)
              signal.throwIfAborted()
              if (detail?.regions?.length) recognized = true
              const retained = outline.suspended?.[outline.sides.indexOf(side)]
              regions.push(
                ...(!detail?.regions?.length && retained
                  ? retained
                  : fillRail(side, detail?.regions ?? []))
              )
            }
            known = regions
          } else if (!candidates.length && known.length) {
            for (const edge of missedEdges(picture, known)) {
              const tile = await read(cropRegion(picture, edge)).catch(() => undefined)
              signal.throwIfAborted()
              known = restoreEdge(known, edge, tile?.regions ?? [])
            }
            // Resolve a large central value into its independent readings,
            // but keep the original when a crop only shows one title or series.
            const dominant = centerCandidate(known)
            if (dominant) {
              const detail = await read(cropRegion(picture, dominant)).catch(() => undefined)
              signal.throwIfAborted()
              const merged = recoverCenter(
                known,
                dominant,
                projectRegions(detail?.regions ?? [], dominant)
              )
              known =
                merged === known
                  ? recoverCenter(known, dominant, readingBands(picture, dominant))
                  : merged
            }
          }
        }
      }
    }
  } catch {
    signal.throwIfAborted()
    // Keep verified full-image observations if a later detail is unavailable.
  } finally {
    for (const id of ids) void service.release(id)
  }
  known = completeOutline(outline, known)
  const candidates = frameCandidates(picture, frames, known)
  let blueprint = stage
    ? stage(known) ?? stage([])
    : mode === 'layout'
    ? mosaic ?? tiled() ?? assembleBlueprint(candidates, known, crops, profile)
    : undefined
  if (blueprint && !stage && !mosaic && !blueprint.groups.some(g => g.frame.tiled))
    recoverPanels(picture, blueprint)
  // Gaps are weaker evidence than an observed plot. Use them only when both
  // measured panels and the available vision response leave the page sparse.
  if (
    !blueprint &&
    mode === 'layout' &&
    !outline &&
    sparseRegions(known) &&
    (incomplete || fragmentedSurface(local))
  )
    blueprint = partitionBlueprint(picture, traces, known)
  const scene = blueprint
    ? imageScene(
        picture,
        profile,
        [],
        [...(blueprint.header ? [blueprint.header] : []), ...blueprint.targets]
      )
    : imageScene(
        picture,
        profile,
        incomplete || outline?.suspended ? [] : local,
        leafRegions(known)
      )
  if (mode === 'layout' && target.canvasType === 'dashboard') {
    const gaps = pageGutters(picture, local)
    if (gaps) Object.assign(scene.canvas, gaps)
  }
  if (!blueprint && mode === 'layout') blueprint = columnBlueprint(scene, profile, circles, local)
  let supplemental = 0
  if (!blueprint && mode === 'layout') {
    const missing = missedPanels(
      picture,
      scene.parts.map(p => p.box)
    )
    if (missing.length) {
      const panels = imageScene(picture, profile, missing).parts
      supplemental = panels.length
      scene.parts.push(...panels)
    }
  }
  if (blueprint) {
    // Prefer the shape of the actual sign and borders, even if the measured
    // layout discarded a container that enclosed unrelated plots.
    const mast = known.find(b => b.role === 'header')?.type
    const ornament = (['filigree', 'circuit', 'soft', 'minimal'] as const).find(
      m => mast === 'mast-' + m
    )
    const framed = blueprint.groups.some(g => g.frame.motif)
    if (stage || (!ornament && blueprint.groups.some(g => g.frame.raised)))
      blueprint.motif = 'circuit'
    else if (ornament) blueprint.motif = ornament
    else if (!framed && scene.canvas.theme === 'light' && known.length) blueprint.motif = 'minimal'
    else if (
      !framed &&
      profile.surface === 'outlined' &&
      blueprint.groups.filter(g => g.frame.measured).length >= 2 &&
      blueprint.groups.some(g => g.frame.primary) &&
      profile.decoration === 'illustration'
    )
      blueprint.motif = 'filigree'
  }
  profile.theme = scene.canvas.theme ?? profile.theme
  return {
    picture,
    profile,
    scene,
    blueprint,
    corrected,
    supplemental,
    recognized,
    processed: mode,
    palette
  }
}
