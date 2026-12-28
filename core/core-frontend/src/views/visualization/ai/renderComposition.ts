import type {
  AuthoringRenderBox as Box,
  AuthoringRenderOption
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
