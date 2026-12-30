import type { GridRect } from '@/utils/dashboardGridPosition'

// The editor checks the first component below each vacated column, then repeats only
// when one actually rises. An existing gap in a different column must survive a deletion.
export function dashboardRemovalRows(
  items: GridRect[],
  removed: GridRect[],
  movable: ReadonlySet<string>
) {
  const rows = new Map<string, number>()
  if (!removed.length || !movable.size) return rows
  const columns = new Map<number, GridRect[]>()
  const ordered = [...items].sort((a, b) => a.y - b.y)
  for (const item of ordered) {
    for (let x = item.x; x < item.x + item.sizeX; x++) {
      const column = columns.get(x)
      if (column) column.push(item)
      else columns.set(x, [item])
    }
  }

  const candidates = new Set<GridRect>()
  function release(rect: GridRect) {
    for (const [x, column] of columns) {
      if (x < rect.x || x >= rect.x + rect.sizeX) continue
      const next = column.find(item => item.y >= rect.y + rect.sizeY)
      if (next) candidates.add(next)
    }
  }
  removed.forEach(release)
  // Vertical order within a column cannot change. Visit supports before the items they carry.
  for (const item of ordered) {
    const id = String(item.id)
    if (!candidates.has(item) || !movable.has(id)) continue
    let y = 1
    for (let x = item.x; x < item.x + item.sizeX; x++) {
      const column = columns.get(x)!
      const above = column[column.indexOf(item) - 1]
      if (above) y = Math.max(y, (rows.get(String(above.id)) ?? above.y) + above.sizeY)
    }
    if (y < item.y) {
      rows.set(id, y)
      release(item)
    }
  }
  return rows
}
