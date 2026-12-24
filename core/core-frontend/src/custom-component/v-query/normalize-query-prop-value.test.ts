import assert from 'node:assert/strict'
import { test } from 'node:test'
import { normalizeQueryPropValue } from './normalize-query-prop-value.ts'

test('normalizes unconfigured query components in canvas, group and tabs', () => {
  const unconfigured = { component: 'VQuery', propValue: '' }
  const configured = { component: 'VQuery', propValue: [{ id: 'q1' }] }
  const groupChild = { component: 'VQuery', propValue: '' }
  const tabChild: any = { component: 'VQuery', propValue: '' }
  const components: any[] = [
    unconfigured,
    configured,
    { component: 'Group', propValue: [groupChild] },
    { component: 'Group', propValue: '' },
    { component: 'DeTabs', propValue: [{ componentData: [tabChild] }, { componentData: '' }] },
    { component: 'DeTabs', propValue: '' },
    { component: 'CanvasIcon', propValue: '' }
  ]

  normalizeQueryPropValue(components)

  assert.deepEqual(unconfigured.propValue, [])
  assert.deepEqual(configured.propValue, [{ id: 'q1' }])
  assert.deepEqual(groupChild.propValue, [])
  assert.deepEqual(tabChild.propValue, [])
  assert.deepEqual(components[6].propValue, '')
})

test('ignores non-array canvas data', () => {
  assert.doesNotThrow(() => normalizeQueryPropValue('' as any))
  assert.doesNotThrow(() => normalizeQueryPropValue(null as any))
})
