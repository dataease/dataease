/* eslint-disable @typescript-eslint/no-var-requires */
const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')
const esbuild = require('esbuild')
const cases = require('./cases.json')
const source = fs.readFileSync(path.resolve(__dirname, '../../src/utils/validate.ts'), 'utf8')
const code = esbuild.transformSync(source, { loader: 'ts', format: 'cjs' }).code
const compiled = { exports: {} }
new Function('module', 'exports', code)(compiled, compiled.exports)
const { isBlankName } = compiled.exports
for (const value of cases.blank) assert.ok(isBlankName(value), 'blank: ' + JSON.stringify(value))
for (const value of cases.visible)
  assert.ok(!isBlankName(value), 'visible: ' + JSON.stringify(value))
const ranges = []
let start = -1
for (let cp = 0; cp <= 0x110000; cp++) {
  const blank = cp < 0x110000 && isBlankName(String.fromCodePoint(cp))
  if (blank && start < 0) start = cp
  if (!blank && start >= 0) {
    ranges.push([start, cp - 1])
    start = -1
  }
}
process.stdout.write(JSON.stringify(ranges))
