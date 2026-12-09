/* eslint-disable @typescript-eslint/no-var-requires */
const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const { parse, compileTemplate } = require('@vue/compiler-sfc')
const { transformSync } = require('esbuild')
const vue = require('vue')
const base = 'src/views/common/'
const source = fs.readFileSync(base + 'ResourceMoveDialog.vue', 'utf8')
const { descriptor } = parse(source)
const helpers = fs.readFileSync(base + 'resourceMove.ts', 'utf8').replace(/^export /gm, '')
const script = descriptor.scriptSetup.content.slice(
  descriptor.scriptSetup.content.indexOf('const emit =')
)
const code = transformSync(helpers + '\n' + script, { loader: 'ts' }).code
const fixture = community => {
  const calls = []
  const events = []
  const same = { id: '50000000000000001', orgId: '7', name: 'A', weight: 7 }
  const cross = { id: '50000000000000002', orgId: '8', name: 'B', weight: 7 }
  const folder = {
    id: '10',
    pid: '9',
    orgId: '7',
    name: 'source',
    weight: 9,
    leaf: false,
    children: [
      { id: '11', name: 'nested', weight: 7 },
      { id: '12', name: 'sheet', leaf: true }
    ]
  }
  const all = [same, cross, folder]
  const load = async () => all
  const moved = name => async payload => calls.push({ name, payload })
  const state = {
    ...vue,
    defineEmits: () => name => events.push(name),
    defineExpose: () => undefined,
    useI18n: () => ({ t: x => x }),
    useAppStoreWithOut: () => ({ getXpackValid: !community }),
    moveDatasetTree: moved('dataset'),
    moveResource: moved('visualization'),
    moveSheet: moved('spreadsheet'),
    moveForm: moved('data-filling'),
    moveDatasource: moved('datasource'),
    queryTreeApi: load,
    sheetTree: load,
    listDatasources: load,
    listDataFillingForms: load,
    getDatasetTree: load,
    ElMessage: { success: () => undefined },
    ElMessageBox: { confirm: async () => 'confirm' },
    presentError: () => undefined,
    DataEaseError: Error
  }
  vm.runInNewContext(
    code +
      '\nObject.assign(globalThis, {open, select, submit, canSubmit, enterprise, folders, keepRole, keepUser, cascade, showCascade, canOfferMove})',
    state
  )
  return { state, folder, same, cross, all, calls, events }
}
test('move dialog template compiles', () => {
  assert.deepEqual(
    compileTemplate({
      source: descriptor.template.content,
      filename: 'ResourceMoveDialog.vue',
      id: 'move'
    }).errors,
    []
  )
})
for (const kind of ['dashboard', 'dataV', 'dataset', 'datasource', 'data-filling', 'spreadsheet']) {
  for (const community of [true, false]) {
    test(
      kind +
        (community ? ' community' : ' enterprise') +
        ' submits selected target and appropriate options',
      async () => {
        const { state, folder, same, cross, all, calls } = fixture(community)
        await state.open(kind, folder, all)
        assert.equal(state.enterprise.value, !community)
        assert.deepEqual(
          Array.from(state.folders.value, n => n.id),
          [same.id, cross.id]
        )
        assert.equal(Boolean(state.canSubmit.value), false)
        state.select(same)
        state.keepUser.value = false
        state.select({ ...same, id: '22' })
        assert.equal(state.keepUser.value, false)
        assert.equal(state.keepRole.value, true)
        state.select(cross)
        assert.equal(state.keepRole.value, false)
        state.select(same)
        assert.equal(state.keepRole.value, true)
        assert.equal(state.keepUser.value, true)
        assert.equal(state.showCascade.value, true)
        state.cascade.value = true
        state.keepRole.value = false
        await state.submit()
        assert.equal(calls.length, 1)
        assert.equal(calls[0].name, ['dashboard', 'dataV'].includes(kind) ? 'visualization' : kind)
        const p = calls[0].payload
        assert.equal(p.pid, same.id)
        assert.equal(p.expectedSourcePid, folder.pid)
        if (community) {
          for (const key of [
            'keepUser',
            'keepRole',
            'cascade',
            'expectedSourceOrgId',
            'expectedTargetOrgId'
          ])
            assert.equal(key in p, false)
        } else {
          assert.equal(p.expectedSourceOrgId, '7')
          assert.equal(p.expectedTargetOrgId, '7')
          assert.equal(p.keepRole, false)
          assert.equal(p.keepUser, true)
          assert.equal(p.cascade, true)
        }
      }
    )
  }
}
test('refuses stale or unreadable selection, distinguishes explicit null org from missing', async () => {
  const { state, folder, same, all, calls } = fixture(false)
  await state.open('dataset', folder, all)
  state.select({ ...same, weight: 1 })
  await state.submit()
  assert.equal(calls.length, 0)
  state.select({ ...same, id: folder.pid })
  await state.submit()
  assert.equal(calls.length, 0)
  state.select({ ...same, orgId: undefined })
  await state.submit()
  assert.equal(calls.length, 0)
  state.select({ ...same, orgId: null })
  await state.submit()
  assert.equal(calls[0].payload.expectedTargetOrgId, '0')
  assert.equal(state.canOfferMove({ ...folder, orgRoot: true }, true), false)
  assert.equal(state.canOfferMove({ ...folder, weight: 7 }, false), false)
})
test('folders containing only resources can send cascade', async () => {
  const { state, folder, same, all, calls } = fixture(false)
  folder.children = folder.children.filter(n => n.leaf)
  await state.open('dataV', folder, all)
  state.select(same)
  state.cascade.value = true
  assert.equal(state.showCascade.value, true)
  await state.submit()
  assert.equal(calls[0].payload.cascade, true)
})
