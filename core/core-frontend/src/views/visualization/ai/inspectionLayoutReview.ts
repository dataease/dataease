import type {
  AuthoringCanvasType,
  AuthoringCheckLayout,
  AuthoringLayoutCandidate,
  AuthoringLayoutRect,
  AuthoringLayoutSuggestion
} from '@/api/visualization/authoringTypes'
import { useI18n } from '@/hooks/web/useI18n'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { inspectableComponents, type InspectionLocation } from './inspectionPeers'
import { inspectGridCoverage } from './inspectionGridCoverage'
import {
  fitsInspectionLayer,
  hasWritableGeometry,
  inspectionGeometry,
  inspectionLayerSize,
  inspectionLayoutRole,
  syncPeerPosition,
  usesInspectionGrid,
  validPeerLayout,
  type InspectionLayoutMember as Member,
  type InspectionRect as Rect
} from './inspectionPeerLayout'

const idOf = (member: Member) => String(member.location.item.id)
const axes = {
  x: { cross: 'y', size: 'w', depth: 'h' },
  y: { cross: 'x', size: 'h', depth: 'w' }
} as const
type Axis = keyof typeof axes
type Pair = { first: Member; second: Member; gap: number; role: string }
const edges = ['x', 'y', 'w', 'h'] as const
const equalRect = (a: Rect, b: Rect) => edges.every(key => Math.abs(a[key] - b[key]) < 0.00001)
const rounded = (value: number) => Math.round(value * 1000000) / 1000000

function wireRect(member: Member, grid: boolean, rect = member.rect): AuthoringLayoutRect {
  const origin = grid ? 1 : 0
  return {
    id: idOf(member),
    x: rounded(rect.x - origin),
    y: rounded(rect.y - origin),
    w: rounded(rounded(rect.x - origin + rect.w) - rounded(rect.x - origin)),
    h: rounded(rounded(rect.y - origin + rect.h) - rounded(rect.y - origin))
  }
}

function reviewRole(canvas: NativeCanvasSnapshot, member: Member, gridFill = false) {
  const { item } = member.location
  if (
    item.isPlugin ||
    canvas.canvasViewInfo[item.id]?.isPlugin ||
    Number(item.style?.opacity) === 0
  )
    return
  const role = inspectionLayoutRole(canvas, member.location)
  if (role === 'chart' || role === 'table' || role === 'quota' || (gridFill && role === 'VQuery'))
    return role
}

// Identify adjacent cards from their visible spans, even when their sizes differ considerably.
// An intervening sidebar, filter, or other component breaks the pair.
function pairsAlong(canvas: NativeCanvasSnapshot, layer: Member[], axis: Axis) {
  const { cross, size, depth } = axes[axis]
  const pairs: Pair[] = []
  const cards = layer
    .map(member => ({ member, role: reviewRole(canvas, member) }))
    .filter(entry => entry.role)
    .sort((a, b) => a.member.rect[axis] - b.member.rect[axis])
  for (const [index, a] of cards.entries()) {
    const left = a.member.rect
    for (const b of cards.slice(index + 1)) {
      if (a.role !== b.role) continue
      const right = b.member.rect
      const start = left[axis] + left[size]
      const gap = right[axis] - start
      if (gap < -0.00001) continue
      const top = Math.max(left[cross], right[cross])
      const bottom = Math.min(left[cross] + left[depth], right[cross] + right[depth])
      const smaller = Math.min(left[depth], right[depth])
      const larger = Math.max(left[depth], right[depth])
      const centered =
        Math.abs(left[cross] + left[depth] / 2 - right[cross] - right[depth] / 2) <= smaller * 0.35
      // A small chart centered beside a much taller chart can still belong to the same row.
      if (bottom - top < smaller * 0.55 || (bottom - top < larger * 0.55 && !centered)) continue
      if (
        gap > 0 &&
        layer.some(
          ({ rect }) =>
            rect !== left &&
            rect !== right &&
            rect[axis] >= start - 0.00001 &&
            rect[axis] + rect[size] <= right[axis] + 0.00001 &&
            rect[cross] < bottom &&
            rect[cross] + rect[depth] > top
        )
      )
        continue
      pairs.push({ first: a.member, second: b.member, role: a.role, gap })
    }
  }
  return pairs
}

