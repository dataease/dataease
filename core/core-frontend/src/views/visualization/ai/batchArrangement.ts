import { useI18n } from '@/hooks/web/useI18n'
import type { AuthoringCanvasType, AuthoringPlan } from '@/api/visualization/authoringTypes'
import { describeArrangement } from './editorAuthoring'
import {
  canvasItems,
  dashboardLayerItems,
  prepareEditorChange,
  type NativeCanvasSnapshot
} from './nativeCanvas'

type EditorChange = ReturnType<typeof prepareEditorChange>

export function describeBatchArrangement(
  draft: EditorChange,
  original: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  canvasId: string,
  columns: number,
  moveOnly?: string[]
) {
  const before = canvasItems(original.componentData, canvasId) || []
  const layer = canvasItems(draft.componentData, canvasId) || []
  const items = type === 'dashboard' ? dashboardLayerItems(layer, canvasId) : layer
  const originals = new Map(before.map(item => [String(item.id), item]))
  const added = new Set(items.map(item => String(item.id)).filter(id => !originals.has(id)))
  const queryWidths = new Map<string, number>()
  if (type === 'dataV') {
    for (const item of items) {
      if (item.component !== 'VQuery' || !Array.isArray(item.propValue)) continue
      // Reserve both action buttons plus space for the visible labels and native controls.
      const needed = item.propValue.reduce(
        (width: number, field: { visible?: boolean; queryConditionWidth?: number }) =>
          field.visible === false
            ? width
            : width + Math.max(227, Number(field.queryConditionWidth) || 0) + 112,
        208
      )
      queryWidths.set(String(item.id), needed)
    }
  }
  const layout = describeArrangement(items, draft, type, canvasId, columns)
  if (moveOnly) {
    const allowed = new Set([...moveOnly, ...added])
    for (const item of items) {
      const id = String(item.id)
      const initial = originals.get(id)
      if (allowed.has(id) || !initial) continue
      const keys =
        type === 'dashboard' ? ['x', 'y', 'sizeX', 'sizeY'] : ['left', 'top', 'width', 'height']
      const start = type === 'dashboard' ? initial : initial.style
      const end = type === 'dashboard' ? item : item.style
      if (keys.some(key => start[key] !== end[key]))
        throw Error(useI18n().t('ai_authoring.invalid_layout'))
    }
    for (const item of layout.components) if (!allowed.has(item.id)) item.locked = true
    for (const item of layout.dashboardGrid?.items || [])
      if (!allowed.has(item.id)) item.movable = false
  }
  if (!layout.components.some(item => !item.locked)) return
  return {
    ...layout,
    nativeEdit: {
      ...layout.nativeEdit,
      items: layout.nativeEdit.items.map(item => ({
        ...item,
        view: {
          ...item.view,
          ...(added.has(item.id) && { addedInBatch: true }),
          ...(queryWidths.has(item.id) && { queryWidth: queryWidths.get(item.id) })
        }
      }))
    }
  }
}

export function composeBatchArrangement(
  structural: EditorChange,
  plan: AuthoringPlan,
  layout: ReturnType<typeof describeArrangement>,
  type: AuthoringCanvasType,
  canvasId: string,
  cell?: { width: number; height: number }
): EditorChange {
  // Fold geometry into the already materialized draft so IDs, query targets and undo stay stable.
  const positioned = prepareEditorChange(plan, [], type, structural, {
    action: 'layout',
    canvasId,
    dashboardGrid: layout.dashboardGrid,
    nativeEdit: layout.nativeEdit,
    gridCell: cell
  })
  return {
    ...structural,
    componentData: positioned.componentData,
    canvasStyleData: positioned.canvasStyleData,
    affectedIds: [...new Set([...structural.affectedIds, ...positioned.affectedIds])]
  }
}
