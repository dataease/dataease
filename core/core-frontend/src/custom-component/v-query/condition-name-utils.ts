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

/**
 * 清洗空/空白条件名：
 * 优先按 field.id 解析字段名，无法解析时回填「未命名N」
 */
export const normalizeConditionName = (
  ele: ConditionNameSource | null | undefined,
  index = 0,
  unnamedLabel = '未命名',
  extraFieldLists: Array<ConditionNameField[] | DatasetFieldBucket | null | undefined> = []
) => {
  if (!ele) return ele
  if (ele.name == null || typeof ele.name !== 'string' || !ele.name.trim()) {
    ele.name =
      resolveFieldNameById(ele, extraFieldLists) || buildUnnamedConditionName(unnamedLabel, index)
  } else {
    ele.name = ele.name.trim()
  }
  return ele
}