// The nearest aligned pair covering the same span supplies actual left/right edges and gutter.
function parallelReference(pair: Pair, pairs: Pair[], axis: Axis, limit: number) {
  const { cross, size, depth } = axes[axis]
  const a = pair.first.rect,
    b = pair.second.rect
  const span = b[axis] + b[size] - a[axis]
  let best: Pair | undefined
  let nearest = Infinity
  for (const ref of pairs) {
    if (ref === pair || ref.role !== pair.role || ref.gap > limit) continue
    const c = ref.first.rect,
      d = ref.second.rect
    if (
      Math.abs(c[axis] - a[axis]) > span * 0.25 ||
      Math.abs(d[axis] + d[size] - b[axis] - b[size]) > span * 0.25 ||
      Math.abs(c[cross] - d[cross]) > Math.min(c[depth], d[depth]) * 0.12 ||
      Math.max(c[size], d[size]) > Math.min(c[size], d[size]) * 1.4
    )
      continue
    const start = Math.max(a[cross], b[cross])
    const end = Math.min(a[cross] + a[depth], b[cross] + b[depth])
    const refStart = Math.min(c[cross], d[cross])
    const refEnd = Math.max(c[cross] + c[depth], d[cross] + d[depth])
    const gap = Math.max(start - refEnd, refStart - end)
    if (gap >= -0.00001 && gap < nearest && gap < Math.max(a[depth], b[depth]) * 2) {
      nearest = gap
      best = ref
    }
  }
  return best
}

/** Native grid rectangles use origin 1; all wire rectangles use 0. Only complete layers
 * are eligible, since an omitted obstacle could make an apparent gap unsafe to fill. */
function* measuredLayers(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  visibleIds?: Set<string>
) {
  const locations = inspectableComponents(canvas, type)
  const transparent = new Set(
    locations.filter(loc => Number(loc.item.style?.opacity) === 0).map(loc => loc.item)
  )
  for (const loc of locations) {
    if (transparent.has(loc.parent)) transparent.add(loc.item)
  }
  const measured = inspectionGeometry(canvas, type, locations)
  const byLayer = new Map<string, Member[]>()
  for (const member of measured) {
    const key = member.location.canvasId
    if (!byLayer.has(key)) byLayer.set(key, [])
    byLayer.get(key)!.push(member)
  }
  let remaining = 128
  for (const [id, layer] of byLayer) {
    if (transparent.has(layer[0].location.parent)) continue
    // Excluding invisible catalog entries from evidence must not erase obstacles or references.
    if (layer.length !== locations.filter(loc => loc.canvasId === id).length) continue
    if (layer.some(member => visibleIds && !visibleIds.has(idOf(member)))) continue
    if (layer.length > remaining) continue
    const grid = usesInspectionGrid(layer[0].location, type)
    const native = inspectionLayerSize(canvas, layer[0].location)
    const width = grid
      ? 18 * (Number(canvas.canvasStyleData.dashboard?.matrixBase) || 4)
      : native.width
    const height = grid ? Math.max(...layer.map(({ rect }) => rect.y - 1 + rect.h)) : native.height
    if (![width, height].every(value => Number.isFinite(value) && value > 0)) continue
    const items = layer.map(member => wireRect(member, grid))
    // A large-screen backdrop can extend beyond the canvas. It remains an obstacle/evidence;
    // proposed target rectangles are independently bounded by fitsInspectionLayer.
    if (items.some(r => !edges.every(key => Number.isFinite(r[key])) || r.w <= 0 || r.h <= 0))
      continue
    const evidence: AuthoringCheckLayout['layers'][number] = {
      unit: grid ? 'grid' : 'px',
      width: rounded(width),
      height: rounded(height),
      items
    }
    remaining -= layer.length
    yield { layer, grid, width, height, evidence }
  }
}

