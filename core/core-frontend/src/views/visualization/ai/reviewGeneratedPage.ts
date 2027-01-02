import { compactDashboardReadings } from './dashboardReadingLayout'
import { isEqual } from 'lodash-es'
import type { AuthoringRenderOption } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { fitReadingErrors, needsPlotHeight, readableAfter } from './creationReading'
import { advance } from './authoringProgress'
import { alternateComposition, improvedReadings } from './compositionComparison'
import { designRegression, prepareRenderRepairs } from './renderRepairs'
import { prepareImage, askReviewer, type PageReview } from './renderReviewRequest'
import { designGeneratedPage } from './visualDesignAgent'
import { realignReference } from './referenceRealign'
import { pageCoverage, repairCoverage, spaceFeedback, worseCoverage } from './referenceSpaceReview'
import { checkReference } from './referenceReview'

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

// A positive review cannot override missing category labels, touching
// ticks or a wrapped currency unit. Test only the final native view, and
// restore it if a trial does not fix an actual defect.
async function verifyReadings<T extends NativeCanvasSnapshot>(task: PageReview<T>) {
  if (task.reference || task.context.plan || task.fixedFont || !task.allowReadingFit) return
  // An automatic left/centre/right anchor constrains horizontal position.
  // Vertical reflow keeps that anchor. Author-fixed rows stay pinned.
  const fitLayout = Array.from(task.fixedLayoutIds ?? []).every(
    id => !task.grid && task.anchors?.has(id)
  )
  for (let attempt = 0; attempt < 2; attempt++) {
    const readings = task.readings
    let targets = task.boxes
    const candidate = () =>
      fitReadingErrors(task.base, targets, readings, task.grid, fitLayout, task.fixedLayoutIds)
    let page = candidate()
    if (!page) return
    let after = await task.render(page, 'recheck')
    if (!task.current()) return
    // Growing a dashboard row can enlarge an adjacent ring until its
    // percentages wrap. Fit only the affected labels using the new bounds,
    // then compare the entire row against the original before accepting it.
    if (after && fitLayout && task.grid) {
      const wrapped = after.filter(box => {
        if (!box.metrics.brokenLabels) return false
        const prior = task.boxes.find(item => item.id === box.id)
        return (
          prior &&
          !prior.metrics.brokenLabels &&
          (prior.height !== box.height || prior.width !== box.width)
        )
      })
      const fitted = wrapped.length && fitReadingErrors(page, wrapped, [], task.grid, true)
      if (fitted) {
        page = fitted
        after = await task.render(page, 'recheck')
        if (!task.current()) return
      }
    }
    if (after && !readableAfter(task.boxes, after, page.canvasViewInfo, readings)) {
      // Reject only the offending charts first. A dense time axis must
      // not prevent an unrelated number or ranking from being repaired.
      const measured = new Map(after.map(box => [box.id, box]))
      const views = page.canvasViewInfo
      targets = task.boxes.filter(box => {
        const result = measured.get(box.id)
        return result && readableAfter([box], [result], views, readings)
      })
      const partial = candidate()
      if (partial && !isEqual(partial, page)) {
        page = partial
        after = await task.render(page, 'recheck')
        if (!task.current()) return
      }
    }
    const better =
      after &&
      readableAfter(task.boxes, after, page.canvasViewInfo, readings) &&
      task.boxes.some(box => {
        const { id, metrics } = box
        const next = after.find(b => b.id === id)?.metrics
        if (!next) return false
        if (
          !task.grid &&
          !metrics.visibleLabels &&
          next.visibleLabels &&
          readings?.some(h => h.id === id && h.tightRank && h.rankCount === next.visibleLabels)
        )
          return true
        if (
          (needsPlotHeight(box, task.base.canvasViewInfo[id]) ||
            (task.grid && readings?.some(hint => hint.id === id && hint.rankCount))) &&
          (next.plotHeight ?? 0) >= (metrics.plotHeight ?? 0) + 10
        )
          return true
        return (
          [
            'numberOverflow',
            'tickCollisions',
            'rankSkipped',
            'rankUnscaled',
            'missingCategories',
            'brokenLabels'
          ] as const
        ).some(key => (next[key] || 0) < (metrics[key] || 0))
      })
    if (!better) {
      const restored = await task.render(task.base, 'restore')
      if (restored && task.current()) task.boxes = restored
      return
    }
    const moved = !isEqual(page.componentData, task.base.componentData)
    task.base = page
    task.boxes = after
    task.progress.outcome = 'improved'
    const adjustments = (task.progress.adjustments ??= [])
    if (moved && !adjustments.includes('designLayout')) adjustments.push('designLayout')
    if (!adjustments.includes('designStyle')) adjustments.push('designStyle')
  }
}

async function fitDashboardViewport<T extends NativeCanvasSnapshot>(task: PageReview<T>) {
  if (
    !task.grid ||
    task.reference ||
    task.context.plan ||
    task.fixedFont ||
    task.fixedLayoutIds?.size ||
    !task.allowReadingFit
  )
    return
  const readings = task.readings ?? []
  const page = compactDashboardReadings(task.base, task.boxes, readings, task.grid)
  if (!page) return
  const after = await task.render(page, 'recheck')
  if (!task.current()) return
  if (
    after &&
    readableAfter(task.boxes, after, page.canvasViewInfo, readings) &&
    task.boxes.every(
      ({ id, metrics }) =>
        (after.find(b => b.id === id)?.metrics.visibleLabels ?? 0) >= (metrics.visibleLabels ?? 0)
    )
  ) {
    task.base = page
    task.boxes = after
    task.progress.outcome = 'improved'
    const adjustments = (task.progress.adjustments ??= [])
    if (!adjustments.includes('designLayout')) adjustments.push('designLayout')
    return
  }
  const restored = await task.render(task.base, 'restore')
  if (restored && task.current()) task.boxes = restored
}

