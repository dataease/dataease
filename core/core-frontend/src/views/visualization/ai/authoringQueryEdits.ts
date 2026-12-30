import { cloneDeep, get, isEqual } from 'lodash-es'
import { getFieldByDQ, type Field } from '@/api/chart'
import type {
  AuthoringFilterCondition,
  NativeEditChange,
  NativeValues
} from '@/api/visualization/authoringTypes'
import {
  createDatasetSourcePatch,
  createFieldSourcePatch,
  createOptionSourcePatch,
  getSourceBindingError
} from '@/custom-component/v-query/config-bindings'
import { forEachCanvasComponent } from '@/utils/canvasComponentTree'
import { useFilter } from '@/hooks/web/useFilter'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { infoFormat } from '@/custom-component/v-query/options'
import { getCustomRange } from '@/custom-component/v-query/time-format-dayjs'

type Item = NativeCanvasSnapshot['componentData'][number]
type NativeCondition = ReturnType<typeof infoFormat>
type Condition = Omit<NativeCondition, 'field'> & {
  field: Omit<NativeCondition['field'], 'chartId'> & { chartId?: string }
} & Record<string, unknown>
interface QueryEdit {
  itemId: string
  condition: Condition
  values: NativeValues
}
export type QuerySources = Map<string, Field[]>

export function splitQueryEdits(
  changes: NativeEditChange[],
  items: Map<string, Item>
): QueryEdit[] {
  const conditions = new Map<Condition, QueryEdit>()
  for (const change of changes) {
    if (change.op !== 'set' || change.scope !== 'componentData' || !change.id) continue
    const item = items.get(change.id)
    if (item?.component !== 'VQuery' || !Array.isArray(item.propValue)) continue
    for (const [path, value] of Object.entries(change.values)) {
      const match = /^\/propValue\/(\d+)\/(.+)$/.exec(path)
      const condition = match && item.propValue[Number(match[1])]
      if (!condition || !match) continue
      const edit = conditions.get(condition) || { itemId: change.id, condition, values: {} }
      edit.values[match[2]] = value
      conditions.set(condition, edit)
    }
  }
  return [...conditions.values()]
}

const timeRangeRefs = ['checkedFieldsMapStart', 'checkedFieldsMapEnd', 'checkedFieldsMapArr']
const numberRangeRefs = [
  'checkedFieldsMapStartNum',
  'checkedFieldsMapEndNum',
  'checkedFieldsMapArrNum'
]
const targetsProperties = [
  'checkedFields',
  'checkedFieldsMap',
  ...timeRangeRefs,
  ...numberRangeRefs
]
const sourceProperties = ['dataset/id', 'field/id', 'sortId', 'displayId']
const hasWrite = (values: NativeValues, keys: string[]) => keys.some(key => key in values)
const sourceKey = (datasetId: string, viewId = '0') => datasetId + '/' + viewId

export function findQueryField(fields: Field[] | undefined, id: string) {
  return fields?.find(
    field =>
      String(field.id) === id &&
      id !== '-1' &&
      !field.agg &&
      !field.params?.length &&
      !field.desensitized
  )
}

export function filterConditionReceipt(row: Condition): AuthoringFilterCondition {
  return {
    name: row.name,
    displayType: String(row.displayType),
    datasetId: String(row.dataset.id),
    fieldId: String(row.field.id),
    targets: Object.fromEntries(
      row.checkedFields.map(id => [String(id), String(row.checkedFieldsMap[id])])
    )
  }
}
const dataCondition = (value: unknown): value is AuthoringFilterCondition =>
  !!value &&
  typeof value === 'object' &&
  ['name', 'displayType', 'datasetId', 'fieldId'].every(key => typeof value[key] === 'string') &&
  !!value['targets'] &&
  typeof value['targets'] === 'object' &&
  !Array.isArray(value['targets'])

const relativeRanges = [
  'today',
  'yesterday',
  'thisMonth',
  'lastMonth',
  'thisQuarter',
  'lastQuarter',
  'thisYear',
  'lastYear',
  'LastThreeDays',
  'LastThreeMonths',
  'LastSixMonths',
  'LastTwelveMonths',
  'YearToThisMonth',
  'YearToLastMonthEnd',
  'monthToYesterday',
  'LastMonthFull',
  'monthBeginning',
  'yearBeginning'
]