/** The model's first pass sees only source geometry from the same snapshot as the directory. */
export function captureInspectionLayout(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  visibleIds: Set<string>,
  viewport?: { columns: number; rows: number }
): AuthoringCheckLayout {
  const layers = Array.from(measuredLayers(canvas, type, visibleIds), ({ layer, evidence }) => {
    if (type === 'dataV') {
      return {
        ...evidence,
        writableIds: layer.filter(member => modelLayoutWritable(canvas, type, member)).map(idOf)
      }
    }
    if (
      !viewport ||
      evidence.unit !== 'grid' ||
      layer[0].location.canvasId !== 'canvas-main' ||
      viewport.columns !== evidence.width ||
      !Number.isSafeInteger(viewport.rows) ||
      viewport.rows <= 0 ||
      viewport.rows > evidence.width
    )
      return evidence
    return {
      ...evidence,
      viewportRows: viewport.rows,
      writableIds: layer.filter(member => modelLayoutWritable(canvas, type, member)).map(idOf)
    }
  })
  return { modelFirst: true, layers, candidates: [] }
}

function modelLayoutWritable(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  member: Member
) {
  const { location, rect } = member
  return (
    (type === 'dataV' || location.canvasId === 'canvas-main') &&
    !!reviewRole(canvas, member, true) &&
    hasWritableGeometry(canvas, location, type, rect, true)
  )
}

