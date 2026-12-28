import { useI18n } from '@/hooks/web/useI18n'
import { isEqual } from 'lodash-es'
import type {
  AuthoringProof,
  AuthoringRenderBox,
  AuthoringRenderOption
} from '@/api/visualization/authoringTypes'
import { requestVisualizationReview } from '@/api/aiVisualization'
import type {
  useVisualizationConversation,
  VisualizationContext
} from '@/views/common/ai-visualization/useVisualizationConversation'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { describeComponents } from './editorAuthoring'
import { advance, type AuthoringProgress } from './authoringProgress'
import { prepareRenderRepairs } from './renderRepairs'
import type { ReviewGrid } from './renderComposition'
import type { CapturePreview } from './nativePreviewScene'
import type { TaskRun } from './authoringTasks'

type Conversation = ReturnType<typeof useVisualizationConversation>

interface PageReview<T extends NativeCanvasSnapshot> {
  base: T
  boxes: AuthoringRenderBox[]
  context: VisualizationContext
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
  render: (page: T, stage: 'recheck' | 'restore') => Promise<AuthoringRenderBox[] | undefined>
}

async function prepareImage<T extends NativeCanvasSnapshot>(task: PageReview<T>) {
  const { capture, current, proof, signal, progress, tasks } = task
  if (
    !proof ||
    !signal ||
    !capture ||
    signal.aborted ||
    !current() ||
    (tasks && tasks.remaining < 2)
  )
    return
  const controller = new AbortController()
  const cancel = () => controller.abort()
  signal.addEventListener('abort', cancel, { once: true })
  const timer = window.setTimeout(cancel, 8000)
  const live = () => !controller.signal.aborted && current()
  try {
    advance(progress, 'vision')
    progress.visionStatus = undefined
    const access = await requestVisualizationReview(proof, controller.signal)
    if (!live()) return
    if (access.executionId) {
      progress.usage.set(access.executionId, access.metering ?? null)
      if (tasks) tasks.remaining--
    }
    if (access.status !== 'VERIFIED' || !access.ticket) {
      progress.visionStatus = access.status === 'DISABLED' ? 'disabled' : 'unconfirmed'
      return
    }
    advance(progress, 'mask')
    const image = await capture()
    if (!live() || !image) return
    const receipt = await requestVisualizationReview(proof, controller.signal, {
      ...image,
      ticket: access.ticket
    })
    if (live() && receipt.status === 'READY' && receipt.previewId) {
      progress.visionStatus = 'verified'
      return receipt.previewId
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
async function selectRepairs<T extends NativeCanvasSnapshot>(
  task: PageReview<T>,
  options: AuthoringRenderOption[],
  deadline: number,
  previewId?: string
) {
  const { base, boxes, context, current, conversation, progress } = task
  const remaining = deadline - Date.now()
  if (remaining <= 0 || !current() || (task.tasks && task.tasks.remaining <= 0)) return
  const components = describeComponents(base.componentData, base.canvasViewInfo)
  const ctx: VisualizationContext = {
    action: 'check',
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
        boxes: previewId
          ? boxes
          : boxes.map(box => {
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
              delete metrics.visibleLabels
              delete metrics.brokenLabels
              return { ...box, metrics }
            }),
        options,
        previewId
      }
    }
  }
  advance(progress, 'visualReview')
  let response: Awaited<ReturnType<Conversation['generate']>>
  const timer = window.setTimeout(() => {
    if (current()) conversation.stop()
  }, remaining)
  try {
    response = await conversation.generate(ctx, task.input)
  } catch {
    return
  } finally {
    window.clearTimeout(timer)
  }
  const { plan, proof } = response
  try {
    if (!current()) return
    const adopted = plan.visualRepairs
    if (!previewId && !adopted?.length) return adopted
    const checked = await conversation.verify(ctx, plan, proof)
    if (!current()) return
    if (!isEqual(checked, plan)) throw new Error(useI18n().t('ai_authoring.outdated'))
    if (previewId) {
      if (!Array.isArray(plan.imageFindings)) return
      progress.imageFindings = plan.imageFindings.flatMap(({ componentId, issue }) => {
        const target = components.find(c => c.id === componentId)
        return target ? [{ componentId, title: target.title || target.type, issue }] : []
      })
    }
    return adopted
  } finally {
    void conversation.release(proof.sessionId)
  }
}

export async function reviewGeneratedPage<T extends NativeCanvasSnapshot>(task: PageReview<T>) {
  const { base, boxes, current, progress } = task
  const choices = (withImage: boolean) =>
    prepareRenderRepairs(base, boxes, task.grid, task.fixedFont, task.fixedLayoutIds, withImage)
  // A repeated generation may share the turn's usage history, never its old findings.
  progress.imageFindings = undefined
  progress.reviewMode = undefined
  progress.visionStatus = undefined
  progress.measured = boxes.length
  progress.empty = boxes.filter(box => box.metrics.empty).length
  if (!boxes.length || boxes.length !== base.componentData.length) {
    progress.outcome = 'unmeasured'
    return
  }
  const deadline = Date.now() + 15_000
  const previewId = await prepareImage(task)
  if (!current()) return
  let repairs = choices(!!previewId)
  progress.choices = repairs?.options.length || 0
  if (!repairs && !previewId) {
    progress.outcome = 'unchanged'
    return
  }
  let adopted: string[] | undefined
  if (previewId) {
    progress.reviewMode = 'image'
    // Leave time for the original text specialist if the provider rejects the image.
    const imageDeadline = repairs ? deadline - 3500 : deadline
    adopted = await selectRepairs(task, repairs?.options || [], imageDeadline, previewId)
    if (!current()) return
    if (!adopted) {
      progress.reviewMode = 'fallback'
      repairs = choices(false)
      progress.choices = repairs?.options.length || 0
    }
  }
  if (!adopted && repairs) {
    if (task.previous) adopted = repairs.match(task.previous)
    else {
      progress.reviewMode = previewId ? 'fallback' : 'text'
      adopted = await selectRepairs(task, repairs.options, deadline)
    }
  }
  if (!current()) return
  if (!repairs || !adopted?.length) {
    progress.outcome = adopted || !repairs ? 'unchanged' : 'unavailable'
    return adopted ? [] : undefined
  }
  const repair = repairs.apply(adopted)
  if (!repair) {
    progress.outcome = 'discarded'
    return
  }
  progress.adjustments = repair.actions
  const after = await task.render(repair.draft, 'recheck')
  if (!current()) return
  if (after && repair.improves(after)) {
    progress.outcome = 'improved'
    const recolored = new Set(
      repair.accepted
        .filter(choice => choice.action === 'restoreContrast' || choice.action === 'protectText')
        .flatMap(choice => choice.targets)
    )
    progress.imageFindings = progress.imageFindings?.filter(
      item => item.issue !== 'contrast' || !recolored.has(item.componentId)
    )
    return repair.accepted
  }
  progress.outcome = 'discarded'
  // Never commit a failed trial. Restore the same verified snapshot and its query handoff.
  await task.render(base, 'restore')
}