// A dataset-backed select queries by mapValue, even when the displayed field
// is the key itself. Prepare both the live and reset values before the control
// mounts. A separately mapped label must still be resolved by the native picker.
function selectMapping(type: string, value: unknown) {
  if (!['0', '2', '5'].includes(type)) return {}
  const keys = value == null || value === '' ? [] : Array.isArray(value) ? value : [value]
  return { mapValue: [...keys], defaultMapValue: [...keys] }
}

type QueryCanvas = NonNullable<Parameters<typeof useFilter>[3]> & {
  componentData: Parameters<typeof forEachCanvasComponent>[0]
}

function queryBindings(canvas: QueryCanvas) {
  const bindings = new Map<string, unknown[]>()
  forEachCanvasComponent(canvas.componentData, item => {
    if (item.component !== 'VQuery' || !Array.isArray(item.propValue)) return
    for (const row of item.propValue) {
      const targets = new Set<string>()
      const collect = (ids: unknown) => {
        if (Array.isArray(ids)) for (const id of ids) targets.add(String(id))
      }
      collect(row?.checkedFields)
      if (Array.isArray(row?.treeCheckedList))
        for (const level of row.treeCheckedList) collect(level?.checkedFields)
      for (const id of targets) {
        const list = bindings.get(id) ?? []
        list.push([item.id, (item as Item).category, row])
        bindings.set(id, list)
      }
    }
  })
  return bindings
}

// Compare native effective filters only where bindings changed. Moving a query
// bar or adding an empty selector must not invalidate existing chart data.
export function changedQueryFilters(before: QueryCanvas, after: QueryCanvas, type: string) {
  const position = type === 'dataV' ? 'canvasDataV' : 'canvas'
  const changed = new Map<string, ReturnType<typeof useFilter>['filter']>()
  const prior = queryBindings(before)
  const updated = queryBindings(after)
  const samePopup = before.canvasStyleData.popupAvailable === after.canvasStyleData.popupAvailable
  for (const id of new Set([...prior.keys(), ...updated.keys()])) {
    if (samePopup && isEqual(prior.get(id), updated.get(id))) continue
    const current = useFilter(id, false, position, before).filter
    const next = useFilter(id, false, position, after).filter
    if (!isEqual(current, next)) changed.set(id, next)
  }
  return changed
}

// Match the native control's editable defaults and current selection, including the reset path.
export function queryDefaults(row: AuthoringFilterCondition, invalid: () => never) {
  const type = row.displayType
  const multiple = type === '7' || row.multiple === true
  if (row.multiple != null && (!['0', '2'].includes(type) || typeof row.multiple !== 'boolean'))
    return invalid()
  const enabled = row.defaults != null || row.relativeRange != null
  const settings = { multiple, defaultValueCheck: enabled }
  const defaults = row.defaults || []
  if (
    row.defaults != null &&
    (!Array.isArray(row.defaults) ||
      !defaults.length ||
      defaults.length > 64 ||
      defaults.some(v => typeof v !== 'string' || !v.trim() || v.length > 256))
  )
    return invalid()
  if (
    row.relativeRange != null &&
    (type !== '7' || row.defaults != null || !relativeRanges.includes(row.relativeRange))
  )
    return invalid()
  if (
    enabled &&
    row.relativeRange == null &&
    (['7', '22'].includes(type) ? defaults.length !== 2 : !multiple && defaults.length !== 1)
  )
    return invalid()
  if (type === '22' && enabled) {
    const [start, end] = defaults.map(Number)
    if (!Number.isFinite(start) || !Number.isFinite(end) || start > end) return invalid()
    return {
      ...settings,
      numValueStart: start,
      numValueEnd: end,
      defaultNumValueStart: start,
      defaultNumValueEnd: end
    }
  }
  if (type === '8' && enabled)
    return { ...settings, conditionValueF: defaults[0], defaultConditionValueF: defaults[0] }
  if (['1', '7'].includes(type)) {
    const dates = row.relativeRange
      ? getCustomRange(row.relativeRange)
      : defaults.map((v, index) => {
          if (!/^\d{4}-\d{2}-\d{2}$/.test(v)) return invalid()
          const date = new Date(v + 'T00:00:00')
          const [year, month, day] = v.split('-').map(Number)
          if (
            date.getFullYear() !== year ||
            date.getMonth() !== month - 1 ||
            date.getDate() !== day
          )
            return invalid()
          if (index === 1) date.setHours(23, 59, 59, 0)
          return date
        })
    if (dates.length === 2 && dates[0] > dates[1]) return invalid()
    const value = multiple ? dates : dates[0]
    const granularity = ['thisYear', 'lastYear'].includes(row.relativeRange)
      ? 'yearrange'
      : [
          'thisMonth',
          'lastMonth',
          'LastThreeMonths',
          'LastSixMonths',
          'LastTwelveMonths',
          'YearToThisMonth'
        ].includes(row.relativeRange)
      ? 'monthrange'
      : 'daterange'
    return {
      ...settings,
      timeGranularityMultiple: granularity,
      timeType: row.relativeRange ? 'dynamic' : 'fixed',
      relativeToCurrentRange: row.relativeRange || 'custom',
      defaultValue: value,
      selectValue: cloneDeep(value)
    }
  }
  if (['2', '5'].includes(type) && defaults.some(v => !Number.isFinite(Number(v)))) return invalid()
  const value = multiple ? defaults : defaults[0]
  return {
    ...settings,
    defaultValue: cloneDeep(value),
    selectValue: cloneDeep(value),
    ...selectMapping(type, value)
  }
}

