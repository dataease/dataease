import type {
  AuthoringRenderBox,
  DesignDecision,
  DesignReview,
  RenderMetric
} from '@/api/visualization/authoringTypes'
import { alternateComposition } from './compositionComparison'
import { advance } from './authoringProgress'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { readingIssue, referenceRepairs } from './referenceReflow'
import { spaceFeedback, pageCoverage } from './referenceSpaceReview'
import { referenceColorCheck } from './referenceReview'
import { designRegression } from './renderRepairs'
import { askReviewer, prepareImage, type PageReview, type ReviewFrame } from './renderReviewRequest'
import { designSpace, type DesignRejection, type DesignTrial } from './visualDesign'

// Separate from the content planner's remaining specialist steps. Only the
// reviewer can declare satisfaction. Budget/stagnation never mean approval.
const maxRounds = 12
const maxSetbacks = 3

// A few lost pixels can disappear at screenshot scale. Compare like-for-like
// readings from the winner and the candidate, even when a local check stopped
// the trial before a second image could be sent.
const defects: RenderMetric[] = [
  'pointOverlap',
  'reportOverflow',
  'reportCollisions',
  'rankSkipped',
  'rankUnscaled',
  'missingCategories',
  'brokenLabels',
  'labelCollisions',
  'tickCollisions',
  'headingOverflow',
  'titleOverflow',
  'numberOverflow',
  'clipped',
  'controlOverflow',
  'controlOffset',
  'imageLoss'
]

function differences(
  before: AuthoringRenderBox[],
  after: AuthoringRenderBox[],
  rejected?: string[]
) {
  const current = new Map(after.map(box => [box.id, box.metrics]))
  const result: NonNullable<DesignReview['differences']> = []
  for (const { id, metrics } of before) {
    if (rejected && !rejected.includes(id)) continue
    for (const metric of defects) {
      const prior = metrics[metric]
      const value = current.get(id)?.[metric]
      if (prior == null || value == null) continue
      if (rejected ? value > prior : value < prior)
        result.push({ id, metric, before: prior, after: value })
    }
  }
  return result.slice(0, 66)
}

async function compare<T extends NativeCanvasSnapshot>(
  task: PageReview<T>,
  request: DesignReview,
  best: ReviewFrame,
  boxes: AuthoringRenderBox[]
) {
  let candidate = await prepareImage(task, undefined, best.detailId)
  if (!task.current() || !candidate || candidate.original !== best.original) return
  if (candidate.image.pixels === best.image.pixels && candidate.image.width === best.image.width)
    return { same: true } as const

  // The proposal already consumed its image. Renew the exact incumbent pixels
  // under a fresh single-use grant, even if a model call outlived the old ticket.
  const { round, width, height } = request
  const gains = differences(task.boxes, boxes)
  for (let attempt = 0; attempt < 2; attempt++) {
    if (attempt) candidate = await prepareImage(task, candidate)
    if (!task.current() || !candidate) return
    const baseline = await prepareImage(task, best)
    if (!task.current() || !baseline) return
    const reply = await askReviewer(task, [], {
      boxes,
      previewId: candidate.previewId,
      detailId: candidate.detailId,
      designer: {
        round,
        width,
        height,
        items: [],
        canvas: {},
        beforeId: baseline.previewId,
        differences: gains
      }
    })
    if (!task.current()) return
    const verdict = reply?.visualDecision
    if (verdict && ['before', 'after'].includes(verdict.choice)) {
      return { same: false, verdict, candidate, gains } as const
    }
  }
}

function propose<T extends NativeCanvasSnapshot>(
  space: ReturnType<typeof designSpace<T>>,
  decision: DesignDecision,
  repairs: string[]
): DesignTrial<T> | DesignRejection {
  try {
    return space.trial(decision, repairs)
  } catch {
    // The mounted chart may support fewer settings than the original plan.
    return { feedback: 'invalid' }
  }
}

function signature(decision: DesignDecision, repairs: string[]) {
  return JSON.stringify([decision.edits, decision.canvas, repairs], (_, value) =>
    value && typeof value === 'object' && !Array.isArray(value)
      ? Object.fromEntries(Object.entries(value).sort(([a], [b]) => a.localeCompare(b)))
      : value
  )
}

interface Winner {
  distance?: ReturnType<typeof referenceColorCheck>
  frame: ReviewFrame
  reviewed: boolean
  refocused: boolean
}

type Result =
  | { status: 'satisfied' }
  | { status: 'unmeasured' }
  | { status: 'unavailable' }
  | { status: 'cancelled' }
  | { status: 'kept' | 'restored'; retry: DesignRejection }

