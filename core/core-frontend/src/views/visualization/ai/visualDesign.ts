import { cloneDeep, isEqual } from 'lodash-es'
import type {
  AuthoringRenderBox as Box,
  AuthoringRenderOption,
  DesignAnchor,
  DesignDecision,
  DesignFeedback,
  DesignRect,
  DesignReview,
  DesignStyle,
  NativeEditChange,
  NativeEditContext
} from '@/api/visualization/authoringTypes'
import { movableGroups, moveGroups } from './referenceGroups'
import { reportDesign } from './reportDesign'
import { fields, type Field } from './visualDesignFields'
import chartViewManager from '@/views/chart/components/js/panel'
import { syncShapeItemStyle } from '@/utils/style'
import { rememberVerifiedGrid } from '@/utils/dashboardGridPosition'
import { nativeEditable, nativeEditContext, applyNativeFields } from './nativeEdit'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { PageReference } from './referenceSelection'
import { referenceFill, followReference, protectReferenceReading } from './referenceReview'
import { outsideAnchor, validComposition, type ReviewGrid } from './renderComposition'
import { tableBandHeight } from './creationGeometry'
import { donutFloor } from './creationReading'
import { prepareRenderRepairs, readingSize } from './renderRepairs'
import { numberRatio } from './creationGeometry'
import { colorContrast } from './renderContrast'
import { headerInk } from '@/custom-component/de-decoration/page-header/headerInk'

type Tile = NativeCanvasSnapshot['componentData'][number]
type NativeItem = NativeEditContext['items'][number]
const color = (v: unknown): v is string => typeof v === 'string' && /^#[\da-f]{6}$/i.test(v)

function valid(field: Field, value: unknown): value is DesignStyle[string] {
  switch (field.kind) {
    case 'integer':
      return (
        typeof value === 'number' &&
        Number.isInteger(value) &&
        value >= field.min &&
        value <= field.max
      )
    case 'enum':
      return typeof value === 'string' && !!field.options?.includes(value)
    case 'boolean':
      return typeof value === 'boolean'
    case 'color':
      return color(value)
    case 'colors':
      return Array.isArray(value) && value.length > 0 && value.length <= 16 && value.every(color)
  }
}

// Only these numeric, enum and palette fields can cross the image-review boundary.
// The native editor catalog further restricts them to the current component and chart.
function present(
  context: NativeEditContext,
  fixedFont: boolean,
  item?: NativeItem,
  chart?: ChartObj,
  preserveFill = false
): DesignStyle {
  const controls =
    chart && item?.kind === 'UserView'
      ? chartViewManager.getChartView(chart.render, chart.type)?.propertyInner
      : undefined
  const basic = controls?.['basic-style-selector'] ?? controls?.['dual-basic-style-selector']
  const style: DesignStyle = {}
  for (const [key, field] of Object.entries(fields)) {
    if (field.scope === 'report' || (field.scope === 'canvasStyleData') !== !item) continue
    if (fixedFont && key.endsWith('Size') && key !== 'pointSize') continue
    if (key === 'palette' && chart?.customAttr?.basicStyle?.seriesColor?.length) continue
    if (item?.colorThreshold && ['palette', 'numberColor', 'unitColor'].includes(key)) continue
    const values = item
      ? field.scope === 'componentData'
        ? item.values
        : item.view
      : context.canvas
    const path = field.path
    if (!Object.hasOwn(values, path)) continue
    // Most views share one basicStyle object including inactive chart types' defaults.
    // Offer only selectors actually mounted by this renderer.
    if (
      path.startsWith('/customAttr/basicStyle/') &&
      !basic?.includes('all') &&
      !basic?.includes(path.split('/').at(-1))
    )
      continue
    if (key === 'xGrid' && !chart?.customStyle?.xAxis?.splitLine?.show) continue
    if (key === 'yGrid' && !chart?.customStyle?.yAxis?.splitLine?.show) continue
    if (['unitColor', 'unitSize'].includes(key)) {
      const indicator = chart?.customAttr?.indicator
      if (!indicator?.suffixEnable || (!indicator.suffix && !indicator.formatUnitAsSuffix)) continue
    }
    if (key === 'padding' && values['/commonBackground/innerPadding/mode'] !== 'uniform') continue
    if (key === 'corner' && values['/commonBackground/borderRadius/mode'] !== 'uniform') continue
    if (key === 'surface' && (preserveFill || !values['/commonBackground/backgroundColorSelect']))
      continue
    if (key === 'headingInk' && item?.chartType !== 'DePageHeader') continue
    const group = path.slice(0, path.lastIndexOf('/'))
    if (!path.endsWith('/show') && values[group + '/show'] === false) continue
    const raw = values[path]
    const value =
      field.kind === 'integer' && typeof raw === 'string' && /^\d+$/.test(raw) ? Number(raw) : raw
    if (valid(field, value)) style[key] = value
  }
  return style
}

