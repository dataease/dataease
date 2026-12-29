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

// A failed combined trial can hide a useful fix on another chart. Try the
// high-impact actions separately, always against the same verified snapshot.
const urgent = new Set<AuthoringRenderOption['action']>([
  'fitTitle',
  'fitNumber',
  'fitPieLabels',
  'fitControls',
  'protectText',
  'restoreContrast',
  'rotateTicks',
  'fitArtwork'
])

function trials(selection: string[], options: AuthoringRenderOption[]) {
  const valid = selection.filter(id => /^v[1-9]\d*$/.test(id) && options[Number(id.slice(1)) - 1])
  if (!valid.length || valid.length !== selection.length || new Set(valid).size !== valid.length)
    return []
  if (valid.length === 1) return [valid]
  const first = valid.filter(id => urgent.has(options[Number(id.slice(1)) - 1].action))
  const other = valid.filter(id => !first.includes(id))
  return [valid, ...first.map(id => [id]), ...other.map(id => [id])]
}

// The renderer supplies a fresh cancellation signal and capture for every pass.
// A trial may only replace the best snapshot after remeasuring all components.
// No intermediate change is applied to the editor or recorded in undo history.
export async function reviewGeneratedPage<T extends NativeCanvasSnapshot>(task: PageReview<T>) {
  const { current, progress } = task
  const accepted: AuthoringRenderOption[] = []
  const deadline = Date.now() + 120_000
  const maxPasses = 6
  let remainingTrials = 12
  let restored = false
  let unavailable = false
  let replay = task.previous
  let useImage = true
  progress.imageFindings = undefined
  progress.reviewMode = undefined
  progress.visionStatus = undefined
  progress.adjustments = undefined
  progress.outcome = undefined
  progress.reviewRound = 0
  progress.reviewStop = undefined
  progress.measured = task.boxes.length
  progress.empty = task.boxes.filter(box => box.metrics.empty).length
  if (!task.boxes.length || task.boxes.length !== task.base.componentData.length) {
    progress.outcome = 'unmeasured'
    return
  }
  for (let pass = 1; pass <= maxPasses; pass++) {
    if (!current()) return
    if (Date.now() >= deadline || remainingTrials < 1) break
    progress.reviewRound = pass
    const choices = (withImage: boolean) =>
      prepareRenderRepairs(
        task.base,
        task.boxes,
        task.grid,
        task.fixedFont,
        task.fixedLayoutIds,
        withImage
      )
    const previewId = useImage && !replay?.length ? await prepareImage(task) : undefined
    if (!current()) return
    if (!previewId && !replay?.length) useImage = false
    let repairs = choices(!!previewId)
    progress.choices = repairs?.options.length ?? 0
    let selected: string[] | undefined
    if (previewId) {
      progress.reviewMode = 'image'
      selected = await selectRepairs(
        task,
        repairs?.options ?? [],
        Math.min(deadline, Date.now() + 45000),
        previewId
      )
      if (!current()) return
      if (!selected) {
        // If a provider rejects a verified thumbnail, do not resend images in this run.
        useImage = false
        progress.reviewMode = 'fallback'
        repairs = choices(false)
        progress.choices = repairs?.options.length ?? 0
      }
    }
    if (!selected && repairs) {
      if (replay?.length) {
        const matched = repairs.match(replay)
        if (matched.length) selected = matched
      }
      if (!selected) {
        if (progress.reviewMode !== 'fallback') progress.reviewMode = 'text'
        selected = await selectRepairs(
          task,
          repairs.options,
          Math.min(deadline, Date.now() + 45000)
        )
      }
    }
    replay = undefined
    if (!current()) return
    if (!repairs) {
      if (previewId && !selected) unavailable = true
      progress.reviewStop = unavailable ? 'unavailable' : 'measured'
      break
    }
    if (!selected) {
      unavailable = true
      // The server may be unavailable. Only try objective, already measured
      // defects locally. An explicit veto (an empty array) always wins.
      selected = repairs.options.flatMap((o, i) => (urgent.has(o.action) ? ['v' + (i + 1)] : []))
    }
    if (!selected.length) {
      progress.reviewStop = unavailable ? 'unavailable' : 'retained'
      break
    }
    let changed = false
    for (const ids of trials(selected, repairs.options)) {
      if (!current()) return
      if (remainingTrials < 1 || Date.now() >= deadline) break
      const repair = repairs.apply(ids)
      if (!repair || isEqual(repair.draft, task.base)) continue
      remainingTrials--
      const after = await task.render(repair.draft, 'recheck')
      if (!current()) return
      if (!after || !repair.improves(after)) {
        // No trial that loses evidence can become the next pass's starting point.
        restored = true
        const original = await task.render(task.base, 'restore')
        if (!current()) return
        if (!original) {
          progress.outcome = 'unmeasured'
          return
        }
        continue
      }
      task.base = repair.draft
      task.boxes = after
      accepted.push(...repair.accepted)
      progress.adjustments = accepted.map(o => o.action)
      const fixed = new Set(
        repair.accepted
          .filter(c => c.action === 'restoreContrast' || c.action === 'protectText')
          .flatMap(c => c.targets)
      )
      progress.imageFindings = progress.imageFindings?.filter(
        f => f.issue !== 'contrast' || !fixed.has(f.componentId)
      )
      changed = true
      break
    }
    if (!changed) {
      progress.reviewStop = remainingTrials && Date.now() < deadline ? 'stable' : 'limit'
      break
    }
  }
  if (!current()) return
  progress.reviewStop ??= 'limit'
  progress.outcome = accepted.length
    ? 'improved'
    : restored
    ? 'discarded'
    : unavailable
    ? 'unavailable'
    : 'unchanged'
  return accepted.length || !unavailable ? accepted : undefined
}
