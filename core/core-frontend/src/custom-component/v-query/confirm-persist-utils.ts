export type PersistableCondition = {
  id?: string | null
  [key: string]: unknown
}

/**
 * 确认落盘时：
 * 1. 先固化条件快照
 * 2. 再断开编辑指针（置 null），禁止通过指针改 id
 * 避免「curComponent 别名到最后一条条件后执行 id=''」把空 id 写进 propValue
 */
export const buildConfirmPersistState = <T extends PersistableCondition>(
  conditions: T[] | null | undefined,
  cloneFn: <U>(value: U) => U
) => {
  const persistedConditions = cloneFn(Array.isArray(conditions) ? conditions : [])
  return {
    persistedConditions,
    nextCurComponent: null as null
  }
}

/** 模拟错误写法：别名到最后一条后清空 id，会污染源数组 */
export const corruptLastConditionIdByAlias = <T extends PersistableCondition>(conditions: T[]) => {
  if (!conditions.length) return conditions
  const curComponent = conditions[conditions.length - 1]
  curComponent.id = ''
  return conditions
}
