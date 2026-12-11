/* eslint-disable @typescript-eslint/no-var-requires -- Node 回归入口。 */
const assert = require('node:assert/strict')
const fs = require('node:fs')
const { test } = require('node:test')
const vm = require('node:vm')
const { parse } = require('@vue/compiler-sfc')
const ts = require('typescript')

function handler(component, name, bindings) {
  const file = 'src/views/component/threshold-warning/' + component + '.vue'
  const source = parse(fs.readFileSync(file, 'utf8')).descriptor.scriptSetup.content
  const script = ts.createSourceFile(file + '.ts', source, ts.ScriptTarget.Latest, true)
  const declaration = script.statements
    .filter(ts.isVariableStatement)
    .flatMap(node => [...node.declarationList.declarations])
    .find(node => node.name.getText(script) === name)
  const body = ts.transpile(declaration.initializer.getText(script), {
    target: ts.ScriptTarget.ES2020
  })
  return vm.runInNewContext(body, bindings)
}

for (const [resourceTable, owner, code, expected] of [
  ['snapshot', 'canvas', 0, 1],
  ['core', 'canvas', 0, 0],
  ['snapshot', 'other-canvas', 0, 0],
  ['snapshot', 'canvas', 1, 0]
]) {
  test(`明细表告警保存后按画布归属启用保存按钮：${resourceTable} / ${owner} / ${code}`, async t => {
    const recordSnapshotCache = t.mock.fn()
    const refresh = handler('ThresholdDialog', 'refreshList', {
      search: t.mock.fn(),
      useEmitt: () => ({ emitter: { emit: t.mock.fn() } }),
      state: { resourceTable },
      chartId: { value: 'view' },
      dvMainStore: { dvInfo: { id: owner } },
      snapshotStore: { recordSnapshotCache }
    })
    const save = handler('ThresholdDrawer', 'saveHandler', {
      props: { resourceTable },
      chartInfo: { value: { resourceId: 'canvas' } },
      baseFormData: { value: { resourceId: 'canvas', chartId: 'view', chartType: 'table-info' } },
      warnFormData: { value: {} },
      isEdit: { value: false },
      thresholdSaveApi: async request => {
        assert.equal(request.chartType, 'table-info')
        return { code }
      },
      emit: (event, ...args) => {
        if (event === 'refreshList') refresh(...args)
      },
      t: key => key,
      ElMessage: { success: t.mock.fn() },
      cancelClick: t.mock.fn()
    })
    await save()
    assert.equal(recordSnapshotCache.mock.callCount(), expected)
  })
}