export function replaceQueryConditions(
  item: Item,
  value: unknown,
  snapshot: NativeCanvasSnapshot,
  sources: QuerySources | undefined,
  invalid: () => never,
  allowedTargets?: Set<string>,
  preserveRows = false
) {
  if (!Array.isArray(value) || value.length > 64) return invalid()
  const old = Array.isArray(item.propValue) ? item.propValue : []
  const kept = new Set<number>()
  item.propValue = value.map(row => {
    if (row && typeof row === 'object' && Number.isSafeInteger(row.index)) {
      if (!old[row.index] || kept.has(row.index)) return invalid()
      kept.add(row.index)
      return old[row.index]
    }
    if (!dataCondition(row)) return invalid()
    const field = findQueryField(sources?.get(sourceKey(row.datasetId)), row.fieldId)
    if (!field || !row.name.trim() || !Object.keys(row.targets).length) return invalid()
    const permitted =
      field.deType === 1
        ? ['1', '7']
        : [2, 3, 4].includes(field.deType)
        ? ['2', '5', '22']
        : ['0', '8']
    if (!permitted.includes(row.displayType)) return invalid()
    for (const [id, fieldId] of Object.entries(row.targets)) {
      if (allowedTargets && !allowedTargets.has(id)) return invalid()
      const target = snapshot.canvasViewInfo[id]
      const targetField =
        target && findQueryField(sources?.get(sourceKey(String(target.tableId), id)), fieldId)
      if (
        !targetField ||
        (targetField.deType !== field.deType &&
          !([2, 3, 4].includes(field.deType) && [2, 3, 4].includes(targetField.deType)))
      )
        return invalid()
    }
    if (row.retainIndex != null) {
      const index = row.retainIndex
      const existing = old[index]
      if (!Number.isSafeInteger(index) || index < 0 || kept.has(index) || !existing)
        return invalid()
      const prior = filterConditionReceipt(existing)
      if (
        prior.fieldId !== row.fieldId ||
        prior.datasetId !== row.datasetId ||
        prior.displayType !== row.displayType ||
        prior.name !== row.name ||
        (row.multiple != null && row.multiple !== existing.multiple) ||
        row.defaults != null ||
        row.relativeRange != null ||
        Object.entries(prior.targets).some(([id, field]) => row.targets[id] !== field)
      )
        return invalid()
      kept.add(index)
      // Preserve the control id, selections, defaults, formatting and cascade chains.
      return {
        ...existing,
        checkedFields: Object.keys(row.targets),
        checkedFieldsMap: { ...row.targets }
      }
    }
    if (preserveRows) {
      const previous = old.findIndex(
        (entry, index) => !kept.has(index) && isEqual(row, filterConditionReceipt(entry))
      )
      if (previous >= 0) {
        kept.add(previous)
        return old[previous]
      }
    }
    return {
      ...infoFormat({
        id: row.fieldId,
        name: field.name,
        type: field.type,
        datasetId: row.datasetId,
        deType: field.deType
      }),
      name: row.name,
      displayType: row.displayType,
      // The selected source field supplies the available values, as in the native field picker.
      optionValueSource: 1,
      ...queryDefaults(row, invalid),
      showError: false,
      checkedFields: Object.keys(row.targets),
      checkedFieldsMap: { ...row.targets }
    }
  })
  if (Array.isArray(item.cascade)) {
    const ids = new Set(item.propValue.map(c => c.id))
    item.cascade = item.cascade.filter(
      chain =>
        Array.isArray(chain) &&
        chain.every(item => ids.has(item?.queryId || item?.datasetId?.split('--')[1]))
    )
  }
}

