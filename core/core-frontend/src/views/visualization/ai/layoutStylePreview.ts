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
import type { ScreenPalette } from './nativeCanvas'
import { applyDashboardThemeStyles, type DashboardThemeOption } from './authoringThemeTemplate'

export interface LayoutStylePreview {
  canvas: NativeCanvasSnapshot
  version: NativeCanvasSnapshot
  canvasId: string
  epoch: number
  moved: string[]
  theme?: DashboardThemeOption | { palette: ScreenPalette; name: string; ids: string[] }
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
  const original = canvasItems(preview.version.componentData, canvasId)
  if (!layer || !proposed || !original) return false
  const changedIds = new Set(moved)
  const changes = (item: (typeof proposed)[number]) => changedIds.has(String(item.id))
  const moves = proposed.flatMap((item, index) => (changes(item) ? [{ item, index }] : []))
  const live = new Map(layer.map(item => [item.id, item]))
  const fixed = layer.filter(item => !changes(item))
  const reordered = proposed.some((item, index) => layer[index]?.id !== item.id)
  if (
    moves.length !== moved.length ||
    original.length !== layer.length ||
    original.some((item, index) => layer[index]?.id !== item.id) ||
    layer.length !== live.size ||
    proposed.length !== live.size ||
    new Set(proposed.map(item => item.id)).size !== live.size ||
    proposed.some(item => !live.has(item.id)) ||
    (reordered &&
      (layerGrid ||
        proposed
          .filter(item => !changes(item))
          .some((item, index) => fixed[index]?.id !== item.id)))
  )
    return false

  history.snapshotCatchToStore()
  if (history.snapshotIndex < 0) history.recordSnapshot('before-ai-layout-style')
  if (moves.length && layerGrid)
    rememberGridBeforeUndo(history.snapshotData[history.snapshotIndex], canvasId, layerGrid.items)
  const selected = store.curComponent?.id
  if (reordered) {
    // Screen layer order is part of the same preview and undo transaction.
    layer.splice(
      0,
      layer.length,
      ...proposed.map(item => (changes(item) ? cloneDeep(item) : live.get(item.id)!))
    )
  } else {
    for (const { item, index } of moves) {
      const component = cloneDeep(item)
      if (cell) syncShapeItemStyle(component, cell.width, cell.height)
      layer.splice(index, 1, component)
    }
  }
  if (reordered || changedIds.has(String(selected))) {
    const index = layer.findIndex(item => item.id === selected)
    if (index >= 0) store.setCurComponent({ component: layer[index], index })
  }
  if (theme && 'palette' in theme) {
    if (canvasId === 'canvas-main') {
      const { backgroundColor, backgroundColorSelect, color } = canvas.canvasStyleData
      Object.assign(store.canvasStyleData, { backgroundColor, backgroundColorSelect, color })
    }
    const changed = new Set(theme.ids)
    for (const component of layer) {
      if (!changed.has(String(component.id))) continue
      const prepared = proposed.find(item => item.id === component.id)
      const view = store.canvasViewInfo[component.id]
      if (!prepared || !view) continue
      component.commonBackground = cloneDeep(prepared.commonBackground)
      view.customAttr = cloneDeep(canvas.canvasViewInfo[component.id].customAttr)
      view.customStyle = cloneDeep(canvas.canvasViewInfo[component.id].customStyle)
      emitter.emit('renderChart-' + component.id, view)
    }
  } else if (theme) applyDashboardThemeStyles(canvas)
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
