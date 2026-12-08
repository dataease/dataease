import { nextTick } from 'vue'
import { cloneDeep } from 'lodash-es'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { snapshotStoreWithOut } from '@/store/modules/data-visualization/snapshot'
import { useEmitt } from '@/hooks/web/useEmitt'
import { rememberGridBeforeUndo, rememberVerifiedGrid } from '@/utils/dashboardGridPosition'
import { syncShapeItemStyle } from '@/utils/style'
import eventBus from '@/utils/eventBus'
import type { DashboardGrid } from '@/api/visualization/authoringTypes'
import { canvasItems, dashboardLayerItems, type NativeCanvasSnapshot } from './nativeCanvas'
import { applyDashboardThemeStyles, type DashboardThemeOption } from './authoringThemeTemplate'

export interface LayoutStylePreview {
  canvas: NativeCanvasSnapshot
  version: NativeCanvasSnapshot
  canvasId: string
  epoch: number
  moved: string[]
  theme?: DashboardThemeOption
  grid?: DashboardGrid
  cell?: { width: number; height: number }
}

// Both the iframe and this editor transaction consume the same prepared native canvas.
export async function commitLayoutStylePreview(
  preview: LayoutStylePreview,
  layerGrid: DashboardGrid | undefined,
  cell: LayoutStylePreview['cell']
) {
  const { canvas, canvasId, theme, moved } = preview
  const store = dvMainStoreWithOut()
  const history = snapshotStoreWithOut()
  const { emitter } = useEmitt()
  const layer = canvasItems(store.componentData, canvasId)
  const proposed = canvasItems(canvas.componentData, canvasId)
  if (!layer || !proposed) return false
  const moves = proposed.flatMap((item, index) =>
    moved.includes(String(item.id)) ? [{ item, index }] : []
  )
  if (
    moves.length !== moved.length ||
    moves.some(({ item, index }) => layer[index]?.id !== item.id)
  )
    return false

  history.snapshotCatchToStore()
  if (history.snapshotIndex < 0) history.recordSnapshot('before-ai-layout-style')
  if (moves.length && layerGrid)
    rememberGridBeforeUndo(history.snapshotData[history.snapshotIndex], canvasId, layerGrid.items)
  for (const { item, index } of moves) {
    const component = cloneDeep(item)
    if (cell) syncShapeItemStyle(component, cell.width, cell.height)
    layer.splice(index, 1, component)
    if (store.curComponent?.id === item.id)
      store.setCurComponent({ component: layer[index], index })
  }
  if (theme) applyDashboardThemeStyles(canvas)
  if (moves.length && layerGrid)
    rememberVerifiedGrid(store.canvasStyleData, canvasId, dashboardLayerItems(layer, canvasId))
  if (theme) history.recordSnapshotCache('renderChart')
  else
    for (const id of moved) {
      if (store.canvasViewInfo[id]) history.recordSnapshotCache('renderChart', id)
    }
  await nextTick()
  if (moves.length && layerGrid) eventBus.emit('restoreDashboardGrid-' + canvasId)
  for (const id of moved) {
    if (store.canvasViewInfo[id]) emitter.emit('renderChart-' + id, store.canvasViewInfo[id])
  }
  await nextTick()
  history.recordSnapshot('ai-layout-style')
  return true
}
