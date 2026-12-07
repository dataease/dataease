import { test, expect } from '@playwright/test'
import { browserScript } from '../fixtures/report-filter-relations/production.mjs'

test.beforeEach(async ({ page }) => {
  await page.setContent('<div>定时报告关联回归：合成画布，无业务接口</div>')
  await page.addScriptTag({ content: browserScript })
  await page.evaluate(() => {
    window.condition = extra => ({
      id: 'filter',
      displayType: '0',
      defaultValueCheck: true,
      defaultValue: 'dashboard',
      checkedFields: ['keep', 'new'],
      checkedFieldsMap: { keep: 'current', new: 'new-field' },
      parameters: [],
      optionValueSource: 2,
      ...extra
    })
    window.snapshot = filter => ({
      filter: { filterInfo: JSON.stringify(filter) }
    })
  })
})

test('new binding, unbinding and rebinding use current fields while retaining task values', async ({
  page
}) => {
  const result = await page.evaluate(() => {
    const f = window.reportFixture
    const live = window.condition()
    const saved = window.condition({
      defaultValue: 'report',
      checkedFields: ['keep', 'unbound', 'deleted'],
      checkedFieldsMap: { keep: 'old', unbound: 'stale', deleted: 'stale' }
    })
    const snapshots = window.snapshot(saved)
    const execution = f.adapt([f.component(live)], snapshots)[0]
    const edited = f.edit([f.component(live)], snapshots)
    const reopened = f.edit([f.component(live)], window.snapshot(edited.defaultFilter[0]))
    return {
      keep: f.filters(execution, 'keep'),
      added: f.filters(execution, 'new'),
      unbound: f.filters(execution, 'unbound'),
      deleted: f.filters(execution, 'deleted'),
      edited: edited.defaultFilter[0],
      reopened: reopened.defaultFilter[0],
      live
    }
  })
  expect(result.keep[0]).toMatchObject({
    fieldId: 'current',
    value: ['report']
  })
  expect(result.added[0]).toMatchObject({
    fieldId: 'new-field',
    value: ['report']
  })
  expect(result.unbound).toEqual([])
  expect(result.deleted).toEqual([])
  expect(result.edited.checkedFields).toEqual(['keep', 'new'])
  expect(result.reopened).toEqual(result.edited)
  expect(result.live.defaultValue).toBe('dashboard')
})

test('tree bindings follow each current level without losing saved selected paths', async ({
  page
}) => {
  const result = await page.evaluate(() => {
    const f = window.reportFixture
    const live = window.condition({
      displayType: '9',
      treeFieldList: [{ id: 'country' }, { id: 'city' }],
      treeCheckedList: [
        { checkedFields: ['new'], checkedFieldsMap: { new: 'country-new' } },
        { checkedFields: ['new'], checkedFieldsMap: { new: 'city-new' } }
      ]
    })
    const saved = {
      ...live,
      defaultValue: ['CN-de-HZ'],
      treeCheckedList: [
        {
          checkedFields: ['unbound'],
          checkedFieldsMap: { unbound: 'old-country' }
        },
        {
          checkedFields: ['unbound'],
          checkedFieldsMap: { unbound: 'old-city' }
        }
      ]
    }
    const execution = f.adapt([f.component(live)], window.snapshot(saved))[0]
    return {
      added: f.filters(execution, 'new'),
      unbound: f.filters(execution, 'unbound')
    }
  })
  expect(result.added.map(item => item.fieldId)).toEqual(['country-new,city-new'])
  expect(result.added[0].treePaths).toEqual([['CN', 'HZ']])
  expect(result.added.every(item => item.isTree)).toBe(true)
  expect(result.unbound).toEqual([])
})

