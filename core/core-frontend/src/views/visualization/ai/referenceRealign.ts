import { cloneDeep } from 'lodash-es'
import { syncShapeItemStyle } from '@/utils/style'
import { rememberVerifiedGrid } from '@/utils/dashboardGridPosition'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { PageReference } from './referenceSelection'
import type { PageReview } from './renderReviewRequest'
import { applyScreenBounds } from './referenceGroups'
import { validComposition, type ReviewGrid } from './renderComposition'
import { designRegression } from './renderRepairs'
import { alignment, geometry, difference } from './referenceAlignment'

// A lost placement can be recovered even if the image reviewer times out.
// Only restore geometry from this draft's compilation. Keep every native
// binding, title, filter, style, resource id and the component order intact.
export function restoredPlacement<T extends NativeCanvasSnapshot>(
  ref: PageReference,
  page: T,
  grid?: ReviewGrid,
  fixed?: ReadonlySet<string>
) {
  if (!ref.placed?.size || !ref.sourceRegions?.size) return
  const before = alignment(ref, page, grid)
  if (!before) return
  const draft = cloneDeep(page)
  let changed = false
  for (const c of draft.componentData) {
    const target = grid ? ref.placed.get(c.id) : ref.frames?.get(c.id)
    if (!target || difference(target, geometry(c, grid)) < 0.5) continue
    if (fixed?.has(c.id) || c.isLock || c.freeze || c.style.rotate) return
    changed = true
    if (grid) {
      Object.assign(c, { x: target.x + 1, y: target.y + 1, sizeX: target.w, sizeY: target.h })
      syncShapeItemStyle(c, grid.cell.width, grid.cell.height)
    } else applyScreenBounds(c, target)
  }
  if (!changed) return
  const next = alignment(ref, draft, grid)
  if (!next || next.mean > before.mean + 2 || next.peak > before.peak + 3) return
  if (
    before.mean - next.mean < 12 &&
    before.peak - next.peak < 35 &&
    next.affected.length >= before.affected.length
  )
    return
  // The initial supported stacking is known for a full compiled screen.
  // Never take an unknown new component along when recovering that snapshot.
  if (!grid) {
    const frames = ref.frames
    if (
      !frames ||
      frames.size !== draft.componentData.length ||
      draft.componentData.some(c => !frames.has(c.id))
    )
      return
  }
  if (!validComposition(draft, page, grid)) return
  if (grid) rememberVerifiedGrid(draft.canvasStyleData, 'canvas-main', draft.componentData)
  return draft
}

export async function realignReference<T extends NativeCanvasSnapshot>(task: PageReview<T>) {
  const ref = task.reference
  if (!ref?.placed?.size) return
  const candidate = restoredPlacement(ref, task.base, task.grid, task.fixedLayoutIds)
  if (!candidate) return
  const boxes = await task.render(candidate, 'recheck')
  if (!task.current()) return
  if (boxes && !designRegression(task.base, task.boxes, candidate, boxes, [], task.grid)) {
    task.base = candidate
    task.boxes = boxes
    task.progress.referenceRestored = true
    return
  }
  const restored = await task.render(task.base, 'restore')
  if (task.current() && restored) task.boxes = restored
}
