import { useI18n } from '@/hooks/web/useI18n'
import { isEqual } from 'lodash-es'
import type {
  AuthoringProof,
  PageGoal,
  DesignAnchor,
  DesignReview,
  AuthoringRenderBox,
  AuthoringRenderOption
} from '@/api/visualization/authoringTypes'
import { requestVisualizationReview, type ReviewPixels } from '@/api/aiVisualization'
import type {
  useVisualizationConversation,
  VisualizationContext
} from '@/views/common/ai-visualization/useVisualizationConversation'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { describeComponents } from './editorAuthoring'
import { reviewAccess, stageReference } from './designReference'
import type { PageReference } from './referenceSelection'
import { detailTarget } from './reportMeasurements'
import { advance, type AuthoringProgress } from './authoringProgress'
import type { ReviewGrid } from './renderComposition'
import type { CapturePreview } from './nativePreviewScene'
import type { TaskRun } from './authoringTasks'

type Conversation = ReturnType<typeof useVisualizationConversation>

export interface PageReview<T extends NativeCanvasSnapshot> {
  base: T
  reference?: PageReference
  allowReadingFit?: boolean
  readings?: import('./creationReading').ChartReading[]
  styleReadings?: (page: T, boxes: AuthoringRenderBox[]) => T | undefined
  comparePlacement?: ReturnType<typeof import('./referenceReview').checkReference>
  boxes: AuthoringRenderBox[]
  context: VisualizationContext
  goal?: PageGoal
  input: string
  conversation: Conversation
  current: () => boolean
  proof?: AuthoringProof
  signal?: AbortSignal
  capture?: CapturePreview
  tasks?: TaskRun
  progress: AuthoringProgress
  grid?: ReviewGrid
  previous?: AuthoringRenderOption[]
  fixedFont: boolean
  fixedLayoutIds?: ReadonlySet<string>
  anchors?: ReadonlyMap<string, DesignAnchor>
  render: (page: T, stage: 'recheck' | 'restore') => Promise<AuthoringRenderBox[] | undefined>
}

// Pixels stay local to this call chain. Never put them on reactive progress, the
// canvas, a conversation or a history snapshot. Each transmission needs a new grant.
export interface ReviewFrame {
  original: boolean
  image: ReviewPixels
  detailId?: string
  previewId: string
}

export async function prepareImage<T extends NativeCanvasSnapshot>(
  task: PageReview<T>,
  saved?: ReviewFrame,
  focus?: string
): Promise<ReviewFrame | undefined> {
  const { capture, current, proof, signal, progress } = task
  if (!proof || !signal || !capture || signal.aborted || !current()) return
  const controller = new AbortController()
  const cancel = () => controller.abort()
  signal.addEventListener('abort', cancel, { once: true })
  let timer: number | undefined
  const live = () => !controller.signal.aborted && current()
  try {
    if (!saved) advance(progress, 'vision')
    progress.visionStatus = undefined
    const access = await reviewAccess(proof, controller.signal)
    if (!live()) return
    if (access.executionId) {
      progress.usage.set(access.executionId, access.metering ?? null)
    }
    if (access.status !== 'VERIFIED' || !access.ticket) {
      progress.visionStatus = access.status === 'DISABLED' ? 'disabled' : 'unconfirmed'
      return
    }
    const original = access.original === true
    if (saved && saved.original !== original) return
    // The server has just issued a 30-second single-use ticket. Time
    // spent verifying the model does not consume the capture window.
    timer = window.setTimeout(cancel, 25000)
    if (!saved) advance(progress, original ? 'captureOriginal' : 'mask')
    let detailId: string | undefined
    if (original) detailId = saved?.detailId ?? focus ?? detailTarget(task.boxes)
    const image = saved?.image ?? (await capture(original, controller.signal, detailId))
    if (!live() || !image) return
    const receipt = await requestVisualizationReview(proof, controller.signal, {
      ...image,
      ticket: access.ticket,
      original: original || undefined
    })
    if (live() && receipt.status === 'READY' && receipt.previewId) {
      progress.visionStatus = 'verified'
      return {
        image,
        original,
        previewId: receipt.previewId,
        detailId: image.detail ? detailId : undefined
      }
    }
  } catch {
    // Older servers, denied access, capture failures and timeouts leave text review available.
  } finally {
    window.clearTimeout(timer)
    signal.removeEventListener('abort', cancel)
    if (current() && !progress.visionStatus) progress.visionStatus = 'unavailable'
  }
}

