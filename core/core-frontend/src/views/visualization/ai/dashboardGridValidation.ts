import type { GridRect } from '@/utils/dashboardGridPosition'
import type { NativeCanvasSnapshot } from './nativeCanvas'

// Only dashboardHidden entries on the main canvas are removed from CanvasCore's
// matrix. Non-rendered items in that matrix still occupy their grid cells.
export function dashboardLayerItems(
  items: NativeCanvasSnapshot['componentData'],
  canvasId: string
) {
  return canvasId === 'canvas-main' ? items.filter(c => !c.dashboardHidden) : items
}

// Match DashboardGridLayout's inclusive last row and signed Java int coordinates.
const maxGridCoordinate = 2 ** 31 - 1

export function validDashboardRect(rect: Omit<GridRect, 'id'>, columns: number) {
  const { x, y, sizeX, sizeY } = rect
  return (
    [columns, x, y, sizeX, sizeY].every(value => Number.isSafeInteger(value) && value > 0) &&
    columns <= maxGridCoordinate &&
    x + sizeX - 1 <= columns &&
    y + sizeY - 1 <= maxGridCoordinate
  )
}

// Verify the complete post-edit layer, including fixed siblings, before remembering
// its exact coordinates. Sharing an edge is allowed, sharing a cell is not.
export function validDashboardGrid(items: GridRect[], columns: number) {
  if (!Number.isSafeInteger(columns) || columns < 1 || columns > maxGridCoordinate) return false
  const ids = new Set<string>()
  for (let index = 0; index < items.length; index++) {
    const item = items[index]
    if (
      !item ||
      item.id == null ||
      !String(item.id).trim() ||
      ids.has(String(item.id)) ||
      !validDashboardRect(item, columns)
    )
      return false
    ids.add(String(item.id))
    for (let i = 0; i < index; i++) {
      const other = items[i]
      if (
        item.x < other.x + other.sizeX &&
        other.x < item.x + item.sizeX &&
        item.y < other.y + other.sizeY &&
        other.y < item.y + item.sizeY
      )
        return false
    }
  }
  return true
}
