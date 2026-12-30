import { matchesSpreadsheetSqlParameterType } from '../../DataEaseFilterPlugin/utils/sql-parameters'
import type { FieldMapping, FieldUsage, ReplacementField } from '../types'

type ComparableField = Pick<ReplacementField, 'name' | 'groupType' | 'deType' | 'type'>

const getTypeFamily = (field: Pick<ComparableField, 'deType' | 'type'>): string => {
  if (field.deType !== undefined && field.deType !== null) {
    const deType = Number(field.deType)
    if ([2, 3, 4].includes(deType)) return 'number'
    if ([0, 7].includes(deType)) return 'text'
    if (deType === 1) return 'date'
    if (deType === 5) return 'location'
    return `de-type:${deType}`
  }

  return `type:${String(field.type ?? '')
    .trim()
    .toLowerCase()}`
}

export const isSameFieldGroup = (
  source: Pick<ComparableField, 'groupType'>,
  target: Pick<ComparableField, 'groupType'>
): boolean => source.groupType === target.groupType

export const isCompatibleFieldType = (
  source: Pick<ComparableField, 'deType' | 'type'>,
  target: Pick<ComparableField, 'deType' | 'type'>
): boolean => getTypeFamily(source) === getTypeFamily(target)

export const isFieldCompatible = (
  source: FieldUsage,
  target: ReplacementField,
  mappings: FieldMapping[] = []
): boolean => {
  if (source.groupType === 'p' || target.groupType === 'p') {
    // SQL 参数的类型还包含时间粒度。不能映射到普通列，也不能让同一区域的起止参数指向同一变量。
    if (!matchesSpreadsheetSqlParameterType(source, target)) return false
    return !mappings.some(
      item =>
        item.source.key !== source.key &&
        item.target?.id.toLowerCase() === target.id.toLowerCase() &&
        item.source.componentIds.some(id => source.componentIds.includes(id))
    )
  }
  // 记录数是系统字段，只能承接原记录数，不能作为普通字段或副本的替换来源。
  if (target.id === 'count' || target.id === '-1') {
    return source.fieldId === 'count' || source.fieldId === '-1'
  }
  return isSameFieldGroup(source, target) && isCompatibleFieldType(source, target)
}

export const filterCompatibleFields = (
  source: FieldUsage,
  candidates: ReplacementField[],
  mappings: FieldMapping[] = []
): ReplacementField[] =>
  candidates.filter(candidate => isFieldCompatible(source, candidate, mappings))

export const findAutoMatchedField = (
  source: FieldUsage,
  candidates: ReplacementField[],
  mappings: FieldMapping[] = []
): ReplacementField | undefined => {
  const matches = candidates.filter(
    candidate => candidate.name === source.name && isFieldCompatible(source, candidate, mappings)
  )
  return matches.length === 1 ? matches[0] : undefined
}
