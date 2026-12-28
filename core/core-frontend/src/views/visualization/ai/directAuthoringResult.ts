import { isEqual } from 'lodash-es'
import { rememberVerifiedGrid } from '@/utils/dashboardGridPosition'
import type { AuthoringDataset, AuthoringPlan } from '@/api/visualization/authoringTypes'
import { authoringAxisNames } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'

type Item = NativeCanvasSnapshot['componentData'][number]

// A routed request can only auto-apply an independently verified, additive result.
// Existing component mutations and page settings always keep their normal preview.
export function canApplyCreation(
  plan: AuthoringPlan,
  added: Item[],
  change: NativeCanvasSnapshot,
  before: NativeCanvasSnapshot,
  canvasItemsBefore: Item[],
  canvasItemsAfter: Item[],
  grid?: { canvasId: string; items: Item[] }
) {
  if (
    !added.length ||
    plan.questions.length ||
    plan.charts.some(c => c.questions?.length) ||
    plan.changes?.some(c => c.op !== 'addQuery' && c.op !== 'addComponent') ||
    !isEqual(before.resource, change.resource) ||
    canvasItemsBefore.some(
      item =>
        !isEqual(
          item,
          canvasItemsAfter.find(c => c.id === item.id)
        ) || !isEqual(before.canvasViewInfo[item.id], change.canvasViewInfo[item.id])
    )
  )
    return false
  if (!isEqual(before.canvasStyleData, change.canvasStyleData)) {
    if (!grid) return false
    // Native dashboard insertion records the exact resulting geometry for undo.
    const expected = {
      ...before.canvasStyleData,
      dashboard: { ...before.canvasStyleData.dashboard }
    }
    rememberVerifiedGrid(expected, grid.canvasId, grid.items)
    if (!isEqual(expected, change.canvasStyleData)) return false
  }
  return added.every(item => {
    if (item.component === 'VQuery')
      return (
        Array.isArray(item.propValue) &&
        item.propValue.length > 0 &&
        item.propValue.every(
          row =>
            row.field?.id &&
            row.dataset?.id &&
            row.checkedFields?.length &&
            row.checkedFields.every(id => row.checkedFieldsMap?.[id])
        )
      )
    if (item.component !== 'UserView' || ['rich-text', 'picture-group'].includes(item.innerType))
      return true
    const view = change.canvasViewInfo[item.id]
    return (
      view?.tableId &&
      !view.configError &&
      item.state === 'ready' &&
      authoringAxisNames.some(axis => view[axis]?.length)
    )
  })
}

export function describeCreatedComponents(
  items: Item[],
  canvas: NativeCanvasSnapshot,
  datasets: Pick<AuthoringDataset, 'id' | 'name'>[]
) {
  const source = (id: string) => datasets.find(d => d.id === id)?.name
  return items.map(item => {
    const view = canvas.canvasViewInfo[item.id]
    const fields =
      item.component === 'VQuery'
        ? item.propValue.map(row => [
            row.dataset?.name || source(String(row.dataset?.id)),
            row.field?.name || row.name
          ])
        : authoringAxisNames.flatMap(axis =>
            (view?.[axis] || []).map(f => [source(String(view.tableId)), f.name])
          )
    const names = new Map<string, Set<string>>()
    for (const [dataset, field] of fields) {
      if (!field) continue
      const list = names.get(dataset || '') || new Set<string>()
      list.add(field)
      names.set(dataset || '', list)
    }
    return {
      name: item.name || view?.title,
      sources: [...names].map(([dataset, fields]) => ({ dataset, fields: [...fields] }))
    }
  })
}
