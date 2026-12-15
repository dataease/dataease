import type { AuthoringCanvasType } from '@/api/visualization/authoringTypes'
import { isScreenDecoration } from './screenLayers'
import { useI18n } from '@/hooks/web/useI18n'
import { getComponentRotatedStyle, syncShapeItemStyle } from '@/utils/style'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { dashboardLayerItems, validDashboardGrid } from './dashboardGridValidation'
import {
  inspectableComponents,
  type InspectionLocation,
  type PeerDifference,
  type PeerFinding,
  type PeerGroup
} from './inspectionPeers'

type Rect = { x: number; y: number; w: number; h: number }
type Member = { location: InspectionLocation; rect: Rect }
type Axis = 'x' | 'y'
const sizeOf = (axis: Axis) => (axis === 'x' ? 'w' : 'h')
const near = (a: number, b: number) => Math.abs(a - b) < 0.00001
const idOf = (location: InspectionLocation) => String(location.item.id)
const isGrid = (location: InspectionLocation, type: AuthoringCanvasType) =>
  type === 'dashboard' && location.parent?.component !== 'Group'

function dimensions(canvas: NativeCanvasSnapshot, location: InspectionLocation) {
  const { parent } = location
  const style = parent ? parent.style : canvas.canvasStyleData
  return {
    width: Number(style?.width),
    height:
      Number(style?.height) -
      (parent && parent.component !== 'Group' && style?.showTabTitle ? 46 : 0)
  }
}

function hasProportions({ parent, item }: InspectionLocation) {
  const ratios = item.groupStyle
  return (
    parent && ratios && ['left', 'top', 'width', 'height'].every(k => Number.isFinite(ratios[k]))
  )
}

function rectangle(
  canvas: NativeCanvasSnapshot,
  location: InspectionLocation,
  type: AuthoringCanvasType
): Rect | undefined {
  const { item } = location
  if (isGrid(location, type)) {
    const { x, y, sizeX: w, sizeY: h } = item
    if ([x, y, w, h].every(n => Number.isSafeInteger(n) && n > 0)) return { x, y, w, h }
    return
  }
  let style = item.style
  if (hasProportions(location)) {
    const { width, height } = dimensions(canvas, location)
    const group = item.groupStyle
    style = {
      ...style,
      left: group.left * width,
      top: group.top * height,
      width: group.width * width,
      height: group.height * height
    }
  }
  if (
    !style ||
    ![style.left, style.top, style.width, style.height].every(Number.isFinite) ||
    style.width <= 0 ||
    style.height <= 0
  )
    return
  const {
    left: x,
    top: y,
    width: w,
    height: h
  } = getComponentRotatedStyle({ ...style, rotate: Number(style.rotate) || 0 })
  return { x, y, w, h }
}

function role(canvas: NativeCanvasSnapshot, { item }: InspectionLocation) {
  if (
    (item.component !== 'Picture' && isScreenDecoration(item.component)) ||
    ['Group', 'DeTabs', 'DeScreen'].includes(item.component) ||
    Number(item.style?.rotate)
  )
    return
  if (item.component !== 'UserView') return item.component
  const kind = canvas.canvasViewInfo[item.id]?.type || item.innerType
  if (['indicator', 'gauge', 'liquid'].includes(kind)) return 'quota'
  if (kind?.startsWith('table-') || kind === 't-heatmap') return 'table'
  if (['rich-text', 'picture-group', 'VQuery'].includes(kind)) return kind
  return 'chart'
}

const overlapLength = (a: Rect, b: Rect, axis: Axis) =>
  Math.min(a[axis] + a[sizeOf(axis)], b[axis] + b[sizeOf(axis)]) - Math.max(a[axis], b[axis])

const overlaps = (a: Rect, b: Rect) =>
  overlapLength(a, b, 'x') > 0.00001 && overlapLength(a, b, 'y') > 0.00001

const overlapArea = (a: Rect, b: Rect) =>
  Math.max(0, overlapLength(a, b, 'x')) * Math.max(0, overlapLength(a, b, 'y'))

function comparable(a: Rect, b: Rect, cross: Axis) {
  return (
    (['w', 'h'] as const).every(
      key => Math.max(a[key], b[key]) <= 1.5 * Math.min(a[key], b[key])
    ) && overlapLength(a, b, cross) >= 0.7 * Math.max(a[sizeOf(cross)], b[sizeOf(cross)])
  )
}