export function buildInspectionLayout(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  visibleIds?: Set<string>,
  targetIds?: Set<string>,
  modelFirst = false
): AuthoringCheckLayout {
  const result: AuthoringCheckLayout = { layers: [], candidates: [] }
  const proposals: { score: number; candidate: AuthoringLayoutCandidate }[] = []
  for (const { layer, grid, width, height, evidence } of measuredLayers(canvas, type, visibleIds)) {
    result.layers.push(evidence)
    // The rest of a focused layer still provides edges and obstacles. In a grid, fitting
    // only the named cards can fill an edge cell without redistributing their neighbors.
    const writable = (member: Member) =>
      (!targetIds || targetIds.has(idOf(member))) &&
      hasWritableGeometry(canvas, member.location, type, member.rect, true)
    let preservedGutters: Map<Member, Member> | undefined
    if (grid) {
      preservedGutters = inspectGridCoverage(
        layer,
        width,
        member => reviewRole(canvas, member, true),
        writable,
        (changes, refs) => {
          const changed = changes.filter(({ member, rect }) => !equalRect(member.rect, rect))
          if (!changed.length || changed.length > 8) return false
          const gain = changed.reduce(
            (sum, { member, rect }) => sum + rect.w * rect.h - member.rect.w * member.rect.h,
            0
          )
          const final = new Map(changed.map(({ member, rect }) => [idOf(member), rect]))
          // A grid fill may redistribute occupied cells between adjacent cards, but it
          // must not move an existing hole elsewhere. The final rectangles are disjoint.
          const coversOriginal = changed.every(
            ({ member: { rect: old } }) =>
              changed.reduce(
                (area, { rect }) =>
                  area +
                  Math.max(0, Math.min(old.x + old.w, rect.x + rect.w) - Math.max(old.x, rect.x)) *
                    Math.max(0, Math.min(old.y + old.h, rect.y + rect.h) - Math.max(old.y, rect.y)),
                0
              ) ===
              old.w * old.h
          )
          if (
            gain <= 0 ||
            !coversOriginal ||
            !changed.every(
              ({ member, rect }) =>
                writable(member) && fitsInspectionLayer(canvas, type, member, rect, layer, final)
            )
          )
            return false
          proposals.push({
            score: 4 + gain / (width * height),
            candidate: {
              id: '',
              kind: 'fillGrid',
              references: refs.slice(0, 8).map(idOf),
              placements: changed.map(({ member, rect }) => wireRect(member, true, rect))
            }
          })
          return true
        },
        modelFirst
          ? members => {
              const kind = (member: Member) =>
                canvas.canvasViewInfo[idOf(member)]?.type || member.location.item.innerType
              return members.every(member => kind(member) === kind(members[0]))
            }
          : undefined
      )
    }

    for (const axis of ['x', 'y'] as const) {
      const { cross, size, depth } = axes[axis]
      const pairs = pairsAlong(canvas, layer, axis)
      for (const pair of pairs) {
        const cards = [pair.first, pair.second]
        const [a, b] = cards.map(m => m.rect)
        const span = b[axis] + b[size] - a[axis]
        const limit = Math.max(grid ? 2 : 20, Math.min(a[size], b[size]) * 0.16)
        const broadGap =
          pair.gap > limit &&
          pair.gap > span * 0.09 &&
          (axis !== 'x' || preservedGutters?.get(pair.first) !== pair.second)
        const reference = parallelReference(pair, pairs, axis, limit)
        const start = Math.min(a[cross], b[cross])
        const end = Math.max(a[cross] + a[depth], b[cross] + b[depth])
        const stagger = Math.max(
          Math.abs(a[cross] - b[cross]),
          Math.abs(a[cross] + a[depth] - b[cross] - b[depth])
        )
        const crossMismatch =
          stagger >= Math.max(grid ? 2 : 16, Math.min(a[depth], b[depth]) * 0.17)
        const sizeMismatch =
          reference && Math.max(a[size], b[size]) > Math.min(a[size], b[size]) * 1.5
        if (!broadGap && !crossMismatch && !sizeMismatch) continue
        const next = cards.map(({ rect }) => ({ ...rect }))
        // A term such as “whitespace” may describe intentional separation: offer a candidate only,
        // never apply it by proximity. In a repeated row use the native edges of its reference.
        if (reference && (broadGap || sizeMismatch)) {
          for (const [i, other] of [reference.first, reference.second].entries()) {
            next[i][axis] = other.rect[axis]
            next[i][size] = other.rect[size]
          }
        } else if (broadGap) {
          const gutter = grid ? 0 : Math.min(16, Math.round(span * 0.025))
          const available = pair.gap - gutter
          const first = grid ? Math.floor(available / 2) : rounded(available / 2)
          next[0][size] += first
          next[1][axis] -= available - first
          next[1][size] += available - first
        }
        if (crossMismatch || broadGap) {
          for (const rect of next) {
            rect[cross] = start
            rect[depth] = end - start
          }
        }
        const changed = cards
          .map((member, i) => ({ member, rect: next[i] }))
          .filter(({ member, rect }) => !equalRect(member.rect, rect))
        if (!changed.length) continue
        const final = new Map(changed.map(({ member, rect }) => [idOf(member), rect]))
        if (
          !changed.every(
            ({ member, rect }) =>
              writable(member) && fitsInspectionLayer(canvas, type, member, rect, layer, final)
          )
        )
          continue
        const placements = changed.map(({ member, rect }) => wireRect(member, grid, rect))
        const refs = reference ? [reference.first, reference.second] : cards
        proposals.push({
          score: (broadGap ? pair.gap / span : 0) + stagger / (end - start) + (reference ? 0.2 : 0),
          candidate: {
            id: '',
            kind: broadGap ? 'closeGap' : 'balanceSize',
            references: refs.map(idOf),
            placements
          }
        })
      }
    }
  }
  proposals.sort(
    (a, b) => b.score - a.score || b.candidate.placements.length - a.candidate.placements.length
  )
  for (const { candidate } of proposals) {
    // Different row/column references can reach the same final chart rectangles.
    // Keep a partial adjustment only when it offers a distinct result.
    const covered = result.candidates.some(prior =>
      candidate.placements.every(target =>
        prior.placements.some(p => p.id === target.id && edges.every(key => p[key] === target[key]))
      )
    )
    if (covered) continue
    result.candidates.push({ ...candidate, id: 'g' + (result.candidates.length + 1) })
    if (result.candidates.length === 48) break
  }
  return result
}

export function validInspectionLayout(
  before: NativeCanvasSnapshot,
  after: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  changedIds: string[]
) {
  return validPeerLayout(before, after, type, changedIds, true)
}

/** Resolve the complete set of proposed rectangles together. Neighbors moved by the same
 * proposal vacate their old cells; every other component remains an obstacle. */