function rect(tile: Tile, grid?: ReviewGrid): DesignRect {
  if (grid) return [tile.x - 1, tile.y - 1, tile.sizeX, tile.sizeY]
  const { left, top, width, height } = tile.style
  return [Math.round(left), Math.round(top), Math.round(width), Math.round(height)]
}

function linked(a: DesignRect, b: DesignRect) {
  return a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3]
}

export interface DesignRejection {
  feedback: DesignFeedback
  priorChoice?: DesignReview['priorChoice']
  attempted?: DesignReview['attempted']
  differences?: DesignReview['differences']
  control?: string
  affected?: string[]
}

// The native grid already draws its own gutters. If the proposed partition
// leaves an extra one-cell seam, extend only an edited edge as far as the
// nearest neighbour. Large gaps and overlaps go back to the model.
function closeGridSeams(tiles: Tile[], moved: Set<Tile>, grid: ReviewGrid) {
  const bottom = Math.max(...tiles.map(c => c.y + c.sizeY))
  for (const c of moved) {
    const right = c.x + c.sizeX
    const below = c.y + c.sizeY
    const nextX = Math.min(
      grid.columns + 1,
      ...tiles.filter(t => t.x >= right && t.y < below && t.y + t.sizeY > c.y).map(t => t.x)
    )
    if (nextX === right + 1) c.sizeX++
    const nextY = Math.min(
      bottom,
      ...tiles.filter(t => t.y >= below && t.x < c.x + c.sizeX && t.x + t.sizeX > c.x).map(t => t.y)
    )
    if (nextY === below + 1) c.sizeY++
    syncShapeItemStyle(c, grid.cell.width, grid.cell.height)
  }
}

// The whole-screen area tolerance is too coarse for a short row of KPIs.
// Keep an evenly spaced full-width strip flush when its cards stay together.
// Free-standing, overlaid or explicitly positioned emphasis cards stay independent.
function cardGap(tiles: Tile[], request: DesignReview, current: DesignRect[]) {
  const strips = new Map<number, number[]>()
  request.items.forEach(({ rect, fixed }, i) => {
    if (fixed || tiles[i].innerType !== 'indicator') return
    const row = strips.get(rect[1]) ?? []
    row.push(i)
    strips.set(rect[1], row)
  })
  const right = (r: DesignRect) => r[0] + r[2]
  for (const row of strips.values()) {
    if (row.length < 2) continue
    const prior = row.map(i => request.items[i].rect).sort((a, b) => a[0] - b[0])
    const first = prior[0]
    const end = right(prior[prior.length - 1])
    if (end - first[0] < request.width * 0.9) continue
    const gap = prior[1][0] - right(first)
    if (gap < 0 || gap > request.width * 0.03) continue
    if (
      prior.some(
        (r, i) =>
          r[3] !== first[3] ||
          Math.abs(r[2] - first[2]) > 1 ||
          (i > 0 && Math.abs(r[0] - right(prior[i - 1]) - gap) > 1)
      )
    )
      continue
    const next = row.map(i => current[i]).sort((a, b) => a[0] - b[0])
    if (next.some(r => r[1] !== next[0][1] || r[3] !== next[0][3])) continue
    // A genuine rearrangement can fill the rest of the band with a new peer.
    if (current.some((r, i) => !row.includes(i) && r[1] === next[0][1] && r[3] === next[0][3]))
      continue
    if (
      next[0][0] > first[0] + 1 ||
      right(next[next.length - 1]) < end - 1 ||
      next.some((r, i) => i > 0 && r[0] - right(next[i - 1]) > Math.max(2 * gap, gap + 8))
    )
      return row.map(i => request.items[i].id)
  }
}

