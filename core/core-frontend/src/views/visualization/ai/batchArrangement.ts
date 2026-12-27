import { useI18n } from '@/hooks/web/useI18n'
import type { AuthoringCanvasType, AuthoringPlan } from '@/api/visualization/authoringTypes'
import type { createQueryView } from '@/views/chart/components/editor/util/newChartView'
import { describeArrangement } from './editorAuthoring'
import { dashboardCreationLayout } from './dashboardCreationLayout'
import { validDashboardGrid } from './dashboardGridValidation'
import { queryFieldWidth, type Tile } from './creationGeometry'
import {
  canvasItems,
  dashboardLayerItems,
  prepareEditorChange,
  type NativeCanvasSnapshot
} from './nativeCanvas'

type EditorChange = ReturnType<typeof prepareEditorChange>
type QueryStyle = ReturnType<typeof createQueryView>['customStyle']['component']
type QueryField = {
  visible?: boolean
  queryConditionWidth?: number
  displayType?: string
  name?: string
}

function controlWidths(draft: EditorChange, id: string, fields: QueryField[]) {
  const style = draft.canvasViewInfo[id]?.customStyle as ChartStyle & { component?: QueryStyle }
  const input = style?.component?.queryConditionWidth || 227
  return fields
    .filter(field => field.visible !== false)
    .map(field =>
      queryFieldWidth(
        field.name || '',
        String(field.displayType) === '7',
        field.queryConditionWidth || input
      )
    )
}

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
      const needed = controlWidths(draft, String(item.id), item.propValue).reduce(
        (width, span) => width + span,
        232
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

const chartRoles = new Map<string, Tile['type']>([
  ['indicator', 'indicator'],
  ['bar', 'bar'],
  ['bar-horizontal', 'bar'],
  ['bar-group', 'bar'],
  ['line', 'line'],
  ['pie', 'pie'],
  ['table-normal', 'table'],
  ['table-info', 'detail'],
  ['chart-mix-group', 'dual'],
  ['chart-mix-dual-line', 'dual']
])

// The router can delegate a general balance check. Reuse the P1 grid solver only
// as a proof of equality. It may never move a component or replace a layout proposal.
export function matchesCreationGrid(
  draft: EditorChange,
  layout: NonNullable<ReturnType<typeof describeBatchArrangement>>,
  cell?: { width: number; height: number }
) {
  const grid = layout.dashboardGrid
  if (!grid || !cell || !grid.items.length || !validDashboardGrid(grid.items, grid.columns))
    return false
  const rows = new Map<number, Tile[]>()
  const items = new Map(draft.componentData.map(item => [String(item.id), item]))
  let queryWidths: number[] = []
  const ordered = [...grid.items].sort((a, b) => a.y - b.y || a.x - b.x)
  for (const { id, y, movable } of ordered) {
    const item = items.get(id)
    if (!item || !movable) return false
    let type: Tile['type'] | undefined
    if (item.component === 'VQuery') {
      if (queryWidths.length || !Array.isArray(item.propValue) || !item.propValue.length)
        return false
      queryWidths = controlWidths(draft, id, item.propValue)
      if (!queryWidths.length) return false
      type = 'query'
    } else if (item.component === 'UserView') {
      type = chartRoles.get(draft.canvasViewInfo[id]?.type)
    }
    if (!type) return false
    const row = rows.get(y) || []
    if (
      row.length &&
      (type === 'query' ||
        row[0].type === 'query' ||
        (type === 'indicator') !== (row[0].type === 'indicator'))
    )
      return false
    row.push({ key: id, type, weight: 1 })
    rows.set(y, row)
  }
  const expected = dashboardCreationLayout(
    { rows: [...rows.values()], queryWidths, floating: new Map() },
    grid.columns,
    cell
  )
  return (
    !!expected &&
    expected.length === ordered.length &&
    expected.every((slot, index) => {
      const item = ordered[index]
      return (
        slot.key === item.id &&
        slot.x === item.x &&
        slot.y === item.y &&
        slot.sizeX === item.sizeX &&
        slot.sizeY === item.sizeY
      )
    })
  )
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
