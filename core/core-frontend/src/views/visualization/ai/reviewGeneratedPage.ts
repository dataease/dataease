import { useI18n } from '@/hooks/web/useI18n'
import { isEqual } from 'lodash-es'
import type { AuthoringRenderBox, AuthoringRenderOption } from '@/api/visualization/authoringTypes'
import type {
  useVisualizationConversation,
  VisualizationContext
} from '@/views/common/ai-visualization/useVisualizationConversation'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { describeComponents } from './editorAuthoring'
import { advance, type AuthoringProgress } from './authoringProgress'
import { prepareRenderRepairs } from './renderRepairs'
import type { ReviewGrid } from './renderComposition'

type Conversation = ReturnType<typeof useVisualizationConversation>

interface PageReview<T extends NativeCanvasSnapshot> {
  base: T
  boxes: AuthoringRenderBox[]
  context: VisualizationContext
  input: string
  conversation: Conversation
  current: () => boolean
  progress: AuthoringProgress
  grid?: ReviewGrid
  previous?: AuthoringRenderOption[]
  fixedFont: boolean
  fixedLayoutIds?: ReadonlySet<string>
  render: (page: T, stage: 'recheck' | 'restore') => Promise<AuthoringRenderBox[] | undefined>
}

// One bounded, read-only specialist call. The original creation receipt remains
// independent and must still be checked at commit, even when review is unavailable.
async function selectRepairs<T extends NativeCanvasSnapshot>(
  task: PageReview<T>,
  options: AuthoringRenderOption[]
) {
  const { base, boxes, context, current, conversation, progress } = task
  const ctx: VisualizationContext = {
    action: 'check',
    canvasType: context.canvasType,
    resourceId: context.resourceId,
    draftRevision: context.draftRevision,
    components: describeComponents(base.componentData, base.canvasViewInfo).map(
      ({ id, type, locked, datasetId, fieldIds, axes }) => ({
        id,
        type,
        locked,
        datasetId,
        fieldIds,
        axes
      })
    ),
    checkLayout: {
      layers: [],
      candidates: [],
      modelFirst: true,
      render: { boxes, options }
    }
  }
  advance(progress, 'visualReview')
  let response: Awaited<ReturnType<Conversation['generate']>>
  const timer = window.setTimeout(() => {
    if (current()) conversation.stop()
  }, 15_000)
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
    if (!adopted?.length) return adopted
    const checked = await conversation.verify(ctx, plan, proof)
    if (!current()) return
    if (!isEqual(checked, plan)) throw new Error(useI18n().t('ai_authoring.outdated'))
    return adopted
  } finally {
    void conversation.release(proof.sessionId)
  }
}

export async function reviewGeneratedPage<T extends NativeCanvasSnapshot>(task: PageReview<T>) {
  const { base, boxes, current, progress } = task
  const repairs = prepareRenderRepairs(base, boxes, task.grid, task.fixedFont, task.fixedLayoutIds)
  progress.measured = boxes.length
  progress.empty = boxes.filter(box => box.metrics.empty).length
  progress.choices = repairs?.options.length || 0
  if (!repairs) {
    progress.outcome = boxes.length === base.componentData.length ? 'unchanged' : 'unmeasured'
    return
  }
  const adopted = task.previous
    ? repairs.match(task.previous)
    : await selectRepairs(task, repairs.options)
  if (!current()) return
  if (!adopted?.length) {
    progress.outcome = adopted ? 'unchanged' : 'unavailable'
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
    return repair.accepted
  }
  progress.outcome = 'discarded'
  // Never commit a failed trial. Restore the same verified snapshot and its query handoff.
  await task.render(base, 'restore')
}