function geometry(
  before: NativeCanvasSnapshot,
  draft: NativeCanvasSnapshot,
  request: DesignReview,
  grid?: ReviewGrid,
  regrouped?: ReadonlySet<string>,
  reference?: PageReference
): DesignRejection | undefined {
  const source = request.items
  const current = draft.componentData.map(c => rect(c, grid))
  let delta = 0
  for (const [i, box] of current.entries()) {
    const { id, fixed, anchor, rect: original } = source[i]
    const [x, y, w, h] = box
    if (isEqual(original, box)) continue
    // Group reflow is bounded by the original bands. Its inset layers are
    // checked against their own host and the full intersection graph below.
    if (regrouped?.has(id)) continue
    if (fixed) return { feedback: 'fixed', affected: [id] }
    if (
      box.some(value => !Number.isSafeInteger(value)) ||
      x < 0 ||
      y < 0 ||
      w <= 0 ||
      h <= 0 ||
      x + w > request.width ||
      y + h > request.height
    )
      return { feedback: 'bounds', affected: [id] }
    if (anchor) {
      const center = (x + w / 2) / request.width
      const previous = (original[0] + original[2] / 2) / request.width
      if (outsideAnchor(anchor, previous, center)) return { feedback: 'fixed', affected: [id] }
    }
    const tile = draft.componentData[i]
    const chart = tile.component === 'UserView' && tile.innerType !== 'indicator'
    const scale = grid?.cell ?? { width: 1, height: 1 }
    if (
      w < Math.min(original[2], (chart ? 220 : 108) / scale.width) ||
      h < Math.min(original[3], (chart ? 150 : 48) / scale.height)
    )
      return { feedback: 'small', affected: [id] }
    // Table scrollbars are not DOM clipping. Shrinking a short table can
    // hide half of its records even when the reduced screenshot looks tidy.
    if (chart && ['table-info', 'table-normal', 'table-pivot'].includes(tile.innerType)) {
      const floor = grid ? tableBandHeight(grid.columns, scale.height) : 240
      const compact = before.canvasViewInfo[id]?.customAttr?.tableCell?.tableItemHeight < 36
      if (h < (compact ? original[3] : Math.min(original[3], Math.ceil(floor / scale.height))))
        return { feedback: 'small', affected: [id] }
    }
    // Once a pie is height-bound, widening its card without adding any
    // height creates empty space at the expense of the neighbouring plot.
    if (
      grid &&
      ['pie', 'pie-donut'].includes(tile.innerType) &&
      w > original[2] * 1.15 &&
      h <= original[3] &&
      w * scale.width > 3.5 * h * scale.height
    )
      return { feedback: 'gap', affected: [id] }
    const hit = current.findIndex(
      (other, j) =>
        i !== j &&
        !reference?.assemblies?.get(id)?.includes(source[j].id) &&
        !(
          (reference?.limits?.has(id) || reference?.assemblies?.has(id)) &&
          reference.underlays?.has(source[j].id)
        ) &&
        linked(box, other)
    )
    if (hit !== -1) return { feedback: 'overlap', affected: [id, source[hit].id] }
    delta += w * h - original[2] * original[3]
  }
  if (!validComposition(draft, before, grid)) return { feedback: 'bounds' }
  if (!grid) {
    const affected = cardGap(before.componentData, request, current)
    if (affected) return { feedback: 'gap', affected }
  }
  // A long dashboard may become more compact, but never uncover part of
  // the first viewport. Native dashboard cells keep their height in full screen.
  const height = Math.max(...current.map(r => r[1] + r[3]))
  if (grid && height < Math.min(request.height, Math.floor(grid.columns / 2)))
    return { feedback: 'gap' }
  const minimum = grid
    ? request.width * (height - request.height)
    : -0.08 * request.width * request.height
  if (delta < minimum) return { feedback: 'gap' }
}

