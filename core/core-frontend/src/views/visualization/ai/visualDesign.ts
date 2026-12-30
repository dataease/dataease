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
import { fields, type Field } from './visualDesignFields'
import chartViewManager from '@/views/chart/components/js/panel'
import { syncShapeItemStyle } from '@/utils/style'
import { rememberVerifiedGrid } from '@/utils/dashboardGridPosition'
import { nativeEditable, nativeEditContext, applyNativeFields } from './nativeEdit'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { validComposition, type ReviewGrid } from './renderComposition'
import { prepareRenderRepairs, readingSize } from './renderRepairs'
import { numberRatio } from './creationGeometry'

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
  chart?: ChartObj
): DesignStyle {
  const controls =
    chart && item?.kind === 'UserView'
      ? chartViewManager.getChartView(chart.render, chart.type)?.propertyInner
      : undefined
  const basic = controls?.['basic-style-selector'] ?? controls?.['dual-basic-style-selector']
  const style: DesignStyle = {}
  for (const [key, field] of Object.entries(fields)) {
    if ((field.scope === 'canvasStyleData') !== !item) continue
    if (fixedFont && key.endsWith('Size') && key !== 'pointSize') continue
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
    if (key === 'surface' && !values['/commonBackground/backgroundColorSelect']) continue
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

function geometry(
  before: NativeCanvasSnapshot,
  draft: NativeCanvasSnapshot,
  request: DesignReview,
  grid?: ReviewGrid
): DesignRejection | undefined {
  const source = request.items
  const current = draft.componentData.map(c => rect(c, grid))
  let delta = 0
  for (const [i, box] of current.entries()) {
    const { id, fixed, anchor, rect: original } = source[i]
    const [x, y, w, h] = box
    if (isEqual(original, box)) continue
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
      const misplaced =
        (anchor === 'left' && center > Math.max(0.5, previous)) ||
        (anchor === 'right' && center < Math.min(0.5, previous)) ||
        (anchor === 'center' && Math.abs(center - 0.5) > Math.max(0.18, Math.abs(previous - 0.5)))
      if (misplaced) return { feedback: 'fixed', affected: [id] }
    }
    const tile = draft.componentData[i]
    const chart = tile.component === 'UserView' && tile.innerType !== 'indicator'
    const scale = grid?.cell ?? { width: 1, height: 1 }
    if (
      w < Math.min(original[2], (chart ? 220 : 108) / scale.width) ||
      h < Math.min(original[3], (chart ? 150 : 48) / scale.height)
    )
      return { feedback: 'small', affected: [id] }
    const hit = current.findIndex((other, j) => i !== j && linked(box, other))
    if (hit !== -1) return { feedback: 'overlap', affected: [id, source[hit].id] }
    delta += w * h - original[2] * original[3]
  }
  if (!validComposition(draft, before, grid)) return { feedback: 'bounds' }
  // A dashboard may end earlier, provided it has no additional holes. A screen
  // can redistribute a limited amount of whitespace around the focal point.
  const height = Math.max(...current.map(r => r[1] + r[3]))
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
  return result
}

function changes(offered: DesignStyle, values: DesignStyle, id?: string): NativeEditChange[] {
  return Object.entries(values)
    .filter(([key, value]) => !isEqual(offered[key], value))
    .map(([key, value]) => {
      if (!Object.hasOwn(offered, key) || !Object.hasOwn(fields, key) || !valid(fields[key], value))
        throw Error('Invalid presentation field')
      const { scope, path } = fields[key]
      return { op: 'set', scope, id, values: { [path]: value } }
    })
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
  anchors?: ReadonlyMap<string, DesignAnchor>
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
  const repairs = prepareRenderRepairs(page, boxes, grid, fixedFont, fixedLayoutIds, true)
  const request: DesignReview = {
    round,
    width,
    height,
    canvas: present(context, fixedFont),
    items: context.items.map((item, i) => {
      const c = tiles[i]
      const empty = measured.get(item.id)?.metrics.empty
      const anchor = anchors?.get(item.id)
      const fixed =
        !nativeEditable(c) ||
        !!empty ||
        !!c.style.rotate ||
        (!anchor && !!fixedLayoutIds?.has(item.id)) ||
        rects.some((other, j) => i !== j && linked(rects[i], other))
      return {
        id: item.id,
        rect: rects[i],
        fixed,
        anchor: fixed ? undefined : anchor,
        style:
          nativeEditable(c) && !empty
            ? present(context, fixedFont, item, page.canvasViewInfo[item.id])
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
    for (const edit of decision.edits) {
      const i = request.items.findIndex(c => c.id === edit.id)
      if (i < 0 || seen.has(edit.id)) return { feedback: 'invalid' }
      seen.add(edit.id)
      const item = request.items[i]
      const target = draft.componentData[i]
      const box = measured.get(item.id)
      if (!box) return { feedback: 'unmeasured', affected: [item.id] }
      edits.push(...changes(item.style, legible(edit.style, item.style, box, sizing), item.id))
      if (!edit.rect) continue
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
    const layout = moved.size > 0
    if (grid && layout) closeGridSeams(draft.componentData, moved, grid)
    const issue = geometry(page, draft, request, grid)
    if (issue) return issue
    if (grid && layout)
      rememberVerifiedGrid(draft.canvasStyleData, 'canvas-main', draft.componentData)
    if (edits.length) {
      const result = applyNativeFields(draft, draft.componentData, context, edits, () => {
        throw Error('Invalid presentation change')
      })
      if (result.calc.size || result.resized.size) return { feedback: 'invalid' }
    }
    if (isEqual(page, draft)) return { feedback: 'repeat' }
    return { draft, actions, layout, style: !!edits.length }
  }
  return { request, options: repairs?.options ?? [], trial }
}
