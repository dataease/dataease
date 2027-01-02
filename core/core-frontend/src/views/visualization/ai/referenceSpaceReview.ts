import { cloneDeep } from 'lodash-es'
import { syncShapeItemStyle } from '@/utils/style'
import { rememberVerifiedGrid } from '@/utils/dashboardGridPosition'
import type { AuthoringRenderBox } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { PageReference } from './referenceSelection'
import type { PageReview } from './renderReviewRequest'
import { advance } from './authoringProgress'
import { followReference } from './referenceReview'
import { geometry } from './referenceAlignment'
import { applyScreenBounds } from './referenceGroups'
import { inStrip, stretch, uncovered, type OpenSpace } from './referenceCoverage'
import { bottom, right, type Bounds } from './referenceZones'
import { outsideAnchor, validComposition, type ReviewGrid } from './renderComposition'
import { designRegression } from './renderRepairs'

type Footprint = { id: string; box: Bounds; members: string[] }

// A full-canvas picture is not content. Count only attached groups that own
// a data view, plus the native readings not already represented by a group.
export function pageCoverage(page: NativeCanvasSnapshot, ref?: PageReference, grid?: ReviewGrid) {
  if (
    !ref?.picture ||
    !ref.placed?.size ||
    ref.requestedPlacement ||
    ref.design.mode !== 'layout' ||
    !ref.design.features.includes('layout')
  )
    return
  const items = new Map(page.componentData.map(c => [c.id, geometry(c, grid)]))
  const width = grid?.columns ?? page.canvasStyleData.width
  const height = grid
    ? Math.max(
        Math.ceil(width / 2),
        ...Array.from(items.values(), bottom),
        ...Array.from(ref.placed.values(), bottom)
      )
    : page.canvasStyleData.height
  if (!(width > 0 && height > 0)) return
  const normalize = (b: Bounds) => ({
    x: (b.x * 1000) / width,
    y: (b.y * 1000) / height,
    w: (b.w * 1000) / width,
    h: (b.h * 1000) / height
  })
  const footprints: Footprint[] = []
  const body = new Set<string>()
  let top = 0
  for (const [id, slot] of ref.placed) {
    const b = items.get(id)
    if (!b) return
    if (slot.role === 'header' || slot.role === 'query') {
      if (b.y < height * 0.25) top = Math.max(top, bottom(normalize(b)))
    } else body.add(id)
  }
  for (const [id, members] of ref.assemblies ?? []) {
    const b = items.get(id)
    if (!b || !members.some(key => body.has(key))) continue
    footprints.push({ id, members, box: normalize(b) })
    for (const key of members) body.delete(key)
  }
  for (const id of body) footprints.push({ id, members: [], box: normalize(items.get(id)!) })
  // A deliberately generated focal illustration is occupied space. Plain
  // backgrounds and detached decorative underlays still do not count.
  const focus = ref.focalImage && items.get(ref.focalImage)
  const boxes = footprints.map(f => f.box)
  if (focus) boxes.push(normalize(focus))
  const gaps = uncovered(ref.picture, boxes, Math.max(55, top), true)
  return { width, height, footprints, gaps, normalize }
}
type Coverage = NonNullable<ReturnType<typeof pageCoverage>>

// Return component ids, never captions, so the existing design reviewer
// can resolve affected parents to aliases in this exact native snapshot.
export function spaceFeedback(view?: Coverage) {
  const gap = view?.gaps[0]
  if (!view || !gap) return
  const affected = view.footprints.filter(f => inStrip(f.box, gap)).map(f => f.id)
  return { feedback: 'gap' as const, affected }
}

export function worseCoverage(before: Coverage, next: Coverage) {
  if (next.gaps.length > before.gaps.length) return true
  return next.gaps.some(
    g =>
      !before.gaps.some(
        b =>
          b.side === g.side &&
          b.axis === g.axis &&
          g.end - g.start <= b.end - b.start + 2 &&
          g.start < b.end &&
          b.start < g.end
      )
  )
}