// Preserve the measured reading floor when a model changes an entire typography
// system. The model compares the actual normalized render, never the raw patch.
function legible(
  values: DesignStyle,
  offered: DesignStyle,
  box: Box,
  target: ReturnType<typeof readingSize>
) {
  const { titlePx, labelPx, numberPx, titleOverflow, numberOverflow } = box.metrics
  const result = { ...values }
  function protect(key: string, measured: number | undefined, minimum: number) {
    const prior = offered[key],
      proposed = values[key]
    if (measured && typeof prior === 'number' && typeof proposed === 'number' && proposed < prior) {
      result[key] = Math.max(proposed, Math.min(prior, Math.ceil((prior * minimum) / measured)))
    }
  }
  if (!titleOverflow) protect('titleSize', titlePx, target.titleSize)
  if (!numberOverflow) protect('numberSize', numberPx, box.height * numberRatio)
  for (const key of ['xSize', 'ySize', 'legendSize', 'labelSize'])
    protect(key, labelPx, target.labelSize)
  const floor = donutFloor(box.metrics)
  const { pieRadius, donutHole } = offered
  if (floor && typeof pieRadius === 'number' && typeof donutHole === 'number') {
    // Judge the width of the colored ring, not either radius in isolation.
    const radius =
      typeof result.pieRadius === 'number'
        ? Math.max(result.pieRadius, Math.min(pieRadius, floor.radius))
        : pieRadius
    const thickness = Math.min(floor.thickness, pieRadius - donutHole)
    if (typeof result.pieRadius === 'number') result.pieRadius = radius
    if (typeof result.donutHole === 'number')
      result.donutHole = Math.min(result.donutHole, radius - thickness)
    else if (typeof result.pieRadius === 'number')
      result.pieRadius = Math.max(radius, donutHole + thickness)
  }
  return result
}

function changes(offered: DesignStyle, values: DesignStyle, id?: string): NativeEditChange[] {
  return Object.entries(values)
    .filter(([key, value]) => !isEqual(offered[key], value))
    .map(([key, value]) => {
      if (!Object.hasOwn(offered, key) || !Object.hasOwn(fields, key) || !valid(fields[key], value))
        throw Error('Invalid presentation field')
      const { scope, path } = fields[key]
      if (scope === 'report') throw Error('Report controls cannot set native fields')
      return { op: 'set', scope, id, values: { [path]: value } }
    })
}

// The native header draws a separate light or dark gradient over its
// component background. Match both layers when trying a new heading palette.
// Keep all changes in the isolated proposal and the normal native field checks.
function matchHeader(
  item: NativeItem,
  previous: DesignStyle,
  patch: DesignStyle,
  edits: NativeEditChange[]
) {
  if (item.chartType !== 'DePageHeader' || (!patch.surface && !patch.headingInk)) return true
  const surface = patch.surface ?? previous.surface
  const ink = patch.headingInk ?? previous.headingInk
  const current = item.values['/propValue/night']
  if (!color(surface) || !color(ink) || typeof current !== 'boolean') return true
  if ((colorContrast(ink, surface) ?? 0) < 3) return false
  const night =
    (colorContrast(headerInk(true), surface) ?? 0) > (colorContrast(headerInk(false), surface) ?? 0)
  if (current !== night) {
    const values: Record<string, string | boolean> = { '/propValue/night': night }
    // Changing just the mode normally resets the foreground to the theme default.
    if (ink === previous.headingInk) values['/style/color1'] = ink
    edits.push({ op: 'set', scope: 'componentData', id: item.id, values })
  }
  return true
}

