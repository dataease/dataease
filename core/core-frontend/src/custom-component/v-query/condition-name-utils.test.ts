import assert from 'node:assert/strict'
import test from 'node:test'
import {
  buildUnnamedConditionName,
  isPlaceholderConditionName,
  normalizeConditionName,
  resolveConditionDisplayName,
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
    resolveFieldNameById({ field: { id: 'f3', name: '旧字段名' }, dataset: { fields: [] } }, [
      { dimensionList: [{ id: 'f3', name: '维度C' }] }
    ]),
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

test('normalizeConditionName upgrades placeholder after async fields arrive', () => {
  const ele = {
    name: '',
    field: { id: 'f1', name: '过期名' },
    dataset: { fields: [] as { id: string; name: string }[] }
  }
  normalizeConditionName(ele, 0, '未命名')
  assert.equal(ele.name, '未命名1')

  ele.dataset.fields = [{ id: 'f1', name: '地区' }]
  normalizeConditionName(ele, 0, '未命名')
  assert.equal(ele.name, '地区')
})

test('shouldApplyAsyncResult simulates delayed response race', () => {
  let token = 0
  const requestA = ++token
  const requestB = ++token
  // 先发起 A，再快速切换到 B；A 晚到必须丢弃
  assert.equal(shouldApplyAsyncResult(token, requestA, 'b', 'a'), false)
  assert.equal(shouldApplyAsyncResult(token, requestB, 'b', 'b'), true)
})

test('isPlaceholderConditionName detects empty and unnamed placeholders only', () => {
  assert.equal(isPlaceholderConditionName('', '未命名'), true)
  assert.equal(isPlaceholderConditionName('未命名', '未命名'), true)
  assert.equal(isPlaceholderConditionName('未命名3', '未命名'), true)
  assert.equal(isPlaceholderConditionName('自定义', '未命名'), false)
})

test('buildUnnamedConditionName always suffixes with 1-based index', () => {
  assert.equal(buildUnnamedConditionName('未命名', 0), '未命名1')
  assert.equal(buildUnnamedConditionName('未命名', 4), '未命名5')
})

test('resolveConditionDisplayName does not mutate source and fills empty names', () => {
  const ele = {
    name: '',
    field: { id: 'f1', name: '过期名' },
    dataset: { fields: [{ id: 'f1', name: '地区' }] }
  }
  assert.equal(resolveConditionDisplayName(ele, 0, '未命名'), '地区')
  assert.equal(ele.name, '')

  assert.equal(resolveConditionDisplayName({ name: '' }, 1, '未命名'), '未命名2')
  assert.equal(resolveConditionDisplayName({ name: ' 自定义 ' }, 0, '未命名'), '自定义')
})
