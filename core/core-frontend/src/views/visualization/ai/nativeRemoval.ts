import { forEachCanvasComponent } from '@/utils/canvasComponentTree'
import { nativeEditable } from './nativeEdit'
import type { NativeCanvasSnapshot } from './nativeCanvas'

type Item = NativeCanvasSnapshot['componentData'][number]

// Jump and external-parameter targets use "view/condition ID#field ID". Only
// their destinations are needed to prevent leaving persisted rules dangling.
export function nativeExternalRemovalTargets(...maps: Record<string, string[]>[]) {
  const targets = new Set<string>()
  for (const map of maps) {
    for (const values of Object.values(map || {})) {
      if (!Array.isArray(values)) continue
      for (const value of values) {
        if (typeof value === 'string') targets.add(value.split('#')[0])
      }
    }
  }
  return [...targets].sort()
}

interface QueryBinding {
  id?: string
  field?: { chartId?: string }
  checkedFields?: string[]
  treeCheckedList?: QueryBinding[]
  [key: string]: unknown
}
const queryRows = (component: Item): QueryBinding[] =>
  component.component === 'VQuery' && Array.isArray(component.propValue)
    ? component.propValue.filter(row => row && typeof row === 'object')
    : []

function removalTargetsOfQuery(row: QueryBinding): string[] {
  const targets = new Set<string>()
  for (const binding of [row, ...(Array.isArray(row.treeCheckedList) ? row.treeCheckedList : [])]) {
    if (!binding || typeof binding !== 'object') continue
    for (const id of Array.isArray(binding.checkedFields) ? binding.checkedFields : [])
      targets.add(String(id))
    for (const name of Object.keys(binding)) {
      const fields = binding[name]
      if (
        name.startsWith('checkedFieldsMap') &&
        fields &&
        typeof fields === 'object' &&
        !Array.isArray(fields)
      ) {
        Object.keys(fields).forEach(id => targets.add(id))
      }
    }
  }
  if (row.field?.chartId) targets.add(String(row.field.chartId))
  return [...targets]
}

// Only a direct, local query target can be detached in a planned deletion. Never guess a
// replacement field, edit a different layer, or orphan a condition or its value source.
function localTarget(row: QueryBinding, id: string, removed = new Set([id])) {
  return (
    !row.treeCheckedList?.length &&
    String(row.field?.chartId) !== id &&
    Array.isArray(row.checkedFields) &&
    row.checkedFields.some(key => String(key) === id) &&
    row.checkedFields.some(key => !removed.has(String(key))) &&
    !!row.checkedFieldsMap &&
    typeof row.checkedFieldsMap === 'object' &&
    Object.hasOwn(row.checkedFieldsMap, id)
  )
}

export function nativeRemovalMetadata(snapshot: NativeCanvasSnapshot, detachOn?: Item[]) {
  const protectedIds = new Set(snapshot.removalTargets || [])
  for (const source of Object.keys(snapshot.jumps || {})) protectedIds.add(source.split('#')[0])
  for (const source of Object.keys(snapshot.linkage || {})) protectedIds.add(source.split('#')[0])
  nativeExternalRemovalTargets(snapshot.linkage).forEach(id => protectedIds.add(id))
  const queryRefs = new Map<string, string[]>()
  forEachCanvasComponent(snapshot.componentData, node => {
    const component = node as Item
    for (const filter of component.linkageFilters || []) {
      if (filter.sourceViewId) protectedIds.add(String(filter.sourceViewId))
    }
    const local =
      detachOn?.includes(component) &&
      nativeEditable(component) &&
      !component.dashboardHidden &&
      component.category !== 'hidden'
    for (const row of queryRows(component)) {
      for (const id of removalTargetsOfQuery(row)) {
        if (local && localTarget(row, id)) continue
        const refs = queryRefs.get(id) || []
        refs.push(String(component.id))
        queryRefs.set(id, refs)
      }
    }
  })
  return (item: Item) => {
    const members = new Set<string>()
    const conditions = new Set<string>()
    let safe = true
    forEachCanvasComponent([item], node => {
      const component = node as Item
      members.add(String(component.id))
      if (
        !nativeEditable(component) ||
        component.component === 'GroupArea' ||
        protectedIds.has(String(component.id))
      )
        safe = false
      for (const row of queryRows(component)) {
        if (row.id == null || !String(row.id)) {
          safe = false
          continue
        }
        const id = String(row.id)
        conditions.add(id)
        if (protectedIds.has(id)) safe = false
      }
    })
    const descendants = new Set([...members, ...conditions])
    descendants.delete(String(item.id))
    const deletable =
      safe &&
      descendants.size <= 512 &&
      !item.dashboardHidden &&
      item.category !== 'hidden' &&
      [...members].every(id => !queryRefs.get(id)?.some(owner => !members.has(owner)))
    return {
      deletable,
      ...(deletable && descendants.size > 0 && { removalIds: [...descendants].sort() })
    }
  }
}

export function removeNativeComponents(
  snapshot: NativeCanvasSnapshot,
  items: Item[],
  ids: Set<string>,
  invalid: () => never,
  detach = false
) {
  const removed: Item[] = []
  const removedIds = new Set<string>()
  const refresh = new Set<string>()
  if (!ids.size) return { removed, removedIds, refresh }
  const metadata = nativeRemovalMetadata(snapshot, detach ? items : undefined)
  for (const id of ids) {
    const item = items.find(c => String(c.id) === id)
    if (!item || !metadata(item).deletable) return invalid()
    removed.push(item)
    forEachCanvasComponent([item], node => {
      const component = node as Item
      removedIds.add(String(component.id))
      for (const row of queryRows(component)) {
        removalTargetsOfQuery(row).forEach(target => refresh.add(target))
      }
    })
  }
  if (detach) {
    for (const item of items) {
      if (removed.includes(item)) continue
      for (const row of queryRows(item)) {
        const targets = removalTargetsOfQuery(row).filter(id => removedIds.has(id))
        if (!targets.length) continue
        if (!targets.every(id => localTarget(row, id, removedIds))) return invalid()
        row.checkedFields = row.checkedFields!.filter(id => !removedIds.has(String(id)))
        for (const [key, map] of Object.entries(row)) {
          if (
            !key.startsWith('checkedFieldsMap') ||
            !map ||
            typeof map !== 'object' ||
            Array.isArray(map)
          )
            continue
          for (const id of targets) Reflect.deleteProperty(map, id)
        }
        if (removalTargetsOfQuery(row).some(id => removedIds.has(id))) return invalid()
        refresh.add(String(item.id))
      }
    }
  }
  for (const item of removed) items.splice(items.indexOf(item), 1)
  for (const id of removedIds) {
    delete snapshot.canvasViewInfo[id]
    refresh.delete(id)
  }
  return { removed, removedIds, refresh }
}