// Only the winning page, its measurements and its own screenshot may advance
// together. A failed render or verdict restores the last winner before fallback.
async function evaluate<T extends NativeCanvasSnapshot>(
  task: PageReview<T>,
  request: DesignReview,
  trial: DesignTrial<T>,
  winner: Winner,
  targets: Set<string>
): Promise<Result> {
  const { current, progress } = task
  const after = await task.render(trial.draft, 'recheck')
  if (!current()) return { status: 'cancelled' }
  let issue: DesignRejection | undefined = after
    ? designRegression(task.base, task.boxes, trial.draft, after, trial.actions, task.grid) ??
      task.comparePlacement?.(trial.draft, after, differences(task.boxes, after).length > 0)
    : { feedback: 'unmeasured' }
  const compared = after && !issue ? await compare(task, request, winner.frame, after) : undefined
  if (!current()) return { status: 'cancelled' }
  if (
    compared &&
    !compared.same &&
    compared.verdict.choice === 'after' &&
    winner.distance &&
    winner.frame.original &&
    !compared.gains.length
  ) {
    const prior = winner.distance(winner.frame.image)
    const next = winner.distance(compared.candidate.image)
    // A global recolour away from the source cannot win a cosmetic pass.
    // Small changes and measured accessibility gains remain the model's call.
    if (prior != null && next != null && next > prior + Math.max(5, prior * 0.25))
      issue = { feedback: 'color' }
  }
  if (!issue && after && compared && !compared.same && compared.verdict.choice === 'after') {
    task.base = trial.draft
    task.boxes = after
    winner.frame = compared.candidate
    winner.reviewed = true
    winner.refocused = false
    progress.imageFindings = undefined
    const adjustments = (progress.adjustments ??= [])
    adjustments.push(...trial.actions.map(a => a.action))
    if (trial.layout) adjustments.push('designLayout')
    if (trial.style) adjustments.push('designStyle')
    advance(progress, 'keepDesign', compared.verdict.focus)
    return compared.verdict.satisfied
      ? { status: 'satisfied' }
      : { status: 'kept', retry: { feedback: compared.verdict.focus, priorChoice: 'after' } }
  }

  const restored = await task.render(task.base, 'restore')
  if (!current()) return { status: 'cancelled' }
  if (!restored) return { status: 'unmeasured' }
  task.boxes = restored
  if (issue) {
    const report =
      after && issue.affected && ['clipped', 'points', 'labels'].includes(issue.feedback)
        ? differences(restored, after, issue.affected)
        : undefined
    return { status: 'restored', retry: { ...issue, differences: report } }
  }
  if (!compared) return { status: 'unavailable' }
  if (compared.same) return { status: 'restored', retry: { feedback: 'repeat' } }
  winner.reviewed = true
  const improved = new Set(compared.gains.map(g => g.id))
  // A bundle can lose despite solving a real defect. Invite the designer to
  // isolate that benefit once on the same winner. Never apply a partial patch.
  if (!winner.refocused && improved.size && [...targets].some(id => !improved.has(id))) {
    winner.refocused = true
    return {
      status: 'restored',
      retry: { feedback: 'isolate', priorChoice: 'before', affected: [...improved] }
    }
  }
  return compared.verdict.satisfied
    ? { status: 'satisfied' }
    : { status: 'restored', retry: { feedback: compared.verdict.focus, priorChoice: 'before' } }
}

// A scaled screenshot may hide a skipped tick or text colliding with
// an inset. Recheck the winning native render before accepting approval.
function remainingDefect(
  boxes: AuthoringRenderBox[],
  checkReading: boolean
): DesignRejection | undefined {
  const missing = boxes.filter(
    b => b.metrics.rankSkipped || b.metrics.rankUnscaled || b.metrics.missingCategories
  )
  if (missing.length) return { feedback: 'labels', affected: missing.map(b => b.id) }
  const clipped = boxes.filter(
    b =>
      b.metrics.reportCollisions ||
      (b.metrics.reportOverflow ?? 0) > 1 ||
      (checkReading && readingIssue(b.metrics))
  )
  if (clipped.length) return { feedback: 'clipped', affected: clipped.map(b => b.id) }
}