for (const kind of ['number', 'time']) {
  test(`${kind} dual-field range uses current endpoint direction and SQL parameter metadata`, async ({
    page
  }) => {
    const result = await page.evaluate(kind => {
      const f = window.reportFixture
      const number = kind === 'number'
      const suffix = number ? 'Num' : ''
      const start = 'start|DE|new',
        end = 'end|DE|new'
      const live = window.condition({
        displayType: number ? '22' : '7',
        timeType: 'fixed',
        timeGranularityMultiple: 'datetimerange',
        checkedFields: ['new'],
        checkedFieldsMap: { new: end },
        [`checkedFieldsMapArr${suffix}`]: { new: [end, start] },
        [`checkedFieldsMapStart${suffix}`]: { new: start },
        [`checkedFieldsMapEnd${suffix}`]: { new: end },
        parametersArr: {
          new: [
            { id: start, variableName: 'new_start' },
            { id: end, variableName: 'new_end' }
          ]
        }
      })
      const saved = {
        ...live,
        defaultNumValueStart: 10,
        defaultNumValueEnd: 20,
        defaultValue: ['2026-01-01T00:00:00Z', '2026-01-02T00:00:00Z'],
        checkedFields: ['old'],
        checkedFieldsMap: { old: 'old-start' },
        parametersArr: { old: [] }
      }
      const execution = f.adapt([f.component(live)], window.snapshot(saved))[0]
      return f.filters(execution, 'new')
    }, kind)
    const startValue = kind === 'number' ? 10 : Date.parse('2026-01-01T00:00:00Z')
    const endValue = kind === 'number' ? 20 : Date.parse('2026-01-02T00:00:00Z')
    expect(result).toHaveLength(2)
    expect(result.find(item => item.fieldId === 'start|DE|new')).toMatchObject({
      value: [startValue, startValue],
      parameters: [{ variableName: 'new_start' }]
    })
    expect(result.find(item => item.fieldId === 'end|DE|new')).toMatchObject({
      value: [endValue, endValue],
      parameters: [{ variableName: 'new_end' }]
    })
  })
}

test('single SQL parameter binding uses the current variable name', async ({ page }) => {
  const result = await page.evaluate(() => {
    const f = window.reportFixture
    const live = window.condition({
      checkedFieldsMap: { new: 'p|DE|new' },
      parameters: [{ id: 'p|DE|new', variableName: 'current' }]
    })
    const saved = {
      ...live,
      defaultValue: 'report',
      parameters: [{ id: 'p|DE|new', variableName: 'old' }]
    }
    return f.filters(f.adapt([f.component(live)], window.snapshot(saved))[0], 'new')
  })
  expect(result[0]).toMatchObject({
    fieldId: 'p|DE|new',
    value: ['report'],
    parameters: [{ variableName: 'current' }]
  })
})

test('removed relation attributes cannot leak from old snapshots; inputs stay isolated', async ({
  page
}) => {
  const result = await page.evaluate(() => {
    const f = window.reportFixture
    const live = window.condition()
    const saved = {
      ...live,
      defaultValue: 'report',
      checkedFieldsMapArrNum: { new: ['a', 'b'] },
      checkedFieldsMapStartNum: { new: 'a' },
      checkedFieldsMapEndNum: { new: 'b' },
      treeCheckedList: [{ checkedFields: ['old'] }],
      parametersArr: { new: [{ id: 'old' }] }
    }
    const json = JSON.stringify(saved)
    const merged = f.merge(live, json)
    const absent = [
      'checkedFieldsMapArrNum',
      'checkedFieldsMapStartNum',
      'checkedFieldsMapEndNum',
      'treeCheckedList',
      'parametersArr'
    ].every(key => !Object.hasOwn(merged, key))
    merged.checkedFields.push('local-only')
    merged.checkedFieldsMap.new = 'local-only'
    return { absent, live, unchanged: json === JSON.stringify(saved) }
  })
  expect(result.absent).toBe(true)
  expect(result.live.checkedFields).toEqual(['keep', 'new'])
  expect(result.live.checkedFieldsMap.new).toBe('new-field')
  expect(result.unchanged).toBe(true)
})

test('group/tab nesting and conditions without overrides retain independent values', async ({
  page
}) => {
  const result = await page.evaluate(() => {
    const f = window.reportFixture
    const live = window.condition()
    const other = window.condition({
      id: 'other',
      defaultValue: 'other-default'
    })
    const group = {
      component: 'Group',
      propValue: [
        {
          component: 'DeTabs',
          propValue: [{ componentData: [f.component(live), f.component(other)] }],
          style: {},
          commonBackground: {}
        }
      ],
      style: {},
      commonBackground: {}
    }
    const snapshots = window.snapshot({
      ...live,
      defaultValue: 'report',
      checkedFields: ['old']
    })
    const execution = f.adapt([group], snapshots)[0].propValue[0].propValue[0].componentData
    const edited = f.edit([group], snapshots)
    return {
      execution: execution.map(item => item.propValue[0]),
      edited: edited.defaultFilter,
      source: edited.sourceFilter,
      plain: f.adapt([f.component(live)], snapshots, 'main')[0].propValue[0]
    }
  })
  expect(result.execution).toEqual(result.edited)
  expect(result.edited[0].checkedFields).toEqual(['keep', 'new'])
  expect(result.edited.map(item => item.defaultValue)).toEqual(['report', 'other-default'])
  expect(result.source[0].defaultValue).toBe('dashboard')
  expect(result.plain.defaultValue).toBe('dashboard')
})