export interface DesignTrial<T> {
  draft: T
  actions: AuthoringRenderOption[]
  layout: boolean
  style: boolean
}

export function designSpace<T extends NativeCanvasSnapshot>(
  page: T,
  boxes: Box[],
  round: number,
  grid: ReviewGrid | undefined,
  fixedFont: boolean,
  fixedLayoutIds?: ReadonlySet<string>,
  feedback?: DesignRejection,
  anchors?: ReadonlyMap<string, DesignAnchor>,
  reference?: PageReference
) {
  const tiles = page.componentData
  const measured = new Map(boxes.map(box => [box.id, box]))
  const sizing = readingSize(page, grid)
  const rects = tiles.map(c => rect(c, grid))
  const width = grid ? grid.columns : page.canvasStyleData.width
  const height = grid ? Math.max(...rects.map(r => r[1] + r[3])) : page.canvasStyleData.height
  const context = nativeEditContext(
    page,
    grid ? 'dashboard' : 'dataV',
    tiles,
    { width, height },
    true
  )
  const groups = !grid ? reportDesign(tiles, fixedFont, fixedLayoutIds) : undefined
  const assemblies = movableGroups(reference, tiles, fixedLayoutIds)
  const repairs = prepareRenderRepairs(
    page,
    boxes,
    grid,
    fixedFont,
    fixedLayoutIds,
    true,
    reference
  )
  // Template proportions, artwork and palette are author choices. Allow
  // type/legend fitting but never repaint a selected design during review.
  const lockedTemplate = !!reference?.native
  const readable = (style: DesignStyle) =>
    lockedTemplate
      ? Object.fromEntries(
          Object.entries(style).filter(([key]) =>
            [
              'titleSize',
              'numberSize',
              'unitSize',
              'labelSize',
              'legendSize',
              'legendFlow',
              'legendX',
              'legendY',
              'xSize',
              'xRotation',
              'ySize',
              'yRotation',
              'padding',
              'pieRadius',
              'donutHole'
            ].includes(key)
          )
        )
      : style
  const request: DesignReview = {
    round,
    width,
    height,
    canvas: lockedTemplate ? {} : present(context, fixedFont),
    items: context.items.map((item, i) => {
      const c = tiles[i]
      const members = assemblies.get(item.id)
      if (reference?.underlays?.has(item.id))
        return { id: item.id, rect: rects[i], fixed: !members, members, style: {} }
      const empty = measured.get(item.id)?.metrics.empty
      // A report's frame, corners and internal spacing live inside its rich text.
      // A second padding on the native wrapper would misalign the visible panel
      // and the chart / illustration positioned on top of it.
      const content = c.innerType === 'rich-text' ? c.propValue?.textValue : undefined
      const frame =
        typeof content === 'string' &&
        content.startsWith('<div class="dr-') &&
        content.includes(' de-report')
      const section = reference?.limits?.has(item.id)
      const anchor = section ? undefined : anchors?.get(item.id)
      const fixed =
        !members &&
        (lockedTemplate ||
          frame ||
          !nativeEditable(c) ||
          !!empty ||
          !!c.style.rotate ||
          (!anchor && !!fixedLayoutIds?.has(item.id)) ||
          rects.some(
            (other, j) =>
              i !== j &&
              !(section && reference?.underlays?.has(tiles[j].id)) &&
              linked(rects[i], other)
          ))
      return {
        members,
        id: item.id,
        rect: rects[i],
        fixed,
        anchor: fixed || members ? undefined : anchor,
        style:
          frame && !empty
            ? groups?.styles.get(item.id) || {}
            : nativeEditable(c) && !empty && !frame
            ? readable(
                present(
                  context,
                  fixedFont,
                  item,
                  page.canvasViewInfo[item.id],
                  !!referenceFill(reference, c, page.canvasViewInfo[item.id]?.type)
                )
              )
            : {}
      }
    }),
    ...feedback
  }
  function trial(decision: DesignDecision, ids: string[]): DesignTrial<T> | DesignRejection {
    const local = ids.length ? repairs?.apply(ids) : undefined
    if (ids.length && !local) return { feedback: 'invalid' }
    const draft = local?.draft ?? cloneDeep(page)
    const actions = local?.accepted ?? []
    const edits = changes(request.canvas, decision.canvas)
    const seen = new Set<string>()
    const moved = new Set<Tile>()
    const reportEdits = new Map<string, DesignStyle>()
    const groupRects = new Map<string, DesignRect>()
    for (const edit of decision.edits) {
      const i = request.items.findIndex(c => c.id === edit.id)
      if (i < 0 || seen.has(edit.id)) return { feedback: 'invalid' }
      seen.add(edit.id)
      const item = request.items[i]
      const target = draft.componentData[i]
      const box = measured.get(item.id)
      if (!box) return { feedback: 'unmeasured', affected: [item.id] }
      if (edit.rect && item.members) {
        if (
          item.fixed ||
          actions.some(
            o => o.after && o.targets.some(t => t === item.id || item.members!.includes(t))
          )
        )
          return { feedback: 'fixed', affected: [item.id] }
        groupRects.set(item.id, edit.rect)
      }
      if (groups?.styles.has(item.id)) {
        if (
          (edit.rect && !item.members) ||
          Object.entries(edit.style).some(
            ([key, value]) =>
              !Object.hasOwn(item.style, key) ||
              fields[key]?.scope !== 'report' ||
              !valid(fields[key], value)
          )
        )
          return { feedback: 'invalid', affected: [item.id] }
        if (Object.keys(edit.style).length) reportEdits.set(item.id, edit.style)
        continue
      }
      const patch = legible(edit.style, item.style, box, sizing)
      edits.push(...changes(item.style, patch, item.id))
      if (!matchHeader(context.items[i], item.style, patch, edits))
        return { feedback: 'contrast', affected: [item.id] }
      if (!edit.rect || item.members) continue
      if (
        item.fixed ||
        edit.rect.length !== 4 ||
        actions.some(o => o.after && o.targets.includes(item.id))
      )
        return { feedback: 'fixed', affected: [item.id] }
      const [x, y, w, h] = edit.rect
      if (grid) {
        Object.assign(target, { x: x + 1, y: y + 1, sizeX: w, sizeY: h })
      } else Object.assign(target.style, { left: x, top: y, width: w, height: h })
      moved.add(target)
    }
    const regrouped = reportEdits.size ? groups?.apply(draft.componentData, reportEdits) : undefined
    if (reportEdits.size && !regrouped)
      return { feedback: 'bounds', affected: [...reportEdits.keys()] }
    if (
      groupRects.size &&
      (regrouped?.size || !moveGroups(reference, assemblies, page, draft, groupRects, moved))
    )
      return { feedback: 'bounds', affected: [...groupRects.keys()] }
    const layout = moved.size > 0 || !!regrouped?.size
    if (grid && layout) closeGridSeams(draft.componentData, moved, grid)
    const layers = layout && !grid ? followReference(reference, page, draft) : undefined
    // Group members already passed their owner bounds. The intersection
    // graph still checks every child against all unrelated native elements.
    if (layers)
      for (const key of groupRects.keys())
        for (const member of assemblies.get(key)!) layers.add(member)
    const issue = geometry(
      page,
      draft,
      request,
      grid,
      layers?.size ? new Set([...(regrouped || []), ...layers]) : regrouped,
      reference
    )
    if (issue) return issue
    if (grid && layout)
      rememberVerifiedGrid(draft.canvasStyleData, 'canvas-main', draft.componentData)
    if (edits.length) {
      const result = applyNativeFields(draft, draft.componentData, context, edits, () => {
        throw Error('Invalid presentation change')
      })
      if (result.calc.size || result.resized.size) return { feedback: 'invalid' }
    }
    protectReferenceReading(draft, reference)
    if (isEqual(page, draft)) return { feedback: 'repeat' }
    return { draft, actions, layout, style: !!edits.length || !!reportEdits.size }
  }
  return { request, options: repairs?.options ?? [], trial }
}
