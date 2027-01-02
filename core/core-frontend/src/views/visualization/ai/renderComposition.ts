import type {
  AuthoringRenderBox as Box,
  AuthoringRenderOption,
  DesignAnchor
} from '@/api/visualization/authoringTypes'
import { syncShapeItemStyle } from '@/utils/style'
import { rememberVerifiedGrid } from '@/utils/dashboardGridPosition'
import { validDashboardGrid } from './dashboardGridValidation'
import type { NativeCanvasSnapshot } from './nativeCanvas'

type Tile = NativeCanvasSnapshot['componentData'][number]
export interface ReviewGrid {
  columns: number
  cell: { width: number; height: number }
}
export interface Adjustment extends AuthoringRenderOption {
  apply: (page: NativeCanvasSnapshot) => void
}

// Automatic screen anchors constrain the horizontal region only. A centred
// chart may grow with its row while an explicit fixed placement stays fixed.
export function outsideAnchor(anchor: DesignAnchor, previous: number, center: number) {
  return (
    (anchor === 'left' && center > Math.max(0.5, previous)) ||
    (anchor === 'right' && center < Math.min(0.5, previous)) ||
    (anchor === 'center' && Math.abs(center - 0.5) > Math.max(0.18, Math.abs(previous - 0.5)))
  )
}

function bounds(item: Tile, grid?: ReviewGrid) {
  const { left, top, width, height } = item.style
  return grid
    ? { x: item.x, y: item.y, width: item.sizeX, height: item.sizeY }
    : { x: left, y: top, width, height }
}

function intersects(a: Tile, b: Tile, grid?: ReviewGrid) {
  const r = bounds(a, grid),
    s = bounds(b, grid)
  return r.x < s.x + s.width && s.x < r.x + r.width && r.y < s.y + s.height && s.y < r.y + r.height
}

export function validComposition(
  page: NativeCanvasSnapshot,
  base: NativeCanvasSnapshot,
  grid?: ReviewGrid
) {
  if (grid) return validDashboardGrid(page.componentData, grid.columns)
  // Existing inset cards are intentional. A repair may neither move them or their
  // hosts nor overlap an unrelated screen component.
  return page.componentData.every((c, i) => {
    const { x, y, width, height } = bounds(c)
    if (
      !(
        x >= 0 &&
        y >= 0 &&
        width > 0 &&
        height > 0 &&
        x + width <= page.canvasStyleData.width &&
        y + height <= page.canvasStyleData.height
      )
    )
      return false
    return page.componentData
      .slice(0, i)
      .every(
        (other, j) =>
          intersects(c, other) === intersects(base.componentData[i], base.componentData[j])
      )
  })
}

const plots = new Set(['line', 'bar', 'bar-horizontal', 'area', 'pie', 'pie-donut'])

// A tall, narrow ring cannot fit its leaders by shrinking the radius alone.
// Share an edge only between side-by-side automatic plots. Keep both outer
// edges, their gutter, every fixed position and every existing overlay intact.
export function fitScreenPieWidth(
  page: NativeCanvasSnapshot,
  ring: Tile,
  fixed: ReadonlySet<string>
) {
  const target = ring.style
  // A percentage with two decimal places can still wrap at 300px.
  // Reclaim only spare space in the same row, at most one small gutter
  // and the width of a full label. Never move a fixed component.
  const wanted = Math.min(72, Math.ceil(376 - target.width))
  if (wanted <= 0 || fixed.has(ring.id) || target.rotate) return false
  const free = (tile: Tile) => !page.componentData.some(c => c !== tile && intersects(c, tile))
  if (!free(ring)) return false
  for (const peer of page.componentData) {
    const side = peer.style
    const gain = Math.min(wanted, Math.floor(side.width - 280))
    if (
      peer === ring ||
      fixed.has(peer.id) ||
      peer.isLock ||
      peer.freeze ||
      side.rotate ||
      target.top !== side.top ||
      target.height !== side.height ||
      gain <= 0 ||
      !plots.has(page.canvasViewInfo[peer.id]?.type) ||
      !free(peer)
    )
      continue
    const left = side.left < target.left
    const gap = left ? target.left - side.left - side.width : side.left - target.left - target.width
    if (gap < 0 || gap > 36) continue
    side.width -= gain
    target.width += gain
    if (left) target.left -= gain
    else side.left += gain
    return true
  }
  return false
}