// The renderer supplies a fresh cancellation signal and capture for every pass.
// A trial may only replace the best snapshot after remeasuring all components.
// No intermediate change is applied to the editor or recorded in undo history.
export async function reviewGeneratedPage<T extends NativeCanvasSnapshot>(task: PageReview<T>) {
  const { progress } = task
  progress.referenceGap = undefined
  progress.referenceRestored = undefined
  progress.spaceRepairs = undefined
  // A selected template is an explicit design. An intentional overlap or
  // transparent artwork is never permission to reflow or restyle a component.
  if (task.reference?.native) {
    progress.measured = task.boxes.length
    progress.empty = task.boxes.filter(box => box.metrics.empty).length
    progress.outcome = task.boxes.length ? 'unchanged' : 'unmeasured'
    progress.reviewStop = 'measured'
    const fitted = task.styleReadings?.(task.base, task.boxes)
    if (fitted) {
      const after = await task.render(fitted, 'recheck')
      if (!task.current()) return
      if (
        after?.length === task.boxes.length &&
        after.filter(b => b.metrics.empty).length <= progress.empty
      ) {
        task.base = fitted
        task.boxes = after
        progress.outcome = 'improved'
        progress.adjustments = ['fitNumber']
      } else await task.render(task.base, 'restore')
    }
    return []
  }
  const actions = await review(task)
  if (!task.current()) return
  // A winning text or chart repair may remove the clipping that blocked
  // the first reflow. Only try again when the winning draft has changed.
  if (
    progress.adjustments?.length &&
    pageCoverage(task.base, task.reference, task.grid)?.gaps.length
  ) {
    const previous = task.base
    await repairCoverage(task)
    if (!task.current()) return
    if (previous !== task.base) progress.reviewStop = 'measured'
  }
  await verifyReadings(task)
  if (!task.current()) return
  await fitDashboardViewport(task)
  if (!task.current()) return
  if (progress.spaceRepairs?.length) {
    progress.outcome = 'improved'
    const adjustments = (progress.adjustments ??= [])
    if (!adjustments.includes('designLayout')) adjustments.unshift('designLayout')
  }
  const gap = pageCoverage(task.base, task.reference, task.grid)?.gaps[0]
  if (gap) {
    progress.referenceGap = gap.side
    if (progress.reviewStop === 'satisfied') progress.reviewStop = 'stable'
  }
  return actions
}

async function review<T extends NativeCanvasSnapshot>(task: PageReview<T>) {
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
  await realignReference(task)
  if (!current()) return
  await repairCoverage(task)
  if (!current()) return
  // Row heights, label density and legends depend on the dimensions of
  // the winning layout. Applying measurements from the compressed first
  // render would leave whitespace inside a correctly resized table.
  const styled = task.styleReadings?.(task.base, task.boxes)
  if (styled) {
    const after = await task.render(styled, 'recheck')
    if (!current()) return
    if (after && readableAfter(task.boxes, after, styled.canvasViewInfo)) {
      task.base = styled
      task.boxes = after
      await repairCoverage(task)
      if (!current()) return
    } else {
      const restored = await task.render(task.base, 'restore')
      if (!restored || !current()) return
      task.boxes = restored
    }
  }
  const compare = checkReference(task)
  if (compare || task.reference?.placed?.size) {
    task.comparePlacement = (page, boxes, improves) => {
      const prior = pageCoverage(task.base, task.reference, task.grid)
      if (prior) {
        const next = pageCoverage(page, task.reference, task.grid)
        if (!next) return { feedback: 'unmeasured' }
        if (worseCoverage(prior, next)) return spaceFeedback(next)
        improves ||= next.gaps.length < prior.gaps.length
      }
      return compare?.(page, boxes, improves)
    }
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
  let betterLayout = false
  if (!frame) {
    const candidate = alternateComposition(task)
    if (candidate) {
      advance(progress, 'tryComposition')
      const draft = candidate.trial.draft
      const after = await task.render(draft, 'recheck')
      if (!current()) return
      if (
        after &&
        !designRegression(task.base, task.boxes, draft, after, [], task.grid) &&
        improvedReadings(task.boxes, after)
      ) {
        task.base = draft
        task.boxes = after
        betterLayout = true
        progress.adjustments = ['designLayout']
      } else {
        const restored = await task.render(task.base, 'restore')
        if (!current() || !restored) return
        task.boxes = restored
      }
    }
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
      task.fixedLayoutIds,
      false,
      task.reference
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
      if (!after || !repair.improves(after) || task.comparePlacement?.(repair.draft, after, true)) {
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
      progress.adjustments = [
        ...(betterLayout ? ['designLayout' as const] : []),
        ...accepted.map(o => o.action)
      ]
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
  if (accepted.length || betterLayout) progress.outcome = 'improved'
  else if (restored) progress.outcome = 'discarded'
  else progress.outcome = unavailable ? 'unavailable' : 'unchanged'
  return accepted.length || !unavailable ? accepted : undefined
}
