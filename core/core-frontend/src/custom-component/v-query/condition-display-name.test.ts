import assert from 'node:assert/strict'
import { test } from 'node:test'
import { resolveConditionDisplayName } from './condition-display-name.ts'

test('preserves a named condition', () => {
  const condition = { name: 'Revenue' }
  assert.equal(resolveConditionDisplayName(condition, [condition], 'Unnamed'), 'Revenue')
})

test('uses a one-based fallback for an empty condition name', () => {
  const conditions = [{ name: 'First' }, { name: '  ' }]
  assert.equal(resolveConditionDisplayName(conditions[1], conditions, 'Unnamed'), 'Unnamed2')
})

test('uses the first fallback when the condition is not in the list', () => {
  assert.equal(resolveConditionDisplayName({ name: '' }, [], 'Unnamed'), 'Unnamed1')
})
