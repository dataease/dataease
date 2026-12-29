import { isEqual } from 'lodash-es'
import type { AuthoringRenderOption } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { prepareRenderRepairs } from './renderRepairs'
import { prepareImage, askReviewer, type PageReview } from './renderReviewRequest'
import { designGeneratedPage } from './visualDesignAgent'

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
  const maxPasses = 6
  let remainingTrials = 12
  let restored = false
  let unavailable = false
  let replay = task.previous
  progress.imageFindings = undefined
  progress.reviewStage = undefined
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
  progress.reviewRound = 1
  const frame = await prepareImage(task)
  if (!current()) return
  if (frame) {
    progress.reviewMode = 'image'
    const result = await designGeneratedPage(task, frame)
    if (!current() || result !== 'fallback') return
    progress.reviewMode = 'fallback'
    progress.imageFindings = undefined
    replay = undefined
  }
  const imageRounds = progress.reviewMode === 'fallback' ? progress.reviewRound : 0
  for (let pass = 1; pass <= maxPasses; pass++) {
    if (!current()) return
    if (remainingTrials < 1) break
    const repairs = prepareRenderRepairs(
      task.base,
      task.boxes,
      task.grid,
      task.fixedFont,
      task.fixedLayoutIds
    )
    progress.reviewRound = imageRounds + (imageRounds && !repairs ? pass - 1 : pass)
    progress.choices = repairs?.options.length ?? 0
    let selected: string[] | undefined
    if (repairs) {
      if (replay?.length) {
        const matched = repairs.match(replay)
        if (matched.length) selected = matched
      }
      if (!selected) {
        if (progress.reviewMode !== 'fallback') progress.reviewMode = 'text'
        selected = (await askReviewer(task, repairs.options))?.visualRepairs
      }
    }
    replay = undefined
    if (!current()) return
    if (!repairs) {
      if (progress.reviewMode === 'fallback' && !accepted.length) unavailable = true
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
      if (remainingTrials < 1) break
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
      changed = true
      break
    }
    if (!changed) {
      progress.reviewStop = remainingTrials ? 'stable' : 'limit'
      break
    }
  }
  if (!current()) return
  progress.reviewStop ??= 'limit'
  if (accepted.length) progress.outcome = 'improved'
  else if (restored) progress.outcome = 'discarded'
  else progress.outcome = unavailable ? 'unavailable' : 'unchanged'
  return accepted.length || !unavailable ? accepted : undefined
}