// Compare the same neighbouring edges on both sides of a repair. Report
// length along one axis (not area) and exclude the header from a top gap.
function spaceChange(view: Coverage, next: Coverage, gap: OpenSpace) {
  const { axis, side, start, end, strip } = gap
  const maxEdge = axis === 'x' ? right : bottom
  const byId = new Map(next.footprints.map(f => [f.id, f.box]))
  const members = view.footprints.filter(f => inStrip(f.box, gap))
  const leading = side === 'left' || side === 'top'
  const trailing = side === 'right' || side === 'bottom'
  const previous = members.filter(f => maxEdge(f.box) <= start + 1)
  const following = members.filter(f => f.box[axis] >= end - 1)
  if ((!leading && !previous.length) || (!trailing && !following.length)) return
  const length = (get: (item: Footprint) => Bounds) => {
    const from = leading ? strip[axis] : Math.max(...previous.map(f => maxEdge(get(f))))
    const to = trailing ? maxEdge(strip) : Math.min(...following.map(f => get(f)[axis]))
    return Math.round(Math.max(0, to - from)) / 10
  }
  const before = length(f => f.box)
  const after = length(f => byId.get(f.id) ?? f.box)
  if (after < before) return { axis, before, after }
}

// Resolving a whole-page band can reveal a narrower hole in one column.
// Require a smaller total and a real reduction along the original edges.
// Only this deterministic reflow may do this. A model trial still may not
// introduce a new gap, and any remaining hole blocks automatic delivery.
function gapArea(view: Coverage) {
  return view.gaps.reduce(
    (sum, g) => sum + (g.end - g.start) * (g.axis === 'x' ? g.strip.h : g.strip.w),
    0
  )
}

function candidate<T extends NativeCanvasSnapshot>(
  task: PageReview<T>,
  view: Coverage,
  gap: OpenSpace,
  partial: boolean
) {
  const { base, grid, fixedLayoutIds, reference: ref } = task
  const { width, height } = view
  const members = view.footprints.filter(f => inStrip(f.box, gap))
  if (!ref || !members.length) return
  const gutter = grid ? 0 : 12
  // If stretching all the way to the reference margin clips a label, leave
  // a little more breathing room. Both attempts must remove the defect.
  let target = gap
  if (partial) {
    const inset = Math.min(36, (gap.end - gap.start) * 0.2)
    if (gap.side === 'left' || gap.side === 'top') target = { ...gap, start: gap.start + inset }
    else if (gap.side !== 'inside') target = { ...gap, end: gap.end - inset }
  }
  const project = stretch(
    target,
    members.map(f => f.box),
    partial && gap.side === 'inside' ? gutter + 32 : gutter
  )
  if (!project) return
  const active = new Set(members.flatMap(f => [f.id, ...f.members]))
  const remap = (box: Bounds) => {
    const b = project(view.normalize(box))
    const x = Math.round((b.x * width) / 1000),
      y = Math.round((b.y * height) / 1000)
    return {
      x,
      y,
      w: Math.round((right(b) * width) / 1000) - x,
      h: Math.round((bottom(b) * height) / 1000) - y
    }
  }
  const changed = new Set<string>()
  const draft = cloneDeep(base)
  for (const c of draft.componentData) {
    if (!active.has(c.id)) continue
    const from = geometry(c, grid)
    const b = remap(from)
    if (b.x === from.x && b.y === from.y && b.w === from.w && b.h === from.h) continue
    changed.add(c.id)
    const anchor = task.anchors?.get(c.id)
    if (
      c.isLock ||
      c.freeze ||
      c.style.rotate ||
      (anchor
        ? outsideAnchor(anchor, (from.x + from.w / 2) / width, (b.x + b.w / 2) / width)
        : fixedLayoutIds?.has(c.id)) ||
      ref.anchoredTitles?.has(c.id)
    )
      return
    if (grid) {
      Object.assign(c, { x: b.x + 1, y: b.y + 1, sizeX: b.w, sizeY: b.h })
      syncShapeItemStyle(c, grid.cell.width, grid.cell.height)
    } else applyScreenBounds(c, b)
  }
  if (!grid && ref.ornaments?.size) {
    const linked = followReference(ref, base, draft)
    for (const c of draft.componentData) {
      if (!linked.has(c.id) || !changed.has(ref.ornaments.get(c.id)!.owner)) continue
      if (c.isLock || c.freeze || c.style.rotate || fixedLayoutIds?.has(c.id)) return
      active.add(c.id)
      changed.add(c.id)
    }
  }
  if (!validComposition(draft, base, grid)) return
  const next = pageCoverage(draft, ref, grid)
  if (!next || next.gaps.length > view.gaps.length || gapArea(next) >= gapArea(view) * 0.98) return
  const space = spaceChange(view, next, gap)
  if (!space || space.before - space.after < 5) return
  if (grid) rememberVerifiedGrid(draft.canvasStyleData, 'canvas-main', draft.componentData)
  // Re-base only verified placements for this preview. Keep the original
  // design and the generation receipt untouched for retries and undo.
  const accept = () => {
    for (const c of draft.componentData) {
      if (!active.has(c.id)) continue
      const b = geometry(c, grid)
      const original = ref.placed?.get(c.id)
      if (original) ref.placed?.set(c.id, { ...original, ...b })
      if (ref.frames?.has(c.id)) ref.frames.set(c.id, b)
      const limit = ref.limits?.get(c.id)
      if (limit) ref.limits?.set(c.id, remap(limit))
    }
  }
  return { draft, accept, changed, space }
}