export function includeNewQueryTargets(
  rows: unknown[],
  charts: { id: string; datasetId: string; fields: Field[] }[],
  sources: QuerySources,
  invalid: () => never
) {
  return rows.map(row => {
    if (!dataCondition(row)) return invalid()
    const targets = { ...row.targets }
    for (const chart of charts) {
      if (chart.datasetId !== row.datasetId || !findQueryField(chart.fields, row.fieldId)) continue
      targets[chart.id] = row.fieldId
      sources.set(sourceKey(chart.datasetId, chart.id), chart.fields)
    }
    return { ...row, targets }
  })
}

// Load dataset metadata through the same authorized endpoint the query configuration uses.
// Default values and samples are never needed to construct a source or a target-field binding.
export async function hydrateQuerySources(
  snapshot: NativeCanvasSnapshot,
  changes: NativeEditChange[]
): Promise<QuerySources> {
  const items = new Map<string, Item>()
  forEachCanvasComponent(snapshot.componentData, item => items.set(String(item.id), item as Item))
  const requests = new Map<string, Promise<Field[]>>()
  const load = (datasetId: string, viewId = '0') => {
    const key = sourceKey(datasetId, viewId)
    if (!/^[1-9]\d*$/.test(datasetId) || requests.has(key)) return
    requests.set(
      key,
      getFieldByDQ(datasetId, viewId, {}).then(r => [...r.dimensionList, ...r.quotaList])
    )
  }
  const loadTarget = (id: string) => {
    const updated = changes.find(
      change =>
        change.id === id &&
        change.op === 'set' &&
        change.scope === 'canvasViewInfo' &&
        '/tableId' in change.values
    )
    const ds =
      updated?.op === 'set' ? updated.values['/tableId'] : snapshot.canvasViewInfo[id]?.tableId
    load(String(ds), id)
  }
  for (const change of changes) {
    if (
      (change.op !== 'set' && change.op !== 'addQuery') ||
      change.scope !== 'componentData' ||
      !Array.isArray(change.values['/conditions'])
    )
      continue
    for (const row of change.values['/conditions'])
      if (dataCondition(row)) {
        load(row.datasetId)
        Object.keys(row.targets).forEach(loadTarget)
      }
  }
  for (const { condition, values } of splitQueryEdits(changes, items)) {
    if (hasWrite(values, ['treeDatasetId', 'treeFieldList']))
      load(String(values.treeDatasetId ?? condition.treeDatasetId))
    if (hasWrite(values, sourceProperties))
      load(String(values['dataset/id'] ?? condition.dataset?.id))
    if (hasWrite(values, targetsProperties)) {
      const targets = values.checkedFields ?? condition.checkedFields ?? []
      if (Array.isArray(targets)) targets.forEach(id => loadTarget(String(id)))
    }
  }
  return new Map(
    await Promise.all(Array.from(requests, async ([key, result]) => [key, await result] as const))
  )
}

export function prepareQueryCondition(
  { condition, values }: QueryEdit,
  sources: QuerySources | undefined,
  invalid: () => never
) {
  if ('optionValueSource' in values && values.optionValueSource !== condition.optionValueSource)
    Object.assign(condition, createOptionSourcePatch(condition))
  if ('dataset/id' in values && String(condition.dataset?.id) !== values['dataset/id']) {
    const fields = sources?.get(sourceKey(String(values['dataset/id'])))
    if (!fields?.length) return invalid()
    Object.assign(
      condition,
      createDatasetSourcePatch(condition),
      createOptionSourcePatch(condition)
    )
    condition.dataset = { id: String(values['dataset/id']), fields: [], name: '' }
  }
}