function collectBands(
  members: Member[],
  direction: PeerGroup['direction'],
  groups: PeerGroup[],
  layer: Member[],
  minimum: 2 | 3
) {
  const along = direction === 'row' ? 'x' : 'y'
  const cross = along === 'x' ? 'y' : 'x'
  const length = sizeOf(along)
  const bands: Member[][] = []
  for (const member of [...members].sort(
    (a, b) => a.rect[cross] - b.rect[cross] || a.rect[along] - b.rect[along]
  )) {
    const band = bands.find(peers => comparable(peers[0].rect, member.rect, cross))
    if (band) band.push(member)
    else bands.push([member])
  }
  for (const band of bands) {
    if (band.length < minimum) continue
    let run: Member[] = []
    const finish = () => {
      if (run.length >= minimum) groups.push({ direction, members: run.map(m => m.location) })
      run = []
    }
    for (const member of band.sort((a, b) => a.rect[along] - b.rect[along])) {
      const previous = run[run.length - 1]
      if (previous) {
        const end = previous.rect[along] + previous.rect[length]
        const gap = member.rect[along] - end
        // A section heading, a different chart role or another intervening component breaks the run.
        const divided =
          gap > 0 &&
          layer.some(
            ({ rect }) =>
              rect[along] >= end &&
              rect[along] + rect[length] <= member.rect[along] &&
              overlapLength(rect, member.rect, cross) > 0 &&
              overlapLength(rect, previous.rect, cross) > 0
          )
        if (gap < -0.00001 || gap > Math.min(previous.rect[length], member.rect[length]) || divided)
          finish()
      }
      run.push(member)
    }
    finish()
  }
}

/** Only adjacent, comparable peers in the same native layer can establish a visual baseline. */
export function inspectionPeerGroups(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  locations: InspectionLocation[],
  minimum: 2 | 3 = 3
): PeerGroup[] {
  const layers = new Map<string, Member[]>()
  for (const location of locations) {
    const rect = rectangle(canvas, location, type)
    if (!rect) continue
    const members = layers.get(location.canvasId) || []
    members.push({ location, rect })
    layers.set(location.canvasId, members)
  }
  const groups: PeerGroup[] = []
  for (const layer of layers.values()) {
    const roles = new Map<string, Member[]>()
    for (const member of layer) {
      const key = role(canvas, member.location)
      if (!key) continue
      const members = roles.get(key) || []
      members.push(member)
      roles.set(key, members)
    }
    for (const members of roles.values()) {
      // Overlapping peer cards are a layered composition rather than adjacent repeated cards.
      const adjacent = members.filter(
        member => !members.some(other => other !== member && overlaps(member.rect, other.rect))
      )
      collectBands(adjacent, 'row', groups, layer, minimum)
      collectBands(adjacent, 'column', groups, layer, minimum)
    }
  }
  return groups
}

const inside = (rect: Rect, outer: Rect) =>
  rect.x >= outer.x - 0.00001 &&
  rect.y >= outer.y - 0.00001 &&
  rect.x + rect.w <= outer.x + outer.w + 0.00001 &&
  rect.y + rect.h <= outer.y + outer.h + 0.00001

function writablePosition(
  canvas: NativeCanvasSnapshot,
  loc: InspectionLocation,
  type: AuthoringCanvasType,
  rect: Rect,
  allowResize = false
) {
  if (loc.locked || Number(loc.item.style?.rotate) || Number(loc.parent?.style?.rotate))
    return false
  if (isGrid(loc, type)) return true
  if (!loc.parent) return true
  // Nested containers can have additional scale/rotation. Require an unambiguous mapping
  // between the rendered proportional geometry and the editor's stored pixel geometry.
  if (
    (type === 'dashboard' && !(allowResize && loc.parent.component === 'Group')) ||
    (loc.parent.canvasId && loc.parent.canvasId !== 'canvas-main') ||
    !hasProportions(loc)
  )
    return false
  const { left, top, width, height } = loc.item.style
  const bounds = dimensions(canvas, loc)
  return (
    bounds.width > 0 &&
    bounds.height > 0 &&
    near(left, rect.x) &&
    near(top, rect.y) &&
    near(width, rect.w) &&
    near(height, rect.h)
  )
}