function layoutMoves(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  candidate: AuthoringLayoutCandidate,
  locations: InspectionLocation[],
  members: Member[]
) {
  const modeled = candidate.kind === 'modelGrid' || candidate.kind === 'modelScreen'
  if (!candidate.placements.length || candidate.placements.length > (modeled ? 32 : 8)) return
  const directory = new Map(members.map(m => [idOf(m), m]))
  const moves: { member: Member; grid: boolean; rect: Rect }[] = []
  for (const p of candidate.placements) {
    const member = directory.get(p.id)
    if (!member) return
    const grid = usesInspectionGrid(member.location, type)
    if (modeled) {
      if ((candidate.kind === 'modelGrid') !== grid || !modelLayoutWritable(canvas, type, member))
        return
    } else if (
      !reviewRole(canvas, member, grid && candidate.kind === 'fillGrid') ||
      !hasWritableGeometry(canvas, member.location, type, member.rect, true)
    )
      return
    const origin = grid ? 1 : 0
    const rect = { x: p.x + origin, y: p.y + origin, w: p.w, h: p.h }
    if (!Object.values(rect).every(Number.isFinite) || rect.w <= 0 || rect.h <= 0) return
    moves.push({ member, grid, rect })
  }
  const layerId = moves[0].member.location.canvasId
  const layer = members.filter(m => m.location.canvasId === layerId)
  const final = new Map(moves.map(p => [idOf(p.member), p.rect]))
  if (
    final.size !== moves.length ||
    layer.length !== locations.filter(l => l.canvasId === layerId).length ||
    !moves.every(
      ({ member, rect }) =>
        member.location.canvasId === layerId &&
        fitsInspectionLayer(canvas, type, member, rect, layer, final)
    )
  )
    return
  return moves
}

/** The server signs model-authored placements in wire coordinates. Recheck them against
 * the exact layer it was allowed to inspect and the same native constraints used to apply. */
export function modelLayoutCandidates(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  layers: AuthoringCheckLayout['layers'],
  suggestions: AuthoringLayoutSuggestion[]
): AuthoringLayoutCandidate[] {
  if (!suggestions.length) return []
  const locations = inspectableComponents(canvas, type)
  const members = inspectionGeometry(canvas, type, locations)
  const candidates: AuthoringLayoutCandidate[] = []
  for (const { candidateId, placements, references = [] } of suggestions) {
    if (!placements?.length || candidates.some(c => c.id === candidateId)) continue
    const layer = layers.find(l => l.writableIds?.includes(placements[0].id))
    if (
      !layer?.writableIds ||
      (type === 'dashboard' && (layer.unit !== 'grid' || !layer.viewportRows)) ||
      (type === 'dataV' && layer.unit !== 'px') ||
      !placements.every(p => layer.writableIds.includes(p.id)) ||
      placements.some(
        p =>
          p.y + p.h >
          (layer.viewportRows
            ? Math.max(layer.height, layer.viewportRows) + layer.viewportRows * placements.length
            : layer.height + 0.000001)
      ) ||
      !references.every(id => layer.items.some(p => p.id === id))
    )
      continue
    const candidate: AuthoringLayoutCandidate = {
      id: candidateId,
      kind: layer.unit === 'grid' ? 'modelGrid' : 'modelScreen',
      references,
      placements
    }
    if (layoutMoves(canvas, type, candidate, locations, members)) candidates.push(candidate)
  }
  return candidates
}

/** Validate and materialize all placements on the preview clone before committing any change. */
export function applyInspectionLayout(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  candidate: AuthoringLayoutCandidate,
  gridCell?: (canvasId: string) => { width: number; height: number }
) {
  const conflict = () => Error(useI18n('ai_authoring').t('review.conflict'))
  const locations = inspectableComponents(canvas, type)
  const members = inspectionGeometry(canvas, type, locations)
  const moves = layoutMoves(canvas, type, candidate, locations, members)
  if (!moves) throw conflict()
  const proposals = moves.map(({ member, grid, rect }) => {
    const cell = grid
      ? gridCell?.(member.location.canvasId) || {
          width: member.location.item.style.width / member.rect.w,
          height: member.location.item.style.height / member.rect.h
        }
      : undefined
    if (cell && ![cell.width, cell.height].every(n => Number.isFinite(n) && n > 0)) throw conflict()
    return { member, grid, rect, cell }
  })
  for (const { member, grid, rect, cell } of proposals) {
    const { location } = member
    if (grid) Object.assign(location.item, { x: rect.x, y: rect.y, sizeX: rect.w, sizeY: rect.h })
    else
      Object.assign(location.item.style, {
        left: rect.x,
        top: rect.y,
        width: rect.w,
        height: rect.h
      })
    syncPeerPosition(location, type, cell, true)
  }
}
