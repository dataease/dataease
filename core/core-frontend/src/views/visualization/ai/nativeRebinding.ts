import { cloneDeep, isEqual, pick } from 'lodash-es'
import { authoringAxisNames, type NativeEditChange } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { useI18n } from '@/hooks/web/useI18n'

function invalid(): never {
  throw Error(useI18n().t('ai_authoring.editor.rebind_conflict'))
}

// Preserve only presentation and calculation settings. Field identity, type, physical name and
// expressions must come from the current authorized field lookup for the destination chart.
const fieldSettings = [
  'summary',
  'dateStyle',
  'datePattern',
  'formatterCfg',
  'sort',
  'sortType',
  'sortCustom',
  'chartType',
  'show',
  'showName',
  'axisType',
  'functionConfig',
  'compareCalc',
  'dataeaseNameAlias'
]
const referenceKeys = new Set([
  'id',
  'fieldId',
  'field',
  'dimensionId',
  'measureId',
  'sortId',
  'displayId',
  'totalSortField'
])

function translateSettings<T>(value: T, refs: Record<string, string>): T {
  const result = cloneDeep(value)
  function visit(node: unknown) {
    if (!node || typeof node !== 'object') return
    for (const [key, entry] of Object.entries(node)) {
      if (typeof entry === 'string' && referenceKeys.has(key) && Object.hasOwn(refs, entry))
        node[key] = refs[entry]
      else if (key !== 'value' && key !== 'enumValue') visit(entry)
    }
  }
  visit(result)
  return result
}

export function preserveReboundConfiguration(
  before: NativeCanvasSnapshot,
  next: NativeCanvasSnapshot,
  changes: NativeEditChange[]
) {
  const maps = new Map<string, Record<string, string>>()
  for (const edit of changes) {
    if (edit.op !== 'set' || !edit.id || !edit.bindingMap) continue
    const id = edit.id
    const refs = edit.bindingMap
    const old = before.canvasViewInfo[id]
    const view = next.canvasViewInfo[id]
    if (!old || !view || String(view.tableId) !== edit.values['/tableId']) return invalid()
    maps.set(id, refs)
    for (const axis of authoringAxisNames) {
      const prior: Axis[] = old[axis] || []
      const current: Axis[] = view[axis] || []
      if (prior.length !== current.length) return invalid()
      prior.forEach((field, index) => {
        const dest = current[index]
        if (String(dest.id) !== (String(field.id) === '-1' ? '-1' : refs[String(field.id)]))
          return invalid()
        Object.assign(dest, translateSettings(pick(field, fieldSettings), refs))
      })
    }
    // Retain the verified filter structure and values locally. The model only saw referenced fields.
    const filter = translateSettings(old.customFilter, refs)
    const verify = (tree: typeof filter) => {
      for (const leaf of tree?.items || []) {
        if (leaf.subTree) verify(leaf.subTree)
        else if (!Object.values(refs).includes(String(leaf.fieldId))) invalid()
      }
    }
    verify(filter)
    view.customFilter = filter
    view.customAttr = translateSettings(old.customAttr, refs)
    view.customStyle = translateSettings(old.customStyle, refs)
    if (old.senior) view.senior = translateSettings(old.senior, refs)
    delete view.data
    delete view.chartExtRequest
  }
  for (const edit of changes) {
    if (edit.op !== 'set' || edit.scope !== 'componentData') continue
    const old = before.componentData.find(c => String(c.id) === edit.id)
    const item = next.componentData.find(c => String(c.id) === edit.id)
    if (!old || !item || item.component !== 'VQuery') return invalid()
    for (const [i, condition] of item.propValue.entries()) {
      const source = old.propValue[i]
      if (!source) return invalid()
      const patch = Object.keys(edit.values).filter(p => p.startsWith('/propValue/' + i + '/'))
      if (!patch.length) continue
      const expected = edit.values['/propValue/' + i + '/checkedFieldsMap']
      if (expected && !isEqual(expected, condition.checkedFieldsMap)) return invalid()
      Object.assign(
        condition,
        cloneDeep(
          pick(source, [
            'checkedFields',
            'displayType',
            'multiple',
            'defaultValueCheck',
            'defaultValue',
            'defaultNumValue',
            'defaultConditionValue',
            'defaultTimeType',
            'defaultTime',
            'name',
            'required',
            'placeholder',
            'queryConditionWidth'
          ])
        )
      )
    }
  }
  const mapKey = (ref: string) => {
    const [id, field, ...tail] = ref.split('#')
    if (!maps.has(id)) return ref
    const mapped = maps.get(id)?.[field]
    if (!mapped) return invalid()
    return [id, mapped, ...tail].join('#')
  }
  if (before.linkage)
    next.linkage = Object.fromEntries(
      Object.entries(before.linkage).map(([k, v]) => [mapKey(k), v.map(mapKey)])
    )
}
