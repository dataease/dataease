/* eslint-disable @typescript-eslint/no-var-requires -- Node CommonJS 回归入口。 */
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { test } = require('node:test')
const ts = require('typescript')
const { parse } = require('@vue/compiler-sfc')
const src = path.resolve(__dirname, '../../src')

function compile(source, context) {
  const options = { target: ts.ScriptTarget.ES2020, module: ts.ModuleKind.CommonJS }
  return vm.runInNewContext(ts.transpile(source, options), context)
}

test('component jumps validate the destination before opening a window or dialog', () => {
  const exports = {}
  compile(fs.readFileSync(path.join(src, 'utils/httpUrl.ts'), 'utf8'), { URL, exports })
  const file = 'components/data-visualization/canvas/ComponentWrapper.vue'
  const script = parse(fs.readFileSync(path.join(src, file), 'utf8')).descriptor.scriptSetup.content
  const ast = ts.createSourceFile(file + '.ts', script, ts.ScriptTarget.Latest, true)
  const handler = ast.statements.find(statement =>
    statement.declarationList?.declarations.some(d => d.name.getText(ast) === 'onWrapperClick')
  )
  const jump = { value: '', type: '' }
  const opened = []
  const click = compile(handler.getText(ast) + '\nonWrapperClick', {
    parseHttpUrl: exports.parseHttpUrl,
    eventEnable: { value: true },
    showPositionActive: { value: 'preview' },
    config: { value: { events: { type: 'jump', jump } } },
    window: { open: url => opened.push(url) },
    initOpenHandler: () => undefined,
    dePreviewPopDialogRef: { value: { previewInit: ({ url }) => opened.push(url) } }
  })
  for (const type of ['_blank', '_self', 'newPop']) {
    jump.type = type
    for (const value of [
      'https://example.org/view',
      'http://example.org/',
      'ftp://example.org/',
      ''
    ]) {
      jump.value = value
      click()
      assert.deepEqual(opened.splice(0), value.startsWith('http') ? [value] : [])
    }
  }
})