// Transfer height inside complete rows or a single column of adjacent plots.
// The outside edges and every gutter must remain unchanged. The caller will
// render the whole trial and discard it if any neighbour becomes less legible.
function fitBands(
  page: NativeCanvasSnapshot,
  bands: Tile[][],
  requested: ReadonlyMap<string, number>,
  column = false
) {
  if (bands.length < 2) return false
  const changes = new Map<Tile[], number>()
  const donors = new Map<Tile[], number>()
  let available = 0
  for (const row of bands) {
    const first = row[0]
    const needed = Math.max(...row.map(c => requested.get(c.id) ?? 0))
    if (Number.isFinite(needed) && needed > 0) {
      changes.set(row, Math.ceil(needed))
      continue
    }
    const height = first.style.height
    let spare = 0
    if (row === bands[0] && row.length === 1 && first.innerType === 'DePageHeader') {
      spare = height - 94
    } else if (row.every(c => plots.has(page.canvasViewInfo[c.id]?.type))) {
      const ring = ['pie', 'pie-donut'].includes(page.canvasViewInfo[first.id]?.type)
      spare = Math.min(64, height - (column && ring ? 228 : 280))
    }
    if (spare > 0) {
      donors.set(row, Math.floor(spare))
      available += Math.floor(spare)
    }
  }
  let demand = 0
  for (const [row, size] of changes) {
    const gain = Math.min(available, size)
    changes.set(row, gain)
    demand += gain
    available -= gain
  }
  if (!demand) return false
  for (const [row, spare] of donors) {
    const amount = Math.min(spare, demand)
    changes.set(row, -amount)
    demand -= amount
  }
  let offset = 0
  for (const row of bands) {
    const gain = changes.get(row) ?? 0
    for (const c of row) {
      c.style.top += offset
      c.style.height += gain
    }
    offset += gain
  }
  return true
}

export function fitScreenRows(
  page: NativeCanvasSnapshot,
  base: NativeCanvasSnapshot,
  requested: ReadonlyMap<string, number>
) {
  if (!requested.size) return false
  const rows = new Map<number, Tile[]>()
  const tiles = page.componentData
  for (const c of tiles) {
    if (c.isLock || c.freeze || c.style.rotate) return false
    const row = rows.get(c.style.top) || []
    row.push(c)
    rows.set(c.style.top, row)
  }
  const ordered = [...rows.entries()].sort(([a], [b]) => a - b)
  const regular = ordered.every(
    ([y, row], i) =>
      row.every(c => c.style.height === row[0].style.height) &&
      (!i || ordered[i - 1][0] + ordered[i - 1][1][0].style.height <= y)
  )
  if (regular)
    return (
      fitBands(
        page,
        ordered.map(([, row]) => row),
        requested
      ) && validComposition(page, base)
    )

  // A main visual spanning two or more rows leaves an independent stack
  // beside it. Never split a group, inset, chart overlay or a matched grid.
  const columns = new Map<string, Tile[]>()
  for (const c of tiles) {
    if (!plots.has(page.canvasViewInfo[c.id]?.type) || tiles.some(t => t !== c && intersects(t, c)))
      continue
    const key = c.style.left + '/' + c.style.width
    const column = columns.get(key) || []
    column.push(c)
    columns.set(key, column)
  }
  let changed = false
  for (const column of columns.values()) {
    column.sort((a, b) => a.style.top - b.style.top)
    if (
      column.some(
        (c, i) => i > 0 && c.style.top - column[i - 1].style.top - column[i - 1].style.height > 48
      )
    )
      continue
    if (
      column.some(c =>
        rows.get(c.style.top)?.some(t => t !== c && t.style.height === c.style.height)
      )
    )
      continue
    if (
      fitBands(
        page,
        column.map(c => [c]),
        requested,
        true
      )
    )
      changed = true
  }
  return changed && validComposition(page, base)
}

export function aspectCost(kind: string, box: Pick<Box, 'width' | 'height'>) {
  const ratio = box.width / box.height
  if (['pie', 'pie-donut'].includes(kind)) return Math.max(0, 1 - ratio, (ratio - 1.85) * 0.45)
  if (['line', 'bar', 'bar-horizontal', 'dual'].includes(kind))
    return Math.max(0, 1.18 - ratio, (ratio - 3.5) * 0.25)
  return 0
}

