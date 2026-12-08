import assert from 'node:assert/strict'
import test from 'node:test'
import {
  buildConfirmPersistState,
  corruptLastConditionIdByAlias
} from './confirm-persist-utils.ts'

const cloneDeep = <T>(value: T): T => JSON.parse(JSON.stringify(value))

test('alias then clear id corrupts the last condition in source array', () => {
  const conditions = [
    { id: 'c1', name: '地区' },
    { id: 'c2', name: '日期' }
  ]
  corruptLastConditionIdByAlias(conditions)
  assert.equal(conditions[1].id, '')
})

test('buildConfirmPersistState freezes snapshot before clearing editor pointer', () => {
  const conditions = [
    { id: 'c1', name: '地区' },
    { id: 'c2', name: '日期' }
  ]
  const { persistedConditions, nextCurComponent } = buildConfirmPersistState(
    conditions,
    cloneDeep
  )

  // 错误旧写法：别名到最后一条后清空 id
  corruptLastConditionIdByAlias(conditions)

  assert.equal(nextCurComponent, null)
  assert.equal(conditions[1].id, '')
  assert.equal(persistedConditions[1].id, 'c2')
  assert.deepEqual(
    persistedConditions.map(ele => ele.id),
    ['c1', 'c2']
  )
})