function safeMove(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  target: Member,
  next: Rect,
  siblings: Member[],
  nextRects?: Map<string, Rect>
) {
  const grid = isGrid(target.location, type)
  const { width, height } = dimensions(canvas, target.location)
  const bounds = grid
    ? {
        x: 1,
        y: 1,
        w: 18 * (Number(canvas.canvasStyleData.dashboard?.matrixBase) || 4),
        h: Number.MAX_SAFE_INTEGER - 1
      }
    : { x: 0, y: 0, w: width, h: height }
  if (!inside(next, bounds)) return false
  if (grid) {
    // The visible review directory intentionally omits hidden components. Use the
    // complete native matrix for collisions without exposing them to the model.
    const { canvasId, tabs } = target.location
    const tab = tabs.at(-1)
    const items = tab
      ? tab.container.propValue.find(page => String(page.name) === tab.name)?.componentData
      : canvas.componentData
    if (!Array.isArray(items)) return false
    const projected = dashboardLayerItems(items, canvasId).map(item => {
      const id = String(item.id)
      const rect = id === idOf(target.location) ? next : nextRects?.get(id)
      return rect ? { id, x: rect.x, y: rect.y, sizeX: rect.w, sizeY: rect.h } : item
    })
    return validDashboardGrid(projected, bounds.w)
  }
  return siblings.every(member => {
    if (
      member.location.canvasId !== target.location.canvasId ||
      member.location.item.id === target.location.item.id
    )
      return true
    const other = nextRects?.get(idOf(member.location)) || member.rect
    if (!overlaps(next, other)) return true
    return (
      type === 'dataV' &&
      (isScreenDecoration(member.location.item.component) ||
        isScreenDecoration(target.location.item.component) ||
        overlapArea(next, other) <= overlapArea(target.rect, member.rect) + 1e-6)
    )
  })
}

function measurable(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  locations: InspectionLocation[]
) {
  return locations.flatMap(location => {
    const rect = rectangle(canvas, location, type)
    return rect ? [{ location, rect }] : []
  })
}

/** Revalidate the complete selected geometry, so separately safe proposals cannot introduce a combined collision. */
export function validPeerLayout(
  before: NativeCanvasSnapshot,
  after: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  changedIds: string[],
  allowResize = false
) {
  if (!changedIds.length) return true
  const original = inspectableComponents(before, type)
  const final = inspectableComponents(after, type)
  const members = measurable(before, type, original)
  const old = new Map(members.map(m => [idOf(m.location), m]))
  const updated = new Map(measurable(after, type, final).map(m => [idOf(m.location), m]))
  const nextRects = new Map([...updated].map(([id, member]) => [id, member.rect]))
  const layers = new Set(changedIds.map(id => old.get(id)?.location.canvasId))
  // Unknown geometry or a changed layer membership makes collision checks inconclusive.
  const complete = (loc: InspectionLocation) => {
    if (!layers.has(loc.canvasId)) return true
    const id = idOf(loc)
    return (
      old.get(id)?.location.canvasId === loc.canvasId &&
      updated.get(id)?.location.canvasId === loc.canvasId
    )
  }
  if (!original.every(complete) || !final.every(complete)) return false
  return changedIds.every(id => {
    const prior = old.get(id)
    const next = updated.get(id)
    return (
      !!prior &&
      !!next &&
      !next.location.locked &&
      (allowResize || (near(prior.rect.w, next.rect.w) && near(prior.rect.h, next.rect.h))) &&
      writablePosition(before, prior.location, type, prior.rect, allowResize) &&
      safeMove(after, type, prior, next.rect, members, nextRects)
    )
  })
}

/** Keep the native editor and preview in agreement when a grid or proportional position changes. */
export function syncPeerPosition(
  loc: InspectionLocation,
  type: AuthoringCanvasType,
  cell?: { width: number; height: number },
  resize = false
) {
  const { item, parent } = loc
  if (isGrid(loc, type)) {
    const width = cell?.width || item.style.width / item.sizeX
    const height = cell?.height || item.style.height / item.sizeY
    if (width > 0 && height > 0) syncShapeItemStyle(item, width, height)
  } else if (parent && hasProportions(loc)) {
    const height =
      parent.style.height - (parent.component !== 'Group' && parent.style.showTabTitle ? 46 : 0)
    item.groupStyle.left = item.style.left / parent.style.width
    item.groupStyle.top = item.style.top / height
    if (resize) {
      item.groupStyle.width = item.style.width / parent.style.width
      item.groupStyle.height = item.style.height / height
    }
  }
}

export {
  dimensions as inspectionLayerSize,
  isGrid as usesInspectionGrid,
  measurable as inspectionGeometry,
  role as inspectionLayoutRole,
  safeMove as fitsInspectionLayer,
  writablePosition as hasWritableGeometry
}
export type { Rect as InspectionRect, Member as InspectionLayoutMember }

type Observation = {
  member: Member
  axis: Axis
  value: number
  before: number[]
  after: number[]
  key: string
  refs: Member[]
}
function repeatedEdge(members: Member[], axis: Axis, trailing: boolean) {
  const byValue = new Map<number, Member[]>()
  const size = sizeOf(axis)
  for (const member of members) {
    const raw = member.rect[axis] + (trailing ? member.rect[size] : 0)
    const key = Math.round(raw * 1000) / 1000
    const refs = byValue.get(key) || []
    refs.push(member)
    byValue.set(key, refs)
  }
  return [...byValue.entries()].find(
    ([, refs]) => refs.length >= 2 && refs.length * 2 > members.length
  )
}