// The preview is rendered in design pixels even when the editor is zoomed.
// Reject stale DOM measurements before updating any reference anchors.
function matchesPreview(
  page: NativeCanvasSnapshot,
  changed: Set<string>,
  boxes: AuthoringRenderBox[],
  grid?: ReviewGrid
) {
  const samples = new Map(boxes.map(b => [b.id, b]))
  const { width, height } = grid?.cell ?? { width: 1, height: 1 }
  return page.componentData.every(c => {
    if (!changed.has(c.id)) return true
    const b = geometry(c, grid)
    const row = samples.get(c.id)
    return (
      row &&
      Math.abs(b.x * width - row.x) <= 1 &&
      Math.abs(b.y * height - row.y) <= 1 &&
      Math.abs(b.w * width - row.width) <= 1 &&
      Math.abs(b.h * height - row.height) <= 1
    )
  })
}

// This pass may overrule a misplaced original anchor. It is separate from
// free model edits, which remain bounded and cannot bypass the same checks.
export async function repairCoverage<T extends NativeCanvasSnapshot>(task: PageReview<T>) {
  const { progress, current, grid, reference } = task
  let attempts = 0
  const maxTrials = 6
  while (current() && attempts < maxTrials) {
    const view = pageCoverage(task.base, reference, grid)
    if (!view?.gaps.length) return
    advance(progress, 'reflowReference')
    let kept = false
    for (const gap of view.gaps) {
      for (const partial of [false, true]) {
        const trial = candidate(task, view, gap, partial)
        if (!trial) continue
        attempts++
        const after = await task.render(trial.draft, 'recheck')
        if (!current()) return
        if (
          after &&
          matchesPreview(trial.draft, trial.changed, after, grid) &&
          !designRegression(task.base, task.boxes, trial.draft, after, [], grid)
        ) {
          trial.accept()
          task.base = trial.draft
          task.boxes = after
          const fixes = (progress.spaceRepairs ??= [])
          fixes.push({ side: gap.side, count: trial.changed.size, space: trial.space })
          progress.referenceRestored = true
          kept = true
          break
        }
        const restored = await task.render(task.base, 'restore')
        if (!current() || !restored) return
        task.boxes = restored
        if (attempts >= maxTrials) return
      }
      if (kept) break
    }
    if (!kept) return
  }
}