// Both modes use the same measured choices and independently verified creation receipt.
export async function askReviewer<T extends NativeCanvasSnapshot>(
  task: PageReview<T>,
  options: AuthoringRenderOption[],
  visual?: {
    previewId: string
    designer: DesignReview
    boxes?: AuthoringRenderBox[]
    detailId?: string
  }
) {
  const { base, boxes, context, current, conversation, progress } = task
  const previewId = visual?.previewId
  if (!current() || (!visual && task.tasks && task.tasks.remaining <= 0)) return
  let referenceId: string | undefined
  if (
    visual &&
    task.reference?.picture &&
    task.proof &&
    task.signal &&
    progress.visionStatus === 'verified'
  ) {
    advance(progress, 'compareReference')
    referenceId = await stageReference(task.proof, task.reference.picture, task.signal, true).catch(
      () => undefined
    )
    if (!current()) return
  }
  // Imported templates can have many more than 66 layers. The complete
  // screenshot and local measurement include all of them. The editable
  // inventory, measurements and repair aliases must refer to the very same
  // content components. Frozen artwork never needs a model edit.
  const slots = task.reference?.native && task.reference.placed
  const content = (item: { id: string }) => !slots || slots.has(item.id)
  const visualBoxes = (visual?.boxes ?? boxes).filter(content)
  const components = describeComponents(base.componentData.filter(content), base.canvasViewInfo)
  let designer = visual?.designer
  if (slots && designer)
    designer = {
      ...designer,
      items: designer.items.filter(content),
      affected: designer.affected?.filter(id => slots.has(id)),
      differences: designer.differences?.filter(content)
    }
  const ctx: VisualizationContext = {
    action: 'check',
    creative: task.goal || context.creative ? { ...context.creative, goal: task.goal } : undefined,
    canvasType: context.canvasType,
    resourceId: context.resourceId,
    draftRevision: context.draftRevision,
    components: components.map(({ id, type, locked, datasetId, fieldIds, axes }) => ({
      id,
      type,
      locked,
      datasetId,
      fieldIds,
      axes
    })),
    checkLayout: {
      layers: [],
      candidates: [],
      modelFirst: true,
      render: {
        boxes: visual
          ? visualBoxes.map(box =>
              box.id === visual.detailId
                ? { ...box, metrics: { ...box.metrics, detailView: 1 } }
                : box
            )
          : visualBoxes.map(box => {
              const metrics = { ...box.metrics }
              // Only a presentation flag is needed. Do not disclose label counts in text mode.
              if (
                options.some(
                  option => option.action === 'fitPieLabels' && option.targets.includes(box.id)
                )
              )
                metrics.wrappedPercent = 1
              delete metrics.titleContrast
              delete metrics.numberContrast
              delete metrics.pointOverlap
              delete metrics.visibleLabels
              delete metrics.brokenLabels
              return { ...box, metrics }
            }),
        options,
        referenceId,
        previewId,
        designer
      }
    }
  }
  progress.reviewStage = visual
    ? visual.designer.beforeId
      ? 'compareDesign'
      : 'proposeDesign'
    : 'visualReview'
  advance(progress, progress.reviewStage)
  const step = progress.steps.at(-1)
  let response: Awaited<ReturnType<Conversation['generate']>>
  // The conversation tracks the AI service deadline and handles user cancellation.
  try {
    response = await conversation.generate(ctx, task.input)
  } catch {
    return
  }
  const { plan, proof } = response
  try {
    if (!current()) return
    const adopted = plan.visualRepairs
    if (!previewId && !adopted?.length) return plan
    const checked = await conversation.verify(ctx, plan, proof)
    if (!current()) return
    if (!isEqual(checked, plan)) throw new Error(useI18n().t('ai_authoring.outdated'))
    if (referenceId && plan.visualDecision && plan.visualDecision.choice !== 'revise')
      progress.comparedReference = true
    if (visual && step && plan.visualDecision) {
      const { choice, focus, revision } = plan.visualDecision
      if (choice === 'revise') step.detail = revision?.reason
      else step.detail = choice === 'current' ? focus : choice
    }
    if (visual && !visual.designer.beforeId) {
      if (!Array.isArray(plan.imageFindings)) return
      progress.imageFindings = plan.imageFindings.flatMap(({ componentId, issue }) => {
        const target = components.find(c => c.id === componentId)
        return target ? [{ componentId, title: target.title || target.type, issue }] : []
      })
    }
    return plan
  } finally {
    void conversation.release(proof.sessionId)
  }
}
