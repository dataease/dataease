import assert from 'node:assert/strict'
import test from 'node:test'
import {
  buildUnnamedConditionName,
  normalizeConditionName,
  resolveFieldNameById,
  shouldApplyAsyncResult
} from './condition-name-utils.ts'

test('shouldApplyAsyncResult drops stale token or mismatched condition', () => {
  assert.equal(shouldApplyAsyncResult(2, 2, 'a', 'a'), true)
  assert.equal(shouldApplyAsyncResult(3, 2, 'a', 'a'), false)
  assert.equal(shouldApplyAsyncResult(2, 2, 'b', 'a'), false)
  assert.equal(shouldApplyAsyncResult(2, 2, 'a', ''), false)
})

test('resolveFieldNameById prefers dataset fields matched by id, not stale field.name', () => {
  const ele = {
    field: { id: 'f2', name: '旧字段名' },
    dataset: {
      fields: [
        { id: 'f1', name: '字段A' },
        { id: 'f2', name: '字段B' }
      ]
    }
  }
  assert.equal(resolveFieldNameById(ele), '字段B')
  assert.equal(
    resolveFieldNameById(
      { field: { id: 'f3', name: '旧字段名' }, dataset: { fields: [] } },
      [{ dimensionList: [{ id: 'f3', name: '维度C' }] }]
    ),
    '维度C'
  )
  assert.equal(resolveFieldNameById({ field: { id: 'missing', name: '旧字段名' } }), '')
})

test('normalizeConditionName fills empty names with resolved field or unnamed index', () => {
  const withField = normalizeConditionName(
    {
      name: '   ',
      field: { id: 'f1', name: '过期名' },
      dataset: { fields: [{ id: 'f1', name: '真实字段' }] }
    },
    0,
    '未命名'
  )
  assert.equal(withField?.name, '真实字段')

  const fallback = normalizeConditionName({ name: '', field: { id: '' } }, 2, '未命名')
  assert.equal(fallback?.name, '未命名3')

  const keepValid = normalizeConditionName({ name: '  自定义  ' }, 0, '未命名')
  assert.equal(keepValid?.name, '自定义')
})

test('buildUnnamedConditionName always suffixes with 1-based index', () => {
  assert.equal(buildUnnamedConditionName('未命名', 0), '未命名1')
  assert.equal(buildUnnamedConditionName('未命名', 4), '未命名5')
})