function edgeObservations(
  members: Member[],
  axis: Axis,
  anchored: Set<string>,
  observations: Observation[]
) {
  for (const trailing of [false, true]) {
    const baseline = repeatedEdge(members, axis, trailing)
    if (!baseline) continue
    const [edge, refs] = baseline
    for (const member of members) {
      const current = member.rect[axis] + (trailing ? member.rect[sizeOf(axis)] : 0)
      if (refs.includes(member)) anchored.add(idOf(member.location) + ':' + axis)
      else
        observations.push({
          member,
          axis,
          value: member.rect[axis] + edge - current,
          before: [current],
          after: [edge],
          key:
            axis === 'x'
              ? trailing
                ? 'align_right'
                : 'align_left'
              : trailing
              ? 'align_bottom'
              : 'align_top',
          refs
        })
    }
  }
}

function gapObservations(members: Member[], axis: Axis, observations: Observation[]) {
  if (members.length < 4) return
  const gaps = members
    .slice(1)
    .map((m, i) => m.rect[axis] - members[i].rect[axis] - members[i].rect[sizeOf(axis)])
  for (let i = 1; i < members.length - 1; i++) {
    const left = gaps[i - 1],
      right = gaps[i]
    if (near(left, right)) continue
    const gap = (left + right) / 2
    // Both gaps surrounding the candidate must become equal to a repeated/independent native gap.
    const proven = gaps
      .map((v, n) => (n !== i - 1 && n !== i && near(v, gap) ? n : -1))
      .filter(n => n >= 0)
    if (proven.length * 2 <= gaps.length - 2) continue
    const refs = [...new Set([i - 1, i + 1, ...proven.flatMap(n => [n, n + 1])])].map(
      n => members[n]
    )
    const member = members[i]
    observations.push({
      member,
      axis,
      value: member.rect[axis] + gap - left,
      before: [left, right],
      after: [gap, gap],
      key: axis === 'x' ? 'gap_x' : 'gap_y',
      refs
    })
  }
}

export function inspectPeerLayout(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  groups: PeerGroup[],
  locations: InspectionLocation[]
): PeerFinding[] {
  const members = measurable(canvas, type, locations)
  const directory = new Map(members.map(m => [idOf(m.location), m]))
  const observations: Observation[] = []
  const anchored = new Set<string>()
  for (const group of groups) {
    const lane = group.members.map(loc => directory.get(idOf(loc))).filter((m): m is Member => !!m)
    if (lane.length < 3) continue
    const row = group.direction === 'row'
    edgeObservations(lane, row ? 'y' : 'x', anchored, observations)
    gapObservations(lane, row ? 'x' : 'y', observations)
  }
  const { t } = useI18n('ai_authoring')
  const candidates = new Map<string, Observation>()
  for (const obs of observations) {
    const key = idOf(obs.member.location) + ':' + obs.axis
    const existing = candidates.get(key)
    // Conflicting edge/gap baselines or movement away from a proven aligned edge require author judgment.
    if (existing && !near(existing.value, obs.value)) anchored.add(key)
    else if (!existing) candidates.set(key, obs)
  }
  const findings = new Map<string, PeerFinding>()
  for (const [key, obs] of candidates) {
    const { member, axis, value } = obs
    const { location, rect } = member
    const grid = isGrid(location, type)
    if (anchored.has(key) || (grid && !Number.isInteger(value))) continue
    const delta = Math.abs(value - rect[axis])
    if (delta < 1 || delta > (grid ? 1 : Math.min(16, Math.max(2, rect[sizeOf(axis)] * 0.12))))
      continue
    const manual =
      !writablePosition(canvas, location, type, rect) ||
      locations.some(loc => loc.canvasId === location.canvasId && !directory.has(idOf(loc))) ||
      !safeMove(canvas, type, member, { ...rect, [axis]: value }, members)
    const show = (n: number) => {
      // Grid positions start at 1. For a trailing edge show the last occupied cell.
      const coordinate =
        grid && (obs.key === 'align_bottom' || obs.key === 'align_right') ? n - 1 : n
      const rounded = Math.round(coordinate * 100) / 100
      return grid ? t('peer_grid_value', { n: rounded }) : rounded + ' px'
    }
    const difference: PeerDifference = {
      property: obs.key,
      label: t('peer_' + obs.key),
      before: obs.before.map(show).join(' / '),
      after: obs.after.map(show).join(' / '),
      referenceIds: obs.refs.map(ref => idOf(ref.location)),
      scope: 'component',
      path: grid ? [axis] : ['style', axis === 'x' ? 'left' : 'top'],
      value,
      position: true,
      manual
    }
    const id = idOf(location)
    const result = findings.get(id) || { target: location, differences: [] }
    result.differences.push(difference)
    findings.set(id, result)
  }
  return [...findings.values()]
}
