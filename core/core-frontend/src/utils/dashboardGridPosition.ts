export interface GridRect {
  id: string | number
  x: number
  y: number
  sizeX: number
  sizeY: number
}
interface DashboardStyle {
  dashboard: { matrixBase?: number; verifiedGrids?: Record<string, string> }
}
const beforeLayout = new WeakMap<object, Map<string, string>>()

// Replay a verified arrangement only while the native layer still has the same complete geometry.
function gridSignature(items: GridRect[]) {
  return JSON.stringify(
    items
      .map(c => [String(c.id), c.x, c.y, c.sizeX, c.sizeY])
      .sort((a, b) => String(a[0]).localeCompare(String(b[0]), 'en'))
  )
}

export function rememberVerifiedGrid(style: DashboardStyle, canvasId: string, items: GridRect[]) {
  style.dashboard.verifiedGrids = {
    ...style.dashboard.verifiedGrids,
    [canvasId]: gridSignature(items)
  }
}

export function rememberGridBeforeUndo(
  snapshot: object | undefined,
  canvasId: string,
  items: GridRect[]
) {
  if (!snapshot) return
  const grids = beforeLayout.get(snapshot) || new Map<string, string>()
  grids.set(canvasId, gridSignature(items))
  beforeLayout.set(snapshot, grids)
}

export function hasExactGrid(
  style: DashboardStyle,
  canvasId: string,
  items: GridRect[],
  snapshot?: object
) {
  const saved = style.dashboard?.verifiedGrids?.[canvasId]
  const undo = snapshot && beforeLayout.get(snapshot)?.get(canvasId)
  if (!saved && !undo) return false
  const current = gridSignature(items)
  return saved === current || undo === current
}
