import { cloneDeep } from 'lodash-es'
import { rememberVerifiedGrid } from '@/utils/dashboardGridPosition'
import { syncShapeItemStyle } from '@/utils/style'
import type { AuthoringRenderBox } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { ChartReading } from './creationReading'
import type { ReviewGrid } from './renderComposition'
import { distribute } from './creationGeometry'
import { validDashboardGrid } from './dashboardGridValidation'

// Label repair can grow a ranking just beyond the first viewport. Reclaim
// surplus height only from intact plot rows and only if the whole page fits.
// Cards, query controls and the header keep their heights. The caller checks
// the candidate in the native renderer before replacing the reviewed draft.
export function compactDashboardReadings<T extends NativeCanvasSnapshot>(
  page: T,
  boxes: AuthoringRenderBox[],
  readings: ChartReading[],
  grid: ReviewGrid
) {
  const { columns, cell } = grid
  const items = page.componentData
  if (!items.length || page.templateAssets || !validDashboardGrid(items, columns)) return
  const target = Math.floor(columns / 2)
  const depth = Math.max(...items.map(c => c.y + c.sizeY - 1))
  if (depth <= target || items.some(c => c.isLock || c.freeze || c.dashboardHidden)) return
  const height = Math.min(cell.height, 1366 / columns)
  if (!Number.isFinite(height) || height <= 0) return
  const bands = new Map<number, { size: number; min: number; width: number; y: number }>()
  for (const c of items) {
    const band = bands.get(c.y) ?? { size: c.sizeY, min: 0, width: 0, y: c.y }
    if (band.size !== c.sizeY) return
    band.width += c.sizeX
    const view = page.canvasViewInfo[c.id]
    const box = boxes.find(b => b.id === c.id)
    let floor = c.sizeY
    if (c.component === 'UserView' && view && view.type !== 'indicator' && box) {
      const plot = box.metrics.plotHeight
      const count = readings.find(h => h.id === c.id)?.rankCount
      if ((plot && (view.type !== 'bar-horizontal' || count)) || view.type.startsWith('table-')) {
        const padding = plot ? box.height - plot : 0
        // Reserve one line and a gap per category at 1366px, including space outside the plot.
        const chart = count ? padding + count * 19 + 8 : 0
        floor = Math.ceil(Math.max(240 / cell.height, chart / height))
      }
    }
    band.min = Math.max(band.min, Math.min(floor, c.sizeY))
    bands.set(c.y, band)
  }
  const rows = [...bands.values()].sort((a, b) => a.y - b.y)
  if (
    rows.some(row => row.width !== columns) ||
    rows.reduce((sum, row) => sum + row.size, 0) !== depth
  )
    return
  // Share the reduction in proportion to spare room. Rows without any
  // spare space (including controls) keep their original height.
  const remaining = target - rows.reduce((sum, row) => sum + row.min, 0)
  if (remaining < 0) return
  const extra = distribute(
    remaining,
    rows.map(() => 0),
    rows.map(row => row.size - row.min)
  )
  if (!extra) return
  let start = 1
  rows.forEach((row, i) => {
    row.y = start
    row.size = row.min + extra[i]
    start += row.size
  })
  const next = cloneDeep(page)
  for (const c of next.componentData) {
    const row = bands.get(c.y)
    if (!row) return
    c.y = row.y
    c.sizeY = row.size
    syncShapeItemStyle(c, cell.width, cell.height)
  }
  rememberVerifiedGrid(next.canvasStyleData, 'canvas-main', next.componentData)
  return next
}

// A full-height neighbour can span both halves of a column. Growing a
// whole band here would tear that layout apart. Move only the common
// boundary of two adjacent plots, retaining their exact outer rectangle.
export function fitStackedRanking(
  page: NativeCanvasSnapshot,
  grid: ReviewGrid,
  item: NativeCanvasSnapshot['componentData'][number],
  growth: number
) {
  const cell = Math.min(grid.cell.height, 1366 / grid.columns)
  if (
    page.templateAssets ||
    item.dashboardHidden ||
    !Number.isSafeInteger(growth) ||
    growth <= 0 ||
    !(cell > 0)
  )
    return false
  const peer = page.componentData.find(
    c =>
      c.x === item.x &&
      c.sizeX === item.sizeX &&
      (c.y === item.y + item.sizeY || item.y === c.y + c.sizeY) &&
      !c.isLock &&
      !c.freeze &&
      !c.dashboardHidden &&
      c.component === 'UserView' &&
      ['bar', 'bar-group', 'line', 'area'].includes(page.canvasViewInfo[c.id]?.type) &&
      c.sizeY > Math.ceil(215 / cell)
  )
  if (!peer) return false
  const delta = Math.min(growth, peer.sizeY - Math.ceil(215 / cell))
  if (peer.y > item.y) peer.y += delta
  else item.y -= delta
  item.sizeY += delta
  peer.sizeY -= delta
  const padding = item.commonBackground?.innerPadding
  if (padding?.mode === 'uniform' && padding.top > 4) {
    item.commonBackground.innerPadding = {
      mode: 'per_edge',
      left: padding.top,
      right: padding.top,
      top: 4,
      bottom: 4
    }
  }
  for (const plot of [item, peer]) syncShapeItemStyle(plot, grid.cell.width, grid.cell.height)
  rememberVerifiedGrid(page.canvasStyleData, 'canvas-main', page.componentData)
  return true
}