// Repartition only an isolated, contiguous row. All outer edges and reading order
// stay fixed. Dashboard coordinates are whole cells, screens use design pixels.
export function compositionOptions(
  page: NativeCanvasSnapshot,
  boxes: Map<string, Box>,
  grid?: ReviewGrid,
  fixedLayoutIds?: ReadonlySet<string>
) {
  const rows = new Map<number, Tile[]>()
  const pinned = new Set<string>()
  const options: Adjustment[] = []
  const items = page.componentData
  for (const item of items) {
    if (
      boxes.get(String(item.id))?.metrics.empty ||
      items.some(other => other !== item && intersects(item, other, grid))
    ) {
      pinned.add(String(item.id))
      continue
    }
    if (
      item.isLock ||
      item.freeze ||
      item.style.rotate ||
      !['line', 'bar', 'bar-horizontal', 'dual', 'pie', 'pie-donut'].includes(item.innerType)
    )
      continue
    const key = bounds(item, grid).y
    const row = rows.get(key) || []
    row.push(item)
    rows.set(key, row)
  }
  for (const row of rows.values()) {
    // A verified row or focal anchor still permits text repairs inside each chart.
    if (row.some(item => fixedLayoutIds?.has(String(item.id)))) continue
    if (row.length !== 3 && row.length !== 2) continue
    row.sort((a, b) => bounds(a, grid).x - bounds(b, grid).x)
    const rects = row.map(c => bounds(c, grid))
    const first = rects[0],
      last = rects.at(-1)!
    const gap = rects[1].x - first.x - first.width
    if (
      gap < 0 ||
      (grid ? gap !== 0 : gap > 32) ||
      rects.some(
        (r, i) =>
          r.height !== first.height ||
          (i > 0 && Math.abs(r.x - rects[i - 1].x - rects[i - 1].width - gap) > 1)
      )
    )
      continue
    const targets = row.map(c => String(c.id))
    const measured = targets.map(id => boxes.get(id)!)
    const score = (layout: Pick<Box, 'width' | 'height'>[]) =>
      layout.reduce((sum, r, i) => sum + aspectCost(row[i].innerType, r), 0)
    const oldCost = score(measured)
    if (oldCost < 0.25) continue
    const inner = last.x + last.width - first.x - gap
    const split = row.length === 3
    if (split && (!['line', 'dual', 'bar'].includes(row[0].innerType) || measured[0].height < 450))
      continue
    const main = Math.round(
      inner *
        (split
          ? 0.56
          : row[0].innerType.startsWith('pie')
          ? 0.39
          : row[1].innerType.startsWith('pie')
          ? 0.61
          : 0.5)
    )
    const side = inner - main
    const top = split ? Math.floor((first.height - gap) / 2) : first.height
    const next = [
      { ...first, width: main },
      { x: first.x + main + gap, y: first.y, width: side, height: top },
      ...(split
        ? [
            {
              x: first.x + main + gap,
              y: first.y + top + gap,
              width: side,
              height: first.height - top - gap
            }
          ]
        : [])
    ]
    const sizes = next.map(r => ({
      width: r.width * (grid?.cell.width || 1),
      height: r.height * (grid?.cell.height || 1)
    }))
    if (sizes.some(r => r.width < 260 || r.height < 200) || score(sizes) > oldCost - 0.18) continue
    options.push({
      action: split ? 'splitSide' : 'balanceRow',
      targets,
      after: sizes.map(({ width, height }) => ({
        width: Math.round(width),
        height: Math.round(height)
      })),
      apply(draft) {
        targets.forEach((id, i) => {
          const c = draft.componentData.find(item => String(item.id) === id)!
          const { x, y, width, height } = next[i]
          if (grid) {
            Object.assign(c, { x, y, sizeX: width, sizeY: height })
            syncShapeItemStyle(c, grid.cell.width, grid.cell.height)
          } else Object.assign(c.style, { left: x, top: y, width, height })
        })
        if (grid) rememberVerifiedGrid(draft.canvasStyleData, 'canvas-main', draft.componentData)
      }
    })
  }
  return { options, pinned }
}