export async function designGeneratedPage<T extends NativeCanvasSnapshot>(
  task: PageReview<T>,
  initial: ReviewFrame
) {
  const { progress, current, grid } = task
  const winner: Winner = {
    distance: referenceColorCheck(task.reference),
    frame: initial,
    reviewed: false,
    refocused: false
  }
  const remainingSpace = () => spaceFeedback(pageCoverage(task.base, task.reference, grid))
  let feedback: DesignRejection | undefined = remainingSpace()
  let setbacks = 0
  let invalidProposals = 0
  let tried = false
  const finishOrRecheck = () => {
    feedback = remainingDefect(task.boxes, !!task.reference?.placed) ?? remainingSpace()
    if (!feedback) {
      progress.reviewStop = 'satisfied'
      return true
    }
    if (++setbacks >= maxSetbacks) {
      progress.reviewStop = 'stable'
      return true
    }
    advance(progress, 'reviseDesign', feedback.feedback)
    return false
  }
  // Compare proposals relative to the winning baseline. Model property order does
  // not matter and a previously rejected trial need not be rendered again.
  const seen = new Set<string>()
  const changed = () => !!progress.adjustments?.length
  const unavailable = () => {
    if (!winner.reviewed) return 'fallback' as const
    progress.reviewStop = 'unavailable'
    progress.outcome = changed() ? 'improved' : 'discarded'
  }

  const alternative = alternateComposition(task)
  if (alternative) {
    const { trial, targets, request } = alternative
    advance(progress, 'tryComposition')
    const result = await evaluate(task, request, trial, winner, targets)
    if (!current() || result.status === 'cancelled') return
    if (result.status === 'unavailable') return unavailable()
    if (result.status === 'unmeasured') {
      progress.reviewStop = 'unavailable'
      progress.outcome = 'unmeasured'
      return
    }
    // A choice between two arrangements does not approve the content.
    // Still perform a full review on the winning render, including local defects.
  }

  for (let round = 1; round <= maxRounds && current(); round++) {
    progress.reviewRound = round
    const space = designSpace(
      task.base,
      task.boxes,
      round,
      grid,
      task.fixedFont,
      task.fixedLayoutIds,
      feedback,
      task.anchors,
      task.reference
    )
    progress.choices = space.options.length
    const frame = round === 1 && !alternative ? initial : await prepareImage(task, winner.frame)
    if (!current()) return
    if (!frame) return unavailable()
    const plan = await askReviewer(task, space.options, {
      previewId: frame.previewId,
      detailId: frame.detailId,
      designer: space.request
    })
    if (!current()) return
    let decision = plan?.visualDecision
    if (decision?.choice === 'revise' && decision.revision) {
      const { reason, componentId, control } = decision.revision
      feedback = {
        feedback: reason,
        affected: componentId ? [componentId] : [],
        control,
        attempted: feedback?.attempted
      }
      advance(progress, 'reviseDesign', reason)
      // Invalid envelopes never produced a trial. Budget them separately from
      // valid designs the reviewer or the renderer actually rejected.
      if (++invalidProposals < maxSetbacks) continue
      return unavailable()
    }
    if (!decision || decision.choice !== 'current') {
      if (feedback?.feedback === 'invalid') return unavailable()
      feedback = { feedback: 'invalid', attempted: feedback?.attempted }
      advance(progress, 'reviseDesign', feedback.feedback)
      continue
    }
    invalidProposals = 0
    let repairs = plan?.visualRepairs ?? []
    let key = signature(decision, repairs)
    if (task.reference?.placed && (decision.satisfied || seen.has(key))) {
      const fixes = referenceRepairs(
        task.reference,
        task.boxes,
        space.request,
        space.options,
        !!grid
      )
      for (const candidate of fixes) {
        const next: DesignDecision = {
          choice: 'current',
          focus: 'readability',
          satisfied: false,
          canvas: {},
          edits: candidate.edits
        }
        const alternate = signature(next, candidate.repairs)
        if (seen.has(alternate)) continue
        decision = next
        repairs = candidate.repairs
        key = alternate
        break
      }
    }
    if (decision.satisfied) {
      if (finishOrRecheck()) break
      continue
    }
    const trial = seen.has(key)
      ? ({ feedback: 'repeat' } as const)
      : propose(space, decision, repairs)
    seen.add(key)
    if ('feedback' in trial) {
      feedback = trial
    } else {
      tried = true
      const targets = new Set(decision.edits.map(edit => edit.id))
      for (const action of trial.actions) for (const id of action.targets) targets.add(id)
      const result = await evaluate(task, space.request, trial, winner, targets)
      if (result.status === 'cancelled') return
      if (result.status === 'unavailable') return unavailable()
      if (result.status === 'unmeasured') {
        progress.outcome = 'unmeasured'
        return
      }
      if (result.status === 'satisfied') {
        if (finishOrRecheck()) break
        continue
      }
      feedback = result.retry
      if (result.status === 'kept') {
        seen.clear()
        setbacks = 0
        continue
      }
    }
    // Only carry a verified proposal rejected on this exact baseline. Never
    // echo malformed model output, stale identifiers or a previous winner.
    const { edits, canvas } = decision
    if (edits.length || Object.keys(canvas).length)
      feedback = { ...feedback, attempted: { edits, canvas } }
    if (++setbacks >= maxSetbacks) {
      progress.reviewStop = 'stable'
      break
    }
    advance(progress, 'reviseDesign', feedback.feedback)
  }
  if (!current()) return
  progress.reviewStop ??= 'limit'
  progress.outcome = changed() ? 'improved' : tried ? 'discarded' : 'unchanged'
}
