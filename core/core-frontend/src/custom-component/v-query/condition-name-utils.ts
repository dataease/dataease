export type ConditionNameField = {
  id?: string
  name?: string
}

export type ConditionNameSource = {
  name?: string | null
  field?: ConditionNameField | null
  dataset?: {
    fields?: ConditionNameField[] | null
  } | null
}

export type DatasetFieldBucket = {
  dimensionList?: ConditionNameField[] | null
  quotaList?: ConditionNameField[] | null
  parameterList?: ConditionNameField[] | null
}

/** 仅当请求世代号与当前条件仍匹配时才允许异步回写 */
export const shouldApplyAsyncResult = (
  currentToken: number,
  requestToken: number,
  activeId?: string | null,
  targetId?: string | null
) => {
  return currentToken === requestToken && !!targetId && activeId === targetId
}

const escapeRegExp = (value: string) => value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')

/** 空名，或「未命名」「未命名N」占位名（可在字段就绪后升级为真实字段名） */
export const isPlaceholderConditionName = (
  name: string | null | undefined,
  unnamedLabel = '未命名'
) => {
  if (name == null || typeof name !== 'string') return true
  const trimmed = name.trim()
  if (!trimmed) return true
  if (trimmed === unnamedLabel) return true
  return new RegExp(`^${escapeRegExp(unnamedLabel)}\\d+$`).test(trimmed)
}

/** 按 field.id 从数据集字段中解析名称，避免 field.name 与 id 脱节 */
export const resolveFieldNameById = (
  ele?: ConditionNameSource | null,
  extraFieldLists: Array<ConditionNameField[] | DatasetFieldBucket | null | undefined> = []
) => {
  const fieldId = ele?.field?.id
  if (!fieldId) return ''

  const candidates: ConditionNameField[] = []
  if (Array.isArray(ele?.dataset?.fields)) {
    candidates.push(...ele.dataset.fields)
  }

  extraFieldLists.forEach(listOrBucket => {
    if (!listOrBucket) return
    if (Array.isArray(listOrBucket)) {
      candidates.push(...listOrBucket)
      return
    }
    ;[listOrBucket.dimensionList, listOrBucket.quotaList, listOrBucket.parameterList].forEach(
      list => {
        if (Array.isArray(list)) {
          candidates.push(...list)
        }
      }
    )
  })

  const hit = candidates.find(field => field?.id === fieldId)
  return hit?.name?.trim?.() || hit?.name || ''
}

export const buildUnnamedConditionName = (unnamedLabel: string, index = 0) => {
  return `${unnamedLabel}${index + 1}`
}

/** 只读解析展示名，不改动原对象（运行时标签兜底） */
export const resolveConditionDisplayName = (
  ele: ConditionNameSource | null | undefined,
  index = 0,
  unnamedLabel = '未命名',
  extraFieldLists: Array<ConditionNameField[] | DatasetFieldBucket | null | undefined> = []
) => {
  if (!ele) return buildUnnamedConditionName(unnamedLabel, index)
  if (!isPlaceholderConditionName(ele.name, unnamedLabel)) {
    return (ele.name as string).trim()
  }
  const resolved = resolveFieldNameById(ele, extraFieldLists)
  if (resolved) return resolved
  if (typeof ele.name === 'string' && ele.name.trim()) {
    return ele.name.trim()
  }
  return buildUnnamedConditionName(unnamedLabel, index)
}

/**
 * 清洗条件名：
 * - 自定义名称只做 trim
 * - 空名/占位名优先按 field.id 解析字段名
 * - 仍无法解析时：空名回填「未命名N」，已有占位名保持不变
 * - dataset.fields 异步返回后再次调用，可将「未命名N」升级为真实字段名
 */
export const normalizeConditionName = (
  ele: ConditionNameSource | null | undefined,
  index = 0,
  unnamedLabel = '未命名',
  extraFieldLists: Array<ConditionNameField[] | DatasetFieldBucket | null | undefined> = []
) => {
  if (!ele) return ele
  ele.name = resolveConditionDisplayName(ele, index, unnamedLabel, extraFieldLists)
  return ele
}