export function finishQueryCondition(
  { condition, values }: QueryEdit,
  snapshot: NativeCanvasSnapshot,
  sources: QuerySources | undefined,
  invalid: () => never
) {
  if (hasWrite(values, sourceProperties)) {
    const source = sources?.get(sourceKey(String(condition.dataset?.id)))
    if (!source) return invalid()
    const field = source.find(field => String(field.id) === String(condition.field?.id))
    if (
      !field ||
      [condition.sortId, condition.displayId].some(
        id => id && !source.some(f => String(f.id) === String(id))
      )
    )
      return invalid()
    condition.field = {
      id: String(field.id),
      deType: field.deType,
      name: field.name,
      type: field.type,
      chartId: field.chartId ? String(field.chartId) : undefined
    }
    if ('field/id' in values) {
      const patch = createFieldSourcePatch(
        condition,
        field.chartId ? String(field.chartId) : undefined
      )
      if ('defaultValue' in values) delete patch.defaultValue
      Object.assign(condition, patch)
    }
  }
  if (hasWrite(values, ['treeDatasetId', 'treeFieldList'])) {
    const source = sources?.get(sourceKey(String(condition.treeDatasetId)))
    const ids = values.treeFieldList ?? []
    if (
      !source ||
      !Array.isArray(ids) ||
      ids.length > 5 ||
      new Set(ids).size !== ids.length ||
      (condition.displayType === '9' && !ids.length)
    )
      return invalid()
    condition.treeFieldList = ids.map(id => {
      const f = source.find(f => String(f.id) === id)
      if (!f || f.desensitized) return invalid()
      return cloneDeep(f)
    })
    condition.treeCheckedList = []
    condition.oldTreeLoad = true
  }
  if (hasWrite(values, targetsProperties)) {
    if (!Array.isArray(condition.checkedFields) || !condition.checkedFields.length) return invalid()
    for (const id of condition.checkedFields) {
      const view = snapshot.canvasViewInfo[id]
      if (!view) return invalid()
      const source = sources?.get(sourceKey(String(view.tableId), String(id))) || []
      const scalar = condition.checkedFieldsMap?.[id]
      const timeFields = get(condition, ['checkedFieldsMapArr', id], [])
      const numberFields = get(condition, ['checkedFieldsMapArrNum', id], [])
      if (
        (!scalar && !timeFields.length && !numberFields.length) ||
        (timeFields.length && numberFields.length)
      )
        return invalid()
      if (
        [scalar, ...timeFields, ...numberFields].some(
          fieldId => fieldId && !source.some(f => String(f.id) === fieldId)
        )
      )
        return invalid()
      for (const [start, end, selected] of [timeRangeRefs, numberRangeRefs]) {
        const range = get(condition, [selected, id], [])
        if (
          range.length > 2 ||
          [get(condition, [start, id]), get(condition, [end, id])].some(
            fieldId => fieldId && !range.includes(fieldId)
          )
        )
          return invalid()
      }
    }
  }
  if (
    hasWrite(values, [
      'multiple',
      'displayType',
      'defaultValue',
      'defaultValueCheck',
      'optionValueSource',
      'field/id',
      'dataset/id'
    ])
  ) {
    const multi = condition.displayType === '7' || condition.multiple
    let value = condition.defaultValue
    if (!condition.defaultValueCheck) value = multi ? [] : undefined
    else if (multi && !Array.isArray(value)) value = value == null ? [] : [value]
    else if (!multi && Array.isArray(value)) {
      if (value.length > 1) return invalid()
      value = value[0]
    }
    if (
      condition.displayType === '7' &&
      condition.timeType === 'fixed' &&
      condition.defaultValueCheck &&
      (!Array.isArray(value) || value.length !== 2)
    )
      return invalid()
    condition.defaultValue = cloneDeep(value)
    condition.selectValue = cloneDeep(value)
    if (
      condition.optionValueSource === 1 &&
      (!condition.displayId || String(condition.displayId) === String(condition.field.id))
    )
      Object.assign(condition, selectMapping(condition.displayType, value))
  }
  if (
    hasWrite(values, ['optionValueSource', 'valueSource', 'field/id']) &&
    getSourceBindingError(condition, 'nonempty')
  )
    return invalid()
  if (
    condition.displayType === '8' &&
    hasWrite(values, ['conditionType', 'conditionSeparatorType', 'conditionSeparatorCustom']) &&
    condition.conditionType === 3 &&
    condition.conditionSeparatorType === 'custom' &&
    !condition.conditionSeparatorCustom
  )
    return invalid()
  for (const [source, target] of [
    ['defaultNumValueStart', 'numValueStart'],
    ['defaultNumValueEnd', 'numValueEnd'],
    ['defaultConditionValueF', 'conditionValueF'],
    ['defaultConditionValueS', 'conditionValueS'],
    ['defaultConditionValueOperatorF', 'conditionValueOperatorF'],
    ['defaultConditionValueOperatorS', 'conditionValueOperatorS']
  ]) {
    if (source in values && !isEqual(get(condition, target), values[source]))
      condition[target] = cloneDeep(values[source])
  }
}
