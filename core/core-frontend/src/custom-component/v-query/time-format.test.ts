import assert from 'node:assert/strict'
import test from 'node:test'
import {
  getDynamicTimeDefault,
  initializeDynamicTimeDefaults,
  type DynamicTimeConfig
} from './dynamic-time-default'

const config = (overrides: Partial<DynamicTimeConfig> = {}): DynamicTimeConfig => ({
  displayType: '1',
  timeType: 'dynamic',
  defaultValueCheck: true,
  defaultValue: new Date(2025, 9, 1),
  selectValue: new Date(2025, 9, 1),
  relativeToCurrent: 'lastMonth',
  relativeToCurrentRange: 'custom',
  timeGranularity: 'month',
  timeGranularityMultiple: 'monthrange',
  timeNum: 0,
  relativeToCurrentType: 'month',
  around: 'f',
  arbitraryTime: new Date(2025, 9, 1),
  timeNumRange: 0,
  relativeToCurrentTypeRange: 'month',
  aroundRange: 'f',
  arbitraryTimeRange: new Date(2025, 9, 1),
  ...overrides
})

test('refresh resolves saved dynamic defaults independently of linked charts', t => {
  t.mock.timers.enable({ apis: ['Date'], now: new Date(2025, 11, 14) })
  const single = config()
  const range = config({
    displayType: '7',
    timeGranularityMultiple: 'monthrange',
    relativeToCurrentRange: 'lastMonth'
  })
  const fixed = config({ timeType: 'fixed' })
  const disabled = config({ defaultValueCheck: false })
  const components = [
    { component: 'VQuery', propValue: [single, fixed, disabled] },
    {
      component: 'Group',
      propValue: [
        {
          component: 'DeTabs',
          propValue: [{ componentData: [{ component: 'VQuery', propValue: [range] }] }]
        }
      ]
    }
  ]

  initializeDynamicTimeDefaults(components)
  assert.ok(single.defaultValue instanceof Date)
  assert.ok(single.selectValue instanceof Date)
  assert.equal(single.defaultValue.getMonth(), 10)
  assert.equal(single.selectValue.getMonth(), 10)
  assert.ok(Array.isArray(range.selectValue))
  assert.deepEqual(
    range.selectValue.map(value => [value.getFullYear(), value.getMonth(), value.getDate()]),
    [
      [2025, 10, 1],
      [2025, 10, 30]
    ]
  )
  assert.notEqual(range.defaultValue, range.selectValue)
  assert.deepEqual(fixed.defaultValue, new Date(2025, 9, 1))
  assert.deepEqual(disabled.selectValue, new Date(2025, 9, 1))
})

test('dynamic defaults handle year boundaries and custom date ranges', t => {
  t.mock.timers.enable({ apis: ['Date'], now: new Date(2026, 0, 15, 12) })
  const previousMonth = getDynamicTimeDefault(config())
  assert.ok(previousMonth instanceof Date)
  assert.equal(previousMonth.getFullYear(), 2025)
  assert.equal(previousMonth.getMonth(), 11)

  const range = getDynamicTimeDefault(
    config({
      displayType: '7',
      relativeToCurrentRange: 'custom',
      timeGranularity: 'date',
      timeGranularityMultiple: 'daterange',
      timeNum: 2,
      relativeToCurrentType: 'day',
      around: 'f',
      timeNumRange: 0,
      relativeToCurrentTypeRange: 'day',
      aroundRange: 'f'
    })
  )
  assert.ok(Array.isArray(range))
  assert.deepEqual(
    range.map(value => [value.getFullYear(), value.getMonth(), value.getDate(), value.getHours()]),
    [
      [2026, 0, 13, 0],
      [2026, 0, 15, 23]
    ]
  )
})

test('unconfigured query components with empty propValue do not abort initialization', t => {
  t.mock.timers.enable({ apis: ['Date'], now: new Date(2025, 11, 14) })
  const configured = config()
  const components: any[] = [
    { component: 'VQuery', propValue: '' },
    { component: 'VQuery', propValue: [] },
    { component: 'Group', propValue: '' },
    { component: 'DeTabs', propValue: '' },
    { component: 'DeTabs', propValue: [{ componentData: '' }] },
    {
      component: 'Group',
      propValue: [
        { component: 'DeTabs', propValue: [{ componentData: '' }] },
        { component: 'VQuery', propValue: [configured] }
      ]
    }
  ]

  assert.doesNotThrow(() => initializeDynamicTimeDefaults(components))
  assert.equal(configured.defaultValue.getMonth(), 10)
  assert.equal(configured.selectValue.getMonth(), 10)
})