test('default options, dynamic time rules and falsy task values are preserved', async ({
  page
}) => {
  const result = await page.evaluate(() =>
    [0, false, '', null, []].map(value => {
      const saved = window.condition({
        defaultValue: value,
        defaultValueCheck: false,
        defaultValueFirstItem: true,
        defaultMapValue: [0],
        timeType: 'dynamic',
        relativeToCurrent: 'custom',
        clockOffset: { hour: 3 },
        defaultNumValueStart: 0,
        defaultNumValueEnd: 5
      })
      const merged = window.reportFixture.merge(window.condition(), JSON.stringify(saved))
      return {
        ...merged,
        checkedFields: saved.checkedFields,
        checkedFieldsMap: saved.checkedFieldsMap
      }
    })
  )
  expect(result.map(item => item.defaultValue)).toEqual([0, false, '', null, []])
  for (const item of result) {
    expect(item).toMatchObject({
      defaultValueCheck: false,
      defaultValueFirstItem: true,
      defaultMapValue: [0],
      timeType: 'dynamic',
      relativeToCurrent: 'custom',
      clockOffset: { hour: 3 },
      defaultNumValueStart: 0,
      defaultNumValueEnd: 5
    })
  }
})

for (const auto of [false, undefined, true]) {
  test(`mount uses current auto=${String(auto)} instead of saved automatic mode`, async ({
    page
  }) => {
    const result = await page.evaluate(async auto => {
      const f = window.reportFixture
      const live = window.condition({
        dataset: { id: 'dataset' },
        field: { id: 'field' },
        optionValueSource: 1,
        checkedFields: ['keep'],
        checkedFieldsMap: { keep: 'field' }
      })
      if (auto !== undefined) live.auto = auto
      const saved = {
        ...live,
        auto: true,
        defaultValue: 'report',
        checkedFields: ['keep', 'unbound'],
        checkedFieldsMap: { keep: 'field', unbound: 'field' }
      }
      const snapshots = window.snapshot(saved)
      const charts = [
        { id: 'keep', tableId: 'dataset' },
        { id: 'unbound', tableId: 'dataset' },
        { id: 'new', tableId: 'dataset' },
        { id: 'other', tableId: 'other-dataset' }
      ]
      const execution = await f.mount(f.adapt([f.component(live)], snapshots)[0], charts)
      const edited = f.edit([f.component(live)], snapshots).defaultFilter[0]
      const reopened = await f.mount(
        f.adapt([f.component(live)], window.snapshot(edited))[0],
        charts
      )
      return {
        filter: execution.propValue[0],
        edited,
        reopened: reopened.propValue[0],
        unbound: f.filters(execution, 'unbound'),
        added: f.filters(execution, 'new'),
        other: f.filters(execution, 'other')
      }
    }, auto)
    expect(result.filter.defaultValue).toBe('report')
    expect(result.edited.defaultValue).toBe('report')
    expect(result.filter.checkedFields).toEqual(auto ? ['keep', 'unbound', 'new'] : ['keep'])
    expect(result.reopened).toEqual(result.filter)
    expect(result.other).toEqual([])
    if (auto) {
      expect(result.added[0]).toMatchObject({ fieldId: 'field', value: ['report'] })
    } else {
      expect(result.unbound).toEqual([])
      expect(result.added).toEqual([])
    }
    if (auto === undefined) {
      expect(result.filter).not.toHaveProperty('auto')
      expect(result.edited).not.toHaveProperty('auto')
    } else {
      expect(result.filter.auto).toBe(auto)
      expect(result.edited.auto).toBe(auto)
    }
  })
}
